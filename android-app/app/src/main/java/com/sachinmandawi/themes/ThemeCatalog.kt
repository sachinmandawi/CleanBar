package com.sachinmandawi.themes

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/**
 * Reusable theme specification containing all 44 AntiGem built-in themes.
 */
data class ThemeSpec(
    val id: String,
    val name: String,
    val about: String,
    val dark: Boolean,
    val hasArt: Boolean = false,
    val isDefault: Boolean = false,
    val bg: Long,
    val surface: Long,
    val card: Long,
    val variant: Long,
    val text: Long,
    val muted: Long,
    val primary: Long,
    val secondary: Long,
    val tertiary: Long,
    val success: Long,
    val warning: Long,
    val danger: Long,
    val info: Long,
    val codeBg: Long,
    val syntaxKeyword: Long,
    val syntaxString: Long,
    val syntaxFunction: Long,
    val onPrimaryOverride: Long? = null,
    val primaryContainerOverride: Long? = null,
    val userBubbleOverride: Long? = null,
    val borderOverride: Long? = null,
    val outlineVariantOverride: Long? = null,
    val errorOverride: Long? = null,
    val onErrorOverride: Long? = null,
    val errorContainerOverride: Long? = null
) {
    val bgColor: Color get() = Color(bg.toInt())
    val surfaceColor: Color get() = Color(surface.toInt())
    val cardColor: Color get() = Color(card.toInt())
    val variantColor: Color get() = Color(variant.toInt())
    val textColor: Color get() = Color(text.toInt())
    val mutedColor: Color get() = Color(muted.toInt())
    val primaryColor: Color get() = Color(primary.toInt())
    val secondaryColor: Color get() = Color(secondary.toInt())
    val tertiaryColor: Color get() = Color(tertiary.toInt())
    val successColor: Color get() = Color(success.toInt())
    val warningColor: Color get() = Color(warning.toInt())
    val dangerColor: Color get() = Color(danger.toInt())
    val infoColor: Color get() = Color(info.toInt())
    val codeBgColor: Color get() = Color(codeBg.toInt())
    val syntaxKeywordColor: Color get() = Color(syntaxKeyword.toInt())
    val syntaxStringColor: Color get() = Color(syntaxString.toInt())
    val syntaxFunctionColor: Color get() = Color(syntaxFunction.toInt())

    val onPrimaryColor: Color
        get() = onPrimaryOverride?.let { Color(it.toInt()) } ?: ThemeCatalog.pickOn(primaryColor)

    val primaryContainerColor: Color
        get() = primaryContainerOverride?.let { Color(it.toInt()) }
            ?: lerp(surfaceColor, primaryColor, if (dark) 0.30f else 0.18f)

    val userBubbleColor: Color
        get() = userBubbleOverride?.let { Color(it.toInt()) } ?: variantColor

    val borderColor: Color
        get() = borderOverride?.let { Color(it.toInt()) }
            ?: lerp(cardColor, textColor, if (dark) 0.14f else 0.11f)

    val outlineVariantColor: Color
        get() = outlineVariantOverride?.let { Color(it.toInt()) }
            ?: lerp(bgColor, textColor, if (dark) 0.18f else 0.14f)

    val errorColor: Color
        get() = errorOverride?.let { Color(it.toInt()) } ?: dangerColor

    val onErrorColor: Color
        get() = onErrorOverride?.let { Color(it.toInt()) } ?: ThemeCatalog.pickOn(errorColor)

    val errorContainerColor: Color
        get() = errorContainerOverride?.let { Color(it.toInt()) }
            ?: lerp(surfaceColor, errorColor, if (dark) 0.28f else 0.15f)

    fun toThemePalette(): ThemePalette {
        val barColor = if (surface == bg) bgColor else surfaceColor
        val dockColor = if (surface == bg) lerp(bgColor, cardColor, 0.55f) else surfaceColor
        return ThemePalette(
            isDark = dark,
            bg = bgColor,
            wallpaperPattern = lerp(bgColor, textColor, if (dark) 0.08f else 0.06f),
            bar = barColor,
            surface = cardColor,
            surface2 = variantColor,
            bubble = userBubbleColor,
            bubbleDeleted = errorContainerColor,
            pillActive = primaryContainerColor,
            dockBg = dockColor,
            line = borderColor,
            lineSoft = outlineVariantColor.copy(alpha = if (dark) 0.65f else 0.72f),
            text = textColor,
            muted = mutedColor,
            dim = lerp(mutedColor, bgColor, if (dark) 0.28f else 0.22f),
            accent = primaryColor,
            onAccent = onPrimaryColor,
            mint = successColor,
            coral = errorColor,
            amber = warningColor,
            cyan = infoColor,
            violet = tertiaryColor
        )
    }

    fun toColorScheme(): ColorScheme {
        val onPrimaryContainer = lerp(primaryColor, if (dark) Color.White else NearBlack, if (dark) 0.35f else 0.45f)
        val onSecondary = ThemeCatalog.pickOn(secondaryColor)
        val secondaryContainer = lerp(surfaceColor, secondaryColor, if (dark) 0.30f else 0.18f)
        val onTertiary = ThemeCatalog.pickOn(tertiaryColor)
        val tertiaryContainer = lerp(surfaceColor, tertiaryColor, if (dark) 0.30f else 0.18f)
        val onErrorContainer = lerp(errorColor, if (dark) Color.White else NearBlack, if (dark) 0.30f else 0.40f)
        val base = if (dark) darkColorScheme() else lightColorScheme()
        return base.copy(
            primary = primaryColor,
            onPrimary = onPrimaryColor,
            primaryContainer = primaryContainerColor,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondaryColor,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            tertiary = tertiaryColor,
            onTertiary = onTertiary,
            tertiaryContainer = tertiaryContainer,
            background = bgColor,
            onBackground = textColor,
            surface = surfaceColor,
            onSurface = textColor,
            surfaceVariant = variantColor,
            onSurfaceVariant = mutedColor,
            surfaceTint = Color.Transparent,
            surfaceContainerLowest = lerp(bgColor, if (dark) Color.Black else Color.White, if (dark) 0.3f else 0.6f),
            surfaceContainerLow = lerp(bgColor, cardColor, 0.5f),
            surfaceContainer = cardColor,
            surfaceContainerHigh = lerp(cardColor, textColor, if (dark) 0.06f else 0.04f),
            surfaceContainerHighest = lerp(cardColor, textColor, if (dark) 0.10f else 0.07f),
            outline = lerp(mutedColor, bgColor, 0.25f),
            outlineVariant = outlineVariantColor,
            error = errorColor,
            onError = onErrorColor,
            errorContainer = errorContainerColor,
            onErrorContainer = onErrorContainer,
            inverseSurface = textColor,
            inverseOnSurface = bgColor,
            inversePrimary = primaryColor
        )
    }
}

