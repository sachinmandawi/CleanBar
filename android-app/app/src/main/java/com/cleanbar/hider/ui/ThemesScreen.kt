package com.cleanbar.hider.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cleanbar.hider.ads.findActivity
import com.sachinmandawi.themes.AppThemeMeta
import com.sachinmandawi.themes.AppThemePalette
import com.sachinmandawi.themes.ThemeMode
import com.sachinmandawi.themes.ThemeSpec
import com.sachinmandawi.themes.ThemesGalleryContent
import com.sachinmandawi.themes.themeScreenWallpaper

@Composable
fun ThemesScreen(
    themeMode: ThemeMode,
    lightThemeId: String,
    darkThemeId: String,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSelectTheme: (ThemeSpec) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val c = AppThemePalette
    val meta = AppThemeMeta
    val cardBg = if (meta.hasArt) c.surface.copy(alpha = 0.88f) else c.surface
    val wallpaperMod = if (meta.hasArt) {
        Modifier.themeScreenWallpaper(meta.themeId, c.bg)
    } else {
        Modifier
    }

    BackHandler(enabled = true) {
        doVibrate(context)
        onBack()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .then(wallpaperMod)
            .safeDrawingPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val backInteraction = remember { MutableInteractionSource() }
                val isBackPressed by backInteraction.collectIsPressedAsState()
                val backScale by animateFloatAsState(
                    targetValue = if (isBackPressed) 0.88f else 1f,
                    animationSpec = tween(durationMillis = 150),
                    label = "themesBackScale"
                )

                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .scale(backScale)
                        .clip(CircleShape)
                        .background(cardBg)
                        .border(1.dp, c.line, CircleShape)
                        .clickable(
                            interactionSource = backInteraction,
                            indication = null
                        ) {
                            doVibrate(context)
                            onBack()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = c.text,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(modifier = Modifier.width(14.dp))

                Text(
                    text = "Themes",
                    color = c.text,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            ThemesGalleryContent(
                themeMode = themeMode,
                lightThemeId = lightThemeId,
                darkThemeId = darkThemeId,
                onSetThemeMode = onSetThemeMode,
                onSelectTheme = { spec ->
                    onSelectTheme(spec)
                    // Capped interstitial after theme applies (see AdsManager)
                    context.findActivity()?.let { activity ->
                        com.cleanbar.hider.ads.AdsManager.onThemeApplied(activity)
                    }
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}
