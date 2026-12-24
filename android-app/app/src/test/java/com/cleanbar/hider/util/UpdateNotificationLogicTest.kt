package com.cleanbar.hider.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateNotificationLogicTest {

    private val twelveHoursMs = 12L * 60L * 60L * 1000L

    @Test
    fun updateCheckIntervalIsTwelveHours() {
        assertEquals(twelveHoursMs, UpdateNotificationHelper.UPDATE_CHECK_INTERVAL_MS)
    }

    @Test
    fun shouldCheckForUpdate_respectsEnabledFlag() {
        assertFalse(UpdateNotificationHelper.shouldCheckForUpdate(nowMs = 1_000_000L, lastCheckMs = 0L, enabled = false))
        assertFalse(UpdateNotificationHelper.shouldCheckForUpdate(nowMs = twelveHoursMs * 2, lastCheckMs = 1L, enabled = false))
    }

    @Test
    fun shouldCheckForUpdate_checksWhenNeverCheckedOrIntervalElapsed() {
        assertTrue(UpdateNotificationHelper.shouldCheckForUpdate(nowMs = 1_000L, lastCheckMs = 0L, enabled = true))
        val base = 1_700_000_000_000L
        assertFalse(UpdateNotificationHelper.shouldCheckForUpdate(nowMs = base + twelveHoursMs - 1L, lastCheckMs = base, enabled = true))
        assertTrue(UpdateNotificationHelper.shouldCheckForUpdate(nowMs = base + twelveHoursMs, lastCheckMs = base, enabled = true))
        assertTrue(UpdateNotificationHelper.shouldCheckForUpdate(nowMs = base + twelveHoursMs + 60_000L, lastCheckMs = base, enabled = true))
    }

    @Test
    fun shouldCheckForUpdate_checksIfClockMovesBackward() {
        val base = 1_700_000_000_000L
        assertTrue(UpdateNotificationHelper.shouldCheckForUpdate(nowMs = base - 10_000L, lastCheckMs = base, enabled = true))
    }

    @Test
    fun shouldNotifyForVersion_respectsEnabledAndBlankTags() {
        assertFalse(UpdateNotificationHelper.shouldNotifyForVersion("v1.15.0", "1.14.5", null, enabled = false))
        assertFalse(UpdateNotificationHelper.shouldNotifyForVersion("", "1.14.5", null, enabled = true))
        assertFalse(UpdateNotificationHelper.shouldNotifyForVersion("   ", "1.14.5", null, enabled = true))
    }

    @Test
    fun shouldNotifyForVersion_onlyNotifiesOnceForNewerVersions() {
        assertFalse(UpdateNotificationHelper.shouldNotifyForVersion("v1.14.5", "1.14.5", null, enabled = true))
        assertFalse(UpdateNotificationHelper.shouldNotifyForVersion("v1.14.4", "1.14.5", null, enabled = true))
        assertTrue(UpdateNotificationHelper.shouldNotifyForVersion("v1.14.6", "1.14.5", null, enabled = true))
        assertFalse(UpdateNotificationHelper.shouldNotifyForVersion("v1.14.6", "1.14.5", "v1.14.6", enabled = true))
        assertFalse(UpdateNotificationHelper.shouldNotifyForVersion("v1.14.6", "1.14.5", "1.14.6", enabled = true))
        assertTrue(UpdateNotificationHelper.shouldNotifyForVersion("v1.15.0", "1.14.5", "v1.14.6", enabled = true))
    }

    @Test
    fun computeDownloadPercent_handlesBoundsAndZeroTotal() {
        assertEquals(0, UpdateNotificationHelper.computeDownloadPercent(500L, 0L))
        assertEquals(0, UpdateNotificationHelper.computeDownloadPercent(500L, -10L))
        assertEquals(50, UpdateNotificationHelper.computeDownloadPercent(500L, 1_000L))
        assertEquals(100, UpdateNotificationHelper.computeDownloadPercent(1_200L, 1_000L))
        assertEquals(0, UpdateNotificationHelper.computeDownloadPercent(-5L, 1_000L))
    }
}
