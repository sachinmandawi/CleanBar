package com.cleanbar.hider.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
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
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Opt-in AdMob Rewarded Ads integration for CleanBar.
 *
 * - Zero banners, zero auto-interstitials, zero startup popups.
 * - Preloads a rewarded ad silently once UMP consent allows so unlocks open fast;
 *   rewarded videos ONLY play when a user explicitly taps Watch Ad for a theme.
 * - Debug builds always use Google's official test rewarded ad unit ID and App ID.
 * - Release builds use CleanBar's real rewarded ad unit ID and App ID.
 */
object AdsManager {

    // Real CleanBar Rewarded Ad Unit (release builds only)
    private const val REWARDED_AD_UNIT_ID = "ca-app-pub-5003266731020231/8285987301"

    // Google's official test Rewarded Ad Unit (debug builds only)
    private const val TEST_REWARDED_AD_UNIT_ID = "ca-app-pub-3940256099942544/5224354917"

    // AdMob expires cached rewarded ads after ~1 hour; refresh at 55 minutes.
    private const val REWARDED_AD_EXPIRY_MS = 55L * 60L * 1000L
    private const val LOAD_TIMEOUT_MS = 15_000L

    private val mainHandler = Handler(Looper.getMainLooper())
    private val initializeStarted = AtomicBoolean(false)
    private val isSdkInitialized = AtomicBoolean(false)
    private val requestIdGen = AtomicLong(0L)

    /** True once UMP consent permits ad requests and MobileAds finishes initializing. */
    var canRequestAds by mutableStateOf(false)
        private set

    /** True when UMP requires showing a privacy options entry point in Settings. */
    var isPrivacyOptionsRequired by mutableStateOf(false)
        private set

    private var rewardedAd: RewardedAd? = null
    private var rewardedLoadedAtMs: Long = 0L
    private var rewardedLoading = false
    private var isShowingAd = false
    private var consentUpdateInFlight = false
    private var latestConsentActivityRef: WeakReference<Activity>? = null
    private val pendingCallbacks = mutableListOf<PendingRewardRequest>()

    private data class PendingRewardRequest(
        val id: Long,
        val activityRef: WeakReference<Activity>,
        val onLoadingChanged: (Boolean) -> Unit,
        val onRewardEarned: () -> Unit,
        val onClosed: (Boolean) -> Unit,
        val onUnavailable: (String) -> Unit,
        var timeoutRunnable: Runnable? = null
    )

    private val rewardedAdUnitId: String
        get() = if (BuildConfig.DEBUG) TEST_REWARDED_AD_UNIT_ID else REWARDED_AD_UNIT_ID

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun isActivityUsable(activity: Activity?): Boolean =
        activity != null && !activity.isFinishing && !activity.isDestroyed

    private fun clearAdCache() {
        rewardedAd = null
        rewardedLoadedAtMs = 0L
    }

    private fun getFreshRewardedAd(): RewardedAd? {
        val ad = rewardedAd ?: return null
        val age = SystemClock.elapsedRealtime() - rewardedLoadedAtMs
        if (rewardedLoadedAtMs <= 0L || age >= REWARDED_AD_EXPIRY_MS) {
            clearAdCache()
            return null
        }
        return ad
    }

    /**
     * Gathers UMP consent silently and initializes MobileAds when permitted.
     * Does NOT show any ads automatically.
     */
    fun initialize(activity: Activity) = runOnMain {
        val appContext = activity.applicationContext
        if (isActivityUsable(activity)) {
            latestConsentActivityRef = WeakReference(activity)
        }
        val consentInformation = UserMessagingPlatform.getConsentInformation(appContext)
        updatePrivacyOptionsStatus(consentInformation)
        if (consentInformation.canRequestAds()) {
            initializeMobileAds(appContext)
        } else {
            handleConsentWithdrawn()
        }

        if (consentUpdateInFlight) return@runOnMain
        consentUpdateInFlight = true
        val params = ConsentRequestParameters.Builder().build()

        consentInformation.requestConsentInfoUpdate(
            activity,
            params,
            {
                runOnMain {
                    consentUpdateInFlight = false
                    val act = latestConsentActivityRef?.get()?.takeIf { isActivityUsable(it) }
                    if (act == null) {
                        updatePrivacyOptionsStatus(consentInformation)
                        if (consentInformation.canRequestAds()) {
                            initializeMobileAds(appContext)
                        } else {
                            handleConsentWithdrawn()
                        }
                        return@runOnMain
                    }
                    pausePendingTimeouts()
                    UserMessagingPlatform.loadAndShowConsentFormIfRequired(act) { formError ->
                        runOnMain {
                            if (formError != null) {
                                AppLogger.w(
                                    "AdsManager",
                                    "UMP consent form error ${formError.errorCode}: ${formError.message}"
                                )
                            }
                            updatePrivacyOptionsStatus(consentInformation)
                            if (consentInformation.canRequestAds()) {
                                restartPendingTimeouts()
                                initializeMobileAds(appContext)
                            } else {
                                handleConsentWithdrawn()
                            }
                        }
                    }
                }
            },
            { requestError ->
                runOnMain {
                    consentUpdateInFlight = false
                    AppLogger.w(
                        "AdsManager",
                        "UMP consent info update failed ${requestError.errorCode}: ${requestError.message}"
                    )
                    updatePrivacyOptionsStatus(consentInformation)
                    if (consentInformation.canRequestAds()) {
                        initializeMobileAds(appContext)
                    } else {
                        handleConsentWithdrawn()
                    }
                }
            }
        )
    }

