package com.cleanbar.hider.ui

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cleanbar.hider.shizuku.ShizukuManager
import com.cleanbar.hider.shizuku.ShizukuPermissionRequestResult
import com.sachinmandawi.themes.AppThemePalette
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal fun canScheduleExactAlarmsCompat(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
    val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
    return am?.canScheduleExactAlarms() ?: false
}

internal fun isIgnoringBatteryOptimizationsCompat(context: Context): Boolean {
    return runCatching {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
    }.getOrDefault(false)
}

@Composable
fun PermissionsScreen(
    isShizukuActive: Boolean,
    hasShizukuPermission: Boolean,
    shizukuResultSeq: Int = 0,
    shizukuLastGranted: Boolean? = null,
    shizukuActivityLeftSeq: Int = 0,
    onRequestShizukuPermission: () -> ShizukuPermissionRequestResult,
    onRefreshShizukuStatus: () -> Unit,
    onBack: () -> Unit,
    backEnabled: Boolean = true
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val c = AppThemePalette
    val latestRefresh by rememberUpdatedState(onRefreshShizukuStatus)

    var batteryAllowed by remember { mutableStateOf(isIgnoringBatteryOptimizationsCompat(context)) }
    var exactAlarmAllowed by remember { mutableStateOf(canScheduleExactAlarmsCompat(context)) }
    var shizukuInstalled by remember { mutableStateOf(ShizukuManager.isShizukuInstalled(context)) }
    var toastMessage by remember { mutableStateOf<String?>(null) }
    var toastJob by remember { mutableStateOf<Job?>(null) }

    var lastClickAtMs by remember { mutableLongStateOf(0L) }
    var pendingWatchId by remember { mutableIntStateOf(0) }
    var leftSeqAtRequest by remember { mutableIntStateOf(0) }
    var resultSeqAtRequest by remember { mutableIntStateOf(0) }
    var popupFallbackReason by remember { mutableStateOf<String?>(null) }

    fun showToast(msg: String) {
        toastJob?.cancel()
        toastMessage = msg
        toastJob = coroutineScope.launch {
            delay(2300)
            toastMessage = null
        }
    }

    fun launchShizukuWithFeedback() {
        if (ShizukuManager.openShizuku(context)) {
            showToast("Opening Shizuku...")
        } else {
            showToast("Could not open Shizuku. Please launch it manually.")
        }
    }

    val latestActivityLeftSeq by rememberUpdatedState(shizukuActivityLeftSeq)
    val latestResultSeq by rememberUpdatedState(shizukuResultSeq)
    val initialResultSeq = remember { shizukuResultSeq }
    LaunchedEffect(shizukuResultSeq) {
        if (shizukuResultSeq <= initialResultSeq) return@LaunchedEffect
        val granted = shizukuLastGranted
        pendingWatchId = 0
        if (granted == true || ShizukuManager.hasPermission()) {
            popupFallbackReason = null
            showToast("Shizuku permission granted")
        } else if (granted == false) {
            popupFallbackReason = "Shizuku permission was denied. Authorize CleanBar manually in Shizuku → Authorized applications."
        }
    }

    LaunchedEffect(pendingWatchId) {
        val watchId = pendingWatchId
        if (watchId == 0) return@LaunchedEffect
        delay(2200)
        if (pendingWatchId != watchId) return@LaunchedEffect
        pendingWatchId = 0
        val leftScreen = latestActivityLeftSeq != leftSeqAtRequest
        val gotResult = latestResultSeq != resultSeqAtRequest
        if (!leftScreen && !gotResult && !ShizukuManager.hasPermission()) {
            popupFallbackReason = "Shizuku's Allow popup didn't appear. On Xiaomi/HyperOS, enable \"Display pop-up windows while running in the background\" for Shizuku, or authorize CleanBar inside Shizuku → Authorized applications."
        }
    }

    LaunchedEffect(hasShizukuPermission) {
        if (hasShizukuPermission) {
            pendingWatchId = 0
            popupFallbackReason = null
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                batteryAllowed = isIgnoringBatteryOptimizationsCompat(context)
                exactAlarmAllowed = canScheduleExactAlarmsCompat(context)
                shizukuInstalled = ShizukuManager.isShizukuInstalled(context)
                latestRefresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val fallbackReason = popupFallbackReason
    if (fallbackReason != null) {
        Dialog(
            onDismissRequest = {
                pendingWatchId = 0
                popupFallbackReason = null
            },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 310.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(c.surface)
                    .border(1.dp, c.line, RoundedCornerShape(20.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(iconTintBg(c.amber, c.isDark)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Terminal,
                        contentDescription = null,
                        tint = c.amber,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Text(
                    text = "Allow CleanBar in Shizuku",
                    color = c.text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = fallbackReason,
                    color = c.muted,
                    fontSize = 12.5.sp,
                    lineHeight = 17.5.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            pendingWatchId = 0
                            popupFallbackReason = null
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.surface2,
                            contentColor = c.text
                        ),
                        border = BorderStroke(1.dp, c.line),
                        shape = RoundedCornerShape(11.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                    ) {
                        Text("Close", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }

                    Button(
                        onClick = {
                            pendingWatchId = 0
                            popupFallbackReason = null
                            launchShizukuWithFeedback()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.accent,
                            contentColor = c.onAccent
                        ),
                        shape = RoundedCornerShape(11.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(38.dp)
                    ) {
                        Text(
                            text = "Open Shizuku",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    val shizukuSubtitle = when {
        hasShizukuPermission -> "Granted • Ready to hide status bar"
        !shizukuInstalled && !isShizukuActive -> "Shizuku not installed"
        !isShizukuActive -> "Service not running • Tap to open Shizuku"
        else -> "Running • Tap to allow CleanBar"
    }

    CleanBarSubpageScaffold(
        title = "Permissions",
        onBack = onBack,
        toastMessage = toastMessage,
        backEnabled = backEnabled
    ) {
        CleanBarGroupCard {
            val shizukuColor = if (hasShizukuPermission) c.mint else c.amber
            CleanBarSwitchRow(
                icon = Icons.Default.Terminal,
                iconBg = iconTintBg(shizukuColor, c.isDark),
                iconTint = shizukuColor,
                title = "Shizuku Permission",
                subtitle = shizukuSubtitle,
                checked = hasShizukuPermission,
                activeTrackColor = c.mint,
                onCheckedChange = {
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastClickAtMs < 600L) return@CleanBarSwitchRow
                    lastClickAtMs = now
                    doVibrate(context)
                    val activeNow = ShizukuManager.isShizukuAvailable()
                    val grantedNow = ShizukuManager.hasPermission()
                    shizukuInstalled = ShizukuManager.isShizukuInstalled(context)
                    onRefreshShizukuStatus()
                    if (!activeNow) {
                        if (shizukuInstalled) {
                            if (ShizukuManager.openShizuku(context)) {
                                showToast("Please start Shizuku service. Opening Shizuku...")
                            } else {
                                showToast("Could not open Shizuku. Please launch it manually.")
                            }
                        } else {
                            showToast("Shizuku app not found. Opening Play Store...")
                            ShizukuManager.openShizukuPlayStore(context)
                        }
                    } else if (!grantedNow) {
                        leftSeqAtRequest = shizukuActivityLeftSeq
                        resultSeqAtRequest = shizukuResultSeq
                        when (val result = onRequestShizukuPermission()) {
                            is ShizukuPermissionRequestResult.AlreadyGranted -> {
                                onRefreshShizukuStatus()
                                showToast("Shizuku permission granted")
                            }
                            is ShizukuPermissionRequestResult.Requested -> {
                                if (result.rationaleShown) {
                                    pendingWatchId = 0
                                    popupFallbackReason = "CleanBar was previously denied. Allow it in the popup, or enable CleanBar in Shizuku → Authorized applications."
                                } else {
                                    pendingWatchId++
                                    showToast("Opening Shizuku permission popup...")
                                }
                            }
                            is ShizukuPermissionRequestResult.PreV11 -> {
                                popupFallbackReason = "Your Shizuku version is outdated. Update Shizuku and try again."
                            }
                            is ShizukuPermissionRequestResult.Unavailable -> {
                                popupFallbackReason = "Shizuku service disconnected. Open Shizuku and start the service first."
                            }
                            is ShizukuPermissionRequestResult.Error -> {
                                popupFallbackReason = "Could not open Shizuku prompt (${result.throwable.message ?: result.throwable.javaClass.simpleName}). Authorize CleanBar in Shizuku → Authorized applications."
                            }
                        }
                    } else {
                        if (ShizukuManager.openShizuku(context)) {
                            showToast("To revoke, toggle CleanBar off in Shizuku")
                        } else {
                            showToast("Could not open Shizuku to revoke permission")
                        }
                    }
                }
            )

            CleanBarGroupDivider()

            val batteryColor = if (batteryAllowed) c.mint else c.amber
            CleanBarSwitchRow(
                icon = Icons.Default.Bolt,
                iconBg = iconTintBg(batteryColor, c.isDark),
                iconTint = batteryColor,
                title = "Battery Optimization",
                subtitle = "Keep watcher alive in background",
                checked = batteryAllowed,
                activeTrackColor = c.mint,
                onCheckedChange = { wantAllowed ->
                    doVibrate(context)
                    try {
                        if (wantAllowed && !isIgnoringBatteryOptimizationsCompat(context)) {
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
                        } else {
                            val settingsIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(settingsIntent)
                            if (!wantAllowed) {
                                showToast("Change battery mode in system settings")
                            }
                        }
                    } catch (_: Exception) {
                        showToast("Could not open battery settings")
                    }
                }
            )

            CleanBarGroupDivider()

            val alarmColor = if (exactAlarmAllowed) c.mint else c.amber
            CleanBarSwitchRow(
                icon = Icons.Default.Timer,
                iconBg = iconTintBg(alarmColor, c.isDark),
                iconTint = alarmColor,
                title = "Exact Alarms",
                subtitle = "Run daily schedule on time",
                checked = exactAlarmAllowed,
                activeTrackColor = c.mint,
                onCheckedChange = { wantAllowed ->
                    doVibrate(context)
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                        showToast("Always allowed on this Android version")
                        return@CleanBarSwitchRow
                    }
                    try {
                        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                            data = Uri.parse("package:${context.packageName}")
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                        if (!wantAllowed) {
                            showToast("Change alarm access in system settings")
                        }
                    } catch (_: Exception) {
                        try {
                            val fallbackIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.parse("package:${context.packageName}")
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(fallbackIntent)
                        } catch (_: Exception) {
                            showToast("Could not open alarm settings")
                        }
                    }
                }
            )
        }
    }
}
