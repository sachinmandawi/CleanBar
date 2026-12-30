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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cleanbar.hider.shizuku.SystemTweaksController
import com.cleanbar.hider.util.PreferencesHelper
import com.sachinmandawi.themes.AppThemePalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Composable
fun AnimationScreen(
    isShizukuActive: Boolean,
    hasShizukuPermission: Boolean,
    onRequestPermission: () -> Unit,
    onRefreshStatus: () -> Unit,
    onBack: () -> Unit = {},
    embedded: Boolean = false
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
    val scaleMutex = remember { Mutex() }
    var writeGeneration by remember { mutableIntStateOf(0) }
    val keyGenerations = remember { mutableMapOf<String, Int>() }
    val resetEpoch by PreferencesHelper.resetEpoch.collectAsState()

    var toastMessage by remember { mutableStateOf<String?>(null) }
    var toastJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    fun showToast(msg: String) {
        toastJob?.cancel()
        toastMessage = msg
        toastJob = coroutineScope.launch {
            delay(2000)
            toastMessage = null
        }
    }

    suspend fun syncScales() {
        val genBefore = writeGeneration
        val state = SystemTweaksController.readAnimationScales(context)
        if (writeGeneration != genBefore) return
        if (state != null) {
            if (windowScale != state.window) windowScale = state.window
            if (transitionScale != state.transition) transitionScale = state.transition
            if (animatorScale != state.animator) animatorScale = state.animator
        } else {
            windowScale = PreferencesHelper.getCachedAnimationScale(context, SystemTweaksController.KEY_WINDOW_SCALE)
            transitionScale = PreferencesHelper.getCachedAnimationScale(context, SystemTweaksController.KEY_TRANSITION_SCALE)
            animatorScale = PreferencesHelper.getCachedAnimationScale(context, SystemTweaksController.KEY_ANIMATOR_SCALE)
        }
    }

    suspend fun rollbackScaleForKey(key: String, myKeyGen: Int) {
        val state = SystemTweaksController.readAnimationScales(context)
        if (keyGenerations[key] != myKeyGen) return
        val restored = when (key) {
            SystemTweaksController.KEY_WINDOW_SCALE -> state?.window
                ?: PreferencesHelper.getCachedAnimationScale(context, key)
            SystemTweaksController.KEY_TRANSITION_SCALE -> state?.transition
                ?: PreferencesHelper.getCachedAnimationScale(context, key)
            SystemTweaksController.KEY_ANIMATOR_SCALE -> state?.animator
                ?: PreferencesHelper.getCachedAnimationScale(context, key)
            else -> null
        }
        when (key) {
            SystemTweaksController.KEY_WINDOW_SCALE -> windowScale = restored
            SystemTweaksController.KEY_TRANSITION_SCALE -> transitionScale = restored
            SystemTweaksController.KEY_ANIMATOR_SCALE -> animatorScale = restored
        }
    }

    LaunchedEffect(resetEpoch) {
        if (resetEpoch > 0) syncScales()
    }

    fun applyScale(label: String, key: String, value: Float, onUpdateLocal: (Float?) -> Unit) {
        doVibrate(context)
        if (!ensureShizukuReady(context, onRefreshStatus, onRequestPermission, ::showToast)) {
            return
        }
        writeGeneration++
        val myKeyGen = (keyGenerations[key] ?: 0) + 1
        keyGenerations[key] = myKeyGen
        onUpdateLocal(value)
        coroutineScope.launch {
            scaleMutex.withLock {
                if (keyGenerations[key] != myKeyGen) return@withLock
                val res = SystemTweaksController.setAnimationScale(key, value, context)
                if (res.isSuccess) {
                    showToast("$label: ${SystemTweaksController.formatScaleLabel(value)}")
                } else {
                    rollbackScaleForKey(key, myKeyGen)
                    showToast(res.exceptionOrNull()?.message ?: "Failed to update scale")
                }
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
        toastMessage = toastMessage,
        embedded = embedded
    ) {
        CleanBarGroupCard {
            ScaleSelectorRow(
                title = "Window",
                currentScale = windowScale,
                onSelect = { value ->
                    applyScale(
                        label = "Window",
                        key = SystemTweaksController.KEY_WINDOW_SCALE,
                        value = value,
                        onUpdateLocal = { windowScale = it }
                    )
                }
            )

            CleanBarGroupDivider(startPadding = 14.dp)

            ScaleSelectorRow(
                title = "Transition",
                currentScale = transitionScale,
                onSelect = { value ->
                    applyScale(
                        label = "Transition",
                        key = SystemTweaksController.KEY_TRANSITION_SCALE,
                        value = value,
                        onUpdateLocal = { transitionScale = it }
                    )
                }
            )

            CleanBarGroupDivider(startPadding = 14.dp)

            ScaleSelectorRow(
                title = "Animator",
                currentScale = animatorScale,
                onSelect = { value ->
                    applyScale(
                        label = "Animator",
                        key = SystemTweaksController.KEY_ANIMATOR_SCALE,
                        value = value,
                        onUpdateLocal = { animatorScale = it }
                    )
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
    val values = remember { SystemTweaksController.STANDARD_SCALES }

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

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(13.dp))
                .background(c.surface2)
                .padding(4.dp)
        ) {
            ScaleOptionRow(values = values, currentScale = currentScale, onSelect = onSelect)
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