    private fun handleConsentWithdrawn() {
        canRequestAds = false
        clearAdCache()
        dispatchPendingFailure("Ad consent is required to load rewarded ads.")
    }

    private fun updatePrivacyOptionsStatus(consentInformation: ConsentInformation) {
        isPrivacyOptionsRequired =
            consentInformation.privacyOptionsRequirementStatus ==
                ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
    }

    /** Reopens the UMP privacy options form so users can update ad consent choices. */
    fun showPrivacyOptionsForm(
        activity: Activity,
        onError: ((String) -> Unit)? = null
    ) = runOnMain {
        if (!isActivityUsable(activity)) return@runOnMain
        val appContext = activity.applicationContext
        val consentInformation = UserMessagingPlatform.getConsentInformation(appContext)
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { formError ->
            runOnMain {
                if (formError != null) {
                    AppLogger.w(
                        "AdsManager",
                        "UMP privacy options error ${formError.errorCode}: ${formError.message}"
                    )
                    onError?.invoke(formError.message.ifBlank { "Unable to open privacy options." })
                }
                updatePrivacyOptionsStatus(consentInformation)
                if (consentInformation.canRequestAds()) {
                    initializeMobileAds(appContext)
                } else {
                    handleConsentWithdrawn()
                }
            }
        }
    }

    private fun initializeMobileAds(appContext: Context) {
        val consentInfo = UserMessagingPlatform.getConsentInformation(appContext)
        if (!consentInfo.canRequestAds()) {
            handleConsentWithdrawn()
            return
        }
        if (isSdkInitialized.get()) {
            canRequestAds = true
            if (getFreshRewardedAd() != null) {
                dispatchPendingLoaded()
            } else {
                preloadRewarded(appContext)
            }
            return
        }
        if (!initializeStarted.compareAndSet(false, true)) {
            return
        }
        Thread({
            try {
                MobileAds.initialize(appContext) {
                    runOnMain {
                        isSdkInitialized.set(true)
                        val infoNow = UserMessagingPlatform.getConsentInformation(appContext)
                        if (infoNow.canRequestAds()) {
                            canRequestAds = true
                            if (getFreshRewardedAd() != null) {
                                dispatchPendingLoaded()
                            } else {
                                preloadRewarded(appContext)
                            }
                        } else {
                            handleConsentWithdrawn()
                        }
                    }
                }
            } catch (t: Throwable) {
                runOnMain {
                    initializeStarted.set(false)
                    AppLogger.w("AdsManager", "MobileAds.initialize failed", t)
                    dispatchPendingFailure("Ad SDK could not initialize. Try again.")
                }
            }
        }, "cleanbar-ads-init").apply { isDaemon = true; start() }
    }

