package com.cleanbar.hider.service

import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import com.cleanbar.hider.R
import com.cleanbar.hider.shizuku.ImmersiveController
import com.cleanbar.hider.shizuku.ShizukuManager
import com.cleanbar.hider.util.AppLogger
import com.cleanbar.hider.util.PreferencesHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

@RequiresApi(Build.VERSION_CODES.N)
class StatusBarTileService : TileService() {

    private val serviceJob = SupervisorJob()
    private val scope = CoroutineScope(Dispatchers.Main + serviceJob)
    private val isProcessing = AtomicBoolean(false)

    override fun onStartListening() {
        super.onStartListening()
        updateTileState()
    }

    override fun onClick() {
        super.onClick()

        // Guard: prevent double-tap race condition
        if (isProcessing.getAndSet(true)) return

        val hasPermission = ShizukuManager.hasPermission()
        val tile = qsTile ?: run { isProcessing.set(false); return }

        if (!hasPermission) {
            tile.state = Tile.STATE_UNAVAILABLE
            tile.label = "CleanBar"
            setTileSubtitle(tile, "Shizuku Required")
            tile.icon = Icon.createWithResource(this, R.drawable.ic_cleanbar_logo_vector)
            tile.updateTile()
            isProcessing.set(false)
            return
        }

        scope.launch {
            try {
                // Decide from the live system state, not the cached tile state:
                // the bar may have been toggled from the app/schedule since the tile was drawn.
                val isCurrentlyHidden = ImmersiveController.isCurrentlyHidden(this@StatusBarTileService)
                if (isCurrentlyHidden) {
                    PreferencesHelper.setTargetHidden(this@StatusBarTileService, false)
                    val res = ImmersiveController.resetToDefault(this@StatusBarTileService)
                    if (res.isSuccess) {
                        PreferencesHelper.setPendingTargetHidden(this@StatusBarTileService, null)
                        KeepAliveService.stopIfNotNeeded(this@StatusBarTileService, markVisible = true)
                        tile.state = Tile.STATE_INACTIVE
                        tile.label = "CleanBar"
                        setTileSubtitle(tile, "Visible")
                    } else {
                        PreferencesHelper.setTargetHidden(this@StatusBarTileService, true)
                        PreferencesHelper.setPendingTargetHidden(this@StatusBarTileService, false)
                        KeepAliveService.startWithRetry(
                            this@StatusBarTileService,
                            skipInitialReapply = true,
                            syncAppRules = PreferencesHelper.isAppRulesActive(this@StatusBarTileService)
                        )
                    }
                } else {
                    if (!PreferencesHelper.hasAnyHiddenGroup(this@StatusBarTileService)) {
                        tile.state = Tile.STATE_INACTIVE
                        tile.label = "CleanBar"
                        setTileSubtitle(tile, "Select icons in app")
                        tile.icon = Icon.createWithResource(this@StatusBarTileService, R.drawable.ic_cleanbar_logo_vector)
                        tile.updateTile()
                        return@launch
                    }
                    PreferencesHelper.setTargetHidden(this@StatusBarTileService, true)
                    val res = ImmersiveController.hideStatusBar(
                        context = this@StatusBarTileService,
                        resetFirst = PreferencesHelper.isOemClockGuardEnabled(this@StatusBarTileService)
                    )
                    if (res.isSuccess) {
                        PreferencesHelper.setPendingTargetHidden(this@StatusBarTileService, null)
                        if (PreferencesHelper.shouldKeepAlive(this@StatusBarTileService) &&
                            !KeepAliveService.startWithRetry(
                                this@StatusBarTileService,
                                skipInitialReapply = true,
                                syncAppRules = PreferencesHelper.isAppRulesActive(this@StatusBarTileService)
                            )
                        ) {
                            // Bar is hidden but the watcher never started:
                            // keep a pending hide so the next start reconciles.
                            PreferencesHelper.setPendingTargetHidden(this@StatusBarTileService, true)
                        }
                        tile.state = Tile.STATE_ACTIVE
                        tile.label = "CleanBar"
                        setTileSubtitle(tile, "Hidden")
                    } else {
                        PreferencesHelper.setTargetHidden(this@StatusBarTileService, false)
                        PreferencesHelper.setPendingTargetHidden(this@StatusBarTileService, true)
                        KeepAliveService.startWithRetry(
                            this@StatusBarTileService,
                            skipInitialReapply = true,
                            syncAppRules = PreferencesHelper.isAppRulesActive(this@StatusBarTileService)
                        )
                    }
                }
                tile.icon = Icon.createWithResource(this@StatusBarTileService, R.drawable.ic_cleanbar_logo_vector)
                tile.updateTile()
            } catch (e: Throwable) {
                AppLogger.e("StatusBarTileService", "Tile click failed", e)
            } finally {
                isProcessing.set(false)
            }
        }
    }

    private fun updateTileState() {
        val tile = qsTile ?: return
        val hasPermission = ShizukuManager.hasPermission()

        if (!hasPermission) {
            tile.state = Tile.STATE_UNAVAILABLE
            tile.label = "CleanBar"
            setTileSubtitle(tile, "Shizuku Needed")
            tile.icon = Icon.createWithResource(this, R.drawable.ic_cleanbar_logo_vector)
            tile.updateTile()
            return
        }

        scope.launch {
            try {
                val isHidden = ImmersiveController.isCurrentlyHidden(this@StatusBarTileService)
                tile.state = if (isHidden) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
                tile.label = "CleanBar"
                setTileSubtitle(tile, if (isHidden) "Hidden" else "Visible")
                tile.icon = Icon.createWithResource(this@StatusBarTileService, R.drawable.ic_cleanbar_logo_vector)
                tile.updateTile()
            } catch (e: Throwable) {
                AppLogger.e("StatusBarTileService", "Tile state update failed", e)
            }
        }
    }

    private fun setTileSubtitle(tile: Tile, text: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                tile.subtitle = text
            } catch (_: Throwable) {
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceJob.cancel()
    }
}
