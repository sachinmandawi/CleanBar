package com.cleanbar.hider.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cleanbar.hider.util.AppRuleMode
import com.cleanbar.hider.util.PreferencesHelper
import com.sachinmandawi.themes.AppThemeMeta
import com.sachinmandawi.themes.AppThemePalette
import com.sachinmandawi.themes.themeScreenWallpaper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class InstalledApp(
    val label: String,
    val packageName: String
)

private enum class AppRuleFilter(val label: String) {
    ALL("All"),
    HIDE("Hide"),
    SHOW("Show"),
    NONE("No rule")
}

@Composable
fun AppRulesScreen(
    onBack: () -> Unit,
    onRulesChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val c = AppThemePalette
    val meta = AppThemeMeta
    val cardBg = if (meta.hasArt) c.surface.copy(alpha = 0.88f) else c.surface
    val wallpaperMod = if (meta.hasArt) {
        Modifier.themeScreenWallpaper(meta.themeId, c.bg)
    } else {
        Modifier
    }

    var apps by remember { mutableStateOf<List<InstalledApp>?>(null) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(AppRuleFilter.ALL) }
    var rules by remember { mutableStateOf(PreferencesHelper.getAppRules(context)) }
    var toastMessage by remember { mutableStateOf<String?>(null) }

    fun showToast(msg: String) {
        toastMessage = msg
        coroutineScope.launch {
            delay(2000)
            if (toastMessage == msg) toastMessage = null
        }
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
            seen.values.sortedBy { it.label.lowercase() }
        }
        apps = loaded
    }

    fun toggleRule(app: InstalledApp, mode: AppRuleMode) {
        val next = if (rules[app.packageName] == mode) null else mode
        PreferencesHelper.setAppRule(context, app.packageName, next)
        rules = PreferencesHelper.getAppRules(context)
        onRulesChanged(rules.isNotEmpty())
        // The per-app watcher lives in KeepAliveService, so make sure it is
        // running while any rule exists (even if Auto-Reapply is off).
        val keepService = rules.isNotEmpty() ||
            PreferencesHelper.isPersistentModeEnabled(context) ||
            PreferencesHelper.isTargetHidden(context)
        if (keepService) {
            com.cleanbar.hider.service.KeepAliveService.start(context, skipInitialReapply = true)
        } else {
            com.cleanbar.hider.service.KeepAliveService.stop(context, markVisible = false)
        }
        doVibrate(context)
        showToast(
            when {
                next == null -> "Rule removed"
                next == AppRuleMode.HIDE -> "Hide in ${app.label}"
                else -> "Show in ${app.label}"
            }
        )
    }

    val hideCount = rules.values.count { it == AppRuleMode.HIDE }
    val showCount = rules.values.count { it == AppRuleMode.SHOW }

    val filtered = remember(apps, query, filter, rules) {
        val all = apps ?: emptyList()
        val q = query.trim().lowercase()
        val searched = if (q.isEmpty()) all else all.filter {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
        when (filter) {
            AppRuleFilter.ALL -> searched
            AppRuleFilter.HIDE -> searched.filter { rules[it.packageName] == AppRuleMode.HIDE }
            AppRuleFilter.SHOW -> searched.filter { rules[it.packageName] == AppRuleMode.SHOW }
            AppRuleFilter.NONE -> searched.filter { rules[it.packageName] == null }
        }
    }

    androidx.activity.compose.BackHandler(enabled = true) {
        doVibrate(context)
        onBack()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .then(wallpaperMod)
            .safeDrawingPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(cardBg)
                        .border(1.dp, c.line, CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            doVibrate(context)
                            onBack()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = c.text,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Text(
                    text = "App Rules",
                    color = c.text,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
            ) {
                Text(
                    text = "Pick apps where CleanBar hides the status bar, or forces it visible. Rules apply automatically while the app is open.",
                    color = c.muted,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp
                )

                Spacer(modifier = Modifier.height(4.dp))

                if (rules.isNotEmpty()) {
                    Text(
                        text = "$hideCount to hide \u2022 $showCount to show",
                        color = c.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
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

                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(AppRuleFilter.entries) { option ->
                        val selected = filter == option
                        val count = when (option) {
                            AppRuleFilter.ALL -> apps?.size ?: 0
                            AppRuleFilter.HIDE -> hideCount
                            AppRuleFilter.SHOW -> showCount
                            AppRuleFilter.NONE -> (apps?.size ?: 0) - hideCount - showCount
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) c.accent else c.surface2)
                                .border(1.dp, if (selected) c.accent else c.line, RoundedCornerShape(10.dp))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    doVibrate(context)
                                    filter = option
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "${option.label} $count",
                                color = if (selected) c.onAccent else c.muted,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
            }

            val currentApps = apps
            if (currentApps == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = c.accent, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                }
            } else if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Text(
                        text = if (query.isBlank()) "No apps found" else "No apps match \"$query\"",
                        color = c.muted,
                        fontSize = 13.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)
                ) {
                    items(filtered, key = { it.packageName }) { app ->
                        AppRuleRow(
                            app = app,
                            mode = rules[app.packageName],
                            cardBg = cardBg,
                            onToggle = { mode -> toggleRule(app, mode) }
                        )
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
private fun AppRuleRow(
    app: InstalledApp,
    mode: AppRuleMode?,
    cardBg: Color,
    onToggle: (AppRuleMode) -> Unit
) {
    val context = LocalContext.current
    val c = AppThemePalette

    val iconBitmap = remember(app.packageName) {
        try {
            val drawable = context.packageManager.getApplicationIcon(app.packageName)
            val size = 96
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(canvas)
            bmp.asImageBitmap()
        } catch (_: Throwable) {
            null
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(1.dp, c.line, RoundedCornerShape(16.dp))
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
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap,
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
                text = app.packageName,
                color = c.muted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        RuleChip(
            label = "Hide",
            selected = mode == AppRuleMode.HIDE,
            selectedColor = c.coral,
            onClick = { onToggle(AppRuleMode.HIDE) }
        )
        Spacer(modifier = Modifier.width(6.dp))
        RuleChip(
            label = "Show",
            selected = mode == AppRuleMode.SHOW,
            selectedColor = c.mint,
            onClick = { onToggle(AppRuleMode.SHOW) }
        )
    }
}

@Composable
private fun RuleChip(
    label: String,
    selected: Boolean,
    selectedColor: Color,
    onClick: () -> Unit
) {
    val c = AppThemePalette
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) selectedColor else c.surface2)
            .border(1.dp, if (selected) selectedColor else c.line, RoundedCornerShape(10.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() }
            .padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else c.muted,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
