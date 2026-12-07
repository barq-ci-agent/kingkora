package com.kingkora.app

import android.app.Activity
import android.view.View
import android.widget.FrameLayout
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.MobileAds

/**
 * AdMob banner. Google's public test unit is used until a real unit id is dropped into
 * [AdSwitches.ADMOB_BANNER], so a banner always renders in a test build and proves the placement.
 */
object AdMobAds {
    private fun say(m: String) { try { System.err.println("KKAds: admob " + m) } catch (_: Throwable) {} }
    private var started = false
    private var banner: AdView? = null

    fun start(act: Activity) {
        if (!AdSwitches.admob || started) return
        try {
            MobileAds.initialize(act) { say("init done") }
            started = true
            say("init requested")
        } catch (e: Throwable) { say("init failed: $e") }
    }

    fun bannerView(act: Activity): View? {
        if (!AdSwitches.admob) return null
        banner?.let { return it }
        return try {
            val v = AdView(act)
            v.setAdUnitId(AdSwitches.ADMOB_BANNER)
            v.setAdSize(AdSize.BANNER)
            v.layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT)
            v.loadAd(AdRequest.Builder().build())
            banner = v
            say("banner requested unit=" + AdSwitches.ADMOB_BANNER)
            v
        } catch (e: Throwable) { say("banner failed: $e"); null }
    }
}
