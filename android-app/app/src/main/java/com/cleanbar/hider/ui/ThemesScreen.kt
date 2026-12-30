package com.cleanbar.hider.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cleanbar.hider.ads.AdsManager
import com.cleanbar.hider.ads.ThemeUnlockRules
import com.cleanbar.hider.ads.findActivity
import com.sachinmandawi.themes.AppThemeMeta
import com.sachinmandawi.themes.AppThemePalette
import com.sachinmandawi.themes.ThemeCatalog
import com.sachinmandawi.themes.ThemeMode
import com.sachinmandawi.themes.ThemeSpec
import com.sachinmandawi.themes.ThemesGalleryContent
import com.sachinmandawi.themes.themeCardWallpaper
import com.sachinmandawi.themes.themeScreenWallpaper
import kotlinx.coroutines.delay

@Composable
fun ThemesScreen(
    themeMode: ThemeMode,
    lightThemeId: String,
    darkThemeId: String,
    unlockedIds: Set<String>,
    onUnlockId: (String) -> Unit,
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

    val totalCount = ThemeCatalog.all.size
    val unlockedCount = ThemeUnlockRules.unlockedCatalogCount(unlockedIds)
    val darkUnlocked = ThemeUnlockRules.hasAnyDarkUnlocked(unlockedIds)
    val materialUnlocked = ThemeUnlockRules.isMaterialUnlocked(unlockedIds)

    var pendingUnlockSpec by remember { mutableStateOf<ThemeSpec?>(null) }
    var pendingUnlockMaterial by remember { mutableStateOf(false) }
    var pendingModeAfterUnlock by remember { mutableStateOf<ThemeMode?>(null) }
    var isLoadingAd by remember { mutableStateOf(false) }
    var toastMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(toastMessage) {
        if (toastMessage != null) {
            delay(2500)
            toastMessage = null
        }
    }

    LaunchedEffect(Unit) {
        AdsManager.preloadRewarded(context.applicationContext)
    }

    fun dismissDialog() {
        if (!isLoadingAd) {
            pendingUnlockSpec = null
            pendingUnlockMaterial = false
            pendingModeAfterUnlock = null
        }
    }

    BackHandler(enabled = true) {
        if (pendingUnlockSpec != null || pendingUnlockMaterial) {
            dismissDialog()
        } else {
            doVibrate(context)
            onBack()
        }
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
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

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(c.pillActive)
                        .border(1.dp, c.lineSoft, CircleShape)
                        .padding(horizontal = 11.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "$unlockedCount / $totalCount",
                        color = c.accent,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            ThemesGalleryContent(
                themeMode = themeMode,
                lightThemeId = lightThemeId,
                darkThemeId = darkThemeId,
                unlockedIds = unlockedIds,
                unlockGated = true,
                darkModeUnlocked = darkUnlocked,
                materialUnlocked = materialUnlocked,
                onSetThemeMode = onSetThemeMode,
                onLockedModeClick = { mode ->
                    if (mode == ThemeMode.MATERIAL) {
                        pendingUnlockMaterial = true
                        pendingUnlockSpec = null
                        pendingModeAfterUnlock = ThemeMode.MATERIAL
                    } else {
                        pendingUnlockMaterial = false
                        pendingUnlockSpec = ThemeCatalog.defaultFor(dark = true)
                        pendingModeAfterUnlock = mode
                    }
                },
                onSelectTheme = { spec ->
                    if (ThemeUnlockRules.isThemeUnlocked(spec.id, unlockedIds)) {
                        onSelectTheme(spec)
                    } else {
                        pendingUnlockMaterial = false
                        pendingModeAfterUnlock = null
                        pendingUnlockSpec = spec
                    }
                },
                modifier = Modifier.weight(1f)
            )
        }

        // Clear AdMob-compliant Rewarded Theme Unlock Dialog
        if (pendingUnlockSpec != null || pendingUnlockMaterial) {
            val unlockSpec = pendingUnlockSpec
            val targetName = if (pendingUnlockMaterial) "Material You" else unlockSpec!!.name
            val modeAfter = pendingModeAfterUnlock

            ThemeUnlockDialog(
                title = "Unlock $targetName?",
                spec = unlockSpec,
                isMaterial = pendingUnlockMaterial,
                isLoading = isLoadingAd,
                onCancel = { dismissDialog() },
                onWatchAd = {
                    val activity = context.findActivity()
                    if (activity == null) {
                        toastMessage = "Unable to open ad right now."
                        return@ThemeUnlockDialog
                    }
                    var unlockedInSession = false
                    AdsManager.showRewardedUnlock(
                        activity = activity,
                        onLoadingChanged = { loading -> isLoadingAd = loading },
                        onRewardEarned = {
                            unlockedInSession = true
                            if (pendingUnlockMaterial) {
                                onUnlockId(ThemeUnlockRules.MATERIAL_UNLOCK_ID)
                                onSetThemeMode(ThemeMode.MATERIAL)
                            } else if (unlockSpec != null) {
                                onUnlockId(unlockSpec.id)
                                onSelectTheme(unlockSpec)
                                if (modeAfter != null) {
                                    onSetThemeMode(modeAfter)
                                }
                            }
                        },
                        onClosed = { earned ->
                            isLoadingAd = false
                            if (earned || unlockedInSession) {
                                pendingUnlockSpec = null
                                pendingUnlockMaterial = false
                                pendingModeAfterUnlock = null
                                toastMessage = "$targetName unlocked forever!"
                            } else {
                                toastMessage = "Watch the full ad to unlock $targetName."
                            }
                        },
                        onUnavailable = { reason ->
                            isLoadingAd = false
                            toastMessage = reason.ifBlank { "Ad unavailable right now. Try again later." }
                        }
                    )
                }
            )
        }

        CleanBarBottomToast(
            message = toastMessage,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp)
        )
    }
}

