package com.cleanbar.hider.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.cleanbar.hider.receiver.ScheduleReceiver

object ScheduleHelper {

    private const val REQ_TIMER = 2001
    private const val REQ_SCHEDULE_HIDE = 2002
    private const val REQ_SCHEDULE_SHOW = 2003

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

    /**
     * Starts a one-shot timer ("temporize"). If status bar is currently hidden, it will
     * auto-show when the timer ends; otherwise it will auto-hide.
     */
    fun startTimer(context: Context, durationMinutes: Int, targetAction: String) {
        cancelTimer(context)
        if (durationMinutes <= 0) return

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerAt = System.currentTimeMillis() + (durationMinutes * 60_000L)
        PreferencesHelper.setTimer(context, triggerAt, targetAction)

        val pi = buildPendingIntent(context, REQ_TIMER, ScheduleReceiver.ACTION_TIMER)
        setAlarmSafe(alarmManager, triggerAt, pi)
        AppLogger.i("ScheduleHelper", "Timer set: auto-$targetAction in ${durationMinutes}m")
    }

    fun cancelTimer(context: Context) {
        cancelPendingIntent(context, REQ_TIMER, ScheduleReceiver.ACTION_TIMER)
        PreferencesHelper.clearTimer(context)
    }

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
        // Re-arm pending timer if still in future
        val timerAt = PreferencesHelper.getTimerTriggerAtMillis(context)
        if (timerAt > System.currentTimeMillis()) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            if (alarmManager != null) {
                val pi = buildPendingIntent(context, REQ_TIMER, ScheduleReceiver.ACTION_TIMER)
                setAlarmSafe(alarmManager, timerAt, pi)
            }
        } else {
            PreferencesHelper.clearTimer(context)
        }

        // Re-arm daily schedule
        scheduleDaily(context)
    }
}
