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
        if (windowScale != state.window) windowScale = state.window
        if (transitionScale != state.transition) transitionScale = state.transition
        if (animatorScale != state.animator) animatorScale = state.animator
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

            CleanBarGroupDivider(startPadding = 14.dp)

            ScaleSelectorRow(
                title = "Transition",
                currentScale = transitionScale,
                onSelect = { value ->
                    applyScale("Transition", SystemTweaksController.KEY_TRANSITION_SCALE, value) {
                        transitionScale = value
                    }
                }
            )

            CleanBarGroupDivider(startPadding = 14.dp)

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
    val row1 = remember { listOf(0f, 0.5f, 1f, 1.5f) }
    val row2 = remember { listOf(2f, 5f, 10f) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 14.dp)
    ) {
        Text(
            text = title,
            color = c.text,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.SemiBold
        )

        Spacer(modifier = Modifier.height(10.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(c.bg)
                .border(1.dp, c.line, RoundedCornerShape(14.dp))
                .padding(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ScaleOptionRow(values = row1, currentScale = currentScale, onSelect = onSelect)
            ScaleOptionRow(values = row2, currentScale = currentScale, onSelect = onSelect)
        }
    }
}

@Composable
private fun ScaleOptionRow(
    values: List<Float>,
    currentScale: Float?,
    onSelect: (Float) -> Unit
) {
    val c = AppThemePalette
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        values.forEach { value ->
            val selected = currentScale != null && SystemTweaksController.isScaleNear(currentScale, value)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) c.accent else Color.Transparent)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onSelect(value) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = SystemTweaksController.formatScaleLabel(value),
                    color = if (selected) c.onAccent else c.muted,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
