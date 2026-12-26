package com.cleanbar.hider.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.cleanbar.hider.BuildConfig
import com.cleanbar.hider.util.AppLogger
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import java.util.concurrent.atomic.AtomicBoolean

/**
 * AdMob integration for CleanBar.
 *
 * - UMP consent is gathered first; ads are only requested when
 *   [ConsentInformation.canRequestAds] allows it.
 * - Debug builds always use Google's test ad unit IDs, release builds use
 *   the real CleanBar ad units. Never click your own live ads.
 * - The interstitial is frequency-capped: it can only show after at least
 *   [MIN_APPLIES_BETWEEN_INTERSTITIALS] successful theme/setup applies and
 *   at least [MIN_INTERSTITIAL_GAP_MS] since the previous interstitial.
 */
object AdsManager {

    // Real CleanBar ad units (release builds only).
    private const val BANNER_AD_UNIT_ID = "ca-app-pub-5003266731020231/4975495937"
    private const val INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-5003266731020231/3662414263"

    // Google's official test ad units (debug builds only).
    private const val TEST_BANNER_AD_UNIT_ID = "ca-app-pub-3940256099942544/9214589741"
    private const val TEST_INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-3940256099942544/1033173712"

    private const val MIN_APPLIES_BETWEEN_INTERSTITIALS = 3
    private const val MIN_INTERSTITIAL_GAP_MS = 90_000L

    private const val PREFS_NAME = "admob_ads"
    private const val KEY_APPLY_COUNT = "theme_apply_count"
    private const val KEY_LAST_INTERSTITIAL_AT = "last_interstitial_at_ms"

    private val initializeStarted = AtomicBoolean(false)

    /** True once UMP consent allows ad requests and the SDK is initialized. */
    var canRequestAds by mutableStateOf(false)
        private set

    /** True when UMP requires showing a privacy options entry point in Settings. */
    var isPrivacyOptionsRequired by mutableStateOf(false)
        private set

    private var interstitialAd: InterstitialAd? = null
    private var interstitialLoading = false

    private val bannerAdUnitId: String
        get() = if (BuildConfig.DEBUG) TEST_BANNER_AD_UNIT_ID else BANNER_AD_UNIT_ID

    private val interstitialAdUnitId: String
        get() = if (BuildConfig.DEBUG) TEST_INTERSTITIAL_AD_UNIT_ID else INTERSTITIAL_AD_UNIT_ID

    /**
     * Gathers UMP consent, then initializes the Mobile Ads SDK and preloads
     * an interstitial. Safe to call from every activity creation; the SDK is
     * initialized at most once per process.
     */
    fun initialize(activity: Activity) {
        val consentInformation = UserMessagingPlatform.getConsentInformation(activity)
        val params = ConsentRequestParameters.Builder().build()

        consentInformation.requestConsentInfoUpdate(
            activity,
            params,
            {
                // Consent info updated; show the form if UMP requires one.
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError ->
                    if (formError != null) {
                        AppLogger.w(
                            "AdsManager",
                            "UMP consent form error ${formError.errorCode}: ${formError.message}"
                        )
                    }
                    updatePrivacyOptionsStatus(consentInformation)
                    if (consentInformation.canRequestAds()) {
                        initializeMobileAds(activity.applicationContext)
                    }
                }
            },
            { requestError ->
                AppLogger.w(
                    "AdsManager",
                    "UMP consent info update failed ${requestError.errorCode}: ${requestError.message}"
                )
                updatePrivacyOptionsStatus(consentInformation)
                // A previous session may already have granted consent.
                if (consentInformation.canRequestAds()) {
                    initializeMobileAds(activity.applicationContext)
                }
            }
        )

