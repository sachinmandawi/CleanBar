package com.cleanbar.hider.ui

import android.app.TimePickerDialog
import android.content.ComponentName
import android.os.Build
import android.service.quicksettings.TileService
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SwipeDown
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.cleanbar.hider.service.KeepAliveService
import com.cleanbar.hider.service.StatusBarTileService
import com.cleanbar.hider.shizuku.ImmersiveController
import com.cleanbar.hider.util.PreferencesHelper
import com.cleanbar.hider.util.ScheduleHelper
import com.cleanbar.hider.util.ScheduleLogic
import com.sachinmandawi.themes.AppThemePalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar

@Composable
fun StatusBarScreen(
    isShizukuActive: Boolean,
    hasShizukuPermission: Boolean,
    onRequestPermission: () -> Unit,
    onRefreshStatus: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val c = AppThemePalette

    var isHidden by remember { mutableStateOf(PreferencesHelper.isTargetHidden(context)) }
    var isProcessing by remember { mutableStateOf(false) }
    var revealInShade by remember { mutableStateOf(PreferencesHelper.isRevealInShadeEnabled(context)) }
    var isPersistentMode by remember { mutableStateOf(PreferencesHelper.isPersistentModeEnabled(context)) }

    var schedEnabled by remember { mutableStateOf(PreferencesHelper.isScheduleEnabled(context)) }
    var hideHour by remember { mutableIntStateOf(PreferencesHelper.getScheduleHideHour(context)) }
    var hideMinute by remember { mutableIntStateOf(PreferencesHelper.getScheduleHideMinute(context)) }
    var showHour by remember { mutableIntStateOf(PreferencesHelper.getScheduleShowHour(context)) }
    var showMinute by remember { mutableIntStateOf(PreferencesHelper.getScheduleShowMinute(context)) }
    var selectedDays by remember { mutableStateOf(PreferencesHelper.getScheduleDays(context)) }

    var toastMessage by remember { mutableStateOf<String?>(null) }

    fun showToast(msg: String) {
        toastMessage = msg
        coroutineScope.launch {
            delay(2400)
            if (toastMessage == msg) toastMessage = null
        }
    }

    fun updateQsTile() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                TileService.requestListeningState(
                    context,
                    ComponentName(context, StatusBarTileService::class.java)
                )
            } catch (_: Throwable) {
            }
        }
    }

    fun persistSchedule(enabled: Boolean = schedEnabled) {
        PreferencesHelper.saveSchedule(
            context = context,
            enabled = enabled,
            hideHour = hideHour,
            hideMinute = hideMinute,
            showHour = showHour,
            showMinute = showMinute,
            daysOfWeek = selectedDays
        )
        if (enabled) {
            ScheduleHelper.scheduleDaily(context)
        } else {
            ScheduleHelper.cancelDaily(context)
        }
    }

    LaunchedEffect(hasShizukuPermission, isShizukuActive) {
        isHidden = ImmersiveController.isCurrentlyHidden(context)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshStatus()
                coroutineScope.launch {
                    isHidden = ImmersiveController.isCurrentlyHidden(context)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val dayItems = remember {
        listOf(
            Calendar.SUNDAY to "S",
            Calendar.MONDAY to "M",
            Calendar.TUESDAY to "T",
            Calendar.WEDNESDAY to "W",
            Calendar.THURSDAY to "T",
            Calendar.FRIDAY to "F",
            Calendar.SATURDAY to "S"
        )
    }

    CleanBarSubpageScaffold(
        title = "Status Bar",
        onBack = onBack,
        toastMessage = toastMessage
    ) {
        // VISIBILITY
        CleanBarSectionTitle(title = "Visibility")
        CleanBarGroupCard {
            CleanBarSwitchRow(
                icon = if (isHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                iconBg = if (isHidden) iconTintBg(c.coral, c.isDark) else c.surface2,
                iconTint = if (isHidden) c.coral else c.muted,
                title = "Hide Status Bar",
                checked = isHidden,
                activeTrackColor = c.coral,
                onCheckedChange = { wantHide ->
                    if (isProcessing) return@CleanBarSwitchRow
                    doVibrate(context)
                    if (!ensureShizukuReady(context, onRefreshStatus, onRequestPermission, ::showToast)) {
                        return@CleanBarSwitchRow
                    }
                    isProcessing = true
                    coroutineScope.launch {
                        try {
                            if (wantHide) {
                                PreferencesHelper.setTargetHidden(context, true)
                                val res = ImmersiveController.hideStatusBar(
                                    context = context,
                                    resetFirst = PreferencesHelper.isOemClockGuardEnabled(context)
                                )
                                if (res.isSuccess) {
                                    isHidden = true
                                    if (PreferencesHelper.isPersistentModeEnabled(context)) {
                                        onRequestNotificationPermission()
                                        KeepAliveService.start(context, skipInitialReapply = true)
                                    }
                                    showToast("Status bar hidden")
                                } else {
                                    PreferencesHelper.setTargetHidden(context, false)
                                    showToast(res.exceptionOrNull()?.message ?: "Failed to hide")
                                }
                            } else {
                                PreferencesHelper.setTargetHidden(context, false)
                                val res = ImmersiveController.resetToDefault(context)
                                if (res.isSuccess) {
                                    KeepAliveService.stop(context, markVisible = true)
                                    isHidden = false
                                    showToast("Status bar visible")
                                } else {
                                    PreferencesHelper.setTargetHidden(context, true)
                                    showToast(res.exceptionOrNull()?.message ?: "Failed to restore")
                                }
                            }
                            updateQsTile()
                        } finally {
                            isProcessing = false
                        }
                    }
                }
            )

            CleanBarGroupDivider()

            CleanBarSwitchRow(
                icon = Icons.Default.SwipeDown,
                iconBg = if (revealInShade) iconTintBg(c.accent, c.isDark) else c.surface2,
                iconTint = if (revealInShade) c.accent else c.muted,
                title = "Show Clock on Pull",
                checked = revealInShade,
                onCheckedChange = { enabled ->
                    doVibrate(context)
                    revealInShade = enabled
                    PreferencesHelper.setRevealInShadeEnabled(context, enabled)
                    if (enabled && !isPersistentMode) {
                        isPersistentMode = true
                        PreferencesHelper.setPersistentModeEnabled(context, true)
                        onRequestNotificationPermission()
                        if (PreferencesHelper.isTargetHidden(context)) {
                            KeepAliveService.start(context, skipInitialReapply = true)
                        }
                    }
                    showToast(if (enabled) "Clock reveal enabled" else "Clock reveal disabled")
                }
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // PERSISTENCE
        CleanBarSectionTitle(title = "Persistence")
        CleanBarGroupCard {
            CleanBarSwitchRow(
                icon = Icons.Default.Shield,
                iconBg = if (isPersistentMode) iconTintBg(c.mint, c.isDark) else c.surface2,
                iconTint = if (isPersistentMode) c.mint else c.muted,
                title = "Auto-Reapply on Unlock",
                checked = isPersistentMode,
                onCheckedChange = { enabled ->
                    doVibrate(context)
                    isPersistentMode = enabled
                    PreferencesHelper.setPersistentModeEnabled(context, enabled)
                    if (enabled) {
                        onRequestNotificationPermission()
                        if (PreferencesHelper.isTargetHidden(context)) {
                            KeepAliveService.start(context, skipInitialReapply = true)
                        }
                        showToast("Auto-Reapply enabled")
                    } else {
                        KeepAliveService.stop(context, markVisible = false)
                        showToast("Auto-Reapply disabled")
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // AUTOMATION (Daily Schedule only; Quick Timer removed)
        CleanBarSectionTitle(title = "Automation")
        CleanBarGroupCard {
            val hideLabel = ScheduleLogic.formatTime12Hour(hideHour, hideMinute)
            val showLabel = ScheduleLogic.formatTime12Hour(showHour, showMinute)

            CleanBarSwitchRow(
                icon = Icons.Default.Timer,
                iconBg = if (schedEnabled) iconTintBg(c.accent, c.isDark) else c.surface2,
                iconTint = if (schedEnabled) c.accent else c.muted,
                title = "Daily Schedule",
                subtitle = if (schedEnabled) "$hideLabel → $showLabel" else null,
                checked = schedEnabled,
                onCheckedChange = { enabled ->
                    doVibrate(context)
                    schedEnabled = enabled
                    persistSchedule(enabled)
                    showToast(if (enabled) "Daily schedule active" else "Daily schedule disabled")
                }
            )

            if (schedEnabled) {
                CleanBarGroupDivider(startPadding = 14.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.bg)
                                .border(1.dp, c.line, RoundedCornerShape(12.dp))
                                .clickable {
                                    TimePickerDialog(
                                        context,
                                        { _, h, m ->
                                            hideHour = h
                                            hideMinute = m
                                            persistSchedule(true)
                                        },
                                        hideHour,
                                        hideMinute,
                                        false
                                    ).show()
                                }
                                .padding(10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("HIDE", color = c.muted, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(hideLabel, color = c.coral, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.bg)
                                .border(1.dp, c.line, RoundedCornerShape(12.dp))
                                .clickable {
                                    TimePickerDialog(
                                        context,
                                        { _, h, m ->
                                            showHour = h
                                            showMinute = m
                                            persistSchedule(true)
                                        },
                                        showHour,
                                        showMinute,
                                        false
                                    ).show()
                                }
                                .padding(10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("SHOW", color = c.muted, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(showLabel, color = c.mint, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        dayItems.forEach { (dayConst, label) ->
                            val active = selectedDays.contains(dayConst)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) c.accent else c.bg)
                                    .border(
                                        1.dp,
                                        if (active) c.accent else c.line,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable {
                                        doVibrate(context)
                                        selectedDays = if (active && selectedDays.size > 1) {
                                            selectedDays - dayConst
                                        } else {
                                            selectedDays + dayConst
                                        }
                                        persistSchedule(true)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = if (active) c.onAccent else c.muted,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
