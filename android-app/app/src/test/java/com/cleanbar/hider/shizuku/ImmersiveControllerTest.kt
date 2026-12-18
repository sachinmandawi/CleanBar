package com.cleanbar.hider.shizuku

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImmersiveControllerTest {

    @Test
    fun buildDisableFlagArg_respectsHideClockToggle() {
        assertEquals("system-icons clock notification-icons", ImmersiveController.buildDisableFlagArg(hideClock = true))
        assertEquals("system-icons notification-icons", ImmersiveController.buildDisableFlagArg(hideClock = false))
    }

    @Test
    fun buildIconBlacklist_returnsNullWhenKeepIconsInShadeEnabled() {
        assertNull(ImmersiveController.buildIconBlacklist(hideClock = true, keepIconsInShade = true))
        assertNull(ImmersiveController.buildIconBlacklist(hideClock = false, keepIconsInShade = true))
    }

    @Test
    fun buildIconBlacklist_excludesClockWhenHideClockDisabled() {
        val withClock = ImmersiveController.buildIconBlacklist(hideClock = true, keepIconsInShade = false)
        assertNotNull(withClock)
        assertTrue(withClock!!.contains("clock"))
        assertTrue(withClock.contains("time"))
        assertTrue(withClock.contains("wifi"))
        assertTrue(withClock.contains("bluetooth"))

        val withoutClock = ImmersiveController.buildIconBlacklist(hideClock = false, keepIconsInShade = false)
        assertNotNull(withoutClock)
        val slots = withoutClock!!.split(",").toSet()
        assertFalse(slots.contains("clock"))
        assertFalse(slots.contains("time"))
        assertTrue(slots.contains("wifi"))
        assertTrue(slots.contains("battery"))
    }

    @Test
    fun buildHideCommand_quietModeDoesNotSendNoneFirst() {
        val cmd = ImmersiveController.buildHideCommand(
            hideClock = true,
            keepIconsInShade = true,
            resetFirst = false,
            refreshPolicy = false,
            exitDemo = false
        )
        assertFalse(cmd.contains("send-disable-flag none"))
        assertFalse(cmd.contains("com.android.systemui.demo"))
        assertTrue(cmd.contains("cmd statusbar send-disable-flag system-icons clock notification-icons"))
        assertTrue(cmd.contains("settings put global policy_control immersive.status=*"))
        assertTrue(cmd.contains("settings delete secure icon_blacklist"))
    }

    @Test
    fun buildHideCommand_atomicResetOrdersNoneBeforeFlags() {
        val cmd = ImmersiveController.buildHideCommand(
            hideClock = true,
            keepIconsInShade = true,
            resetFirst = true,
            refreshPolicy = true,
            exitDemo = false
        )
        val noneIdx = cmd.indexOf("send-disable-flag none")
        val applyIdx = cmd.indexOf("send-disable-flag system-icons clock notification-icons")
        val clearPolicyIdx = cmd.indexOf("policy_control \"\"")
        val setPolicyIdx = cmd.indexOf("policy_control immersive.status=*")
        assertTrue(noneIdx in 0 until applyIdx)
        assertTrue(clearPolicyIdx in 0 until setPolicyIdx)
    }

    @Test
    fun buildHideCommand_legacyBlacklistSetsSlots() {
        val cmd = ImmersiveController.buildHideCommand(
            hideClock = true,
            keepIconsInShade = false,
            resetFirst = false
        )
        assertTrue(cmd.contains("settings put secure icon_blacklist"))
        assertTrue(cmd.contains("wifi"))
        assertTrue(cmd.contains("bluetooth"))
    }

    @Test
    fun buildResetCommand_clearsPolicyBlacklistAndFlags() {
        val cmd = ImmersiveController.buildResetCommand()
        assertTrue(cmd.contains("settings delete global policy_control"))
        assertTrue(cmd.contains("settings delete secure icon_blacklist"))
        assertTrue(cmd.contains("settings delete system icon_blacklist"))
        assertTrue(cmd.contains("settings delete global icon_blacklist"))
        assertTrue(cmd.contains("cmd statusbar send-disable-flag none"))
        assertTrue(cmd.contains("cmd statusbar send-disable-flag-2 none"))
        assertTrue(cmd.contains("com.android.systemui.demo"))
    }

    @Test
    fun parseIsDisabledFlagActive_handlesRealDumpsysFormats() {
        // Real output from Issue #8 (vivo X300 Pro OriginOS 7) and Issue #9 (Samsung SM-A236B)
        assertTrue(ImmersiveController.parseIsDisabledFlagActive("mDisabled1=0x920000;     mDisabled2=0x0"))
        assertTrue(ImmersiveController.parseIsDisabledFlagActive("mDisabled1=0x800000")) // clock only
        assertTrue(ImmersiveController.parseIsDisabledFlagActive("mDisabled1=0x100000")) // system info only
        assertTrue(ImmersiveController.parseIsDisabledFlagActive("mDisabled1=0x00020000")) // notif icons only
        assertTrue(ImmersiveController.parseIsDisabledFlagActive("mDisabled1 = 0X920000"))
        assertFalse(ImmersiveController.parseIsDisabledFlagActive("mDisabled1=0x0"))
        assertFalse(ImmersiveController.parseIsDisabledFlagActive("mDisabled1=0x00010000")) // unrelated bit
        assertFalse(ImmersiveController.parseIsDisabledFlagActive(""))
    }

    @Test
    fun parseIsHiddenState_detectsDisabledFlagEvenWithoutPolicyOrBlacklist() {
        assertTrue(
            ImmersiveController.parseIsHiddenState(
                policyControl = "null",
                secureBlacklist = "null",
                statusBarDump = "mDisabled1=0x920000"
            )
        )
        assertTrue(
            ImmersiveController.parseIsHiddenState(
                policyControl = "immersive.status=*",
                secureBlacklist = "",
                statusBarDump = "mDisabled1=0x0"
            )
        )
        assertTrue(
            ImmersiveController.parseIsHiddenState(
                policyControl = "",
                secureBlacklist = "battery,wifi,clock",
                statusBarDump = "mDisabled1=0x0"
            )
        )
        assertFalse(
            ImmersiveController.parseIsHiddenState(
                policyControl = "null",
                secureBlacklist = "null",
                statusBarDump = "mDisabled1=0x0"
            )
        )
    }

    @Test
    fun buildPolicyRefreshOnlyCommand_doesNotResetDisableFlags() {
        val cmd = ImmersiveController.buildPolicyRefreshOnlyCommand()
        assertFalse(cmd.contains("send-disable-flag"))
        assertTrue(cmd.contains("policy_control \"\""))
        assertTrue(cmd.contains("policy_control immersive.status=*"))
    }

    @Test
    fun parseIsShadeOpen_detectsShadeFocusAndExpandedFlags() {
        assertTrue(
            ImmersiveController.parseIsShadeOpen(
                "mCurrentFocus=Window{abc123 u0 NotificationShade}"
            )
        )
        assertTrue(
            ImmersiveController.parseIsShadeOpen(
                "mCurrentFocus=Window{abc123 u0 QuickSettings}"
            )
        )
        // Transient StatusBar window alone must NOT trigger false shade-closed flickers
        assertFalse(
            ImmersiveController.parseIsShadeOpen(
                "mCurrentFocus=Window{abc123 u0 StatusBar}"
            )
        )
        assertTrue(
            ImmersiveController.parseIsShadeOpen(
                "mCurrentFocus=Window{abc u0 com.android.chrome/Main}\nmExpandedVisible=true"
            )
        )
        assertTrue(ImmersiveController.parseIsShadeOpen("panelExpanded=true"))
        assertFalse(
            ImmersiveController.parseIsShadeOpen(
                "mCurrentFocus=Window{abc123 u0 com.android.chrome/com.google.android.apps.chrome.Main}\nmExpandedVisible=false"
            )
        )
    }
}
