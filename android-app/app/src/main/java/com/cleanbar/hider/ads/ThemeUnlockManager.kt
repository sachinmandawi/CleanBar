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

    private val ALL_CATALOG_IDS: Set<String> = ThemeCatalog.all.map { it.id }.toSet()
    private val VALID_UNLOCK_IDS: Set<String> = ALL_CATALOG_IDS + MATERIAL_UNLOCK_ID

    fun normalizeUnlocked(saved: Set<String>): Set<String> = saved + FREE_THEME_ID

    fun isValidUnlockId(id: String): Boolean = id in VALID_UNLOCK_IDS

    fun isThemeUnlocked(themeId: String, unlockedIds: Set<String>): Boolean =
        themeId == FREE_THEME_ID || themeId in unlockedIds

    fun hasAnyDarkUnlocked(unlockedIds: Set<String>): Boolean =
        ThemeCatalog.darkThemes.any { it.id in unlockedIds }

    fun isMaterialUnlocked(unlockedIds: Set<String>): Boolean =
        MATERIAL_UNLOCK_ID in unlockedIds

    fun unlockedCatalogCount(unlockedIds: Set<String>): Int =
        normalizeUnlocked(unlockedIds).count { it in ALL_CATALOG_IDS }

    /**
     * Ensures CleanBar never renders a locked theme or unsupported Material You mode
     * on Android 8–11 (API < 31).
     */
    fun resolveSafeSelection(
        selection: ThemeSelection,
        unlockedIds: Set<String>,
        supportsMaterial: Boolean = true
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
            ThemeMode.MATERIAL -> if (supportsMaterial && isMaterialUnlocked(unlockedIds)) ThemeMode.MATERIAL else ThemeMode.LIGHT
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
        if (!ThemeUnlockRules.isValidUnlockId(id)) return
        synchronized(this) {
            val updated = ThemeUnlockRules.normalizeUnlocked(_unlockedIds.value + id)
            prefs.edit().putStringSet(KEY_UNLOCKED_IDS, updated).apply()
            _unlockedIds.value = updated
        }
    }

    companion object {
        const val PREFS_NAME = "cleanbar_theme_unlocks"
        const val KEY_UNLOCKED_IDS = "unlocked_ids"

        @Volatile
        private var instance: ThemeUnlockManager? = null

        fun getInstance(context: Context): ThemeUnlockManager =
            instance ?: synchronized(this) {
                instance ?: ThemeUnlockManager(context.applicationContext).also { instance = it }
            }
    }
}
