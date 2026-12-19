package com.sachinmandawi.themes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Drop-in Themes Gallery screen matching AntiGem's live 2-column theme picker:
 * - Auto / Light / Dark / Material mode cards
 * - Light Theme grid (15 themes, including 7 illustrated wallpapers)
 * - Dark Theme grid (29 themes, including 11 illustrated wallpapers)
 */
@Composable
fun ThemesGalleryContent(
    themeMode: ThemeMode,
    lightThemeId: String,
    darkThemeId: String,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSelectTheme: (ThemeSpec) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = AppThemePalette
    val haptics = LocalHapticFeedback.current
    val lightRows = remember { ThemeCatalog.lightThemes.chunked(2) }
    val darkRows = remember { ThemeCatalog.darkThemes.chunked(2) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "mode_header") {
            Column {
                Text("Color Theme", color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val modes = listOf(
                        Triple(ThemeMode.SYSTEM, "Auto", Icons.Rounded.BrightnessAuto),
                        Triple(ThemeMode.LIGHT, "Light", Icons.Rounded.LightMode),
                        Triple(ThemeMode.DARK, "Dark", Icons.Rounded.DarkMode),
                        Triple(ThemeMode.MATERIAL, "Material", Icons.Rounded.Palette)
                    )
                    modes.forEach { (mode, label, icon) ->
                        ModeCard(
                            label = label,
                            icon = icon,
                            selected = themeMode == mode,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSetThemeMode(mode)
                            }
                        )
                    }
                }
                if (themeMode == ThemeMode.MATERIAL) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Follows your Android wallpaper colors (Android 12+). Tap any card below to switch to a preset theme.",
                        color = c.muted,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp
                    )
                }
            }
        }

        item(key = "light_header") {
            Spacer(Modifier.height(6.dp))
            GallerySectionHeader(
                title = "Light Theme (${ThemeCatalog.lightThemes.size})",
                hint = "Used in Light mode and by Auto during daytime"
            )
        }

        items(lightRows, key = { row -> "light_${row.first().id}" }) { row ->
            ThemeCardRow(
                row = row,
                selectedId = lightThemeId,
                onPick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectTheme(it)
                }
            )
        }

        item(key = "dark_header") {
            Spacer(Modifier.height(10.dp))
            GallerySectionHeader(
                title = "Dark Theme (${ThemeCatalog.darkThemes.size})",
                hint = "Used in Dark mode and by Auto at night"
            )
        }

        items(darkRows, key = { row -> "dark_${row.first().id}" }) { row ->
            ThemeCardRow(
                row = row,
                selectedId = darkThemeId,
                onPick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectTheme(it)
                }
            )
        }

        item(key = "gallery_footer") {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Cards marked with a landscape icon include an illustrated wallpaper drawn in code.",
                color = c.muted,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                modifier = Modifier.padding(bottom = 18.dp)
            )
        }
    }
}

@Composable
private fun ModeCard(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val c = AppThemePalette
    val hasArt = AppThemeMeta.hasArt
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (selected) c.pillActive else if (hasArt) c.surface.copy(alpha = 0.84f) else c.surface)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) c.accent else c.lineSoft, shape)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) c.accent else c.muted,
            modifier = Modifier.size(21.dp)
        )
        Spacer(Modifier.height(5.dp))
        Text(
            text = label,
            color = if (selected) c.accent else c.text,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun GallerySectionHeader(title: String, hint: String) {
    val c = AppThemePalette
    Column {
        Text(title, color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(hint, color = c.muted, fontSize = 11.5.sp)
    }
}

@Composable
private fun ThemeCardRow(
    row: List<ThemeSpec>,
    selectedId: String,
    onPick: (ThemeSpec) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        row.forEach { spec ->
            ThemePreviewCard(
                spec = spec,
                selected = spec.id == selectedId,
                modifier = Modifier.weight(1f),
                onClick = { onPick(spec) }
            )
        }
        if (row.size == 1) Spacer(Modifier.weight(1f))
    }
}

@Composable
fun ThemePreviewCard(
    spec: ThemeSpec,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val c = AppThemePalette
    val hasArt = AppThemeMeta.hasArt
    val shape = RoundedCornerShape(14.dp)

    Column(
        modifier = modifier
            .clip(shape)
            .background(if (hasArt) c.surface.copy(alpha = 0.88f) else c.surface)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) c.accent else c.lineSoft,
                shape = shape
            )
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(88.dp)
                .background(spec.bgColor)
                .themeCardWallpaper(spec)
                .padding(8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.66f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(spec.cardColor)
                    .padding(7.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(Modifier.fillMaxWidth(0.8f).height(5.dp).clip(RoundedCornerShape(50)).background(spec.textColor))
                Box(Modifier.fillMaxWidth(0.55f).height(4.dp).clip(RoundedCornerShape(50)).background(spec.mutedColor))
                Box(Modifier.width(30.dp).height(10.dp).clip(RoundedCornerShape(50)).background(spec.primaryColor))
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .width(34.dp)
                    .height(14.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(spec.userBubbleColor)
            )

            Row(
                modifier = Modifier.align(Alignment.BottomStart),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(spec.codeBgColor)
                        .padding(horizontal = 4.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    listOf(spec.syntaxKeywordColor, spec.syntaxStringColor, spec.syntaxFunctionColor).forEach { col ->
                        Box(Modifier.width(9.dp).height(3.dp).clip(RoundedCornerShape(50)).background(col))
                    }
                }
                Spacer(Modifier.width(6.dp))
                listOf(spec.successColor, spec.warningColor, spec.dangerColor, spec.infoColor).forEach { col ->
                    Box(Modifier.padding(end = 3.dp).size(7.dp).clip(CircleShape).background(col))
                }
            }

            if (spec.isDefault || spec.hasArt) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 4.dp, y = (-4).dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(c.accent)
                        .border(1.5.dp, spec.bgColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (spec.isDefault) Icons.Rounded.Star else Icons.Rounded.Landscape,
                        contentDescription = if (spec.isDefault) "Default" else "Wallpaper",
                        tint = c.onAccent,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = spec.name,
                color = c.text,
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Selected",
                    tint = c.accent,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}
