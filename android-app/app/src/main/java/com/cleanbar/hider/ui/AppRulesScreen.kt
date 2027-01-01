package com.cleanbar.hider.ui

import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.service.quicksettings.TileService
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.Locale
import com.cleanbar.hider.service.KeepAliveService
import com.cleanbar.hider.service.StatusBarTileService
import com.cleanbar.hider.shizuku.ImmersiveController
import com.cleanbar.hider.util.AppRulesGlobalMode
import com.cleanbar.hider.util.PreferencesHelper
import com.sachinmandawi.themes.AppThemeMeta
import com.sachinmandawi.themes.AppThemePalette
import com.sachinmandawi.themes.themeScreenWallpaper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val appIconCache = LruCache<String, ImageBitmap>(120)

private data class InstalledApp(
    val label: String,
    val packageName: String
)

@Composable
fun AppRulesScreen(
    onRequestPermission: () -> Unit = {},
    onRefreshStatus: () -> Unit = {},
    onRequestNotificationPermission: () -> Unit = {},
    onBack: () -> Unit,
    onRulesChanged: (Boolean) -> Unit = {},
    backEnabled: Boolean = true
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val c = AppThemePalette
    val meta = AppThemeMeta
    val cardBg = themeCardBg()
    val backdrop = tintedInsetBg()
    val wallpaperMod = if (meta.hasArt) {
        Modifier.themeScreenWallpaper(meta.themeId, backdrop)
    } else {
        Modifier
    }

    var apps by remember { mutableStateOf<List<InstalledApp>?>(null) }
    var query by remember { mutableStateOf("") }
    var rulesEnabled by remember { mutableStateOf(PreferencesHelper.isAppRulesEnabled(context)) }
    var globalMode by remember { mutableStateOf(PreferencesHelper.getAppRulesGlobalMode(context)) }
    var selectedPackages by remember { mutableStateOf(PreferencesHelper.getSelectedAppPackages(context)) }
    var isGlobalHidden by remember { mutableStateOf(PreferencesHelper.isTargetHidden(context)) }
    var isTurningOffGlobal by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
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

    fun syncServiceAndNotify(activeNow: Boolean) {
        onRulesChanged(activeNow)
        if (activeNow) {
            onRequestNotificationPermission()
        }
        KeepAliveService.syncAppRules(context)
    }

    fun toggleMasterEnabled(enabled: Boolean) {
        doVibrate(context)
        rulesEnabled = enabled
        PreferencesHelper.setAppRulesEnabled(context, enabled)
        syncServiceAndNotify(enabled && selectedPackages.isNotEmpty())
        showToast(if (enabled) "App Rules enabled" else "App Rules paused")
    }

    fun switchMode(newMode: AppRulesGlobalMode) {
        if (globalMode == newMode) return
        doVibrate(context)
        globalMode = newMode
        PreferencesHelper.setAppRulesSelection(context, newMode, selectedPackages)
        syncServiceAndNotify(rulesEnabled && selectedPackages.isNotEmpty())
        showToast(
            if (newMode == AppRulesGlobalMode.SELECTED_ONLY) {
                "Hide only in selected apps"
            } else {
                "Hide everywhere except selected apps"
            }
        )
    }

    fun toggleAppSelected(app: InstalledApp, checked: Boolean) {
        doVibrate(context)
        val next = if (checked) {
            selectedPackages + app.packageName
        } else {
            selectedPackages - app.packageName
        }
        selectedPackages = next
        PreferencesHelper.setAppRulesSelection(context, globalMode, next)
        syncServiceAndNotify(rulesEnabled && next.isNotEmpty())
        val toastText = when {
            !checked -> "Removed ${app.label}"
            globalMode == AppRulesGlobalMode.SELECTED_ONLY -> "Will hide in ${app.label}"
            else -> "Will stay visible in ${app.label}"
        }
        showToast(toastText)
    }

    fun clearAllRules() {
        doVibrate(context)
        selectedPackages = emptySet()
        PreferencesHelper.setAppRulesSelection(context, globalMode, emptySet())
        syncServiceAndNotify(false)
        showToast("All app rules cleared")
    }

    fun turnOffGlobalHide() {
        if (isTurningOffGlobal) return
        if (!ensureShizukuReady(context, onRefreshStatus, onRequestPermission, ::showToast)) {
            return
        }
        isTurningOffGlobal = true
        coroutineScope.launch {
            try {
                val res = ImmersiveController.resetToDefault(context)
                if (res.isSuccess) {
                    PreferencesHelper.setTargetHidden(context, false)
                    PreferencesHelper.setPendingTargetHidden(context, null)
                    isGlobalHidden = false
                    updateQsTile()
                    KeepAliveService.syncAppRules(context)
                    showToast("Global Hide turned off")
                } else {
                    PreferencesHelper.setPendingTargetHidden(context, false)
                    KeepAliveService.startWithRetry(
                        context,
                        skipInitialReapply = true,
                        syncAppRules = PreferencesHelper.isAppRulesActive(context)
                    )
                    showToast(res.exceptionOrNull()?.message ?: "Failed to restore status bar")
                }
            } finally {
                isTurningOffGlobal = false
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshStatus()
                isGlobalHidden = PreferencesHelper.isTargetHidden(context)
                rulesEnabled = PreferencesHelper.isAppRulesEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            @Suppress("DEPRECATION")
            val infos = pm.queryIntentActivities(intent, 0)
            val seen = LinkedHashMap<String, InstalledApp>()
            for (info in infos) {
                val pkg = info.activityInfo.packageName
                if (pkg == context.packageName) continue
                val label = info.loadLabel(pm).toString().ifBlank { pkg }
                seen.putIfAbsent(pkg, InstalledApp(label, pkg))
            }
            seen.values.sortedBy { it.label.lowercase(Locale.ROOT) }
        }
        apps = loaded
    }

    val selectedFiltered = remember(apps, query, selectedPackages) {
        val all = apps ?: emptyList()
        val q = query.trim().lowercase(Locale.ROOT)
        all.filter { app ->
            app.packageName in selectedPackages &&
                (q.isEmpty() || app.label.lowercase(Locale.ROOT).contains(q) || app.packageName.lowercase(Locale.ROOT).contains(q))
        }
    }

    val otherFiltered = remember(apps, query, selectedPackages) {
        val all = apps ?: emptyList()
        val q = query.trim().lowercase(Locale.ROOT)
        all.filter { app ->
            app.packageName !in selectedPackages &&
                (q.isEmpty() || app.label.lowercase(Locale.ROOT).contains(q) || app.packageName.lowercase(Locale.ROOT).contains(q))
        }
    }

    val showConflictBanner = rulesEnabled && globalMode == AppRulesGlobalMode.SELECTED_ONLY && isGlobalHidden

    val statusSubtitle = when {
        !rulesEnabled && selectedPackages.isNotEmpty() -> "Paused • ${selectedPackages.size} saved"
        !rulesEnabled -> "Paused"
        selectedPackages.isEmpty() -> "Pick apps below"
        else -> "Active • ${selectedPackages.size} app${if (selectedPackages.size == 1) "" else "s"}"
    }

    val modeHint = if (globalMode == AppRulesGlobalMode.SELECTED_ONLY) {
        "Status bar hides only when selected apps are open."
    } else {
        "Status bar hides everywhere except selected apps."
    }

    BackHandler(enabled = backEnabled) {
        if (showClearDialog) {
            showClearDialog = false
        } else {
            doVibrate(context)
            onBack()
        }
    }

    if (showClearDialog) {
        Dialog(
            onDismissRequest = { showClearDialog = false },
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
                            .border(1.dp, c.coral.copy(alpha = 0.4f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = null,
                            tint = c.coral,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Clear all app rules?",
                        color = c.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "Removes all ${selectedPackages.size} selected app${if (selectedPackages.size == 1) "" else "s"} from App Rules.",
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
                            onClick = { showClearDialog = false },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.surface2,
                                contentColor = c.muted
                            ),
                            border = BorderStroke(1.dp, c.line),
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 40.dp)
                        ) {
                            Text("Cancel", fontSize = 12.sp, maxLines = 1)
                        }

                        Button(
                            onClick = {
                                showClearDialog = false
                                clearAllRules()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.coral,
                                contentColor = readableOn(c.coral)
                            ),
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 40.dp)
                        ) {
                            Text("Clear", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backdrop)
            .then(wallpaperMod)
            .safeDrawingPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Single-line header: ← App Rules  [Clear]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CleanBarCircleBackButton(onBack = onBack)
                Spacer(modifier = Modifier.width(14.dp))
                Text(
                    text = "App Rules",
                    color = c.text,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (selectedPackages.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(iconTintBg(c.coral, c.isDark))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                doVibrate(context)
                                showClearDialog = true
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "Clear",
                            color = c.coral,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
            ) {
                // Conflict warning banner when Global Hide is ON with Selected Only
                if (showConflictBanner) {
                    val onAmber = readableOn(c.amber)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(c.amber.copy(alpha = if (c.isDark) 0.14f else 0.12f))
                            .border(1.dp, c.amber.copy(alpha = 0.42f), RoundedCornerShape(16.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = c.amber,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Global Hide is ON — turn it off to hide only in selected apps.",
                            color = c.text,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.amber)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    enabled = !isTurningOffGlobal
                                ) {
                                    doVibrate(context)
                                    turnOffGlobalHide()
                                }
                                .padding(horizontal = 11.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Turn Off",
                                color = onAmber,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                // Top control card: Enable switch + Segmented Mode + 1-line hint
                CleanBarGroupCard {
                    CleanBarSwitchRow(
                        icon = Icons.Default.Apps,
                        iconBg = if (rulesEnabled && selectedPackages.isNotEmpty()) {
                            iconTintBg(c.accent, c.isDark)
                        } else {
                            c.surface2
                        },
                        iconTint = if (rulesEnabled && selectedPackages.isNotEmpty()) c.accent else c.muted,
                        title = "Enable App Rules",
                        subtitle = statusSubtitle,
                        checked = rulesEnabled,
                        activeTrackColor = c.accent,
                        onCheckedChange = ::toggleMasterEnabled
                    )

                    CleanBarGroupDivider(startPadding = 14.dp)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (rulesEnabled) 1f else 0.45f)
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.bg)
                                .border(1.dp, c.line, RoundedCornerShape(12.dp))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            ModeSegmentChip(
                                label = "Selected Only",
                                selected = globalMode == AppRulesGlobalMode.SELECTED_ONLY,
                                onClick = { switchMode(AppRulesGlobalMode.SELECTED_ONLY) },
                                modifier = Modifier.weight(1f)
                            )
                            ModeSegmentChip(
                                label = "All Except",
                                selected = globalMode == AppRulesGlobalMode.ALL_EXCEPT,
                                onClick = { switchMode(AppRulesGlobalMode.ALL_EXCEPT) },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = modeHint,
                            color = c.muted,
                            fontSize = 11.5.sp,
                            lineHeight = 15.sp,
                            modifier = Modifier.padding(horizontal = 2.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = {
                        Text("Search apps", color = c.muted, fontSize = 13.5.sp)
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = c.muted,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            IconButton(
                                onClick = { query = "" },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear search",
                                    tint = c.muted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    } else {
                        null
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = c.text,
                        unfocusedTextColor = c.text,
                        cursorColor = c.accent,
                        focusedBorderColor = c.accent,
                        unfocusedBorderColor = c.line,
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent
                    )
                )

                Spacer(modifier = Modifier.height(10.dp))
            }

            val currentApps = apps
            when {
                currentApps == null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = c.accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
                selectedFiltered.isEmpty() && otherFiltered.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = 20.dp, vertical = 20.dp),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Text(
                            text = if (query.isBlank()) "No apps found" else "No apps match \"$query\"",
                            color = c.muted,
                            fontSize = 13.sp
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .alpha(if (rulesEnabled) 1f else 0.55f)
                            .padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 28.dp)
                    ) {
                        if (selectedFiltered.isNotEmpty()) {
                            item(key = "header_selected") {
                                CleanBarSectionTitle(title = "Selected (${selectedFiltered.size})")
                            }
                            items(selectedFiltered, key = { "sel_${it.packageName}" }) { app ->
                                AppRuleRow(
                                    app = app,
                                    selected = true,
                                    mode = globalMode,
                                    rulesEnabled = rulesEnabled,
                                    cardBg = cardBg,
                                    onCheckedChange = { checked -> toggleAppSelected(app, checked) }
                                )
                            }
                        }

                        if (otherFiltered.isNotEmpty()) {
                            item(key = "header_other") {
                                if (selectedFiltered.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                }
                                CleanBarSectionTitle(
                                    title = if (selectedFiltered.isNotEmpty()) "Other Apps" else "Apps"
                                )
                            }
                            items(otherFiltered, key = { "other_${it.packageName}" }) { app ->
                                AppRuleRow(
                                    app = app,
                                    selected = false,
                                    mode = globalMode,
                                    rulesEnabled = rulesEnabled,
                                    cardBg = cardBg,
                                    onCheckedChange = { checked -> toggleAppSelected(app, checked) }
                                )
                            }
                        }
                    }
                }
            }
        }

        CleanBarBottomToast(
            message = toastMessage,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp)
        )
    }
}

