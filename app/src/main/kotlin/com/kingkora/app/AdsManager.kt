package com.kingkora.app

import android.app.Activity
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.unity3d.mediation.LevelPlay
import com.unity3d.mediation.LevelPlayAdError
import com.unity3d.mediation.LevelPlayAdInfo
import com.unity3d.mediation.LevelPlayAdSize
import com.unity3d.mediation.LevelPlayConfiguration
import com.unity3d.mediation.LevelPlayInitError
import com.unity3d.mediation.LevelPlayInitListener
import com.unity3d.mediation.LevelPlayInitRequest
import com.unity3d.mediation.banner.LevelPlayBannerAdView
import com.unity3d.mediation.banner.LevelPlayBannerAdViewListener
import com.unity3d.mediation.interstitial.LevelPlayInterstitialAd
import com.unity3d.mediation.interstitial.LevelPlayInterstitialAdListener

/**
 * Unity LevelPlay mediation wrapper (app key and ad units from the LevelPlay dashboard).
 *
 * Rules that matter:
 *  - A missing, unloaded, failed or slow ad NEVER blocks playback: every entry point answers.
 *  - No category filtering: the SDK default is used, nothing is blocked.
 *  - A pre-roll is requested before every video; if none is ready the video starts at once.
 */
object AdsManager {
    // R8 strips android.util.Log in release builds, so the proof log goes through stderr.
    private fun say(m: String) { try { System.err.println("KKAds: " + m) } catch (_: Throwable) {} }
    private const val APP_KEY = "2a3875785"
    private const val DEF_BANNER = "z9i99blz8qptcyso"
    private const val DEF_INTER = "ix1ceqhzuxpv4sct"

    var ready by androidx.compose.runtime.mutableStateOf(false)
    private var started = false
    private var interReady = false
    private var loadingInter = false
    private var inter: LevelPlayInterstitialAd? = null
    private var banner: LevelPlayBannerAdView? = null
    private var retries = 0
    @Volatile private var pending: (() -> Unit)? = null

    var bannerId: String = DEF_BANNER
    var interId: String = DEF_INTER
    var gapSec: Int = 0

    fun applyConfig(rm: Remote) {
        // Only ids that look like LevelPlay ad units (the old Unity placements start with BP_).
        if (rm.adsBannerId.isNotEmpty() && !rm.adsBannerId.startsWith("BP_")) bannerId = rm.adsBannerId
        if (rm.adsInterstitialId.isNotEmpty() && !rm.adsInterstitialId.startsWith("BP_")) interId = rm.adsInterstitialId
        gapSec = rm.adsGapSec.coerceAtLeast(0)
    }

    // The LevelPlay integration test suite is switched on with `adb shell settings put global kk_testsuite 1`
    // so the demo end-to-end test keeps its normal flow. It shows test ads per network and per ad unit.
    private fun testSuiteOn(act: Activity): Boolean = try {
        android.provider.Settings.Global.getInt(act.contentResolver, "kk_testsuite", 0) == 1
    } catch (_: Throwable) { false }

    fun start(act: Activity) {
        if (started) return
        started = true
        val suite = BuildConfig.DEMO && testSuiteOn(act)
        try {
            say("init key=$APP_KEY banner=$bannerId inter=$interId suite=$suite")
            if (BuildConfig.DEMO) try { LevelPlay.setAdaptersDebug(true) } catch (_: Throwable) {}
            if (suite) try { LevelPlay.setMetaData("is_test_suite", "enable") } catch (e: Throwable) { say("setMetaData failed: $e") }
            val req = LevelPlayInitRequest.Builder(APP_KEY).build()
            LevelPlay.init(act.applicationContext, req, object : LevelPlayInitListener {
                override fun onInitSuccess(configuration: LevelPlayConfiguration) {
                    say("init success")
                    ready = true
                    if (suite) {
                        // Docs: do not touch other LevelPlay APIs before launching the test suite.
                        try { LevelPlay.launchTestSuite(act.applicationContext); say("test suite launched") }
                        catch (e: Throwable) { say("test suite launch failed: $e") }
                        return
                    }
                    loadInterstitial(act)
                }
                override fun onInitFailed(error: LevelPlayInitError) {
                    say("init failed: $error")
                    ready = false
                    started = false
                }
            })
        } catch (e: Throwable) {
            ready = false
            started = false
        }
    }

