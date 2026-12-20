package com.cleanbar.hider.util

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

object ScheduleLogic {

    /**
     * Computes the next epoch timestamp (strictly in the future relative to [nowMillis])
     * matching [hour]:[minute] on any day in [daysOfWeek] (Calendar.SUNDAY=1 .. SATURDAY=7).
     */
    fun computeNextTriggerTime(
        hour: Int,
        minute: Int,
        daysOfWeek: Set<Int>,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val validDays = daysOfWeek.filter { it in 1..7 }.toSet().ifEmpty { (1..7).toSet() }
        val target = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        if (target.timeInMillis <= nowMillis) {
            target.add(Calendar.DAY_OF_YEAR, 1)
        }

        var safety = 0
        while (!validDays.contains(target.get(Calendar.DAY_OF_WEEK)) && safety < 8) {
            target.add(Calendar.DAY_OF_YEAR, 1)
            safety++
        }

        return target.timeInMillis
    }

    /**
     * Shifts every day in [daysOfWeek] forward by 1 day (e.g., Saturday -> Sunday)
     * so overnight schedules (22:00 -> 07:00) end on the morning after each scheduled start day.
     */
    fun shiftDaysForward(daysOfWeek: Set<Int>): Set<Int> {
        val validDays = daysOfWeek.filter { it in 1..7 }.toSet().ifEmpty { (1..7).toSet() }
        return validDays.map { day ->
            if (day == Calendar.SATURDAY) Calendar.SUNDAY else day + 1
        }.toSet()
    }

    /**
     * Returns true if [nowMillis] falls inside the active Hide window.
     * Supports same-day (09:00 -> 17:00) and overnight (22:00 -> 07:00) schedules.
     */
    fun isWithinHideWindow(
        hideHour: Int,
        hideMinute: Int,
        showHour: Int,
        showMinute: Int,
        daysOfWeek: Set<Int>,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        val validDays = daysOfWeek.filter { it in 1..7 }.toSet()
        if (validDays.isEmpty()) return false

        val nowCal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        val currentDay = nowCal.get(Calendar.DAY_OF_WEEK)
        val currentMinutes = nowCal.get(Calendar.HOUR_OF_DAY) * 60 + nowCal.get(Calendar.MINUTE)
        val startMinutes = hideHour.coerceIn(0, 23) * 60 + hideMinute.coerceIn(0, 59)
        val endMinutes = showHour.coerceIn(0, 23) * 60 + showMinute.coerceIn(0, 59)

        if (startMinutes == endMinutes) {
            return false
        }

        return if (startMinutes < endMinutes) {
            validDays.contains(currentDay) && currentMinutes in startMinutes until endMinutes
        } else {
            if (currentMinutes >= startMinutes) {
                validDays.contains(currentDay)
            } else if (currentMinutes < endMinutes) {
                val prevCal = (nowCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
                validDays.contains(prevCal.get(Calendar.DAY_OF_WEEK))
            } else {
                false
            }
        }
    }

    fun isOvernightSchedule(hideHour: Int, hideMinute: Int, showHour: Int, showMinute: Int): Boolean {
        return (hideHour.coerceIn(0, 23) * 60 + hideMinute.coerceIn(0, 59)) >
            (showHour.coerceIn(0, 23) * 60 + showMinute.coerceIn(0, 59))
    }

    data class Time12Parts(
        val hour12: Int,
        val minute: Int,
        val isPm: Boolean
    )

    fun to12HourParts(hour24: Int, minute: Int): Time12Parts {
        val h = hour24.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        val isPm = h >= 12
        val hour12 = when {
            h == 0 -> 12
            h > 12 -> h - 12
            else -> h
        }
        return Time12Parts(hour12 = hour12, minute = m, isPm = isPm)
    }

    fun to24Hour(hour12: Int, isPm: Boolean): Int {
        val h = hour12.coerceIn(1, 12)
        return when {
            isPm && h == 12 -> 12
            isPm -> h + 12
            h == 12 -> 0
            else -> h
        }
    }

    fun formatTime12Hour(hour24: Int, minute: Int): String {
        val parts = to12HourParts(hour24, minute)
        val suffix = if (parts.isPm) "PM" else "AM"
        return String.format(Locale.US, "%d:%02d %s", parts.hour12, parts.minute, suffix)
    }

    fun formatRemainingDuration(remainingMillis: Long): String {
        if (remainingMillis <= 0L) return "0m"
        val totalMinutes = ((remainingMillis + 59_999L) / 60_000L)
        val hours = totalMinutes / 60L
        val mins = totalMinutes % 60L
        return when {
            hours > 0 && mins > 0 -> "${hours}h ${mins}m"
            hours > 0 -> "${hours}h"
            else -> "${mins}m"
        }
    }
}
