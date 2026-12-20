package com.cleanbar.hider.util

import com.cleanbar.hider.shizuku.ImmersiveController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppRulesTest {

    @Test
    fun parseAppRules_roundTripsValidEntries() {
        val rules = mapOf(
            "com.google.android.youtube" to AppRuleMode.HIDE,
            "com.android.camera" to AppRuleMode.SHOW
        )
        val serialized = PreferencesHelper.serializeAppRules(rules)
        assertEquals(2, serialized.size)
        assertTrue(serialized.contains("com.google.android.youtube|HIDE"))
        assertTrue(serialized.contains("com.android.camera|SHOW"))
        assertEquals(rules, PreferencesHelper.parseAppRules(serialized))
    }

    @Test
    fun parseAppRules_ignoresMalformedEntries() {
        val parsed = PreferencesHelper.parseAppRules(
            setOf(
                "com.example.app|HIDE",
                "no-separator",
                "|HIDE",
                "com.example.other|NOT_A_MODE",
                "com.example.third|SHOW|extra",
                "  com.example.spaced  |  SHOW  "
            )
        )
        assertEquals(2, parsed.size)
        assertEquals(AppRuleMode.HIDE, parsed["com.example.app"])
        assertEquals(AppRuleMode.SHOW, parsed["com.example.spaced"])
    }

    @Test
    fun serializeAppRules_emptyMapProducesEmptySet() {
        assertTrue(PreferencesHelper.serializeAppRules(emptyMap()).isEmpty())
        assertTrue(PreferencesHelper.parseAppRules(emptySet()).isEmpty())
    }

    @Test
    fun parseForegroundPackage_extractsPackageFromWindowFocus() {
        val output = "  mCurrentFocus=Window{2f8a3b1 u0 com.android.settings/com.android.settings.SettingsActivity}"
        assertEquals("com.android.settings", ImmersiveController.parseForegroundPackage(output))
    }

    @Test
    fun parseForegroundPackage_returnsNullWhenNoFocusLine() {
        assertNull(ImmersiveController.parseForegroundPackage("  mFocusedApp=null"))
    }

    @Test
    fun parseForegroundPackage_handlesSystemUiFocus() {
        val output = "mCurrentFocus=Window{abc u0 com.android.systemui/com.android.systemui.shade.NotificationShadeWindowView}"
        assertEquals("com.android.systemui", ImmersiveController.parseForegroundPackage(output))
    }
}
