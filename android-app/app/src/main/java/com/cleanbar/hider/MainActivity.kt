package com.cleanbar.hider

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.cleanbar.hider.shizuku.ShizukuManager
import com.cleanbar.hider.util.AppLogger
import com.cleanbar.hider.util.UpdateChecker
import com.cleanbar.hider.util.UpdateNotificationHelper
import java.io.File
import com.cleanbar.hider.ui.AppRulesScreen
import com.cleanbar.hider.ui.CleanBarMainShell
import com.cleanbar.hider.ui.MainTab
import com.cleanbar.hider.ui.PermissionsScreen
import com.cleanbar.hider.ui.ThemesScreen
import com.cleanbar.hider.ui.theme.CleanBarTheme
import com.cleanbar.hider.ui.tintedInsetBg
import com.sachinmandawi.themes.AppThemeMeta
import com.sachinmandawi.themes.AppThemePalette
import com.sachinmandawi.themes.ThemePreferences
import rikka.shizuku.Shizuku

enum class AppScreen {
    MAIN,
    APP_RULES,
    PERMISSIONS,
    THEMES
}

class MainActivity : ComponentActivity() {

    private var isShizukuActive by mutableStateOf(false)
    private var hasShizukuPermission by mutableStateOf(false)
    private var shizukuResultSeq by mutableIntStateOf(0)
    private var shizukuLastGranted by mutableStateOf<Boolean?>(null)
    private var shizukuActivityLeftSeq by mutableIntStateOf(0)

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        runOnUiThread { checkShizukuStatus() }
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        runOnUiThread { checkShizukuStatus() }
    }

    private val notificationPermissionLauncher =
        registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { /* handled */ }

    fun requestNotificationPermission() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            if (androidx.core.content.ContextCompat.checkSelfPermission(
                    this,
                    android.Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // Defined as a field so it can be properly added AND removed from Shizuku
    private val requestPermissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            val granted = (grantResult == PackageManager.PERMISSION_GRANTED)
            AppLogger.i(
                "MainActivity",
                "Shizuku permission callback: requestCode=$requestCode grantResult=$grantResult granted=$granted"
            )
            ShizukuManager.recordPermissionEvent("callback(code=$requestCode,granted=$granted)")
            if (requestCode == ShizukuManager.SHIZUKU_REQ_CODE && !isFinishing && !isDestroyed) {
                runOnUiThread {
                    isShizukuActive = ShizukuManager.isShizukuAvailable()
                    hasShizukuPermission = ShizukuManager.hasPermission()
                    shizukuLastGranted = granted
                    shizukuResultSeq++
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Enable edge-to-edge matching default Sakura light theme (updated dynamically in Compose)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        super.onCreate(savedInstanceState)

        // Disable contrast scrims on Android 10+ and match Sakura default background
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }
        window.decorView.setBackgroundColor(android.graphics.Color.parseColor("#FFF7F9"))

        try {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            // Register permission result listener at activity start (not only on request)
            Shizuku.addRequestPermissionResultListener(requestPermissionResultListener)
        } catch (e: Throwable) {
            AppLogger.w("MainActivity", "Failed to register Shizuku listeners", e)
        }

        checkShizukuStatus()

        // AdMob: gather UMP consent, then initialize ads
        com.cleanbar.hider.ads.AdsManager.initialize(this)

        com.cleanbar.hider.util.AppLogger.installCrashCapture(this)

        handleInstallUpdateIntent(intent)
        UpdateNotificationHelper.schedulePeriodicCheck(applicationContext)

        setContent {
            val themePrefs = remember { ThemePreferences.getInstance(applicationContext) }
            val unlockManager = remember { com.cleanbar.hider.ads.ThemeUnlockManager.getInstance(applicationContext) }
            val rawSelection by themePrefs.selection.collectAsState()
            val unlockedIds by unlockManager.unlockedIds.collectAsState()
            val selection = com.cleanbar.hider.ads.ThemeUnlockRules.resolveSafeSelection(
                selection = rawSelection,
                unlockedIds = unlockedIds,
                supportsMaterial = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
            )
            val unlockedThemeCount = com.cleanbar.hider.ads.ThemeUnlockRules.unlockedCatalogCount(unlockedIds)
            val totalThemeCount = com.sachinmandawi.themes.ThemeCatalog.all.size

            CleanBarTheme(
                themeMode = selection.mode,
                lightThemeId = selection.lightThemeId,
                darkThemeId = selection.darkThemeId
            ) {
                val c = AppThemePalette
                val meta = AppThemeMeta
                val backdrop = tintedInsetBg()
                val view = LocalView.current
                if (!view.isInEditMode) {
                    SideEffect {
                        window.decorView.setBackgroundColor(backdrop.toArgb())
                        WindowCompat.getInsetsController(window, view).apply {
                            isAppearanceLightStatusBars = !meta.isDark
                            isAppearanceLightNavigationBars = !meta.isDark
                        }
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = backdrop
                ) {
                    var currentScreenName by rememberSaveable { mutableStateOf(AppScreen.MAIN.name) }
                    var selectedTabName by rememberSaveable { mutableStateOf(MainTab.STATUS_BAR.name) }
                    val currentScreen = runCatching { AppScreen.valueOf(currentScreenName) }.getOrDefault(AppScreen.MAIN)
                    val selectedTab = runCatching { MainTab.valueOf(selectedTabName) }.getOrDefault(MainTab.STATUS_BAR)

                    BackHandler(enabled = currentScreen != AppScreen.MAIN) {
                        selectedTabName = if (currentScreen == AppScreen.APP_RULES) {
                            MainTab.STATUS_BAR.name
                        } else {
                            MainTab.SETTINGS.name
                        }
                        currentScreenName = AppScreen.MAIN.name
                    }

                    AnimatedContent(
                        targetState = currentScreen,
                        transitionSpec = {
                            if (targetState.ordinal > initialState.ordinal) {
                                (slideInHorizontally(
                                    animationSpec = tween(260, easing = FastOutSlowInEasing),
                                    initialOffsetX = { width -> (width * 0.25f).toInt() }
                                ) + fadeIn(animationSpec = tween(260, easing = FastOutSlowInEasing))).togetherWith(
                                    slideOutHorizontally(
                                        animationSpec = tween(260, easing = FastOutSlowInEasing),
                                        targetOffsetX = { width -> -(width * 0.15f).toInt() }
                                    ) + fadeOut(animationSpec = tween(160, easing = FastOutSlowInEasing))
                                )
                            } else {
                                (slideInHorizontally(
                                    animationSpec = tween(260, easing = FastOutSlowInEasing),
                                    initialOffsetX = { width -> -(width * 0.15f).toInt() }
                                ) + fadeIn(animationSpec = tween(260, easing = FastOutSlowInEasing))).togetherWith(
                                    slideOutHorizontally(
                                        animationSpec = tween(260, easing = FastOutSlowInEasing),
                                        targetOffsetX = { width -> (width * 0.25f).toInt() }
                                    ) + fadeOut(animationSpec = tween(160, easing = FastOutSlowInEasing))
                                )
                            }
                        },
                        label = "ScreenTransition"
                    ) { screen ->
                        when (screen) {
                            AppScreen.MAIN -> {
                                CleanBarMainShell(
                                    selectedTab = selectedTab,
                                    onSelectTab = { selectedTabName = it.name },
                                    isShizukuActive = isShizukuActive,
                                    hasShizukuPermission = hasShizukuPermission,
                                    onRefreshStatus = { checkShizukuStatus() },
                                    onRequestPermission = { ShizukuManager.requestPermission() },
                                    onRequestNotificationPermission = { requestNotificationPermission() },
                                    onOpenAppRules = { currentScreenName = AppScreen.APP_RULES.name },
                                    onOpenPermissions = { currentScreenName = AppScreen.PERMISSIONS.name },
                                    onOpenThemes = { currentScreenName = AppScreen.THEMES.name },
                                    unlockedThemeCount = unlockedThemeCount,
                                    totalThemeCount = totalThemeCount
                                )
                            }
                            AppScreen.APP_RULES -> {
                                AppRulesScreen(
                                    onRequestPermission = { ShizukuManager.requestPermission() },
                                    onRefreshStatus = { checkShizukuStatus() },
                                    onRequestNotificationPermission = { requestNotificationPermission() },
                                    onBack = {
                                        selectedTabName = MainTab.STATUS_BAR.name
                                        currentScreenName = AppScreen.MAIN.name
                                    },
                                    backEnabled = currentScreen == AppScreen.APP_RULES
                                )
                            }
                            AppScreen.PERMISSIONS -> {
                                PermissionsScreen(
                                    isShizukuActive = isShizukuActive,
                                    hasShizukuPermission = hasShizukuPermission,
                                    shizukuResultSeq = shizukuResultSeq,
                                    shizukuLastGranted = shizukuLastGranted,
                                    shizukuActivityLeftSeq = shizukuActivityLeftSeq,
                                    onRequestShizukuPermission = { ShizukuManager.requestPermission() },
                                    onRefreshShizukuStatus = { checkShizukuStatus() },
                                    onBack = {
                                        selectedTabName = MainTab.SETTINGS.name
                                        currentScreenName = AppScreen.MAIN.name
                                    },
                                    backEnabled = currentScreen == AppScreen.PERMISSIONS
                                )
                            }
                            AppScreen.THEMES -> {
                                ThemesScreen(
                                    themeMode = selection.mode,
                                    lightThemeId = selection.lightThemeId,
                                    darkThemeId = selection.darkThemeId,
                                    unlockedIds = unlockedIds,
                                    onUnlockId = unlockManager::unlock,
                                    onSetThemeMode = themePrefs::setMode,
                                    onSelectTheme = themePrefs::selectTheme,
                                    onBack = {
                                        selectedTabName = MainTab.SETTINGS.name
                                        currentScreenName = AppScreen.MAIN.name
                                    },
                                    backEnabled = currentScreen == AppScreen.THEMES
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun handleInstallUpdateIntent(intent: Intent?) {
        val apkPath = intent?.getStringExtra(UpdateNotificationHelper.EXTRA_INSTALL_UPDATE_PATH)
        if (apkPath.isNullOrBlank()) return
        // Clear extra immediately so recreation/config changes do not re-trigger install
        intent.removeExtra(UpdateNotificationHelper.EXTRA_INSTALL_UPDATE_PATH)
        val updatesDir = try {
            File(cacheDir, "updates").canonicalFile
        } catch (_: Throwable) {
            return
        }
        val resolvedApk = try {
            File(apkPath).canonicalFile
        } catch (_: Throwable) {
            return
        }
        val inUpdatesDir = resolvedApk.path.startsWith(updatesDir.path + File.separator)
        if (!inUpdatesDir || !resolvedApk.exists() || !resolvedApk.isFile) {
            AppLogger.w("MainActivity", "Update APK missing or invalid path: $apkPath")
            Toast.makeText(this, "Downloaded update file not found", Toast.LENGTH_SHORT).show()
            return
        }
        UpdateChecker.installDownloadedApk(this, resolvedApk).onFailure { err ->
            AppLogger.e("MainActivity", "Failed to launch installer for update APK", err)
            Toast.makeText(this, err.message ?: "Could not open installer", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleInstallUpdateIntent(intent)
    }

    private fun checkShizukuStatus() {
        isShizukuActive = ShizukuManager.isShizukuAvailable()
        hasShizukuPermission = ShizukuManager.hasPermission()
    }

    override fun onPause() {
        super.onPause()
        shizukuActivityLeftSeq++
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) {
            shizukuActivityLeftSeq++
        }
    }

    override fun onResume() {
        super.onResume()
        checkShizukuStatus()
    }

    override fun onDestroy() {
        super.onDestroy()
        com.cleanbar.hider.ads.AdsManager.cancelPendingRequests(this)
        try {
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
            Shizuku.removeRequestPermissionResultListener(requestPermissionResultListener)
        } catch (e: Throwable) {
            AppLogger.w("MainActivity", "Failed to remove Shizuku listeners", e)
        }
    }
}
