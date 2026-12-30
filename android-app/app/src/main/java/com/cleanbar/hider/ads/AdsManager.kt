package com.cleanbar.hider.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.cleanbar.hider.BuildConfig
import com.cleanbar.hider.util.AppLogger
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.UserMessagingPlatform
import com.google.android.ump.ConsentRequestParameters
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Opt-in AdMob Rewarded Ads integration for CleanBar.
 *
 * - Zero banners, zero auto-interstitials, zero startup popups.
 * - Rewarded videos ONLY load/play when a user explicitly chooses to unlock a theme.
 * - Debug builds always use Google's official test rewarded ad unit ID.
 * - Release builds use CleanBar's real rewarded ad unit ID.
 */
object AdsManager {

    // Real CleanBar Rewarded Ad Unit (release builds only)
    private const val REWARDED_AD_UNIT_ID = "ca-app-pub-5003266731020231/8285987301"

    // Google's official test Rewarded Ad Unit (debug builds only)
    private const val TEST_REWARDED_AD_UNIT_ID = "ca-app-pub-3940256099942544/5224354917"

    private val initializeStarted = AtomicBoolean(false)

    /** True once UMP consent permits ad requests and MobileAds is initialized. */
    var canRequestAds by mutableStateOf(false)
        private set

    /** True when UMP requires showing a privacy options entry point in Settings. */
    var isPrivacyOptionsRequired by mutableStateOf(false)
        private set

    private var rewardedAd: RewardedAd? = null
    private var rewardedLoading = false
    private val pendingCallbacks = mutableListOf<PendingRewardRequest>()

    private data class PendingRewardRequest(
        val activity: Activity,
        val onLoadingChanged: (Boolean) -> Unit,
        val onRewardEarned: () -> Unit,
        val onClosed: (Boolean) -> Unit,
        val onUnavailable: (String) -> Unit
    )

    private val rewardedAdUnitId: String
        get() = if (BuildConfig.DEBUG) TEST_REWARDED_AD_UNIT_ID else REWARDED_AD_UNIT_ID

    /**
     * Gathers UMP consent silently and initializes MobileAds when permitted.
     * Does NOT show any ads automatically.
     */
    fun initialize(activity: Activity) {
        val consentInformation = UserMessagingPlatform.getConsentInformation(activity)
        val params = ConsentRequestParameters.Builder().build()

        consentInformation.requestConsentInfoUpdate(
            activity,
            params,
            {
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
                if (consentInformation.canRequestAds()) {
                    initializeMobileAds(activity.applicationContext)
                }
            }
        )

        updatePrivacyOptionsStatus(consentInformation)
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
            preloadRewarded(appContext)
            return
        }
        MobileAds.initialize(appContext) {
            canRequestAds = true
            preloadRewarded(appContext)
        }
    }

    fun preloadRewarded(context: Context) {
        if (!canRequestAds || rewardedAd != null || rewardedLoading) return
        rewardedLoading = true
        RewardedAd.load(
            context.applicationContext,
            rewardedAdUnitId,
            AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    rewardedLoading = false
                    rewardedAd = ad
                    dispatchPendingLoaded()
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    rewardedLoading = false
                    rewardedAd = null
                    AppLogger.w(
                        "AdsManager",
                        "Rewarded failed to load (${error.code}): ${error.message}"
                    )
                    dispatchPendingFailure(error.message.ifBlank { "Ad unavailable right now." })
                }
            }
        )
    }

    /**
     * Explicit user-initiated rewarded video flow to unlock a theme permanently.
     * [onRewardEarned] fires strictly inside AdMob's OnUserEarnedRewardListener.
     */
    fun showRewardedUnlock(
        activity: Activity,
        onLoadingChanged: (Boolean) -> Unit,
        onRewardEarned: () -> Unit,
        onClosed: (earned: Boolean) -> Unit,
        onUnavailable: (String) -> Unit
    ) {
        val readyAd = rewardedAd
        if (readyAd != null) {
            presentRewardedAd(readyAd, activity, onRewardEarned, onClosed, onUnavailable)
            return
        }

        onLoadingChanged(true)
        val req = PendingRewardRequest(
            activity = activity,
            onLoadingChanged = onLoadingChanged,
            onRewardEarned = onRewardEarned,
            onClosed = onClosed,
            onUnavailable = onUnavailable
        )

        if (!canRequestAds) {
            // Attempt initializing consent/SDK cleanly on explicit user tap.
            val consentInfo = UserMessagingPlatform.getConsentInformation(activity)
            if (consentInfo.canRequestAds()) {
                pendingCallbacks.add(req)
                initializeMobileAds(activity.applicationContext)
                return
            }
            // Retry consent update once before reporting unavailable.
            consentInfo.requestConsentInfoUpdate(
                activity,
                ConsentRequestParameters.Builder().build(),
                {
                    UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) {
                        updatePrivacyOptionsStatus(consentInfo)
                        if (consentInfo.canRequestAds()) {
                            pendingCallbacks.add(req)
                            initializeMobileAds(activity.applicationContext)
                        } else {
                            onLoadingChanged(false)
                            onUnavailable("Ad consent is required to load rewarded ads.")
                        }
                    }
                },
                { err ->
                    AppLogger.w("AdsManager", "UMP retry failed (${err.errorCode}): ${err.message}")
                    if (consentInfo.canRequestAds()) {
                        pendingCallbacks.add(req)
                        initializeMobileAds(activity.applicationContext)
                    } else {
                        onLoadingChanged(false)
                        onUnavailable("Ad unavailable right now. Check internet & try again.")
                    }
                }
            )
            return
        }

        pendingCallbacks.add(req)
        preloadRewarded(activity.applicationContext)
    }

    private fun dispatchPendingLoaded() {
        val first = pendingCallbacks.firstOrNull() ?: return
        pendingCallbacks.clear()
        first.onLoadingChanged(false)
        val ad = rewardedAd ?: return
        presentRewardedAd(ad, first.activity, first.onRewardEarned, first.onClosed, first.onUnavailable)
    }

    private fun dispatchPendingFailure(message: String) {
        val copy = pendingCallbacks.toList()
        pendingCallbacks.clear()
        copy.forEach {
            it.onLoadingChanged(false)
            it.onUnavailable(message)
        }
    }

    private fun presentRewardedAd(
        ad: RewardedAd,
        activity: Activity,
        onRewardEarned: () -> Unit,
        onClosed: (earned: Boolean) -> Unit,
        onUnavailable: (String) -> Unit
    ) {
        if (activity.isFinishing || activity.isDestroyed) {
            onUnavailable("Please reopen the app and try again.")
            return
        }
        rewardedAd = null
        var earned = false

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                onClosed(earned)
                preloadRewarded(activity.applicationContext)
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                AppLogger.w("AdsManager", "Rewarded failed to show (${error.code}): ${error.message}")
                onUnavailable("Ad could not be shown. Try again.")
                preloadRewarded(activity.applicationContext)
            }
        }

        ad.show(activity) { _ ->
            earned = true
            onRewardEarned()
        }
    }
}

/** Finds the host [Activity] for a Compose [Context], if any. */
fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}
