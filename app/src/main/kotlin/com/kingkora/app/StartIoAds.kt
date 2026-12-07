package com.kingkora.app

import android.app.Activity
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.startapp.sdk.ads.banner.Banner
import com.startapp.sdk.adsbase.Ad
import com.startapp.sdk.adsbase.StartAppAd
import com.startapp.sdk.adsbase.StartAppSDK
import com.startapp.sdk.adsbase.adlisteners.AdEventListener
import com.startapp.sdk.adsbase.adlisteners.VideoListener

/**
 * Start.io (app id in [AdSwitches]). Formats are toggled in their dashboard; the app asks for an
 * interstitial at a natural transition, a banner in a quiet spot, and a rewarded video for points.
 *
 * Every call answers: a missing or failed ad never blocks the screen it was attached to.
 */
object StartIoAds {
    private fun say(m: String) { try { System.err.println("KKAds: startio " + m) } catch (_: Throwable) {} }

    private var started = false
    private var interReady = false
    private var loading = false
    private var rewarded: StartAppAd? = null
    private var banner: View? = null

    fun start(act: Activity) {
        if (!AdSwitches.startIo || started) return
        started = true
        try {
            StartAppSDK.init(act, AdSwitches.STARTAPP_APP_ID, false)
            say("init ok")
        } catch (e: Throwable) { started = false; say("init failed: $e") }
    }

    /** Loads an interstitial ahead of time; safe to call on every screen change. */
    fun preloadInterstitial(act: Activity) {
        if (!AdSwitches.startIo || !started || interReady || loading) return
        loading = true
        try {
            val ad = StartAppAd(act)
            ad.loadAd(StartAppAd.AdMode.AUTOMATIC, object : AdEventListener {
                override fun onReceiveAd(a: Ad) { say("interstitial loaded"); loading = false; interReady = true; held = ad }
                override fun onFailedToReceiveAd(a: Ad) { say("interstitial failed"); loading = false; interReady = false }
            })
        } catch (e: Throwable) { loading = false; say("interstitial load threw: $e") }
    }

    private var held: StartAppAd? = null

    /** Shows a loaded interstitial if one is ready, otherwise calls [proceed] at once. */
    fun beforeContent(act: Activity, proceed: () -> Unit) {
        if (!AdSwitches.startIo || !started || !interReady) { preloadInterstitial(act); proceed(); return }
        val ad = held
        interReady = false; held = null
        if (ad == null) { proceed(); return }
        var done = false
        val once = { if (!done) { done = true; preloadInterstitial(act); proceed() } }
        try {
            ad.show()
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ once() }, 1_500L)
        } catch (e: Throwable) { once() }
    }

    /** Banner view for a quiet spot; null when off, not started, or the SDK refused. */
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

    /** Rewarded video for the points screen. The reward is granted only in onVideoCompleted. */
    fun showRewarded(act: Activity, onReward: (Boolean) -> Unit) {
        if (!AdSwitches.startIo || !started) { onReward(false); return }
        try {
            val ad = StartAppAd(act)
            rewarded = ad
            var granted = false
            ad.setVideoListener(object : VideoListener {
                override fun onVideoCompleted() { granted = true; say("rewarded completed") }
            })
            ad.loadAd(StartAppAd.AdMode.REWARDED_VIDEO, object : AdEventListener {
                override fun onReceiveAd(a: Ad) {
                    try { ad.show() } catch (e: Throwable) { onReward(false) }
                }
                override fun onFailedToReceiveAd(a: Ad) { onReward(false) }
            })
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ if (!granted) onReward(false) }, 30_000L)
        } catch (e: Throwable) { say("rewarded failed: $e"); onReward(false) }
    }

    private fun dp(c: Context, v: Int) = (v * c.resources.displayMetrics.density).toInt()
}
