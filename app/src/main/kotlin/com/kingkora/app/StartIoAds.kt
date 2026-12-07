package com.kingkora.app

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.startapp.sdk.ads.banner.Banner
import com.startapp.sdk.adsbase.StartAppAd
import com.startapp.sdk.adsbase.StartAppSDK
import com.startapp.sdk.adsbase.adlisteners.VideoListener

/**
 * Start.io (app id lives in [AdSwitches]).
 *
 * Only the small, stable part of the SDK is used: init, Banner, StartAppAd.loadAd(AdMode) and
 * showAd(). No load listener is required, so a slow or empty ad never holds up the screen it is
 * attached to: the banner simply stays empty and the interstitial is skipped.
 */
object StartIoAds {
    private fun say(m: String) { try { System.err.println("KKAds: startio " + m) } catch (_: Throwable) {} }

    private var started = false
    private var inter: StartAppAd? = null
    private var requestedAt = 0L
    private var banner: View? = null

    fun start(act: Activity) {
        if (!AdSwitches.startIo || started) return
        try {
            if (AdSwitches.startioTest) { StartAppSDK.setTestAdsEnabled(true); say("test ads enabled") }
            StartAppSDK.init(act, AdSwitches.STARTAPP_APP_ID)
            started = true
            say("init ok")
        } catch (e: Throwable) { say("init failed: $e") }
    }

    /** Asks for one interstitial ahead of time. Safe to call on every screen. */
    fun preloadInterstitial(act: Activity) {
        if (!AdSwitches.startIo || !started || inter != null) return
        try {
            val a = StartAppAd(act)
            a.loadAd(StartAppAd.AdMode.AUTOMATIC)
            inter = a
            requestedAt = System.currentTimeMillis()
            say("interstitial requested")
        } catch (e: Throwable) { say("interstitial request failed: $e") }
    }

    /** Shows a loaded interstitial if one is ready, then lets the caller continue. Never blocks. */
    fun beforeContent(act: Activity, proceed: () -> Unit) {
        if (!AdSwitches.startIo || !started) { proceed(); return }
        val a = inter
        if (a == null || System.currentTimeMillis() - requestedAt < 2_000L) { preloadInterstitial(act); proceed(); return }
        inter = null
        try {
            if (a.showAd()) say("interstitial shown") else say("interstitial not ready")
        } catch (e: Throwable) { say("interstitial show failed: $e") }
        preloadInterstitial(act)
        proceed()
    }

    /** Banner view for the quiet spot above the tab bar; null when off or not started. */
    fun bannerView(act: Activity): View? {
        if (!AdSwitches.startIo || !started) return null
        banner?.let { return it }
        return try {
            val v = Banner(act)
            v.layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(act, 50))
            banner = v
            say("banner attached")
            v
        } catch (e: Throwable) { say("banner failed: $e"); null }
    }

    /**
     * Rewarded video for the points screen. The reward is granted only from the SDK's completion
     * callback; anything else answers false so the caller can carry on.
     */
    fun showRewarded(act: Activity, onReward: (Boolean) -> Unit) {
        if (!AdSwitches.startIo || !started) { onReward(false); return }
        var granted = false
        var answered = false
        val answer = { ok: Boolean -> if (!answered) { answered = true; onReward(ok) } }
        try {
            val a = StartAppAd(act)
            a.setVideoListener(object : VideoListener {
                override fun onVideoCompleted() { granted = true; say("rewarded completed") }
            })
            a.loadAd(StartAppAd.AdMode.REWARDED_VIDEO)
            Handler(Looper.getMainLooper()).postDelayed({
                try { a.showAd(); say("rewarded shown") } catch (e: Throwable) { say("rewarded show failed: $e") }
            }, 2_500L)
            Handler(Looper.getMainLooper()).postDelayed({ answer(granted) }, 25_000L)
        } catch (e: Throwable) { say("rewarded failed: $e"); answer(false) }
    }

    private fun dp(c: Context, v: Int) = (v * c.resources.displayMetrics.density).toInt()
}