private val NearBlack = Color(0xFF111111)

object ThemeCatalog {
    const val LIGHT_DEFAULT = "antigem_light"
    const val DARK_DEFAULT = "discord"

    fun contrast(a: Color, b: Color): Float {
        val la = a.luminance() + 0.05f
        val lb = b.luminance() + 0.05f
        return if (la > lb) la / lb else lb / la
    }

    fun pickOn(bg: Color): Color =
        if (contrast(bg, NearBlack) >= contrast(bg, Color.White)) NearBlack else Color.White

    private fun seeded(
        id: String,
        name: String,
        about: String,
        dark: Boolean,
        bg: Long,
        surface: Long,
        card: Long,
        variant: Long,
        text: Long,
        muted: Long,
        primary: Long,
        secondary: Long,
        tertiary: Long,
        success: Long,
        warning: Long,
        danger: Long,
        info: Long,
        codeBg: Long,
        syntaxKeyword: Long,
        syntaxString: Long,
        syntaxFunction: Long,
        hasArt: Boolean = false,
        isDefault: Boolean = false,
        whiteOnRed: Boolean = false,
        onPrimaryOverride: Long? = null,
        primaryContainerOverride: Long? = null,
        userBubbleOverride: Long? = null,
        borderOverride: Long? = null,
        outlineVariantOverride: Long? = null,
        errorOverride: Long? = null,
        onErrorOverride: Long? = null,
        errorContainerOverride: Long? = null
    ) = ThemeSpec(
        id = id,
        name = name,
        about = about,
        dark = dark,
        hasArt = hasArt,
        isDefault = isDefault,
        bg = bg,
        surface = surface,
        card = card,
        variant = variant,
        text = text,
        muted = muted,
        primary = primary,
        secondary = secondary,
        tertiary = tertiary,
        success = success,
        warning = warning,
        danger = danger,
        info = info,
        codeBg = codeBg,
        syntaxKeyword = syntaxKeyword,
        syntaxString = syntaxString,
        syntaxFunction = syntaxFunction,
        onPrimaryOverride = onPrimaryOverride,
        primaryContainerOverride = primaryContainerOverride,
        userBubbleOverride = userBubbleOverride,
        borderOverride = borderOverride,
        outlineVariantOverride = outlineVariantOverride,
        errorOverride = errorOverride ?: if (whiteOnRed) 0xFFDA373C else null,
        onErrorOverride = onErrorOverride ?: if (whiteOnRed) 0xFFFFFFFF else null,
        errorContainerOverride = errorContainerOverride
    )

