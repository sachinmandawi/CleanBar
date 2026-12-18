package com.cleanbar.hider.shizuku

import android.content.Context
import com.cleanbar.hider.util.AppLogger
import com.cleanbar.hider.util.PreferencesHelper

object ImmersiveController {

    private const val ALL_ICON_SLOTS_WITH_CLOCK =
        "battery,clock,time,wifi,mobile,phone_signal,data_connection,vpn,airplane,hotspot,alarm_clock,volume,headset,wireless_headset,bluetooth_handsfree_battery,bluetooth,location,gps,zen,cast,nfc,micphone,call_record,privacy_mode,sync_failing,sync_active,camera,mute,managed_profile"

    private const val ALL_ICON_SLOTS_NO_CLOCK =
        "battery,wifi,mobile,phone_signal,data_connection,vpn,airplane,hotspot,alarm_clock,volume,headset,wireless_headset,bluetooth_handsfree_battery,bluetooth,location,gps,zen,cast,nfc,micphone,call_record,privacy_mode,sync_failing,sync_active,camera,mute,managed_profile"

    // StatusBarManager.DISABLE_* flags present in `dumpsys statusbar` mDisabled1
    private const val DISABLE_NOTIFICATION_ICONS = 0x00020000
    private const val DISABLE_SYSTEM_INFO = 0x00100000
    private const val DISABLE_CLOCK = 0x00800000
    private const val CLEANBAR_DISABLE_MASK =
        DISABLE_NOTIFICATION_ICONS or DISABLE_SYSTEM_INFO or DISABLE_CLOCK

    private val DISABLED1_REGEX = Regex("""mDisabled1\s*=\s*0[xX]([0-9a-fA-F]+)""")
    private val CURRENT_FOCUS_REGEX = Regex("""mCurrentFocus\s*=\s*([^\r\n]+)""")

    internal fun buildDisableFlagArg(hideClock: Boolean): String {
        return if (hideClock) {
            "system-icons clock notification-icons"
        } else {
            "system-icons notification-icons"
        }
    }

    internal fun buildIconBlacklist(hideClock: Boolean, keepIconsInShade: Boolean): String? {
        if (keepIconsInShade) return null
        return if (hideClock) ALL_ICON_SLOTS_WITH_CLOCK else ALL_ICON_SLOTS_NO_CLOCK
    }

    /**
     * Builds a single atomic shell script so `none -> disable-flags` runs in the same shell
     * process (eliminating the visible 50–150ms blink gap between separate Shizuku calls).
     */
    internal fun buildHideCommand(
        hideClock: Boolean,
        keepIconsInShade: Boolean,
        resetFirst: Boolean,
        refreshPolicy: Boolean = false,
        exitDemo: Boolean = false
    ): String {
        val parts = mutableListOf<String>()

        if (exitDemo) {
            parts.add("am broadcast -a com.android.systemui.demo -e command exit >/dev/null 2>&1 || true")
        }

        if (resetFirst) {
            parts.add("cmd statusbar send-disable-flag none >/dev/null 2>&1 || true")
        }

        val disableArg = buildDisableFlagArg(hideClock)
        parts.add("cmd statusbar send-disable-flag $disableArg")

        if (refreshPolicy) {
            parts.add("settings put global policy_control \"\" >/dev/null 2>&1 || true")
        }
        parts.add("settings put global policy_control immersive.status=*")

        val blacklist = buildIconBlacklist(hideClock, keepIconsInShade)
        if (blacklist == null) {
            // Keep Wi-Fi, Bluetooth, battery and clock visible inside the expanded QS/notification shade
            parts.add("settings delete secure icon_blacklist >/dev/null 2>&1 || true")
            parts.add("settings delete system icon_blacklist >/dev/null 2>&1 || true")
            parts.add("settings delete global icon_blacklist >/dev/null 2>&1 || true")
        } else {
            parts.add("settings put secure icon_blacklist \"$blacklist\"")
            parts.add("settings put system icon_blacklist \"$blacklist\"")
            parts.add("settings put global icon_blacklist \"$blacklist\"")
        }

        return parts.joinToString("; ")
    }

    internal fun buildResetCommand(): String {
        return listOf(
            "settings put global policy_control \"\" >/dev/null 2>&1 || true",
            "settings delete global policy_control >/dev/null 2>&1 || true",
            "settings put secure icon_blacklist \"\" >/dev/null 2>&1 || true",
            "settings put system icon_blacklist \"\" >/dev/null 2>&1 || true",
            "settings put global icon_blacklist \"\" >/dev/null 2>&1 || true",
            "settings delete secure icon_blacklist >/dev/null 2>&1 || true",
            "settings delete system icon_blacklist >/dev/null 2>&1 || true",
            "settings delete global icon_blacklist >/dev/null 2>&1 || true",
            "cmd statusbar send-disable-flag none",
            "cmd statusbar send-disable-flag-2 none >/dev/null 2>&1 || true",
            "am broadcast -a com.android.systemui.demo -e command exit >/dev/null 2>&1 || true"
        ).joinToString("; ")
    }

