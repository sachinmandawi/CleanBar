package com.cleanbar.hider.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.cleanbar.hider.service.KeepAliveService
import com.cleanbar.hider.shizuku.ImmersiveController
import com.cleanbar.hider.shizuku.ShizukuManager
import com.cleanbar.hider.shizuku.SystemTweaksController
import com.cleanbar.hider.util.AppLogger
import com.cleanbar.hider.util.PreferencesHelper
import com.cleanbar.hider.util.ScheduleHelper
import com.cleanbar.hider.util.ScheduleLogic
import com.cleanbar.hider.util.UpdateNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != "android.intent.action.QUICKBOOT_POWERON" &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != Intent.ACTION_TIME_CHANGED &&
            action != Intent.ACTION_TIMEZONE_CHANGED
        ) {
            return
        }

        AppLogger.i("BootReceiver", "Broadcast received: $action")

        // On reboot, BatteryService automatically returns to real hardware values; clear local flags.
        val isBoot = (action == Intent.ACTION_BOOT_COMPLETED || action == "android.intent.action.QUICKBOOT_POWERON")
        if (isBoot) {
            ScheduleHelper.cancelBatteryResetTimer(context)
            PreferencesHelper.clearBatterySpoofState(context)
        }

        val nowMs = System.currentTimeMillis()
        val resetAtBeforeReschedule = PreferencesHelper.getBatteryResetAtMillis(context)
        val batteryResetExpired = !isBoot &&
            PreferencesHelper.isBatterySpoofEnabled(context) &&
            resetAtBeforeReschedule in 1L..nowMs

        // Restore daily schedule and pending battery auto-reset alarms
        try {
            ScheduleHelper.rescheduleAll(context)
        } catch (e: Throwable) {
            AppLogger.e("BootReceiver", "Failed to reschedule alarms", e)
        }

        if (isBoot || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            try {
                UpdateNotificationHelper.schedulePeriodicCheck(context)
            } catch (e: Throwable) {
                AppLogger.e("BootReceiver", "Failed to schedule update check", e)
            }
        }

        val wasHidden = PreferencesHelper.isTargetHidden(context)
        var shouldBeHidden = wasHidden

        // If a daily schedule is enabled, enforce its current window after reboot/time change.
        // Outside the window the bar must be restored too (e.g. show alarm was missed while
        // the device was off) — previously a stale hidden state survived reboots indefinitely.
        // NOTE: the desired state is NOT persisted yet. It is only written after a
        // successful apply below, so stored state never claims hidden/visible
        // when Shizuku was unavailable and nothing was actually applied.
        if (PreferencesHelper.isScheduleEnabled(context)) {
            val inHideWindow = ScheduleLogic.isWithinHideWindow(
                hideHour = PreferencesHelper.getScheduleHideHour(context),
                hideMinute = PreferencesHelper.getScheduleHideMinute(context),
                showHour = PreferencesHelper.getScheduleShowHour(context),
                showMinute = PreferencesHelper.getScheduleShowMinute(context),
                daysOfWeek = PreferencesHelper.getScheduleDays(context),
                nowMillis = System.currentTimeMillis()
            )
            shouldBeHidden = inHideWindow
        }

        val needsShowRestore = !shouldBeHidden && wasHidden

        // Persist the deferred desired state up front: the service reconciles
        // it on start / Shizuku reconnect / periodic tick — including the
        // was-visible -> desired-hidden case where shouldKeepAlive(old) is
        // false and no service would otherwise exist to retry.
        // Equal-state case: an opposite stale pending (from an earlier
        // deferred transition the recomputed window no longer wants) is
        // dropped instead of applying outside its window.
        if (shouldBeHidden != wasHidden) {
            PreferencesHelper.setPendingTargetHidden(context, shouldBeHidden)
        } else {
            val stalePending = PreferencesHelper.getPendingTargetHidden(context)
            if (stalePending != null && stalePending != shouldBeHidden) {
                PreferencesHelper.setPendingTargetHidden(context, null)
            }
        }

        val appRulesActive = PreferencesHelper.isAppRulesActive(context)
        // Synchronous keep-alive decision uses the OLD persisted state so the
        // retry path stays available even while a change is deferred.
        // A pending transition alone also warrants a start (reconcile target).
        // Exception: when the async apply below is about to run, don't ALSO
        // start the service now — its start-reconcile would race Boot's own
        // apply. The async paths start/stop the service after applying
        // (and start it on failure so reconcile can retry).
        val willAsyncApply = ShizukuManager.hasPermission() &&
            (shouldBeHidden || needsShowRestore || batteryResetExpired)
        if (!willAsyncApply &&
            (PreferencesHelper.shouldKeepAlive(context) ||
                PreferencesHelper.getPendingTargetHidden(context) != null)
        ) {
            if (!KeepAliveService.startWithRetry(context, skipInitialReapply = true, syncAppRules = appRulesActive)) {
                AppLogger.w("BootReceiver", "KeepAliveService start failed at boot; pending=${PreferencesHelper.getPendingTargetHidden(context)} kept for next start")
                if (PreferencesHelper.getPendingTargetHidden(context) == null) {
                    PreferencesHelper.setPendingTargetHidden(context, shouldBeHidden)
                }
            }
        }

        if (ShizukuManager.hasPermission()) {
            if (shouldBeHidden || needsShowRestore || batteryResetExpired) {
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        if (batteryResetExpired) {
                            SystemTweaksController.resetBattery(context)
                        }
                        if (shouldBeHidden) {
                            val res = ImmersiveController.hideStatusBar(
                                context, resetFirst = true, refreshPolicy = true
                            )
                            if (res.isSuccess) {
                                val anyGroup = PreferencesHelper.hasAnyHiddenGroup(context)
                                PreferencesHelper.setTargetHidden(context, anyGroup)
                                PreferencesHelper.setPendingTargetHidden(context, null)
                                if (anyGroup) {
                                    if (PreferencesHelper.shouldKeepAlive(context) &&
                                        !KeepAliveService.startWithRetry(
                                            context,
                                            skipInitialReapply = true,
                                            syncAppRules = PreferencesHelper.isAppRulesActive(context)
                                        )
                                    ) {
                                        PreferencesHelper.setPendingTargetHidden(context, true)
                                        AppLogger.w("BootReceiver", "KeepAliveService start failed after boot hide; pending hide kept")
                                    }
                                } else {
                                    KeepAliveService.stopIfNotNeeded(context, markVisible = true)
                                }
                            } else {
                                PreferencesHelper.setPendingTargetHidden(context, true)
                                KeepAliveService.startWithRetry(
                                    context,
                                    skipInitialReapply = true,
                                    syncAppRules = PreferencesHelper.isAppRulesActive(context)
                                )
                                AppLogger.w(
                                    "BootReceiver",
                                    "Boot hide reapply failed, keeping persisted hidden=$wasHidden: ${res.exceptionOrNull()?.message}"
                                )
                            }
                        } else if (needsShowRestore) {
                            val res = ImmersiveController.resetToDefault(context)
                            if (res.isSuccess) {
                                PreferencesHelper.setPendingTargetHidden(context, null)
                                KeepAliveService.stopIfNotNeeded(context, markVisible = true)
                            } else {
                                PreferencesHelper.setPendingTargetHidden(context, false)
                                KeepAliveService.startWithRetry(
                                    context,
                                    skipInitialReapply = true,
                                    syncAppRules = PreferencesHelper.isAppRulesActive(context)
                                )
                                AppLogger.w(
                                    "BootReceiver",
                                    "Boot show restore failed, keeping persisted hidden=$wasHidden: ${res.exceptionOrNull()?.message}"
                                )
                            }
                        }
                        if (!shouldBeHidden && !needsShowRestore &&
                            PreferencesHelper.shouldKeepAlive(context)
                        ) {
                            // Battery-only path: keep-alive was skipped above
                            // to avoid racing this apply; start it now.
                            KeepAliveService.startWithRetry(
                                context,
                                skipInitialReapply = true,
                                syncAppRules = PreferencesHelper.isAppRulesActive(context)
                            )
                        }
                    } catch (e: Throwable) {
                        AppLogger.e("BootReceiver", "Failed to process $action", e)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        } else if (shouldBeHidden != wasHidden) {
            AppLogger.w(
                "BootReceiver",
                "Shizuku unavailable: deferring desired hidden=$shouldBeHidden, keeping persisted hidden=$wasHidden"
            )
        }
    }
}