        updatePrivacyOptionsStatus(consentInformation)
        // Consent from a previous session may already allow ad requests.
        if (consentInformation.canRequestAds()) {
            initializeMobileAds(activity.applicationContext)
        }
    }

    private fun updatePrivacyOptionsStatus(consentInformation: ConsentInformation) {
        isPrivacyOptionsRequired =
            consentInformation.privacyOptionsRequirementStatus ==
                ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
    }

    /** Reopens the UMP privacy options form so users can update ad consent choices. */
    fun showPrivacyOptionsForm(activity: Activity) {
        val consentInformation = UserMessagingPlatform.getConsentInformation(activity)
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { formError ->
            if (formError != null) {
                AppLogger.w(
                    "AdsManager",
                    "UMP privacy options error ${formError.errorCode}: ${formError.message}"
                )
            }
            updatePrivacyOptionsStatus(consentInformation)
            if (consentInformation.canRequestAds()) {
                initializeMobileAds(activity.applicationContext)
            }
        }
    }

    private fun initializeMobileAds(appContext: Context) {
        if (!initializeStarted.compareAndSet(false, true)) {
            canRequestAds = true
            preloadInterstitial(appContext)
            return
        }
        MobileAds.initialize(appContext) {
            canRequestAds = true
            preloadInterstitial(appContext)
        }
    }

    private fun preloadInterstitial(context: Context) {
        if (!canRequestAds || interstitialAd != null || interstitialLoading) return
        interstitialLoading = true
        InterstitialAd.load(
            context,
            interstitialAdUnitId,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitialLoading = false
                    interstitialAd = ad
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    interstitialLoading = false
                    interstitialAd = null
                    AppLogger.w("AdsManager", "Interstitial failed to load: ${error.message}")
                }
            }
        )
    }

    /**
     * Call after a theme/setup was successfully applied. Shows the capped
     * interstitial only when enough applies and time have passed.
     */
    fun onThemeApplied(activity: Activity) {
        val prefs = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val applyCount = prefs.getInt(KEY_APPLY_COUNT, 0) + 1
        prefs.edit().putInt(KEY_APPLY_COUNT, applyCount).apply()

        if (!canRequestAds) return
        if (applyCount < MIN_APPLIES_BETWEEN_INTERSTITIALS) {
            preloadInterstitial(activity.applicationContext)
            return
        }

        val now = System.currentTimeMillis()
        val lastShownAt = prefs.getLong(KEY_LAST_INTERSTITIAL_AT, 0L)
        if (lastShownAt != 0L && now - lastShownAt < MIN_INTERSTITIAL_GAP_MS) {
            preloadInterstitial(activity.applicationContext)
            return
        }

        val ad = interstitialAd
        if (ad == null) {
            preloadInterstitial(activity.applicationContext)
            return
        }

        interstitialAd = null
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                preloadInterstitial(activity.applicationContext)
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                AppLogger.w("AdsManager", "Interstitial failed to show: ${error.message}")
                preloadInterstitial(activity.applicationContext)
            }
        }
        prefs.edit()
            .putInt(KEY_APPLY_COUNT, 0)
            .putLong(KEY_LAST_INTERSTITIAL_AT, now)
            .apply()
        ad.show(activity)
    }

    /** Anchored adaptive banner shown at the bottom of the home screen. */
    @Composable
    fun BannerAd(modifier: Modifier = Modifier) {
        if (!canRequestAds) return

        val context = LocalContext.current
        val lifecycleOwner = LocalLifecycleOwner.current
        val adSize = remember(context) {
            val widthDp = (context.resources.displayMetrics.widthPixels /
                context.resources.displayMetrics.density).toInt().coerceAtLeast(320)
            AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, widthDp)
        }
        val adView = remember(adSize) {
            AdView(context).apply {
                adUnitId = bannerAdUnitId
                setAdSize(adSize)
                adListener = object : AdListener() {
                    override fun onAdFailedToLoad(error: LoadAdError) {
                        AppLogger.w(
                            "AdsManager",
                            "Banner failed to load (${error.code}): ${error.message}"
                        )
                    }
                }
            }
        }

        // Defer WebView ad request past the initial frame to avoid startup/tab-switch stutter.
        LaunchedEffect(adView) {
            adView.post {
                adView.loadAd(AdRequest.Builder().build())
            }
        }

        DisposableEffect(lifecycleOwner, adView) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> adView.resume()
                    Lifecycle.Event.ON_PAUSE -> adView.pause()
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                adView.destroy()
            }
        }

        val reservedHeight = adSize.height.takeIf { it > 0 } ?: 50
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(reservedHeight.dp)
                .graphicsLayer()
        ) {
            AndroidView(factory = { adView }, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** Finds the host [Activity] for a Compose [Context], if any. */
fun Context.findActivity(): Activity? {
    var ctx: Context = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}
