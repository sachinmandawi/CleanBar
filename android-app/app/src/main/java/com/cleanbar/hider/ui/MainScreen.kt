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
import com.cleanbar.hider.util.AppRulesGlobalMode
import com.cleanbar.hider.util.PreferencesHelper
import com.cleanbar.hider.util.ScheduleLogic
import com.cleanbar.hider.util.UpdateChecker
import com.sachinmandawi.themes.AppThemeMeta
import com.sachinmandawi.themes.AppThemePalette
import com.sachinmandawi.themes.themeScreenWallpaper
import com.sachinmandawi.updater.UpdateAvailableDialog
import com.sachinmandawi.updater.UpdateCardInfo
import com.sachinmandawi.updater.UpdateDialogColors
import com.sachinmandawi.updater.UpdateDialogState
import com.sachinmandawi.updater.UpdateDownloadDialog
import com.sachinmandawi.updater.WhatsNewDialog
import com.sachinmandawi.updater.extractReleaseBullets
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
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

    var rulesCount by remember { mutableIntStateOf(PreferencesHelper.getSelectedAppPackages(context).size) }
    var rulesEnabled by remember { mutableStateOf(PreferencesHelper.isAppRulesEnabled(context)) }
    var rulesMode by remember { mutableStateOf(PreferencesHelper.getAppRulesGlobalMode(context)) }

    var updateDialogState by remember { mutableStateOf<UpdateDialogState>(UpdateDialogState.Hidden) }
    var updateDownloadJob by remember { mutableStateOf<Job?>(null) }

    var whatsNewBullets by remember { mutableStateOf<List<String>?>(null) }

    val updateColors = UpdateDialogColors(
        isDark = c.isDark,
        background = c.bg,
        surface = c.surface,
        surfaceVariant = c.surface2,
        border = c.line,
        text = c.text,
        muted = c.muted,
        accent = c.accent,
        onAccent = c.onAccent,
        success = c.mint,
        error = c.coral
    )

    fun startUpdateDownload(card: UpdateCardInfo) {
        if (!card.downloadUrl.endsWith(".apk", ignoreCase = true)) {
            openExternalUrl(context, card.htmlUrl.ifBlank { card.downloadUrl })
            updateDialogState = UpdateDialogState.Hidden
            return
        }
        updateDownloadJob?.cancel()
        updateDialogState = UpdateDialogState.Downloading(card)
        updateDownloadJob = coroutineScope.launch {
            val result = UpdateChecker.downloadUpdateWithProgress(context, card.downloadUrl) { done, total ->
                updateDialogState = UpdateDialogState.Downloading(card, done, total)
            }
            result.onSuccess { file ->
                updateDialogState = UpdateDialogState.Ready(card, file)
            }.onFailure { err ->
                if (err !is CancellationException) {
                    updateDialogState = UpdateDialogState.Failed(
                        update = card,
                        message = err.message ?: "Connection dropped. Check internet and retry."
                    )
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        val now = System.currentTimeMillis()
        val last = PreferencesHelper.getLastUpdateCheckMs(context)
        if (now - last < 24L * 60L * 60L * 1000L) return@LaunchedEffect
        val res = UpdateChecker.checkForUpdates(UpdateChecker.CURRENT_VERSION)
        PreferencesHelper.setLastUpdateCheckMs(context, System.currentTimeMillis())
        res.onSuccess { update ->
            if (update.hasUpdate) {
                updateDialogState = UpdateDialogState.Available(
                    UpdateCardInfo(
                        latestVersion = update.latestVersion,
                        downloadUrl = update.downloadUrl,
                        releaseNotes = update.releaseNotes,
                        htmlUrl = "https://github.com/sachinmandawi/CleanBar/releases/latest"
                    )
                )
            }
        }
    }

    // What's new after install (first open on a new version)
    LaunchedEffect(Unit) {
        val current = UpdateChecker.CURRENT_VERSION
        val seen = PreferencesHelper.getLastSeenWhatsNewVersion(context)
        if (seen == current) return@LaunchedEffect

        val rawNotes = UpdateChecker.getReleaseNotes(current).getOrNull()?.trim().orEmpty()
        val bullets = extractReleaseBullets(rawNotes)
        // Mark seen even if fetch fails/empty so we don't retry every launch.
        PreferencesHelper.setLastSeenWhatsNewVersion(context, current)
        if (bullets.isNotEmpty()) {
            whatsNewBullets = bullets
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

        val rulesNow = PreferencesHelper.getSelectedAppPackages(context).size
        val rulesEnabledNow = PreferencesHelper.isAppRulesEnabled(context)
        val rulesModeNow = PreferencesHelper.getAppRulesGlobalMode(context)
        if (rulesCount != rulesNow) rulesCount = rulesNow
        if (rulesEnabled != rulesEnabledNow) rulesEnabled = rulesEnabledNow
        if (rulesMode != rulesModeNow) rulesMode = rulesModeNow

        if (ShizukuManager.hasPermission() && PreferencesHelper.shouldKeepAlive(context)) {
            KeepAliveService.start(
                context,
                skipInitialReapply = true,
                syncAppRules = PreferencesHelper.isAppRulesActive(context)
            )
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
        val bullets = whatsNewBullets
        if (bullets != null) {
            WhatsNewDialog(
                version = UpdateChecker.CURRENT_VERSION,
                notes = bullets,
                colors = updateColors,
                onDismiss = {
                    PreferencesHelper.setLastSeenWhatsNewVersion(context, UpdateChecker.CURRENT_VERSION)
                    whatsNewBullets = null
                }
            )
        }

        when (val st = updateDialogState) {
            is UpdateDialogState.Available -> UpdateAvailableDialog(
                currentVersion = UpdateChecker.CURRENT_VERSION,
                update = st.update,
                appName = "CleanBar",
                colors = updateColors,
                onDismiss = { updateDialogState = UpdateDialogState.Hidden },
                onDownload = {
                    performButtonFeedback(context, haptic)
                    startUpdateDownload(st.update)
                }
            )
            is UpdateDialogState.Downloading,
            is UpdateDialogState.Ready,
            is UpdateDialogState.Failed -> UpdateDownloadDialog(
                currentVersion = UpdateChecker.CURRENT_VERSION,
                state = st,
                appName = "CleanBar",
                colors = updateColors,
                onCancel = {
                    updateDownloadJob?.cancel()
                    updateDialogState = UpdateDialogState.Hidden
                },
                onInstall = { apk ->
                    performButtonFeedback(context, haptic)
                    UpdateChecker.installDownloadedApk(context, apk).onFailure { err ->
                        val card = (st as? UpdateDialogState.Ready)?.update ?: return@onFailure
                        updateDialogState = UpdateDialogState.Failed(
                            update = card,
                            message = err.message ?: "Installer unavailable"
                        )
                    }
                },
                onRetry = {
                    val card = (st as? UpdateDialogState.Failed)?.update ?: return@UpdateDownloadDialog
                    startUpdateDownload(card)
                },
                onOpenBrowser = { url ->
                    updateDialogState = UpdateDialogState.Hidden
                    openExternalUrl(context, url)
                },
                onDismiss = { updateDialogState = UpdateDialogState.Hidden }
            )
            UpdateDialogState.Hidden -> Unit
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
                        subtitle = when {
                            rulesCount == 0 -> null
                            !rulesEnabled -> "$rulesCount saved"
                            rulesMode == AppRulesGlobalMode.ALL_EXCEPT -> "All except $rulesCount"
                            else -> "Selected only"
                        },
                        activeBadgeText = when {
                            rulesCount == 0 -> null
                            !rulesEnabled -> "Paused"
                            else -> rulesCount.toString()
                        },
                        activeAccent = if (rulesEnabled) c.accent else c.muted,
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
