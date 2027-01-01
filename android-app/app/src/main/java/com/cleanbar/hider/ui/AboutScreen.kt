package com.cleanbar.hider.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cleanbar.hider.R
import com.cleanbar.hider.service.KeepAliveService
import com.cleanbar.hider.service.StatusBarTileService
import com.cleanbar.hider.shizuku.ImmersiveController
import com.cleanbar.hider.shizuku.SystemTweaksController
import com.cleanbar.hider.util.AppLogger
import com.cleanbar.hider.util.PreferencesHelper
import com.cleanbar.hider.util.ScheduleHelper
import com.cleanbar.hider.util.UpdateChecker
import com.cleanbar.hider.util.UpdateNotificationHelper
import com.cleanbar.hider.ads.findActivity
import com.sachinmandawi.themes.AppThemePalette
import com.sachinmandawi.updater.UpdateAvailableDialog
import com.sachinmandawi.updater.UpdateCardInfo
import com.sachinmandawi.updater.UpdateDialogColors
import com.sachinmandawi.updater.UpdateDialogState
import com.sachinmandawi.updater.UpdateDownloadDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val GITHUB_REPO_URL = "https://github.com/sachinmandawi/CleanBar"
private const val GITHUB_ISSUES_URL = "https://github.com/sachinmandawi/CleanBar/issues"
private const val PRIVACY_POLICY_URL = "https://sachinmandawi.github.io/cleanbar-privacy/"
private const val NETCORDON_REPO_URL = "https://github.com/sachinmandawi/NetCordon"
private const val NOTISPOOL_REPO_URL = "https://github.com/sachinmandawi/Notispool"
private const val CALLFREEZE_REPO_URL = "https://github.com/sachinmandawi/CallFreeze"

