package com.cleanbar.hider.ui

import android.content.ComponentName
import android.os.Build
import android.service.quicksettings.TileService
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Upload
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.cleanbar.hider.service.KeepAliveService
import com.cleanbar.hider.service.StatusBarTileService
import com.cleanbar.hider.shizuku.ImmersiveController
import com.cleanbar.hider.shizuku.SystemTweaksController
import com.cleanbar.hider.util.PreferencesHelper
import com.cleanbar.hider.util.ScheduleHelper
import com.cleanbar.hider.util.UpdateNotificationHelper
import com.sachinmandawi.themes.AppThemePalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BackupScreen(
    onBack: () -> Unit,
    onSettingsImported: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val c = AppThemePalette

    var toastMessage by remember { mutableStateOf<String?>(null) }
    var isBusy by remember { mutableStateOf(false) }

    fun showToast(msg: String) {
        toastMessage = msg
        coroutineScope.launch {
            delay(2500)
            if (toastMessage == msg) toastMessage = null
        }
    }

    val exportSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null && !isBusy) {
            isBusy = true
            coroutineScope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        val json = PreferencesHelper.exportSettingsJson(context)
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray())
                        } ?: error("Could not open file")
                    }
                }
                isBusy = false
                res.onSuccess {
                    showToast("Settings exported")
                }.onFailure { err ->
                    showToast("Export failed: ${err.message ?: "Unknown error"}")
                }
            }
        }
    }

    val importSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && !isBusy) {
            isBusy = true
            coroutineScope.launch {
                val importRes = withContext(Dispatchers.IO) {
                    runCatching {
                        val json = context.contentResolver.openInputStream(uri)?.use { input ->
                            input.bufferedReader().readText()
                        } ?: error("Could not open file")
                        PreferencesHelper.importSettingsJson(context, json).getOrThrow()
                    }
                }
                importRes.onSuccess {
                    onSettingsImported()
                    val syncRes = withContext(Dispatchers.IO) {
                        runCatching {
                            if (PreferencesHelper.isScheduleEnabled(context)) {
                                ScheduleHelper.scheduleDaily(context)
                            } else {
                                ScheduleHelper.cancelDaily(context)
                            }

                            if (PreferencesHelper.isUpdateNotificationsEnabled(context)) {
                                UpdateNotificationHelper.schedulePeriodicCheck(context.applicationContext)
                            } else {
                                UpdateNotificationHelper.cancelPeriodicCheck(context.applicationContext)
                            }

                            PreferencesHelper.getCachedAnimationScales(context)?.let { (w, t, a) ->
                                runCatching {
                                    SystemTweaksController.setAnimationScale("window_animation_scale", w)
                                    SystemTweaksController.setAnimationScale("transition_animation_scale", t)
                                    SystemTweaksController.setAnimationScale("animator_duration_scale", a)
                                }
                            }

                            PreferencesHelper.setPendingTargetHidden(context, null)
                            val hadAnyGroup = PreferencesHelper.hasAnyHiddenGroup(context)
                            val desiredHidden = PreferencesHelper.isTargetHidden(context) && hadAnyGroup
                            val applyRes = if (desiredHidden) {
                                ImmersiveController.applyQuietHide(context, refreshPolicy = true)
                            } else {
                                ImmersiveController.resetToDefault(context)
                            }
                            if (applyRes.isSuccess) {
                                if (!desiredHidden && PreferencesHelper.isTargetHidden(context)) {
                                    PreferencesHelper.setTargetHidden(context, false)
                                }
                            } else {
                                PreferencesHelper.setPendingTargetHidden(context, desiredHidden)
                            }

                            if (PreferencesHelper.shouldKeepAlive(context) ||
                                PreferencesHelper.getPendingTargetHidden(context) != null
                            ) {
                                KeepAliveService.startWithRetry(
                                    context,
                                    skipInitialReapply = true,
                                    syncAppRules = PreferencesHelper.isAppRulesActive(context)
                                )
                            } else if (KeepAliveService.isRunning) {
                                KeepAliveService.syncAppRules(context)
                            } else {
                                KeepAliveService.stop(context, markVisible = false)
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                                try {
                                    TileService.requestListeningState(
                                        context,
                                        ComponentName(context, StatusBarTileService::class.java)
                                    )
                                } catch (_: Throwable) {
                                }
                            }
                            applyRes
                        }
                    }
                    isBusy = false
                    syncRes.onSuccess { applyRes ->
                        if (applyRes.isFailure) {
                            showToast(
                                "Settings imported (status bar sync pending: ${applyRes.exceptionOrNull()?.message ?: "check Shizuku"})"
                            )
                        } else {
                            showToast("Settings imported")
                        }
                    }.onFailure { err ->
                        showToast("Import sync failed: ${err.message ?: "Unknown error"}")
                    }
                }.onFailure { err ->
                    isBusy = false
                    showToast("Import failed: ${err.message ?: "Invalid file"}")
                }
            }
        }
    }

    CleanBarSubpageScaffold(
        title = "Backup",
        onBack = onBack,
        toastMessage = toastMessage
    ) {
        CleanBarGroupCard {
            CleanBarActionRow(
                icon = Icons.Default.Upload,
                iconBg = iconTintBg(c.mint, c.isDark),
                iconTint = c.mint,
                title = "Export Settings",
                subtitle = "Save status bar, rules, schedule, animations, theme & unlocked themes",
                showChevron = true,
                onClick = {
                    doVibrate(context)
                    runCatching {
                        exportSettingsLauncher.launch("cleanbar-settings.json")
                    }.onFailure {
                        showToast("No file picker available")
                    }
                }
            )

            CleanBarGroupDivider()

            CleanBarActionRow(
                icon = Icons.Default.Download,
                iconBg = iconTintBg(c.amber, c.isDark),
                iconTint = c.amber,
                title = "Import Settings",
                subtitle = "Restore all CleanBar settings & unlocked themes from JSON",
                showChevron = true,
                onClick = {
                    doVibrate(context)
                    runCatching {
                        importSettingsLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    }.onFailure {
                        showToast("No file picker available")
                    }
                }
            )
        }
    }
}
