package com.cleanbar.hider.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.cleanbar.hider.shizuku.SystemTweaksController
import com.cleanbar.hider.util.PreferencesHelper
import com.sachinmandawi.themes.AppThemePalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun AnimationScreen(
    isShizukuActive: Boolean,
    hasShizukuPermission: Boolean,
    onRequestPermission: () -> Unit,
    onRefreshStatus: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var windowScale by remember {
        mutableStateOf(
            PreferencesHelper.getCachedAnimationScale(context, SystemTweaksController.KEY_WINDOW_SCALE)
        )
    }
    var transitionScale by remember {
        mutableStateOf(
            PreferencesHelper.getCachedAnimationScale(context, SystemTweaksController.KEY_TRANSITION_SCALE)
        )
    }
    var animatorScale by remember {
        mutableStateOf(
            PreferencesHelper.getCachedAnimationScale(context, SystemTweaksController.KEY_ANIMATOR_SCALE)
        )
    }
    var isProcessing by remember { mutableStateOf(false) }

    var toastMessage by remember { mutableStateOf<String?>(null) }

    fun showToast(msg: String) {
        toastMessage = msg
        coroutineScope.launch {
            delay(2000)
            if (toastMessage == msg) toastMessage = null
        }
    }

    suspend fun syncScales() {
        val state = SystemTweaksController.readAnimationScales(context) ?: return
        windowScale = state.window
        transitionScale = state.transition
        animatorScale = state.animator
    }

    fun applyScale(label: String, key: String, value: Float, onSuccessLocal: () -> Unit) {
        doVibrate(context)
        if (!ensureShizukuReady(context, onRefreshStatus, onRequestPermission, ::showToast)) {
            return
        }
        if (isProcessing) return
        isProcessing = true
        coroutineScope.launch {
            try {
                val res = SystemTweaksController.setAnimationScale(key, value, context)
                if (res.isSuccess) {
                    onSuccessLocal()
                    showToast("$label: ${SystemTweaksController.formatScaleLabel(value)}")
                } else {
                    showToast(res.exceptionOrNull()?.message ?: "Failed to update scale")
                }
            } finally {
                isProcessing = false
            }
        }
    }

    LaunchedEffect(hasShizukuPermission, isShizukuActive) {
        syncScales()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshStatus()
                coroutineScope.launch { syncScales() }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    CleanBarSubpageScaffold(
        title = "Animation",
        onBack = onBack,
        toastMessage = toastMessage
    ) {
        CleanBarSectionTitle(title = "Scales")
        CleanBarGroupCard {
            ScaleSelectorRow(
                title = "Window",
                currentScale = windowScale,
                onSelect = { value ->
                    applyScale("Window", SystemTweaksController.KEY_WINDOW_SCALE, value) {
                        windowScale = value
                    }
                }
            )

            CleanBarGroupDivider()

            ScaleSelectorRow(
                title = "Transition",
                currentScale = transitionScale,
                onSelect = { value ->
                    applyScale("Transition", SystemTweaksController.KEY_TRANSITION_SCALE, value) {
                        transitionScale = value
                    }
                }
            )

            CleanBarGroupDivider()

            ScaleSelectorRow(
                title = "Animator",
                currentScale = animatorScale,
                onSelect = { value ->
                    applyScale("Animator", SystemTweaksController.KEY_ANIMATOR_SCALE, value) {
                        animatorScale = value
                    }
                }
            )
        }
    }
}

@Composable
private fun ScaleSelectorRow(
    title: String,
    currentScale: Float?,
    onSelect: (Float) -> Unit
) {
    val c = AppThemePalette
    val options = remember {
        listOf(
            0f to "Off",
            0.5f to "0.5x",
            1f to "1x"
        )
    }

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
                text = title,
                color = c.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            if (currentScale != null) {
                CleanBarBadge(
                    text = SystemTweaksController.formatScaleLabel(currentScale),
                    tint = c.accent
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(13.dp))
                .background(c.bg)
                .border(1.dp, c.line, RoundedCornerShape(13.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEach { (value, label) ->
                val selected = currentScale != null && SystemTweaksController.isScaleNear(currentScale, value)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selected) c.accent else Color.Transparent)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelect(value) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (selected) c.onAccent else c.muted,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
