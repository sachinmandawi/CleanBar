package com.cleanbar.hider.ui

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Timer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.cleanbar.hider.shizuku.ShizukuManager
import com.sachinmandawi.themes.AppThemePalette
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
    onRequestShizukuPermission: () -> Unit,
    onRefreshShizukuStatus: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val c = AppThemePalette

    var batteryAllowed by remember { mutableStateOf(isIgnoringBatteryOptimizationsCompat(context)) }
    var exactAlarmAllowed by remember { mutableStateOf(canScheduleExactAlarmsCompat(context)) }
    var toastMessage by remember { mutableStateOf<String?>(null) }

    fun showToast(msg: String) {
        toastMessage = msg
        coroutineScope.launch {
            delay(2300)
            if (toastMessage == msg) toastMessage = null
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                batteryAllowed = isIgnoringBatteryOptimizationsCompat(context)
                exactAlarmAllowed = canScheduleExactAlarmsCompat(context)
                onRefreshShizukuStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    CleanBarSubpageScaffold(
        title = "Permissions",
        onBack = onBack,
        toastMessage = toastMessage
    ) {
        CleanBarGroupCard {
            val shizukuColor = if (hasShizukuPermission) c.mint else c.amber
            CleanBarSwitchRow(
                icon = Icons.Default.Terminal,
                iconBg = iconTintBg(shizukuColor, c.isDark),
                iconTint = shizukuColor,
                title = "Shizuku Permission",
                subtitle = "Required to hide status bar",
                checked = hasShizukuPermission,
                activeTrackColor = c.mint,
                onCheckedChange = {
                    doVibrate(context)
                    val activeNow = ShizukuManager.isShizukuAvailable()
                    val grantedNow = ShizukuManager.hasPermission()
                    onRefreshShizukuStatus()
                    if (!activeNow) {
                        if (ShizukuManager.isShizukuInstalled(context)) {
                            showToast("Please start Shizuku service. Opening Shizuku...")
                            ShizukuManager.openShizuku(context)
                        } else {
                            showToast("Shizuku app not found. Opening Play Store...")
                            ShizukuManager.openShizukuPlayStore(context)
                        }
                    } else if (!grantedNow) {
                        onRequestShizukuPermission()
                        showToast("Please allow Shizuku permission")
                    } else {
                        ShizukuManager.openShizuku(context)
                        showToast("To revoke, toggle CleanBar off in Shizuku")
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
