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
    private const val KEY_KEEP_ICONS_IN_SHADE = "key_keep_icons_in_shade"
    private const val KEY_HIDE_CLOCK = "key_hide_clock"
    private const val KEY_REVEAL_IN_SHADE = "key_reveal_in_shade"
    private const val KEY_OEM_CLOCK_GUARD = "key_oem_clock_guard"
    private const val KEY_REAPPLY_ON_SHADE_CLOSE = "key_reapply_on_shade_close"

    // Temporize / one-shot timer
    private const val KEY_TIMER_TRIGGER_AT = "key_timer_trigger_at"
    private const val KEY_TIMER_ACTION = "key_timer_action"

    // Daily schedule
    private const val KEY_SCHEDULE_ENABLED = "key_schedule_enabled"
    private const val KEY_SCHEDULE_HIDE_HOUR = "key_schedule_hide_hour"
    private const val KEY_SCHEDULE_HIDE_MINUTE = "key_schedule_hide_minute"
    private const val KEY_SCHEDULE_SHOW_HOUR = "key_schedule_show_hour"
    private const val KEY_SCHEDULE_SHOW_MINUTE = "key_schedule_show_minute"
    private const val KEY_SCHEDULE_DAYS = "key_schedule_days"

    const val TIMER_ACTION_SHOW = "show"
    const val TIMER_ACTION_HIDE = "hide"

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
     * OEMs whose SystemUI aggressively redraws the clock or drops disable flags after wake/unlock.
     */
    fun isAggressiveOemDevice(): Boolean {
        val mfr = (Build.MANUFACTURER ?: "").lowercase(Locale.ROOT)
        val brand = (Build.BRAND ?: "").lowercase(Locale.ROOT)
        val combined = "$mfr $brand"
        return combined.contains("vivo") ||
            combined.contains("iqoo") ||
            combined.contains("honor") ||
            combined.contains("huawei") ||
            combined.contains("oppo") ||
            combined.contains("realme") ||
            combined.contains("oneplus") ||
            combined.contains("xiaomi") ||
            combined.contains("redmi") ||
            combined.contains("poco")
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
     * Default true: avoids writing wifi/bluetooth/battery/clock into icon_blacklist so
     * icons remain visible when pulling down the notification shade / Quick Settings (#10, #6).
     */
    fun isKeepIconsInShade(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_KEEP_ICONS_IN_SHADE, true)
    }

    fun setKeepIconsInShade(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_KEEP_ICONS_IN_SHADE, enabled).apply()
    }

    /**
     * Controls whether the status bar clock is hidden when hiding the status bar (#6).
     */
    fun isHideClock(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_HIDE_CLOCK, true)
    }

    fun setHideClock(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_HIDE_CLOCK, enabled).apply()
    }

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
     * Sends an atomic (none -> disable-flags) refresh on unlock/wake and periodically to
     * fight OriginOS/Vivo redrawing the clock even while mDisabled1 stays set (#8).
     * Disabled by default on Pixel/AOSP/Samsung to prevent blinking (#7).
     */
    fun isOemClockGuardEnabled(context: Context): Boolean {
        val prefs = getPrefs(context)
        return if (prefs.contains(KEY_OEM_CLOCK_GUARD)) {
            prefs.getBoolean(KEY_OEM_CLOCK_GUARD, false)
        } else {
            isAggressiveOemDevice()
        }
    }

    fun setOemClockGuardEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_OEM_CLOCK_GUARD, enabled).apply()
    }

    /**
     * Watches for NotificationShade collapse (since ACTION_CLOSE_SYSTEM_DIALOGS is blocked
     * on Android 12–15) and re-applies immersive policy + disable flags (#9).
     */
    fun isReapplyOnShadeCloseEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_REAPPLY_ON_SHADE_CLOSE, true)
    }

    fun setReapplyOnShadeCloseEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_REAPPLY_ON_SHADE_CLOSE, enabled).apply()
    }

    /* ── Temporize / One-Shot Timer (#5) ── */
    fun getTimerTriggerAtMillis(context: Context): Long {
        val triggerAt = getPrefs(context).getLong(KEY_TIMER_TRIGGER_AT, 0L)
        return if (triggerAt > System.currentTimeMillis()) triggerAt else 0L
    }

    fun getTimerAction(context: Context): String {
        return getPrefs(context).getString(KEY_TIMER_ACTION, TIMER_ACTION_SHOW) ?: TIMER_ACTION_SHOW
    }

    fun setTimer(context: Context, triggerAtMillis: Long, action: String) {
        getPrefs(context).edit()
            .putLong(KEY_TIMER_TRIGGER_AT, triggerAtMillis)
            .putString(KEY_TIMER_ACTION, action)
            .apply()
    }

    fun clearTimer(context: Context) {
        getPrefs(context).edit()
            .remove(KEY_TIMER_TRIGGER_AT)
            .remove(KEY_TIMER_ACTION)
            .apply()
    }

    /* ── Daily Schedule (#5) ── */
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
}
