package com.cleanbar.hider.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.cleanbar.hider.service.KeepAliveService
import com.cleanbar.hider.shizuku.ImmersiveController
import com.cleanbar.hider.shizuku.ShizukuManager
import com.cleanbar.hider.shizuku.SystemTweaksController
import com.cleanbar.hider.util.PreferencesHelper
import com.cleanbar.hider.util.ScheduleLogic
import com.cleanbar.hider.util.UpdateChecker
import com.sachinmandawi.themes.AppThemeMeta
import com.sachinmandawi.themes.AppThemePalette
import com.sachinmandawi.themes.themeScreenWallpaper
import kotlinx.coroutines.launch

@Composable
fun MainScreen(
    isShizukuActive: Boolean,
    hasShizukuPermission: Boolean,
    onRefreshStatus: () -> Unit,
    onNavigateToStatusBar: () -> Unit,
    onNavigateToBattery: () -> Unit,
    onNavigateToAnimation: () -> Unit,
    onNavigateToAppRules: () -> Unit,
    onNavigateToAbout: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val c = AppThemePalette
    val meta = AppThemeMeta
    val cardBg = themeCardBg()
    val wallpaperMod = if (meta.hasArt) {
        Modifier.themeScreenWallpaper(meta.themeId, c.bg)
    } else {
        Modifier
    }

    var isHidden by remember { mutableStateOf(PreferencesHelper.isTargetHidden(context)) }
    var scheduleEnabled by remember { mutableStateOf(PreferencesHelper.isScheduleEnabled(context)) }
    var scheduleText by remember {
        mutableStateOf(
            if (PreferencesHelper.isScheduleEnabled(context)) {
                val hT = ScheduleLogic.formatTime12Hour(
                    PreferencesHelper.getScheduleHideHour(context),
                    PreferencesHelper.getScheduleHideMinute(context)
                )
                val sT = ScheduleLogic.formatTime12Hour(
                    PreferencesHelper.getScheduleShowHour(context),
                    PreferencesHelper.getScheduleShowMinute(context)
                )
                "$hT → $sT"
            } else {
                null
            }
        )
    }

    var batterySpoofed by remember { mutableStateOf(PreferencesHelper.isBatterySpoofEnabled(context)) }
    var batteryLevel by remember { mutableIntStateOf(PreferencesHelper.getBatterySpoofLevel(context)) }
    var batteryCharging by remember { mutableStateOf(PreferencesHelper.isBatterySpoofCharging(context)) }
    var batteryResetMins by remember { mutableIntStateOf(PreferencesHelper.getBatteryResetMinutes(context)) }

    var animBadge by remember {
        mutableStateOf(SystemTweaksController.readCachedAnimationScales(context)?.badgeLabelOrNull())
    }

    var rulesCount by remember { mutableIntStateOf(PreferencesHelper.getAppRules(context).size) }

    var updateInfo by remember { mutableStateOf<UpdateChecker.UpdateResult?>(null) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }
    var updateProgress by remember { mutableStateOf(0f) }
    var downloadedApk by remember { mutableStateOf<java.io.File?>(null) }
    var updateError by remember { mutableStateOf<String?>(null) }

    var whatsNew by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val now = System.currentTimeMillis()
        val last = PreferencesHelper.getLastUpdateCheckMs(context)
        if (now - last < 24L * 60L * 60L * 1000L) return@LaunchedEffect
        val res = UpdateChecker.checkForUpdates(UpdateChecker.CURRENT_VERSION)
        PreferencesHelper.setLastUpdateCheckMs(context, System.currentTimeMillis())
        res.onSuccess { update ->
            if (update.hasUpdate) {
                updateInfo = update
            }
        }
    }

    // What's new after install (first open on a new version)
    LaunchedEffect(Unit) {
        val current = UpdateChecker.CURRENT_VERSION
        val seen = PreferencesHelper.getLastSeenWhatsNewVersion(context)
        if (seen == current) return@LaunchedEffect

        val notes = UpdateChecker.formatReleaseNotes(UpdateChecker.getReleaseNotes(current).getOrNull()?.trim().orEmpty())
        // Mark seen even if fetch fails/empty so we don't retry every launch.
        PreferencesHelper.setLastSeenWhatsNewVersion(context, current)
        if (notes.isNotBlank()) {
            whatsNew = notes
        }
    }

    suspend fun syncLiveState() {
        val schedOn = PreferencesHelper.isScheduleEnabled(context)
        val newSchedText = if (schedOn) {
            val hT = ScheduleLogic.formatTime12Hour(
                PreferencesHelper.getScheduleHideHour(context),
                PreferencesHelper.getScheduleHideMinute(context)
            )
            val sT = ScheduleLogic.formatTime12Hour(
                PreferencesHelper.getScheduleShowHour(context),
                PreferencesHelper.getScheduleShowMinute(context)
            )
            "$hT → $sT"
        } else {
            null
        }
        if (scheduleEnabled != schedOn) scheduleEnabled = schedOn
        if (scheduleText != newSchedText) scheduleText = newSchedText

        val hiddenNow = ImmersiveController.isCurrentlyHidden(context)
        if (isHidden != hiddenNow) isHidden = hiddenNow

        val bat = SystemTweaksController.readBatteryState(context)
        if (bat != null) {
            if (batterySpoofed != bat.isSpoofed) batterySpoofed = bat.isSpoofed
            if (batteryLevel != bat.level) batteryLevel = bat.level
            if (batteryCharging != bat.isCharging) batteryCharging = bat.isCharging
        }
        val resetNow = PreferencesHelper.getBatteryResetMinutes(context)
        if (batteryResetMins != resetNow) batteryResetMins = resetNow

        val anim = SystemTweaksController.readAnimationScales(context)
        if (anim != null) {
            val nextBadge = anim.badgeLabelOrNull()
            if (animBadge != nextBadge) animBadge = nextBadge
        }

        val rulesNow = PreferencesHelper.getAppRules(context).size
        if (rulesCount != rulesNow) rulesCount = rulesNow

        if (ShizukuManager.hasPermission() &&
            PreferencesHelper.isPersistentModeEnabled(context) &&
            PreferencesHelper.isTargetHidden(context)
        ) {
            KeepAliveService.start(context, skipInitialReapply = true)
        }
    }

    LaunchedEffect(hasShizukuPermission, isShizukuActive) {
        syncLiveState()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshStatus()
                coroutineScope.launch {
                    syncLiveState()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .then(wallpaperMod)
            .safeDrawingPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        val notes = whatsNew
        if (notes != null) {
            AlertDialog(
                onDismissRequest = {
                    PreferencesHelper.setLastSeenWhatsNewVersion(context, UpdateChecker.CURRENT_VERSION)
                    whatsNew = null
                },
                title = { Text("🎉 What's new in v${UpdateChecker.CURRENT_VERSION}") },
                text = {
                    androidx.compose.foundation.rememberScrollState().let { scroll ->
                        Column(modifier = Modifier.verticalScroll(scroll)) {
                            Text(notes, color = c.muted, fontSize = 13.sp, lineHeight = 18.sp)
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        PreferencesHelper.setLastSeenWhatsNewVersion(context, UpdateChecker.CURRENT_VERSION)
                        whatsNew = null
                    }) { Text("Got it") }
                }
            )
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // Top Bar: CleanBar + 3-Dot Settings Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "CleanBar",
                    color = c.text,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.4).sp
                )

                val dotsInteraction = remember { MutableInteractionSource() }
                val isDotsPressed by dotsInteraction.collectIsPressedAsState()
                val dotsScale by animateFloatAsState(
                    targetValue = if (isDotsPressed) 0.88f else 1f,
                    animationSpec = tween(durationMillis = 150),
                    label = "dotsScale"
                )

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .scale(dotsScale)
                        .clip(CircleShape)
                        .background(cardBg)
                        .border(1.dp, c.line, CircleShape)
                        .clickable(
                            interactionSource = dotsInteraction,
                            indication = null
                        ) {
                            performButtonFeedback(context, haptic)
                            onNavigateToAbout()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Settings",
                        tint = c.text,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Center Stack of 3 Clean Category Cards
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(bottom = 28.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(13.dp)
                ) {
                    val pendingUpdate = updateInfo
                    if (pendingUpdate != null) {
                        UpdateAvailableCard(
                            version = pendingUpdate.latestVersion,
                            isDownloading = isDownloadingUpdate,
                            progress = updateProgress,
                            downloaded = downloadedApk != null,
                            error = updateError,
                            onPrimary = {
                                performButtonFeedback(context, haptic)
                                val ready = downloadedApk
                                if (ready != null) {
                                    UpdateChecker.installDownloadedApk(context, ready).onFailure { err ->
                                        updateError = err.message ?: "Installer unavailable"
                                    }
                                    return@UpdateAvailableCard
                                }
                                if (isDownloadingUpdate) return@UpdateAvailableCard
                                isDownloadingUpdate = true
                                updateError = null
                                updateProgress = 0f
                                coroutineScope.launch {
                                    val result = UpdateChecker.downloadUpdate(context, pendingUpdate.downloadUrl) { p ->
                                        updateProgress = p
                                    }
                                    isDownloadingUpdate = false
                                    result.onSuccess { file ->
                                        downloadedApk = file
                                    }.onFailure { err ->
                                        updateError = err.message ?: "Unknown error"
                                    }
                                }
                            },
                            onDismiss = {
                                performButtonFeedback(context, haptic)
                                updateInfo = null
                                updateError = null
                                downloadedApk = null
                                isDownloadingUpdate = false
                            }
                        )
                    }

                    HomeCategoryCard(
                        icon = if (isHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        title = "Status Bar",
                        subtitle = scheduleText,
                        activeBadgeText = if (isHidden) "Hidden" else null,
                        activeAccent = c.coral,
                        onClick = {
                            performButtonFeedback(context, haptic)
                            onNavigateToStatusBar()
                        }
                    )

                    HomeCategoryCard(
                        icon = if (batterySpoofed && batteryCharging) {
                            Icons.Default.BatteryChargingFull
                        } else {
                            Icons.Default.BatteryStd
                        },
                        title = "Battery %",
                        subtitle = if (batterySpoofed) {
                            if (batteryCharging) "Charging • ${batteryResetMins}m" else "${batteryResetMins}m"
                        } else {
                            null
                        },
                        activeBadgeText = if (batterySpoofed) "$batteryLevel%" else null,
                        activeAccent = c.accent,
                        onClick = {
                            performButtonFeedback(context, haptic)
                            onNavigateToBattery()
                        }
                    )

                    HomeCategoryCard(
                        icon = Icons.Default.Bolt,
                        title = "Animation",
                        subtitle = null,
                        activeBadgeText = animBadge,
                        activeAccent = c.accent,
                        onClick = {
                            performButtonFeedback(context, haptic)
                            onNavigateToAnimation()
                        }
                    )

                    HomeCategoryCard(
                        icon = Icons.Default.Apps,
                        title = "App Rules",
                        subtitle = if (rulesCount > 0) "$rulesCount rule${if (rulesCount == 1) "" else "s"} active" else null,
                        activeBadgeText = if (rulesCount > 0) rulesCount.toString() else null,
                        activeAccent = c.accent,
                        onClick = {
                            performButtonFeedback(context, haptic)
                            onNavigateToAppRules()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun UpdateAvailableCard(
    version: String,
    isDownloading: Boolean,
    progress: Float,
    downloaded: Boolean,
    error: String?,
    onPrimary: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = AppThemePalette
    val cardBg = themeCardBg()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(cardBg)
            .border(1.dp, c.accent.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            .padding(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Update available",
                        color = c.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "$version is available",
                        color = c.text,
                        fontSize = 12.sp
                    )
                    Text(
                        text = "Current: v${UpdateChecker.CURRENT_VERSION}",
                        color = c.muted,
                        fontSize = 12.sp
                    )
                }
                if (!isDownloading) {
                    Text(
                        text = "Later",
                        color = c.muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onDismiss
                            )
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }

            if (isDownloading || downloaded || error != null) {
                if (error != null) {
                    Text(text = error, color = c.coral, fontSize = 12.sp)
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(c.surface2)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(if (downloaded) 1f else progress.coerceIn(0f, 1f))
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(c.accent)
                        )
                    }
                    Text(
                        text = if (downloaded) "Download complete" else "${(progress * 100).toInt()}%",
                        color = c.muted,
                        fontSize = 11.sp
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.accent)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onPrimary
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = when {
                        downloaded -> "Install update"
                        isDownloading -> "Downloading..."
                        error != null -> "Retry"
                        else -> "Download update"
                    },
                    color = c.onAccent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun HomeCategoryCard(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    activeBadgeText: String?,
    activeAccent: Color,
    onClick: () -> Unit
) {
    val c = AppThemePalette
    val cardBg = themeCardBg()
    val isHighlighted = activeBadgeText != null
    val iconBg = if (isHighlighted) iconTintBg(activeAccent, c.isDark) else c.surface2
    val iconTint = if (isHighlighted) activeAccent else c.muted

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(cardBg)
            .border(1.dp, c.line, RoundedCornerShape(22.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(iconBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column {
                    Text(
                        text = title,
                        color = c.text,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            color = c.muted,
                            fontSize = 12.sp,
                            lineHeight = 15.sp
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (activeBadgeText != null) {
                    CleanBarBadge(text = activeBadgeText, tint = activeAccent)
                }
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = c.muted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
