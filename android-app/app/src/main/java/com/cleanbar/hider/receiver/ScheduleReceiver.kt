package com.cleanbar.hider.receiver

import android.app.AlarmManager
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean

class ScheduleReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_SCHEDULE_HIDE = "com.cleanbar.hider.ACTION_SCHEDULE_HIDE"
        const val ACTION_SCHEDULE_SHOW = "com.cleanbar.hider.ACTION_SCHEDULE_SHOW"
        const val ACTION_BATTERY_RESET = "com.cleanbar.hider.ACTION_BATTERY_RESET"
        private const val BROADCAST_TIMEOUT_MS = 8_000L
        private const val BATTERY_RETRY_MINUTES = 5
    }

    private fun canStartFgs(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm?.isIgnoringBatteryOptimizations(context.packageName) == true) return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            am?.canScheduleExactAlarms() == true
        } else {
            true
        }
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val appContext = context.applicationContext

        if (action == ACTION_BATTERY_RESET) {
            AppLogger.i("ScheduleReceiver", "Battery auto-reset timer triggered")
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
            val wakeLock = acquireWakeLock(appContext, "CleanBar:BatteryResetWakeLock")
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val completed = withTimeoutOrNull(BROADCAST_TIMEOUT_MS) {
                        if (ShizukuManager.hasPermission()) {
                            val res = SystemTweaksController.resetBattery(appContext)
                            if (res.isFailure) {
                                AppLogger.w(
                                    "ScheduleReceiver",
                                    "Battery auto-reset failed; scheduling retry: ${res.exceptionOrNull()?.message}"
                                )
                                ScheduleHelper.startBatteryResetTimer(appContext, BATTERY_RETRY_MINUTES)
                            }
                        } else {
                            AppLogger.w(
                                "ScheduleReceiver",
                                "Shizuku missing for battery auto-reset; scheduling retry in ${BATTERY_RETRY_MINUTES}m"
                            )
                            ScheduleHelper.startBatteryResetTimer(appContext, BATTERY_RETRY_MINUTES)
                        }
                        true
                    }
                    if (completed == null) {
                        AppLogger.w("ScheduleReceiver", "Battery reset timed out; scheduling retry")
                        ScheduleHelper.startBatteryResetTimer(appContext, BATTERY_RETRY_MINUTES)
                    }
                } catch (e: Throwable) {
                    AppLogger.e("ScheduleReceiver", "Error handling battery auto-reset", e)
                } finally {
                    releaseWakeLock(wakeLock)
                    finishOnce()
                }
            }
            return
        }

        val shouldHide = when (action) {
            ACTION_SCHEDULE_HIDE -> {
                ScheduleHelper.scheduleDaily(appContext)
                true
            }
            ACTION_SCHEDULE_SHOW -> {
                ScheduleHelper.scheduleDaily(appContext)
                false
            }
            else -> return
        }

        AppLogger.i("ScheduleReceiver", "Triggered $action -> ${if (shouldHide) "HIDE" else "SHOW"}")

        val fgsAllowed = canStartFgs(appContext)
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
        val wakeLock = acquireWakeLock(appContext, "CleanBar:ScheduleWakeLock")

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val completed = withTimeoutOrNull(BROADCAST_TIMEOUT_MS) {
                    if (shouldHide) {
                        if (ShizukuManager.hasPermission()) {
                            val km = appContext.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                            val deferLockHide = PreferencesHelper.isShowOnLockScreenEnabled(appContext) &&
                                km?.isKeyguardLocked == true
                            val res = if (deferLockHide) {
                                AppLogger.i("ScheduleReceiver", "Scheduled hide deferred until unlock (Show on Lock Screen)")
                                ImmersiveController.revealForLockScreen(
                                    shouldStillRun = {
                                        PreferencesHelper.isShowOnLockScreenEnabled(appContext) &&
                                            km?.isKeyguardLocked == true
                                    }
                                )
                            } else {
                                ImmersiveController.hideStatusBar(appContext, resetFirst = true, refreshPolicy = true)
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
                                        AppLogger.w("ScheduleReceiver", "KeepAliveService start failed after scheduled hide")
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
                                AppLogger.w("ScheduleReceiver", "Scheduled hide failed: ${res.exceptionOrNull()?.message}")
                            }
                        } else {
                            AppLogger.w("ScheduleReceiver", "Shizuku permission missing for scheduled hide")
                            PreferencesHelper.setPendingTargetHidden(appContext, true)
                            if (fgsAllowed) {
                                KeepAliveService.startWithRetry(
                                    appContext,
                                    skipInitialReapply = true,
                                    syncAppRules = PreferencesHelper.isAppRulesActive(appContext)
                                )
                            }
                        }
                    } else {
                        if (ShizukuManager.hasPermission()) {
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
                                AppLogger.w("ScheduleReceiver", "Scheduled show failed: ${res.exceptionOrNull()?.message}")
                            }
                        } else {
                            PreferencesHelper.setPendingTargetHidden(appContext, false)
                            if (fgsAllowed) {
                                KeepAliveService.startWithRetry(
                                    appContext,
                                    skipInitialReapply = true,
                                    syncAppRules = PreferencesHelper.isAppRulesActive(appContext)
                                )
                            }
                            AppLogger.w("ScheduleReceiver", "Shizuku permission missing for scheduled show (pending show kept)")
                        }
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
                    PreferencesHelper.setPendingTargetHidden(appContext, shouldHide)
                    if (fgsAllowed) {
                        KeepAliveService.startWithRetry(
                            appContext,
                            skipInitialReapply = true,
                            syncAppRules = PreferencesHelper.isAppRulesActive(appContext)
                        )
                    }
                    AppLogger.w("ScheduleReceiver", "Scheduled action timed out for $action; kept pending=$shouldHide")
                }
            } catch (e: Throwable) {
                AppLogger.e("ScheduleReceiver", "Error handling $action", e)
            } finally {
                releaseWakeLock(wakeLock)
                finishOnce()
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
