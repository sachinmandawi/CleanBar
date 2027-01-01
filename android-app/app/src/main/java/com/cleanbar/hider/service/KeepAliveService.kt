package com.cleanbar.hider.service

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.service.quicksettings.TileService
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.cleanbar.hider.MainActivity
import com.cleanbar.hider.R
import com.cleanbar.hider.shizuku.ImmersiveController
import com.cleanbar.hider.shizuku.ShizukuManager
import com.cleanbar.hider.util.AppLogger
import com.cleanbar.hider.util.AppRuleDecision
import com.cleanbar.hider.util.AppRulesGlobalMode
import com.cleanbar.hider.util.PreferencesHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.util.concurrent.atomic.AtomicBoolean

class KeepAliveService : Service() {

    companion object {
        private const val CHANNEL_ID = "cleanbar_persistent"
        private const val NOTIFICATION_ID = 1001
        const val EXTRA_SKIP_INITIAL_REAPPLY = "extra_skip_initial_reapply"
        const val EXTRA_SYNC_APP_RULES = "extra_sync_app_rules"

        private const val ACTION_NOTI_SHOW_BAR = "com.cleanbar.hider.action.NOTI_SHOW_BAR"
        private const val ACTION_NOTI_PAUSE_RULES = "com.cleanbar.hider.action.NOTI_PAUSE_RULES"
        private const val ACTION_NOTI_STOP_ALL = "com.cleanbar.hider.action.NOTI_STOP_ALL"

        private const val REQ_OPEN_APP = 0
        private const val REQ_NOTI_SHOW = 101
        private const val REQ_NOTI_PAUSE = 102
        private const val REQ_NOTI_STOP_ALL = 103

        private const val SHADE_POLL_INTERVAL_MS = 1200L
        private const val APP_RULE_POLL_INTERVAL_MS = 1500L
        private const val PERIODIC_CHECK_INTERVAL_MS = 45_000L
        private const val OEM_CLOCK_GUARD_INTERVAL_MS = 180_000L
        private const val CONFIG_DEBOUNCE_MS = 1500L

        private const val RULE_NONE = 0
        private const val RULE_HIDDEN = 1
        private const val RULE_SHOWN = 2

        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        private var lastAutoStartAtMs: Long = 0L

        @Volatile
        private var lastStartSucceeded: Boolean = false

        /**
         * Starts KeepAliveService only if it is not already running (debounced so
         * back-to-back resume callbacks do not send duplicate sync commands).
         * When already running and a rule sync is requested, the sync intent
         * is still delivered so onStartCommand re-evaluates immediately.
         */
        fun ensureStarted(context: Context, syncAppRules: Boolean = false): Boolean {
            if (isRunning) {
                if (!syncAppRules) return true
                lastAutoStartAtMs = android.os.SystemClock.elapsedRealtime()
                return start(context, skipInitialReapply = true, syncAppRules = true)
            }
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastAutoStartAtMs < 1500L) return lastStartSucceeded
            lastAutoStartAtMs = now
            return start(context, skipInitialReapply = true, syncAppRules = syncAppRules)
        }

        /** Starts once, retries once on failure. Returns final success. */
        fun startWithRetry(
            context: Context,
            skipInitialReapply: Boolean = false,
            syncAppRules: Boolean = false
        ): Boolean = start(context, skipInitialReapply, syncAppRules) ||
            start(context, skipInitialReapply, syncAppRules)