@Composable
private fun ThemeUnlockDialog(
    title: String,
    spec: ThemeSpec?,
    isMaterial: Boolean,
    isLoading: Boolean,
    onCancel: () -> Unit,
    onWatchAd: () -> Unit
) {
    val c = AppThemePalette

    Dialog(
        onDismissRequest = { if (!isLoading) onCancel() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 310.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(c.surface)
                .border(1.dp, c.line, RoundedCornerShape(22.dp))
                .padding(16.dp)
        ) {
            // Theme miniature preview swatch
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(106.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(spec?.bgColor ?: c.pillActive)
                    .then(if (spec != null) Modifier.themeCardWallpaper(spec) else Modifier)
                    .padding(12.dp)
            ) {
                if (spec != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth(0.65f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(spec.cardColor)
                            .padding(9.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(Modifier.fillMaxWidth(0.78f).height(6.dp).clip(RoundedCornerShape(50)).background(spec.textColor))
                        Box(Modifier.fillMaxWidth(0.54f).height(5.dp).clip(RoundedCornerShape(50)).background(spec.mutedColor))
                        Box(Modifier.width(34.dp).height(11.dp).clip(RoundedCornerShape(50)).background(spec.primaryColor))
                    }
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .clip(CircleShape)
                            .background(Color(0xB8141016))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Lock, null, tint = Color.White, modifier = Modifier.size(10.dp))
                        Text(
                            text = if (spec.dark) "Dark" else "Light",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else if (isMaterial) {
                    Icon(
                        imageVector = Icons.Rounded.Palette,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(44.dp)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Text(
                text = title,
                color = c.text,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(Modifier.height(5.dp))

            Text(
                text = "Watch 1 short video ad to unlock this theme permanently on this device.",
                color = c.muted,
                fontSize = 12.5.sp,
                lineHeight = 17.5.sp
            )

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.pillActive.copy(alpha = 0.7f))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.Check, null, tint = c.accent, modifier = Modifier.size(14.dp))
                Text(
                    text = "One-time unlock  •  No auto-ads",
                    color = c.accent,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Button(
                    onClick = onCancel,
                    enabled = !isLoading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.surface2,
                        contentColor = c.text
                    ),
                    border = BorderStroke(1.dp, c.line),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                ) {
                    Text("Cancel", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }

                Button(
                    onClick = onWatchAd,
                    enabled = !isLoading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.accent,
                        contentColor = c.onAccent
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1.25f)
                        .height(40.dp)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            color = c.onAccent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text("Loading...", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Watch Ad", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
