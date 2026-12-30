package com.cleanbar.hider.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cleanbar.hider.shizuku.SystemTweaksController
import com.cleanbar.hider.util.PreferencesHelper
import com.cleanbar.hider.util.ScheduleHelper
import com.sachinmandawi.themes.AppThemePalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.roundToInt

@Composable
fun BatteryScreen(
    isShizukuActive: Boolean,
    hasShizukuPermission: Boolean,
    onRequestPermission: () -> Unit,
    onRefreshStatus: () -> Unit,
    onBack: () -> Unit = {},
    embedded: Boolean = false
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val c = AppThemePalette

    var spoofEnabled by remember { mutableStateOf(PreferencesHelper.isBatterySpoofEnabled(context)) }
    var sliderLevel by remember { mutableFloatStateOf(PreferencesHelper.getBatterySpoofLevel(context).toFloat()) }
    var isDraggingSlider by remember { mutableStateOf(false) }
    var chargingOn by remember { mutableStateOf(PreferencesHelper.isBatterySpoofCharging(context)) }
    var resetMinutes by remember { mutableIntStateOf(PreferencesHelper.getBatteryResetMinutes(context)) }
    val batteryMutex = remember { Mutex() }
    var writeGeneration by remember { mutableIntStateOf(0) }
    val resetEpoch by PreferencesHelper.resetEpoch.collectAsState()

    var toastMessage by remember { mutableStateOf<String?>(null) }
    var toastJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    fun showToast(msg: String) {
        toastJob?.cancel()
        toastMessage = msg
        toastJob = coroutineScope.launch {
            delay(2200)
            toastMessage = null
        }
    }

    suspend fun syncBattery() {
        val genBefore = writeGeneration
        val state = SystemTweaksController.readBatteryState(context)
        if (writeGeneration != genBefore) return
        if (state != null) {
            if (spoofEnabled != state.isSpoofed) spoofEnabled = state.isSpoofed
            if (state.isSpoofed) {
                val nextLevel = state.level.coerceIn(1, 100).toFloat()
                if (!isDraggingSlider && sliderLevel != nextLevel) sliderLevel = nextLevel
                if (chargingOn != state.isCharging) chargingOn = state.isCharging
            } else {
                val prefLevel = PreferencesHelper.getBatterySpoofLevel(context).toFloat()
                val prefCharge = PreferencesHelper.isBatterySpoofCharging(context)
                if (!isDraggingSlider && sliderLevel != prefLevel) sliderLevel = prefLevel
                if (chargingOn != prefCharge) chargingOn = prefCharge
            }
        } else {
            spoofEnabled = PreferencesHelper.isBatterySpoofEnabled(context)
            if (!isDraggingSlider) {
                sliderLevel = PreferencesHelper.getBatterySpoofLevel(context).toFloat()
            }
            chargingOn = PreferencesHelper.isBatterySpoofCharging(context)
        }
        val prefReset = PreferencesHelper.getBatteryResetMinutes(context)
        if (resetMinutes != prefReset) resetMinutes = prefReset
    }

    LaunchedEffect(resetEpoch) {
        if (resetEpoch > 0) syncBattery()
    }

    fun applyCurrentSpoof(showFeedback: Boolean) {
        if (!ensureShizukuReady(context, onRefreshStatus, onRequestPermission, ::showToast)) {
            return
        }
        val myGen = ++writeGeneration
        coroutineScope.launch {
            batteryMutex.withLock {
                // Coalesce rapid slider drags / charging toggles to the latest desired state
                if (myGen != writeGeneration) return@withLock
                val lvl = sliderLevel.roundToInt().coerceIn(1, 100)
                val charge = chargingOn
                val res = SystemTweaksController.applyBatterySpoof(context, lvl, charge)
                if (res.isSuccess) {
                    spoofEnabled = true
                    ScheduleHelper.startBatteryResetTimer(context, resetMinutes)
                    if (showFeedback) showToast("Battery $lvl%")
                } else {
                    syncBattery()
                    showToast(res.exceptionOrNull()?.message ?: "Failed to update battery")
                }
            }
        }
    }

    fun performBatteryReset() {
        if (!ensureShizukuReady(context, onRefreshStatus, onRequestPermission, ::showToast)) {
            return
        }
        val myGen = ++writeGeneration
        coroutineScope.launch {
            batteryMutex.withLock {
                if (myGen != writeGeneration) return@withLock
                val res = SystemTweaksController.resetBattery(context)
                if (res.isSuccess) {
                    ScheduleHelper.cancelBatteryResetTimer(context)
                    spoofEnabled = false
                    chargingOn = false
                    showToast("Battery reset")
                } else {
                    showToast(res.exceptionOrNull()?.message ?: "Reset failed")
                }
            }
        }
    }

    LaunchedEffect(hasShizukuPermission, isShizukuActive) {
        syncBattery()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshStatus()
                coroutineScope.launch { syncBattery() }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val resetOptions = remember { listOf(5, 15, 30) }

    CleanBarSubpageScaffold(
        title = "Battery %",
        onBack = onBack,
        toastMessage = toastMessage,
        embedded = embedded
    ) {
        CleanBarGroupCard {
            CleanBarSwitchRow(
                icon = if (spoofEnabled && chargingOn) Icons.Default.BatteryChargingFull else Icons.Default.BatteryStd,
                iconBg = if (spoofEnabled) iconTintBg(c.amber, c.isDark) else c.surface2,
                iconTint = if (spoofEnabled) c.amber else c.muted,
                title = "Enable Spoof",
                checked = spoofEnabled,
                onCheckedChange = { enable ->
                    doVibrate(context)
                    if (enable) {
                        applyCurrentSpoof(showFeedback = true)
                    } else {
                        performBatteryReset()
                    }
                }
            )

            CleanBarGroupDivider(startPadding = 14.dp)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Level",
                        color = c.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    CleanBarBadge(
                        text = "${sliderLevel.roundToInt()}%",
                        tint = c.accent
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Slider(
                    value = sliderLevel,
                    onValueChange = {
                        isDraggingSlider = true
                        sliderLevel = it
                    },
                    onValueChangeFinished = {
                        isDraggingSlider = false
                        val lvl = sliderLevel.roundToInt().coerceIn(1, 100)
                        PreferencesHelper.setBatterySpoofLevel(context, lvl)
                        if (spoofEnabled) {
                            applyCurrentSpoof(showFeedback = true)
                        }
                    },
                    valueRange = 1f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = c.accent,
                        activeTrackColor = c.accent,
                        inactiveTrackColor = c.surface2
                    )
                )
            }

            CleanBarGroupDivider(startPadding = 14.dp)

            CleanBarSwitchRow(
                icon = Icons.Default.Bolt,
                iconBg = if (chargingOn) iconTintBg(c.accent, c.isDark) else c.surface2,
                iconTint = if (chargingOn) c.accent else c.muted,
                title = "Charging Icon",
                checked = chargingOn,
                onCheckedChange = { enable ->
                    doVibrate(context)
                    if (spoofEnabled && !ensureShizukuReady(context, onRefreshStatus, onRequestPermission, ::showToast)) {
                        return@CleanBarSwitchRow
                    }
                    chargingOn = enable
                    PreferencesHelper.setBatterySpoofCharging(context, enable)
                    if (spoofEnabled) {
                        applyCurrentSpoof(showFeedback = true)
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        CleanBarGroupCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Auto-Reset",
                    color = c.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(13.dp))
                        .background(c.surface2)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    resetOptions.forEach { mins ->
                        val selected = (resetMinutes == mins)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (selected) c.accent else androidx.compose.ui.graphics.Color.Transparent)
                                .clickable {
                                    doVibrate(context)
                                    resetMinutes = mins
                                    PreferencesHelper.setBatteryResetMinutes(context, mins)
                                    if (spoofEnabled) {
                                        ScheduleHelper.startBatteryResetTimer(context, mins)
                                    }
                                    showToast("Auto-reset: ${mins}m")
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${mins}m",
                                color = if (selected) c.onAccent else c.muted,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            CleanBarGroupDivider(startPadding = 14.dp)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        doVibrate(context)
                        performBatteryReset()
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = c.text),
                    border = BorderStroke(1.dp, c.line),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Reset Battery",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