    internal fun parseIsDisabledFlagActive(dumpsysOutput: String): Boolean {
        val matches = DISABLED1_REGEX.findAll(dumpsysOutput)
        for (match in matches) {
            val value = match.groupValues[1].toLongOrNull(16) ?: continue
            if ((value and CLEANBAR_DISABLE_MASK.toLong()) != 0L) {
                return true
            }
        }
        return false
    }

    internal fun parseIsPolicyHidden(policyControlOutput: String): Boolean {
        val policy = policyControlOutput.trim()
        return policy.isNotEmpty() &&
            !policy.equals("null", ignoreCase = true) &&
            (policy.contains("immersive.status") || policy.contains("immersive.full"))
    }

    internal fun parseIsBlacklistHidden(secureBlacklistOutput: String): Boolean {
        val blacklist = secureBlacklistOutput.trim()
        if (blacklist.isEmpty() || blacklist.equals("null", ignoreCase = true)) return false
        val slots = blacklist.split(",").map { it.trim() }.toSet()
        return slots.contains("battery") && (slots.contains("wifi") || slots.contains("clock") || slots.contains("mobile"))
    }

    internal fun parseIsHiddenState(
        policyControl: String,
        secureBlacklist: String,
        statusBarDump: String
    ): Boolean {
        return parseIsPolicyHidden(policyControl) ||
            parseIsBlacklistHidden(secureBlacklist) ||
            parseIsDisabledFlagActive(statusBarDump)
    }

    internal fun buildPolicyRefreshOnlyCommand(): String {
        return "settings put global policy_control \"\" >/dev/null 2>&1 || true; " +
            "settings put global policy_control immersive.status=*"
    }

    internal fun parseIsShadeOpen(probeOutput: String): Boolean {
        val focusMatch = CURRENT_FOCUS_REGEX.find(probeOutput)
        if (focusMatch != null) {
            val focus = focusMatch.groupValues[1]
            if (focus.contains("NotificationShade", ignoreCase = true) ||
                focus.contains("QuickSettings", ignoreCase = true)
            ) {
                return true
            }
        }
        return probeOutput.contains("mExpandedVisible=true", ignoreCase = true) ||
            probeOutput.contains("panelExpanded=true", ignoreCase = true) ||
            probeOutput.contains("mPanelExpanded=true", ignoreCase = true)
    }

    /**
     * Hides status bar elements using a single atomic batched shell call.
     */
    suspend fun hideStatusBar(
        context: Context,
        resetFirst: Boolean = true,
        refreshPolicy: Boolean = false,
        exitDemo: Boolean = true
    ): Result<String> {
        if (!ShizukuManager.hasPermission()) {
            AppLogger.w("ImmersiveController", "hideStatusBar called but Shizuku permission missing")
            return Result.failure(IllegalStateException("Shizuku permission not granted"))
        }

        val hideClock = PreferencesHelper.isHideClock(context)
        val keepIconsInShade = PreferencesHelper.isKeepIconsInShade(context)
        val modeDesc = buildString {
            append(if (resetFirst) "reset->flags" else "flags")
            if (refreshPolicy) append("+policyRefresh")
            append(if (keepIconsInShade) "+shadeIcons" else "+blacklist")
            if (!hideClock) append("+keepClock")
        }
        AppLogger.i("ImmersiveController", "Applying hide sequence ($modeDesc)")

        val cmd = buildHideCommand(
            hideClock = hideClock,
            keepIconsInShade = keepIconsInShade,
            resetFirst = resetFirst,
            refreshPolicy = refreshPolicy,
            exitDemo = exitDemo
        )
        val res = ShizukuManager.executeCommand(cmd)
        return if (res.isSuccess) {
            AppLogger.i("ImmersiveController", "✓ Status bar hidden ($modeDesc)")
            Result.success("Status bar hidden")
        } else {
            AppLogger.w("ImmersiveController", "Hide command returned error: ${res.exceptionOrNull()?.message}")
            res
        }
    }

    /**
     * Applies hide flags without sending `none` first — zero blinking on Pixel/AOSP (#7).
     */
    suspend fun applyQuietHide(context: Context, refreshPolicy: Boolean = false): Result<String> {
        return hideStatusBar(
            context = context,
            resetFirst = false,
            refreshPolicy = refreshPolicy,
            exitDemo = false
        )
    }

