package com.cleanbar.hider.shizuku

import android.content.Context
import com.cleanbar.hider.util.AppLogger
import com.cleanbar.hider.util.PreferencesHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

object ImmersiveController {

    // Serializes visibility-changing shell commands (hide/reset/reveal/
    // policy refresh) so overlapping watchers/reconcile cannot interleave
    // a hide after a later restore. Probes stay outside the lock.
    private val visibilityMutex = Mutex()
    private val activeRestores = AtomicInteger(0)
    private val restoreGeneration = AtomicLong(0L)

    internal fun currentRestoreGeneration(): Long = restoreGeneration.get()

    internal fun shouldAbortHideForRestore(
        activeRestoreCount: Int,
        expectedGen: Long,
        currentGen: Long
    ): Boolean = activeRestoreCount > 0 || currentGen != expectedGen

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
    private val FOREGROUND_PKG_REGEX = Regex("""u\d+\s+([A-Za-z][A-Za-z0-9_]*(?:\.[A-Za-z0-9_]+)+)/""")

    internal fun buildDisableFlagMask(
        hideClock: Boolean,
        hideSystemIcons: Boolean,
        hideNotificationIcons: Boolean
    ): Int {
        var mask = 0
        if (hideSystemIcons) mask = mask or DISABLE_SYSTEM_INFO
        if (hideClock) mask = mask or DISABLE_CLOCK
        if (hideNotificationIcons) mask = mask or DISABLE_NOTIFICATION_ICONS
        return mask
    }

    internal fun buildDisableFlagArg(
        hideClock: Boolean,
        hideSystemIcons: Boolean = true,
        hideNotificationIcons: Boolean = true
    ): String {
        val parts = mutableListOf<String>()
        if (hideSystemIcons) parts.add("system-icons")
        if (hideClock) parts.add("clock")
        if (hideNotificationIcons) parts.add("notification-icons")
        return if (parts.isEmpty()) "none" else parts.joinToString(" ")
    }

    internal fun buildIconBlacklist(hideClock: Boolean, keepIconsInShade: Boolean): String? {
        if (keepIconsInShade) return null
        return if (hideClock) ALL_ICON_SLOTS_WITH_CLOCK else ALL_ICON_SLOTS_NO_CLOCK
    }

    /** Slots CleanBar writes itself for a hide (empty when keeping shade icons). */
    internal fun ownedBlacklistSlotsForHide(hideClock: Boolean, keepIconsInShade: Boolean): Set<String> {
        if (keepIconsInShade) return emptySet()
        return if (hideClock) {
            parseBlacklistSlots(ALL_ICON_SLOTS_WITH_CLOCK)
        } else {
            parseBlacklistSlots(ALL_ICON_SLOTS_NO_CLOCK)
        }
    }

