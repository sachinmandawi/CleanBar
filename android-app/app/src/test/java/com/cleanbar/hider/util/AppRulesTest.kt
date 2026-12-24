package com.cleanbar.hider.util

import com.cleanbar.hider.service.KeepAliveService
import com.cleanbar.hider.shizuku.ImmersiveController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun inferGlobalMode_detectsLegacyRuleSets() {
        assertEquals(
            AppRulesGlobalMode.SELECTED_ONLY,
            PreferencesHelper.inferGlobalMode(
                mapOf("com.youtube" to AppRuleMode.HIDE),
                targetHidden = false
            )
        )
        assertEquals(
            AppRulesGlobalMode.ALL_EXCEPT,
            PreferencesHelper.inferGlobalMode(
                mapOf("com.bank" to AppRuleMode.SHOW),
                targetHidden = false
            )
        )
        assertEquals(
            AppRulesGlobalMode.ALL_EXCEPT,
            PreferencesHelper.inferGlobalMode(
                mapOf("com.youtube" to AppRuleMode.HIDE, "com.bank" to AppRuleMode.SHOW),
                targetHidden = true
            )
        )
        assertEquals(
            AppRulesGlobalMode.SELECTED_ONLY,
            PreferencesHelper.inferGlobalMode(
                mapOf("com.youtube" to AppRuleMode.HIDE, "com.bank" to AppRuleMode.SHOW),
                targetHidden = false
            )
        )
        assertEquals(
            AppRulesGlobalMode.SELECTED_ONLY,
            PreferencesHelper.inferGlobalMode(emptyMap(), targetHidden = true)
        )
    }

    @Test
    fun getSelectedPackagesForMode_avoidsInvertingMixedLegacyRules() {
        val mixed = mapOf(
            "com.youtube" to AppRuleMode.HIDE,
            "com.bank" to AppRuleMode.SHOW
        )
        assertEquals(
            setOf("com.youtube"),
            PreferencesHelper.getSelectedPackagesForMode(
                mixed,
                AppRulesGlobalMode.SELECTED_ONLY,
                hasExplicitMode = false
            )
        )
        assertEquals(
            setOf("com.bank"),
            PreferencesHelper.getSelectedPackagesForMode(
                mixed,
                AppRulesGlobalMode.ALL_EXCEPT,
                hasExplicitMode = false
            )
        )
        assertEquals(
            setOf("com.youtube", "com.bank"),
            PreferencesHelper.getSelectedPackagesForMode(
                mixed,
                AppRulesGlobalMode.SELECTED_ONLY,
                hasExplicitMode = true
            )
        )
    }

    @Test
    fun evaluateAppRule_selectedOnlyHidesOnlyPickedApps() {
        val picked = setOf("com.youtube", "com.netflix")
        assertEquals(
            AppRuleDecision.HIDE,
            PreferencesHelper.evaluateAppRule(
                "com.youtube",
                rulesEnabled = true,
                mode = AppRulesGlobalMode.SELECTED_ONLY,
                selectedPackages = picked
            )
        )
        assertEquals(
            AppRuleDecision.DEFAULT,
            PreferencesHelper.evaluateAppRule(
                "com.whatsapp",
                rulesEnabled = true,
                mode = AppRulesGlobalMode.SELECTED_ONLY,
                selectedPackages = picked
            )
        )
    }

    @Test
    fun evaluateAppRule_allExceptShowsPickedAndHidesOthers() {
        val picked = setOf("com.android.camera", "com.bank")
        assertEquals(
            AppRuleDecision.SHOW,
            PreferencesHelper.evaluateAppRule(
                "com.android.camera",
                rulesEnabled = true,
                mode = AppRulesGlobalMode.ALL_EXCEPT,
                selectedPackages = picked
            )
        )
        assertEquals(
            AppRuleDecision.HIDE,
            PreferencesHelper.evaluateAppRule(
                "com.google.android.youtube",
                rulesEnabled = true,
                mode = AppRulesGlobalMode.ALL_EXCEPT,
                selectedPackages = picked
            )
        )
    }

    @Test
    fun evaluateAppRule_disabledOrEmptyReturnsDefault() {
        assertEquals(
            AppRuleDecision.DEFAULT,
            PreferencesHelper.evaluateAppRule(
                "com.youtube",
                rulesEnabled = false,
                mode = AppRulesGlobalMode.ALL_EXCEPT,
                selectedPackages = setOf("com.camera")
            )
        )
        assertEquals(
            AppRuleDecision.DEFAULT,
            PreferencesHelper.evaluateAppRule(
                "com.youtube",
                rulesEnabled = true,
                mode = AppRulesGlobalMode.ALL_EXCEPT,
                selectedPackages = emptySet()
            )
        )
    }

    @Test
    fun evaluateAppRuleDecision_preservesMixedLegacyRulesUntilNormalized() {
        val mixed = mapOf(
            "com.youtube" to AppRuleMode.HIDE,
            "com.bank" to AppRuleMode.SHOW
        )
        assertEquals(
            AppRuleDecision.HIDE,
            PreferencesHelper.evaluateAppRuleDecision(
                "com.youtube",
                rulesEnabled = true,
                mode = AppRulesGlobalMode.SELECTED_ONLY,
                hasExplicitMode = false,
                rules = mixed
            )
        )
        assertEquals(
            AppRuleDecision.SHOW,
            PreferencesHelper.evaluateAppRuleDecision(
                "com.bank",
                rulesEnabled = true,
                mode = AppRulesGlobalMode.SELECTED_ONLY,
                hasExplicitMode = false,
                rules = mixed
            )
        )
        assertEquals(
            AppRuleDecision.DEFAULT,
            PreferencesHelper.evaluateAppRuleDecision(
                "com.settings",
                rulesEnabled = true,
                mode = AppRulesGlobalMode.SELECTED_ONLY,
                hasExplicitMode = false,
                rules = mixed
            )
        )
    }

    @Test
    fun shouldKeepAlive_keepsServiceForActiveRulesEvenWhenGlobalHideOff() {
        assertFalse(
            PreferencesHelper.shouldKeepAlive(
                persistentMode = false,
                targetHidden = false,
                appRulesEnabled = false,
                hasRules = true
            )
        )
        assertFalse(
            PreferencesHelper.shouldKeepAlive(
                persistentMode = false,
                targetHidden = false,
                appRulesEnabled = true,
                hasRules = false
            )
        )
        assertTrue(
            PreferencesHelper.shouldKeepAlive(
                persistentMode = false,
                targetHidden = false,
                appRulesEnabled = true,
                hasRules = true
            )
        )
        assertTrue(
            PreferencesHelper.shouldKeepAlive(
                persistentMode = true,
                targetHidden = true,
                appRulesEnabled = false,
                hasRules = false
            )
        )
        assertFalse(
            PreferencesHelper.shouldKeepAlive(
                persistentMode = true,
                targetHidden = false,
                appRulesEnabled = false,
                hasRules = false
            )
        )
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

    @Test
    fun shouldStopIdleService_staysAliveForPendingTransition() {
        assertTrue(KeepAliveService.shouldStopIdleService(cleanupFailed = false, shouldKeepAlive = false, hasPendingTransition = false))
        assertFalse(KeepAliveService.shouldStopIdleService(cleanupFailed = false, shouldKeepAlive = false, hasPendingTransition = true))
        assertFalse(KeepAliveService.shouldStopIdleService(cleanupFailed = false, shouldKeepAlive = true, hasPendingTransition = false))
        assertFalse(KeepAliveService.shouldStopIdleService(cleanupFailed = true, shouldKeepAlive = false, hasPendingTransition = false))
    }

    @Test
    fun sanitizeAnimScale_clampsFiniteAndRejectsNonFinite() {
        assertNull(PreferencesHelper.sanitizeAnimScale(Double.NaN))
        assertNull(PreferencesHelper.sanitizeAnimScale(Double.POSITIVE_INFINITY))
        assertNull(PreferencesHelper.sanitizeAnimScale(Double.NEGATIVE_INFINITY))
        assertEquals(0f, PreferencesHelper.sanitizeAnimScale(-3.0)!!, 0.001f)
        assertEquals(10f, PreferencesHelper.sanitizeAnimScale(42.0)!!, 0.001f)
        assertEquals(0.5f, PreferencesHelper.sanitizeAnimScale(0.5)!!, 0.001f)
    }

    @Test
    fun isNewerVersion_handlesPrefixAndPrereleaseSuffixes() {
        assertTrue(UpdateChecker.isNewerVersion("v1.14.1", "1.14.0"))
        assertTrue(UpdateChecker.isNewerVersion("v2.0", "1.14.9"))
        assertFalse(UpdateChecker.isNewerVersion("v1.14.0", "1.14.0"))
        assertFalse(UpdateChecker.isNewerVersion("v1.13.9", "1.14.0"))
        assertTrue(UpdateChecker.isNewerVersion("v1.14.1-rc1", "1.14.0"))
        assertFalse(UpdateChecker.isNewerVersion("v1.14.0-rc1", "1.14.0"))
    }

    @Test
    fun shouldKeepNotificationActionSticky_preservesActiveWatchers() {
        assertTrue(
            KeepAliveService.shouldKeepNotificationActionSticky(
                action = "com.cleanbar.hider.action.NOTI_SHOW_BAR",
                appRulesActive = true,
                persistentGlobalHide = true,
                hasPendingTransition = false
            )
        )
        assertFalse(
            KeepAliveService.shouldKeepNotificationActionSticky(
                action = "com.cleanbar.hider.action.NOTI_SHOW_BAR",
                appRulesActive = false,
                persistentGlobalHide = true,
                hasPendingTransition = false
            )
        )
        assertTrue(
            KeepAliveService.shouldKeepNotificationActionSticky(
                action = "com.cleanbar.hider.action.NOTI_PAUSE_RULES",
                appRulesActive = true,
                persistentGlobalHide = true,
                hasPendingTransition = false
            )
        )
        assertFalse(
            KeepAliveService.shouldKeepNotificationActionSticky(
                action = "com.cleanbar.hider.action.NOTI_STOP_ALL",
                appRulesActive = true,
                persistentGlobalHide = true,
                hasPendingTransition = true
            )
        )
    }
}
