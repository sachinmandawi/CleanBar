package com.cleanbar.hider.ui

import android.content.ComponentName
import android.os.Build
import android.service.quicksettings.TileService
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.DoNotDisturb
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.SwipeDown
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cleanbar.hider.service.KeepAliveService
import com.cleanbar.hider.service.StatusBarTileService
import com.cleanbar.hider.shizuku.ImmersiveController
import com.cleanbar.hider.shizuku.ShizukuManager
import com.cleanbar.hider.util.AppRulesGlobalMode
import com.cleanbar.hider.util.PreferencesHelper
import com.cleanbar.hider.util.ScheduleHelper
import com.cleanbar.hider.util.ScheduleLogic
import com.sachinmandawi.themes.AppThemePalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Calendar
import java.util.Locale

private data class SingleIconItem(
    val slot: String,
    val icon: ImageVector,
    val title: String,
    val subtitle: String
)

private val SINGLE_ICON_ITEMS = listOf(
    SingleIconItem("battery", Icons.Default.BatteryStd, "Battery", "Battery icon"),
    SingleIconItem("clock", Icons.Default.AccessTime, "Clock", "Status bar clock"),
    SingleIconItem("wifi", Icons.Default.Wifi, "Wi-Fi", "Wi-Fi icon"),
    SingleIconItem("mobile", Icons.Default.SignalCellularAlt, "Mobile Signal", "Cellular signal icon"),
    SingleIconItem("vpn", Icons.Default.VpnKey, "VPN", "VPN connection icon"),
    SingleIconItem("airplane", Icons.Default.Flight, "Airplane Mode", "Airplane mode icon"),
    SingleIconItem("hotspot", Icons.Default.WifiTethering, "Hotspot", "Mobile hotspot icon"),
    SingleIconItem("bluetooth", Icons.Default.Bluetooth, "Bluetooth", "Bluetooth icon"),
    SingleIconItem("nfc", Icons.Default.Nfc, "NFC", "NFC icon"),
    SingleIconItem("cast", Icons.Default.Cast, "Cast", "Cast / screen share icon"),
    SingleIconItem("headset", Icons.Default.Headset, "Headset", "Wired headset icon"),
    SingleIconItem("wireless_headset", Icons.Default.BluetoothAudio, "Wireless Headset", "Wireless headset icon"),
    SingleIconItem("location", Icons.Default.LocationOn, "Location", "Location services icon"),
    SingleIconItem("zen", Icons.Default.DoNotDisturb, "Do Not Disturb", "Do Not Disturb icon"),
    SingleIconItem("alarm_clock", Icons.Default.Alarm, "Alarm", "Alarm clock icon"),
    SingleIconItem("volume", Icons.Default.VolumeUp, "Volume", "Volume / mute icon"),
    SingleIconItem("camera", Icons.Default.PhotoCamera, "Camera in Use", "Camera privacy icon"),
    SingleIconItem("micphone", Icons.Default.Mic, "Microphone in Use", "Microphone privacy icon"),
    SingleIconItem("data_saver", Icons.Default.DataUsage, "Data Saver", "Data Saver icon")
)

