package com.cleanbar.hider.util

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import java.util.Calendar
import java.util.Locale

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
}
