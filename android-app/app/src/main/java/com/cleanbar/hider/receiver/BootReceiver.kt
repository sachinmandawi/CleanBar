package com.cleanbar.hider.receiver

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.service.quicksettings.TileService
import com.cleanbar.hider.service.KeepAliveService
import com.cleanbar.hider.service.StatusBarTileService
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
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean

class BootReceiver : BroadcastReceiver() {

    private fun canStartFgsFromBroadcast(context: Context, action: String): Boolean {
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            return true
        }
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        return pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
    }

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

        val appContext = context.applicationContext
        AppLogger.i("BootReceiver", "Broadcast received: $action")

        val isBoot = (action == Intent.ACTION_BOOT_COMPLETED || action == "android.intent.action.QUICKBOOT_POWERON")
        if (isBoot) {
            ScheduleHelper.cancelBatteryResetTimer(appContext)
            PreferencesHelper.clearBatterySpoofState(appContext)
        }

        val nowMs = System.currentTimeMillis()
        val resetAtBeforeReschedule = PreferencesHelper.getBatteryResetAtMillis(appContext)
        val batteryResetExpired = !isBoot &&
            PreferencesHelper.isBatterySpoofEnabled(appContext) &&
            resetAtBeforeReschedule in 1L..nowMs

        try {
            ScheduleHelper.rescheduleAll(appContext)
        } catch (e: Throwable) {
            AppLogger.e("BootReceiver", "Failed to reschedule alarms", e)
        }

        if (isBoot || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            try {
                UpdateNotificationHelper.schedulePeriodicCheck(appContext)
            } catch (e: Throwable) {
                AppLogger.e("BootReceiver", "Failed to schedule update check", e)
            }
        }

        val wasHidden = PreferencesHelper.isTargetHidden(appContext)
        var shouldBeHidden = wasHidden

        if (PreferencesHelper.isScheduleEnabled(appContext)) {
            val inHideWindow = ScheduleLogic.isWithinHideWindow(
                hideHour = PreferencesHelper.getScheduleHideHour(appContext),
                hideMinute = PreferencesHelper.getScheduleHideMinute(appContext),
                showHour = PreferencesHelper.getScheduleShowHour(appContext),
                showMinute = PreferencesHelper.getScheduleShowMinute(appContext),
                daysOfWeek = PreferencesHelper.getScheduleDays(appContext),
                nowMillis = System.currentTimeMillis()
            )
            shouldBeHidden = inHideWindow
        }

        val needsShowRestore = !shouldBeHidden && wasHidden
        val fgsAllowed = canStartFgsFromBroadcast(appContext, action)

        if (shouldBeHidden != wasHidden) {
            PreferencesHelper.setPendingTargetHidden(appContext, shouldBeHidden)
        } else {
            val stalePending = PreferencesHelper.getPendingTargetHidden(appContext)
            if (stalePending != null && stalePending != shouldBeHidden) {
                PreferencesHelper.setPendingTargetHidden(appContext, null)
            }
        }

        val appRulesActive = PreferencesHelper.isAppRulesActive(appContext)
        val willAsyncApply = ShizukuManager.hasPermission() &&
            (shouldBeHidden || needsShowRestore || batteryResetExpired)
        if (!willAsyncApply &&
            (PreferencesHelper.shouldKeepAlive(appContext) ||
                PreferencesHelper.getPendingTargetHidden(appContext) != null)
        ) {
            if (fgsAllowed) {
                if (!KeepAliveService.startWithRetry(appContext, skipInitialReapply = true, syncAppRules = appRulesActive)) {
                    AppLogger.w("BootReceiver", "KeepAliveService start failed at boot; pending=${PreferencesHelper.getPendingTargetHidden(appContext)} kept")
                }
            } else {
                AppLogger.w("BootReceiver", "Skipping FGS start on non-exempt broadcast ($action)")
            }
        }

        if (ShizukuManager.hasPermission()) {
            if (shouldBeHidden || needsShowRestore || batteryResetExpired) {
                val pendingResult = goAsync()
                val finished = AtomicBoolean(false)
                fun finishOnce() {
                    if (finished.compareAndSet(false, true)) {
                        try {
                            pendingResult.finish()
                        } catch (_: Throwable) {
                        }
                    }
                }
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val completed = withTimeoutOrNull(8_000L) {
                            if (batteryResetExpired) {
                                val batRes = SystemTweaksController.resetBattery(appContext)
                                if (batRes.isFailure) {
                                    AppLogger.w("BootReceiver", "Boot battery reset failed: ${batRes.exceptionOrNull()?.message}")
                                }
                            }
                            if (shouldBeHidden) {
                                val km = appContext.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                                val deferLockHide = PreferencesHelper.isShowOnLockScreenEnabled(appContext) &&
                                    km?.isKeyguardLocked == true
                                val res = if (deferLockHide) {
                                    AppLogger.i("BootReceiver", "Boot hide deferred until unlock (Show on Lock Screen)")
                                    ImmersiveController.revealForLockScreen(
                                        shouldStillRun = {
                                            PreferencesHelper.isShowOnLockScreenEnabled(appContext) &&
                                                km?.isKeyguardLocked == true
                                        }
                                    )
                                } else {
                                    ImmersiveController.hideStatusBar(
                                        appContext, resetFirst = true, refreshPolicy = true
                                    )
                                }
                                if (res.isSuccess) {
                                    val anyGroup = PreferencesHelper.hasAnyHiddenGroup(appContext)
                                    PreferencesHelper.setTargetHidden(appContext, anyGroup)
                                    PreferencesHelper.setPendingTargetHidden(appContext, null)
                                    if (anyGroup) {
                                        if (fgsAllowed && PreferencesHelper.shouldKeepAlive(appContext) &&
                                            !KeepAliveService.startWithRetry(
                                                appContext,
                                                skipInitialReapply = true,
                                                syncAppRules = PreferencesHelper.isAppRulesActive(appContext)
                                            )
                                        ) {
                                            AppLogger.w("BootReceiver", "KeepAliveService start failed after boot hide")
                                        }
                                    } else {
                                        KeepAliveService.stopIfNotNeeded(appContext, markVisible = true, allowStart = fgsAllowed)
                                    }
                                } else {
                                    PreferencesHelper.setPendingTargetHidden(appContext, true)
                                    if (fgsAllowed) {
                                        KeepAliveService.startWithRetry(
                                            appContext,
                                            skipInitialReapply = true,
                                            syncAppRules = PreferencesHelper.isAppRulesActive(appContext)
                                        )
                                    }
                                    AppLogger.w(
                                        "BootReceiver",
                                        "Boot hide reapply failed, keeping persisted hidden=$wasHidden: ${res.exceptionOrNull()?.message}"
                                    )
                                }
                            } else if (needsShowRestore) {
                                val res = ImmersiveController.resetToDefault(appContext)
                                if (res.isSuccess) {
                                    PreferencesHelper.setPendingTargetHidden(appContext, null)
                                    KeepAliveService.stopIfNotNeeded(appContext, markVisible = true, allowStart = fgsAllowed)
                                } else {
                                    PreferencesHelper.setPendingTargetHidden(appContext, false)
                                    if (fgsAllowed) {
                                        KeepAliveService.startWithRetry(
                                            appContext,
                                            skipInitialReapply = true,
                                            syncAppRules = PreferencesHelper.isAppRulesActive(appContext)
                                        )
                                    }
                                    AppLogger.w(
                                        "BootReceiver",
                                        "Boot show restore failed, keeping persisted hidden=$wasHidden: ${res.exceptionOrNull()?.message}"
                                    )
                                }
                            }
                            if (!shouldBeHidden && !needsShowRestore &&
                                fgsAllowed && PreferencesHelper.shouldKeepAlive(appContext)
                            ) {
                                KeepAliveService.startWithRetry(
                                    appContext,
                                    skipInitialReapply = true,
                                    syncAppRules = PreferencesHelper.isAppRulesActive(appContext)
                                )
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                                try {
                                    TileService.requestListeningState(
                                        appContext,
                                        ComponentName(appContext, StatusBarTileService::class.java)
                                    )
                                } catch (_: Throwable) {
                                }
                            }
                            true
                        }
                        if (completed == null) {
                            if (shouldBeHidden || needsShowRestore) {
                                PreferencesHelper.setPendingTargetHidden(appContext, shouldBeHidden)
                                if (fgsAllowed) {
                                    KeepAliveService.startWithRetry(
                                        appContext,
                                        skipInitialReapply = true,
                                        syncAppRules = PreferencesHelper.isAppRulesActive(appContext)
                                    )
                                }
                            }
                            AppLogger.w("BootReceiver", "Broadcast work timed out for $action")
                        }
                    } catch (e: Throwable) {
                        AppLogger.e("BootReceiver", "Failed to process $action", e)
                    } finally {
                        finishOnce()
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