        fun start(
            context: Context,
            skipInitialReapply: Boolean = false,
            syncAppRules: Boolean = false
        ): Boolean {
            val intent = Intent(context, KeepAliveService::class.java).apply {
                putExtra(EXTRA_SKIP_INITIAL_REAPPLY, skipInitialReapply)
                putExtra(EXTRA_SYNC_APP_RULES, syncAppRules)
            }
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                lastStartSucceeded = true
                true
            } catch (e: Throwable) {
                // Background/FGS restrictions (Android 12+/OEM) must not fail
                // silently: callers and diagnostics need to see the watcher
                // never started. Log at error level with the failure type.
                lastStartSucceeded = false
                AppLogger.e("KeepAliveService", "FGS start failed (${e.javaClass.simpleName})", e)
                false
            }
        }

        /**
         * Ensures KeepAliveService reflects the latest App Rules state immediately:
         * starts or wakes the service if needed, or restores any rule override and
         * stops cleanly if nothing needs the service anymore.
         */
        fun syncAppRules(context: Context) {
            if (PreferencesHelper.shouldKeepAlive(context) || isRunning) {
                start(context, skipInitialReapply = true, syncAppRules = true)
            }
        }

        internal fun shouldKeepNotificationActionSticky(
            action: String,
            appRulesActive: Boolean,
            persistentGlobalHide: Boolean,
            hasPendingTransition: Boolean
        ): Boolean = when (action) {
            ACTION_NOTI_SHOW_BAR -> appRulesActive || hasPendingTransition
            ACTION_NOTI_PAUSE_RULES -> persistentGlobalHide || hasPendingTransition
            else -> false
        }

        internal fun shouldStopIdleService(
            cleanupFailed: Boolean,
            shouldKeepAlive: Boolean,
            hasPendingTransition: Boolean
        ): Boolean = !cleanupFailed && !shouldKeepAlive && !hasPendingTransition

        internal fun shouldRevealOnLockScreen(
            featureEnabled: Boolean,
            canActNow: Boolean
        ): Boolean = featureEnabled && canActNow

        internal fun shouldSkipReapplyForLockScreen(
            featureEnabled: Boolean,
            isKeyguardLocked: Boolean
        ): Boolean = featureEnabled && isKeyguardLocked

        /**
         * Stops KeepAliveService only when no active App Rules require it.
         * Always sets targetHidden=false when [markVisible] is true.
         */
        fun stopIfNotNeeded(context: Context, markVisible: Boolean = false, allowStart: Boolean = true) {
            if (markVisible) {
                PreferencesHelper.setTargetHidden(context, false)
            }
            if (PreferencesHelper.shouldKeepAlive(context)) {
                if (allowStart) {
                    start(context, skipInitialReapply = true, syncAppRules = true)
                }
            } else {
                stop(context, markVisible = false)
            }
        }

        /**
         * Stops KeepAliveService. Only sets targetHidden=false when [markVisible] is true,
         * so disabling "Auto-Reapply on Unlock" preserves the current hidden state (#3, #4).
         */
        fun stop(context: Context, markVisible: Boolean = false) {
            lastAutoStartAtMs = 0L
            lastStartSucceeded = false
            if (markVisible) {
                PreferencesHelper.setTargetHidden(context, false)
            }
            val intent = Intent(context, KeepAliveService::class.java)
            try {
                context.stopService(intent)
            } catch (e: Throwable) {
                AppLogger.w("KeepAliveService", "Failed to stop service", e)
            }
        }
    }

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)
    private var reapplyJob: Job? = null
    private var lockScreenJob: Job? = null
    private var shadeWatcherJob: Job? = null
    private var periodicJob: Job? = null
    private var appRuleJob: Job? = null
    private var isReceiverRegistered = false
    private var isBinderListenerRegistered = false

    @Volatile private var wasShadeOpen = false
    @Volatile private var revealedForLockScreen = false
    @Volatile private var lastConfigReapplyAt = 0L
    @Volatile private var lastOemClockRefreshAt = 0L
    @Volatile private var lastStartId = 0
    @Volatile private var isInitialized = false

    // Per-app rule override state: 0 = none, 1 = rule forced hidden, 2 = rule forced shown
    private val ruleStateMutex = Mutex()
    @Volatile private var ruleOverride = RULE_NONE
    @Volatile private var lastFgPackage: String? = null
    private val notiActionLock = Any()
    private val isHandlingNotiAction = AtomicBoolean(false)
    private var queuedNotiAction: Pair<String, Int>? = null
    private val reconcileInFlight = AtomicBoolean(false)

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        AppLogger.i("KeepAliveService", "Shizuku binder reconnected")
        serviceScope.launch(Dispatchers.Main) {
            if (PreferencesHelper.getPendingTargetHidden(this@KeepAliveService) != null) {
                launch(Dispatchers.IO) {
                    reconcilePendingTargetHidden(reason = "shizuku_reconnect")
                }
            } else if (canActNow() && !shouldSkipReapplyForLockScreen(
                    PreferencesHelper.isShowOnLockScreenEnabled(this@KeepAliveService),
                    isCurrentlyLocked()
                )
            ) {
                triggerUnlockReapply(reason = "shizuku_reconnect")
            }
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent?) {
            val action = intent?.action ?: return
            when (action) {
                Intent.ACTION_USER_PRESENT -> {
                    AppLogger.i("KeepAliveService", "Broadcast: ACTION_USER_PRESENT")
                    lockScreenJob?.cancel()
                    val wasRevealed = revealedForLockScreen
                    revealedForLockScreen = false
                    if (wasRevealed) {
                        serviceScope.launch(Dispatchers.IO) {
                            ruleStateMutex.withLock {
                                ruleOverride = RULE_NONE
                                lastFgPackage = null
                            }
                            withContext(Dispatchers.Main) {
                                startShadeWatcher()
                                startAppRuleWatcher(immediate = true)
                                if (!shouldDeferUnlockToAppRules()) {
                                    triggerUnlockReapply(reason = "user_present_lockscreen_exit")
                                }
                            }
                        }
                    } else {
                        startShadeWatcher()
                        startAppRuleWatcher(immediate = true)
                        if (!shouldDeferUnlockToAppRules()) {
                            triggerUnlockReapply(reason = "user_present")
                        }
                    }
                }
                Intent.ACTION_SCREEN_ON -> {
                    AppLogger.i("KeepAliveService", "Broadcast: ACTION_SCREEN_ON")
                    val locked = isCurrentlyLocked()
                    if (!locked) {
                        lockScreenJob?.cancel()
                        val wasRevealed = revealedForLockScreen
                        revealedForLockScreen = false
                        if (wasRevealed) {
                            serviceScope.launch(Dispatchers.IO) {
                                ruleStateMutex.withLock {
                                    ruleOverride = RULE_NONE
                                    lastFgPackage = null
                                }
                                withContext(Dispatchers.Main) {
                                    startShadeWatcher()
                                    startAppRuleWatcher(immediate = true)
                                    if (!shouldDeferUnlockToAppRules()) {
                                        triggerUnlockReapply(reason = "screen_on_lockscreen_exit")
                                    }
                                }
                            }
                        } else {
                            startShadeWatcher()
                            startAppRuleWatcher(immediate = true)
                            if (!shouldDeferUnlockToAppRules()) {
                                if (PreferencesHelper.isOemClockGuardEnabled(this@KeepAliveService)) {
                                    triggerUnlockReapply(reason = "screen_on_unlocked")
                                } else {
                                    triggerQuietCheck(reason = "screen_on_unlocked")
                                }
                            }
                        }
                    } else if (shouldRevealOnLockScreen(
                            PreferencesHelper.isShowOnLockScreenEnabled(this@KeepAliveService),
                            canActNow()
                        ) && !revealedForLockScreen && lockScreenJob?.isActive != true
                    ) {
                        triggerLockScreenReveal(reason = "screen_on_locked")
                    }
                }
                Intent.ACTION_SCREEN_OFF -> {
                    wasShadeOpen = false
                    shadeWatcherJob?.cancel()
                    appRuleJob?.cancel()
                    reapplyJob?.cancel()
                    if (shouldRevealOnLockScreen(
                            PreferencesHelper.isShowOnLockScreenEnabled(this@KeepAliveService),
                            canActNow()
                        )
                    ) {
                        triggerLockScreenReveal(reason = "screen_off")
                    }
                }
                Intent.ACTION_CLOSE_SYSTEM_DIALOGS -> {
                    // Fires on every Home/Recents swipe on HyperOS/MIUI — only reapply quietly if flags actually dropped!
                    triggerQuietCheck(reason = "close_system_dialogs")
                }
                Intent.ACTION_CONFIGURATION_CHANGED -> {
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastConfigReapplyAt >= CONFIG_DEBOUNCE_MS) {
                        lastConfigReapplyAt = now
                        triggerQuietCheck(reason = "config_changed")
                    }
                }
            }
        }
    }

    private fun ensureInitialized() {
        if (isInitialized) return
        isInitialized = true
        registerScreenReceiver()
        registerShizukuListener()
        startShadeWatcher()
        startPeriodicWatcher()
        startAppRuleWatcher()
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        AppLogger.i("KeepAliveService", "Service created, starting in foreground...")
        if (!startInForeground()) {
            isRunning = false
            stopSelf()
            return
        }
        ensureInitialized()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        isRunning = true
        if (!startInForeground()) {
            isRunning = false
            stopSelfResult(startId)
            return START_NOT_STICKY
        }
        ensureInitialized()
        val action = intent?.action
        if (action == ACTION_NOTI_SHOW_BAR ||
            action == ACTION_NOTI_PAUSE_RULES ||
            action == ACTION_NOTI_STOP_ALL
        ) {
            val keepRunning = shouldKeepNotificationActionSticky(
                action = action,
                appRulesActive = PreferencesHelper.isAppRulesActive(this),
                persistentGlobalHide = PreferencesHelper.isPersistentModeEnabled(this) &&
                    PreferencesHelper.isTargetHidden(this),
                hasPendingTransition = PreferencesHelper.getPendingTargetHidden(this) != null
            )
            handleNotificationAction(action, startId)
            return if (keepRunning) START_STICKY else START_NOT_STICKY
        }
        val skipInitial = intent?.getBooleanExtra(EXTRA_SKIP_INITIAL_REAPPLY, false) ?: false
        val syncAppRules = intent?.getBooleanExtra(EXTRA_SYNC_APP_RULES, false) ?: false
        AppLogger.d("KeepAliveService", "onStartCommand (skipInitial=$skipInitial, syncAppRules=$syncAppRules)")
        if (periodicJob?.isActive != true) {
            startPeriodicWatcher()
        }
        if (shadeWatcherJob?.isActive != true) {
            startShadeWatcher()
        }
        if (syncAppRules) {
            lastFgPackage = null
            startAppRuleWatcher(immediate = true)
        } else if (appRuleJob?.isActive != true) {
            startAppRuleWatcher()
        }
        if (PreferencesHelper.getPendingTargetHidden(this) != null && ShizukuManager.hasPermission()) {
            serviceScope.launch(Dispatchers.IO) {
                reconcilePendingTargetHidden(reason = "service_start")
            }
        } else if (!skipInitial && canActNow()) {
            if (shouldBlockForLockScreen()) {
                triggerLockScreenReveal(reason = "service_start_locked")
            } else {
                triggerQuietCheck(reason = "service_start")
            }
        }
        return START_STICKY
    }

    private fun stopIfLatestStart(startId: Int) {
        if (startId > 0) {
            stopSelfResult(startId)
        } else {
            stopSelfResult(lastStartId)
        }
    }

    private fun handleNotificationAction(action: String, startId: Int) {
        synchronized(notiActionLock) {
            if (isHandlingNotiAction.get()) {
                queuedNotiAction = action to startId
                return
            }
            isHandlingNotiAction.set(true)
        }
        reapplyJob?.cancel()
        lockScreenJob?.cancel()
        revealedForLockScreen = false
        shadeWatcherJob?.cancel()
        periodicJob?.cancel()
        appRuleJob?.cancel()
        serviceScope.launch(Dispatchers.IO) {
            var currentPair = action to startId
            try {
                while (true) {
                    val (curAction, curStartId) = currentPair
                    val prevHidden = PreferencesHelper.isTargetHidden(this@KeepAliveService)
                    var shouldStopThis = false
                    var restartAppRules = false
                    var restartShade = false
                    try {
                        when (curAction) {
                            ACTION_NOTI_SHOW_BAR -> {
                                AppLogger.i("KeepAliveService", "Notification action: Show bar")
                                ruleStateMutex.withLock {
                                    ruleOverride = RULE_NONE
                                    lastFgPackage = null
                                }
                                val res = ImmersiveController.resetToDefault(this@KeepAliveService)
                                if (res.isSuccess) {
                                    PreferencesHelper.setTargetHidden(this@KeepAliveService, false)
                                    PreferencesHelper.setPendingTargetHidden(this@KeepAliveService, null)
                                } else {
                                    PreferencesHelper.setTargetHidden(this@KeepAliveService, prevHidden)
                                    PreferencesHelper.setPendingTargetHidden(this@KeepAliveService, false)
                                    AppLogger.w(
                                        "KeepAliveService",
                                        "Show restore failed, keeping pending show: ${res.exceptionOrNull()?.message}"
                                    )
                                }
                                refreshQsTile()
                                if (res.isFailure || PreferencesHelper.shouldKeepAlive(this@KeepAliveService)) {
                                    restartShade = true
                                    restartAppRules = true
                                } else {
                                    shouldStopThis = true
                                }
                            }
                            ACTION_NOTI_PAUSE_RULES -> {
                                AppLogger.i("KeepAliveService", "Notification action: Pause app rules")
                                PreferencesHelper.setAppRulesEnabled(this@KeepAliveService, false)
                                ruleStateMutex.withLock {
                                    ruleOverride = RULE_NONE
                                    lastFgPackage = null
                                }
                                var resetFailed = false
                                if (!PreferencesHelper.isTargetHidden(this@KeepAliveService)) {
                                    val res = ImmersiveController.resetToDefault(this@KeepAliveService)
                                    resetFailed = res.isFailure
                                    if (res.isSuccess) {
                                        PreferencesHelper.setPendingTargetHidden(this@KeepAliveService, null)
                                    } else {
                                        PreferencesHelper.setPendingTargetHidden(this@KeepAliveService, false)
                                        AppLogger.w("KeepAliveService", "Pause restore failed, keeping pending show")
                                    }
                                }
                                refreshQsTile()
                                if (resetFailed || PreferencesHelper.shouldKeepAlive(this@KeepAliveService)) {
                                    restartShade = true
                                } else {
                                    shouldStopThis = true
                                }
                            }
                            ACTION_NOTI_STOP_ALL -> {
                                AppLogger.i("KeepAliveService", "Notification action: Stop all")
                                PreferencesHelper.setAppRulesEnabled(this@KeepAliveService, false)
                                ruleStateMutex.withLock {
                                    ruleOverride = RULE_NONE
                                    lastFgPackage = null
                                }
                                val res = ImmersiveController.resetToDefault(this@KeepAliveService)
                                if (res.isSuccess) {
                                    PreferencesHelper.setTargetHidden(this@KeepAliveService, false)
                                    PreferencesHelper.setPendingTargetHidden(this@KeepAliveService, null)
                                    refreshQsTile()
                                    shouldStopThis = true
                                } else {
                                    PreferencesHelper.setTargetHidden(this@KeepAliveService, prevHidden)
                                    PreferencesHelper.setPendingTargetHidden(this@KeepAliveService, false)
                                    AppLogger.w("KeepAliveService", "Stop-all restore failed, keeping pending show")
                                    refreshQsTile()
                                }
                            }
                        }
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Throwable) {
                        AppLogger.w("KeepAliveService", "Notification action failed: $curAction", e)
                        try {
                            PreferencesHelper.setTargetHidden(this@KeepAliveService, prevHidden)
                            when (curAction) {
                                ACTION_NOTI_SHOW_BAR, ACTION_NOTI_STOP_ALL ->
                                    PreferencesHelper.setPendingTargetHidden(this@KeepAliveService, false)
                                ACTION_NOTI_PAUSE_RULES -> {
                                    if (!PreferencesHelper.isTargetHidden(this@KeepAliveService)) {
                                        PreferencesHelper.setPendingTargetHidden(this@KeepAliveService, false)
                                    }
                                }
                            }
                        } catch (_: Throwable) {
                        }
                    }

                    val nextPair = synchronized(notiActionLock) {
                        val queued = queuedNotiAction
                        queuedNotiAction = null
                        if (queued == null) {
                            isHandlingNotiAction.set(false)
                        }
                        queued
                    }
                    if (nextPair != null) {
                        currentPair = nextPair
                        continue
                    }
                    withContext(Dispatchers.Main) {
                        if (shouldStopThis && stopSelfResult(curStartId)) {
                            return@withContext
                        }
                        updateForegroundNotification()
                        startPeriodicWatcher()
                        if (restartShade || PreferencesHelper.shouldKeepAlive(this@KeepAliveService)) {
                            startShadeWatcher()
                        }
                        if (restartAppRules && PreferencesHelper.isAppRulesActive(this@KeepAliveService)) {
                            startAppRuleWatcher(immediate = true)
                        }
                    }
                    break
                }
            } finally {
                synchronized(notiActionLock) {
                    queuedNotiAction = null
                    isHandlingNotiAction.set(false)
                }
            }
        }
    }

    private fun refreshQsTile() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                TileService.requestListeningState(
                    this,
                    ComponentName(this, StatusBarTileService::class.java)
                )
            } catch (_: Throwable) {
            }
        }
    }

    private fun createServiceActionIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, KeepAliveService::class.java).apply {
            this.action = action
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(
                this,
                requestCode,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        } else {
            PendingIntent.getService(
                this,
                requestCode,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        lastAutoStartAtMs = 0L
        lastStartSucceeded = false
        AppLogger.i("KeepAliveService", "Service destroyed")
        reapplyJob?.cancel()
        lockScreenJob?.cancel()
        shadeWatcherJob?.cancel()
        periodicJob?.cancel()
        appRuleJob?.cancel()
        unregisterShizukuListener()
        unregisterScreenReceiver()
        serviceScope.cancel()
    }

    private fun isCurrentlyLocked(): Boolean {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return km?.isKeyguardLocked == true
    }

    private fun isInteractiveNow(): Boolean {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        return pm?.isInteractive == true
    }

    private fun shouldBlockForLockScreen(): Boolean = shouldSkipReapplyForLockScreen(
        featureEnabled = PreferencesHelper.isShowOnLockScreenEnabled(this),
        isKeyguardLocked = isCurrentlyLocked()
    )

    private fun triggerLockScreenReveal(reason: String) {
        if (!shouldRevealOnLockScreen(
                PreferencesHelper.isShowOnLockScreenEnabled(this),
                canActNow()
            )
        ) return
        reapplyJob?.cancel()
        lockScreenJob?.cancel()
        lockScreenJob = serviceScope.launch(Dispatchers.IO) {
            try {
                AppLogger.i("KeepAliveService", "Lock screen reveal ($reason)")
                val res = ImmersiveController.revealForLockScreen(
                    shouldStillRun = {
                        PreferencesHelper.isShowOnLockScreenEnabled(this@KeepAliveService) &&
                            canActNow() &&
                            (!isInteractiveNow() || isCurrentlyLocked())
                    }
                )
                if (res.isSuccess) {
                    revealedForLockScreen = true
                }
            } catch (_: CancellationException) {
            } catch (e: Throwable) {
                AppLogger.w("KeepAliveService", "Lock screen reveal error ($reason)", e)
            }
        }
    }

    private fun shouldDeferUnlockToAppRules(): Boolean =
        PreferencesHelper.isAppRulesActive(this) && !PreferencesHelper.isTargetHidden(this)

    private fun canActNow(): Boolean {
        if (!ShizukuManager.hasPermission()) return false
        // A deferred schedule/boot SHOW is pending: never re-hide over it
        // (unlock/periodic/shade paths) before reconcile applies it.
        if (PreferencesHelper.getPendingTargetHidden(this) == false) return false
        // A per-app SHOW / excepted rule wins over everything while its app is foreground
        if (ruleOverride == RULE_SHOWN) return false
        val persistentGlobal = PreferencesHelper.isPersistentModeEnabled(this) &&
            PreferencesHelper.isTargetHidden(this)
        val ruleForcedHidden = PreferencesHelper.isAppRulesActive(this) &&
            ruleOverride == RULE_HIDDEN
        return persistentGlobal || ruleForcedHidden
    }

    /**
     * Applies a deferred desired visibility (schedule/boot transition that
     * fired while Shizuku was unavailable). Runs on IO; on success clears
     * the pending flag, persists the applied target, and either restarts
     * watchers or stops the service when nothing needs it anymore.
     * On failure the pending flag is kept for the next retry (binder
     * reconnect, service start, or the periodic watcher).
     */
    private suspend fun reconcilePendingTargetHidden(
        reason: String,
        restartWatchers: Boolean = true
    ) {
        // Single-flight: binder + service-start + periodic launches must
        // never run overlapping applies.
        if (isHandlingNotiAction.get()) return
        if (!reconcileInFlight.compareAndSet(false, true)) return
        try {
            val stopStartId = lastStartId
            val pendingAtStart = PreferencesHelper.getPendingTargetHidden(this) ?: return
            if (!ShizukuManager.hasPermission()) return
            val clearSingle = !pendingAtStart && PreferencesHelper.isPendingClearSingleIcons(this)
            val deferLockHide = pendingAtStart && shouldBlockForLockScreen()
            val res = if (deferLockHide) {
                AppLogger.i("KeepAliveService", "Pending hide ($reason) deferred until unlock (Show on Lock Screen)")
                ImmersiveController.revealForLockScreen(
                    shouldStillRun = { shouldBlockForLockScreen() }
                )
            } else if (pendingAtStart) {
                ImmersiveController.hideStatusBar(
                    context = this,
                    resetFirst = true,
                    refreshPolicy = true,
                    shouldStillRun = {
                        PreferencesHelper.getPendingTargetHidden(this) == pendingAtStart
                    }
                )
            } else {
                ImmersiveController.resetToDefault(
                    context = this,
                    preserveSingleIconSlots = !clearSingle
                )
            }
            if (res.isFailure) {
                AppLogger.w(
                    "KeepAliveService",
                    "Pending reconcile ($reason) failed, keeping pending=$pendingAtStart: ${res.exceptionOrNull()?.message}"
                )
                return
            }
            if (PreferencesHelper.getPendingTargetHidden(this) != pendingAtStart) {
                AppLogger.i("KeepAliveService", "Pending reconcile ($reason) superseded during apply; not persisting")
                return
            }
            val effectiveHidden = if (pendingAtStart) {
                PreferencesHelper.hasAnyHiddenGroup(this)
            } else {
                false
            }
            if (clearSingle) {
                PreferencesHelper.resetAllSettings(this, keepBlacklistTracking = false)
            }
            PreferencesHelper.setPendingTargetHidden(this, null)
            PreferencesHelper.setTargetHidden(this, effectiveHidden)
            if (deferLockHide) {
                revealedForLockScreen = true
            }
            ruleStateMutex.withLock {
                ruleOverride = RULE_NONE
                lastFgPackage = null
            }
            AppLogger.i("KeepAliveService", "Pending reconcile ($reason) applied hidden=$effectiveHidden")
            refreshQsTile()
            if (PreferencesHelper.shouldKeepAlive(this)) {
                withContext(Dispatchers.Main) {
                    updateForegroundNotification()
                    if (restartWatchers) {
                        startShadeWatcher()
                        startPeriodicWatcher()
                        if (PreferencesHelper.isAppRulesActive(this@KeepAliveService)) {
                            startAppRuleWatcher(immediate = true)
                        }
                    }
                }
            } else {
                withContext(Dispatchers.Main) { stopIfLatestStart(stopStartId) }
            }
        } finally {
            reconcileInFlight.set(false)
        }
    }

    private fun buildForegroundNotification(): Notification {
        createNotificationChannel()

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            REQ_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val appRulesActive = PreferencesHelper.isAppRulesActive(this)
        val rulesMode = PreferencesHelper.getAppRulesGlobalMode(this)
        val persistent = PreferencesHelper.isPersistentModeEnabled(this) &&
            PreferencesHelper.isTargetHidden(this)
        val text = when {
            persistent && appRulesActive -> "Hidden • App rules active"
            persistent -> "Status bar hidden • Auto-reapply active"
            appRulesActive && rulesMode == AppRulesGlobalMode.ALL_EXCEPT -> "App rules active (All except)"
            appRulesActive -> "App rules active (Selected only)"
            else -> "CleanBar service active"
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("CleanBar Active")
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_cleanbar_logo_vector)
            .setColor(0xFF529CCA.toInt())
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)

        when {
            persistent && appRulesActive -> {
                builder.addAction(
                    NotificationCompat.Action.Builder(
                        0,
                        "Show",
                        createServiceActionIntent(ACTION_NOTI_SHOW_BAR, REQ_NOTI_SHOW)
                    ).build()
                )
                builder.addAction(
                    NotificationCompat.Action.Builder(
                        0,
                        "Stop All",
                        createServiceActionIntent(ACTION_NOTI_STOP_ALL, REQ_NOTI_STOP_ALL)
                    ).build()
                )
            }
            persistent -> {
                builder.addAction(
                    NotificationCompat.Action.Builder(
                        0,
                        "Show",
                        createServiceActionIntent(ACTION_NOTI_SHOW_BAR, REQ_NOTI_SHOW)
                    ).build()
                )
            }
            appRulesActive -> {
                builder.addAction(
                    NotificationCompat.Action.Builder(
                        0,
                        "Pause",
                        createServiceActionIntent(ACTION_NOTI_PAUSE_RULES, REQ_NOTI_PAUSE)
                    ).build()
                )
            }
        }

        return builder.build()
    }

    private fun startInForeground(): Boolean {
        val notification = buildForegroundNotification()
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                } else {
                    0
                }
                startForeground(NOTIFICATION_ID, notification, type)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        } catch (e: Throwable) {
            AppLogger.e("KeepAliveService", "startForeground failed (${e.javaClass.simpleName})", e)
            false
        }
    }

    private fun updateForegroundNotification() {
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            nm.notify(NOTIFICATION_ID, buildForegroundNotification())
        } catch (e: Throwable) {
            AppLogger.w("KeepAliveService", "Notification update failed", e)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            if (manager != null && manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "CleanBar Persistent Service",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Monitors screen lock and shade state to keep status bar hidden"
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun registerShizukuListener() {
        if (isBinderListenerRegistered) return
        try {
            Shizuku.addBinderReceivedListener(binderReceivedListener)
            isBinderListenerRegistered = true
        } catch (_: Throwable) {
        }
    }

    private fun unregisterShizukuListener() {
        if (!isBinderListenerRegistered) return
        try {
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
            isBinderListenerRegistered = false
        } catch (_: Throwable) {
        }
    }

    private fun registerScreenReceiver() {
        if (isReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_CLOSE_SYSTEM_DIALOGS)
            addAction(Intent.ACTION_CONFIGURATION_CHANGED)
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.registerReceiver(
                    this,
                    screenReceiver,
                    filter,
                    ContextCompat.RECEIVER_NOT_EXPORTED
                )
            } else {
                registerReceiver(screenReceiver, filter)
            }
            isReceiverRegistered = true
        } catch (e: Throwable) {
            AppLogger.e("KeepAliveService", "Failed to register screen receiver", e)
        }
    }

    private fun unregisterScreenReceiver() {
        if (!isReceiverRegistered) return
        try {
            unregisterReceiver(screenReceiver)
            isReceiverRegistered = false
        } catch (_: Throwable) {
        }
    }

    /**
     * Reapplies hide rules cleanly on unlock without double-pass flickering (#3, #7, #8).
     * - OEM Clock Guard ON (OriginOS/Vivo): 1 atomic (none -> flags) pass at 250ms; only retries if dropped.
     * - OEM Clock Guard OFF (Pixel/HyperOS/Samsung): checks state first; quiet reapply only if dropped.
     */
    private fun triggerUnlockReapply(reason: String) {
        if (!canActNow() || shouldBlockForLockScreen()) return
        reapplyJob?.cancel()
        reapplyJob = serviceScope.launch(Dispatchers.IO) {
            try {
                val oemGuard = PreferencesHelper.isOemClockGuardEnabled(this@KeepAliveService)
                delay(250)
                if (!canActNow() || wasShadeOpen || shouldBlockForLockScreen()) return@launch
                val restoreGen = ImmersiveController.currentRestoreGeneration()

                if (oemGuard) {
                    AppLogger.i("KeepAliveService", "OEM Clock Guard single unlock reapply ($reason)")
                    ImmersiveController.hideStatusBar(
                        context = this@KeepAliveService,
                        resetFirst = true,
                        refreshPolicy = false,
                        exitDemo = false,
                        expectedRestoreGen = restoreGen,
                        shouldStillRun = { canActNow() && !wasShadeOpen && !shouldBlockForLockScreen() }
                    )
                    lastOemClockRefreshAt = SystemClock.elapsedRealtime()
                } else if (ImmersiveController.isSystemStateDropped(this@KeepAliveService)) {
                    AppLogger.i("KeepAliveService", "Flags dropped on unlock ($reason), applying quietly")
                    ImmersiveController.applyQuietHide(
                        context = this@KeepAliveService,
                        refreshPolicy = false,
                        expectedRestoreGen = restoreGen,
                        shouldStillRun = { canActNow() && !wasShadeOpen && !shouldBlockForLockScreen() }
                    )
                } else {
                    return@launch
                }

                delay(800)
                if (!canActNow() || wasShadeOpen || shouldBlockForLockScreen()) return@launch
                val retryGen = ImmersiveController.currentRestoreGeneration()
                if (ImmersiveController.isSystemStateDropped(this@KeepAliveService)) {
                    AppLogger.i("KeepAliveService", "State still dropped after unlock, sending atomic reset")
                    ImmersiveController.hideStatusBar(
                        context = this@KeepAliveService,
                        resetFirst = true,
                        refreshPolicy = true,
                        exitDemo = false,
                        expectedRestoreGen = retryGen,
                        shouldStillRun = { canActNow() && !wasShadeOpen && !shouldBlockForLockScreen() }
                    )
                }
            } catch (_: CancellationException) {
            } catch (e: Throwable) {
                AppLogger.e("KeepAliveService", "Unlock reapply error", e)
            }
        }
    }

    private fun triggerQuietReapply(refreshPolicy: Boolean, reason: String) {
        if (!canActNow() || wasShadeOpen || shouldBlockForLockScreen()) return
        reapplyJob?.cancel()
        reapplyJob = serviceScope.launch(Dispatchers.IO) {
            try {
                if (!canActNow() || wasShadeOpen || shouldBlockForLockScreen()) return@launch
                val restoreGen = ImmersiveController.currentRestoreGeneration()
                AppLogger.i("KeepAliveService", "Quiet reapply ($reason)")
                val oemGuard = PreferencesHelper.isOemClockGuardEnabled(this@KeepAliveService)
                ImmersiveController.hideStatusBar(
                    context = this@KeepAliveService,
                    resetFirst = oemGuard,
                    refreshPolicy = refreshPolicy,
                    exitDemo = false,
                    expectedRestoreGen = restoreGen,
                    shouldStillRun = { canActNow() && !wasShadeOpen && !shouldBlockForLockScreen() }
                )
                if (oemGuard) {
                    lastOemClockRefreshAt = SystemClock.elapsedRealtime()
                }
            } catch (_: CancellationException) {
            } catch (e: Throwable) {
                AppLogger.e("KeepAliveService", "Quiet reapply error", e)
            }
        }
    }

    private fun triggerQuietCheck(reason: String) {
        if (!canActNow() || wasShadeOpen || shouldBlockForLockScreen()) return
        reapplyJob?.cancel()
        reapplyJob = serviceScope.launch(Dispatchers.IO) {
            try {
                if (!canActNow() || wasShadeOpen || shouldBlockForLockScreen()) return@launch
                val restoreGen = ImmersiveController.currentRestoreGeneration()
                if (ImmersiveController.isSystemStateDropped(this@KeepAliveService)) {
                    AppLogger.i("KeepAliveService", "Detected dropped flags ($reason), reapplying")
                    ImmersiveController.applyQuietHide(
                        context = this@KeepAliveService,
                        refreshPolicy = true,
                        expectedRestoreGen = restoreGen,
                        shouldStillRun = { canActNow() && !wasShadeOpen && !shouldBlockForLockScreen() }
                    )
                }
            } catch (_: CancellationException) {
            } catch (e: Throwable) {
                AppLogger.e("KeepAliveService", "Quiet check error", e)
            }
        }
    }

    /**
     * Watches NotificationShade open/close transitions while screen is on and unlocked.
     * Required on Android 12–15 where ACTION_CLOSE_SYSTEM_DIALOGS is blocked (#9, #6).
     */
    private fun startShadeWatcher() {
        shadeWatcherJob?.cancel()
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        shadeWatcherJob = serviceScope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(SHADE_POLL_INTERVAL_MS)
                if (pm?.isInteractive != true) {
                    wasShadeOpen = false
                    break
                }
                if (!canActNow()) continue
                val watchClose = PreferencesHelper.isReapplyOnShadeCloseEnabled(this@KeepAliveService)
                val revealInShade = PreferencesHelper.isRevealInShadeEnabled(this@KeepAliveService)
                if (!watchClose && !revealInShade) {
                    wasShadeOpen = false
                    continue
                }
                if (km?.isKeyguardLocked == true) {
                    wasShadeOpen = false
                    continue
                }

                try {
                    val isOpen = ImmersiveController.isShadeCurrentlyOpen()
                    if (isOpen && !wasShadeOpen) {
                        wasShadeOpen = true
                        if (revealInShade) {
                            AppLogger.i("KeepAliveService", "Shade opened -> revealing clock/icons")
                            ImmersiveController.revealForShade()
                        }
                    } else if (!isOpen && wasShadeOpen) {
                        wasShadeOpen = false
                        if (revealInShade) {
                            // revealForShade() already cleared flags on open; apply quietly without sending `none` again!
                            AppLogger.i("KeepAliveService", "Shade closed -> re-hiding quietly (after reveal)")
                            ImmersiveController.applyQuietHide(
                                context = this@KeepAliveService,
                                refreshPolicy = false,
                                shouldStillRun = { canActNow() && !wasShadeOpen }
                            )
                        } else if (watchClose) {
                            val oemGuard = PreferencesHelper.isOemClockGuardEnabled(this@KeepAliveService)
                            val restoreGen = ImmersiveController.currentRestoreGeneration()
                            if (oemGuard) {
                                AppLogger.i("KeepAliveService", "Shade closed -> OEM Clock Guard reapply")
                                ImmersiveController.hideStatusBar(
                                    context = this@KeepAliveService,
                                    resetFirst = true,
                                    refreshPolicy = false,
                                    exitDemo = false,
                                    expectedRestoreGen = restoreGen,
                                    shouldStillRun = { canActNow() && !wasShadeOpen }
                                )
                                lastOemClockRefreshAt = SystemClock.elapsedRealtime()
                            } else if (ImmersiveController.isSystemStateDropped(this@KeepAliveService)) {
                                AppLogger.i("KeepAliveService", "Shade closed -> dropped flags reapplied quietly")
                                ImmersiveController.applyQuietHide(
                                    context = this@KeepAliveService,
                                    refreshPolicy = false,
                                    expectedRestoreGen = restoreGen,
                                    shouldStillRun = { canActNow() && !wasShadeOpen }
                                )
                            } else {
                                val fullHide = PreferencesHelper.isHideClockGroup(this@KeepAliveService) &&
                                    PreferencesHelper.isHideSystemIcons(this@KeepAliveService) &&
                                    PreferencesHelper.isHideNotificationIcons(this@KeepAliveService)
                                if (fullHide) {
                                    // MagicOS 9 / OneUI 6 (#9): refresh policy_control only without resetting mDisabled1
                                    ImmersiveController.refreshPolicyOnly(expectedRestoreGen = restoreGen)
                                }
                            }
                        }
                    }
                } catch (_: CancellationException) {
                    break
                } catch (_: Throwable) {
                }
            }
        }
    }

    /**
     * Periodic safety watcher:
     * - Pixel/AOSP/Samsung (OEM Clock Guard OFF): ONLY reapplies if flags/policy dropped -> ZERO blinking (#7).
     * - Vivo/OriginOS (OEM Clock Guard ON): atomic refresh every 3 minutes to keep clock hidden (#8).
     */
    private fun startPeriodicWatcher() {
        periodicJob?.cancel()
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        periodicJob = serviceScope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(PERIODIC_CHECK_INTERVAL_MS)
                if (PreferencesHelper.getPendingTargetHidden(this@KeepAliveService) != null) {
                    reconcilePendingTargetHidden(reason = "periodic", restartWatchers = false)
                    continue
                }
                if (pm?.isInteractive != true || km?.isKeyguardLocked == true) continue
                if (shadeWatcherJob?.isActive != true) {
                    withContext(Dispatchers.Main) { startShadeWatcher() }
                }
                if (PreferencesHelper.isAppRulesActive(this@KeepAliveService) && appRuleJob?.isActive != true) {
                    withContext(Dispatchers.Main) { startAppRuleWatcher() }
                }
                if (!canActNow() || wasShadeOpen) continue

                try {
                    val oemGuard = PreferencesHelper.isOemClockGuardEnabled(this@KeepAliveService)
                    val now = SystemClock.elapsedRealtime()
                    val restoreGen = ImmersiveController.currentRestoreGeneration()
                    if (oemGuard && now - lastOemClockRefreshAt >= OEM_CLOCK_GUARD_INTERVAL_MS) {
                        AppLogger.d("KeepAliveService", "Periodic OEM Clock Guard atomic refresh")
                        ImmersiveController.hideStatusBar(
                            context = this@KeepAliveService,
                            resetFirst = true,
                            refreshPolicy = false,
                            exitDemo = false,
                            expectedRestoreGen = restoreGen,
                            shouldStillRun = { canActNow() && !wasShadeOpen }
                        )
                        lastOemClockRefreshAt = now
                    } else if (ImmersiveController.isSystemStateDropped(this@KeepAliveService)) {
                        AppLogger.i("KeepAliveService", "Periodic check detected dropped state -> reapplying quietly")
                        ImmersiveController.applyQuietHide(
                            context = this@KeepAliveService,
                            refreshPolicy = true,
                            expectedRestoreGen = restoreGen,
                            shouldStillRun = { canActNow() && !wasShadeOpen }
                        )
                    }
                } catch (_: CancellationException) {
                    break
                } catch (_: Throwable) {
                }
            }
        }
    }

    /**
     * Per-app rules watcher: polls the foreground package while the screen is on
     * and unlocked, applying rule decisions on transitions only.
     * - SELECTED_ONLY: hides only while selected apps are open.
     * - ALL_EXCEPT: hides everywhere except while selected apps are open.
     * Stops itself cleanly after restoring rule overrides when disabled/empty.
     */
    private fun startAppRuleWatcher(immediate: Boolean = false) {
        appRuleJob?.cancel()
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        appRuleJob = serviceScope.launch(Dispatchers.IO) {
            var firstIteration = true
            var cleanupBackoffMs = APP_RULE_POLL_INTERVAL_MS
            while (isActive) {
                if (!firstIteration || !immediate) {
                    delay(cleanupBackoffMs)
                }
                firstIteration = false
                try {
                    if (!PreferencesHelper.isAppRulesActive(this@KeepAliveService)) {
                        val stopStartId = lastStartId
                        var cleanupFailed = false
                        val curOverride = ruleStateMutex.withLock { ruleOverride }
                        if (curOverride != RULE_NONE) {
                            val wasHidden = curOverride == RULE_HIDDEN
                            val wasShown = curOverride == RULE_SHOWN
                            val desiredGlobal = PreferencesHelper.isTargetHidden(this@KeepAliveService)
                            if (!ShizukuManager.hasPermission()) {
                                cleanupFailed = true
                                if (PreferencesHelper.getPendingTargetHidden(this@KeepAliveService) == null) {
                                    PreferencesHelper.setPendingTargetHidden(
                                        this@KeepAliveService, desiredGlobal
                                    )
                                }
                                cleanupBackoffMs = (cleanupBackoffMs * 2L).coerceAtMost(60_000L)
                            } else {
                                var failed = false
                                if (wasHidden && !desiredGlobal) {
                                    failed = ImmersiveController.resetToDefault(this@KeepAliveService).isFailure
                                }
                                if (wasShown && desiredGlobal) {
                                    failed = ImmersiveController.applyQuietHide(
                                        context = this@KeepAliveService,
                                        refreshPolicy = false,
                                        shouldStillRun = {
                                            PreferencesHelper.isTargetHidden(this@KeepAliveService) &&
                                                PreferencesHelper.getPendingTargetHidden(this@KeepAliveService) != false
                                        }
                                    ).isFailure
                                }
                                if (!failed) {
                                    ruleStateMutex.withLock {
                                        ruleOverride = RULE_NONE
                                        lastFgPackage = null
                                    }
                                    cleanupBackoffMs = APP_RULE_POLL_INTERVAL_MS
                                } else {
                                    cleanupFailed = true
                                    if (PreferencesHelper.getPendingTargetHidden(this@KeepAliveService) == null) {
                                        PreferencesHelper.setPendingTargetHidden(
                                            this@KeepAliveService, desiredGlobal
                                        )
                                    }
                                    ruleStateMutex.withLock { lastFgPackage = null }
                                    cleanupBackoffMs = (cleanupBackoffMs * 2L).coerceAtMost(60_000L)
                                    AppLogger.w("KeepAliveService", "Rule cleanup restore failed; pending kept for retry (${cleanupBackoffMs}ms)")
                                }
                            }
                        } else {
                            ruleStateMutex.withLock { lastFgPackage = null }
                            cleanupBackoffMs = APP_RULE_POLL_INTERVAL_MS
                        }
                        if (shouldStopIdleService(
                                cleanupFailed = cleanupFailed,
                                shouldKeepAlive = PreferencesHelper.shouldKeepAlive(this@KeepAliveService),
                                hasPendingTransition = PreferencesHelper.getPendingTargetHidden(this@KeepAliveService) != null
                            )
                        ) {
                            AppLogger.i("KeepAliveService", "No active app rules, persistent hide, or pending transition -> stopping")
                            withContext(Dispatchers.Main) { stopIfLatestStart(stopStartId) }
                            break
                        }
                        if (!cleanupFailed && pm?.isInteractive != true) break
                        continue
                    }
                    cleanupBackoffMs = APP_RULE_POLL_INTERVAL_MS
                    if (pm?.isInteractive != true) break
                    if (km?.isKeyguardLocked == true) continue
                    if (!ShizukuManager.hasPermission()) continue

                    val fg = ImmersiveController.currentForegroundPackage() ?: continue
                    if (fg == "com.android.systemui") continue
                    val shouldApply = ruleStateMutex.withLock {
                        if (fg == lastFgPackage) false
                        else {
                            lastFgPackage = fg
                            true
                        }
                    }
                    if (!shouldApply) continue
                    applyRuleForPackage(fg)
                } catch (_: CancellationException) {
                    break
                } catch (_: Throwable) {
                }
            }
        }
    }

    private suspend fun applyRuleForPackage(pkg: String) {
        val rules = PreferencesHelper.getAppRules(this)
        val rulesEnabled = PreferencesHelper.isAppRulesEnabled(this)
        val mode = PreferencesHelper.getAppRulesGlobalMode(this)
        val hasExplicitMode = PreferencesHelper.hasExplicitAppRulesMode(this)
        val targetHidden = PreferencesHelper.isTargetHidden(this)
        val decision = PreferencesHelper.evaluateAppRuleDecision(
            pkg = pkg,
            rulesEnabled = rulesEnabled,
            mode = mode,
            hasExplicitMode = hasExplicitMode,
            rules = rules
        )
        val curOverride = ruleStateMutex.withLock { ruleOverride }
        when (decision) {
            AppRuleDecision.HIDE -> {
                if (PreferencesHelper.getPendingTargetHidden(this) == false) {
                    AppLogger.d("KeepAliveService", "App rule HIDE deferred by pending show: $pkg")
                    ruleStateMutex.withLock { lastFgPackage = null }
                    return
                }
                if (!PreferencesHelper.hasAnyHiddenGroup(this)) {
                    return
                }
                if (curOverride != RULE_HIDDEN) {
                    AppLogger.i("KeepAliveService", "App rule HIDE ($mode): $pkg")
                    val res = ImmersiveController.applyQuietHide(
                        context = this,
                        refreshPolicy = false,
                        shouldStillRun = {
                            PreferencesHelper.getPendingTargetHidden(this) != false
                        }
                    )
                    if (res.isSuccess) {
                        ruleStateMutex.withLock { ruleOverride = RULE_HIDDEN }
                    } else {
                        ruleStateMutex.withLock { lastFgPackage = null }
                        AppLogger.w("KeepAliveService", "App rule HIDE failed, will retry: $pkg")
                    }
                }
            }
            AppRuleDecision.SHOW -> {
                if (curOverride != RULE_SHOWN) {
                    AppLogger.i("KeepAliveService", "App rule SHOW ($mode): $pkg")
                    reapplyJob?.cancel()
                    val needsRestore = curOverride == RULE_HIDDEN ||
                        ImmersiveController.isCurrentlyHidden(this)
                    if (needsRestore) {
                        val res = ImmersiveController.resetToDefault(this)
                        if (res.isFailure) {
                            ruleStateMutex.withLock { lastFgPackage = null }
                            AppLogger.w("KeepAliveService", "App rule SHOW restore failed, will retry: $pkg")
                            return
                        }
                    }
                    ruleStateMutex.withLock { ruleOverride = RULE_SHOWN }
                }
            }
            AppRuleDecision.DEFAULT -> {
                when (curOverride) {
                    RULE_HIDDEN -> {
                        if (!targetHidden) {
                            reapplyJob?.cancel()
                            val res = ImmersiveController.resetToDefault(this)
                            if (res.isSuccess) ruleStateMutex.withLock { ruleOverride = RULE_NONE }
                            else {
                                ruleStateMutex.withLock { lastFgPackage = null }
                                AppLogger.w("KeepAliveService", "Rule exit (hidden->default) restore failed, will retry: $pkg")
                            }
                        } else {
                            ruleStateMutex.withLock { ruleOverride = RULE_NONE }
                        }
                    }
                    RULE_SHOWN -> {
                        if (targetHidden && PreferencesHelper.getPendingTargetHidden(this) != false) {
                            val res = ImmersiveController.applyQuietHide(
                                context = this,
                                refreshPolicy = false,
                                shouldStillRun = {
                                    PreferencesHelper.isTargetHidden(this) &&
                                        PreferencesHelper.getPendingTargetHidden(this) != false
                                }
                            )
                            if (res.isSuccess) ruleStateMutex.withLock { ruleOverride = RULE_NONE }
                            else {
                                ruleStateMutex.withLock { lastFgPackage = null }
                                AppLogger.w("KeepAliveService", "Rule exit (shown->default) hide failed, will retry: $pkg")
                            }
                        } else {
                            ruleStateMutex.withLock { ruleOverride = RULE_NONE }
                        }
                    }
                    else -> Unit
                }
            }
        }
    }
}