    /**
     * Temporarily clears disable flags while the notification shade / QS panel is open (#6).
     */
    suspend fun revealForShade(): Result<String> {
        if (!ShizukuManager.hasPermission()) {
            return Result.failure(IllegalStateException("Shizuku permission not granted"))
        }
        return ShizukuManager.executeCommand("cmd statusbar send-disable-flag none")
    }

    /**
     * Re-triggers WindowManager's immersive status bar layout without touching mDisabled1
     * (fixes MagicOS 9 / OneUI 6 shade collapse #9 without flashing disable flags).
     */
    suspend fun refreshPolicyOnly(): Result<String> {
        if (!ShizukuManager.hasPermission()) {
            return Result.failure(IllegalStateException("Shizuku permission not granted"))
        }
        AppLogger.d("ImmersiveController", "Refreshing immersive policy only (no disable-flag reset)")
        return ShizukuManager.executeCommand(buildPolicyRefreshOnlyCommand())
    }

    /**
     * 100% Complete Factory Restore: restores all status bar icons, clock, policies,
     * and deletes blacklist keys in a single atomic shell call.
     */
    suspend fun resetToDefault(context: Context? = null): Result<String> {
        if (!ShizukuManager.hasPermission()) {
            AppLogger.w("ImmersiveController", "resetToDefault called but Shizuku permission missing")
            return Result.failure(IllegalStateException("Shizuku permission not granted"))
        }

        AppLogger.i("ImmersiveController", "Executing 100% factory restore sequence...")
        val res = ShizukuManager.executeCommand(buildResetCommand())
        return if (res.isSuccess) {
            AppLogger.i("ImmersiveController", "✓ Factory restore completed")
            Result.success("Status bar restored to default")
        } else {
            AppLogger.w("ImmersiveController", "Factory restore warning: ${res.exceptionOrNull()?.message}")
            res
        }
    }

    /**
     * Probes policy_control, icon_blacklist, and StatusBar mDisabled1 in a single shell call.
     */
    suspend fun readSystemState(): Triple<String, String, String>? {
        if (!ShizukuManager.hasPermission()) return null
        val script = "echo \"===P===\"; settings get global policy_control 2>/dev/null; " +
            "echo \"===B===\"; settings get secure icon_blacklist 2>/dev/null; " +
            "echo \"===D===\"; dumpsys statusbar 2>/dev/null | grep -m2 'mDisabled1' || true"
        val res = ShizukuManager.executeCommand(script, timeoutSeconds = 4L)
        val raw = res.getOrNull() ?: return null
        val policy = raw.substringAfter("===P===", "").substringBefore("===B===").trim()
        val blacklist = raw.substringAfter("===B===", "").substringBefore("===D===").trim()
        val disabled = raw.substringAfter("===D===", "").trim()
        return Triple(policy, blacklist, disabled)
    }

    /**
     * Accurately checks real OS state across policy_control, icon_blacklist, and mDisabled1 (#4).
     */
    suspend fun isCurrentlyHidden(context: Context): Boolean {
        if (!ShizukuManager.hasPermission()) {
            return PreferencesHelper.isTargetHidden(context)
        }
        return try {
            val state = readSystemState() ?: return PreferencesHelper.isTargetHidden(context)
            parseIsHiddenState(
                policyControl = state.first,
                secureBlacklist = state.second,
                statusBarDump = state.third
            )
        } catch (_: Throwable) {
            PreferencesHelper.isTargetHidden(context)
        }
    }

    /**
     * Returns true if the OS silently dropped policy_control, disable flags, or required blacklist.
     * Used by KeepAliveService periodic watcher to avoid blinking when everything is intact (#7).
     */
    suspend fun isSystemStateDropped(context: Context): Boolean {
        if (!ShizukuManager.hasPermission()) return false
        val state = readSystemState() ?: return false
        val policyOk = parseIsPolicyHidden(state.first)
        val disabledOk = parseIsDisabledFlagActive(state.third)
        val blacklistOk = if (PreferencesHelper.isKeepIconsInShade(context)) {
            true
        } else {
            parseIsBlacklistHidden(state.second)
        }
        return !(policyOk && disabledOk && blacklistOk)
    }

    /**
     * Lightweight probe for NotificationShade / Quick Settings open state (#9, #6).
     */
    suspend fun isShadeCurrentlyOpen(): Boolean {
        if (!ShizukuManager.hasPermission()) return false
        val cmd = "(dumpsys window displays 2>/dev/null | grep -m1 'mCurrentFocus') || " +
            "(dumpsys window 2>/dev/null | grep -m1 'mCurrentFocus') || true; " +
            "dumpsys statusbar 2>/dev/null | grep -m1 -E 'mExpandedVisible=|panelExpanded=|mPanelExpanded=' || true"
        val output = ShizukuManager.executeCommand(cmd, timeoutSeconds = 3L).getOrNull() ?: return false
        return parseIsShadeOpen(output)
    }
}
