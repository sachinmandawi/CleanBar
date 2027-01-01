package com.cleanbar.hider.shizuku

import com.cleanbar.hider.service.KeepAliveService
import com.cleanbar.hider.util.PreferencesHelper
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
        // Fail-closed: unreadable blacklist (null existing) -> untouched.
        assertFalse(cmd.contains("icon_blacklist"))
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
            resetFirst = false,
            existingBlacklists = mapOf(
                "secure" to "null", "system" to "null", "global" to "null"
            )
        )
        assertTrue(cmd.contains("settings put secure icon_blacklist"))
        assertTrue(cmd.contains("wifi"))
        assertTrue(cmd.contains("bluetooth"))
    }

    @Test
    fun buildResetCommand_clearsPolicyBlacklistAndFlags() {
        // No existing lists supplied (unreadable): policy + flags reset,
        // blacklist left untouched (fail-closed, never wipe blind).
        val cmd = ImmersiveController.buildResetCommand()
        assertTrue(cmd.contains("settings delete global policy_control"))
        assertFalse(cmd.contains("icon_blacklist"))
        assertTrue(cmd.contains("cmd statusbar send-disable-flag none"))
        assertTrue(cmd.contains("cmd statusbar send-disable-flag-2 none"))
        assertTrue(cmd.contains("com.android.systemui.demo"))

        // Readable empty lists: namespaces are deleted as before.
        val cmd2 = ImmersiveController.buildResetCommand(
            existingBlacklists = mapOf(
                "secure" to "null", "system" to "null", "global" to "null"
            )
        )
        assertTrue(cmd2.contains("settings delete secure icon_blacklist"))
        assertTrue(cmd2.contains("settings delete system icon_blacklist"))
        assertTrue(cmd2.contains("settings delete global icon_blacklist"))
        assertTrue(cmd2.contains("exit \$_rc"))
        assertTrue(cmd2.contains("send-disable-flag none || _rc=1"))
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

    @Test
    fun buildDisableFlagArg_allGroupCombinations() {
        assertEquals(
            "clock",
            ImmersiveController.buildDisableFlagArg(hideClock = true, hideSystemIcons = false, hideNotificationIcons = false)
        )
        assertEquals(
            "system-icons",
            ImmersiveController.buildDisableFlagArg(hideClock = false, hideSystemIcons = true, hideNotificationIcons = false)
        )
        assertEquals(
            "notification-icons",
            ImmersiveController.buildDisableFlagArg(hideClock = false, hideSystemIcons = false, hideNotificationIcons = true)
        )
        assertEquals(
            "clock notification-icons",
            ImmersiveController.buildDisableFlagArg(hideClock = true, hideSystemIcons = false, hideNotificationIcons = true)
        )
        assertEquals(
            "system-icons notification-icons",
            ImmersiveController.buildDisableFlagArg(hideClock = false, hideSystemIcons = true, hideNotificationIcons = true)
        )
        assertEquals(
            "none",
            ImmersiveController.buildDisableFlagArg(hideClock = false, hideSystemIcons = false, hideNotificationIcons = false)
        )
        assertEquals(
            "system-icons clock notification-icons",
            ImmersiveController.buildDisableFlagArg(hideClock = true, hideSystemIcons = true, hideNotificationIcons = true)
        )
    }

    @Test
    fun buildDisableFlagMask_matchesStatusBarBits() {
        assertEquals(0x920000, ImmersiveController.buildDisableFlagMask(true, true, true))
        assertEquals(0x800000, ImmersiveController.buildDisableFlagMask(true, false, false))
        assertEquals(0x100000, ImmersiveController.buildDisableFlagMask(false, true, false))
        assertEquals(0x20000, ImmersiveController.buildDisableFlagMask(false, false, true))
        assertEquals(0, ImmersiveController.buildDisableFlagMask(false, false, false))
    }

    @Test
    fun buildHideCommand_partialModeClearsPolicyAndSkipsImmersive() {
        val clockOnly = ImmersiveController.buildHideCommand(
            hideClock = true,
            keepIconsInShade = true,
            resetFirst = false,
            hideSystemIcons = false,
            hideNotificationIcons = false
        )
        assertTrue(clockOnly.contains("cmd statusbar send-disable-flag clock"))
        assertFalse(clockOnly.contains("system-icons"))
        assertFalse(clockOnly.contains("immersive.status=*"))
        assertTrue(clockOnly.contains("policy_control \"\""))

        val notifOnly = ImmersiveController.buildHideCommand(
            hideClock = false,
            keepIconsInShade = true,
            resetFirst = false,
            hideSystemIcons = false,
            hideNotificationIcons = true
        )
        assertTrue(notifOnly.contains("cmd statusbar send-disable-flag notification-icons"))
        assertFalse(notifOnly.contains("system-icons"))
        assertFalse(notifOnly.contains("immersive.status=*"))
    }

    @Test
    fun buildHideCommand_fullModeStillSetsImmersivePolicy() {
        val cmd = ImmersiveController.buildHideCommand(
            hideClock = true,
            keepIconsInShade = true,
            resetFirst = false,
            hideSystemIcons = true,
            hideNotificationIcons = true
        )
        assertTrue(cmd.contains("cmd statusbar send-disable-flag system-icons clock notification-icons"))
        assertTrue(cmd.contains("settings put global policy_control immersive.status=*"))
    }

    @Test
    fun parseDisabledMask_extractsOnlyCleanBarBits() {
        assertEquals(0x920000, ImmersiveController.parseDisabledMask("mDisabled1=0x920000"))
        assertEquals(
            0x820000,
            ImmersiveController.parseDisabledMask("mDisabled1=0x800000\nmDisabled1=0x20000")
        )
        assertEquals(0, ImmersiveController.parseDisabledMask("mDisabled1=0x12F0"))
        assertEquals(0, ImmersiveController.parseDisabledMask(""))
    }

    @Test
    fun buildHideCommand_keepShadePreservesQuickStarSlots() {
        // QuickStar hid only VPN. A keep-shade hide must not wipe it.
        val cmd = ImmersiveController.buildHideCommand(
            hideClock = true,
            keepIconsInShade = true,
            resetFirst = false,
            existingBlacklists = mapOf(
                "secure" to "vpn",
                "system" to "vpn",
                "global" to "null"
            )
        )
        assertTrue(cmd.contains("settings put secure icon_blacklist \"vpn\""))
        assertTrue(cmd.contains("settings put system icon_blacklist \"vpn\""))
        assertFalse(cmd.contains("settings delete secure icon_blacklist"))
        assertFalse(cmd.contains("settings delete system icon_blacklist"))
        assertTrue(cmd.contains("settings delete global icon_blacklist"))
    }

    @Test
    fun buildHideCommand_mergesUserSlotsWithCleanBarSlots() {
        val cmd = ImmersiveController.buildHideCommand(
            hideClock = false,
            keepIconsInShade = false,
            resetFirst = false,
            existingBlacklists = mapOf(
                "secure" to "vpn,nfc",
                "system" to "vpn,nfc",
                "global" to "vpn,nfc"
            )
        )
        assertTrue(cmd.contains("vpn"))
        assertTrue(cmd.contains("nfc"))
        assertTrue(cmd.contains("wifi"))
        assertTrue(cmd.contains("bluetooth"))
        assertFalse(cmd.contains("settings delete secure icon_blacklist"))
    }

    @Test
    fun buildHideCommand_previousOwnedSlotsAreReplacedNotDuplicated() {
        val previousOwned = ImmersiveController.ownedBlacklistSlotsForHide(
            hideClock = true, keepIconsInShade = false
        )
        // "user_only_slot" stands in for a user/QuickStar slot CleanBar never writes.
        val existing = (previousOwned + "user_only_slot").let {
            ImmersiveController.buildBlacklistString(it)
        }
        val cmd = ImmersiveController.buildHideCommand(
            hideClock = false,
            keepIconsInShade = true,
            resetFirst = false,
            existingBlacklists = mapOf("secure" to existing, "system" to existing, "global" to existing),
            previousOwnedBlacklists = mapOf(
                "secure" to previousOwned, "system" to previousOwned, "global" to previousOwned
            )
        )
        // Stale CleanBar slots (incl. clock) removed, user slot kept.
        assertTrue(cmd.contains("settings put secure icon_blacklist \"user_only_slot\""))
        assertFalse(cmd.contains("wifi"))
        assertFalse(cmd.contains("clock"))
    }

    @Test
    fun buildResetCommand_removesOnlyCleanBarSlotsPreservingQuickStar() {
        val owned = ImmersiveController.ownedBlacklistSlotsForHide(
            hideClock = true, keepIconsInShade = false
        )
        val existing = ImmersiveController.buildBlacklistString(owned + "user_only_slot")
        val cmd = ImmersiveController.buildResetCommand(
            existingBlacklists = mapOf("secure" to existing, "system" to existing, "global" to existing),
            ownedSlotsByNamespace = mapOf(
                "secure" to owned, "system" to owned, "global" to owned
            )
        )
        assertTrue(cmd.contains("settings put secure icon_blacklist \"user_only_slot\""))
        assertFalse(cmd.contains("settings delete secure icon_blacklist"))
        assertFalse(cmd.contains("wifi"))
        assertTrue(cmd.contains("cmd statusbar send-disable-flag none"))
    }

    @Test
    fun newlyOwnedBlacklistSlots_neverClaimsPreExistingUserSlots() {
        val ownedNow = ImmersiveController.ownedBlacklistSlotsForHide(
            hideClock = false, keepIconsInShade = false
        )
        // QuickStar hid VPN before CleanBar ever ran: VPN must not become
        // CleanBar-owned, otherwise a later restore would unhide it.
        val newly = ImmersiveController.newlyOwnedBlacklistSlotsForNamespace(
            existingRaw = "vpn",
            previousOwnedForNamespace = emptySet(),
            ownedNow = ownedNow
        )
        assertFalse(newly.contains("vpn"))
        assertTrue(newly.contains("wifi"))

        // Re-hide after a tracked hide: previously added slots stay owned.
        val reHide = ImmersiveController.newlyOwnedBlacklistSlotsForNamespace(
            existingRaw = ImmersiveController.buildBlacklistString(ownedNow),
            previousOwnedForNamespace = newly,
            ownedNow = ownedNow
        )
        assertEquals(newly, reHide)

        // Asymmetric namespaces (B5): VPN pre-existing in secure only.
        // Secure must not claim it, but system/global (where CleanBar
        // newly writes it) DO own it there — and restore must then put
        // VPN back only in secure, deleting it from the others.
        val systemNewly = ImmersiveController.newlyOwnedBlacklistSlotsForNamespace(
            existingRaw = "null",
            previousOwnedForNamespace = emptySet(),
            ownedNow = ownedNow
        )
        assertTrue(systemNewly.contains("vpn"))
        val mergedRaw = ImmersiveController.buildBlacklistString(ownedNow)
        val resetCmd = ImmersiveController.buildResetCommand(
            existingBlacklists = mapOf(
                "secure" to mergedRaw, "system" to mergedRaw, "global" to mergedRaw
            ),
            ownedSlotsByNamespace = mapOf(
                "secure" to newly, "system" to systemNewly, "global" to systemNewly
            )
        )
        assertTrue(resetCmd.contains("settings put secure icon_blacklist \"vpn\""))
        assertTrue(resetCmd.contains("settings delete system icon_blacklist"))
        assertTrue(resetCmd.contains("settings delete global icon_blacklist"))
    }

    @Test
    fun resolveOwnedBlacklistSlots_detectsLegacyFullListButNotPartialUserList() {
        val withClock = ImmersiveController.ownedBlacklistSlotsForHide(true, false)
        val rawWithClock = ImmersiveController.buildBlacklistString(withClock)
        assertEquals(
            withClock,
            ImmersiveController.resolveOwnedBlacklistSlotsForNamespace(emptySet(), rawWithClock)
        )
        // QuickStar-style partial list must never resolve as CleanBar-owned.
        assertEquals(
            emptySet<String>(),
            ImmersiveController.resolveOwnedBlacklistSlotsForNamespace(emptySet(), "vpn")
        )
        // Tracked set always wins.
        assertEquals(
            setOf("vpn"),
            ImmersiveController.resolveOwnedBlacklistSlotsForNamespace(setOf("vpn"), rawWithClock)
        )
        // Mixed namespaces (B4): a legacy full list in system must not
        // make secure's partial user list "owned" — resolution is per ns.
        // End-to-end command proof: secure (user "vpn") is preserved while
        // system's legacy CleanBar list is fully removed on restore.
        val mixedCmd = ImmersiveController.buildResetCommand(
            existingBlacklists = mapOf(
                "secure" to "vpn",
                "system" to rawWithClock,
                "global" to "null"
            ),
            ownedSlotsByNamespace = emptyMap()
        )
        assertTrue(mixedCmd.contains("settings put secure icon_blacklist \"vpn\""))
        assertTrue(mixedCmd.contains("settings delete system icon_blacklist"))
        assertTrue(mixedCmd.contains("settings delete global icon_blacklist"))
    }

    @Test
    fun parseBlacklistsOutput_requiresAllSectionsPresentAndNonEmpty() {
        val ok = ImmersiveController.parseBlacklistsOutput(
            "===S===\nvpn\n===Y===\nnull\n===G===\nclock"
        )
        assertEquals(mapOf("secure" to "vpn", "system" to "null", "global" to "clock"), ok)
        // Missing marker
        assertNull(ImmersiveController.parseBlacklistsOutput("===S===\nvpn\n===G===\nclock"))
        // Out-of-order markers
        assertNull(
            ImmersiveController.parseBlacklistsOutput("===Y===\nnull\n===S===\nvpn\n===G===\nclock")
        )
        // Truncated final section (empty) must not read as an empty user list
        assertNull(
            ImmersiveController.parseBlacklistsOutput("===S===\nvpn\n===Y===\nnull\n===G===\n")
        )
        assertNull(ImmersiveController.parseBlacklistsOutput(""))
    }

    @Test
    fun buildCommands_skipAbsentNamespaceKeys() {
        // A namespace absent from the read map is unreadable: omit it
        // entirely (fail-closed) instead of deleting/overwriting it.
        val resetCmd = ImmersiveController.buildResetCommand(
            existingBlacklists = mapOf("secure" to "vpn")
        )
        assertTrue(resetCmd.contains("settings put secure icon_blacklist \"vpn\""))
        assertFalse(resetCmd.contains("system icon_blacklist"))
        assertFalse(resetCmd.contains("global icon_blacklist"))

        val hideCmd = ImmersiveController.buildHideCommand(
            hideClock = true,
            keepIconsInShade = true,
            resetFirst = false,
            existingBlacklists = mapOf("secure" to "vpn")
        )
        assertTrue(hideCmd.contains("settings put secure icon_blacklist \"vpn\""))
        assertFalse(hideCmd.contains("system icon_blacklist"))
        assertFalse(hideCmd.contains("global icon_blacklist"))
    }

    @Test
    fun buildSingleIconCommand_mergesUserChoicesPerNamespace() {
        val cmd = ImmersiveController.buildSingleIconCommand(
            existingBlacklists = mapOf(
                "secure" to "user_only_slot",
                "system" to "null",
                "global" to "vpn"
            ),
            previousOwnedByNamespace = emptyMap(),
            singleIconSlots = setOf("vpn", "nfc")
        )
        // secure: existing user slot kept, single choices added.
        assertTrue(cmd.contains("user_only_slot"))
        assertTrue(cmd.contains("vpn"))
        assertTrue(cmd.contains("nfc"))
        // system: was empty, now carries the single choices.
        assertTrue(cmd.contains("settings put system icon_blacklist"))
        assertFalse(cmd.contains("settings delete system icon_blacklist"))
    }

    @Test
    fun buildHideAndReset_preserveSingleIconChoices() {
        val hideCmd = ImmersiveController.buildHideCommand(
            hideClock = true,
            keepIconsInShade = true,
            resetFirst = false,
            existingBlacklists = mapOf(
                "secure" to "null", "system" to "null", "global" to "null"
            ),
            singleIconSlots = setOf("vpn")
        )
        assertTrue(hideCmd.contains("settings put secure icon_blacklist \"vpn\""))

        val owned = ImmersiveController.ownedBlacklistSlotsForHide(true, false)
        val existing = ImmersiveController.buildBlacklistString(owned + "user_only_slot")
        val resetCmd = ImmersiveController.buildResetCommand(
            existingBlacklists = mapOf(
                "secure" to existing, "system" to existing, "global" to existing
            ),
            ownedSlotsByNamespace = mapOf(
                "secure" to owned, "system" to owned, "global" to owned
            ),
            singleIconSlots = setOf("vpn")
        )
        // Group slots removed; user slot + single choice (vpn) remain.
        assertTrue(resetCmd.contains("user_only_slot"))
        assertTrue(resetCmd.contains("vpn"))
        assertFalse(resetCmd.contains("wifi"))
    }

    @Test
    fun buildForceRemoveSlotCommand_removesOnlyRequestedSlot() {
        // External (QuickStar) slot "vpn" is taken over explicitly: it is
        // removed even though CleanBar never tracked it, while other user
        // slots and remaining single-icon choices stay.
        val cmd = ImmersiveController.buildForceRemoveSlotCommand(
            existingBlacklists = mapOf(
                "secure" to "vpn,nfc,user_only_slot",
                "system" to "vpn",
                "global" to "vpn"
            ),
            previousOwnedByNamespace = emptyMap(),
            singleIconSlots = setOf("nfc"),
            slotToRemove = "vpn"
        )
        // vpn removed everywhere; nfc (still-selected single choice) and
        // unrelated user slot preserved.
        assertFalse(cmd.contains("\"vpn\""))
        assertFalse(cmd.contains(",vpn"))
        assertFalse(cmd.contains("vpn,"))
        assertTrue(cmd.contains("user_only_slot"))
        assertTrue(cmd.contains("nfc"))
        // system/global had only vpn + nfc remains => set to nfc, not delete.
        assertTrue(cmd.contains("settings put system icon_blacklist \"nfc\""))
        assertTrue(cmd.contains("settings put global icon_blacklist \"nfc\""))
    }

    @Test
    fun singleIconSupport_detectsRomFamilies() {
        // HyperOS / MIUI family: unsupported (verified on device).
        assertFalse(
            PreferencesHelper.isSingleIconHideSupported(
                "Xiaomi", "Xiaomi", "xiaomi/nuwa/nuwa:15/AQ3A/noneng"
            )
        )
        assertFalse(
            PreferencesHelper.isSingleIconHideSupported(null, null, "redmi/hyperos-user")
        )
        // OriginOS family reported the same ignore behaviour.
        assertFalse(
            PreferencesHelper.isSingleIconHideSupported(
                "vivo", "vivo", "vivo/PD2304/PD2304:15/AP3A"
            )
        )
        // Samsung and Pixel honour icon_blacklist.
        assertTrue(
            PreferencesHelper.isSingleIconHideSupported(
                "samsung", "samsung", "samsung/z3sx/z3s:15/AP3A"
            )
        )
        assertTrue(
            PreferencesHelper.isSingleIconHideSupported(
                "Google", "google", "google/panther/panther:15/AP3A"
            )
        )
        // Unknown/AOSP defaults to supported.
        assertTrue(PreferencesHelper.isSingleIconHideSupported(null, null, "aosp/generic"))
    }

    @Test
    fun parseSystemStateOutput_requiresAllMarkersInOrder() {
        val ok = ImmersiveController.parseSystemStateOutput(
            "===P===\nimmersive.status=*\n===B===\nnull\n===D===\nmDisabled1=0x920000"
        )
        assertEquals(Triple("immersive.status=*", "null", "mDisabled1=0x920000"), ok)
        // Empty disabled section is valid when grep finds no mDisabled1 line
        val emptyDisabled = ImmersiveController.parseSystemStateOutput(
            "===P===\nnull\n===B===\nnull\n===D===\n"
        )
        assertEquals(Triple("null", "null", ""), emptyDisabled)
        // Truncated policy or blacklist sections must fail closed (return null)
        assertNull(ImmersiveController.parseSystemStateOutput("===P===\n\n===B===\nnull\n===D===\n"))
        assertNull(ImmersiveController.parseSystemStateOutput("===P===\nnull\n===B===\n\n===D===\n"))
        assertNull(ImmersiveController.parseSystemStateOutput(""))
        assertNull(ImmersiveController.parseSystemStateOutput("===P===\nnull\n===D===\n"))
        assertNull(ImmersiveController.parseSystemStateOutput("===B===\nnull\n===P===\nnull\n===D===\n"))
    }

    @Test
    fun blacklistSlotSanitization_blocksShellInjectionPayloads() {
        assertTrue(PreferencesHelper.isSafeBlacklistSlot("wifi"))
        assertTrue(PreferencesHelper.isSafeBlacklistSlot("user_only_slot"))
        assertFalse(PreferencesHelper.isSafeBlacklistSlot(""))
        assertFalse(PreferencesHelper.isSafeBlacklistSlot("vpn\"; id; \""))
        assertFalse(PreferencesHelper.isSafeBlacklistSlot("$(reboot)"))
        assertFalse(PreferencesHelper.isSafeBlacklistSlot("`whoami`"))
        assertFalse(PreferencesHelper.isSafeBlacklistSlot("wifi\nrm"))

        val sanitized = ImmersiveController.parseBlacklistSlots("vpn,bad\";id,clock,\$(ls),nfc")
        assertEquals(setOf("vpn", "clock", "nfc"), sanitized)

        val cmd = ImmersiveController.buildSingleIconCommand(
            existingBlacklists = mapOf("secure" to "null", "system" to "null", "global" to "null"),
            previousOwnedByNamespace = emptyMap(),
            singleIconSlots = setOf("vpn", "evil\";reboot;\"")
        )
        assertTrue(cmd.contains("settings put secure icon_blacklist \"vpn\""))
        assertFalse(cmd.contains("reboot"))
        assertFalse(cmd.contains("evil"))
    }

    @Test
    fun isHiddenStateExcludingSingleIcons_ignoresCleanBarSingleIconChoices() {
        // Two single icons hidden individually must not flip Global Hide ON
        assertFalse(
            ImmersiveController.isHiddenStateExcludingSingleIcons(
                policyControl = "null",
                secureBlacklist = "battery,wifi",
                statusBarDump = "mDisabled1=0x0",
                singleIconSlots = setOf("battery", "wifi")
            )
        )
        // A legacy full hide still reads hidden when only vpn is a single icon choice
        assertTrue(
            ImmersiveController.isHiddenStateExcludingSingleIcons(
                policyControl = "null",
                secureBlacklist = "battery,wifi,clock,vpn",
                statusBarDump = "mDisabled1=0x0",
                singleIconSlots = setOf("vpn")
            )
        )
        // Active policy or disable flag still reads hidden regardless of single icon choices
        assertTrue(
            ImmersiveController.isHiddenStateExcludingSingleIcons(
                policyControl = "immersive.status=*",
                secureBlacklist = "battery,wifi",
                statusBarDump = "mDisabled1=0x0",
                singleIconSlots = setOf("battery", "wifi")
            )
        )
    }

    @Test
    fun buildLockScreenRevealCommand_clearsPolicyAndDisableFlagsWithoutTouchingBlacklist() {
        val cmd = ImmersiveController.buildLockScreenRevealCommand()
        assertTrue(cmd.contains("settings delete global policy_control"))
        assertTrue(cmd.contains("cmd statusbar send-disable-flag none"))
        assertFalse(cmd.contains("icon_blacklist"))
        assertTrue(cmd.contains("exit \$_rc"))
    }

    @Test
    fun lockScreenHelpers_gateRevealAndReapplyCorrectly() {
        assertTrue(KeepAliveService.shouldRevealOnLockScreen(featureEnabled = true, canActNow = true))
        assertFalse(KeepAliveService.shouldRevealOnLockScreen(featureEnabled = false, canActNow = true))
        assertFalse(KeepAliveService.shouldRevealOnLockScreen(featureEnabled = true, canActNow = false))

        assertTrue(KeepAliveService.shouldSkipReapplyForLockScreen(featureEnabled = true, isKeyguardLocked = true))
        assertFalse(KeepAliveService.shouldSkipReapplyForLockScreen(featureEnabled = true, isKeyguardLocked = false))
        assertFalse(KeepAliveService.shouldSkipReapplyForLockScreen(featureEnabled = false, isKeyguardLocked = true))
    }

    @Test
    fun shouldAbortHideForRestore_abortsWhenRestoreActiveOrGenerationChanged() {
        assertFalse(ImmersiveController.shouldAbortHideForRestore(activeRestoreCount = 0, expectedGen = 5L, currentGen = 5L))
        assertTrue(ImmersiveController.shouldAbortHideForRestore(activeRestoreCount = 1, expectedGen = 5L, currentGen = 5L))
        assertTrue(ImmersiveController.shouldAbortHideForRestore(activeRestoreCount = 0, expectedGen = 5L, currentGen = 6L))
    }
}
