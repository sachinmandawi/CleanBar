package com.cleanbar.hider.ui

import android.app.AlarmManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.TileService
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.cleanbar.hider.R
import com.cleanbar.hider.service.KeepAliveService
import com.cleanbar.hider.service.StatusBarTileService
import com.cleanbar.hider.shizuku.ImmersiveController
import com.cleanbar.hider.shizuku.ShizukuManager
import com.cleanbar.hider.shizuku.SystemTweaksController
import com.cleanbar.hider.util.AppLogger
import com.cleanbar.hider.util.PreferencesHelper
import com.cleanbar.hider.util.ScheduleHelper
import com.cleanbar.hider.util.UpdateChecker
import com.sachinmandawi.donate.DonatePalette
import com.sachinmandawi.themes.AppThemePalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val GITHUB_REPO_URL = "https://github.com/sachinmandawi/CleanBar"
private const val GITHUB_ISSUES_URL = "https://github.com/sachinmandawi/CleanBar/issues"

@Composable
fun AboutScreen(
    onBack: () -> Unit,
    onOpenThemes: () -> Unit = {},
    onOpenDonate: () -> Unit = {},
    themeModeLabel: String = "Light",
    activeThemeName: String = "Sakura",
    isShizukuActive: Boolean = false,
    hasShizukuPermission: Boolean = false,
    onRequestShizukuPermission: () -> Unit = {},
    onRefreshShizukuStatus: () -> Unit = {}
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()
    val c = AppThemePalette

    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateResult by remember { mutableStateOf<UpdateChecker.UpdateResult?>(null) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }
    var updateProgress by remember { mutableStateOf(0f) }
    var downloadedApk by remember { mutableStateOf<java.io.File?>(null) }
    var updateError by remember { mutableStateOf<String?>(null) }

    fun currentCanExactAlarm(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        return am?.canScheduleExactAlarms() ?: false
    }

    var isBatteryOptimized by remember {
        mutableStateOf(
            runCatching {
                val pm = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
                pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
            }.getOrDefault(false)
        )
    }
    var canExactAlarm by remember { mutableStateOf(currentCanExactAlarm()) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val pm = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
                isBatteryOptimized = pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
                canExactAlarm = currentCanExactAlarm()
                onRefreshShizukuStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showRestoreConfirmDialog by remember { mutableStateOf(false) }
    var showLogsDialog by remember { mutableStateOf(false) }
    var logsReportText by remember { mutableStateOf("") }
    var isLoadingLogs by remember { mutableStateOf(false) }

    var bottomToastMessage by remember { mutableStateOf<String?>(null) }

    fun triggerBottomToast(message: String) {
        bottomToastMessage = message
        coroutineScope.launch {
            delay(2500)
            if (bottomToastMessage == message) bottomToastMessage = null
        }
    }

    // Settings export / import (feature: backup). Export writes JSON via SAF,
    // import reads it back and re-syncs the live status bar state.
    val exportSettingsLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(PreferencesHelper.exportSettingsJson(context).toByteArray())
                } ?: error("Could not open file")
            }.onSuccess {
                triggerBottomToast("Settings exported")
            }.onFailure { err ->
                triggerBottomToast("Export failed: ${err.message ?: "Unknown error"}")
            }
        }
    }

    val importSettingsLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    input.bufferedReader().readText()
                } ?: error("Could not open file")
            }.mapCatching { json ->
                PreferencesHelper.importSettingsJson(context, json).getOrThrow()
            }.onSuccess {
                coroutineScope.launch {
                    runCatching {
                        // Reconcile schedule alarms with imported settings.
                        if (PreferencesHelper.isScheduleEnabled(context)) {
                            ScheduleHelper.scheduleDaily(context)
                        } else {
                            ScheduleHelper.cancelDaily(context)
                        }

                        val needsService = PreferencesHelper.isPersistentModeEnabled(context) ||
                            PreferencesHelper.isTargetHidden(context) ||
                            PreferencesHelper.hasAnyAppRules(context)
                        if (needsService) {
                            KeepAliveService.start(context, skipInitialReapply = true)
                        } else {
                            KeepAliveService.stop(context, markVisible = false)
                        }

                        if (PreferencesHelper.isTargetHidden(context)) {
                            ImmersiveController.applyQuietHide(context, refreshPolicy = true)
                        } else {
                            ImmersiveController.resetToDefault(context)
                        }
                    }
                }
                triggerBottomToast("Settings imported")
            }.onFailure { err ->
                triggerBottomToast("Import failed: ${err.message ?: "Invalid file"}")
            }
        }
    }

    LaunchedEffect(showLogsDialog) {
        if (showLogsDialog) {
            isLoadingLogs = true
            logsReportText = AppLogger.getFormattedDiagnosticReport(context)
            isLoadingLogs = false
        }
    }

    if (showUpdateDialog && updateResult != null) {
        Dialog(onDismissRequest = { showUpdateDialog = false }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(c.surface)
                    .border(1.dp, c.line, RoundedCornerShape(24.dp))
                    .padding(24.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(iconTintBg(c.accent, c.isDark))
                            .border(1.dp, c.accent.copy(alpha = 0.45f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.SystemUpdate,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "Update available",
                        color = c.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "${updateResult?.latestVersion ?: ""} is available",
                        color = c.text,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Current: v${UpdateChecker.CURRENT_VERSION}",
                        color = c.muted,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )

                    if (isDownloadingUpdate || downloadedApk != null || updateError != null) {
                        Spacer(modifier = Modifier.height(14.dp))

                        when {
                            updateError != null -> Text(
                                text = "Download failed: $updateError",
                                color = c.coral,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )
                            downloadedApk != null -> Text(
                                text = "Download complete. Tap Install to finish.",
                                color = c.mint,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                            else -> {
                                LinearProgressIndicator(
                                    progress = { updateProgress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = c.accent,
                                    trackColor = c.surface2
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "${(updateProgress * 100).toInt()}%",
                                    color = c.muted,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (!isDownloadingUpdate) {
                            Button(
                                onClick = { showUpdateDialog = false },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = c.surface2,
                                    contentColor = c.muted
                                ),
                                border = BorderStroke(1.dp, c.line),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Later", fontSize = 13.sp)
                            }
                        }

                        Button(
                            onClick = {
                                doVibrate(context)
                                val ready = downloadedApk
                                if (ready != null) {
                                    UpdateChecker.installDownloadedApk(context, ready).onFailure { err ->
                                        updateError = err.message ?: "Installer unavailable"
                                    }
                                    return@Button
                                }
                                if (isDownloadingUpdate) return@Button
                                val url = updateResult?.downloadUrl ?: return@Button
                                isDownloadingUpdate = true
                                updateError = null
                                updateProgress = 0f
                                coroutineScope.launch {
                                    val result = UpdateChecker.downloadUpdate(context, url) { progress ->
                                        updateProgress = progress
                                    }
                                    isDownloadingUpdate = false
                                    result.onSuccess { file ->
                                        downloadedApk = file
                                    }.onFailure { err ->
                                        updateError = err.message ?: "Unknown error"
                                    }
                                }
                            },
                            enabled = !isDownloadingUpdate || downloadedApk != null,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.accent,
                                contentColor = c.onAccent
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1.2f)
                        ) {
                            Text(
                                text = when {
                                    downloadedApk != null -> "Install"
                                    isDownloadingUpdate -> "Downloading…"
                                    updateError != null -> "Retry"
                                    else -> "Download"
                                },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (updateError != null || downloadedApk == null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Browser fallback",
                            color = c.muted,
                            fontSize = 11.sp,
                            modifier = Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                showUpdateDialog = false
                                openExternalUrl(context, updateResult?.downloadUrl ?: GITHUB_REPO_URL)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showRestoreConfirmDialog) {
        Dialog(onDismissRequest = { showRestoreConfirmDialog = false }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(c.surface)
                    .border(1.dp, c.line, RoundedCornerShape(24.dp))
                    .padding(24.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(iconTintBg(c.coral, c.isDark))
                            .border(1.dp, c.coral.copy(alpha = 0.45f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Restore,
                            contentDescription = null,
                            tint = c.coral,
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "Restore All Defaults?",
                        color = c.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Resets Status Bar, icon groups, per-app rules, Battery Spoof, Animation Scales, and schedules back to defaults.",
                        color = c.muted,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 16.sp
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { showRestoreConfirmDialog = false },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.surface2,
                                contentColor = c.muted
                            ),
                            border = BorderStroke(1.dp, c.line),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Cancel", fontSize = 13.sp)
                        }

                        Button(
                            onClick = {
                                showRestoreConfirmDialog = false
                                doVibrate(context)
                                coroutineScope.launch {
                                    try {
                                        val barRes = ImmersiveController.resetToDefault(context)
                                        val batRes = SystemTweaksController.resetBattery(context)
                                        val animRes = SystemTweaksController.resetAnimationScales(context)

                                        // Clear all app settings (including app rules / icon groups / schedule).
                                        PreferencesHelper.resetAllSettings(context)
                                        ScheduleHelper.cancelDaily(context)
                                        ScheduleHelper.cancelBatteryResetTimer(context)
                                        KeepAliveService.stop(context, markVisible = true)

                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                                            try {
                                                TileService.requestListeningState(
                                                    context,
                                                    ComponentName(context, StatusBarTileService::class.java)
                                                )
                                            } catch (_: Throwable) {
                                            }
                                        }

                                        if (barRes.isSuccess && batRes.isSuccess && animRes.isSuccess) {
                                            triggerBottomToast("All defaults restored")
                                        } else {
                                            val err = barRes.exceptionOrNull()?.message
                                                ?: batRes.exceptionOrNull()?.message
                                                ?: animRes.exceptionOrNull()?.message
                                                ?: "Check Shizuku permission"
                                            triggerBottomToast(err)
                                        }
                                    } catch (_: Throwable) {
                                        triggerBottomToast("Failed to restore default")
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.coral,
                                contentColor = if (c.isDark) Color(0xFF191919) else Color.White
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1.2f)
                        ) {
                            Text("Restore", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showLogsDialog) {
        Dialog(onDismissRequest = { showLogsDialog = false }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.85f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(c.surface)
                    .border(1.dp, c.line, RoundedCornerShape(24.dp))
                    .padding(20.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(iconTintBg(c.accent, c.isDark)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.BugReport,
                                    contentDescription = null,
                                    tint = c.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Diagnostic Logs",
                                color = c.text,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        IconButton(
                            onClick = { showLogsDialog = false },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = c.muted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    if (isLoadingLogs) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = c.accent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.bg)
                                .border(1.dp, c.lineSoft, RoundedCornerShape(12.dp))
                                .padding(12.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = logsReportText.ifEmpty { "No diagnostic logs available yet." },
                                color = c.text,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                lineHeight = 16.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                doVibrate(context)
                                AppLogger.clearLogs()
                                coroutineScope.launch {
                                    logsReportText = AppLogger.getFormattedDiagnosticReport(context)
                                }
                                triggerBottomToast("Event logs cleared")
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = c.coral),
                            border = BorderStroke(1.dp, c.coral.copy(alpha = 0.35f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = null,
                                tint = c.coral,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Clear",
                                fontSize = 12.sp,
                                color = c.coral,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }

                        Button(
                            onClick = {
                                doVibrate(context)
                                clipboardManager.setText(AnnotatedString(logsReportText))
                                triggerBottomToast("Diagnostic logs copied")
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.accent,
                                contentColor = c.onAccent
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Copy",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                doVibrate(context)
                                try {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "CleanBar Diagnostic Report")
                                        putExtra(Intent.EXTRA_TEXT, logsReportText)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Diagnostic Logs"))
                                } catch (_: Throwable) {
                                    triggerBottomToast("Could not open share menu")
                                }
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = c.text),
                            border = BorderStroke(1.dp, c.line),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Share",
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }

    CleanBarSubpageScaffold(
        title = "Settings",
        onBack = onBack,
        toastMessage = bottomToastMessage,
        onSystemBack = {
            if (showUpdateDialog) {
                showUpdateDialog = false
            } else if (showRestoreConfirmDialog) {
                showRestoreConfirmDialog = false
            } else if (showLogsDialog) {
                showLogsDialog = false
            } else {
                doVibrate(context)
                onBack()
            }
        }
    ) {
        // APPEARANCE
        CleanBarSectionTitle(title = "Appearance")
        CleanBarGroupCard {
            CleanBarActionRow(
                icon = Icons.Default.Palette,
                iconBg = iconTintBg(c.accent, c.isDark),
                iconTint = c.accent,
                title = "Themes",
                badgeText = "$themeModeLabel • $activeThemeName",
                badgeTint = c.accent,
                showChevron = true,
                onClick = {
                    doVibrate(context)
                    onOpenThemes()
                }
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // SYSTEM
        CleanBarSectionTitle(title = "System")
        CleanBarGroupCard {
            val shizukuColor = when {
                hasShizukuPermission -> c.mint
                isShizukuActive -> c.accent
                else -> c.amber
            }
            val shizukuBadge = when {
                hasShizukuPermission -> "Active"
                isShizukuActive -> "Allow"
                else -> "Stopped"
            }
            CleanBarActionRow(
                icon = Icons.Default.Terminal,
                iconBg = iconTintBg(shizukuColor, c.isDark),
                iconTint = shizukuColor,
                title = "Shizuku Permission",
                badgeText = shizukuBadge,
                badgeTint = shizukuColor,
                onClick = {
                    doVibrate(context)
                    if (!isShizukuActive) {
                        if (ShizukuManager.isShizukuInstalled(context)) {
                            triggerBottomToast("Please start Shizuku service. Opening Shizuku...")
                            ShizukuManager.openShizuku(context)
                        } else {
                            triggerBottomToast("Shizuku app not found. Opening Play Store...")
                            ShizukuManager.openShizukuPlayStore(context)
                        }
                    } else if (!hasShizukuPermission) {
                        onRequestShizukuPermission()
                        triggerBottomToast("Please allow Shizuku popup permission")
                    } else {
                        ShizukuManager.openShizuku(context)
                        triggerBottomToast("To revoke, toggle CleanBar off in Shizuku")
                    }
                }
            )

            CleanBarGroupDivider()

            val batteryColor = if (isBatteryOptimized) c.mint else c.amber
            CleanBarActionRow(
                icon = Icons.Default.Bolt,
                iconBg = iconTintBg(batteryColor, c.isDark),
                iconTint = batteryColor,
                title = "Battery Optimization",
                badgeText = if (isBatteryOptimized) "Allowed" else "Allow",
                badgeTint = batteryColor,
                onClick = {
                    doVibrate(context)
                    try {
                        val pm = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
                        if (pm != null && pm.isIgnoringBatteryOptimizations(context.packageName)) {
                            triggerBottomToast("Battery optimization already unrestricted")
                        } else {
                            try {
                                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            } catch (_: Exception) {
                                val fallbackIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(fallbackIntent)
                            }
                        }
                    } catch (_: Exception) {
                        triggerBottomToast("Could not open battery settings")
                    }
                }
            )

            CleanBarGroupDivider()

            val exactAlarmColor = if (canExactAlarm) c.mint else c.amber
            CleanBarActionRow(
                icon = Icons.Default.Timer,
                iconBg = iconTintBg(exactAlarmColor, c.isDark),
                iconTint = exactAlarmColor,
                title = "Exact Alarms",
                badgeText = if (canExactAlarm) "Allowed" else "Allow",
                badgeTint = exactAlarmColor,
                onClick = {
                    doVibrate(context)
                    if (currentCanExactAlarm()) {
                        triggerBottomToast("Exact alarms already allowed")
                    } else {
                        try {
                            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                data = Uri.parse("package:${context.packageName}")
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        } catch (_: Exception) {
                            try {
                                val fallbackIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(fallbackIntent)
                            } catch (_: Exception) {
                                triggerBottomToast("Could not open alarm settings")
                            }
                        }
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // MAINTENANCE
        CleanBarSectionTitle(title = "Maintenance")
        CleanBarGroupCard {
            CleanBarActionRow(
                icon = Icons.Default.BugReport,
                iconBg = iconTintBg(c.accent, c.isDark),
                iconTint = c.accent,
                title = "Diagnostic Logs",
                showChevron = true,
                onClick = {
                    doVibrate(context)
                    showLogsDialog = true
                }
            )

            CleanBarGroupDivider()

            CleanBarActionRow(
                icon = Icons.Default.Restore,
                iconBg = iconTintBg(c.coral, c.isDark),
                iconTint = c.coral,
                title = "Restore All Defaults",
                badgeText = "Reset",
                badgeTint = c.coral,
                onClick = {
                    doVibrate(context)
                    showRestoreConfirmDialog = true
                }
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // BACKUP
        CleanBarSectionTitle(title = "Backup")
        CleanBarGroupCard {
            CleanBarActionRow(
                icon = Icons.Default.Share,
                iconBg = iconTintBg(c.mint, c.isDark),
                iconTint = c.mint,
                title = "Export Settings",
                badgeText = "JSON",
                badgeTint = c.muted,
                onClick = {
                    doVibrate(context)
                    runCatching {
                        exportSettingsLauncher.launch("cleanbar-settings.json")
                    }.onFailure {
                        triggerBottomToast("No file picker available")
                    }
                }
            )

            CleanBarGroupDivider()

            CleanBarActionRow(
                icon = Icons.Default.Restore,
                iconBg = iconTintBg(c.amber, c.isDark),
                iconTint = c.amber,
                title = "Import Settings",
                showChevron = true,
                onClick = {
                    doVibrate(context)
                    runCatching {
                        importSettingsLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    }.onFailure {
                        triggerBottomToast("No file picker available")
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // SUPPORT (from sachinmandawi/bmc-donate-compose)
        CleanBarSectionTitle(title = "Support")
        CleanBarGroupCard {
            CleanBarActionRow(
                drawableId = R.drawable.ic_buymeacoffee,
                useRawDrawable = true,
                iconBg = DonatePalette.BmcYellow,
                title = "Donate",
                showChevron = true,
                onClick = {
                    doVibrate(context)
                    onOpenDonate()
                }
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // ABOUT
        CleanBarSectionTitle(title = "About")
        CleanBarGroupCard {
            CleanBarActionRow(
                icon = Icons.Default.SystemUpdate,
                iconBg = iconTintBg(c.accent, c.isDark),
                iconTint = c.accent,
                title = "Check for Updates",
                trailingContent = {
                    if (isCheckingUpdate) {
                        CircularProgressIndicator(
                            color = c.accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        CleanBarBadge(
                            text = "v${UpdateChecker.CURRENT_VERSION}",
                            tint = c.muted
                        )
                    }
                },
                onClick = {
                    doVibrate(context)
                    if (isCheckingUpdate) return@CleanBarActionRow
                    isCheckingUpdate = true
                    coroutineScope.launch {
                        val res = UpdateChecker.checkForUpdates(UpdateChecker.CURRENT_VERSION)
                        isCheckingUpdate = false
                        res.onSuccess { update ->
                            if (update.hasUpdate) {
                                updateResult = update
                                showUpdateDialog = true
                            } else {
                                triggerBottomToast("CleanBar is up to date")
                            }
                        }.onFailure { err ->
                            triggerBottomToast("Update check failed: ${err.message ?: "Check internet"}")
                        }
                    }
                }
            )

            CleanBarGroupDivider()

            CleanBarActionRow(
                icon = Icons.Default.Share,
                iconBg = iconTintBg(c.violet, c.isDark),
                iconTint = c.violet,
                title = "Share App",
                showChevron = true,
                onClick = {
                    doVibrate(context)
                    shareCleanBarUrl(context, GITHUB_REPO_URL)
                }
            )

            CleanBarGroupDivider()

            CleanBarActionRow(
                icon = Icons.Default.Code,
                iconBg = iconTintBg(c.mint, c.isDark),
                iconTint = c.mint,
                title = "GitHub",
                trailingContent = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        tint = c.muted,
                        modifier = Modifier.size(16.dp)
                    )
                },
                onClick = {
                    doVibrate(context)
                    openExternalUrl(context, GITHUB_REPO_URL)
                }
            )

            CleanBarGroupDivider()

            CleanBarActionRow(
                icon = Icons.Default.BugReport,
                iconBg = iconTintBg(c.amber, c.isDark),
                iconTint = c.amber,
                title = "Report Bug",
                trailingContent = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        tint = c.muted,
                        modifier = Modifier.size(16.dp)
                    )
                },
                onClick = {
                    doVibrate(context)
                    openExternalUrl(context, GITHUB_ISSUES_URL)
                }
            )
        }
    }
}