    fun preloadRewarded(context: Context) = runOnMain {
        val appContext = context.applicationContext
        if (!canRequestAds) return@runOnMain
        if (getFreshRewardedAd() != null) {
            dispatchPendingLoaded()
            return@runOnMain
        }
        if (rewardedLoading) return@runOnMain
        rewardedLoading = true
        try {
            RewardedAd.load(
                appContext,
                rewardedAdUnitId,
                AdRequest.Builder().build(),
                object : RewardedAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedAd) {
                        runOnMain {
                            rewardedLoading = false
                            val consentInfo = UserMessagingPlatform.getConsentInformation(appContext)
                            if (!consentInfo.canRequestAds()) {
                                handleConsentWithdrawn()
                                return@runOnMain
                            }
                            rewardedAd = ad
                            rewardedLoadedAtMs = SystemClock.elapsedRealtime()
                            dispatchPendingLoaded()
                        }
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        runOnMain {
                            rewardedLoading = false
                            clearAdCache()
                            AppLogger.w(
                                "AdsManager",
                                "Rewarded failed to load (${error.code}): ${error.message}"
                            )
                            dispatchPendingFailure(error.message.ifBlank { "Ad unavailable right now." })
                        }
                    }
                }
            )
        } catch (t: Throwable) {
            rewardedLoading = false
            clearAdCache()
            AppLogger.w("AdsManager", "RewardedAd.load() threw", t)
            dispatchPendingFailure("Ad could not be loaded on this device.")
        }
    }

    /**
     * Explicit user-initiated rewarded video flow to unlock a theme permanently.
     * Returns a cancel handle to detach pending callbacks if the caller leaves screen.
     * [onRewardEarned] fires strictly inside AdMob's OnUserEarnedRewardListener.
     */
    fun showRewardedUnlock(
        activity: Activity,
        onLoadingChanged: (Boolean) -> Unit,
        onRewardEarned: () -> Unit,
        onClosed: (earned: Boolean) -> Unit,
        onUnavailable: (String) -> Unit
    ): () -> Unit {
        val requestId = requestIdGen.incrementAndGet()
        val appContext = activity.applicationContext
        val activityRef = WeakReference(activity)

        runOnMain {
            if (!isActivityUsable(activity)) {
                onLoadingChanged(false)
                onUnavailable("Please reopen the app and try again.")
                return@runOnMain
            }
            latestConsentActivityRef = WeakReference(activity)
            if (isShowingAd) {
                onLoadingChanged(false)
                onUnavailable("An ad is already open.")
                return@runOnMain
            }

            val readyAd = getFreshRewardedAd()
            if (readyAd != null) {
                onLoadingChanged(true)
                presentRewardedAd(readyAd, activity, onLoadingChanged, onRewardEarned, onClosed, onUnavailable)
                return@runOnMain
            }

            if (pendingCallbacks.isNotEmpty()) {
                onLoadingChanged(false)
                onUnavailable("Ad is already loading. Please wait.")
                return@runOnMain
            }

            onLoadingChanged(true)
            val req = PendingRewardRequest(
                id = requestId,
                activityRef = activityRef,
                onLoadingChanged = onLoadingChanged,
                onRewardEarned = onRewardEarned,
                onClosed = onClosed,
                onUnavailable = onUnavailable
            )
            enqueuePending(req)

            if (!canRequestAds) {
                val consentInfo = UserMessagingPlatform.getConsentInformation(appContext)
                if (consentInfo.canRequestAds()) {
                    initializeMobileAds(appContext)
                    return@runOnMain
                }
                if (consentUpdateInFlight) {
                    return@runOnMain
                }
                consentUpdateInFlight = true
                consentInfo.requestConsentInfoUpdate(
                    activity,
                    ConsentRequestParameters.Builder().build(),
                    {
                        runOnMain {
                            consentUpdateInFlight = false
                            updatePrivacyOptionsStatus(consentInfo)
                            if (pendingCallbacks.none { it.id == requestId }) return@runOnMain
                            val freshAd = getFreshRewardedAd()
                            if (freshAd != null && consentInfo.canRequestAds()) {
                                dispatchPendingLoaded()
                                return@runOnMain
                            }
                            val act = latestConsentActivityRef?.get()?.takeIf { isActivityUsable(it) }
                                ?: activityRef.get()?.takeIf { isActivityUsable(it) }
                            if (act == null) {
                                failPendingById(requestId, "Please reopen the app and try again.")
                                return@runOnMain
                            }
                            pausePendingTimeouts()
                            UserMessagingPlatform.loadAndShowConsentFormIfRequired(act) { formError ->
                                runOnMain {
                                    updatePrivacyOptionsStatus(consentInfo)
                                    if (pendingCallbacks.none { it.id == requestId }) return@runOnMain
                                    if (consentInfo.canRequestAds()) {
                                        restartPendingTimeouts()
                                        val readyAfterForm = getFreshRewardedAd()
                                        if (readyAfterForm != null) {
                                            dispatchPendingLoaded()
                                        } else {
                                            initializeMobileAds(appContext)
                                        }
                                    } else {
                                        val msg = formError?.message?.takeIf { it.isNotBlank() }
                                            ?: "Ad consent is required to load rewarded ads."
                                        failPendingById(requestId, msg)
                                    }
                                }
                            }
                        }
                    },
                    { err ->
                        runOnMain {
                            consentUpdateInFlight = false
                            updatePrivacyOptionsStatus(consentInfo)
                            AppLogger.w("AdsManager", "UMP retry failed (${err.errorCode}): ${err.message}")
                            if (pendingCallbacks.none { it.id == requestId }) return@runOnMain
                            if (consentInfo.canRequestAds()) {
                                val readyAfterErr = getFreshRewardedAd()
                                if (readyAfterErr != null) {
                                    dispatchPendingLoaded()
                                } else {
                                    initializeMobileAds(appContext)
                                }
                            } else {
                                failPendingById(requestId, "Ad unavailable right now. Check internet & try again.")
                            }
                        }
                    }
                )
                return@runOnMain
            }

            preloadRewarded(appContext)
        }

        return { cancelPendingById(requestId) }
    }

    private fun enqueuePending(req: PendingRewardRequest) {
        val timeout = Runnable {
            failPendingById(req.id, "Ad took too long to load. Please try again.")
        }
        req.timeoutRunnable = timeout
        pendingCallbacks.add(req)
        mainHandler.postDelayed(timeout, LOAD_TIMEOUT_MS)
    }

    private fun pausePendingTimeouts() {
        pendingCallbacks.forEach { req ->
            req.timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
            req.timeoutRunnable = null
        }
    }

    private fun restartPendingTimeouts() {
        pendingCallbacks.forEach { req ->
            req.timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
            val timeout = Runnable {
                failPendingById(req.id, "Ad took too long to load. Please try again.")
            }
            req.timeoutRunnable = timeout
            mainHandler.postDelayed(timeout, LOAD_TIMEOUT_MS)
        }
    }

    private fun removePendingById(requestId: Long): PendingRewardRequest? {
        val idx = pendingCallbacks.indexOfFirst { it.id == requestId }
        if (idx < 0) return null
        val req = pendingCallbacks.removeAt(idx)
        req.timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        req.timeoutRunnable = null
        return req
    }

    private fun failPendingById(requestId: Long, message: String) {
        val req = removePendingById(requestId) ?: return
        req.onLoadingChanged(false)
        req.onUnavailable(message)
    }

    private fun cancelPendingById(requestId: Long) = runOnMain {
        removePendingById(requestId)
    }

    fun cancelPendingRequests(activity: Activity) = runOnMain {
        val iterator = pendingCallbacks.iterator()
        while (iterator.hasNext()) {
            val req = iterator.next()
            val owner = req.activityRef.get()
            if (owner == null || owner === activity) {
                req.timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
                req.timeoutRunnable = null
                iterator.remove()
            }
        }
    }

    private fun dispatchPendingLoaded() {
        if (pendingCallbacks.isEmpty()) return
        if (isShowingAd) return
        val first = pendingCallbacks.removeAt(0)
        first.timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        first.timeoutRunnable = null

        // Notify any extra queued requests so none stay stuck loading.
        val extras = pendingCallbacks.toList()
        pendingCallbacks.clear()
        extras.forEach { extra ->
            extra.timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
            extra.timeoutRunnable = null
            extra.onLoadingChanged(false)
            extra.onUnavailable("Please tap Watch Ad again.")
        }

        val ad = getFreshRewardedAd()
        if (ad == null) {
            first.onLoadingChanged(false)
            first.onUnavailable("Ad unavailable right now. Try again.")
            return
        }
        val act = first.activityRef.get()
        if (!isActivityUsable(act)) {
            first.onLoadingChanged(false)
            first.onUnavailable("Please reopen the app and try again.")
            return
        }
        presentRewardedAd(ad, act!!, first.onLoadingChanged, first.onRewardEarned, first.onClosed, first.onUnavailable)
    }

    private fun dispatchPendingFailure(message: String) {
        val copy = pendingCallbacks.toList()
        pendingCallbacks.clear()
        copy.forEach { req ->
            req.timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
            req.timeoutRunnable = null
            req.onLoadingChanged(false)
            req.onUnavailable(message)
        }
    }

    private fun presentRewardedAd(
        ad: RewardedAd,
        activity: Activity,
        onLoadingChanged: (Boolean) -> Unit,
        onRewardEarned: () -> Unit,
        onClosed: (earned: Boolean) -> Unit,
        onUnavailable: (String) -> Unit
    ) {
        if (!isActivityUsable(activity)) {
            onLoadingChanged(false)
            onUnavailable("Please reopen the app and try again.")
            return
        }
        val appContext = activity.applicationContext
        clearAdCache()
        isShowingAd = true
        var earned = false

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                runOnMain {
                    onLoadingChanged(false)
                }
            }

            override fun onAdDismissedFullScreenContent() {
                runOnMain {
                    isShowingAd = false
                    onLoadingChanged(false)
                    onClosed(earned)
                    preloadRewarded(appContext)
                }
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                runOnMain {
                    isShowingAd = false
                    onLoadingChanged(false)
                    AppLogger.w("AdsManager", "Rewarded failed to show (${error.code}): ${error.message}")
                    onUnavailable("Ad could not be shown. Try again.")
                    preloadRewarded(appContext)
                }
            }
        }

        try {
            ad.show(activity) { _ ->
                runOnMain {
                    earned = true
                    onRewardEarned()
                }
            }
        } catch (t: Throwable) {
            isShowingAd = false
            onLoadingChanged(false)
            AppLogger.w("AdsManager", "Rewarded ad.show() threw", t)
            onUnavailable("Ad could not be shown. Try again.")
            preloadRewarded(appContext)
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
