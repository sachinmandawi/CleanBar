package com.cleanbar.hider.service

import android.app.KeyguardManager
import android.content.Context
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

@RequiresApi(Build.VERSION_CODES.N)
class StatusBarTileService : TileService() {

    private val serviceJob = SupervisorJob()
    private val scope = CoroutineScope(Dispatchers.Main + serviceJob)
    private val isProcessing = AtomicBoolean(false)
    private var stateUpdateJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        updateTileState()
    }

    override fun onStopListening() {
        stateUpdateJob?.cancel()
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()

        if (isProcessing.getAndSet(true)) return
        stateUpdateJob?.cancel()

        val hasPermission = ShizukuManager.hasPermission()
        val initialTile = qsTile ?: run { isProcessing.set(false); return }

        if (!hasPermission) {
            initialTile.state = Tile.STATE_UNAVAILABLE
            initialTile.label = "CleanBar"
            setTileSubtitle(initialTile, "Shizuku Required")
            initialTile.icon = Icon.createWithResource(this, R.drawable.ic_cleanbar_logo_vector)
            initialTile.updateTile()
            isProcessing.set(false)
            return
        }

        scope.launch {
            try {
                val isCurrentlyHidden = if (PreferencesHelper.isAppRulesActive(this@StatusBarTileService)) {
                    PreferencesHelper.isTargetHidden(this@StatusBarTileService)
                } else {
                    ImmersiveController.isCurrentlyHidden(this@StatusBarTileService)
                }
                if (isCurrentlyHidden) {
                    val res = ImmersiveController.resetToDefault(this@StatusBarTileService)
                    val tile = qsTile
                    if (res.isSuccess) {
                        PreferencesHelper.setTargetHidden(this@StatusBarTileService, false)
                        PreferencesHelper.setPendingTargetHidden(this@StatusBarTileService, null)
                        KeepAliveService.stopIfNotNeeded(this@StatusBarTileService, markVisible = true)
                        tile?.let {
                            it.state = Tile.STATE_INACTIVE
                            it.label = "CleanBar"
                            setTileSubtitle(it, "Visible")
                            it.icon = Icon.createWithResource(this@StatusBarTileService, R.drawable.ic_cleanbar_logo_vector)
                            it.updateTile()
                        }
                    } else {
                        PreferencesHelper.setPendingTargetHidden(this@StatusBarTileService, false)
                        KeepAliveService.startWithRetry(
                            this@StatusBarTileService,
                            skipInitialReapply = true,
                            syncAppRules = PreferencesHelper.isAppRulesActive(this@StatusBarTileService)
                        )
                        tile?.let {
                            it.state = Tile.STATE_ACTIVE
                            it.label = "CleanBar"
                            setTileSubtitle(it, "Failed • Retry")
                            it.icon = Icon.createWithResource(this@StatusBarTileService, R.drawable.ic_cleanbar_logo_vector)
                            it.updateTile()
                        }
                    }
                } else {
                    if (!PreferencesHelper.hasAnyHiddenGroup(this@StatusBarTileService)) {
                        qsTile?.let {
                            it.state = Tile.STATE_INACTIVE
                            it.label = "CleanBar"
                            setTileSubtitle(it, "Select icons in app")
                            it.icon = Icon.createWithResource(this@StatusBarTileService, R.drawable.ic_cleanbar_logo_vector)
                            it.updateTile()
                        }
                        return@launch
                    }
                    val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                    val deferLockHide = PreferencesHelper.isShowOnLockScreenEnabled(this@StatusBarTileService) &&
                        km?.isKeyguardLocked == true
                    val res = if (deferLockHide) {
                        AppLogger.i("StatusBarTileService", "Tile hide deferred until unlock (Show on Lock Screen)")
                        Result.success("Deferred until unlock")
                    } else {
                        ImmersiveController.hideStatusBar(
                            context = this@StatusBarTileService,
                            resetFirst = PreferencesHelper.isOemClockGuardEnabled(this@StatusBarTileService)
                        )
                    }
                    val tile = qsTile
                    if (res.isSuccess) {
                        PreferencesHelper.setTargetHidden(this@StatusBarTileService, true)
                        PreferencesHelper.setPendingTargetHidden(this@StatusBarTileService, null)
                        if (PreferencesHelper.shouldKeepAlive(this@StatusBarTileService) &&
                            !KeepAliveService.startWithRetry(
                                this@StatusBarTileService,
                                skipInitialReapply = true,
                                syncAppRules = PreferencesHelper.isAppRulesActive(this@StatusBarTileService)
                            )
                        ) {
                            PreferencesHelper.setPendingTargetHidden(this@StatusBarTileService, true)
                        }
                        tile?.let {
                            it.state = Tile.STATE_ACTIVE
                            it.label = "CleanBar"
                            setTileSubtitle(it, "Hidden")
                            it.icon = Icon.createWithResource(this@StatusBarTileService, R.drawable.ic_cleanbar_logo_vector)
                            it.updateTile()
                        }
                    } else {
                        PreferencesHelper.setPendingTargetHidden(this@StatusBarTileService, true)
                        KeepAliveService.startWithRetry(
                            this@StatusBarTileService,
                            skipInitialReapply = true,
                            syncAppRules = PreferencesHelper.isAppRulesActive(this@StatusBarTileService)
                        )
                        tile?.let {
                            it.state = Tile.STATE_INACTIVE
                            it.label = "CleanBar"
                            setTileSubtitle(it, "Failed • Retry")
                            it.icon = Icon.createWithResource(this@StatusBarTileService, R.drawable.ic_cleanbar_logo_vector)
                            it.updateTile()
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Throwable) {
                AppLogger.e("StatusBarTileService", "Tile click failed", e)
            } finally {
                isProcessing.set(false)
            }
        }
    }

    private fun updateTileState() {
        if (isProcessing.get()) return
        val tile = qsTile ?: return
        val hasPermission = ShizukuManager.hasPermission()

        if (!hasPermission) {
            tile.state = Tile.STATE_UNAVAILABLE
            tile.label = "CleanBar"
            setTileSubtitle(tile, "Shizuku Required")
            tile.icon = Icon.createWithResource(this, R.drawable.ic_cleanbar_logo_vector)
            tile.updateTile()
            return
        }

        stateUpdateJob?.cancel()
        stateUpdateJob = scope.launch {
            try {
                val isHidden = if (PreferencesHelper.isAppRulesActive(this@StatusBarTileService)) {
                    PreferencesHelper.isTargetHidden(this@StatusBarTileService)
                } else {
                    ImmersiveController.isCurrentlyHidden(this@StatusBarTileService)
                }
                if (isProcessing.get()) return@launch
                val current = qsTile ?: return@launch
                current.state = if (isHidden) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
                current.label = "CleanBar"
                setTileSubtitle(current, if (isHidden) "Hidden" else "Visible")
                current.icon = Icon.createWithResource(this@StatusBarTileService, R.drawable.ic_cleanbar_logo_vector)
                current.updateTile()
            } catch (ce: CancellationException) {
                throw ce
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
