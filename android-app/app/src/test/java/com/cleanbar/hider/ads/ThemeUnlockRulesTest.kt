package com.cleanbar.hider.ads

import com.sachinmandawi.themes.ThemeCatalog
import com.sachinmandawi.themes.ThemeMode
import com.sachinmandawi.themes.ThemeSelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeUnlockRulesTest {

    @Test
    fun onlySakuraIsUnlockedByDefault() {
        val unlocked = ThemeUnlockRules.normalizeUnlocked(emptySet())
        assertEquals(setOf("sakura"), unlocked)
        assertTrue(ThemeUnlockRules.isThemeUnlocked("sakura", unlocked))
        assertFalse(ThemeUnlockRules.isThemeUnlocked("discord", unlocked))
        assertFalse(ThemeUnlockRules.isThemeUnlocked("antigem_light", unlocked))
        assertFalse(ThemeUnlockRules.hasAnyDarkUnlocked(unlocked))
        assertFalse(ThemeUnlockRules.isMaterialUnlocked(unlocked))
        assertEquals(1, ThemeUnlockRules.unlockedCatalogCount(unlocked))
    }

    @Test
    fun lockedSelectionsSafelyFallBackToSakuraLight() {
        val locked = ThemeUnlockRules.normalizeUnlocked(emptySet())
        val savedDark = ThemeSelection(mode = ThemeMode.DARK, lightThemeId = "sunny_sky", darkThemeId = "obsidian")
        val resolved = ThemeUnlockRules.resolveSafeSelection(savedDark, locked)
        assertEquals(ThemeMode.LIGHT, resolved.mode)
        assertEquals("sakura", resolved.lightThemeId)
    }

    @Test
    fun unlockingDarkThemeEnablesDarkAndAutoModes() {
        val unlocked = ThemeUnlockRules.normalizeUnlocked(setOf("starry_night"))
        assertTrue(ThemeUnlockRules.hasAnyDarkUnlocked(unlocked))
        assertEquals(2, ThemeUnlockRules.unlockedCatalogCount(unlocked))

        val savedAuto = ThemeSelection(mode = ThemeMode.SYSTEM, lightThemeId = "sakura", darkThemeId = "discord")
        val resolved = ThemeUnlockRules.resolveSafeSelection(savedAuto, unlocked)
        assertEquals(ThemeMode.SYSTEM, resolved.mode)
        assertEquals("starry_night", resolved.darkThemeId)
    }

    @Test
    fun materialUnlockDoesNotInflateCatalogThemeCount() {
        val unlocked = ThemeUnlockRules.normalizeUnlocked(setOf(ThemeUnlockRules.MATERIAL_UNLOCK_ID))
        assertTrue(ThemeUnlockRules.isMaterialUnlocked(unlocked))
        assertEquals(1, ThemeUnlockRules.unlockedCatalogCount(unlocked))
        assertEquals(44, ThemeCatalog.all.size)
    }

    @Test
    fun materialModeFallsBackToLightWhenUnsupported() {
        val unlocked = ThemeUnlockRules.normalizeUnlocked(setOf(ThemeUnlockRules.MATERIAL_UNLOCK_ID))
        val savedMaterial = ThemeSelection(mode = ThemeMode.MATERIAL, lightThemeId = "sakura", darkThemeId = "discord")
        assertEquals(
            ThemeMode.MATERIAL,
            ThemeUnlockRules.resolveSafeSelection(savedMaterial, unlocked, supportsMaterial = true).mode
        )
        assertEquals(
            ThemeMode.LIGHT,
            ThemeUnlockRules.resolveSafeSelection(savedMaterial, unlocked, supportsMaterial = false).mode
        )
    }

    @Test
    fun isValidUnlockIdRejectsUnknownIds() {
        assertTrue(ThemeUnlockRules.isValidUnlockId("sakura"))
        assertTrue(ThemeUnlockRules.isValidUnlockId(ThemeUnlockRules.MATERIAL_UNLOCK_ID))
        assertFalse(ThemeUnlockRules.isValidUnlockId("not_a_real_theme"))
        assertFalse(ThemeUnlockRules.isValidUnlockId(""))
    }
}
