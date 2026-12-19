package com.sachinmandawi.themes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeCatalogTest {

    @Test
    fun catalogHasExpectedCounts() {
        assertEquals(15, ThemeCatalog.lightThemes.size)
        assertEquals(29, ThemeCatalog.darkThemes.size)
        assertEquals(44, ThemeCatalog.all.size)
        assertEquals(18, ThemeCatalog.all.count { it.hasArt })
    }

    @Test
    fun allThemeIdsAreUniqueAndHaveMatchingArtwork() {
        val ids = ThemeCatalog.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        for (spec in ThemeCatalog.all) {
            assertEquals("Artwork mismatch for ${spec.id}", spec.hasArt, themeHasArt(spec.id))
            val palette = spec.toThemePalette()
            assertEquals(spec.dark, palette.isDark)
            assertNotNull(spec.toColorScheme())
        }
    }

    @Test
    fun sakuraIsDefaultLightTheme() {
        assertEquals("sakura", ThemeCatalog.LIGHT_DEFAULT)
        assertTrue(ThemeCatalog.find("sakura")?.isDefault == true)
        assertTrue(ThemeCatalog.find("antigem_light")?.isDefault == false)
        assertEquals(ThemeMode.LIGHT, ThemeSelection().mode)
        assertEquals("sakura", ThemeSelection().lightThemeId)
    }

    @Test
    fun resolveForFallsBackToDefaultForWrongBrightness() {
        val resolvedDark = ThemeCatalog.resolveFor("sakura", dark = true)
        assertTrue(resolvedDark.dark)
        assertEquals(ThemeCatalog.DARK_DEFAULT, resolvedDark.id)

        val resolvedLight = ThemeCatalog.resolveFor("discord", dark = false)
        assertTrue(!resolvedLight.dark)
        assertEquals("sakura", resolvedLight.id)
    }
}
