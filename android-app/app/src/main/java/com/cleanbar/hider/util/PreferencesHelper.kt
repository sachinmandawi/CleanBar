package com.cleanbar.hider.util

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import com.cleanbar.hider.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

enum class AppRuleMode { HIDE, SHOW }

enum class AppRulesGlobalMode { SELECTED_ONLY, ALL_EXCEPT }

enum class AppRuleDecision { HIDE, SHOW, DEFAULT }

object PreferencesHelper {

    private const val PREFS_NAME = "cleanbar_prefs"
    private const val KEY_PERSISTENT_MODE = "key_persistent_mode"
    private const val KEY_TARGET_HIDDEN = "key_target_hidden"
    private const val KEY_REVEAL_IN_SHADE = "key_reveal_in_shade"

    // Per-group icon hiding (all default true = original full hide)
    private const val KEY_HIDE_CLOCK_GROUP = "key_hide_clock_group"
    private const val KEY_HIDE_SYSTEM_ICONS = "key_hide_system_icons"
    private const val KEY_HIDE_NOTIFICATION_ICONS = "key_hide_notification_icons"

    // Daily schedule
    private const val KEY_SCHEDULE_ENABLED = "key_schedule_enabled"
    private const val KEY_SCHEDULE_HIDE_HOUR = "key_schedule_hide_hour"
    private const val KEY_SCHEDULE_HIDE_MINUTE = "key_schedule_hide_minute"
    private const val KEY_SCHEDULE_SHOW_HOUR = "key_schedule_show_hour"
    private const val KEY_SCHEDULE_SHOW_MINUTE = "key_schedule_show_minute"
    private const val KEY_SCHEDULE_DAYS = "key_schedule_days"

    // Battery % spoof (temporary)
    private const val KEY_BATTERY_SPOOF_ENABLED = "key_battery_spoof_enabled"
    private const val KEY_BATTERY_SPOOF_LEVEL = "key_battery_spoof_level"
    private const val KEY_BATTERY_SPOOF_CHARGING = "key_battery_spoof_charging"
    private const val KEY_BATTERY_RESET_MINUTES = "key_battery_reset_minutes"
    private const val KEY_BATTERY_RESET_AT = "key_battery_reset_at"

    // Per-app rules: entries are "package|HIDE" / "package|SHOW"
    private const val KEY_APP_RULES = "key_app_rules"
    private const val KEY_APP_RULES_ENABLED = "key_app_rules_enabled"
    private const val KEY_APP_RULES_MODE = "key_app_rules_mode"
    private const val KEY_LAST_UPDATE_CHECK_MS = "key_last_update_check_ms"
    private const val KEY_LAST_UPDATE_NOTIF_CHECK_MS = "key_last_update_notif_check_ms"
    private const val KEY_LAST_SEEN_WHATS_NEW = "key_last_seen_whats_new_version"
    private const val KEY_UPDATE_NOTIFICATIONS_ENABLED = "key_update_notifications_enabled"
    private const val KEY_LAST_NOTIFIED_UPDATE_VERSION = "key_last_notified_update_version"

    // Icon slots CleanBar itself wrote into icon_blacklist on the last hide.
    // Restore removes only these, preserving user/QuickStar entries (e.g. a
    // QuickStar-hidden VPN icon must stay hidden after CleanBar exits a hide).
    // Tracked per namespace (secure/system/global): ownership in one
    // namespace must never leak into another.
    private const val KEY_APPLIED_BLACKLIST_SLOTS = "key_applied_blacklist_slots"
    private const val KEY_APPLIED_BLACKLIST_PREFIX = "key_applied_blacklist_"

    // Desired hidden state deferred because Shizuku was unavailable when a
    // schedule/boot transition fired. Reconciled on service start, Shizuku
    // (re)connect, and the periodic watcher. Absent = nothing pending.
    // Expires after 48h so a forgotten transition can never apply forever
    // outside its window (next schedule alarm / manual toggle supersedes).
    private const val KEY_PENDING_TARGET_HIDDEN = "key_pending_target_hidden"
    private const val KEY_PENDING_SET_AT_MS = "key_pending_target_hidden_set_at_ms"
    private const val PENDING_EXPIRY_MS = 48L * 60L * 60L * 1000L

    // Per-icon hide choices (slot names hidden individually, QuickStar-style).
    // Applied via icon_blacklist merge; preserved across global hide/restore.
    private const val KEY_SINGLE_ICON_HIDDEN = "key_single_icon_hidden"
    private const val KEY_SINGLE_ICON_EXPANDED = "key_single_icon_expanded"

    private val BLACKLIST_NAMESPACES = listOf("secure", "system", "global")
    internal val SAFE_BLACKLIST_SLOT_REGEX = Regex("^[A-Za-z0-9_.-]+$")

    internal fun isSafeBlacklistSlot(slot: String): Boolean =
        slot.isNotEmpty() && SAFE_BLACKLIST_SLOT_REGEX.matches(slot)

    internal fun sanitizeBlacklistSlots(rawSlots: Collection<String>): Set<String> =
        rawSlots.map { it.trim() }.filter { isSafeBlacklistSlot(it) }.toSet()

    internal fun sanitizeAnimScale(raw: Double): Float? =
        if (raw.isFinite()) raw.toFloat().coerceIn(0f, 10f) else null