    /**
     * All 15 AntiGem Light themes.
     */
    val lightThemes: List<ThemeSpec> = listOf(
        seeded(
            id = "antigem_light", name = "Porcelain", about = "AntiGem's original clean light look with the amber accent",
            dark = false, isDefault = true,
            bg = 0xFFF9F9FB, surface = 0xFFF9F9FB, card = 0xFFFFFFFF, variant = 0xFFE8EAED,
            text = 0xFF1C1917, muted = 0xFF78716C,
            primary = 0xFFD97706, secondary = 0xFFB45309, tertiary = 0xFF8B5CF6,
            success = 0xFF16A34A, warning = 0xFFD97706, danger = 0xFFDC2626, info = 0xFF3B82F6,
            codeBg = 0xFF1E1E1C, syntaxKeyword = 0xFFC678DD, syntaxString = 0xFF98C379, syntaxFunction = 0xFF61AFEF,
            onPrimaryOverride = 0xFFFFFFFF, userBubbleOverride = 0xFFE8EAED, borderOverride = 0xFFE5E7EB
        ),
        seeded(
            id = "lavender", name = "Lavender", about = "Soft lilac with a violet accent",
            dark = false,
            bg = 0xFFF8F6FD, surface = 0xFFF8F6FD, card = 0xFFFFFFFF, variant = 0xFFECE7F8,
            text = 0xFF241B3A, muted = 0xFF655B7F,
            primary = 0xFF7C3AED, secondary = 0xFFA855F7, tertiary = 0xFFDB2777,
            success = 0xFF15803D, warning = 0xFFB45309, danger = 0xFFDC2626, info = 0xFF2563EB,
            codeBg = 0xFF1E1830, syntaxKeyword = 0xFFD8B4FE, syntaxString = 0xFFA7F3D0, syntaxFunction = 0xFF93C5FD
        ),
        seeded(
            id = "mountain_mist", name = "Mountain Mist", about = "Misty mountain ridges under a pale sun, slate blue",
            dark = false, hasArt = true, whiteOnRed = true,
            bg = 0xFFEEF2F6, surface = 0xFFEEF2F6, card = 0xFFFFFFFF, variant = 0xFFE0E7EE,
            text = 0xFF1E2A36, muted = 0xFF556677,
            primary = 0xFF3B6E8F, secondary = 0xFF5B8C7A, tertiary = 0xFF8A6FB0,
            success = 0xFF2F7D4F, warning = 0xFFB7791F, danger = 0xFFC62828, info = 0xFF2F6FB5,
            codeBg = 0xFF1B2733, syntaxKeyword = 0xFFC4A7E7, syntaxString = 0xFFB5D49A, syntaxFunction = 0xFF9CC3E6
        ),
        seeded(
            id = "sunny_sky", name = "Sunny Sky", about = "A soft blue sky with a warm sun and white clouds",
            dark = false, hasArt = true, whiteOnRed = true,
            bg = 0xFFF2F7FC, surface = 0xFFF2F7FC, card = 0xFFFFFFFF, variant = 0xFFE3ECF6,
            text = 0xFF1C2733, muted = 0xFF566576,
            primary = 0xFF2F7DD1, secondary = 0xFFE58E2A, tertiary = 0xFF7C6FD6,
            success = 0xFF2F8A4C, warning = 0xFFB7791F, danger = 0xFFC62828, info = 0xFF2F6FB5,
            codeBg = 0xFF1B2430, syntaxKeyword = 0xFFC4A7E7, syntaxString = 0xFFB5D49A, syntaxFunction = 0xFF9CC3E6
        ),
        seeded(
            id = "green_meadow", name = "Green Meadow", about = "Rolling green hills with tiny flowers and a lone tree",
            dark = false, hasArt = true, whiteOnRed = true,
            bg = 0xFFF4F8F1, surface = 0xFFF4F8F1, card = 0xFFFFFFFF, variant = 0xFFE3EDDC,
            text = 0xFF1E2A1F, muted = 0xFF59685A,
            primary = 0xFF3F8F4F, secondary = 0xFFD08A1E, tertiary = 0xFF8E6FC9,
            success = 0xFF2F8A4C, warning = 0xFFB7791F, danger = 0xFFC62828, info = 0xFF2F6FB5,
            codeBg = 0xFF1B261D, syntaxKeyword = 0xFFC4A7E7, syntaxString = 0xFFB5D49A, syntaxFunction = 0xFF9CC3E6
        ),
        seeded(
            id = "seaside", name = "Seaside", about = "A sandy shore, soft waves and seagulls",
            dark = false, hasArt = true, whiteOnRed = true,
            bg = 0xFFF3F8FA, surface = 0xFFF3F8FA, card = 0xFFFFFFFF, variant = 0xFFE0ECF1,
            text = 0xFF17262E, muted = 0xFF536873,
            primary = 0xFF1C8FB0, secondary = 0xFFE0784A, tertiary = 0xFF7C6FD6,
            success = 0xFF2F8A4C, warning = 0xFFB7791F, danger = 0xFFC62828, info = 0xFF2F6FB5,
            codeBg = 0xFF15232B, syntaxKeyword = 0xFFC4A7E7, syntaxString = 0xFFB5D49A, syntaxFunction = 0xFF9CC3E6
        ),
        seeded(
            id = "desert_dawn", name = "Desert Dawn", about = "A big soft sun rising over sand dunes",
            dark = false, hasArt = true, whiteOnRed = true,
            bg = 0xFFFBF5EE, surface = 0xFFFBF5EE, card = 0xFFFFFFFF, variant = 0xFFF1E6D8,
            text = 0xFF2B2118, muted = 0xFF6E5E4E,
            primary = 0xFFC2652A, secondary = 0xFFB8862A, tertiary = 0xFF8E6FC9,
            success = 0xFF2F8A4C, warning = 0xFFB7791F, danger = 0xFFC62828, info = 0xFF2F6FB5,
            codeBg = 0xFF2B2118, syntaxKeyword = 0xFFC4A7E7, syntaxString = 0xFFB5D49A, syntaxFunction = 0xFF9CC3E6
        ),
        seeded(
            id = "lavender_fields", name = "Lavender Fields", about = "Rows of lavender running to the horizon",
            dark = false, hasArt = true, whiteOnRed = true,
            bg = 0xFFF8F5FC, surface = 0xFFF8F5FC, card = 0xFFFFFFFF, variant = 0xFFECE6F6,
            text = 0xFF241D33, muted = 0xFF625A75,
            primary = 0xFF7C5CC4, secondary = 0xFFC2588F, tertiary = 0xFF3F8F7F,
            success = 0xFF2F8A4C, warning = 0xFFB7791F, danger = 0xFFC62828, info = 0xFF2F6FB5,
            codeBg = 0xFF211B2E, syntaxKeyword = 0xFFC4A7E7, syntaxString = 0xFFB5D49A, syntaxFunction = 0xFF9CC3E6
        ),
        seeded(
            id = "autumn_leaves", name = "Autumn Leaves", about = "A leafy branch, falling leaves and warm hills",
            dark = false, hasArt = true, whiteOnRed = true,
            bg = 0xFFFBF6F0, surface = 0xFFFBF6F0, card = 0xFFFFFFFF, variant = 0xFFF2E8DC,
            text = 0xFF2A1F17, muted = 0xFF6E5D4F,
            primary = 0xFFC0562B, secondary = 0xFFB57A1F, tertiary = 0xFF8A6E3C,
            success = 0xFF2F8A4C, warning = 0xFFB7791F, danger = 0xFFC62828, info = 0xFF2F6FB5,
            codeBg = 0xFF2A1F17, syntaxKeyword = 0xFFC4A7E7, syntaxString = 0xFFB5D49A, syntaxFunction = 0xFF9CC3E6
        ),
        seeded(
            id = "sky", name = "Sky", about = "Crisp, airy light blue",
            dark = false,
            bg = 0xFFF5F8FC, surface = 0xFFF5F8FC, card = 0xFFFFFFFF, variant = 0xFFE3EBF5,
            text = 0xFF0F1B2D, muted = 0xFF52637A,
            primary = 0xFF2563EB, secondary = 0xFF0EA5E9, tertiary = 0xFF7C3AED,
            success = 0xFF16A34A, warning = 0xFFB45309, danger = 0xFFDC2626, info = 0xFF0284C7,
            codeBg = 0xFF0F172A, syntaxKeyword = 0xFFC792EA, syntaxString = 0xFFA3E4A1, syntaxFunction = 0xFF82AAFF
        ),
        seeded(
            id = "sakura", name = "Sakura", about = "Soft cherry-blossom pink with a magenta accent",
            dark = false,
            bg = 0xFFFFF7F9, surface = 0xFFFFF7F9, card = 0xFFFFFFFF, variant = 0xFFFBE4EA,
            text = 0xFF3B1F2B, muted = 0xFF7F5A68,
            primary = 0xFFDB2777, secondary = 0xFFC026D3, tertiary = 0xFF7C3AED,
            success = 0xFF15803D, warning = 0xFFB45309, danger = 0xFFDC2626, info = 0xFF2563EB,
            codeBg = 0xFF2A1520, syntaxKeyword = 0xFFF472B6, syntaxString = 0xFF86EFAC, syntaxFunction = 0xFF93C5FD
        ),
        seeded(
            id = "mint", name = "Mint", about = "Fresh, clean light green",
            dark = false,
            bg = 0xFFF4FBF8, surface = 0xFFF4FBF8, card = 0xFFFFFFFF, variant = 0xFFDDF2EA,
            text = 0xFF10231B, muted = 0xFF4B6858,
            primary = 0xFF059669, secondary = 0xFF0D9488, tertiary = 0xFF7C3AED,
            success = 0xFF15803D, warning = 0xFFB45309, danger = 0xFFDC2626, info = 0xFF0369A1,
            codeBg = 0xFF0F1E19, syntaxKeyword = 0xFFC4B5FD, syntaxString = 0xFFA7F3D0, syntaxFunction = 0xFF7DD3FC
        ),
        seeded(
            id = "linen", name = "Linen", about = "Warm minimal off-white with a burnt-orange accent",
            dark = false,
            bg = 0xFFFBF8F3, surface = 0xFFFBF8F3, card = 0xFFFFFFFF, variant = 0xFFF0EBE3,
            text = 0xFF26211C, muted = 0xFF6F6861,
            primary = 0xFFC2410C, secondary = 0xFFEA580C, tertiary = 0xFF7C3AED,
            success = 0xFF15803D, warning = 0xFFB45309, danger = 0xFFDC2626, info = 0xFF1D4ED8,
            codeBg = 0xFF1F1B18, syntaxKeyword = 0xFFE4A7F0, syntaxString = 0xFFB7D99A, syntaxFunction = 0xFF8FC2F0
        ),
        seeded(
            id = "paper", name = "Paper", about = "Warm sepia paper with a rust accent, easy on the eyes",
            dark = false,
            bg = 0xFFF7F1E3, surface = 0xFFF7F1E3, card = 0xFFFFFAEF, variant = 0xFFECE3CE,
            text = 0xFF2B2418, muted = 0xFF6E6250,
            primary = 0xFF9A3412, secondary = 0xFFB45309, tertiary = 0xFF4D7C0F,
            success = 0xFF4D7C0F, warning = 0xFFB45309, danger = 0xFFB91C1C, info = 0xFF1D4ED8,
            codeBg = 0xFF2B2418, syntaxKeyword = 0xFFF0A6CA, syntaxString = 0xFFB5D49A, syntaxFunction = 0xFF9CC3E6
        ),
        seeded(
            id = "solarized_light", name = "Solarized Light", about = "The classic low-glare cream palette",
            dark = false,
            bg = 0xFFFDF6E3, surface = 0xFFFDF6E3, card = 0xFFFFFBEF, variant = 0xFFEEE8D5,
            text = 0xFF073642, muted = 0xFF586E75,
            primary = 0xFF268BD2, secondary = 0xFF2AA198, tertiary = 0xFF6C71C4,
            success = 0xFF859900, warning = 0xFFB58900, danger = 0xFFDC322F, info = 0xFF268BD2,
            codeBg = 0xFF002B36, syntaxKeyword = 0xFF859900, syntaxString = 0xFF2AA198, syntaxFunction = 0xFF268BD2
        )
    )

