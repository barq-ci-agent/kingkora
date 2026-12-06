package com.kingkora.app

import android.app.Activity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.view.View
import com.unity3d.mediation.LevelPlay
import com.unity3d.mediation.LevelPlayAdError
import com.unity3d.mediation.LevelPlayAdInfo
import com.unity3d.mediation.LevelPlayConfiguration
import com.unity3d.mediation.interstitial.LevelPlayInterstitialAdListener
import com.unity3d.mediation.LevelPlayInitError
import com.unity3d.mediation.LevelPlayInitListener
import com.unity3d.mediation.LevelPlayInitRequest
import com.unity3d.mediation.banner.LevelPlayBannerAdView
import com.unity3d.mediation.interstitial.LevelPlayInterstitialAd

/** Unity LevelPlay wrapper. Off unless the remote config enables it. Not initialised at all while disabled. */
object AdsManager {
    private const val APP_KEY = "2a3875785"
    private const val BANNER_ID = "z9i99blz8qptcyso"
    private const val INTER_ID = "ix1ceqhzuxpv4sct"
    var bannerId: String = BANNER_ID
    var interId: String = INTER_ID
    var gapSec: Int = 180
    private var lastInterAt = 0L
    var rewardedId: String = ""
    fun applyConfig(rm: Remote) {
        if (rm.adsBannerId.isNotEmpty()) bannerId = rm.adsBannerId
        if (rm.adsInterstitialId.isNotEmpty()) interId = rm.adsInterstitialId
        rewardedId = rm.adsRewardedId
        gapSec = rm.adsGapSec.coerceAtLeast(0)
    }
    var ready by androidx.compose.runtime.mutableStateOf(false)
    private var started = false
    private var inter: LevelPlayInterstitialAd? = null
    private var switches = 0
    var banner: LevelPlayBannerAdView? = null

    fun start(act: Activity) {
        if (started) return
        started = true
        try {
            LevelPlay.init(act, LevelPlayInitRequest.Builder(APP_KEY).build(), object : LevelPlayInitListener {
                override fun onInitSuccess(c: LevelPlayConfiguration) {
                    act.runOnUiThread {
                        ready = true
                        try {
                            inter = LevelPlayInterstitialAd(interId).also {
                                it.setListener(object : LevelPlayInterstitialAdListener {
                                    override fun onAdLoaded(i: LevelPlayAdInfo) {}
                                    override fun onAdLoadFailed(e: LevelPlayAdError) { retryLoad() }
                                    override fun onAdDisplayed(i: LevelPlayAdInfo) {}
                                    override fun onAdDisplayFailed(e: LevelPlayAdError, i: LevelPlayAdInfo) { finishAd() }
                                    override fun onAdClicked(i: LevelPlayAdInfo) {}
                                    override fun onAdClosed(i: LevelPlayAdInfo) { finishAd() }
                                    override fun onAdInfoChanged(i: LevelPlayAdInfo) {}
                                })
                                it.loadAd()
                            }
                        } catch (e: Throwable) {}
                    }
                }
                override fun onInitFailed(e: LevelPlayInitError) { ready = false; started = false }
            })
        } catch (e: Throwable) { ready = false }
    }

    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private var retries = 0
    private fun retryLoad() {
        if (retries++ > 8) return
        handler.postDelayed({ try { inter?.loadAd() } catch (e: Throwable) {} }, 30000L)
    }

    /** Network came back: retry init if it failed, reload banner and interstitial. Never blocks the UI. */
    fun onNetBack(act: Activity) {
        retries = 0
        try {
            if (!ready) { started = false; start(act) }
            else { banner?.loadAd(); inter?.let { if (!it.isAdReady()) it.loadAd() } }
        } catch (e: Throwable) {}
    }

    fun bannerView(act: Activity): View? {
        if (!ready) return null
        banner?.let { return it }
        return try {
            val b = LevelPlayBannerAdView(act, bannerId)
            b.loadAd()
            banner = b
            b
        } catch (e: Throwable) { null }
    }

    private var pending: (() -> Unit)? = null
    private var plays = 0

    private fun finishAd() {
        val p = pending; pending = null
        try { inter?.loadAd() } catch (e: Throwable) {}
        p?.invoke()
    }

    /** Pre-roll: show an interstitial before a video opens. Never blocks playback if no ad is ready. */
    fun beforePlay(act: Activity, rm: Remote, proceed: () -> Unit) {
        plays++
        val n = if (rm.adBeforePlayEvery < 1) 1 else rm.adBeforePlayEvery
        val i = inter
        val tooSoon = gapSec > 0 && System.currentTimeMillis() - lastInterAt < gapSec * 1000L
        if (!rm.adsEnabled || !rm.adBeforePlay || !ready || i == null || (plays - 1) % n != 0 || tooSoon) { proceed(); return }
        lastInterAt = System.currentTimeMillis()
        try {
            if (i.isAdReady()) { pending = proceed; i.showAd(act) } else { i.loadAd(); proceed() }
        } catch (e: Throwable) { pending = null; proceed() }
    }

    /** Called on tab switches only (a natural break). Never on app open. */
    fun onTabSwitch(act: Activity, every: Int) {
        if (!ready) return
        switches++
        if (every > 0 && switches % every == 0) {
            try {
                val i = inter ?: return
                if (i.isAdReady()) i.showAd(act) else i.loadAd()
            } catch (e: Throwable) {}
        }
    }
}