    // Cached animation scales (prevents 1x -> actual flash when opening Animation page)
    private const val KEY_ANIM_WINDOW = "key_anim_window"
    private const val KEY_ANIM_TRANSITION = "key_anim_transition"
    private const val KEY_ANIM_ANIMATOR = "key_anim_animator"

    private val ALLOWED_RESET_MINUTES = setOf(5, 15, 30)

    private val ALL_DAYS = setOf(
        Calendar.SUNDAY.toString(),
        Calendar.MONDAY.toString(),
        Calendar.TUESDAY.toString(),
        Calendar.WEDNESDAY.toString(),
        Calendar.THURSDAY.toString(),
        Calendar.FRIDAY.toString(),
        Calendar.SATURDAY.toString()
    )

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    /**
     * OEMs whose SystemUI redraws the clock even while mDisabled1 stays set (#8: OriginOS/Vivo).
     * Kept OFF by default on Pixel, Samsung, Xiaomi/HyperOS, Honor, etc. to prevent flicker (#7).
     */
    fun isAggressiveOemDevice(): Boolean {
        val mfr = (Build.MANUFACTURER ?: "").lowercase(Locale.ROOT)
        val brand = (Build.BRAND ?: "").lowercase(Locale.ROOT)
        val combined = "$mfr $brand"
        return combined.contains("vivo") || combined.contains("iqoo")
    }

