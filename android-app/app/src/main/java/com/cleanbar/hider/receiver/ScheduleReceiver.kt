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
import com.cleanbar.hider.util.AppLogger
import com.cleanbar.hider.util.PreferencesHelper
import com.cleanbar.hider.util.ScheduleHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ScheduleReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_TIMER = "com.cleanbar.hider.ACTION_TIMER"
        const val ACTION_SCHEDULE_HIDE = "com.cleanbar.hider.ACTION_SCHEDULE_HIDE"
        const val ACTION_SCHEDULE_SHOW = "com.cleanbar.hider.ACTION_SCHEDULE_SHOW"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val shouldHide = when (action) {
            ACTION_TIMER -> {
                val timerAction = PreferencesHelper.getTimerAction(context)
                PreferencesHelper.clearTimer(context)
                timerAction == PreferencesHelper.TIMER_ACTION_HIDE
            }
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
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = try {
            pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CleanBar:ScheduleWakeLock")?.apply {
                setReferenceCounted(false)
                acquire(10_000L)
            }
        } catch (_: Throwable) {
            null
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (shouldHide) {
                    PreferencesHelper.setTargetHidden(context, true)
                    if (ShizukuManager.hasPermission()) {
                        ImmersiveController.hideStatusBar(context, resetFirst = true, refreshPolicy = true)
                    } else {
                        AppLogger.w("ScheduleReceiver", "Shizuku permission missing for scheduled hide")
                    }
                    if (PreferencesHelper.isPersistentModeEnabled(context)) {
                        KeepAliveService.start(context, skipInitialReapply = true)
                    }
                } else {
                    PreferencesHelper.setTargetHidden(context, false)
                    KeepAliveService.stop(context, markVisible = true)
                    if (ShizukuManager.hasPermission()) {
                        ImmersiveController.resetToDefault(context)
                    } else {
                        AppLogger.w("ScheduleReceiver", "Shizuku permission missing for scheduled show")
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
                try {
                    if (wakeLock?.isHeld == true) wakeLock.release()
                } catch (_: Throwable) {
                }
                pendingResult.finish()
            }
        }
    }
}