    internal fun parseBlacklistSlots(raw: String?): Set<String> {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty() || value.equals("null", ignoreCase = true)) return emptySet()
        return PreferencesHelper.sanitizeBlacklistSlots(value.split(","))
    }

    internal fun buildBlacklistString(slots: Set<String>): String {
        val order = ALL_ICON_SLOTS_WITH_CLOCK.split(",")
        val rank = order.withIndex().associate { (index, slot) -> slot to index }
        return PreferencesHelper.sanitizeBlacklistSlots(slots)
            .sortedWith(compareBy({ rank[it] ?: Int.MAX_VALUE }, { it }))
            .joinToString(",")
    }

    /**
     * Slots to remove on restore/hide-transition for ONE namespace.
     * Uses the tracked CleanBar-applied set for that namespace when
     * available; falls back to exact-match detection of a legacy full
     * CleanBar list in that same namespace only (pre-tracking installs).
     * A partial user list (e.g. QuickStar's "vpn") never matches, so it
     * is always preserved, and one namespace's list never contaminates
     * ownership decisions for another.
     */
    internal fun resolveOwnedBlacklistSlotsForNamespace(
        trackedForNamespace: Set<String>,
        currentRawForNamespace: String?
    ): Set<String> {
        if (trackedForNamespace.isNotEmpty()) return trackedForNamespace
        val slots = parseBlacklistSlots(currentRawForNamespace)
        if (slots.isEmpty()) return emptySet()
        val known = listOf(
            parseBlacklistSlots(ALL_ICON_SLOTS_WITH_CLOCK),
            parseBlacklistSlots(ALL_ICON_SLOTS_NO_CLOCK)
        )
        return if (slots in known) slots else emptySet()
    }

    internal fun mergedBlacklistSlots(
        existingRaw: String?,
        previousOwned: Set<String>,
        newOwned: Set<String>
    ): Set<String> = (parseBlacklistSlots(existingRaw) - previousOwned) + newOwned

    internal fun remainingBlacklistSlots(existingRaw: String?, ownedToRemove: Set<String>): Set<String> =
        parseBlacklistSlots(existingRaw) - ownedToRemove

    /**
     * Slots a hide actually adds on top of what the user already had in
     * ONE namespace. Used as the tracked ownership set: a slot the
     * user/QuickStar had already hidden before CleanBar ran (e.g. "vpn"
     * in secure only) is never tracked as CleanBar-owned in any
     * namespace, so restore can never unhide it there.
     */
    internal fun newlyOwnedBlacklistSlotsForNamespace(
        existingRaw: String?,
        previousOwnedForNamespace: Set<String>,
        ownedNow: Set<String>
    ): Set<String> {
        val prevResolved = resolveOwnedBlacklistSlotsForNamespace(
            previousOwnedForNamespace, existingRaw
        )
        val userBefore = parseBlacklistSlots(existingRaw) - prevResolved
        return ownedNow - userBefore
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
        exitDemo: Boolean = false,
        hideSystemIcons: Boolean = true,
        hideNotificationIcons: Boolean = true,
        existingBlacklists: Map<String, String>? = null,
        previousOwnedBlacklists: Map<String, Set<String>> = emptyMap(),
        singleIconSlots: Set<String> = emptySet()
    ): String {
        val parts = mutableListOf("_rc=0")

        if (exitDemo) {
            parts.add("am broadcast -a com.android.systemui.demo -e command exit >/dev/null 2>&1 || true")
        }

        if (resetFirst) {
            parts.add("cmd statusbar send-disable-flag none >/dev/null 2>&1 || true")
        }

        val disableArg = buildDisableFlagArg(hideClock, hideSystemIcons, hideNotificationIcons)
        parts.add("cmd statusbar send-disable-flag $disableArg || _rc=1")

        // Immersive policy hides the WHOLE bar, so it only applies when every
        // group is hidden. Partial hides rely on the granular flags alone
        // (and clear any policy left over from a previous full hide).
        val applyPolicy = hideClock && hideSystemIcons && hideNotificationIcons
        if (applyPolicy) {
            if (refreshPolicy) {
                parts.add("settings put global policy_control \"\" >/dev/null 2>&1 || true")
            }
            parts.add("settings put global policy_control immersive.status=* || _rc=1")
        } else {
            parts.add("settings put global policy_control \"\" >/dev/null 2>&1 || true")
        }

        // Blacklist handling is fail-closed: when the current lists could
        // not be read (existingBlacklists == null, or a namespace key is
        // absent) omit that namespace entirely instead of deleting or
        // overwriting a possibly user-owned list (QuickStar) blind.
        if (existingBlacklists != null) {
            val ownedNow = ownedBlacklistSlotsForHide(hideClock, keepIconsInShade)
            for (ns in listOf("secure", "system", "global")) {
                val raw = existingBlacklists[ns] ?: continue
                val ownedPrev = resolveOwnedBlacklistSlotsForNamespace(
                    previousOwnedBlacklists[ns] ?: emptySet(), raw
                )
                val target = mergedBlacklistSlots(raw, ownedPrev, ownedNow) + singleIconSlots
                if (target.isEmpty()) {
                    parts.add("settings delete $ns icon_blacklist >/dev/null 2>&1 || true")
                } else {
                    parts.add("settings put $ns icon_blacklist \"${buildBlacklistString(target)}\" || _rc=1")
                }
            }
        }

        parts.add("exit \$_rc")
        return parts.joinToString("; ")
    }

    internal fun buildResetCommand(
        existingBlacklists: Map<String, String>? = null,
        ownedSlotsByNamespace: Map<String, Set<String>> = emptyMap(),
        singleIconSlots: Set<String> = emptySet()
    ): String {
        val parts = mutableListOf(
            "_rc=0",
            "settings put global policy_control \"\" >/dev/null 2>&1 || true",
            "settings delete global policy_control || _rc=1"
        )
        // Fail-closed: unreadable lists (null map / absent namespace key)
        // are left untouched; policy + disable flags still reset below.
        if (existingBlacklists != null) {
            for (ns in listOf("secure", "system", "global")) {
                val raw = existingBlacklists[ns] ?: continue
                val owned = resolveOwnedBlacklistSlotsForNamespace(
                    ownedSlotsByNamespace[ns] ?: emptySet(), raw
                )
                val remaining = remainingBlacklistSlots(raw, owned) + singleIconSlots
                if (remaining.isEmpty()) {
                    parts.add("settings delete $ns icon_blacklist >/dev/null 2>&1 || true")
                } else {
                    parts.add("settings put $ns icon_blacklist \"${buildBlacklistString(remaining)}\" || _rc=1")
                }
            }
        }
        parts.add("cmd statusbar send-disable-flag none || _rc=1")
        parts.add("cmd statusbar send-disable-flag-2 none >/dev/null 2>&1 || true")
        parts.add("am broadcast -a com.android.systemui.demo -e command exit >/dev/null 2>&1 || true")
        parts.add("exit \$_rc")
        return parts.joinToString("; ")
    }

    /**
     * Blacklist-only command for applying per-icon choices without touching
     * policy_control or disable flags. Fail-closed per namespace: absent
     * keys are skipped. Returns "" when there is nothing to write.
     */
    internal fun buildSingleIconCommand(
        existingBlacklists: Map<String, String>,
        previousOwnedByNamespace: Map<String, Set<String>>,
        singleIconSlots: Set<String>
    ): String {
        val parts = mutableListOf<String>()
        for (ns in listOf("secure", "system", "global")) {
            val raw = existingBlacklists[ns] ?: continue
            val ownedPrev = resolveOwnedBlacklistSlotsForNamespace(
                previousOwnedByNamespace[ns] ?: emptySet(), raw
            )
            val target = mergedBlacklistSlots(raw, ownedPrev, emptySet()) + singleIconSlots
            if (target.isEmpty()) {
                parts.add("settings delete $ns icon_blacklist >/dev/null 2>&1 || true")
            } else {
                parts.add("settings put $ns icon_blacklist \"${buildBlacklistString(target)}\" || _rc=1")
            }
        }
        if (parts.isEmpty()) return ""
        return (listOf("_rc=0") + parts + listOf("exit \$_rc")).joinToString("; ")
    }

    /**
     * Like [buildSingleIconCommand] but additionally removes [slotToRemove]
     * even when another app (e.g. QuickStar) put it there. Only used after
     * the user explicitly confirms "Take control" for that one icon.
     */
    internal fun buildForceRemoveSlotCommand(
        existingBlacklists: Map<String, String>,
        previousOwnedByNamespace: Map<String, Set<String>>,
        singleIconSlots: Set<String>,
        slotToRemove: String
    ): String {
        val safeRemove = if (PreferencesHelper.isSafeBlacklistSlot(slotToRemove)) slotToRemove else ""
        val parts = mutableListOf<String>()
        for (ns in listOf("secure", "system", "global")) {
            val raw = existingBlacklists[ns] ?: continue
            val ownedPrev = resolveOwnedBlacklistSlotsForNamespace(
                previousOwnedByNamespace[ns] ?: emptySet(), raw
            )
            val target = (mergedBlacklistSlots(raw, ownedPrev, emptySet()) +
                PreferencesHelper.sanitizeBlacklistSlots(singleIconSlots) - safeRemove)
            if (target.isEmpty()) {
                parts.add("settings delete $ns icon_blacklist >/dev/null 2>&1 || true")
            } else {
                parts.add("settings put $ns icon_blacklist \"${buildBlacklistString(target)}\" || _rc=1")
            }
        }
        if (parts.isEmpty()) return ""
        return (listOf("_rc=0") + parts + listOf("exit \$_rc")).joinToString("; ")
    }

    internal fun parseDisabledMask(dumpsysOutput: String): Int {
        var mask = 0
        for (match in DISABLED1_REGEX.findAll(dumpsysOutput)) {
            val value = match.groupValues[1].toLongOrNull(16) ?: continue
            mask = mask or (value.toInt() and CLEANBAR_DISABLE_MASK)
        }
        return mask
    }

    internal fun parseIsDisabledFlagActive(dumpsysOutput: String): Boolean {
        return parseDisabledMask(dumpsysOutput) != 0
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

    internal fun isHiddenStateExcludingSingleIcons(
        policyControl: String,
        secureBlacklist: String,
        statusBarDump: String,
        singleIconSlots: Set<String>
    ): Boolean {
        val remainingBlacklist = if (singleIconSlots.isEmpty()) {
            secureBlacklist
        } else {
            val remaining = parseBlacklistSlots(secureBlacklist) - singleIconSlots
            if (remaining.isEmpty()) "null" else remaining.joinToString(",")
        }
        return parseIsHiddenState(
            policyControl = policyControl,
            secureBlacklist = remainingBlacklist,
            statusBarDump = statusBarDump
        )
    }

    internal fun buildPolicyRefreshOnlyCommand(): String {
        return "settings put global policy_control \"\" >/dev/null 2>&1 || true; " +
            "settings put global policy_control immersive.status=*"
    }

    /**
     * Clears immersive policy and disable flags for lock screen (keyguard)
     * visibility without touching icon_blacklist or user QuickStar entries (#14).
     */
    internal fun buildLockScreenRevealCommand(): String {
        return "_rc=0; " +
            "settings put global policy_control \"\" >/dev/null 2>&1 || true; " +
            "settings delete global policy_control || _rc=1; " +
            "cmd statusbar send-disable-flag none || _rc=1; " +
            "exit \$_rc"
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
        exitDemo: Boolean = true,
        expectedRestoreGen: Long? = null,
        shouldStillRun: () -> Boolean = { true }
    ): Result<String> {
        if (!ShizukuManager.hasPermission()) {
            AppLogger.w("ImmersiveController", "hideStatusBar called but Shizuku permission missing")
            return Result.failure(IllegalStateException("Shizuku permission not granted"))
        }

        val namespaces = listOf("secure", "system", "global")
        return visibilityMutex.withLock {
            if (!shouldStillRun() || (expectedRestoreGen != null &&
                    shouldAbortHideForRestore(activeRestores.get(), expectedRestoreGen, restoreGeneration.get()))
            ) {
                return@withLock Result.failure(CancellationException("Hide superseded"))
            }
            val hideClock = PreferencesHelper.isHideClockGroup(context)
            val hideSystemIcons = PreferencesHelper.isHideSystemIcons(context)
            val hideNotificationIcons = PreferencesHelper.isHideNotificationIcons(context)
            val keepIconsInShade = PreferencesHelper.isKeepIconsInShade(context)
            val modeDesc = buildString {
                append(if (resetFirst) "reset->flags" else "flags")
                if (refreshPolicy) append("+policyRefresh")
                append(if (keepIconsInShade) "+shadeIcons" else "+blacklist")
                val groups = listOfNotNull(
                    if (hideClock) "clock" else null,
                    if (hideSystemIcons) "sys" else null,
                    if (hideNotificationIcons) "notif" else null
                )
                append("[").append(groups.joinToString("+").ifEmpty { "none" }).append("]")
            }
            AppLogger.i("ImmersiveController", "Applying hide sequence ($modeDesc)")

            val previousOwned = namespaces.associateWith {
                PreferencesHelper.getAppliedBlacklistSlots(context, it)
            }
            val singleSlots = PreferencesHelper.getSingleIconHidden(context)
            val needsBlacklistRead = !keepIconsInShade ||
                singleSlots.isNotEmpty() ||
                previousOwned.values.any { it.isNotEmpty() }
            val existing = if (needsBlacklistRead) readBlacklists() else null
            val cmd = buildHideCommand(
                hideClock = hideClock,
                keepIconsInShade = keepIconsInShade,
                resetFirst = resetFirst,
                refreshPolicy = refreshPolicy,
                exitDemo = exitDemo,
                hideSystemIcons = hideSystemIcons,
                hideNotificationIcons = hideNotificationIcons,
                existingBlacklists = existing,
                previousOwnedBlacklists = previousOwned,
                singleIconSlots = singleSlots
            )
            if (!shouldStillRun() || (expectedRestoreGen != null &&
                    shouldAbortHideForRestore(activeRestores.get(), expectedRestoreGen, restoreGeneration.get()))
            ) {
                return@withLock Result.failure(CancellationException("Hide superseded"))
            }
            val res = ShizukuManager.executeCommand(cmd)
            if (res.isSuccess) {
                if (existing != null) {
                    val ownedNow = ownedBlacklistSlotsForHide(hideClock, keepIconsInShade) + singleSlots
                    for (ns in namespaces) {
                        val raw = existing[ns] ?: continue
                        PreferencesHelper.setAppliedBlacklistSlots(
                            context, ns,
                            newlyOwnedBlacklistSlotsForNamespace(
                                existingRaw = raw,
                                previousOwnedForNamespace = previousOwned[ns] ?: emptySet(),
                                ownedNow = ownedNow
                            )
                        )
                    }
                }
                if (hideClock || hideSystemIcons || hideNotificationIcons) {
                    AppLogger.i("ImmersiveController", "✓ Status bar hidden ($modeDesc)")
                    Result.success("Status bar hidden")
                } else {
                    AppLogger.i("ImmersiveController", "Status bar disable flags cleared ($modeDesc)")
                    Result.success("No icon groups selected")
                }
            } else {
                AppLogger.w("ImmersiveController", "Hide command returned error: ${res.exceptionOrNull()?.message}")
                res
            }
        }
    }

    /**
     * Applies hide flags without sending `none` first — zero blinking on Pixel/AOSP (#7).
     */
    suspend fun applyQuietHide(
        context: Context,
        refreshPolicy: Boolean = false,
        expectedRestoreGen: Long? = null,
        shouldStillRun: () -> Boolean = { true }
    ): Result<String> {
        return hideStatusBar(
            context = context,
            resetFirst = false,
            refreshPolicy = refreshPolicy,
            exitDemo = false,
            expectedRestoreGen = expectedRestoreGen,
            shouldStillRun = shouldStillRun
        )
    }

    /**
     * Temporarily clears disable flags while the notification shade / QS panel is open (#6).
     */
    suspend fun revealForShade(): Result<String> {
        if (!ShizukuManager.hasPermission()) {
            return Result.failure(IllegalStateException("Shizuku permission not granted"))
        }
        return visibilityMutex.withLock {
            ShizukuManager.executeCommand("cmd statusbar send-disable-flag none")
        }
    }

    /**
     * Temporarily clears policy_control and disable flags while the lock screen
     * (keyguard) is active (#14), leaving icon_blacklist untouched.
     */
    suspend fun revealForLockScreen(
        shouldStillRun: () -> Boolean = { true }
    ): Result<String> {
        if (!ShizukuManager.hasPermission()) {
            return Result.failure(IllegalStateException("Shizuku permission not granted"))
        }
        return visibilityMutex.withLock {
            if (!shouldStillRun()) {
                return@withLock Result.failure(CancellationException("Lock screen reveal superseded"))
            }
            val res = ShizukuManager.executeCommand(buildLockScreenRevealCommand())
            if (res.isSuccess) {
                AppLogger.i("ImmersiveController", "Status bar revealed for lock screen")
            } else {
                AppLogger.w("ImmersiveController", "Lock screen reveal failed: ${res.exceptionOrNull()?.message}")
            }
            res
        }
    }

    /**
     * Re-triggers WindowManager's immersive status bar layout without touching mDisabled1
     * (fixes MagicOS 9 / OneUI 6 shade collapse #9 without flashing disable flags).
     */
    suspend fun refreshPolicyOnly(expectedRestoreGen: Long? = null): Result<String> {
        if (!ShizukuManager.hasPermission()) {
            return Result.failure(IllegalStateException("Shizuku permission not granted"))
        }
        AppLogger.d("ImmersiveController", "Refreshing immersive policy only (no disable-flag reset)")
        return visibilityMutex.withLock {
            if (expectedRestoreGen != null &&
                shouldAbortHideForRestore(activeRestores.get(), expectedRestoreGen, restoreGeneration.get())
            ) {
                return@withLock Result.failure(CancellationException("Policy refresh superseded by restore"))
            }
            ShizukuManager.executeCommand(buildPolicyRefreshOnlyCommand())
        }
    }

    /**
     * 100% Complete Factory Restore: restores all status bar icons, clock, policies,
     * and deletes blacklist keys in a single atomic shell call.
     */
    suspend fun resetToDefault(
        context: Context? = null,
        preserveSingleIconSlots: Boolean = true
    ): Result<String> {
        if (!ShizukuManager.hasPermission()) {
            AppLogger.w("ImmersiveController", "resetToDefault called but Shizuku permission missing")
            return Result.failure(IllegalStateException("Shizuku permission not granted"))
        }

        AppLogger.i("ImmersiveController", "Executing 100% factory restore sequence...")
        activeRestores.incrementAndGet()
        restoreGeneration.incrementAndGet()
        return try {
            visibilityMutex.withLock {
                val existing = if (context != null) readBlacklists() else null
                val trackedOwned = context?.let { ctx ->
                    listOf("secure", "system", "global").associateWith {
                        PreferencesHelper.getAppliedBlacklistSlots(ctx, it)
                    }
                } ?: emptyMap()
                val singleSlots = if (context != null && preserveSingleIconSlots) {
                    PreferencesHelper.getSingleIconHidden(context)
                } else {
                    emptySet()
                }
                val res = ShizukuManager.executeCommand(
                    buildResetCommand(
                        existingBlacklists = existing,
                        ownedSlotsByNamespace = trackedOwned,
                        singleIconSlots = singleSlots
                    )
                )
                if (res.isSuccess) {
                    if (context != null && existing != null) {
                        // Tracked ownership is cleared only for namespaces actually
                        // merged above — and re-seeded with the single-icon slots
                        // this restore deliberately kept applied, so a later
                        // unhide toggle can still remove exactly those.
                        for (ns in existing.keys) {
                            val raw = existing[ns] ?: continue
                            PreferencesHelper.setAppliedBlacklistSlots(
                                context, ns,
                                newlyOwnedBlacklistSlotsForNamespace(
                                    existingRaw = raw,
                                    previousOwnedForNamespace = trackedOwned[ns] ?: emptySet(),
                                    ownedNow = singleSlots
                                )
                            )
                        }
                    }
                    AppLogger.i("ImmersiveController", "✓ Factory restore completed")
                    Result.success("Status bar restored to default")
                } else {
                    AppLogger.w("ImmersiveController", "Factory restore warning: ${res.exceptionOrNull()?.message}")
                    res
                }
            }
        } finally {
            activeRestores.decrementAndGet()
        }
    }

    /**
     * Applies the user's per-icon choices to `icon_blacklist` only (policy
     * and disable flags untouched). Fail-closed: an unreadable list aborts
     * without writing anything.
     */
    suspend fun applySingleIconBlacklist(context: Context): Result<String> {
        if (!ShizukuManager.hasPermission()) {
            return Result.failure(IllegalStateException("Shizuku permission not granted"))
        }
        if (!PreferencesHelper.isSingleIconHideSupported()) {
            return Result.failure(UnsupportedOperationException("Single-icon hide not supported on this ROM"))
        }
        return visibilityMutex.withLock {
            val existing = readBlacklists()
                ?: return@withLock Result.failure(IllegalStateException("Could not read icon_blacklist; left unchanged"))
            val namespaces = listOf("secure", "system", "global")
            val previousOwned = namespaces.associateWith {
                PreferencesHelper.getAppliedBlacklistSlots(context, it)
            }
            val singleSlots = PreferencesHelper.getSingleIconHidden(context)
            val cmd = buildSingleIconCommand(existing, previousOwned, singleSlots)
            if (cmd.isBlank()) {
                return@withLock Result.failure(IllegalStateException("Nothing to apply"))
            }
            val res = ShizukuManager.executeCommand(cmd)
            if (res.isSuccess) {
                for (ns in namespaces) {
                    val raw = existing[ns] ?: continue
                    PreferencesHelper.setAppliedBlacklistSlots(
                        context, ns,
                        newlyOwnedBlacklistSlotsForNamespace(
                            existingRaw = raw,
                            previousOwnedForNamespace = previousOwned[ns] ?: emptySet(),
                            ownedNow = singleSlots
                        )
                    )
                }
                AppLogger.i("ImmersiveController", "Single-icon blacklist applied: $singleSlots")
            } else {
                AppLogger.w("ImmersiveController", "Single-icon apply failed: ${res.exceptionOrNull()?.message}")
            }
            res
        }
    }

    /**
     * Union of slots currently in `icon_blacklist` across namespaces, or
     * null when unreadable. Used for auto-sync: slots hidden by other apps
     * (e.g. QuickStar) show as hidden in CleanBar's individual list too.
     */
    suspend fun currentBlacklistSlots(): Set<String>? {
        val existing = readBlacklists() ?: return null
        return existing.values.flatMap { parseBlacklistSlots(it) }.toSet()
    }

    /**
     * Explicit one-icon takeover: removes [slot] from the blacklist even
     * when another app put it there. Only called after the user confirms
     * "Take control" for that icon in the UI dialog.
     */
    suspend fun forceRemoveBlacklistSlot(context: Context, slot: String): Result<String> {
        if (!ShizukuManager.hasPermission()) {
            return Result.failure(IllegalStateException("Shizuku permission not granted"))
        }
        if (!PreferencesHelper.isSafeBlacklistSlot(slot)) {
            return Result.failure(IllegalArgumentException("Invalid icon slot name"))
        }
        return visibilityMutex.withLock {
            val existing = readBlacklists()
                ?: return@withLock Result.failure(IllegalStateException("Could not read icon_blacklist; left unchanged"))
            val namespaces = listOf("secure", "system", "global")
            val previousOwned = namespaces.associateWith {
                PreferencesHelper.getAppliedBlacklistSlots(context, it)
            }
            val singleSlots = PreferencesHelper.getSingleIconHidden(context) - slot
            val cmd = buildForceRemoveSlotCommand(existing, previousOwned, singleSlots, slot)
            if (cmd.isBlank()) {
                return@withLock Result.failure(IllegalStateException("Nothing to apply"))
            }
            val res = ShizukuManager.executeCommand(cmd)
            if (res.isSuccess) {
                for (ns in namespaces) {
                    val raw = existing[ns] ?: continue
                    PreferencesHelper.setAppliedBlacklistSlots(
                        context, ns,
                        newlyOwnedBlacklistSlotsForNamespace(
                            existingRaw = raw,
                            previousOwnedForNamespace = previousOwned[ns] ?: emptySet(),
                            ownedNow = singleSlots
                        )
                    )
                }
                AppLogger.i("ImmersiveController", "Force-removed blacklist slot (user takeover): $slot")
            }
            res
        }
    }

    /**
     * Reads icon_blacklist from all three namespaces in one shell call so
     * hide/restore can merge-remove CleanBar slots instead of wiping user
     * entries (e.g. QuickStar). Returns null when unreadable (legacy fallback).
     */
    /**
     * Pure parser for [readBlacklists] output. Requires all three markers
     * in order and a non-empty section per namespace (`settings get`
     * prints "null" when unset, so an empty section means truncation).
     * Returns null on any malformation so callers fail closed.
     */
    internal fun parseBlacklistsOutput(raw: String): Map<String, String>? {
        val sIdx = raw.indexOf("===S===")
        val yIdx = raw.indexOf("===Y===")
        val gIdx = raw.indexOf("===G===")
        if (sIdx < 0 || yIdx <= sIdx || gIdx <= yIdx) return null
        val secure = raw.substringAfter("===S===", "").substringBefore("===Y===").trim()
        val system = raw.substringAfter("===Y===", "").substringBefore("===G===").trim()
        val global = raw.substringAfter("===G===", "").trim()
        if (secure.isEmpty() || system.isEmpty() || global.isEmpty()) return null
        return mapOf("secure" to secure, "system" to system, "global" to global)
    }

    suspend fun readBlacklists(): Map<String, String>? {
        if (!ShizukuManager.hasPermission()) return null
        val script = "echo \"===S===\"; settings get secure icon_blacklist 2>/dev/null; " +
            "echo \"===Y===\"; settings get system icon_blacklist 2>/dev/null; " +
            "echo \"===G===\"; settings get global icon_blacklist 2>/dev/null"
        // Short timeout: this read runs before every hide/reset, including
        // inside time-boxed receivers. Strict markers: partial output is
        // treated as unreadable (null) so callers fail closed instead of
        // mistaking a missing namespace for an empty user list.
        val res = ShizukuManager.executeCommand(script, timeoutSeconds = 2L)
        val raw = res.getOrNull() ?: return null
        return parseBlacklistsOutput(raw)
    }

    internal fun parseSystemStateOutput(raw: String): Triple<String, String, String>? {
        val pIdx = raw.indexOf("===P===")
        val bIdx = raw.indexOf("===B===")
        val dIdx = raw.indexOf("===D===")
        if (pIdx < 0 || bIdx <= pIdx || dIdx <= bIdx) return null
        val policy = raw.substringAfter("===P===", "").substringBefore("===B===").trim()
        val blacklist = raw.substringAfter("===B===", "").substringBefore("===D===").trim()
        val disabled = raw.substringAfter("===D===", "").trim()
        if (policy.isEmpty() || blacklist.isEmpty()) return null
        return Triple(policy, blacklist, disabled)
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
        return parseSystemStateOutput(raw)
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
            isHiddenStateExcludingSingleIcons(
                policyControl = state.first,
                secureBlacklist = state.second,
                statusBarDump = state.third,
                singleIconSlots = PreferencesHelper.getSingleIconHidden(context)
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
        if (!ShizukuManager.hasPermission() || activeRestores.get() > 0) return false
        val state = readSystemState() ?: return false
        val expectedMask = buildDisableFlagMask(
            hideClock = PreferencesHelper.isHideClockGroup(context),
            hideSystemIcons = PreferencesHelper.isHideSystemIcons(context),
            hideNotificationIcons = PreferencesHelper.isHideNotificationIcons(context)
        )
        // Full hide expects the immersive policy; partial hides must have it cleared.
        val policyOk = if (expectedMask == CLEANBAR_DISABLE_MASK) {
            parseIsPolicyHidden(state.first)
        } else {
            !parseIsPolicyHidden(state.first)
        }
        val disabledOk = (parseDisabledMask(state.third) and expectedMask) == expectedMask
        val blacklistOk = if (PreferencesHelper.isKeepIconsInShade(context)) {
            true
        } else {
            parseIsBlacklistHidden(state.second)
        }
        return !(policyOk && disabledOk && blacklistOk)
    }

    internal fun parseForegroundPackage(probeOutput: String): String? {
        val match = FOREGROUND_PKG_REGEX.find(probeOutput) ?: return null
        return match.groupValues[1].takeIf { it.contains('.') }
    }

    /**
     * Returns the foreground (focused) app package from WindowManager dumpsys.
     * Used by the per-app rules watcher; parses the same mCurrentFocus line
     * as the shade probe but extracts the package instead of a boolean.
     */
    suspend fun currentForegroundPackage(): String? {
        if (!ShizukuManager.hasPermission()) return null
        val cmd = "(dumpsys window displays 2>/dev/null | grep -m1 'mCurrentFocus') || " +
            "(dumpsys window 2>/dev/null | grep -m1 'mCurrentFocus') || true"
        val output = ShizukuManager.executeCommand(cmd, timeoutSeconds = 3L).getOrNull() ?: return null
        return parseForegroundPackage(output)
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