    /**
     * All 29 AntiGem Dark themes.
     */
    val darkThemes: List<ThemeSpec> = listOf(
        seeded(
            id = "discord", name = "Discord", about = "Discord's dark look: deep greys, blurple accent & yellow mentions",
            dark = true, isDefault = true, whiteOnRed = true,
            bg = 0xFF121214, surface = 0xFF1A1A1E, card = 0xFF222327, variant = 0xFF26272C,
            text = 0xFFFFFFFF, muted = 0xFFB5B6BC,
            primary = 0xFF5865F2, secondary = 0xFF4752C4, tertiary = 0xFF1ABC9C,
            success = 0xFF23A55A, warning = 0xFFF0B232, danger = 0xFFF23F43, info = 0xFF00A8FC,
            codeBg = 0xFF0F0F11, syntaxKeyword = 0xFF94A8FF, syntaxString = 0xFF57F287, syntaxFunction = 0xFF00A8FC,
            onPrimaryOverride = 0xFFFFFFFF, primaryContainerOverride = 0xFF2D305E,
            userBubbleOverride = 0xFF2E2F35, borderOverride = 0xFF2E2F35, outlineVariantOverride = 0xFF2A2B30
        ),
        seeded(
            id = "obsidian", name = "Obsidian", about = "Refined deep black with layered surfaces and a soft periwinkle glow",
            dark = true,
            bg = 0xFF0D0E12, surface = 0xFF0D0E12, card = 0xFF16181D, variant = 0xFF1F2229,
            text = 0xFFECEDF0, muted = 0xFF9297A3,
            primary = 0xFF8B9CFF, secondary = 0xFF6E7FF3, tertiary = 0xFFC4A1FF,
            success = 0xFF4ADE80, warning = 0xFFF5B454, danger = 0xFFF87171, info = 0xFF60A5FA,
            codeBg = 0xFF111318, syntaxKeyword = 0xFFC4A1FF, syntaxString = 0xFF9FE2B0, syntaxFunction = 0xFF8BB4FF
        ),
        seeded(
            id = "starry_night", name = "Starry Night", about = "A navy sky full of stars, the Milky Way and a crescent moon",
            dark = true, hasArt = true, whiteOnRed = true,
            bg = 0xFF0B1026, surface = 0xFF0B1026, card = 0xFF141B38, variant = 0xFF1C2547,
            text = 0xFFEEF1FF, muted = 0xFFA3ABD1,
            primary = 0xFF8EA8FF, secondary = 0xFFB69CFF, tertiary = 0xFFFFD580,
            success = 0xFF5EE0A0, warning = 0xFFFFD166, danger = 0xFFFF6B81, info = 0xFF7CC4FF,
            codeBg = 0xFF080C1D, syntaxKeyword = 0xFFB69CFF, syntaxString = 0xFFA7F3D0, syntaxFunction = 0xFF8EA8FF
        ),
        seeded(
            id = "nebula", name = "Nebula", about = "Violet and magenta clouds of gas, stars and a ringed planet",
            dark = true, hasArt = true, whiteOnRed = true,
            bg = 0xFF0E0A1F, surface = 0xFF0E0A1F, card = 0xFF181331, variant = 0xFF221B42,
            text = 0xFFF1ECFF, muted = 0xFFA9A1C9,
            primary = 0xFFC084FC, secondary = 0xFFF472B6, tertiary = 0xFF67E8F9,
            success = 0xFF4ADE80, warning = 0xFFFBBF24, danger = 0xFFFB7185, info = 0xFF7DD3FC,
            codeBg = 0xFF0A0717, syntaxKeyword = 0xFFF472B6, syntaxString = 0xFFA7F3D0, syntaxFunction = 0xFFC084FC
        ),
        seeded(
            id = "moonlit_lake", name = "Moonlit Lake", about = "A full moon shimmering on a still lake below dark hills",
            dark = true, hasArt = true, whiteOnRed = true,
            bg = 0xFF0A1424, surface = 0xFF0A1424, card = 0xFF122036, variant = 0xFF1A2A44,
            text = 0xFFEAF0FA, muted = 0xFF9AA9C0,
            primary = 0xFF93C5FD, secondary = 0xFFC4B5FD, tertiary = 0xFFFDE68A,
            success = 0xFF4ADE80, warning = 0xFFFBBF24, danger = 0xFFFB7185, info = 0xFF7DD3FC,
            codeBg = 0xFF07101D, syntaxKeyword = 0xFFC4B5FD, syntaxString = 0xFFA7F3D0, syntaxFunction = 0xFF93C5FD
        ),
        seeded(
            id = "ocean_dusk", name = "Ocean Dusk", about = "A sunset glow over calm, layered waves",
            dark = true, hasArt = true, whiteOnRed = true,
            bg = 0xFF0D1726, surface = 0xFF0D1726, card = 0xFF14213A, variant = 0xFF1B2C47,
            text = 0xFFE8F1FF, muted = 0xFF9DB0C8,
            primary = 0xFF4FC3F7, secondary = 0xFFFF9E7A, tertiary = 0xFFC4A1FF,
            success = 0xFF4ADE80, warning = 0xFFFBBF24, danger = 0xFFFB7185, info = 0xFF67E8F9,
            codeBg = 0xFF0A111D, syntaxKeyword = 0xFFC4A1FF, syntaxString = 0xFFA7F3D0, syntaxFunction = 0xFF4FC3F7
        ),
        seeded(
            id = "firefly_forest", name = "Firefly Forest", about = "Tall trees and fireflies glowing in the dark",
            dark = true, hasArt = true, whiteOnRed = true,
            bg = 0xFF0B1610, surface = 0xFF0B1610, card = 0xFF13221A, variant = 0xFF1B2E23,
            text = 0xFFE7F3EA, muted = 0xFF9BB3A2,
            primary = 0xFFA3E635, secondary = 0xFF4ADE80, tertiary = 0xFFFDE047,
            success = 0xFF4ADE80, warning = 0xFFFBBF24, danger = 0xFFF87171, info = 0xFF7DD3FC,
            codeBg = 0xFF08110C, syntaxKeyword = 0xFFC4B5FD, syntaxString = 0xFFA3E635, syntaxFunction = 0xFF86EFAC
        ),
        seeded(
            id = "dune_night", name = "Dune Night", about = "Desert dunes under warm stars and a crescent moon",
            dark = true, hasArt = true, whiteOnRed = true,
            bg = 0xFF140F1F, surface = 0xFF140F1F, card = 0xFF1E1730, variant = 0xFF2A2040,
            text = 0xFFF5EEE6, muted = 0xFFB3A69C,
            primary = 0xFFF5B971, secondary = 0xFFE88B5A, tertiary = 0xFFA78BFA,
            success = 0xFF86EFAC, warning = 0xFFFCD34D, danger = 0xFFFB7185, info = 0xFF93C5FD,
            codeBg = 0xFF0E0A17, syntaxKeyword = 0xFFE88B5A, syntaxString = 0xFFA7F3D0, syntaxFunction = 0xFF93C5FD
        ),
        seeded(
            id = "neon_skyline", name = "Neon Skyline", about = "A synthwave sun behind a city of lit windows",
            dark = true, hasArt = true, whiteOnRed = true,
            bg = 0xFF0F0B1E, surface = 0xFF0F0B1E, card = 0xFF19132E, variant = 0xFF241B40,
            text = 0xFFF1EDFF, muted = 0xFFA7A0C8,
            primary = 0xFFF472B6, secondary = 0xFF22D3EE, tertiary = 0xFFA78BFA,
            success = 0xFF4ADE80, warning = 0xFFFACC15, danger = 0xFFFB7185, info = 0xFF22D3EE,
            codeBg = 0xFF0A0715, syntaxKeyword = 0xFFF472B6, syntaxString = 0xFFA7F3D0, syntaxFunction = 0xFFA78BFA
        ),
        seeded(
            id = "deep_sea", name = "Deep Sea", about = "Light rays, bubbles and kelp in the deep blue",
            dark = true, hasArt = true, whiteOnRed = true,
            bg = 0xFF04161F, surface = 0xFF04161F, card = 0xFF0A2230, variant = 0xFF102D3D,
            text = 0xFFE2F5F8, muted = 0xFF8FB3BC,
            primary = 0xFF22D3EE, secondary = 0xFF2DD4BF, tertiary = 0xFFA5B4FC,
            success = 0xFF4ADE80, warning = 0xFFFBBF24, danger = 0xFFFB7185, info = 0xFF67E8F9,
            codeBg = 0xFF03111A, syntaxKeyword = 0xFFA5B4FC, syntaxString = 0xFF86EFAC, syntaxFunction = 0xFF22D3EE
        ),
        seeded(
            id = "ember_peaks", name = "Ember Peaks", about = "Volcanic peaks, a glowing horizon and drifting embers",
            dark = true, hasArt = true, whiteOnRed = true,
            bg = 0xFF140C0A, surface = 0xFF140C0A, card = 0xFF1E1412, variant = 0xFF2A1C18,
            text = 0xFFF6EAE4, muted = 0xFFB59E94,
            primary = 0xFFFB923C, secondary = 0xFFF43F5E, tertiary = 0xFFFBBF24,
            success = 0xFF4ADE80, warning = 0xFFFBBF24, danger = 0xFFF87171, info = 0xFF7DD3FC,
            codeBg = 0xFF0E0807, syntaxKeyword = 0xFFF43F5E, syntaxString = 0xFFBEF264, syntaxFunction = 0xFFFDBA74
        ),
        seeded(
            id = "winter_night", name = "Winter Night", about = "Snow falling over pines and a little cabin with a warm window",
            dark = true, hasArt = true, whiteOnRed = true,
            bg = 0xFF0B1220, surface = 0xFF0B1220, card = 0xFF131C2E, variant = 0xFF1B263B,
            text = 0xFFEEF3FA, muted = 0xFF9DAAC0,
            primary = 0xFF93C5FD, secondary = 0xFFC7D2FE, tertiary = 0xFFE0F2FE,
            success = 0xFF6EE7B7, warning = 0xFFFDE68A, danger = 0xFFFB7185, info = 0xFF7DD3FC,
            codeBg = 0xFF080E1A, syntaxKeyword = 0xFFC7D2FE, syntaxString = 0xFF6EE7B7, syntaxFunction = 0xFF93C5FD
        ),
        seeded(
            id = "twilight_peaks", name = "Twilight Peaks", about = "The last pink light behind purple mountains, the first stars",
            dark = true, hasArt = true, whiteOnRed = true,
            bg = 0xFF120F24, surface = 0xFF120F24, card = 0xFF1C1834, variant = 0xFF262145,
            text = 0xFFF2EEFF, muted = 0xFFA8A2C8,
            primary = 0xFFC4B5FD, secondary = 0xFFF9A8D4, tertiary = 0xFFFDBA74,
            success = 0xFF6EE7B7, warning = 0xFFFCD34D, danger = 0xFFFB7185, info = 0xFF93C5FD,
            codeBg = 0xFF0C0A1A, syntaxKeyword = 0xFFF9A8D4, syntaxString = 0xFF6EE7B7, syntaxFunction = 0xFFC4B5FD
        ),
        seeded(
            id = "midnight_aurora", name = "Midnight Aurora", about = "Deep ink-blue midnight with luminous violet, aurora teal and rose accents",
            dark = true,
            bg = 0xFF0A0B14, surface = 0xFF0F111C, card = 0xFF151826, variant = 0xFF1C2033,
            text = 0xFFE8EAF6, muted = 0xFF9AA1BF,
            primary = 0xFFA78BFA, secondary = 0xFF7C6AE6, tertiary = 0xFF5EEAD4,
            success = 0xFF4ADE80, warning = 0xFFFBBF24, danger = 0xFFFB7185, info = 0xFF60A5FA,
            codeBg = 0xFF0C0E19, syntaxKeyword = 0xFFC4A7FF, syntaxString = 0xFF9AE6B4, syntaxFunction = 0xFF7DB5FF,
            onPrimaryOverride = 0xFF14102B, primaryContainerOverride = 0xFF373256,
            userBubbleOverride = 0xFF252A47, borderOverride = 0xFF2D313F, outlineVariantOverride = 0xFF23283F,
            errorContainerOverride = 0xFF492B38
        ),
        seeded(
            id = "graphite", name = "Graphite", about = "Warm charcoal with a glowing amber accent",
            dark = true,
            bg = 0xFF121212, surface = 0xFF121212, card = 0xFF1B1B1C, variant = 0xFF262628,
            text = 0xFFEDEBE8, muted = 0xFFA29E98,
            primary = 0xFFF0A04B, secondary = 0xFFD9822B, tertiary = 0xFFB794F4,
            success = 0xFF5BD18A, warning = 0xFFF4C152, danger = 0xFFEF6B6B, info = 0xFF6CB4F2,
            codeBg = 0xFF161616, syntaxKeyword = 0xFFC678DD, syntaxString = 0xFF98C379, syntaxFunction = 0xFF61AFEF
        ),
        seeded(
            id = "midnight", name = "Midnight", about = "Pure black for OLED screens, with an electric cyan accent",
            dark = true,
            bg = 0xFF000000, surface = 0xFF000000, card = 0xFF0F1115, variant = 0xFF1A1D24,
            text = 0xFFECEFF4, muted = 0xFF9AA3B2,
            primary = 0xFF22D3EE, secondary = 0xFF0891B2, tertiary = 0xFFA78BFA,
            success = 0xFF22C55E, warning = 0xFFF59E0B, danger = 0xFFF43F5E, info = 0xFF60A5FA,
            codeBg = 0xFF0A0C10, syntaxKeyword = 0xFFC792EA, syntaxString = 0xFFC3E88D, syntaxFunction = 0xFF82AAFF
        ),
        seeded(
            id = "high_contrast", name = "High Contrast", about = "Maximum readability: white on black with bold yellow",
            dark = true,
            bg = 0xFF000000, surface = 0xFF000000, card = 0xFF0D0D0D, variant = 0xFF1F1F1F,
            text = 0xFFFFFFFF, muted = 0xFFD4D4D4,
            primary = 0xFFFFD60A, secondary = 0xFF00E5FF, tertiary = 0xFFFF6EFF,
            success = 0xFF00E676, warning = 0xFFFFC400, danger = 0xFFFF5252, info = 0xFF40C4FF,
            codeBg = 0xFF000000, syntaxKeyword = 0xFFFF6EFF, syntaxString = 0xFF00E676, syntaxFunction = 0xFF40C4FF
        ),
        seeded(
            id = "antigem_dark", name = "Amber Night", about = "AntiGem's original warm dark look with the amber accent",
            dark = true,
            bg = 0xFF181816, surface = 0xFF181816, card = 0xFF232320, variant = 0xFF32312D,
            text = 0xFFF5F5F4, muted = 0xFFA8A29E,
            primary = 0xFFD97706, secondary = 0xFFB45309, tertiary = 0xFF8B5CF6,
            success = 0xFF16A34A, warning = 0xFFD97706, danger = 0xFFDC2626, info = 0xFF3B82F6,
            codeBg = 0xFF1E1E1C, syntaxKeyword = 0xFFC678DD, syntaxString = 0xFF98C379, syntaxFunction = 0xFF61AFEF,
            onPrimaryOverride = 0xFFFFFFFF, userBubbleOverride = 0xFF32312D, borderOverride = 0xFF34332F
        ),
        seeded(
            id = "mocha", name = "Mocha", about = "Cozy pastel dark: lavender, pink and sky on deep cocoa-blue",
            dark = true,
            bg = 0xFF1E1E2E, surface = 0xFF1E1E2E, card = 0xFF252536, variant = 0xFF313244,
            text = 0xFFCDD6F4, muted = 0xFFA6ADC8,
            primary = 0xFFCBA6F7, secondary = 0xFFF5C2E7, tertiary = 0xFF89B4FA,
            success = 0xFFA6E3A1, warning = 0xFFF9E2AF, danger = 0xFFF38BA8, info = 0xFF89DCEB,
            codeBg = 0xFF181825, syntaxKeyword = 0xFFCBA6F7, syntaxString = 0xFFA6E3A1, syntaxFunction = 0xFF89B4FA
        ),
        seeded(
            id = "neon_city", name = "Neon City", about = "Night-time city blues with electric violet",
            dark = true,
            bg = 0xFF1A1B26, surface = 0xFF1A1B26, card = 0xFF1F2335, variant = 0xFF292E42,
            text = 0xFFC0CAF5, muted = 0xFF8B93B8,
            primary = 0xFF7AA2F7, secondary = 0xFFBB9AF7, tertiary = 0xFF7DCFFF,
            success = 0xFF9ECE6A, warning = 0xFFE0AF68, danger = 0xFFF7768E, info = 0xFF7DCFFF,
            codeBg = 0xFF16161E, syntaxKeyword = 0xFFBB9AF7, syntaxString = 0xFF9ECE6A, syntaxFunction = 0xFF7AA2F7
        ),
        seeded(
            id = "aurora", name = "Aurora", about = "Northern-lights teal and violet over a deep night sky",
            dark = true,
            bg = 0xFF0B1118, surface = 0xFF0B1118, card = 0xFF121A23, variant = 0xFF1A2530,
            text = 0xFFE3ECF2, muted = 0xFF8DA2B3,
            primary = 0xFF2DD4BF, secondary = 0xFF34D399, tertiary = 0xFFA78BFA,
            success = 0xFF4ADE80, warning = 0xFFFBBF24, danger = 0xFFFB7185, info = 0xFF67E8F9,
            codeBg = 0xFF0A1016, syntaxKeyword = 0xFFA78BFA, syntaxString = 0xFF86EFAC, syntaxFunction = 0xFF67E8F9
        ),
        seeded(
            id = "nord", name = "Nord", about = "Calm arctic blue-grey",
            dark = true,
            bg = 0xFF2E3440, surface = 0xFF2E3440, card = 0xFF3B4252, variant = 0xFF434C5E,
            text = 0xFFECEFF4, muted = 0xFFA3ADC2,
            primary = 0xFF88C0D0, secondary = 0xFF81A1C1, tertiary = 0xFFB48EAD,
            success = 0xFFA3BE8C, warning = 0xFFEBCB8B, danger = 0xFFBF616A, info = 0xFF5E81AC,
            codeBg = 0xFF272C36, syntaxKeyword = 0xFF81A1C1, syntaxString = 0xFFA3BE8C, syntaxFunction = 0xFF88C0D0
        ),
        seeded(
            id = "dracula", name = "Dracula", about = "Dark purple with vivid pink, green and cyan",
            dark = true,
            bg = 0xFF282A36, surface = 0xFF282A36, card = 0xFF303241, variant = 0xFF44475A,
            text = 0xFFF8F8F2, muted = 0xFFA9ADCB,
            primary = 0xFFBD93F9, secondary = 0xFFFF79C6, tertiary = 0xFF8BE9FD,
            success = 0xFF50FA7B, warning = 0xFFFFB86C, danger = 0xFFFF5555, info = 0xFF8BE9FD,
            codeBg = 0xFF21222C, syntaxKeyword = 0xFFFF79C6, syntaxString = 0xFFF1FA8C, syntaxFunction = 0xFF50FA7B
        ),
        seeded(
            id = "velvet", name = "Velvet", about = "Dusky rose and soft violet on deep plum",
            dark = true,
            bg = 0xFF191724, surface = 0xFF191724, card = 0xFF1F1D2E, variant = 0xFF26233A,
            text = 0xFFE0DEF4, muted = 0xFF9A96B5,
            primary = 0xFFEBBCBA, secondary = 0xFFC4A7E7, tertiary = 0xFF9CCFD8,
            success = 0xFF95D5A7, warning = 0xFFF6C177, danger = 0xFFEB6F92, info = 0xFF9CCFD8,
            codeBg = 0xFF16141F, syntaxKeyword = 0xFFC4A7E7, syntaxString = 0xFFF6C177, syntaxFunction = 0xFFEA9A97
        ),
        seeded(
            id = "ocean", name = "Deep Ocean", about = "Deep navy with a sky-blue accent",
            dark = true,
            bg = 0xFF0B1426, surface = 0xFF0B1426, card = 0xFF111D33, variant = 0xFF1A2942,
            text = 0xFFE2E8F0, muted = 0xFF94A3B8,
            primary = 0xFF38BDF8, secondary = 0xFF6366F1, tertiary = 0xFFF472B6,
            success = 0xFF34D399, warning = 0xFFFBBF24, danger = 0xFFFB7185, info = 0xFF38BDF8,
            codeBg = 0xFF070E1C, syntaxKeyword = 0xFFC084FC, syntaxString = 0xFF86EFAC, syntaxFunction = 0xFF7DD3FC
        ),
        seeded(
            id = "ember", name = "Ember", about = "Retro warm dark: toasted browns with orange and gold",
            dark = true,
            bg = 0xFF1D2021, surface = 0xFF1D2021, card = 0xFF282828, variant = 0xFF32302F,
            text = 0xFFEBDBB2, muted = 0xFFA89984,
            primary = 0xFFFE8019, secondary = 0xFFFABD2F, tertiary = 0xFFD3869B,
            success = 0xFFB8BB26, warning = 0xFFFABD2F, danger = 0xFFFB4934, info = 0xFF83A598,
            codeBg = 0xFF1A1C1D, syntaxKeyword = 0xFFFB4934, syntaxString = 0xFFB8BB26, syntaxFunction = 0xFF8EC07C
        ),
        seeded(
            id = "forest", name = "Forest", about = "Dark pine green with a fresh leaf accent",
            dark = true,
            bg = 0xFF0F1A14, surface = 0xFF0F1A14, card = 0xFF16241C, variant = 0xFF1E3127,
            text = 0xFFE6F0E9, muted = 0xFF9DB5A6,
            primary = 0xFF4ADE80, secondary = 0xFF2DD4BF, tertiary = 0xFFFACC15,
            success = 0xFF4ADE80, warning = 0xFFFBBF24, danger = 0xFFF87171, info = 0xFF60A5FA,
            codeBg = 0xFF0A120E, syntaxKeyword = 0xFFC4B5FD, syntaxString = 0xFFA7F3D0, syntaxFunction = 0xFF7DD3FC
        ),
        seeded(
            id = "sunset", name = "Sunset", about = "Warm plum dusk with an orange glow",
            dark = true,
            bg = 0xFF1C1020, surface = 0xFF1C1020, card = 0xFF26162B, variant = 0xFF342036,
            text = 0xFFF6E7EF, muted = 0xFFC2A3B4,
            primary = 0xFFFB923C, secondary = 0xFFF472B6, tertiary = 0xFFC084FC,
            success = 0xFF4ADE80, warning = 0xFFFBBF24, danger = 0xFFF43F5E, info = 0xFF818CF8,
            codeBg = 0xFF140A17, syntaxKeyword = 0xFFF472B6, syntaxString = 0xFFBEF264, syntaxFunction = 0xFF93C5FD
        ),
        seeded(
            id = "solarized_dark", name = "Solarized Dark", about = "The classic low-glare teal-black palette",
            dark = true,
            bg = 0xFF002B36, surface = 0xFF002B36, card = 0xFF073642, variant = 0xFF0B4452,
            text = 0xFFEEE8D5, muted = 0xFF93A1A1,
            primary = 0xFF268BD2, secondary = 0xFF2AA198, tertiary = 0xFF6C71C4,
            success = 0xFF859900, warning = 0xFFB58900, danger = 0xFFDC322F, info = 0xFF2AA198,
            codeBg = 0xFF00212B, syntaxKeyword = 0xFF859900, syntaxString = 0xFF2AA198, syntaxFunction = 0xFF268BD2
        )
    )

    val all: List<ThemeSpec> = lightThemes + darkThemes

    fun find(id: String?): ThemeSpec? {
        if (id.isNullOrBlank()) return null
        return all.firstOrNull { it.id == id }
    }

    fun defaultFor(dark: Boolean): ThemeSpec =
        find(if (dark) DARK_DEFAULT else LIGHT_DEFAULT) ?: if (dark) darkThemes.first() else lightThemes.first()

    fun resolveFor(id: String?, dark: Boolean): ThemeSpec =
        find(id)?.takeIf { it.dark == dark } ?: defaultFor(dark)
}
