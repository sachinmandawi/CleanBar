package com.cleanbar.hider.ads

import android.content.Context
import com.sachinmandawi.themes.ThemeCatalog
import com.sachinmandawi.themes.ThemeMode
import com.sachinmandawi.themes.ThemeSelection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object ThemeUnlockRules {
    const val FREE_THEME_ID: String = ThemeCatalog.LIGHT_DEFAULT // "sakura"
    const val MATERIAL_UNLOCK_ID: String = "material_dynamic"

    fun normalizeUnlocked(saved: Set<String>): Set<String> = saved + FREE_THEME_ID

    fun isThemeUnlocked(themeId: String, unlockedIds: Set<String>): Boolean =
        themeId == FREE_THEME_ID || themeId in unlockedIds

    fun hasAnyDarkUnlocked(unlockedIds: Set<String>): Boolean =
        ThemeCatalog.darkThemes.any { it.id in unlockedIds }

    fun isMaterialUnlocked(unlockedIds: Set<String>): Boolean =
        MATERIAL_UNLOCK_ID in unlockedIds

    fun unlockedCatalogCount(unlockedIds: Set<String>): Int {
        val allIds = ThemeCatalog.all.map { it.id }.toSet()
        return normalizeUnlocked(unlockedIds).count { it in allIds }
    }

    /**
     * Ensures CleanBar never renders a locked theme even if a previous version saved one.
     */
    fun resolveSafeSelection(
        selection: ThemeSelection,
        unlockedIds: Set<String>
    ): ThemeSelection {
        val safeLight = if (isThemeUnlocked(selection.lightThemeId, unlockedIds)) {
            selection.lightThemeId
        } else {
            FREE_THEME_ID
        }
        val firstUnlockedDark = ThemeCatalog.darkThemes.firstOrNull { it.id in unlockedIds }
        val safeDark = if (selection.darkThemeId in unlockedIds) {
            selection.darkThemeId
        } else {
            firstUnlockedDark?.id ?: ThemeCatalog.DARK_DEFAULT
        }
        val safeMode = when (selection.mode) {
            ThemeMode.LIGHT -> ThemeMode.LIGHT
            ThemeMode.DARK -> if (firstUnlockedDark != null) ThemeMode.DARK else ThemeMode.LIGHT
            ThemeMode.SYSTEM -> if (firstUnlockedDark != null) ThemeMode.SYSTEM else ThemeMode.LIGHT
            ThemeMode.MATERIAL -> if (isMaterialUnlocked(unlockedIds)) ThemeMode.MATERIAL else ThemeMode.LIGHT
        }
        return ThemeSelection(
            mode = safeMode,
            lightThemeId = safeLight,
            darkThemeId = safeDark
        )
    }
}

class ThemeUnlockManager(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _unlockedIds = MutableStateFlow(read())
    val unlockedIds: StateFlow<Set<String>> = _unlockedIds.asStateFlow()

    private fun read(): Set<String> {
        val stored = prefs.getStringSet(KEY_UNLOCKED_IDS, emptySet())?.toSet().orEmpty()
        return ThemeUnlockRules.normalizeUnlocked(stored)
    }

    fun unlock(id: String) {
        val updated = ThemeUnlockRules.normalizeUnlocked(_unlockedIds.value + id)
        prefs.edit().putStringSet(KEY_UNLOCKED_IDS, updated).apply()
        _unlockedIds.value = updated
    }

    fun reload() {
        _unlockedIds.value = read()
    }

    companion object {
        const val PREFS_NAME = "cleanbar_theme_unlocks"
        const val KEY_UNLOCKED_IDS = "unlocked_ids"

        fun getUnlockedIds(context: Context): Set<String> {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val stored = prefs.getStringSet(KEY_UNLOCKED_IDS, emptySet())?.toSet().orEmpty()
            return ThemeUnlockRules.normalizeUnlocked(stored)
        }

        fun setUnlockedIds(context: Context, ids: Set<String>) {
            val validCatalogIds = ThemeCatalog.all.map { it.id }.toSet() + ThemeUnlockRules.MATERIAL_UNLOCK_ID
            val clean = ThemeUnlockRules.normalizeUnlocked(ids.filter { it in validCatalogIds }.toSet())
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putStringSet(KEY_UNLOCKED_IDS, clean).apply()
        }
    }
}
