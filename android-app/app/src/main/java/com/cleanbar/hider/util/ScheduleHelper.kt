package com.cleanbar.hider.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.cleanbar.hider.receiver.ScheduleReceiver

object ScheduleHelper {

    private const val REQ_SCHEDULE_HIDE = 2002
    private const val REQ_SCHEDULE_SHOW = 2003
    private const val REQ_BATTERY_RESET = 2004

    private fun setAlarmSafe(alarmManager: AlarmManager, triggerAtMillis: Long, pendingIntent: PendingIntent) {
        try {
            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else {
                true
            }
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            }
        } catch (_: SecurityException) {
            try {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            } catch (e: Throwable) {
                AppLogger.e("ScheduleHelper", "Failed to set fallback alarm", e)
            }
        } catch (e: Throwable) {
            AppLogger.e("ScheduleHelper", "Failed to set alarm", e)
        }
    }

    private fun buildPendingIntent(context: Context, requestCode: Int, action: String): PendingIntent {
        val intent = Intent(context, ScheduleReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun cancelPendingIntent(context: Context, requestCode: Int, action: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ScheduleReceiver::class.java).apply {
            this.action = action
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    /* ── Battery Spoof Safety Auto-Reset ── */
    fun startBatteryResetTimer(context: Context, durationMinutes: Int) {
        cancelBatteryResetTimer(context)
        if (durationMinutes <= 0) return

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerAt = System.currentTimeMillis() + (durationMinutes * 60_000L)
        PreferencesHelper.setBatteryResetAtMillis(context, triggerAt)

        val pi = buildPendingIntent(context, REQ_BATTERY_RESET, ScheduleReceiver.ACTION_BATTERY_RESET)
        setAlarmSafe(alarmManager, triggerAt, pi)
        AppLogger.i("ScheduleHelper", "Battery auto-reset set for ${durationMinutes}m")
    }

    fun cancelBatteryResetTimer(context: Context) {
        cancelPendingIntent(context, REQ_BATTERY_RESET, ScheduleReceiver.ACTION_BATTERY_RESET)
        PreferencesHelper.clearBatteryResetAt(context)
    }

    /* ── Daily Status Bar Schedule ── */
    fun scheduleDaily(context: Context) {
        cancelDailyAlarmsOnly(context)
        if (!PreferencesHelper.isScheduleEnabled(context)) return

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val now = System.currentTimeMillis()
        val hideH = PreferencesHelper.getScheduleHideHour(context)
        val hideM = PreferencesHelper.getScheduleHideMinute(context)
        val showH = PreferencesHelper.getScheduleShowHour(context)
        val showM = PreferencesHelper.getScheduleShowMinute(context)
        val days = PreferencesHelper.getScheduleDays(context)

        if (hideH == showH && hideM == showM) {
            AppLogger.w("ScheduleHelper", "Skipped daily schedule: hide and show times are identical")
            return
        }

        val nextHideAt = ScheduleLogic.computeNextTriggerTime(hideH, hideM, days, now)
        val showDays = if (ScheduleLogic.isOvernightSchedule(hideH, hideM, showH, showM)) {
            ScheduleLogic.shiftDaysForward(days)
        } else {
            days
        }
        val nextShowAt = ScheduleLogic.computeNextTriggerTime(showH, showM, showDays, now)

        val hidePI = buildPendingIntent(context, REQ_SCHEDULE_HIDE, ScheduleReceiver.ACTION_SCHEDULE_HIDE)
        val showPI = buildPendingIntent(context, REQ_SCHEDULE_SHOW, ScheduleReceiver.ACTION_SCHEDULE_SHOW)

        setAlarmSafe(alarmManager, nextHideAt, hidePI)
        setAlarmSafe(alarmManager, nextShowAt, showPI)

        AppLogger.i(
            "ScheduleHelper",
            "Daily schedule active: hide ${ScheduleLogic.formatTime12Hour(hideH, hideM)} / show ${ScheduleLogic.formatTime12Hour(showH, showM)}"
        )
    }

    private fun cancelDailyAlarmsOnly(context: Context) {
        cancelPendingIntent(context, REQ_SCHEDULE_HIDE, ScheduleReceiver.ACTION_SCHEDULE_HIDE)
        cancelPendingIntent(context, REQ_SCHEDULE_SHOW, ScheduleReceiver.ACTION_SCHEDULE_SHOW)
    }

    fun cancelDaily(context: Context) {
        cancelDailyAlarmsOnly(context)
        PreferencesHelper.setScheduleEnabled(context, false)
    }

    fun rescheduleAll(context: Context) {
        scheduleDaily(context)

        if (PreferencesHelper.isBatterySpoofEnabled(context)) {
            val resetAt = PreferencesHelper.getBatteryResetAtMillis(context)
            if (resetAt > System.currentTimeMillis()) {
                val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                if (alarmManager != null) {
                    val pi = buildPendingIntent(context, REQ_BATTERY_RESET, ScheduleReceiver.ACTION_BATTERY_RESET)
                    setAlarmSafe(alarmManager, resetAt, pi)
                }
            }
            // Keep an expired resetAt intact until hardware battery reset succeeds
            // so BootReceiver/TIME_SET retries instead of silently forgetting it.
        }
    }
}
