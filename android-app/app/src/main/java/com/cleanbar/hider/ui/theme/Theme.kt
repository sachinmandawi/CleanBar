package com.cleanbar.hider.ui.theme

import androidx.compose.runtime.Composable
import com.sachinmandawi.themes.AppThemeHost
import com.sachinmandawi.themes.ThemeCatalog
import com.sachinmandawi.themes.ThemeMode

@Composable
fun CleanBarTheme(
    themeMode: ThemeMode = ThemeMode.LIGHT,
    lightThemeId: String = ThemeCatalog.LIGHT_DEFAULT,
    darkThemeId: String = ThemeCatalog.DARK_DEFAULT,
    content: @Composable () -> Unit
) {
    AppThemeHost(
        themeMode = themeMode,
        lightThemeId = lightThemeId,
        darkThemeId = darkThemeId,
        content = content
    )
}
