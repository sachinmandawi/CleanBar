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

        // Restore daily schedule and pending battery auto-reset alarms
        try {
            ScheduleHelper.rescheduleAll(context)
        } catch (e: Throwable) {
            AppLogger.e("BootReceiver", "Failed to reschedule alarms", e)
        }

        val batteryResetExpired = !isBoot &&
            PreferencesHelper.isBatterySpoofEnabled(context) &&
            PreferencesHelper.getBatteryResetAtMillis(context) <= System.currentTimeMillis()

        val wasHidden = PreferencesHelper.isTargetHidden(context)
        var shouldBeHidden = wasHidden

        // If a daily schedule is enabled, enforce its current window after reboot/time change.
        // Outside the window the bar must be restored too (e.g. show alarm was missed while
        // the device was off) — previously a stale hidden state survived reboots indefinitely.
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
            PreferencesHelper.setTargetHidden(context, inHideWindow)
        }

        val needsShowRestore = !shouldBeHidden && wasHidden

        val appRulesActive = PreferencesHelper.isAppRulesActive(context)
        if (PreferencesHelper.shouldKeepAlive(context)) {
            KeepAliveService.start(context, skipInitialReapply = true, syncAppRules = appRulesActive)
        } else if (needsShowRestore) {
            KeepAliveService.stopIfNotNeeded(context, markVisible = true)
        }

        if ((shouldBeHidden || needsShowRestore || batteryResetExpired) && ShizukuManager.hasPermission()) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    if (batteryResetExpired) {
                        SystemTweaksController.resetBattery(context)
                    }
                    if (shouldBeHidden) {
                        ImmersiveController.hideStatusBar(context, resetFirst = true, refreshPolicy = true)
                    } else if (needsShowRestore) {
                        ImmersiveController.resetToDefault(context)
                    }
                } catch (e: Throwable) {
                    AppLogger.e("BootReceiver", "Failed to process $action", e)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