@Composable
fun StatusBarScreen(
    isShizukuActive: Boolean,
    hasShizukuPermission: Boolean,
    onRequestPermission: () -> Unit,
    onRefreshStatus: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenAppRules: () -> Unit,
    onBack: () -> Unit = {},
    embedded: Boolean = false
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val c = AppThemePalette

    var isHidden by remember { mutableStateOf(PreferencesHelper.isTargetHidden(context)) }
    var isProcessing by remember { mutableStateOf(false) }
    var revealInShade by remember { mutableStateOf(PreferencesHelper.isRevealInShadeEnabled(context)) }
    var showOnLockScreen by remember { mutableStateOf(PreferencesHelper.isShowOnLockScreenEnabled(context)) }
    var isPersistentMode by remember { mutableStateOf(PreferencesHelper.isPersistentModeEnabled(context)) }

    var hideClockGroup by remember { mutableStateOf(PreferencesHelper.isHideClockGroup(context)) }
    var hideSystemIcons by remember { mutableStateOf(PreferencesHelper.isHideSystemIcons(context)) }
    var hideNotificationIcons by remember { mutableStateOf(PreferencesHelper.isHideNotificationIcons(context)) }

    var singleHidden by remember { mutableStateOf(PreferencesHelper.getSingleIconHidden(context)) }
    var singleExpanded by remember { mutableStateOf(PreferencesHelper.isSingleIconExpanded(context)) }
    val singleSupported = remember { PreferencesHelper.isSingleIconHideSupported() }
    val singleIconMutex = remember { Mutex() }
    val resetEpoch by PreferencesHelper.resetEpoch.collectAsState()
    // Slots hidden by other apps/settings (e.g. QuickStar): auto-synced from
    // the real blacklist so the UI reflects the actual hidden state.
    var externalHidden by remember { mutableStateOf<Set<String>>(emptySet()) }
    var externalDialogItem by remember { mutableStateOf<SingleIconItem?>(null) }

    fun refreshExternalHidden() {
        if (!singleSupported) return
        if (!ShizukuManager.hasPermission()) {
            externalHidden = emptySet()
            return
        }
        coroutineScope.launch {
            singleIconMutex.withLock {
                ImmersiveController.currentBlacklistSlots()?.let { externalHidden = it - singleHidden }
            }
        }
    }

    var schedEnabled by remember { mutableStateOf(PreferencesHelper.isScheduleEnabled(context)) }
    var hideHour by remember { mutableIntStateOf(PreferencesHelper.getScheduleHideHour(context)) }
    var hideMinute by remember { mutableIntStateOf(PreferencesHelper.getScheduleHideMinute(context)) }
    var showHour by remember { mutableIntStateOf(PreferencesHelper.getScheduleShowHour(context)) }
    var showMinute by remember { mutableIntStateOf(PreferencesHelper.getScheduleShowMinute(context)) }
    var selectedDays by remember { mutableStateOf(PreferencesHelper.getScheduleDays(context)) }

    var rulesCount by remember { mutableIntStateOf(PreferencesHelper.getSelectedAppPackages(context).size) }
    var rulesEnabled by remember { mutableStateOf(PreferencesHelper.isAppRulesEnabled(context)) }
    var rulesMode by remember { mutableStateOf(PreferencesHelper.getAppRulesGlobalMode(context)) }

    fun reloadFromPrefs() {
        revealInShade = PreferencesHelper.isRevealInShadeEnabled(context)
        showOnLockScreen = PreferencesHelper.isShowOnLockScreenEnabled(context)
        isPersistentMode = PreferencesHelper.isPersistentModeEnabled(context)
        hideClockGroup = PreferencesHelper.isHideClockGroup(context)
        hideSystemIcons = PreferencesHelper.isHideSystemIcons(context)
        hideNotificationIcons = PreferencesHelper.isHideNotificationIcons(context)
        singleHidden = PreferencesHelper.getSingleIconHidden(context)
        singleExpanded = PreferencesHelper.isSingleIconExpanded(context)
        schedEnabled = PreferencesHelper.isScheduleEnabled(context)
        hideHour = PreferencesHelper.getScheduleHideHour(context)
        hideMinute = PreferencesHelper.getScheduleHideMinute(context)
        showHour = PreferencesHelper.getScheduleShowHour(context)
        showMinute = PreferencesHelper.getScheduleShowMinute(context)
        selectedDays = PreferencesHelper.getScheduleDays(context)
        rulesCount = PreferencesHelper.getSelectedAppPackages(context).size
        rulesEnabled = PreferencesHelper.isAppRulesEnabled(context)
        rulesMode = PreferencesHelper.getAppRulesGlobalMode(context)
    }

    LaunchedEffect(resetEpoch) {
        if (resetEpoch > 0) {
            reloadFromPrefs()
            isHidden = PreferencesHelper.isTargetHidden(context)
            refreshExternalHidden()
        }
    }

    var editingTimeTarget by remember { mutableStateOf<String?>(null) } // "hide" | "show" | null
    var toastMessage by remember { mutableStateOf<String?>(null) }
    var toastJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var pendingGroupReapply by remember { mutableStateOf(false) }
    var visibilityGen by remember { mutableIntStateOf(0) }

    fun showToast(msg: String) {
        toastJob?.cancel()
        toastMessage = msg
        toastJob = coroutineScope.launch {
            delay(2400)
            toastMessage = null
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
        val effectiveEnabled = enabled && !(hideHour == showHour && hideMinute == showMinute)
        PreferencesHelper.saveSchedule(
            context = context,
            enabled = effectiveEnabled,
            hideHour = hideHour,
            hideMinute = hideMinute,
            showHour = showHour,
            showMinute = showMinute,
            daysOfWeek = selectedDays
        )
        if (effectiveEnabled) {
            ScheduleHelper.scheduleDaily(context)
        } else {
            PreferencesHelper.setPendingTargetHidden(context, null)
            ScheduleHelper.cancelDaily(context)
        }
    }

    /**
     * When the daily schedule is switched on while the current time already falls
     * inside the hide window, apply the hide immediately instead of waiting for
     * the next hide alarm (which could be days away). Quiet: silently skips
     * when Shizuku is unavailable — the alarms will still fire later.
     */
    fun enforceScheduleOnEnable() {
        if (isProcessing || isHidden) return
        val inWindow = ScheduleLogic.isWithinHideWindow(
            hideHour = hideHour,
            hideMinute = hideMinute,
            showHour = showHour,
            showMinute = showMinute,
            daysOfWeek = selectedDays,
            nowMillis = System.currentTimeMillis()
        )
        if (!inWindow) return
        if (!PreferencesHelper.hasAnyHiddenGroup(context)) return
        if (!ShizukuManager.hasPermission()) return

        isProcessing = true
        coroutineScope.launch {
            try {
                val prevHidden = PreferencesHelper.isTargetHidden(context)
                PreferencesHelper.setTargetHidden(context, true)
                val res = ImmersiveController.hideStatusBar(
                    context = context,
                    resetFirst = PreferencesHelper.isOemClockGuardEnabled(context)
                )
                if (res.isSuccess) {
                    val anyGroup = PreferencesHelper.hasAnyHiddenGroup(context)
                    isHidden = anyGroup
                    PreferencesHelper.setTargetHidden(context, anyGroup)
                    PreferencesHelper.setPendingTargetHidden(context, null)
                    if (anyGroup && PreferencesHelper.shouldKeepAlive(context)) {
                        onRequestNotificationPermission()
                        if (!KeepAliveService.startWithRetry(
                                context,
                                skipInitialReapply = true,
                                syncAppRules = PreferencesHelper.isAppRulesActive(context)
                            )
                        ) {
                            PreferencesHelper.setPendingTargetHidden(context, true)
                        }
                    } else if (!anyGroup) {
                        KeepAliveService.stopIfNotNeeded(context, markVisible = true)
                    }
                    updateQsTile()
                } else {
                    PreferencesHelper.setTargetHidden(context, prevHidden)
                    PreferencesHelper.setPendingTargetHidden(context, true)
                    KeepAliveService.startWithRetry(
                        context,
                        skipInitialReapply = true,
                        syncAppRules = PreferencesHelper.isAppRulesActive(context)
                    )
                }
            } finally {
                isProcessing = false
            }
        }
    }

    /**
     * Applies the current visibility target: full hide/show from the master
     * switch, or a quiet re-apply after an icon-group toggle changes.
     */
    fun applyVisibility(wantHidden: Boolean, announce: Boolean = true, successToast: String? = null) {
        if (isProcessing) {
            if (wantHidden) pendingGroupReapply = true
            return
        }
        if (!ensureShizukuReady(context, onRefreshStatus, onRequestPermission, ::showToast)) {
            return
        }
        isProcessing = true
        visibilityGen++
        coroutineScope.launch {
            try {
                val prevHidden = PreferencesHelper.isTargetHidden(context)
                if (wantHidden) {
                    PreferencesHelper.setTargetHidden(context, true)
                    val res = ImmersiveController.hideStatusBar(
                        context = context,
                        resetFirst = PreferencesHelper.isOemClockGuardEnabled(context)
                    )
                    if (res.isSuccess) {
                        // Effective state follows the icon groups: turning every
                        // group off means nothing is hidden anymore.
                        val anyGroup = PreferencesHelper.hasAnyHiddenGroup(context)
                        isHidden = anyGroup
                        PreferencesHelper.setTargetHidden(context, anyGroup)
                        PreferencesHelper.setPendingTargetHidden(context, null)
                        if (anyGroup) {
                            if (PreferencesHelper.shouldKeepAlive(context)) {
                                onRequestNotificationPermission()
                                if (!KeepAliveService.startWithRetry(
                                        context,
                                        skipInitialReapply = true,
                                        syncAppRules = PreferencesHelper.isAppRulesActive(context)
                                    )
                                ) {
                                    PreferencesHelper.setPendingTargetHidden(context, true)
                                }
                            }
                            if (successToast != null) showToast(successToast)
                            else if (announce) showToast("Status bar hidden")
                        } else {
                            KeepAliveService.stopIfNotNeeded(context, markVisible = true)
                            showToast("Status bar visible")
                        }
                    } else {
                        PreferencesHelper.setTargetHidden(context, prevHidden)
                        PreferencesHelper.setPendingTargetHidden(context, true)
                        KeepAliveService.startWithRetry(
                            context,
                            skipInitialReapply = true,
                            syncAppRules = PreferencesHelper.isAppRulesActive(context)
                        )
                        showToast(res.exceptionOrNull()?.message ?: "Failed to hide")
                    }
                } else {
                    PreferencesHelper.setTargetHidden(context, false)
                    val res = ImmersiveController.resetToDefault(context)
                    if (res.isSuccess) {
                        PreferencesHelper.setPendingTargetHidden(context, null)
                        KeepAliveService.stopIfNotNeeded(context, markVisible = true)
                        isHidden = false
                        showToast("Status bar visible")
                    } else {
                        PreferencesHelper.setTargetHidden(context, prevHidden)
                        PreferencesHelper.setPendingTargetHidden(context, false)
                        KeepAliveService.startWithRetry(
                            context,
                            skipInitialReapply = true,
                            syncAppRules = PreferencesHelper.isAppRulesActive(context)
                        )
                        showToast(res.exceptionOrNull()?.message ?: "Failed to restore")
                    }
                }
                updateQsTile()
            } finally {
                isProcessing = false
                if (pendingGroupReapply) {
                    pendingGroupReapply = false
                    applyVisibility(wantHidden = true, announce = false)
                }
            }
        }
    }

    fun onSingleIconToggled(item: SingleIconItem, hide: Boolean) {
        if (!singleSupported) return
        // Trying to SHOW an icon another app hid: CleanBar must not silently
        // fail. Ask via dialog (Open that app / Take control for this icon).
        if (!hide && item.slot in externalHidden && item.slot !in singleHidden) {
            doVibrate(context)
            externalDialogItem = item
            return
        }
        doVibrate(context)
        if (!ensureShizukuReady(context, onRefreshStatus, onRequestPermission, ::showToast)) {
            return
        }
        coroutineScope.launch {
            singleIconMutex.withLock {
                val hadSlot = item.slot in PreferencesHelper.getSingleIconHidden(context)
                PreferencesHelper.setSingleIconHiddenSlot(context, item.slot, hide)
                singleHidden = PreferencesHelper.getSingleIconHidden(context)
                val res = ImmersiveController.applySingleIconBlacklist(context)
                if (res.isFailure) {
                    PreferencesHelper.setSingleIconHiddenSlot(context, item.slot, hadSlot)
                    singleHidden = PreferencesHelper.getSingleIconHidden(context)
                    showToast(res.exceptionOrNull()?.message ?: "Failed to apply icon setting")
                } else {
                    showToast(if (hide) "${item.title} hidden" else "${item.title} visible")
                }
                refreshExternalHidden()
            }
        }
    }

    fun onIconGroupChanged() {
        if (isHidden) {
            applyVisibility(true, announce = false, successToast = "Icons updated")
            return
        }
        val appRulesOn = rulesEnabled && rulesCount > 0
        val msg = when {
            schedEnabled && appRulesOn -> "Saved • Applies in Schedule & App Rules"
            schedEnabled -> "Saved • Applies in Daily Schedule"
            appRulesOn -> "Saved • Applies in App Rules"
            else -> "Saved • Turn on Global Hide to apply"
        }
        showToast(msg)
    }

    LaunchedEffect(hasShizukuPermission, isShizukuActive) {
        if (!isProcessing) {
            val liveHidden = if (PreferencesHelper.isAppRulesActive(context)) {
                PreferencesHelper.isTargetHidden(context)
            } else {
                ImmersiveController.isCurrentlyHidden(context)
            }
            if (!isProcessing && isHidden != liveHidden) isHidden = liveHidden
        }
        refreshExternalHidden()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshStatus()
                reloadFromPrefs()
                refreshExternalHidden()
                coroutineScope.launch {
                    val genBefore = visibilityGen
                    if (!isProcessing) {
                        val liveHidden = if (PreferencesHelper.isAppRulesActive(context)) {
                            PreferencesHelper.isTargetHidden(context)
                        } else {
                            ImmersiveController.isCurrentlyHidden(context)
                        }
                        if (!isProcessing && visibilityGen == genBefore && isHidden != liveHidden) {
                            isHidden = liveHidden
                        }
                    }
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

    if (editingTimeTarget != null) {
        val isHide = editingTimeTarget == "hide"
        ModernTimeInputDialog(
            title = if (isHide) "Hide Time" else "Show Time",
            initialHour24 = if (isHide) hideHour else showHour,
            initialMinute = if (isHide) hideMinute else showMinute,
            onDismiss = { editingTimeTarget = null },
            onConfirm = { newHour24, newMinute ->
                if (isHide) {
                    hideHour = newHour24
                    hideMinute = newMinute
                } else {
                    showHour = newHour24
                    showMinute = newMinute
                }
                if (hideHour == showHour && hideMinute == showMinute) {
                    schedEnabled = false
                    persistSchedule(false)
                    showToast("Hide and Show times must differ")
                } else {
                    persistSchedule(true)
                    if (schedEnabled) enforceScheduleOnEnable()
                }
                editingTimeTarget = null
            }
        )
    }

    // External-hide dialog: the icon is hidden by another app/setting, and
    // the blacklist carries no owner info, so wording stays generic. The
    // Good Lock shortcut only appears when that app is actually installed.
    val extItem = externalDialogItem
    if (extItem != null) {
        val goodLockIntent = remember(extItem) {
            try {
                context.packageManager.getLaunchIntentForPackage("com.samsung.android.goodlock")
            } catch (_: Throwable) {
                null
            }
        }
        val takeControl: () -> Unit = {
            externalDialogItem = null
            if (ensureShizukuReady(context, onRefreshStatus, onRequestPermission, ::showToast)) {
                coroutineScope.launch {
                    singleIconMutex.withLock {
                        val res = ImmersiveController.forceRemoveBlacklistSlot(context, extItem.slot)
                        if (res.isSuccess) {
                            showToast("${extItem.title} visible")
                        } else {
                            showToast(res.exceptionOrNull()?.message ?: "Failed to show ${extItem.title}")
                        }
                        refreshExternalHidden()
                    }
                }
            }
        }
        Dialog(
            onDismissRequest = { externalDialogItem = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 256.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(c.surface)
                    .border(1.dp, c.line, RoundedCornerShape(18.dp))
                    .padding(14.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "${extItem.title} is hidden by another app",
                        color = c.text,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 17.5.sp
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "CleanBar didn't hide this icon — another app or system setting did (for example QuickStar), and Android doesn't record which one. CleanBar won't change another app's setting on its own.\n\nOpen that app to change it there, or take control of just this icon in CleanBar.",
                        color = c.muted,
                        fontSize = 10.5.sp,
                        lineHeight = 14.5.sp
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    if (goodLockIntent != null) {
                        Button(
                            onClick = {
                                externalDialogItem = null
                                try {
                                    context.startActivity(goodLockIntent)
                                } catch (_: Throwable) {
                                    showToast("Could not open Good Lock")
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.accent,
                                contentColor = c.onAccent
                            ),
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(32.dp)
                        ) {
                            Text("Open Good Lock", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Button(
                            onClick = { externalDialogItem = null },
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
                            onClick = takeControl,
                            colors = if (goodLockIntent != null) {
                                ButtonDefaults.buttonColors(
                                    containerColor = c.surface2,
                                    contentColor = c.text
                                )
                            } else {
                                ButtonDefaults.buttonColors(
                                    containerColor = c.accent,
                                    contentColor = c.onAccent
                                )
                            },
                            border = if (goodLockIntent != null) BorderStroke(1.dp, c.line) else null,
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1.15f)
                                .height(32.dp)
                        ) {
                            Text("Take control", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    CleanBarSubpageScaffold(
        title = "Status Bar",
        onBack = onBack,
        toastMessage = toastMessage,
        embedded = embedded,
        onSystemBack = {
            if (editingTimeTarget != null) {
                editingTimeTarget = null
            } else {
                doVibrate(context)
                onBack()
            }
        }
    ) {
        // Card 1: Global Hide + nested icon group tray + Show Clock on Pull
        CleanBarGroupCard {
            CleanBarSwitchRow(
                icon = if (isHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                iconBg = if (isHidden) iconTintBg(c.coral, c.isDark) else c.surface2,
                iconTint = if (isHidden) c.coral else c.muted,
                title = "Global Hide Status Bar",
                checked = isHidden,
                activeTrackColor = c.coral,
                onCheckedChange = { wantHide ->
                    if (isProcessing) return@CleanBarSwitchRow
                    doVibrate(context)
                    if (wantHide && !PreferencesHelper.hasAnyHiddenGroup(context)) {
                        showToast("Select at least one icon to hide")
                        return@CleanBarSwitchRow
                    }
                    applyVisibility(wantHide)
                }
            )

            // Nested child icon-group toggles in soft tinted tray under Global Hide
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.surface2)
                    .height(IntrinsicSize.Min)
                    .padding(start = 12.dp, end = 10.dp, top = 4.dp, bottom = 4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .fillMaxHeight()
                        .padding(vertical = 10.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(if (isHidden) c.coral.copy(alpha = 0.55f) else c.line)
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 10.dp)
                        .alpha(if (isHidden) 1f else 0.48f)
                ) {
                    NestedIconGroupRow(
                        icon = Icons.Default.Schedule,
                        iconBg = if (hideClockGroup) iconTintBg(c.coral, c.isDark) else c.surface,
                        iconTint = if (hideClockGroup) c.coral else c.muted,
                        title = "Hide Clock",
                        subtitle = "Status bar clock",
                        checked = hideClockGroup,
                        onCheckedChange = { enabled ->
                            doVibrate(context)
                            hideClockGroup = enabled
                            PreferencesHelper.setHideClockGroup(context, enabled)
                            onIconGroupChanged()
                        }
                    )

                    HorizontalDivider(
                        color = c.lineSoft,
                        thickness = 0.7.dp,
                        modifier = Modifier.padding(start = 42.dp)
                    )

                    NestedIconGroupRow(
                        icon = Icons.Default.Wifi,
                        iconBg = if (hideSystemIcons) iconTintBg(c.coral, c.isDark) else c.surface,
                        iconTint = if (hideSystemIcons) c.coral else c.muted,
                        title = "Hide System Icons",
                        subtitle = "Wi-Fi, signal, battery & more",
                        checked = hideSystemIcons,
                        onCheckedChange = { enabled ->
                            doVibrate(context)
                            hideSystemIcons = enabled
                            PreferencesHelper.setHideSystemIcons(context, enabled)
                            onIconGroupChanged()
                        }
                    )

                    HorizontalDivider(
                        color = c.lineSoft,
                        thickness = 0.7.dp,
                        modifier = Modifier.padding(start = 42.dp)
                    )

                    NestedIconGroupRow(
                        icon = Icons.Default.Notifications,
                        iconBg = if (hideNotificationIcons) iconTintBg(c.coral, c.isDark) else c.surface,
                        iconTint = if (hideNotificationIcons) c.coral else c.muted,
                        title = "Hide Notifications",
                        subtitle = "App notification icons",
                        checked = hideNotificationIcons,
                        onCheckedChange = { enabled ->
                            doVibrate(context)
                            hideNotificationIcons = enabled
                            PreferencesHelper.setHideNotificationIcons(context, enabled)
                            onIconGroupChanged()
                        }
                    )
                }
            }

            CleanBarGroupDivider(startPadding = 14.dp)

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
                    if (enabled) {
                        if (!isPersistentMode) {
                            isPersistentMode = true
                            PreferencesHelper.setPersistentModeEnabled(context, true)
                            onRequestNotificationPermission()
                        }
                        // Hoisted out of the !isPersistentMode guard: enabling
                        // reveal while Auto-Reapply is already on must still
                        // (re)start a dead watcher service.
                        if (PreferencesHelper.shouldKeepAlive(context)) {
                            KeepAliveService.startWithRetry(
                                context,
                                skipInitialReapply = true,
                                syncAppRules = PreferencesHelper.isAppRulesActive(context)
                            )
                        }
                    }
                    showToast(if (enabled) "Clock reveal enabled" else "Clock reveal disabled")
                }
            )

            CleanBarGroupDivider(startPadding = 14.dp)

            CleanBarSwitchRow(
                icon = Icons.Default.Lock,
                iconBg = if (showOnLockScreen) iconTintBg(c.accent, c.isDark) else c.surface2,
                iconTint = if (showOnLockScreen) c.accent else c.muted,
                title = "Show on Lock Screen",
                checked = showOnLockScreen,
                onCheckedChange = { enabled ->
                    doVibrate(context)
                    showOnLockScreen = enabled
                    PreferencesHelper.setShowOnLockScreenEnabled(context, enabled)
                    if (enabled) {
                        if (!isPersistentMode && !PreferencesHelper.isAppRulesActive(context)) {
                            isPersistentMode = true
                            PreferencesHelper.setPersistentModeEnabled(context, true)
                            onRequestNotificationPermission()
                        }
                        if (PreferencesHelper.shouldKeepAlive(context)) {
                            KeepAliveService.startWithRetry(
                                context,
                                skipInitialReapply = true,
                                syncAppRules = PreferencesHelper.isAppRulesActive(context)
                            )
                        }
                    }
                    showToast(
                        if (enabled) "Status bar shown on lock screen"
                        else "Lock screen reveal disabled"
                    )
                }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Individual Icons card (separate card below Global Hide; rows reuse
        // NestedIconGroupRow so they look identical to the group toggles above)
        CleanBarGroupCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        doVibrate(context)
                        singleExpanded = !singleExpanded
                        PreferencesHelper.setSingleIconExpanded(context, singleExpanded)
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (singleHidden.isNotEmpty()) iconTintBg(c.coral, c.isDark) else c.surface2
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Apps,
                        contentDescription = null,
                        tint = if (singleHidden.isNotEmpty()) c.coral else c.muted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Individual Icons",
                        color = c.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (!singleSupported) {
                            "Not supported on this ROM"
                        } else {
                            "${singleHidden.size} of ${SINGLE_ICON_ITEMS.size} hidden"
                        },
                        color = if (!singleSupported) c.amber else c.muted,
                        fontSize = 11.5.sp,
                        lineHeight = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (singleExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (singleExpanded) "Collapse" else "Expand",
                    tint = c.muted,
                    modifier = Modifier.size(20.dp)
                )
            }

            if (!singleSupported) {
                Text(
                    text = "Single-icon hide uses Android's icon blacklist, which this ROM ignores. It works on Samsung (One UI) and Pixel.",
                    color = c.muted,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    modifier = Modifier.padding(start = 62.dp, end = 14.dp, bottom = 12.dp)
                )
            }

            if (singleExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .alpha(if (singleSupported) 1f else 0.48f)
                ) {
                    SINGLE_ICON_ITEMS.forEachIndexed { index, item ->
                        if (index > 0) {
                            HorizontalDivider(
                                color = c.lineSoft,
                                thickness = 0.7.dp,
                                modifier = Modifier.padding(start = 42.dp)
                            )
                        }
                        val ownHidden = item.slot in singleHidden
                        val extHidden = item.slot in externalHidden && !ownHidden
                        val hidden = ownHidden || extHidden
                        NestedIconGroupRow(
                            icon = item.icon,
                            iconBg = if (hidden) iconTintBg(c.coral, c.isDark) else c.surface,
                            iconTint = if (hidden) c.coral else c.muted,
                            title = item.title,
                            subtitle = if (extHidden) "Hidden by another app" else item.subtitle,
                            checked = hidden,
                            onCheckedChange = { enabled ->
                                onSingleIconToggled(item, enabled)
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Card 2: Auto-Reapply on Unlock
        CleanBarGroupCard {
            CleanBarSwitchRow(
                icon = Icons.Default.Shield,
                iconBg = if (isPersistentMode) iconTintBg(c.mint, c.isDark) else c.surface2,
                iconTint = if (isPersistentMode) c.mint else c.muted,
                title = "Auto-Reapply on Unlock",
                checked = isPersistentMode,
                activeTrackColor = c.mint,
                onCheckedChange = { enabled ->
                    doVibrate(context)
                    isPersistentMode = enabled
                    PreferencesHelper.setPersistentModeEnabled(context, enabled)
                    if (enabled) {
                        onRequestNotificationPermission()
                        if (PreferencesHelper.shouldKeepAlive(context)) {
                            KeepAliveService.startWithRetry(
                                context,
                                skipInitialReapply = true,
                                syncAppRules = PreferencesHelper.isAppRulesActive(context)
                            )
                        }
                        showToast("Auto-Reapply enabled")
                    } else {
                        KeepAliveService.stopIfNotNeeded(context, markVisible = false)
                        showToast("Auto-Reapply disabled")
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Card 3: Daily Schedule (separate card)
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
                    if (enabled && hideHour == showHour && hideMinute == showMinute) {
                        schedEnabled = false
                        persistSchedule(false)
                        showToast("Hide and Show times must differ")
                        return@CleanBarSwitchRow
                    }
                    schedEnabled = enabled
                    persistSchedule(enabled)
                    if (enabled) enforceScheduleOnEnable()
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
                                .background(c.surface2)
                                .clickable {
                                    doVibrate(context)
                                    editingTimeTarget = "hide"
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
                                .background(c.surface2)
                                .clickable {
                                    doVibrate(context)
                                    editingTimeTarget = "show"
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
                                    .background(if (active) c.accent else c.surface2)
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

        Spacer(modifier = Modifier.height(12.dp))

        // Card 4: App Rules (separate card)
        CleanBarGroupCard {
            val rulesSubtitle = when {
                rulesCount == 0 -> null
                !rulesEnabled -> "$rulesCount saved"
                rulesMode == AppRulesGlobalMode.ALL_EXCEPT -> "All except $rulesCount"
                else -> "Selected only"
            }
            val rulesBadge = when {
                rulesCount == 0 -> null
                !rulesEnabled -> "Paused"
                else -> rulesCount.toString()
            }
            CleanBarActionRow(
                icon = Icons.Default.Apps,
                iconBg = if (rulesCount > 0 && rulesEnabled) iconTintBg(c.accent, c.isDark) else c.surface2,
                iconTint = if (rulesCount > 0 && rulesEnabled) c.accent else c.muted,
                title = "App Rules",
                subtitle = rulesSubtitle,
                badgeText = rulesBadge,
                badgeTint = if (rulesEnabled) c.accent else c.muted,
                showChevron = true,
                onClick = {
                    doVibrate(context)
                    onOpenAppRules()
                }
            )
        }
    }
}

@Composable
private fun NestedIconGroupRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val c = AppThemePalette
    val thumbOnColor = readableOn(c.coral)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch
            ) { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(15.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column {
                Text(
                    text = title,
                    color = c.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = c.muted,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Switch(
            checked = checked,
            onCheckedChange = null,
            modifier = Modifier.scale(0.84f),
            colors = SwitchDefaults.colors(
                checkedThumbColor = thumbOnColor,
                checkedTrackColor = c.coral,
                uncheckedThumbColor = c.muted,
                uncheckedTrackColor = c.surface2,
                uncheckedBorderColor = c.line
            )
        )
    }
}

@Composable
private fun ModernTimeInputDialog(
    title: String,
    initialHour24: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (hour24: Int, minute: Int) -> Unit
) {
    val c = AppThemePalette
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val minuteFocusRequester = remember { FocusRequester() }
    val initial = remember(initialHour24, initialMinute) {
        ScheduleLogic.to12HourParts(initialHour24, initialMinute)
    }

    var hourText by remember(initialHour24, initialMinute) {
        mutableStateOf(String.format(Locale.US, "%02d", initial.hour12))
    }
    var minuteText by remember(initialHour24, initialMinute) {
        mutableStateOf(String.format(Locale.US, "%02d", initial.minute))
    }
    var isPm by remember(initialHour24, initialMinute) { mutableStateOf(initial.isPm) }
    var hourFocused by remember { mutableStateOf(false) }
    var minFocused by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    fun submitTime() {
        val h12 = hourText.toIntOrNull()
        val m = minuteText.toIntOrNull()
        when {
            h12 == null || h12 !in 1..12 -> {
                errorText = "Enter hour between 1 and 12"
            }
            m == null || m !in 0..59 -> {
                errorText = "Enter minute between 00 and 59"
            }
            else -> {
                keyboardController?.hide()
                doVibrate(context)
                onConfirm(ScheduleLogic.to24Hour(h12, isPm), m)
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 248.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(c.surface)
                .border(1.dp, c.line, RoundedCornerShape(18.dp))
                .padding(14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = title,
                    color = c.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    // Hour Input
                    TimeDigitBox(
                        value = hourText,
                        label = "HR",
                        focused = hourFocused,
                        imeAction = ImeAction.Next,
                        keyboardActions = KeyboardActions(
                            onNext = { minuteFocusRequester.requestFocus() }
                        ),
                        onFocusChange = { hourFocused = it },
                        onValueChange = { raw ->
                            hourText = raw.filter { it.isDigit() }.take(2)
                            errorText = null
                        },
                        modifier = Modifier.weight(1f)
                    )

                    Text(
                        text = ":",
                        color = c.text,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .padding(horizontal = 6.dp)
                            .padding(bottom = 15.dp)
                    )

                    // Minute Input
                    TimeDigitBox(
                        value = minuteText,
                        label = "MIN",
                        focused = minFocused,
                        imeAction = ImeAction.Done,
                        keyboardActions = KeyboardActions(
                            onDone = { submitTime() }
                        ),
                        onFocusChange = { minFocused = it },
                        onValueChange = { raw ->
                            minuteText = raw.filter { it.isDigit() }.take(2)
                            errorText = null
                        },
                        modifier = Modifier
                            .weight(1f),
                        fieldModifier = Modifier.focusRequester(minuteFocusRequester)
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    // AM / PM Selector
                    Column(
                        modifier = Modifier
                            .padding(bottom = 15.dp)
                            .width(48.dp)
                            .height(52.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.bg)
                            .border(1.dp, c.line, RoundedCornerShape(10.dp))
                            .padding(2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        PeriodChip(
                            label = "AM",
                            selected = !isPm,
                            onClick = {
                                doVibrate(context)
                                isPm = false
                            },
                            modifier = Modifier.weight(1f)
                        )
                        PeriodChip(
                            label = "PM",
                            selected = isPm,
                            onClick = {
                                doVibrate(context)
                                isPm = true
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (errorText != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = errorText!!,
                        color = c.coral,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Button(
                        onClick = onDismiss,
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
                        onClick = { submitTime() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.accent,
                            contentColor = c.onAccent
                        ),
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1.15f)
                            .height(32.dp)
                    ) {
                        Text("Set", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeDigitBox(
    value: String,
    label: String,
    focused: Boolean,
    imeAction: ImeAction,
    keyboardActions: KeyboardActions,
    onFocusChange: (Boolean) -> Unit,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    fieldModifier: Modifier = Modifier
) {
    val c = AppThemePalette
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (focused) iconTintBg(c.accent, c.isDark) else c.bg)
                .border(
                    width = if (focused) 1.5.dp else 1.dp,
                    color = if (focused) c.accent else c.line,
                    shape = RoundedCornerShape(12.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = if (focused) c.accent else c.text,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                ),
                cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = imeAction
                ),
                keyboardActions = keyboardActions,
                modifier = fieldModifier
                    .fillMaxWidth()
                    .onFocusChanged { onFocusChange(it.isFocused) }
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            color = c.muted,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.5.sp
        )
    }
}

@Composable
private fun PeriodChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = AppThemePalette
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) c.accent else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) c.onAccent else c.muted,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
