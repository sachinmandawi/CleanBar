package com.cleanbar.hider

import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.cleanbar.hider.shizuku.ShizukuManager
import com.cleanbar.hider.ui.AboutScreen
import com.cleanbar.hider.ui.AnimationScreen
import com.cleanbar.hider.ui.AppRulesScreen
import com.cleanbar.hider.ui.BatteryScreen
import com.cleanbar.hider.ui.DonatePage
import com.cleanbar.hider.ui.MainScreen
import com.cleanbar.hider.ui.StatusBarScreen
import com.cleanbar.hider.ui.ThemesScreen
import com.cleanbar.hider.ui.theme.CleanBarTheme
import com.sachinmandawi.themes.AppThemeMeta
import com.sachinmandawi.themes.AppThemePalette
import com.sachinmandawi.themes.ThemePreferences
import rikka.shizuku.Shizuku

enum class AppScreen {
    MAIN,
    STATUS_BAR,
    BATTERY,
    ANIMATION,
    APP_RULES,
    ABOUT,
    THEMES,
    DONATE
}

class MainActivity : ComponentActivity() {

    private var isShizukuActive by mutableStateOf(false)
    private var hasShizukuPermission by mutableStateOf(false)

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
            if (requestCode == ShizukuManager.SHIZUKU_REQ_CODE) {
                runOnUiThread {
                    hasShizukuPermission = (grantResult == PackageManager.PERMISSION_GRANTED)
                    isShizukuActive = ShizukuManager.isShizukuAvailable()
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
        } catch (ignored: Throwable) {}

        checkShizukuStatus()

        com.cleanbar.hider.util.AppLogger.installCrashCapture(this)

        setContent {
            val themePrefs = remember { ThemePreferences(applicationContext) }
            val selection by themePrefs.selection.collectAsState()

            CleanBarTheme(
                themeMode = selection.mode,
                lightThemeId = selection.lightThemeId,
                darkThemeId = selection.darkThemeId
            ) {
                val c = AppThemePalette
                val meta = AppThemeMeta
                val view = LocalView.current
                if (!view.isInEditMode) {
                    SideEffect {
                        window.decorView.setBackgroundColor(c.bg.toArgb())
                        WindowCompat.getInsetsController(window, view).apply {
                            isAppearanceLightStatusBars = !meta.isDark
                            isAppearanceLightNavigationBars = !meta.isDark
                        }
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = c.bg
                ) {
                    var currentScreen by remember { mutableStateOf(AppScreen.MAIN) }

                    AnimatedContent(
                        targetState = currentScreen,
                        transitionSpec = {
                            if (targetState.ordinal > initialState.ordinal) {
                                (slideInHorizontally(
                                    animationSpec = tween(280, easing = FastOutSlowInEasing),
                                    initialOffsetX = { width -> (width * 0.25f).toInt() }
                                ) + fadeIn(animationSpec = tween(280, easing = FastOutSlowInEasing))).togetherWith(
                                    slideOutHorizontally(
                                        animationSpec = tween(280, easing = FastOutSlowInEasing),
                                        targetOffsetX = { width -> -(width * 0.15f).toInt() }
                                    ) + fadeOut(animationSpec = tween(180, easing = FastOutSlowInEasing))
                                )
                            } else {
                                (slideInHorizontally(
                                    animationSpec = tween(280, easing = FastOutSlowInEasing),
                                    initialOffsetX = { width -> -(width * 0.15f).toInt() }
                                ) + fadeIn(animationSpec = tween(280, easing = FastOutSlowInEasing))).togetherWith(
                                    slideOutHorizontally(
                                        animationSpec = tween(280, easing = FastOutSlowInEasing),
                                        targetOffsetX = { width -> (width * 0.25f).toInt() }
                                    ) + fadeOut(animationSpec = tween(180, easing = FastOutSlowInEasing))
                                )
                            }
                        },
                        label = "ScreenTransition"
                    ) { screen ->
                        when (screen) {
                            AppScreen.MAIN -> {
                                MainScreen(
                                    isShizukuActive = isShizukuActive,
                                    hasShizukuPermission = hasShizukuPermission,
                                    onRefreshStatus = { checkShizukuStatus() },
                                    onNavigateToStatusBar = { currentScreen = AppScreen.STATUS_BAR },
                                    onNavigateToBattery = { currentScreen = AppScreen.BATTERY },
                                    onNavigateToAnimation = { currentScreen = AppScreen.ANIMATION },
                                    onNavigateToAppRules = { currentScreen = AppScreen.APP_RULES },
                                    onNavigateToAbout = { currentScreen = AppScreen.ABOUT }
                                )
                            }
                            AppScreen.STATUS_BAR -> {
                                StatusBarScreen(
                                    isShizukuActive = isShizukuActive,
                                    hasShizukuPermission = hasShizukuPermission,
                                    onRequestPermission = {
                                        ShizukuManager.requestPermission(requestPermissionResultListener)
                                    },
                                    onRefreshStatus = { checkShizukuStatus() },
                                    onRequestNotificationPermission = { requestNotificationPermission() },
                                    onBack = { currentScreen = AppScreen.MAIN }
                                )
                            }
                            AppScreen.BATTERY -> {
                                BatteryScreen(
                                    isShizukuActive = isShizukuActive,
                                    hasShizukuPermission = hasShizukuPermission,
                                    onRequestPermission = {
                                        ShizukuManager.requestPermission(requestPermissionResultListener)
                                    },
                                    onRefreshStatus = { checkShizukuStatus() },
                                    onBack = { currentScreen = AppScreen.MAIN }
                                )
                            }
                            AppScreen.ANIMATION -> {
                                AnimationScreen(
                                    isShizukuActive = isShizukuActive,
                                    hasShizukuPermission = hasShizukuPermission,
                                    onRequestPermission = {
                                        ShizukuManager.requestPermission(requestPermissionResultListener)
                                    },
                                    onRefreshStatus = { checkShizukuStatus() },
                                    onBack = { currentScreen = AppScreen.MAIN }
                                )
                            }
                            AppScreen.APP_RULES -> {
                                AppRulesScreen(
                                    onRequestPermission = {
                                        ShizukuManager.requestPermission(requestPermissionResultListener)
                                    },
                                    onRefreshStatus = { checkShizukuStatus() },
                                    onRequestNotificationPermission = { requestNotificationPermission() },
                                    onBack = { currentScreen = AppScreen.MAIN }
                                )
                            }
                            AppScreen.ABOUT -> {
                                AboutScreen(
                                    onBack = { currentScreen = AppScreen.MAIN },
                                    onOpenThemes = { currentScreen = AppScreen.THEMES },
                                    onOpenDonate = { currentScreen = AppScreen.DONATE },
                                    themeModeLabel = selection.mode.label,
                                    activeThemeName = meta.displayName,
                                    isShizukuActive = isShizukuActive,
                                    hasShizukuPermission = hasShizukuPermission,
                                    onRequestShizukuPermission = {
                                        ShizukuManager.requestPermission(requestPermissionResultListener)
                                    },
                                    onRefreshShizukuStatus = { checkShizukuStatus() }
                                )
                            }
                            AppScreen.THEMES -> {
                                ThemesScreen(
                                    themeMode = selection.mode,
                                    lightThemeId = selection.lightThemeId,
                                    darkThemeId = selection.darkThemeId,
                                    onSetThemeMode = themePrefs::setMode,
                                    onSelectTheme = themePrefs::selectTheme,
                                    onBack = { currentScreen = AppScreen.ABOUT }
                                )
                            }
                            AppScreen.DONATE -> {
                                DonatePage(
                                    onBack = { currentScreen = AppScreen.ABOUT }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun checkShizukuStatus() {
        isShizukuActive = ShizukuManager.isShizukuAvailable()
        hasShizukuPermission = ShizukuManager.hasPermission()
    }

    override fun onResume() {
        super.onResume()
        checkShizukuStatus()
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
            Shizuku.removeRequestPermissionResultListener(requestPermissionResultListener)
        } catch (ignored: Throwable) {}
    }
}