@Composable
fun AboutScreen(
    onBack: () -> Unit,
    onOpenPermissions: () -> Unit = {},
    onOpenThemes: () -> Unit = {},
    hasShizukuPermission: Boolean = false,
    onRefreshShizukuStatus: () -> Unit = {},
    onRequestNotificationPermission: () -> Unit = {},
    embedded: Boolean = false
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()
    val c = AppThemePalette

    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateDialogState by remember { mutableStateOf<UpdateDialogState>(UpdateDialogState.Hidden) }
    var updateDownloadJob by remember { mutableStateOf<Job?>(null) }
    var updateNotifsEnabled by remember { mutableStateOf(PreferencesHelper.isUpdateNotificationsEnabled(context)) }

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

    var isBatteryOptimized by remember {
        mutableStateOf(isIgnoringBatteryOptimizationsCompat(context))
    }
    var canExactAlarm by remember { mutableStateOf(canScheduleExactAlarmsCompat(context)) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isBatteryOptimized = isIgnoringBatteryOptimizationsCompat(context)
                canExactAlarm = canScheduleExactAlarmsCompat(context)
                onRefreshShizukuStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showRestoreConfirmDialog by remember { mutableStateOf(false) }
    var isRestoring by remember { mutableStateOf(false) }
    var showLogsDialog by remember { mutableStateOf(false) }
    var logsReportText by remember { mutableStateOf("") }
    var isLoadingLogs by remember { mutableStateOf(false) }

    var bottomToastMessage by remember { mutableStateOf<String?>(null) }
    var toastJob by remember { mutableStateOf<Job?>(null) }

    fun triggerBottomToast(message: String) {
        toastJob?.cancel()
        bottomToastMessage = message
        toastJob = coroutineScope.launch {
            delay(2500)
            bottomToastMessage = null
        }
    }

    LaunchedEffect(showLogsDialog) {
        if (showLogsDialog) {
            isLoadingLogs = true
            logsReportText = AppLogger.getFormattedDiagnosticReport(context)
            isLoadingLogs = false
        }
    }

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

    when (val st = updateDialogState) {
        is UpdateDialogState.Available -> UpdateAvailableDialog(
            currentVersion = UpdateChecker.CURRENT_VERSION,
            update = st.update,
            appName = "CleanBar",
            colors = updateColors,
            onDismiss = { updateDialogState = UpdateDialogState.Hidden },
            onDownload = {
                doVibrate(context)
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
                doVibrate(context)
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

    if (showRestoreConfirmDialog) {
        Dialog(
            onDismissRequest = { showRestoreConfirmDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 240.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(c.surface)
                    .border(1.dp, c.line, RoundedCornerShape(18.dp))
                    .padding(14.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(iconTintBg(c.coral, c.isDark))
                            .border(1.dp, c.coral.copy(alpha = 0.45f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Restore,
                            contentDescription = null,
                            tint = c.coral,
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Restore All Defaults?",
                        color = c.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "Resets Status Bar, icon groups, per-app rules, Battery Spoof, Animation Scales, and schedules back to defaults.",
                        color = c.muted,
                        fontSize = 10.5.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 14.sp
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Button(
                            onClick = { showRestoreConfirmDialog = false },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.surface2,
                                contentColor = c.muted
                            ),
                            border = BorderStroke(1.dp, c.line),
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(32.dp)
                        ) {
                            Text("Cancel", fontSize = 11.5.sp, maxLines = 1)
                        }

                        Button(
                            onClick = {
                                if (isRestoring) return@Button
                                showRestoreConfirmDialog = false
                                isRestoring = true
                                doVibrate(context)
                                coroutineScope.launch {
                                    try {
                                        val barRes = ImmersiveController.resetToDefault(
                                            context,
                                            preserveSingleIconSlots = false
                                        )
                                        val batRes = SystemTweaksController.resetBattery(context)
                                        val animRes = SystemTweaksController.resetAnimationScales(context)

                                        PreferencesHelper.resetAllSettings(
                                            context,
                                            keepBlacklistTracking = barRes.isFailure,
                                            clearBatterySpoof = batRes.isSuccess,
                                            clearAnimScales = animRes.isSuccess
                                        )
                                        ScheduleHelper.cancelDaily(context)
                                        if (batRes.isSuccess) {
                                            ScheduleHelper.cancelBatteryResetTimer(context)
                                        }
                                        if (barRes.isSuccess) {
                                            KeepAliveService.stop(context, markVisible = true)
                                        } else {
                                            PreferencesHelper.setPendingTargetHidden(context, false)
                                            PreferencesHelper.setPendingClearSingleIcons(context, true)
                                            KeepAliveService.startWithRetry(
                                                context, skipInitialReapply = true
                                            )
                                        }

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
                                    } finally {
                                        isRestoring = false
                                    }
                                }
                            },
                            enabled = !isRestoring,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.coral,
                                contentColor = readableOn(c.coral)
                            ),
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1.15f)
                                .height(32.dp)
                        ) {
                            Text("Restore", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    if (showLogsDialog) {
        Dialog(
            onDismissRequest = { showLogsDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 268.dp)
                    .fillMaxWidth()
                    .fillMaxHeight(0.75f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(c.surface)
                    .border(1.dp, c.line, RoundedCornerShape(18.dp))
                    .padding(14.dp)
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
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(iconTintBg(c.accent, c.isDark)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.BugReport,
                                    contentDescription = null,
                                    tint = c.accent,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Diagnostic Logs",
                                color = c.text,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        IconButton(
                            onClick = { showLogsDialog = false },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = c.muted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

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
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.bg)
                                .border(1.dp, c.lineSoft, RoundedCornerShape(10.dp))
                                .padding(9.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = logsReportText.ifEmpty { "No diagnostic logs available yet." },
                                color = c.text,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                lineHeight = 14.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                doVibrate(context)
                                AppLogger.clearLogs()
                                coroutineScope.launch {
                                    withContext(Dispatchers.IO) {
                                        AppLogger.wipePersistedCrash(context)
                                    }
                                    logsReportText = AppLogger.getFormattedDiagnosticReport(context)
                                }
                                triggerBottomToast("Logs & crash report cleared")
                            },
                            enabled = !isLoadingLogs,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = c.coral),
                            border = BorderStroke(1.dp, c.coral.copy(alpha = 0.35f)),
                            shape = RoundedCornerShape(9.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 40.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = null,
                                tint = c.coral,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "Clear",
                                fontSize = 11.sp,
                                color = c.coral,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }

                        Button(
                            onClick = {
                                doVibrate(context)
                                try {
                                    clipboardManager.setText(AnnotatedString(logsReportText))
                                    triggerBottomToast("Diagnostic logs copied")
                                } catch (_: Throwable) {
                                    triggerBottomToast("Could not copy logs")
                                }
                            },
                            enabled = !isLoadingLogs && logsReportText.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.accent,
                                contentColor = c.onAccent
                            ),
                            shape = RoundedCornerShape(9.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 40.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "Copy",
                                fontSize = 11.sp,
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
                            enabled = !isLoadingLogs && logsReportText.isNotEmpty(),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = c.text),
                            border = BorderStroke(1.dp, c.line),
                            shape = RoundedCornerShape(9.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 40.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "Share",
                                fontSize = 11.sp,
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
        embedded = embedded,
        onSystemBack = {
            if (updateDialogState != UpdateDialogState.Hidden && updateDialogState !is UpdateDialogState.Downloading) {
                updateDialogState = UpdateDialogState.Hidden
            } else if (updateDialogState is UpdateDialogState.Downloading) {
                // Keep download running unless user explicitly cancels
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
        if (embedded && (showRestoreConfirmDialog || showLogsDialog || updateDialogState != UpdateDialogState.Hidden)) {
            androidx.activity.compose.BackHandler(enabled = true) {
                if (updateDialogState != UpdateDialogState.Hidden && updateDialogState !is UpdateDialogState.Downloading) {
                    updateDialogState = UpdateDialogState.Hidden
                } else if (showRestoreConfirmDialog) {
                    showRestoreConfirmDialog = false
                } else if (showLogsDialog) {
                    showLogsDialog = false
                }
            }
        }

        val grantedCount = listOf(hasShizukuPermission, isBatteryOptimized, canExactAlarm).count { it }
        val allGranted = grantedCount == 3
        val permColor = if (allGranted) c.mint else c.amber
        val permBg = iconTintBg(permColor, c.isDark)

        // Permissions summary entry (opens dedicated Permissions toggle subpage)
        CleanBarGroupCard {
            CleanBarActionRow(
                icon = Icons.Default.Shield,
                iconBg = permBg,
                iconTint = permColor,
                title = "Permissions",
                trailingContent = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(permBg)
                                .padding(horizontal = 8.5.dp, vertical = 3.5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(permColor)
                            )
                            Text(
                                text = "$grantedCount/3",
                                color = permColor,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = c.muted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                },
                onClick = {
                    doVibrate(context)
                    onOpenPermissions()
                }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Themes
        CleanBarGroupCard {
            CleanBarActionRow(
                icon = Icons.Default.Palette,
                iconBg = iconTintBg(c.accent, c.isDark),
                iconTint = c.accent,
                title = "Themes",
                showChevron = true,
                onClick = {
                    doVibrate(context)
                    onOpenThemes()
                }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Diagnostic Logs & Restore All Defaults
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
                showChevron = true,
                onClick = {
                    doVibrate(context)
                    if (isRestoring) return@CleanBarActionRow
                    showRestoreConfirmDialog = true
                }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // More apps (CallFreeze, NetCordon & Notispool)
        CleanBarSectionTitle("More apps")
        CleanBarGroupCard {
            CleanBarActionRow(
                drawableId = R.drawable.ic_callfreeze_promo,
                useRawDrawable = true,
                rawDrawableSize = 36.dp,
                iconBg = Color.Transparent,
                title = "CallFreeze",
                subtitle = "Freeze calls, keep mobile data alive",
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
                    openExternalUrl(context, CALLFREEZE_REPO_URL)
                }
            )

            CleanBarGroupDivider()

            CleanBarActionRow(
                drawableId = R.drawable.ic_netcordon_promo,
                useRawDrawable = true,
                rawDrawableSize = 36.dp,
                iconBg = Color.Transparent,
                title = "NetCordon",
                subtitle = "Rootless firewall via Shizuku",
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
                    openExternalUrl(context, NETCORDON_REPO_URL)
                }
            )

            CleanBarGroupDivider()

            CleanBarActionRow(
                drawableId = R.drawable.ic_notispool_promo,
                useRawDrawable = true,
                rawDrawableSize = 36.dp,
                iconBg = Color.Transparent,
                title = "Notispool",
                subtitle = "Notification history & recovery",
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
                    openExternalUrl(context, NOTISPOOL_REPO_URL)
                }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // About
        CleanBarGroupCard {
            CleanBarActionRow(
                icon = Icons.Default.SystemUpdate,
                iconBg = iconTintBg(c.accent, c.isDark),
                iconTint = c.accent,
                title = "Check for Updates",
                trailingContent = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.surface2)
                                .border(1.dp, c.line, RoundedCornerShape(8.dp))
                                .padding(horizontal = 7.5.dp, vertical = 2.5.dp)
                        ) {
                            Text(
                                text = "v${UpdateChecker.CURRENT_VERSION.removePrefix("v").removePrefix("V")}",
                                color = c.muted,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                        if (isCheckingUpdate) {
                            CircularProgressIndicator(
                                color = c.accent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = c.muted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                onClick = {
                    doVibrate(context)
                    if (isCheckingUpdate) return@CleanBarActionRow
                    isCheckingUpdate = true
                    coroutineScope.launch {
                        try {
                            UpdateNotificationHelper.runCoordinatedCheck {
                                val res = UpdateChecker.checkForUpdates(UpdateChecker.CURRENT_VERSION)
                                res.onSuccess { update ->
                                    val now = System.currentTimeMillis()
                                    PreferencesHelper.setLastUpdateCheckMs(context, now)
                                    if (updateNotifsEnabled) {
                                        PreferencesHelper.setLastUpdateNotifCheckMs(context, now)
                                    }
                                    if (update.hasUpdate) {
                                        if (updateNotifsEnabled) {
                                            PreferencesHelper.setLastNotifiedUpdateVersion(context, update.latestVersion)
                                        }
                                        updateDialogState = UpdateDialogState.Available(
                                            UpdateCardInfo(
                                                latestVersion = update.latestVersion,
                                                downloadUrl = update.downloadUrl,
                                                releaseNotes = update.releaseNotes,
                                                htmlUrl = update.htmlUrl
                                            )
                                        )
                                    } else {
                                        triggerBottomToast("CleanBar is up to date")
                                    }
                                }.onFailure { err ->
                                    triggerBottomToast("Update check failed: ${err.message ?: "Check internet"}")
                                }
                            }
                        } finally {
                            isCheckingUpdate = false
                        }
                    }
                }
            )

            CleanBarGroupDivider()

            CleanBarSwitchRow(
                icon = Icons.Default.Notifications,
                iconBg = if (updateNotifsEnabled) iconTintBg(c.accent, c.isDark) else c.surface2,
                iconTint = if (updateNotifsEnabled) c.accent else c.muted,
                title = "Update Notifications",
                subtitle = "Auto-check every 12h",
                checked = updateNotifsEnabled,
                onCheckedChange = { enabled ->
                    doVibrate(context)
                    updateNotifsEnabled = enabled
                    PreferencesHelper.setUpdateNotificationsEnabled(context, enabled)
                    if (enabled) {
                        val alreadyAllowed = UpdateNotificationHelper.canPostNotifications(context)
                        onRequestNotificationPermission()
                        UpdateNotificationHelper.schedulePeriodicCheck(context, force = true)
                        if (!alreadyAllowed && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                            triggerBottomToast("Allow notifications in Settings for update alerts")
                        }
                    } else {
                        UpdateNotificationHelper.cancelPeriodicCheck(context)
                        UpdateNotificationHelper.cancelNotification(context)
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

            CleanBarGroupDivider()

            CleanBarActionRow(
                icon = Icons.Default.Shield,
                iconBg = iconTintBg(c.accent, c.isDark),
                iconTint = c.accent,
                title = "Privacy Policy",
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
                    openExternalUrl(context, PRIVACY_POLICY_URL)
                }
            )

            if (com.cleanbar.hider.ads.AdsManager.isPrivacyOptionsRequired) {
                CleanBarGroupDivider()

                CleanBarActionRow(
                    icon = Icons.Default.Shield,
                    iconBg = iconTintBg(c.violet, c.isDark),
                    iconTint = c.violet,
                    title = "Ad Privacy Choices",
                    subtitle = "Manage ad consent preferences",
                    showChevron = true,
                    onClick = {
                        doVibrate(context)
                        context.findActivity()?.let { activity ->
                            com.cleanbar.hider.ads.AdsManager.showPrivacyOptionsForm(activity) { msg ->
                                triggerBottomToast(msg)
                            }
                        }
                    }
                )
            }
        }
    }
}
