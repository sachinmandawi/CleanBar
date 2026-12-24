package com.cleanbar.hider.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChristmasSeasonTest {

    @Test
    fun `active strictly from Dec 20 through Dec 27 inclusive`() {
        assertFalse(isChristmasSeason(12, 19))
        assertTrue(isChristmasSeason(12, 20))
        assertTrue(isChristmasSeason(12, 24))
        assertTrue(isChristmasSeason(12, 25))
        assertTrue(isChristmasSeason(12, 27))
        assertFalse(isChristmasSeason(12, 28))
        assertFalse(isChristmasSeason(12, 31))
    }

    @Test
    fun `inactive in all other months`() {
        assertFalse(isChristmasSeason(1, 1))
        assertFalse(isChristmasSeason(1, 25))
        assertFalse(isChristmasSeason(6, 25))
        assertFalse(isChristmasSeason(11, 25))
    }
}
