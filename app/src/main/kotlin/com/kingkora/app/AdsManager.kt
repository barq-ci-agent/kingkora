package com.kingkora.app

import android.app.Activity
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.unity3d.ads.IUnityAdsInitializationListener
import com.unity3d.ads.IUnityAdsLoadListener
import com.unity3d.ads.IUnityAdsShowListener
import com.unity3d.ads.UnityAds
import com.unity3d.services.banners.BannerView
import com.unity3d.services.banners.UnityBannerSize

/**
 * Unity LevelPlay (Unity Ads) wrapper.
 *
 * Rules that matter:
 *  - A missing, unloaded, failed or slow ad NEVER blocks playback: every entry point answers.
 *  - No category filtering: the SDK default is used, nothing is blocked.
 *  - A pre-roll is requested before every video; if none is ready the video starts at once.
 * Placement ids come from remote.json (ads: {banner, interstitial, rewarded}) when set.
 */
object AdsManager {
    private const val GAME_ID = "800491403"
    private const val DEF_BANNER = "BP_Banner_Android"
    private const val DEF_INTER = "BP_Interstitial_Android"
    private const val DEF_REWARDED = "BP_Rewarded_Android"

    var ready by androidx.compose.runtime.mutableStateOf(false)
    private var started = false
    private var interReady = false
    private var loadingInter = false
    private var banner: BannerView? = null
    private var retries = 0
    private var retryAt = 0L

    var bannerId: String = DEF_BANNER
    var interId: String = DEF_INTER
    var rewardedId: String = DEF_REWARDED
    var gapSec: Int = 0

    fun applyConfig(rm: Remote) {
        if (rm.adsBannerId.isNotEmpty()) bannerId = rm.adsBannerId
        if (rm.adsInterstitialId.isNotEmpty()) interId = rm.adsInterstitialId
        if (rm.adsRewardedId.isNotEmpty()) rewardedId = rm.adsRewardedId
        gapSec = rm.adsGapSec.coerceAtLeast(0)
    }

    /** Initialises the SDK once. Test mode is only used by the demo build, never by a published one. */
    fun start(act: Activity) {
        if (started) return
        started = true
        try {
            UnityAds.initialize(act, GAME_ID, BuildConfig.DEMO, object : IUnityAdsInitializationListener {
                override fun onInitializationComplete() {
                    ready = true
                    loadInterstitial()
                }
                override fun onInitializationFailed(error: UnityAds.UnityAdsInitializationError?, message: String?) {
                    ready = false
                    started = false
                }
            })
        } catch (e: Throwable) {
            ready = false
            started = false
        }
    }

    private fun loadInterstitial() {
        if (!ready || loadingInter || interReady) return
        loadingInter = true
        try {
            UnityAds.load(interId, object : IUnityAdsLoadListener {
                override fun onUnityAdsAdLoaded(placementId: String?) { loadingInter = false; interReady = true; retries = 0 }
                override fun onUnityAdsFailedToLoad(placementId: String?, error: UnityAds.UnityAdsLoadError?, message: String?) {
                    loadingInter = false
                    interReady = false
                    if (retries++ < 8) {
                        retryAt = System.currentTimeMillis() + 20_000L
                        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ loadInterstitial() }, 20_000L)
                    }
                }
            })
        } catch (e: Throwable) { loadingInter = false }
    }

    /** Banner view for the bottom bar. Null when ads are off or the SDK is not ready. */
    fun bannerView(act: Activity): View? {
        if (!ready) return null
        banner?.let { return it }
        return try {
            BannerView(act, bannerId, UnityBannerSize(320, 50)).also { it.load(); banner = it }
        } catch (e: Throwable) { null }
    }

    fun onNetBack(act: Activity) {
        try { if (!ready) { started = false; start(act) } else if (!interReady) loadInterstitial() } catch (e: Throwable) {}
    }

    fun onTabSwitch(act: Activity, every: Int) {}

    fun onPlayerOpened() {}

    /**
     * Pre-roll before a video. He asked for an ad before every video, so there is no frequency cap here:
     * if an interstitial is loaded it is shown, otherwise the video starts immediately.
     * The video is never held hostage: a 6s safety timer proceeds even if the SDK never answers.
     */
    fun beforePlay(act: Activity, rm: Remote, proceed: () -> Unit) {
        if (!rm.adsEnabled || !rm.adBeforePlay || !ready || !interReady) {
            loadInterstitial()
            proceed()
            return
        }
        var done = false
        val lock = Any()
        val once = {
            val go = synchronized(lock) { if (done) false else { done = true; true } }
            if (go) { loadInterstitial(); proceed() }
        }
        try {
            interReady = false
            UnityAds.show(act, interId, object : IUnityAdsShowListener {
                override fun onUnityAdsShowFailure(placementId: String?, error: UnityAds.UnityAdsShowError?, message: String?) { once() }
                override fun onUnityAdsShowStart(placementId: String?) {}
                override fun onUnityAdsShowClick(placementId: String?) {}
                override fun onUnityAdsShowComplete(placementId: String?, state: UnityAds.UnityAdsShowCompletionState?) { once() }
            })
            // Safety net: never leave the player stuck behind an ad that failed to appear.
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ once() }, 6_000L)
        } catch (e: Throwable) { once() }
    }

    /** Optional rewarded video. Always answers so the caller can continue. */
    fun showRewarded(act: Activity, onReward: (Boolean) -> Unit) {
        if (!ready) { onReward(false); return }
        var answered = false
        val once = { ok: Boolean -> if (!answered) { answered = true; onReward(ok) } }
        try {
            UnityAds.load(rewardedId, object : IUnityAdsLoadListener {
                override fun onUnityAdsAdLoaded(placementId: String?) {
                    try {
                        UnityAds.show(act, rewardedId, object : IUnityAdsShowListener {
                            override fun onUnityAdsShowFailure(p: String?, e: UnityAds.UnityAdsShowError?, m: String?) { once(false) }
                            override fun onUnityAdsShowStart(p: String?) {}
                            override fun onUnityAdsShowClick(p: String?) {}
                            override fun onUnityAdsShowComplete(p: String?, s: UnityAds.UnityAdsShowCompletionState?) {
                                once(s == UnityAds.UnityAdsShowCompletionState.COMPLETED)
                            }
                        })
                    } catch (e: Throwable) { once(false) }
                }
                override fun onUnityAdsFailedToLoad(p: String?, e: UnityAds.UnityAdsLoadError?, m: String?) { once(false) }
            })
        } catch (e: Throwable) { once(false) }
    }
}
