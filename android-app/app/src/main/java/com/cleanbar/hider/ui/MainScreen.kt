package com.cleanbar.hider.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.cleanbar.hider.service.KeepAliveService
import com.cleanbar.hider.shizuku.ImmersiveController
import com.cleanbar.hider.shizuku.ShizukuManager
import com.cleanbar.hider.util.PreferencesHelper
import com.cleanbar.hider.util.ScheduleLogic
import com.sachinmandawi.themes.AppThemeMeta
import com.sachinmandawi.themes.AppThemePalette
import com.sachinmandawi.themes.themeScreenWallpaper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

fun doVibrate(context: Context) {
    try {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

        if (vibrator != null && vibrator.hasVibrator()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = VibrationEffect.createOneShot(70, VibrationEffect.DEFAULT_AMPLITUDE)
                vibrator.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(70)
            }
        }
    } catch (e: Exception) {
        e.printStackTrace()
    }
}

@Composable
fun MainScreen(
    isShizukuActive: Boolean,
    hasShizukuPermission: Boolean,
    onRequestPermission: () -> Unit,
    onRefreshStatus: () -> Unit,
    onNavigateToAbout: () -> Unit = {},
    onRequestNotificationPermission: () -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val c = AppThemePalette
    val meta = AppThemeMeta
    val cardBg = if (meta.hasArt) c.surface.copy(alpha = 0.88f) else c.surface
    val wallpaperMod = if (meta.hasArt) {
        Modifier.themeScreenWallpaper(meta.themeId, c.bg)
    } else {
        Modifier
    }

    var isHidden by remember { mutableStateOf(PreferencesHelper.isTargetHidden(context)) }
    var isProcessing by remember { mutableStateOf(false) }
    var isPersistentMode by remember {
        mutableStateOf(PreferencesHelper.isPersistentModeEnabled(context))
    }
    var activeTimerText by remember { mutableStateOf<String?>(null) }
    var scheduleEnabled by remember { mutableStateOf(PreferencesHelper.isScheduleEnabled(context)) }

    fun refreshMetaStatus() {
        isPersistentMode = PreferencesHelper.isPersistentModeEnabled(context)
        scheduleEnabled = PreferencesHelper.isScheduleEnabled(context)
        val triggerAt = PreferencesHelper.getTimerTriggerAtMillis(context)
        activeTimerText = if (triggerAt > 0L) {
            val actLabel = if (PreferencesHelper.getTimerAction(context) == PreferencesHelper.TIMER_ACTION_HIDE) "Auto-hide" else "Auto-show"
            "$actLabel in ${ScheduleLogic.formatRemainingDuration(triggerAt - System.currentTimeMillis())}"
        } else {
            null
        }
    }

    var bottomToastMessage by remember { mutableStateOf<String?>(null) }

    fun triggerBottomToast(message: String) {
        bottomToastMessage = message
        coroutineScope.launch {
            delay(2800)
            if (bottomToastMessage == message) {
                bottomToastMessage = null
            }
        }
    }

    fun vibrate() {
        try {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        } catch (ignored: Throwable) {}
        doVibrate(context)
    }

    // Sync state with actual device status bar state on launch and when Shizuku status updates
    LaunchedEffect(hasShizukuPermission, isShizukuActive) {
        isHidden = ImmersiveController.isCurrentlyHidden(context)
        refreshMetaStatus()
        if (hasShizukuPermission &&
            PreferencesHelper.isPersistentModeEnabled(context) &&
            PreferencesHelper.isTargetHidden(context)
        ) {
            KeepAliveService.start(context, skipInitialReapply = true)
        }
    }

    // Continuously keep state updated whenever activity resumes
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshStatus()
                coroutineScope.launch {
                    isHidden = ImmersiveController.isCurrentlyHidden(context)
                    refreshMetaStatus()
                    if (ShizukuManager.hasPermission() &&
                        PreferencesHelper.isPersistentModeEnabled(context) &&
                        PreferencesHelper.isTargetHidden(context)
                    ) {
                        KeepAliveService.start(context, skipInitialReapply = true)
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val buttonAccent = if (isHidden) c.coral else c.accent
    val buttonBgBase = lerp(c.surface, buttonAccent, if (c.isDark) 0.16f else 0.11f)
    val buttonBg = if (meta.hasArt) buttonBgBase.copy(alpha = 0.90f) else buttonBgBase
    val buttonBorder = buttonAccent.copy(alpha = if (c.isDark) 0.62f else 0.55f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .then(wallpaperMod)
            .safeDrawingPadding()
            .padding(24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {

            // Top Bar: Pure 3-Dot Button on Top-Right (Smooth Animated Press)
            Box(
                modifier = Modifier
                    .padding(top = 16.dp)
                    .fillMaxWidth()
            ) {
                val dotsInteraction = remember { MutableInteractionSource() }
                val isDotsPressed by dotsInteraction.collectIsPressedAsState()
                val dotsScale by animateFloatAsState(
                    targetValue = if (isDotsPressed) 0.88f else 1f,
                    animationSpec = tween(durationMillis = 150),
                    label = "dotsScale"
                )

                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(38.dp)
                        .scale(dotsScale)
                        .clip(CircleShape)
                        .background(cardBg)
                        .border(1.dp, c.line, CircleShape)
                        .clickable(
                            interactionSource = dotsInteraction,
                            indication = null
                        ) {
                            vibrate()
                            onNavigateToAbout()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Settings & Modes",
                        tint = c.text,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // =================================================================
            // CENTER: PURE 1-CLICK MASTER BUTTON
            // =================================================================
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(210.dp)
                        .clip(CircleShape)
                        .background(buttonBg)
                        .border(1.2.dp, buttonBorder, CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            enabled = !isProcessing
                        ) {
                            vibrate()
                            // Re-verify Shizuku state live to prevent stale "authorize" prompt (#4)
                            onRefreshStatus()
                            val liveActive = ShizukuManager.isShizukuAvailable()
                            val livePerm = ShizukuManager.hasPermission()
                            if (!liveActive) {
                                if (ShizukuManager.isShizukuInstalled(context)) {
                                    triggerBottomToast("Please start Shizuku service. Opening Shizuku...")
                                    ShizukuManager.openShizuku(context)
                                } else {
                                    triggerBottomToast("Shizuku app not found. Opening Play Store...")
                                    ShizukuManager.openShizukuPlayStore(context)
                                }
                                return@clickable
                            }
                            if (!livePerm) {
                                onRequestPermission()
                                triggerBottomToast("Please allow Shizuku permission")
                                return@clickable
                            }

                            isProcessing = true
                            coroutineScope.launch {
                                try {
                                    if (isHidden) {
                                        // 1. Mark target visible so KeepAliveService watcher won't race
                                        PreferencesHelper.setTargetHidden(context, false)

                                        // 2. Perform clean factory restore before stopping service
                                        val res = ImmersiveController.resetToDefault(context)
                                        if (res.isSuccess) {
                                            KeepAliveService.stop(context, markVisible = true)
                                            isHidden = false
                                            triggerBottomToast("✓ Status bar visible")
                                        } else {
                                            PreferencesHelper.setTargetHidden(context, true)
                                            triggerBottomToast(res.exceptionOrNull()?.message ?: "Failed to make visible")
                                        }
                                    } else {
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
                                            triggerBottomToast("✓ Status bar hidden")
                                        } else {
                                            PreferencesHelper.setTargetHidden(context, false)
                                            triggerBottomToast(res.exceptionOrNull()?.message ?: "Failed to hide status bar")
                                        }
                                    }
                                } catch (e: Throwable) {
                                    e.printStackTrace()
                                    triggerBottomToast("Operation failed: ${e.message}")
                                } finally {
                                    isProcessing = false
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (isHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = null,
                            tint = buttonAccent,
                            modifier = Modifier.size(54.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (isHidden) "HIDDEN" else "VISIBLE",
                            color = buttonAccent,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isHidden) "TAP TO SHOW" else "TAP TO HIDE",
                            color = if (isHidden) c.mint else c.muted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.5.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = if (isHidden) "Status Bar is HIDDEN\nTap button to make it VISIBLE" else "Status Bar is VISIBLE\nTap button to make it HIDDEN",
                    color = if (isHidden) c.coral else c.muted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Normal,
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp
                )

                val statusPill = when {
                    !isShizukuActive -> "Shizuku not running • Tap button to start"
                    !hasShizukuPermission -> "Tap button to authorize Shizuku"
                    activeTimerText != null -> "Timer: $activeTimerText"
                    scheduleEnabled -> "Daily schedule active"
                    else -> null
                }
                if (statusPill != null) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(cardBg)
                            .border(1.dp, c.line, RoundedCornerShape(20.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = statusPill,
                            color = if (!hasShizukuPermission) c.amber else c.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Bottom Spacer (Balances top bar for center alignment)
            Spacer(modifier = Modifier.size(38.dp))
        }

        // ==========================================
        // FLOATING BOTTOM TOAST (No OEM Truncation)
        // ==========================================
        AnimatedVisibility(
            visible = bottomToastMessage != null,
            enter = fadeIn() + slideInVertically(initialOffsetY = { it }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it }),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .background(c.surface2)
                    .border(1.dp, c.line, RoundedCornerShape(24.dp))
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.widthIn(max = 330.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = bottomToastMessage ?: "",
                        color = c.text,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 16.sp,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
        }
    }
}
