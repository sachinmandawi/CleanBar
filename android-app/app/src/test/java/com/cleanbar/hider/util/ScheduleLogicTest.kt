package com.cleanbar.hider.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ScheduleLogicTest {

    private val utc = TimeZone.getTimeZone("UTC")

    private fun calMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance(utc).apply {
            set(year, month, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun computeNextTriggerTime_sameDayFuture() {
        // Saturday Dec 19, 2026 10:00 UTC -> target 22:00 same day
        val now = calMillis(2026, Calendar.DECEMBER, 19, 10, 0)
        val expected = calMillis(2026, Calendar.DECEMBER, 19, 22, 0)
        val result = ScheduleLogic.computeNextTriggerTime(22, 0, setOf(Calendar.SATURDAY), now, utc)
        assertEquals(expected, result)
    }

    @Test
    fun computeNextTriggerTime_advancesToNextMatchingDay() {
        // Saturday Dec 19, 2026 23:00 UTC -> only Monday allowed -> Monday Dec 21 22:00 UTC
        val now = calMillis(2026, Calendar.DECEMBER, 19, 23, 0)
        val expected = calMillis(2026, Calendar.DECEMBER, 21, 22, 0)
        val result = ScheduleLogic.computeNextTriggerTime(22, 0, setOf(Calendar.MONDAY), now, utc)
        assertEquals(expected, result)
    }

    @Test
    fun shiftDaysForward_wrapsSaturdayToSunday() {
        val shifted = ScheduleLogic.shiftDaysForward(setOf(Calendar.FRIDAY, Calendar.SATURDAY))
        assertEquals(setOf(Calendar.SATURDAY, Calendar.SUNDAY), shifted)
    }

    @Test
    fun isWithinHideWindow_sameDaySchedule() {
        val days = setOf(Calendar.MONDAY, Calendar.TUESDAY)
        // Monday 09:00 -> active (inclusive start)
        assertTrue(ScheduleLogic.isWithinHideWindow(9, 0, 17, 0, days, calMillis(2026, Calendar.DECEMBER, 21, 9, 0), utc))
        // Monday 12:30 -> active
        assertTrue(ScheduleLogic.isWithinHideWindow(9, 0, 17, 0, days, calMillis(2026, Calendar.DECEMBER, 21, 12, 30), utc))
        // Monday 17:00 -> inactive (exclusive end)
        assertFalse(ScheduleLogic.isWithinHideWindow(9, 0, 17, 0, days, calMillis(2026, Calendar.DECEMBER, 21, 17, 0), utc))
        // Wednesday 12:30 -> inactive (wrong day)
        assertFalse(ScheduleLogic.isWithinHideWindow(9, 0, 17, 0, days, calMillis(2026, Calendar.DECEMBER, 23, 12, 30), utc))
    }

    @Test
    fun isWithinHideWindow_overnightScheduleChecksPreviousDayAfterMidnight() {
        // Active Saturday night 22:00 -> Sunday morning 07:00
        val days = setOf(Calendar.SATURDAY)
        assertTrue(ScheduleLogic.isWithinHideWindow(22, 0, 7, 0, days, calMillis(2026, Calendar.DECEMBER, 19, 23, 15), utc))
        assertTrue(ScheduleLogic.isWithinHideWindow(22, 0, 7, 0, days, calMillis(2026, Calendar.DECEMBER, 20, 6, 59), utc))
        assertFalse(ScheduleLogic.isWithinHideWindow(22, 0, 7, 0, days, calMillis(2026, Calendar.DECEMBER, 20, 7, 0), utc))
        assertFalse(ScheduleLogic.isWithinHideWindow(22, 0, 7, 0, days, calMillis(2026, Calendar.DECEMBER, 19, 21, 59), utc))
    }

    @Test
    fun isWithinHideWindow_equalStartAndEndReturnsFalse() {
        val days = (1..7).toSet()
        assertFalse(ScheduleLogic.isWithinHideWindow(10, 0, 10, 0, days, calMillis(2026, Calendar.DECEMBER, 19, 10, 0), utc))
    }

    @Test
    fun formatTime12Hour_handlesMidnightNoonAndPadding() {
        assertEquals("12:00 AM", ScheduleLogic.formatTime12Hour(0, 0))
        assertEquals("12:05 PM", ScheduleLogic.formatTime12Hour(12, 5))
        assertEquals("10:30 PM", ScheduleLogic.formatTime12Hour(22, 30))
        assertEquals("7:09 AM", ScheduleLogic.formatTime12Hour(7, 9))
    }

    @Test
    fun to12HourPartsAndTo24Hour_roundTripAllEdgeCases() {
        assertEquals(ScheduleLogic.Time12Parts(12, 0, false), ScheduleLogic.to12HourParts(0, 0))
        assertEquals(ScheduleLogic.Time12Parts(12, 30, true), ScheduleLogic.to12HourParts(12, 30))
        assertEquals(ScheduleLogic.Time12Parts(10, 15, true), ScheduleLogic.to12HourParts(22, 15))
        assertEquals(ScheduleLogic.Time12Parts(7, 5, false), ScheduleLogic.to12HourParts(7, 5))

        assertEquals(0, ScheduleLogic.to24Hour(12, isPm = false))
        assertEquals(12, ScheduleLogic.to24Hour(12, isPm = true))
        assertEquals(22, ScheduleLogic.to24Hour(10, isPm = true))
        assertEquals(7, ScheduleLogic.to24Hour(7, isPm = false))
    }

    @Test
    fun formatRemainingDuration_formatsCompactly() {
        assertEquals("0m", ScheduleLogic.formatRemainingDuration(0))
        assertEquals("15m", ScheduleLogic.formatRemainingDuration(15 * 60_000L))
        assertEquals("1h", ScheduleLogic.formatRemainingDuration(60 * 60_000L))
        assertEquals("2h 30m", ScheduleLogic.formatRemainingDuration(150 * 60_000L))
        assertEquals("1m", ScheduleLogic.formatRemainingDuration(5_000L))
    }
}
