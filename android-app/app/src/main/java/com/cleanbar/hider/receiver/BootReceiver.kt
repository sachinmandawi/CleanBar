package com.cleanbar.hider.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.cleanbar.hider.service.KeepAliveService
import com.cleanbar.hider.shizuku.ImmersiveController
import com.cleanbar.hider.shizuku.ShizukuManager
import com.cleanbar.hider.util.AppLogger
import com.cleanbar.hider.util.PreferencesHelper
import com.cleanbar.hider.util.ScheduleHelper
import com.cleanbar.hider.util.ScheduleLogic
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

        // Restore active timer & daily schedule alarms (#5)
        try {
            ScheduleHelper.rescheduleAll(context)
        } catch (e: Throwable) {
            AppLogger.e("BootReceiver", "Failed to reschedule alarms", e)
        }

        var shouldBeHidden = PreferencesHelper.isTargetHidden(context)

        // If a daily schedule is enabled, enforce its current window after reboot/time change
        if (PreferencesHelper.isScheduleEnabled(context)) {
            val inHideWindow = ScheduleLogic.isWithinHideWindow(
                hideHour = PreferencesHelper.getScheduleHideHour(context),
                hideMinute = PreferencesHelper.getScheduleHideMinute(context),
                showHour = PreferencesHelper.getScheduleShowHour(context),
                showMinute = PreferencesHelper.getScheduleShowMinute(context),
                daysOfWeek = PreferencesHelper.getScheduleDays(context),
                nowMillis = System.currentTimeMillis()
            )
            if (inHideWindow) {
                shouldBeHidden = true
                PreferencesHelper.setTargetHidden(context, true)
            }
        }

        val isPersistent = PreferencesHelper.isPersistentModeEnabled(context)
        if (!shouldBeHidden) return

        if (isPersistent) {
            KeepAliveService.start(context, skipInitialReapply = true)
        }

        if (ShizukuManager.hasPermission()) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    ImmersiveController.hideStatusBar(context, resetFirst = true, refreshPolicy = true)
                } catch (e: Throwable) {
                    AppLogger.e("BootReceiver", "Failed to reapply on $action", e)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
