package com.cleanbar.hider.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class SeasonalEventTest {

    @Test
    fun `christmas window is Dec 20 through Dec 27 inclusive`() {
        assertEquals(SeasonalEvent.NONE, resolveSeasonalEvent(12, 19))
        assertEquals(SeasonalEvent.CHRISTMAS, resolveSeasonalEvent(12, 20))
        assertEquals(SeasonalEvent.CHRISTMAS, resolveSeasonalEvent(12, 24))
        assertEquals(SeasonalEvent.CHRISTMAS, resolveSeasonalEvent(12, 25))
        assertEquals(SeasonalEvent.CHRISTMAS, resolveSeasonalEvent(12, 27))
    }

    @Test
    fun `new year window is Dec 28 through Jan 5 inclusive`() {
        assertEquals(SeasonalEvent.NEW_YEAR, resolveSeasonalEvent(12, 28))
        assertEquals(SeasonalEvent.NEW_YEAR, resolveSeasonalEvent(12, 31))
        assertEquals(SeasonalEvent.NEW_YEAR, resolveSeasonalEvent(1, 1))
        assertEquals(SeasonalEvent.NEW_YEAR, resolveSeasonalEvent(1, 5))
        assertEquals(SeasonalEvent.NONE, resolveSeasonalEvent(1, 6))
    }

    @Test
    fun `republic day window is Jan 24 through Jan 27 inclusive`() {
        assertEquals(SeasonalEvent.NONE, resolveSeasonalEvent(1, 23))
        assertEquals(SeasonalEvent.REPUBLIC_DAY, resolveSeasonalEvent(1, 24))
        assertEquals(SeasonalEvent.REPUBLIC_DAY, resolveSeasonalEvent(1, 26))
        assertEquals(SeasonalEvent.REPUBLIC_DAY, resolveSeasonalEvent(1, 27))
        assertEquals(SeasonalEvent.NONE, resolveSeasonalEvent(1, 28))
    }

    @Test
    fun `inactive in all other months`() {
        assertEquals(SeasonalEvent.NONE, resolveSeasonalEvent(1, 15))
        assertEquals(SeasonalEvent.NONE, resolveSeasonalEvent(2, 14))
        assertEquals(SeasonalEvent.NONE, resolveSeasonalEvent(6, 25))
        assertEquals(SeasonalEvent.NONE, resolveSeasonalEvent(11, 25))
    }
}
