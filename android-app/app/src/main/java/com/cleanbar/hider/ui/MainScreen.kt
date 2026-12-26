package com.cleanbar.hider.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.cleanbar.hider.service.KeepAliveService
import com.cleanbar.hider.shizuku.ShizukuManager
import com.cleanbar.hider.util.PreferencesHelper
import com.cleanbar.hider.util.UpdateChecker
import com.cleanbar.hider.util.UpdateNotificationHelper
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

enum class MainTab(val label: String, val icon: ImageVector) {
    STATUS_BAR("Status Bar", Icons.Default.Visibility),
    BATTERY("Battery %", Icons.Default.BatteryStd),
    ANIMATION("Animation", Icons.Default.Bolt),
    SETTINGS("Settings", Icons.Default.Settings)
}

@Composable
fun CleanBarMainShell(
    selectedTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    isShizukuActive: Boolean,
    hasShizukuPermission: Boolean,
    themeModeLabel: String,
    activeThemeName: String,
    onRefreshStatus: () -> Unit,
    onRequestPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenAppRules: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenThemes: () -> Unit,
    onOpenDonate: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val c = AppThemePalette
    val meta = AppThemeMeta
    val backdrop = tintedInsetBg()
    val wallpaperMod = if (meta.hasArt) {
        Modifier.themeScreenWallpaper(meta.themeId, backdrop)
    } else {
        Modifier
    }

    var updateDialogState by remember { mutableStateOf<UpdateDialogState>(UpdateDialogState.Hidden) }
    var updateDownloadJob by remember { mutableStateOf<Job?>(null) }
    var whatsNewBullets by remember { mutableStateOf<List<String>?>(null) }
    var seasonalEvent by remember { mutableStateOf(currentSeasonalEvent()) }
    val tabs = MainTab.entries
    val pagerState = rememberPagerState(
        initialPage = selectedTab.ordinal,
        pageCount = { tabs.size }
    )

    LaunchedEffect(pagerState.settledPage) {
        val settledTab = tabs[pagerState.settledPage]
        if (settledTab != selectedTab) {
            onSelectTab(settledTab)
        }
    }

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
        onSuccess = readableOn(c.mint),
        error = c.coral
    )

    fun startUpdateDownload(card: UpdateCardInfo) {
        if (!UpdateNotificationHelper.isDirectApkDownloadUrl(card.downloadUrl)) {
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

    // Single coordinated launch update check (24h in-app dialog + 12h notification check)
    LaunchedEffect(Unit) {
        val now = System.currentTimeMillis()
        val lastDialogCheck = PreferencesHelper.getLastUpdateCheckMs(context)
        val needDialogCheck = UpdateNotificationHelper.shouldCheckForInAppDialog(now, lastDialogCheck)
        val lastNotifCheck = PreferencesHelper.getLastUpdateNotifCheckMs(context)
        val notifsEnabled = PreferencesHelper.isUpdateNotificationsEnabled(context)
        val needNotifCheck = UpdateNotificationHelper.shouldCheckForUpdate(now, lastNotifCheck, notifsEnabled)
        if (!needDialogCheck && !needNotifCheck) return@LaunchedEffect

        val res = UpdateChecker.checkForUpdates(UpdateChecker.CURRENT_VERSION)
        // Only start cooldowns on a successful check; a transient
        // offline/GitHub failure must retry on the next launch.
        res.onSuccess { update ->
            val checkedAt = System.currentTimeMillis()
            if (needDialogCheck) {
                PreferencesHelper.setLastUpdateCheckMs(context, checkedAt)
            }
            if (needNotifCheck || (needDialogCheck && notifsEnabled)) {
                PreferencesHelper.setLastUpdateNotifCheckMs(context, checkedAt)
            }
            if (update.hasUpdate) {
                if (needDialogCheck) {
                    if (notifsEnabled) {
                        PreferencesHelper.setLastNotifiedUpdateVersion(context, update.latestVersion)
                    }
                    updateDialogState = UpdateDialogState.Available(
                        UpdateCardInfo(
                            latestVersion = update.latestVersion,
                            downloadUrl = update.downloadUrl,
                            releaseNotes = update.releaseNotes,
                            htmlUrl = "https://github.com/sachinmandawi/CleanBar/releases/latest"
                        )
                    )
                } else if (needNotifCheck) {
                    UpdateNotificationHelper.notifyIfNeeded(context, update)
                }
            }
        }
    }

    // What's new dialog on first launch after update
    LaunchedEffect(Unit) {
        val current = UpdateChecker.CURRENT_VERSION
        val seen = PreferencesHelper.getLastSeenWhatsNewVersion(context)
        if (seen == current) return@LaunchedEffect

        // Mark seen on a successful fetch (even with zero bullets, e.g.
        // plain-paragraph notes) so we don't refetch every launch; retry
        // on the next launch only when the fetch itself failed.
        UpdateChecker.getReleaseNotes(current).onSuccess { rawNotes ->
            val bullets = extractReleaseBullets(rawNotes.trim())
            PreferencesHelper.setLastSeenWhatsNewVersion(context, current)
            if (bullets.isNotEmpty()) {
                whatsNewBullets = bullets
            }
        }
    }

    fun ensureBackgroundService() {
        if (ShizukuManager.hasPermission() &&
            (PreferencesHelper.shouldKeepAlive(context) ||
                PreferencesHelper.getPendingTargetHidden(context) != null)
        ) {
            KeepAliveService.ensureStarted(
                context,
                syncAppRules = PreferencesHelper.isAppRulesActive(context)
            )
        }
    }

    LaunchedEffect(hasShizukuPermission, isShizukuActive) {
        ensureBackgroundService()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                seasonalEvent = currentSeasonalEvent()
                onRefreshStatus()
                ensureBackgroundService()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = pagerState.currentPage != MainTab.STATUS_BAR.ordinal) {
        doVibrate(context)
        coroutineScope.launch {
            pagerState.animateScrollToPage(MainTab.STATUS_BAR.ordinal)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backdrop)
            .then(wallpaperMod)
    ) {
        val bullets = whatsNewBullets
        if (bullets != null && updateDialogState == UpdateDialogState.Hidden) {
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
            // Fixed CleanBar wordmark header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box {
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(color = c.text)) { append("Clean") }
                                withStyle(SpanStyle(color = c.accent)) { append("Bar") }
                            },
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.45).sp
                        )
                        when (seasonalEvent) {
                            SeasonalEvent.CHRISTMAS -> SantaHatOverlay(
                                modifier = Modifier.offset(x = (-7).dp, y = (-8).dp)
                            )
                            SeasonalEvent.NEW_YEAR -> NewYearSparkleOverlay(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 12.dp, y = (-4).dp)
                            )
                            SeasonalEvent.REPUBLIC_DAY, SeasonalEvent.NONE -> Unit
                        }
                    }
                    if (seasonalEvent == SeasonalEvent.REPUBLIC_DAY) {
                        WavingFlagOverlay()
                    }
                }
                if (seasonalEvent != SeasonalEvent.NONE) {
                    SeasonalHeaderPill(event = seasonalEvent, isDark = c.isDark)
                }
            }

            // Swipeable tab content synced with bottom navigation
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 3,
                key = { tabs[it].name },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) { page ->
                when (tabs[page]) {
                    MainTab.STATUS_BAR -> StatusBarScreen(
                        isShizukuActive = isShizukuActive,
                        hasShizukuPermission = hasShizukuPermission,
                        onRequestPermission = onRequestPermission,
                        onRefreshStatus = onRefreshStatus,
                        onRequestNotificationPermission = onRequestNotificationPermission,
                        onOpenAppRules = onOpenAppRules,
                        embedded = true
                    )
                    MainTab.BATTERY -> BatteryScreen(
                        isShizukuActive = isShizukuActive,
                        hasShizukuPermission = hasShizukuPermission,
                        onRequestPermission = onRequestPermission,
                        onRefreshStatus = onRefreshStatus,
                        embedded = true
                    )
                    MainTab.ANIMATION -> AnimationScreen(
                        isShizukuActive = isShizukuActive,
                        hasShizukuPermission = hasShizukuPermission,
                        onRequestPermission = onRequestPermission,
                        onRefreshStatus = onRefreshStatus,
                        embedded = true
                    )
                    MainTab.SETTINGS -> AboutScreen(
                        onBack = {
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(MainTab.STATUS_BAR.ordinal)
                            }
                        },
                        onOpenPermissions = onOpenPermissions,
                        onOpenBackup = onOpenBackup,
                        onOpenThemes = onOpenThemes,
                        onOpenDonate = onOpenDonate,
                        themeModeLabel = themeModeLabel,
                        activeThemeName = activeThemeName,
                        isShizukuActive = isShizukuActive,
                        hasShizukuPermission = hasShizukuPermission,
                        onRequestShizukuPermission = onRequestPermission,
                        onRefreshShizukuStatus = onRefreshStatus,
                        onRequestNotificationPermission = onRequestNotificationPermission,
                        embedded = true
                    )
                }
            }

            // AdMob anchored adaptive banner separated clearly from navigation controls
            HorizontalDivider(thickness = 0.5.dp, color = c.line.copy(alpha = 0.6f))
            Spacer(modifier = Modifier.height(6.dp))
            com.cleanbar.hider.ads.AdsManager.BannerAd()
            Spacer(modifier = Modifier.height(6.dp))

            // Compact 4-tab bottom navigation bar
            CleanBarBottomNav(
                selectedTab = tabs[pagerState.currentPage],
                onSelectTab = { tab ->
                    if (pagerState.currentPage != tab.ordinal) {
                        performButtonFeedback(context, haptic)
                        coroutineScope.launch {
                            pagerState.scrollToPage(tab.ordinal)
                        }
                    }
                }
            )
        }

        if (seasonalEvent != SeasonalEvent.NONE) {
            SeasonalParticlesOverlay(
                event = seasonalEvent,
                isDark = c.isDark,
                accentColor = c.accent
            )
        }
    }
}

@Composable
private fun CleanBarBottomNav(
    selectedTab: MainTab,
    onSelectTab: (MainTab) -> Unit
) {
    val c = AppThemePalette
    val barBg = if (AppThemeMeta.hasArt) c.surface.copy(alpha = 0.94f) else c.surface
    val pillBg = c.accent.copy(alpha = if (c.isDark) 0.16f else 0.11f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(barBg)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(color = c.lineSoft, thickness = 0.8.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MainTab.entries.forEach { tab ->
                val selected = (tab == selectedTab)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelectTab(tab) }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(48.dp)
                            .height(28.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (selected) pillBg else androidx.compose.ui.graphics.Color.Transparent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = if (selected) c.accent else c.muted,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = tab.label,
                        color = if (selected) c.text else c.muted,
                        fontSize = 10.5.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