@Composable
private fun ModeSegmentChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = AppThemePalette
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) c.accent else Color.Transparent)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) c.onAccent else c.muted,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun AppRuleRow(
    app: InstalledApp,
    selected: Boolean,
    mode: AppRulesGlobalMode,
    rulesEnabled: Boolean,
    cardBg: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val c = AppThemePalette

    val appContext = context.applicationContext
    val iconBitmap by produceState<ImageBitmap?>(
        initialValue = appIconCache.get(app.packageName),
        key1 = app.packageName
    ) {
        if (value != null) return@produceState
        value = withContext(Dispatchers.IO) {
            try {
                val drawable = appContext.packageManager.getApplicationIcon(app.packageName)
                val size = 96
                val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                drawable.setBounds(0, 0, size, size)
                drawable.draw(canvas)
                bmp.asImageBitmap().also { appIconCache.put(app.packageName, it) }
            } catch (_: Throwable) {
                null
            }
        }
    }

    val activeColor = if (mode == AppRulesGlobalMode.SELECTED_ONLY) c.coral else c.mint
    val stateText = when (mode) {
        AppRulesGlobalMode.SELECTED_ONLY -> if (selected) "Hidden in this app" else "Visible"
        AppRulesGlobalMode.ALL_EXCEPT -> if (selected) "Visible in this app" else "Hidden"
    }
    val stateColor = when {
        !rulesEnabled -> c.muted
        selected -> activeColor
        else -> c.muted
    }
    val borderColor = if (selected && rulesEnabled) activeColor.copy(alpha = 0.4f) else c.line
    val thumbOnColor = readableOn(activeColor)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch
            ) { onCheckedChange(!selected) }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(c.surface2),
            contentAlignment = Alignment.Center
        ) {
            val bmp = iconBitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = null,
                    modifier = Modifier.size(34.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Apps,
                    contentDescription = null,
                    tint = c.muted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.label,
                color = c.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stateText,
                color = stateColor,
                fontSize = 11.5.sp,
                fontWeight = if (selected && rulesEnabled) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        Switch(
            checked = selected,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = thumbOnColor,
                checkedTrackColor = activeColor,
                uncheckedThumbColor = c.muted,
                uncheckedTrackColor = c.surface2,
                uncheckedBorderColor = c.line
            )
        )
    }
}
