package com.sachinmandawi.donate

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Color tokens used by [DonateContent] and [DonateScreen].
 * Use [light], [dark], [amoled], or [fromColorScheme] to match any Compose theme.
 */
@Immutable
data class DonatePalette(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val border: Color,
    val text: Color,
    val muted: Color,
    val chevron: Color,
    val accent: Color,
    val violet: Color,
    val amber: Color,
    val cyan: Color,
    val mint: Color,
    val cardAlpha: Float = 1f
) {
    companion object {
        val BmcYellow = Color(0xFFFFDD00)
        val BmcInk = Color(0xFF0D0C22)
        val BmcGold = Color(0xFFFFB300)

        fun light(accent: Color = Color(0xFFC2185B)): DonatePalette = DonatePalette(
            isDark = false,
            background = Color(0xFFFFF7F9),
            surface = Color(0xFFFFFFFF),
            border = Color(0x1AC2185B),
            text = Color(0xFF1C1318),
            muted = Color(0xFF6F5C65),
            chevron = Color(0xFF9C8992),
            accent = accent,
            violet = Color(0xFF9333EA),
            amber = Color(0xFFC97B08),
            cyan = Color(0xFF2563EB),
            mint = Color(0xFF15803D)
        )

        fun dark(accent: Color = Color(0xFFF48FB1)): DonatePalette = DonatePalette(
            isDark = true,
            background = Color(0xFF131419),
            surface = Color(0xFF1B1D24),
            border = Color(0x14FFFFFF),
            text = Color(0xFFF3F4F6),
            muted = Color(0xFF9AA0AD),
            chevron = Color(0xFF697080),
            accent = accent,
            violet = Color(0xFFC084FC),
            amber = Color(0xFFFBBF24),
            cyan = Color(0xFF60A5FA),
            mint = Color(0xFF4ADE80)
        )

        fun amoled(accent: Color = Color(0xFFF48FB1)): DonatePalette = DonatePalette(
            isDark = true,
            background = Color(0xFF000000),
            surface = Color(0xFF101114),
            border = Color(0x17FFFFFF),
            text = Color(0xFFF5F5F7),
            muted = Color(0xFF8E93A0),
            chevron = Color(0xFF5F6572),
            accent = accent,
            violet = Color(0xFFC084FC),
            amber = Color(0xFFFBBF24),
            cyan = Color(0xFF60A5FA),
            mint = Color(0xFF4ADE80)
        )

        fun fromColorScheme(
            scheme: ColorScheme,
            isDark: Boolean,
            cardAlpha: Float = 1f
        ): DonatePalette = DonatePalette(
            isDark = isDark,
            background = scheme.background,
            surface = if (isDark) scheme.surfaceContainerLow else scheme.surface,
            border = scheme.outlineVariant.copy(alpha = 0.55f),
            text = scheme.onSurface,
            muted = scheme.onSurfaceVariant,
            chevron = scheme.onSurfaceVariant.copy(alpha = 0.65f),
            accent = scheme.primary,
            violet = scheme.tertiary,
            amber = if (isDark) Color(0xFFFFC145) else Color(0xFFC97B08),
            cyan = scheme.secondary,
            mint = scheme.tertiary,
            cardAlpha = cardAlpha
        )
    }
}