    private fun loadInterstitial(act: Activity) {
        if (!ready || loadingInter || interReady) return
        loadingInter = true
        try {
            val ad = inter ?: LevelPlayInterstitialAd(interId).also { a ->
                a.setListener(object : LevelPlayInterstitialAdListener {
                    override fun onAdLoaded(adInfo: LevelPlayAdInfo) { say("interstitial loaded"); loadingInter = false; interReady = true; retries = 0 }
                    override fun onAdLoadFailed(error: LevelPlayAdError) {
                        say("interstitial load failed: $error")
                        loadingInter = false
                        interReady = false
                        if (retries++ < 8) android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ loadInterstitial(act) }, 20_000L)
                    }
                    override fun onAdDisplayed(adInfo: LevelPlayAdInfo) { say("interstitial displayed") }
                    override fun onAdDisplayFailed(error: LevelPlayAdError, adInfo: LevelPlayAdInfo) { say("interstitial display failed: $error"); finishPending(act) }
                    override fun onAdClicked(adInfo: LevelPlayAdInfo) {}
                    override fun onAdClosed(adInfo: LevelPlayAdInfo) { finishPending(act) }
                    override fun onAdInfoChanged(adInfo: LevelPlayAdInfo) {}
                })
                inter = a
            }
            ad.loadAd()
        } catch (e: Throwable) { loadingInter = false }
    }

    private fun finishPending(act: Activity) {
        val p = pending; pending = null
        interReady = false
        loadInterstitial(act)
        p?.invoke()
    }

    /** Banner view for the bottom bar. Null when ads are off or the SDK is not ready. */
    fun bannerView(act: Activity): View? {
        if (!ready) return null
        banner?.let { return it }
        return try {
            LevelPlayBannerAdView(act, bannerId).also {
                it.setAdSize(LevelPlayAdSize.BANNER)
                it.setBannerListener(object : LevelPlayBannerAdViewListener {
                    override fun onAdLoaded(adInfo: LevelPlayAdInfo) { say("banner loaded") }
                    override fun onAdLoadFailed(error: LevelPlayAdError) { say("banner load failed: $error") }
                    override fun onAdDisplayed(adInfo: LevelPlayAdInfo) { say("banner displayed") }
                    override fun onAdDisplayFailed(adInfo: LevelPlayAdInfo, error: LevelPlayAdError) {}
                    override fun onAdClicked(adInfo: LevelPlayAdInfo) {}
                    override fun onAdExpanded(adInfo: LevelPlayAdInfo) {}
                    override fun onAdCollapsed(adInfo: LevelPlayAdInfo) {}
                    override fun onAdLeftApplication(adInfo: LevelPlayAdInfo) {}
                })
                it.loadAd()
                banner = it
            }
        } catch (e: Throwable) { null }
    }

    fun onNetBack(act: Activity) {
        try { if (!ready) { started = false; start(act) } else if (!interReady) loadInterstitial(act) } catch (e: Throwable) {}
    }

    fun onTabSwitch(act: Activity, every: Int) {}

    fun onPlayerOpened() {}

    /**
     * Pre-roll before a video: an ad before every video. If an interstitial is loaded it is shown,
     * otherwise the video starts at once. A 6s safety timer proceeds even if the SDK never answers.
     */
    fun beforePlay(act: Activity, rm: Remote, proceed: () -> Unit) {
        val ad = inter
        if (!rm.adsEnabled || !rm.adBeforePlay || !ready || !interReady || ad == null) {
            loadInterstitial(act)
            proceed()
            return
        }
        var done = false
        val lock = Any()
        val once = {
            val go = synchronized(lock) { if (done) false else { done = true; true } }
            if (go) { pending = null; loadInterstitial(act); proceed() }
        }
        try {
            interReady = false
            pending = once
            ad.showAd(act)
            // Safety net: never leave the player stuck behind an ad that failed to appear.
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ once() }, 6_000L)
        } catch (e: Throwable) { once() }
    }

    /** No rewarded ad unit exists yet. Always answers so the caller can continue. */
    fun showRewarded(act: Activity, onReward: (Boolean) -> Unit) { onReward(false) }
}
