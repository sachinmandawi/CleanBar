package com.cleanbar.hider.receiver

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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ScheduleReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_SCHEDULE_HIDE = "com.cleanbar.hider.ACTION_SCHEDULE_HIDE"
        const val ACTION_SCHEDULE_SHOW = "com.cleanbar.hider.ACTION_SCHEDULE_SHOW"
        const val ACTION_BATTERY_RESET = "com.cleanbar.hider.ACTION_BATTERY_RESET"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return

        if (action == ACTION_BATTERY_RESET) {
            AppLogger.i("ScheduleReceiver", "Battery auto-reset timer triggered")
            PreferencesHelper.clearBatterySpoofState(context)
            val pendingResult = goAsync()
            val wakeLock = acquireWakeLock(context, "CleanBar:BatteryResetWakeLock")
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    if (ShizukuManager.hasPermission()) {
                        SystemTweaksController.resetBattery(context)
                    } else {
                        AppLogger.w("ScheduleReceiver", "Shizuku permission missing for battery auto-reset")
                    }
                } catch (e: Throwable) {
                    AppLogger.e("ScheduleReceiver", "Error handling battery auto-reset", e)
                } finally {
                    releaseWakeLock(wakeLock)
                    pendingResult.finish()
                }
            }
            return
        }

        val shouldHide = when (action) {
            ACTION_SCHEDULE_HIDE -> {
                ScheduleHelper.scheduleDaily(context)
                true
            }
            ACTION_SCHEDULE_SHOW -> {
                ScheduleHelper.scheduleDaily(context)
                false
            }
            else -> return
        }

        AppLogger.i("ScheduleReceiver", "Triggered $action -> ${if (shouldHide) "HIDE" else "SHOW"}")

        val pendingResult = goAsync()
        val wakeLock = acquireWakeLock(context, "CleanBar:ScheduleWakeLock")

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prevHidden = PreferencesHelper.isTargetHidden(context)
                if (shouldHide) {
                    if (ShizukuManager.hasPermission()) {
                        PreferencesHelper.setTargetHidden(context, true)
                        val res = ImmersiveController.hideStatusBar(context, resetFirst = true, refreshPolicy = true)
                        if (res.isSuccess) {
                            PreferencesHelper.setPendingTargetHidden(context, null)
                            if (PreferencesHelper.shouldKeepAlive(context) &&
                                !KeepAliveService.startWithRetry(
                                    context,
                                    skipInitialReapply = true,
                                    syncAppRules = PreferencesHelper.isAppRulesActive(context)
                                )
                            ) {
                                // Watcher could not start: retry on next start.
                                PreferencesHelper.setPendingTargetHidden(context, true)
                                AppLogger.w("ScheduleReceiver", "KeepAliveService start failed after scheduled hide; pending hide kept")
                            }
                        } else {
                            // Roll back to the pre-alarm state (not a hardcoded
                            // visible), and keep the desired hide pending.
                            PreferencesHelper.setTargetHidden(context, prevHidden)
                            PreferencesHelper.setPendingTargetHidden(context, true)
                            AppLogger.w("ScheduleReceiver", "Scheduled hide failed: ${res.exceptionOrNull()?.message}")
                        }
                    } else {
                        AppLogger.w("ScheduleReceiver", "Shizuku permission missing for scheduled hide")
                        PreferencesHelper.setPendingTargetHidden(context, true)
                        if (PreferencesHelper.shouldKeepAlive(context) &&
                            KeepAliveService.startWithRetry(
                                context,
                                skipInitialReapply = true,
                                syncAppRules = PreferencesHelper.isAppRulesActive(context)
                            )
                        ) {
                            // Service is alive to retry via binder/periodic reconcile.
                            PreferencesHelper.setTargetHidden(context, true)
                        }
                    }
                } else {
                    if (ShizukuManager.hasPermission()) {
                        val res = ImmersiveController.resetToDefault(context)
                        if (res.isSuccess) {
                            PreferencesHelper.setPendingTargetHidden(context, null)
                            KeepAliveService.stopIfNotNeeded(context, markVisible = true)
                        } else {
                            PreferencesHelper.setTargetHidden(context, prevHidden)
                            PreferencesHelper.setPendingTargetHidden(context, false)
                            AppLogger.w("ScheduleReceiver", "Scheduled show failed: ${res.exceptionOrNull()?.message}")
                        }
                    } else {
                        // Restore never ran, so the bar may still be hidden:
                        // do not mark visible or stop keep-alive on a lie.
                        // The pending show reconciles on next service start /
                        // Shizuku reconnect; UI/tile live-check meanwhile.
                        PreferencesHelper.setPendingTargetHidden(context, false)
                        AppLogger.w("ScheduleReceiver", "Shizuku permission missing for scheduled show (pending show kept)")
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    try {
                        TileService.requestListeningState(
                            context,
                            ComponentName(context, StatusBarTileService::class.java)
                        )
                    } catch (_: Throwable) {
                    }
                }
            } catch (e: Throwable) {
                AppLogger.e("ScheduleReceiver", "Error handling $action", e)
            } finally {
                releaseWakeLock(wakeLock)
                pendingResult.finish()
            }
        }
    }

    private fun acquireWakeLock(context: Context, tag: String): PowerManager.WakeLock? {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        return try {
            pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, tag)?.apply {
                setReferenceCounted(false)
                acquire(10_000L)
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun releaseWakeLock(wakeLock: PowerManager.WakeLock?) {
        try {
            if (wakeLock?.isHeld == true) wakeLock.release()
        } catch (_: Throwable) {
        }
    }
}