    fun isPersistentModeEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_PERSISTENT_MODE, false)
    }

    fun setPersistentModeEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_PERSISTENT_MODE, enabled).apply()
    }

    fun isTargetHidden(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_TARGET_HIDDEN, false)
    }

    fun setTargetHidden(context: Context, isHidden: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_TARGET_HIDDEN, isHidden).apply()
    }

    /**
     * Always true: avoids writing wifi/bluetooth/battery/clock into icon_blacklist so
     * icons remain visible when pulling down the notification shade / Quick Settings (#10, #6).
     */
    fun isKeepIconsInShade(context: Context): Boolean = true

    /* ── Per-group icon hiding ── */

    fun isHideClockGroup(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_HIDE_CLOCK_GROUP, true)

    fun setHideClockGroup(context: Context, hide: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_HIDE_CLOCK_GROUP, hide).apply()
    }

    fun isHideSystemIcons(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_HIDE_SYSTEM_ICONS, true)

    fun setHideSystemIcons(context: Context, hide: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_HIDE_SYSTEM_ICONS, hide).apply()
    }

    fun isHideNotificationIcons(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_HIDE_NOTIFICATION_ICONS, true)

    fun setHideNotificationIcons(context: Context, hide: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_HIDE_NOTIFICATION_ICONS, hide).apply()
    }

    fun hasAnyHiddenGroup(context: Context): Boolean =
        isHideClockGroup(context) || isHideSystemIcons(context) || isHideNotificationIcons(context)

    /**
     * Hides the status bar clock when the bar is hidden (per-group preference).
     * Users who want the clock in Quick Settings can enable "Show Clock on Pull" (#6).
     */
    fun isHideClock(context: Context): Boolean = isHideClockGroup(context)

    /**
     * Temporarily clears disable flags while the Quick Settings / notification shade is open
     * so the clock and icons appear on ROMs where DISABLE_CLOCK also hides them in QS (#6).
     */
    fun isRevealInShadeEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_REVEAL_IN_SHADE, false)
    }

    fun setRevealInShadeEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_REVEAL_IN_SHADE, enabled).apply()
    }

    /**
     * Automatic per-OEM guard: ON only for Vivo/iQOO (OriginOS/FuntouchOS) where SystemUI
     * redraws the clock even while mDisabled1 stays set (#8). OFF everywhere else (#7).
     */
    fun isOemClockGuardEnabled(context: Context): Boolean = isAggressiveOemDevice()

    /**
     * Always true when Auto-Reapply is active: watches NotificationShade collapse (since
     * ACTION_CLOSE_SYSTEM_DIALOGS is blocked on Android 12–15) and re-applies immersive policy (#9).
     */
    fun isReapplyOnShadeCloseEnabled(context: Context): Boolean = true

    /* ── Daily Schedule ── */
    fun isScheduleEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_SCHEDULE_ENABLED, false)
    }

    fun setScheduleEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_SCHEDULE_ENABLED, enabled).apply()
    }

    fun getScheduleHideHour(context: Context): Int =
        getPrefs(context).getInt(KEY_SCHEDULE_HIDE_HOUR, 22)

    fun getScheduleHideMinute(context: Context): Int =
        getPrefs(context).getInt(KEY_SCHEDULE_HIDE_MINUTE, 0)

    fun getScheduleShowHour(context: Context): Int =
        getPrefs(context).getInt(KEY_SCHEDULE_SHOW_HOUR, 7)

    fun getScheduleShowMinute(context: Context): Int =
        getPrefs(context).getInt(KEY_SCHEDULE_SHOW_MINUTE, 0)

    fun getScheduleDays(context: Context): Set<Int> {
        val stored = getPrefs(context).getStringSet(KEY_SCHEDULE_DAYS, ALL_DAYS) ?: ALL_DAYS
        val parsed = stored.mapNotNull { it.toIntOrNull() }.filter { it in 1..7 }.toSet()
        return if (parsed.isEmpty()) ALL_DAYS.map { it.toInt() }.toSet() else parsed
    }

    fun saveSchedule(
        context: Context,
        enabled: Boolean,
        hideHour: Int,
        hideMinute: Int,
        showHour: Int,
        showMinute: Int,
        daysOfWeek: Set<Int>
    ) {
        val cleanDays = daysOfWeek.filter { it in 1..7 }.map { it.toString() }.toSet()
        getPrefs(context).edit()
            .putBoolean(KEY_SCHEDULE_ENABLED, enabled)
            .putInt(KEY_SCHEDULE_HIDE_HOUR, hideHour.coerceIn(0, 23))
            .putInt(KEY_SCHEDULE_HIDE_MINUTE, hideMinute.coerceIn(0, 59))
            .putInt(KEY_SCHEDULE_SHOW_HOUR, showHour.coerceIn(0, 23))
            .putInt(KEY_SCHEDULE_SHOW_MINUTE, showMinute.coerceIn(0, 59))
            .putStringSet(KEY_SCHEDULE_DAYS, cleanDays)
            .apply()
    }

    /* ── Battery % Spoof (Temporary) ── */
    fun isBatterySpoofEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_BATTERY_SPOOF_ENABLED, false)
    }

    fun setBatterySpoofEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_BATTERY_SPOOF_ENABLED, enabled).apply()
    }

    fun getBatterySpoofLevel(context: Context): Int {
        return getPrefs(context).getInt(KEY_BATTERY_SPOOF_LEVEL, 85).coerceIn(1, 100)
    }

    fun setBatterySpoofLevel(context: Context, level: Int) {
        getPrefs(context).edit().putInt(KEY_BATTERY_SPOOF_LEVEL, level.coerceIn(1, 100)).apply()
    }

    fun isBatterySpoofCharging(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_BATTERY_SPOOF_CHARGING, false)
    }

    fun setBatterySpoofCharging(context: Context, charging: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_BATTERY_SPOOF_CHARGING, charging).apply()
    }

    fun getBatteryResetMinutes(context: Context): Int {
        val raw = getPrefs(context).getInt(KEY_BATTERY_RESET_MINUTES, 15)
        return if (raw in ALLOWED_RESET_MINUTES) raw else 15
    }

    fun setBatteryResetMinutes(context: Context, minutes: Int) {
        val clean = if (minutes in ALLOWED_RESET_MINUTES) minutes else 15
        getPrefs(context).edit().putInt(KEY_BATTERY_RESET_MINUTES, clean).apply()
    }

    fun getBatteryResetAtMillis(context: Context): Long {
        val triggerAt = getPrefs(context).getLong(KEY_BATTERY_RESET_AT, 0L)
        return if (triggerAt > 0L) triggerAt else 0L
    }

    fun setBatteryResetAtMillis(context: Context, triggerAtMillis: Long) {
        getPrefs(context).edit().putLong(KEY_BATTERY_RESET_AT, triggerAtMillis).apply()
    }

    fun clearBatteryResetAt(context: Context) {
        getPrefs(context).edit().remove(KEY_BATTERY_RESET_AT).apply()
    }

    fun clearBatterySpoofState(context: Context) {
        getPrefs(context).edit()
            .putBoolean(KEY_BATTERY_SPOOF_ENABLED, false)
            .putBoolean(KEY_BATTERY_SPOOF_CHARGING, false)
            .remove(KEY_BATTERY_RESET_AT)
            .apply()
    }

    /* ── Cached Animation Scales ── */
    fun getCachedAnimationScale(context: Context, key: String): Float? {
        val prefKey = animPrefKey(key) ?: return null
        val prefs = getPrefs(context)
        return if (prefs.contains(prefKey)) prefs.getFloat(prefKey, 1f) else null
    }

    fun setCachedAnimationScale(context: Context, key: String, scale: Float) {
        val prefKey = animPrefKey(key) ?: return
        getPrefs(context).edit().putFloat(prefKey, scale).apply()
    }

    fun setCachedAnimationScales(context: Context, window: Float, transition: Float, animator: Float) {
        getPrefs(context).edit()
            .putFloat(KEY_ANIM_WINDOW, window)
            .putFloat(KEY_ANIM_TRANSITION, transition)
            .putFloat(KEY_ANIM_ANIMATOR, animator)
            .apply()
    }

    fun getCachedAnimationScales(context: Context): Triple<Float, Float, Float>? {
        val prefs = getPrefs(context)
        if (!prefs.contains(KEY_ANIM_WINDOW) &&
            !prefs.contains(KEY_ANIM_TRANSITION) &&
            !prefs.contains(KEY_ANIM_ANIMATOR)
        ) {
            return null
        }
        return Triple(
            prefs.getFloat(KEY_ANIM_WINDOW, 1f),
            prefs.getFloat(KEY_ANIM_TRANSITION, 1f),
            prefs.getFloat(KEY_ANIM_ANIMATOR, 1f)
        )
    }

    private fun animPrefKey(settingKey: String): String? = when (settingKey) {
        "window_animation_scale" -> KEY_ANIM_WINDOW
        "transition_animation_scale" -> KEY_ANIM_TRANSITION
        "animator_duration_scale" -> KEY_ANIM_ANIMATOR
        else -> null
    }

    /* ── Per-app rules ── */

    internal fun parseAppRules(entries: Set<String>): Map<String, AppRuleMode> {
        val result = mutableMapOf<String, AppRuleMode>()
        for (entry in entries) {
            val parts = entry.split("|")
            if (parts.size != 2) continue
            val pkg = parts[0].trim()
            val mode = runCatching { AppRuleMode.valueOf(parts[1].trim()) }.getOrNull() ?: continue
            if (pkg.isNotEmpty()) result[pkg] = mode
        }
        return result
    }

    internal fun serializeAppRules(rules: Map<String, AppRuleMode>): Set<String> {
        return rules.entries.map { "${it.key}|${it.value.name}" }.toSet()
    }

    internal fun inferGlobalMode(
        rules: Map<String, AppRuleMode>,
        targetHidden: Boolean
    ): AppRulesGlobalMode {
        val hasHide = rules.values.any { it == AppRuleMode.HIDE }
        val hasShow = rules.values.any { it == AppRuleMode.SHOW }
        return when {
            hasShow && !hasHide -> AppRulesGlobalMode.ALL_EXCEPT
            hasHide && !hasShow -> AppRulesGlobalMode.SELECTED_ONLY
            hasHide && hasShow -> if (targetHidden) AppRulesGlobalMode.ALL_EXCEPT else AppRulesGlobalMode.SELECTED_ONLY
            else -> AppRulesGlobalMode.SELECTED_ONLY
        }
    }

    internal fun hasMixedLegacyRules(rules: Map<String, AppRuleMode>): Boolean =
        rules.values.any { it == AppRuleMode.HIDE } && rules.values.any { it == AppRuleMode.SHOW }

    internal fun getSelectedPackagesForMode(
        rules: Map<String, AppRuleMode>,
        mode: AppRulesGlobalMode,
        hasExplicitMode: Boolean
    ): Set<String> {
        if (!hasExplicitMode && hasMixedLegacyRules(rules)) {
            val wanted = if (mode == AppRulesGlobalMode.SELECTED_ONLY) AppRuleMode.HIDE else AppRuleMode.SHOW
            return rules.filterValues { it == wanted }.keys.toSet()
        }
        return rules.keys.toSet()
    }

    internal fun evaluateAppRule(
        pkg: String,
        rulesEnabled: Boolean,
        mode: AppRulesGlobalMode,
        selectedPackages: Set<String>
    ): AppRuleDecision {
        if (!rulesEnabled || selectedPackages.isEmpty()) return AppRuleDecision.DEFAULT
        return when (mode) {
            AppRulesGlobalMode.SELECTED_ONLY ->
                if (pkg in selectedPackages) AppRuleDecision.HIDE else AppRuleDecision.DEFAULT
            AppRulesGlobalMode.ALL_EXCEPT ->
                if (pkg in selectedPackages) AppRuleDecision.SHOW else AppRuleDecision.HIDE
        }
    }

    internal fun evaluateAppRuleDecision(
        pkg: String,
        rulesEnabled: Boolean,
        mode: AppRulesGlobalMode,
        hasExplicitMode: Boolean,
        rules: Map<String, AppRuleMode>
    ): AppRuleDecision {
        if (!rulesEnabled || rules.isEmpty()) return AppRuleDecision.DEFAULT
        if (!hasExplicitMode && hasMixedLegacyRules(rules)) {
            return when (rules[pkg]) {
                AppRuleMode.HIDE -> AppRuleDecision.HIDE
                AppRuleMode.SHOW -> AppRuleDecision.SHOW
                null -> AppRuleDecision.DEFAULT
            }
        }
        return evaluateAppRule(pkg, rulesEnabled, mode, rules.keys)
    }

    internal fun shouldKeepAlive(
        persistentMode: Boolean,
        targetHidden: Boolean,
        appRulesEnabled: Boolean,
        hasRules: Boolean
    ): Boolean = (persistentMode && targetHidden) || (appRulesEnabled && hasRules)

    fun getAppRules(context: Context): Map<String, AppRuleMode> {
        val stored = getPrefs(context).getStringSet(KEY_APP_RULES, emptySet()) ?: emptySet()
        return parseAppRules(stored)
    }

    fun setAppRule(context: Context, pkg: String, mode: AppRuleMode?) {
        val rules = getAppRules(context).toMutableMap()
        if (mode == null) rules.remove(pkg) else rules[pkg] = mode
        getPrefs(context).edit().putStringSet(KEY_APP_RULES, serializeAppRules(rules)).apply()
    }

    fun isAppRulesEnabled(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_APP_RULES_ENABLED, true)

    fun setAppRulesEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_APP_RULES_ENABLED, enabled).apply()
    }

    fun hasExplicitAppRulesMode(context: Context): Boolean =
        getPrefs(context).contains(KEY_APP_RULES_MODE)

    fun getAppRulesGlobalMode(context: Context): AppRulesGlobalMode {
        val stored = getPrefs(context).getString(KEY_APP_RULES_MODE, null)
        val parsed = stored?.let { runCatching { AppRulesGlobalMode.valueOf(it) }.getOrNull() }
        if (parsed != null) return parsed
        return inferGlobalMode(getAppRules(context), isTargetHidden(context))
    }

    fun getSelectedAppPackages(context: Context): Set<String> {
        val rules = getAppRules(context)
        val explicit = hasExplicitAppRulesMode(context)
        val mode = getAppRulesGlobalMode(context)
        return getSelectedPackagesForMode(rules, mode, explicit)
    }

    fun setAppRulesSelection(
        context: Context,
        mode: AppRulesGlobalMode,
        packages: Set<String>
    ) {
        val ruleMode = if (mode == AppRulesGlobalMode.SELECTED_ONLY) AppRuleMode.HIDE else AppRuleMode.SHOW
        val map = packages.filter { it.isNotBlank() }.associateWith { ruleMode }
        getPrefs(context).edit()
            .putString(KEY_APP_RULES_MODE, mode.name)
            .putStringSet(KEY_APP_RULES, serializeAppRules(map))
            .apply()
    }

    fun hasAnyAppRules(context: Context): Boolean = getAppRules(context).isNotEmpty()

    fun isAppRulesActive(context: Context): Boolean =
        isAppRulesEnabled(context) && hasAnyAppRules(context)

    fun shouldKeepAlive(context: Context): Boolean = shouldKeepAlive(
        persistentMode = isPersistentModeEnabled(context),
        targetHidden = isTargetHidden(context),
        appRulesEnabled = isAppRulesEnabled(context),
        hasRules = hasAnyAppRules(context)
    )

    /* ── Update check cooldown ── */

    fun getLastUpdateCheckMs(context: Context): Long =
        getPrefs(context).getLong(KEY_LAST_UPDATE_CHECK_MS, 0L)

    fun setLastUpdateCheckMs(context: Context, value: Long) {
        getPrefs(context).edit().putLong(KEY_LAST_UPDATE_CHECK_MS, value).apply()
    }

    fun getLastUpdateNotifCheckMs(context: Context): Long =
        getPrefs(context).getLong(KEY_LAST_UPDATE_NOTIF_CHECK_MS, 0L)

    fun setLastUpdateNotifCheckMs(context: Context, value: Long) {
        getPrefs(context).edit().putLong(KEY_LAST_UPDATE_NOTIF_CHECK_MS, value).apply()
    }

    fun getLastSeenWhatsNewVersion(context: Context): String? =
        getPrefs(context).getString(KEY_LAST_SEEN_WHATS_NEW, null)

    fun setLastSeenWhatsNewVersion(context: Context, version: String) {
        getPrefs(context).edit().putString(KEY_LAST_SEEN_WHATS_NEW, version).apply()
    }

    fun isUpdateNotificationsEnabled(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_UPDATE_NOTIFICATIONS_ENABLED, true)

    fun setUpdateNotificationsEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_UPDATE_NOTIFICATIONS_ENABLED, enabled).apply()
    }

    fun getLastNotifiedUpdateVersion(context: Context): String? =
        getPrefs(context).getString(KEY_LAST_NOTIFIED_UPDATE_VERSION, null)

    fun setLastNotifiedUpdateVersion(context: Context, version: String?) {
        val editor = getPrefs(context).edit()
        if (version.isNullOrBlank()) editor.remove(KEY_LAST_NOTIFIED_UPDATE_VERSION)
        else editor.putString(KEY_LAST_NOTIFIED_UPDATE_VERSION, version)
        editor.apply()
    }

    /* ── Applied icon_blacklist ownership (CleanBar-written slots only) ── */

    private fun migrateLegacyBlacklistSlotsIfNeeded(prefs: SharedPreferences) {
        synchronized(this) {
            if (!prefs.contains(KEY_APPLIED_BLACKLIST_SLOTS)) return
            val legacy = prefs.getStringSet(KEY_APPLIED_BLACKLIST_SLOTS, emptySet())
                ?.toSet().orEmpty()
            val editor = prefs.edit()
            if (legacy.isNotEmpty()) {
                for (ns in BLACKLIST_NAMESPACES) {
                    val key = KEY_APPLIED_BLACKLIST_PREFIX + ns
                    if (!prefs.contains(key)) {
                        editor.putStringSet(key, legacy)
                    }
                }
            }
            editor.remove(KEY_APPLIED_BLACKLIST_SLOTS).apply()
        }
    }

    fun getAppliedBlacklistSlots(context: Context, namespace: String): Set<String> {
        val prefs = getPrefs(context)
        migrateLegacyBlacklistSlotsIfNeeded(prefs)
        return prefs.getStringSet(KEY_APPLIED_BLACKLIST_PREFIX + namespace, emptySet())
            ?.toSet().orEmpty()
    }

    fun setAppliedBlacklistSlots(context: Context, namespace: String, slots: Set<String>) {
        val prefs = getPrefs(context)
        migrateLegacyBlacklistSlotsIfNeeded(prefs)
        val editor = prefs.edit()
        val key = KEY_APPLIED_BLACKLIST_PREFIX + namespace
        if (slots.isEmpty()) editor.remove(key) else editor.putStringSet(key, slots.toSet())
        editor.apply()
    }

    fun clearAppliedBlacklistSlots(context: Context) {
        val editor = getPrefs(context).edit()
        editor.remove(KEY_APPLIED_BLACKLIST_SLOTS)
        BLACKLIST_NAMESPACES.forEach { editor.remove(KEY_APPLIED_BLACKLIST_PREFIX + it) }
        editor.apply()
    }

    /* ── Deferred desired visibility (pending schedule/boot transition) ── */

    fun getPendingTargetHidden(context: Context): Boolean? {
        val prefs = getPrefs(context)
        if (!prefs.contains(KEY_PENDING_TARGET_HIDDEN)) return null
        val setAt = prefs.getLong(KEY_PENDING_SET_AT_MS, 0L)
        if (setAt > 0L && System.currentTimeMillis() - setAt > PENDING_EXPIRY_MS) {
            setPendingTargetHidden(context, null)
            return null
        }
        return prefs.getBoolean(KEY_PENDING_TARGET_HIDDEN, false)
    }

    fun setPendingTargetHidden(context: Context, hidden: Boolean?) {
        val editor = getPrefs(context).edit()
        if (hidden == null) {
            editor.remove(KEY_PENDING_TARGET_HIDDEN).remove(KEY_PENDING_SET_AT_MS)
        } else {
            editor.putBoolean(KEY_PENDING_TARGET_HIDDEN, hidden)
                .putLong(KEY_PENDING_SET_AT_MS, System.currentTimeMillis())
        }
        editor.apply()
    }

    /* ── Single-icon hide (per-slot choices + ROM support detection) ── */

    fun getSingleIconHidden(context: Context): Set<String> =
        sanitizeBlacklistSlots(
            getPrefs(context).getStringSet(KEY_SINGLE_ICON_HIDDEN, emptySet())?.toSet().orEmpty()
        )

    fun setSingleIconHiddenSlot(context: Context, slot: String, hidden: Boolean) {
        val updated = getSingleIconHidden(context).toMutableSet()
        if (hidden) updated.add(slot) else updated.remove(slot)
        val editor = getPrefs(context).edit()
        if (updated.isEmpty()) editor.remove(KEY_SINGLE_ICON_HIDDEN)
        else editor.putStringSet(KEY_SINGLE_ICON_HIDDEN, updated)
        editor.apply()
    }

    fun isSingleIconExpanded(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_SINGLE_ICON_EXPANDED, true)

    fun setSingleIconExpanded(context: Context, expanded: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_SINGLE_ICON_EXPANDED, expanded).apply()
    }

    /**
     * ROMs whose SystemUI ignores `icon_blacklist` (verified on HyperOS;
     * also reported for OriginOS). Samsung One UI, Pixel and AOSP honour
     * it. Unknown devices default to supported.
     */
    internal fun isSingleIconHideSupported(
        manufacturer: String?,
        brand: String?,
        fingerprint: String?
    ): Boolean {
        val haystack = listOf(manufacturer.orEmpty(), brand.orEmpty(), fingerprint.orEmpty())
            .joinToString(" ")
            .lowercase(Locale.ROOT)
        val unsupportedMarkers = listOf(
            "xiaomi", "redmi", "poco", "miui", "hyperos",
            "vivo", "iqoo", "originos", "funtouch",
            "oppo", "oneplus", "realme", "coloros",
            "honor", "huawei"
        )
        return unsupportedMarkers.none { haystack.contains(it) }
    }

    fun isSingleIconHideSupported(): Boolean = isSingleIconHideSupported(
        Build.MANUFACTURER, Build.BRAND, Build.FINGERPRINT
    )

    /* ── Settings export / import (JSON) ──
       Runtime state (target hidden, battery reset deadline) is deliberately
       excluded: it is device/session specific and self-heals on sync. */

    fun exportSettingsJson(context: Context): String {
        val root = JSONObject()
        root.put("format", "cleanbar-settings")
        root.put("version", 2)
        root.put("appVersion", BuildConfig.VERSION_NAME)
        root.put("persistentMode", isPersistentModeEnabled(context))
        root.put("revealInShade", isRevealInShadeEnabled(context))
        root.put("hideClockGroup", isHideClockGroup(context))
        root.put("hideSystemIcons", isHideSystemIcons(context))
        root.put("hideNotificationIcons", isHideNotificationIcons(context))
        root.put("scheduleEnabled", isScheduleEnabled(context))
        root.put("scheduleHideHour", getScheduleHideHour(context))
        root.put("scheduleHideMinute", getScheduleHideMinute(context))
        root.put("scheduleShowHour", getScheduleShowHour(context))
        root.put("scheduleShowMinute", getScheduleShowMinute(context))
        val days = JSONArray()
        getScheduleDays(context).sorted().forEach { days.put(it) }
        root.put("scheduleDays", days)
        root.put("batterySpoofLevel", getBatterySpoofLevel(context))
        root.put("batterySpoofCharging", isBatterySpoofCharging(context))
        root.put("batteryResetMinutes", getBatteryResetMinutes(context))
        getCachedAnimationScales(context)?.let { (w, t, a) ->
            root.put("animWindow", w.toDouble())
            root.put("animTransition", t.toDouble())
            root.put("animAnimator", a.toDouble())
        }
        root.put("appRulesEnabled", isAppRulesEnabled(context))
        root.put("appRulesMode", getAppRulesGlobalMode(context).name)
        val rules = JSONArray()
        serializeAppRules(getAppRules(context)).sorted().forEach { rules.put(it) }
        root.put("appRules", rules)
        val singleHidden = JSONArray()
        getSingleIconHidden(context).sorted().forEach { singleHidden.put(it) }
        root.put("singleIconHidden", singleHidden)
        root.put("singleIconExpanded", isSingleIconExpanded(context))
        root.put("updateNotificationsEnabled", isUpdateNotificationsEnabled(context))

        // Theme selection (ThemePreferences uses "app_theme_prefs")
        val themePrefs = context.applicationContext.getSharedPreferences("app_theme_prefs", Context.MODE_PRIVATE)
        themePrefs.getString("theme_mode", null)?.let { root.put("themeMode", it) }
        themePrefs.getString("light_theme_id", null)?.let { root.put("lightThemeId", it) }
        themePrefs.getString("dark_theme_id", null)?.let { root.put("darkThemeId", it) }

        // Rewarded-unlocked themes
        val unlockedArr = JSONArray()
        com.cleanbar.hider.ads.ThemeUnlockManager.getUnlockedIds(context).sorted().forEach { unlockedArr.put(it) }
        root.put("unlockedThemeIds", unlockedArr)

        return root.toString(2)
    }

    fun importSettingsJson(context: Context, json: String): Result<Unit> {
        return try {
            val root = JSONObject(json)
            if (root.optString("format") != "cleanbar-settings") {
                return Result.failure(IllegalArgumentException("Not a CleanBar settings file"))
            }
            val e = getPrefs(context).edit()
            if (root.has("persistentMode")) e.putBoolean(KEY_PERSISTENT_MODE, root.optBoolean("persistentMode"))
            if (root.has("revealInShade")) e.putBoolean(KEY_REVEAL_IN_SHADE, root.optBoolean("revealInShade"))
            if (root.has("hideClockGroup")) e.putBoolean(KEY_HIDE_CLOCK_GROUP, root.optBoolean("hideClockGroup"))
            if (root.has("hideSystemIcons")) e.putBoolean(KEY_HIDE_SYSTEM_ICONS, root.optBoolean("hideSystemIcons"))
            if (root.has("hideNotificationIcons")) e.putBoolean(KEY_HIDE_NOTIFICATION_ICONS, root.optBoolean("hideNotificationIcons"))
            if (root.has("scheduleEnabled")) e.putBoolean(KEY_SCHEDULE_ENABLED, root.optBoolean("scheduleEnabled"))
            if (root.has("scheduleHideHour")) e.putInt(KEY_SCHEDULE_HIDE_HOUR, root.optInt("scheduleHideHour").coerceIn(0, 23))
            if (root.has("scheduleHideMinute")) e.putInt(KEY_SCHEDULE_HIDE_MINUTE, root.optInt("scheduleHideMinute").coerceIn(0, 59))
            if (root.has("scheduleShowHour")) e.putInt(KEY_SCHEDULE_SHOW_HOUR, root.optInt("scheduleShowHour").coerceIn(0, 23))
            if (root.has("scheduleShowMinute")) e.putInt(KEY_SCHEDULE_SHOW_MINUTE, root.optInt("scheduleShowMinute").coerceIn(0, 59))
            root.optJSONArray("scheduleDays")?.let { arr ->
                val days = mutableSetOf<String>()
                for (i in 0 until arr.length()) {
                    val d = arr.optInt(i, -1)
                    if (d in 1..7) days.add(d.toString())
                }
                if (days.isNotEmpty()) e.putStringSet(KEY_SCHEDULE_DAYS, days)
            }
            if (root.has("batterySpoofLevel")) e.putInt(KEY_BATTERY_SPOOF_LEVEL, root.optInt("batterySpoofLevel").coerceIn(1, 100))
            if (root.has("batterySpoofCharging")) e.putBoolean(KEY_BATTERY_SPOOF_CHARGING, root.optBoolean("batterySpoofCharging"))
            if (root.has("batteryResetMinutes")) {
                val mins = root.optInt("batteryResetMinutes", 15)
                e.putInt(KEY_BATTERY_RESET_MINUTES, if (mins in ALLOWED_RESET_MINUTES) mins else 15)
            }
            if (root.has("animWindow") && root.has("animTransition") && root.has("animAnimator")) {
                val w = sanitizeAnimScale(root.optDouble("animWindow", Double.NaN))
                val t = sanitizeAnimScale(root.optDouble("animTransition", Double.NaN))
                val a = sanitizeAnimScale(root.optDouble("animAnimator", Double.NaN))
                if (w != null && t != null && a != null) {
                    e.putFloat(KEY_ANIM_WINDOW, w)
                    e.putFloat(KEY_ANIM_TRANSITION, t)
                    e.putFloat(KEY_ANIM_ANIMATOR, a)
                }
            }
            if (root.has("appRulesEnabled")) {
                e.putBoolean(KEY_APP_RULES_ENABLED, root.optBoolean("appRulesEnabled", true))
            }
            if (root.has("appRulesMode")) {
                runCatching { AppRulesGlobalMode.valueOf(root.optString("appRulesMode")) }
                    .getOrNull()
                    ?.let { e.putString(KEY_APP_RULES_MODE, it.name) }
            }
            root.optJSONArray("appRules")?.let { arr ->
                val entries = mutableSetOf<String>()
                for (i in 0 until arr.length()) entries.add(arr.optString(i))
                e.putStringSet(KEY_APP_RULES, serializeAppRules(parseAppRules(entries)))
            }
            root.optJSONArray("singleIconHidden")?.let { arr ->
                val rawSlots = mutableListOf<String>()
                for (i in 0 until arr.length()) rawSlots.add(arr.optString(i))
                val slots = sanitizeBlacklistSlots(rawSlots)
                if (slots.isEmpty()) e.remove(KEY_SINGLE_ICON_HIDDEN)
                else e.putStringSet(KEY_SINGLE_ICON_HIDDEN, slots)
            }
            if (root.has("singleIconExpanded")) {
                e.putBoolean(KEY_SINGLE_ICON_EXPANDED, root.optBoolean("singleIconExpanded", true))
            }
            if (root.has("updateNotificationsEnabled")) {
                e.putBoolean(KEY_UPDATE_NOTIFICATIONS_ENABLED, root.optBoolean("updateNotificationsEnabled", true))
            }
            e.apply()

            // Restore unlocked themes (validated against ThemeCatalog + Material)
            root.optJSONArray("unlockedThemeIds")?.let { arr ->
                val imported = mutableSetOf<String>()
                for (i in 0 until arr.length()) {
                    val id = arr.optString(i).trim()
                    if (id.isNotEmpty()) imported.add(id)
                }
                com.cleanbar.hider.ads.ThemeUnlockManager.setUnlockedIds(context, imported)
            }

            // Restore theme selection (validated against ThemeCatalog)
            if (root.has("themeMode") || root.has("lightThemeId") || root.has("darkThemeId")) {
                val themeEditor = context.applicationContext
                    .getSharedPreferences("app_theme_prefs", Context.MODE_PRIVATE)
                    .edit()
                if (root.has("themeMode")) {
                    runCatching { com.sachinmandawi.themes.ThemeMode.valueOf(root.optString("themeMode")) }
                        .getOrNull()
                        ?.let { themeEditor.putString("theme_mode", it.name) }
                }
                if (root.has("lightThemeId")) {
                    val id = root.optString("lightThemeId").trim()
                    if (com.sachinmandawi.themes.ThemeCatalog.find(id)?.dark == false) {
                        themeEditor.putString("light_theme_id", id)
                    }
                }
                if (root.has("darkThemeId")) {
                    val id = root.optString("darkThemeId").trim()
                    if (com.sachinmandawi.themes.ThemeCatalog.find(id)?.dark == true) {
                        themeEditor.putString("dark_theme_id", id)
                    }
                }
                themeEditor.apply()
            }

            Result.success(Unit)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    fun resetAllSettings(context: Context, keepBlacklistTracking: Boolean = false) {
        val editor = getPrefs(context).edit()
            .remove(KEY_TARGET_HIDDEN)
            .remove(KEY_PERSISTENT_MODE)
            .remove(KEY_REVEAL_IN_SHADE)
            .remove(KEY_HIDE_CLOCK_GROUP)
            .remove(KEY_HIDE_SYSTEM_ICONS)
            .remove(KEY_HIDE_NOTIFICATION_ICONS)
            .remove(KEY_SCHEDULE_ENABLED)
            .remove(KEY_SCHEDULE_HIDE_HOUR)
            .remove(KEY_SCHEDULE_HIDE_MINUTE)
            .remove(KEY_SCHEDULE_SHOW_HOUR)
            .remove(KEY_SCHEDULE_SHOW_MINUTE)
            .remove(KEY_SCHEDULE_DAYS)
            .remove(KEY_BATTERY_SPOOF_ENABLED)
            .remove(KEY_BATTERY_SPOOF_LEVEL)
            .remove(KEY_BATTERY_SPOOF_CHARGING)
            .remove(KEY_BATTERY_RESET_MINUTES)
            .remove(KEY_ANIM_WINDOW)
            .remove(KEY_ANIM_TRANSITION)
            .remove(KEY_ANIM_ANIMATOR)
            .remove(KEY_APP_RULES)
            .remove(KEY_APP_RULES_ENABLED)
            .remove(KEY_APP_RULES_MODE)
            .remove(KEY_SINGLE_ICON_EXPANDED)
            .remove(KEY_LAST_UPDATE_CHECK_MS)
            .remove(KEY_LAST_UPDATE_NOTIF_CHECK_MS)
            .remove(KEY_LAST_SEEN_WHATS_NEW)
            .remove(KEY_PENDING_TARGET_HIDDEN)
            .remove(KEY_PENDING_SET_AT_MS)
        if (!keepBlacklistTracking) {
            editor.remove(KEY_SINGLE_ICON_HIDDEN)
                .remove(KEY_APPLIED_BLACKLIST_SLOTS)
                .remove(KEY_APPLIED_BLACKLIST_PREFIX + "secure")
                .remove(KEY_APPLIED_BLACKLIST_PREFIX + "system")
                .remove(KEY_APPLIED_BLACKLIST_PREFIX + "global")
        }
        editor.apply()
    }
}
