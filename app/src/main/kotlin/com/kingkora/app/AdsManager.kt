package com.kingkora.app

import android.app.Activity
import android.view.View
import com.unity3d.mediation.LevelPlay
import com.unity3d.mediation.LevelPlayAdSize
import com.unity3d.mediation.LevelPlayConfiguration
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
    @Volatile var ready = false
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
                            inter = LevelPlayInterstitialAd(INTER_ID).also { it.loadAd() }
                        } catch (e: Throwable) {}
                    }
                }
                override fun onInitFailed(e: LevelPlayInitError) { ready = false }
            })
        } catch (e: Throwable) { ready = false }
    }

    fun bannerView(act: Activity): View? {
        if (!ready) return null
        banner?.let { return it }
        return try {
            val b = LevelPlayBannerAdView(act, BANNER_ID)
            LevelPlayAdSize.createAdaptiveAdSize(act)?.let { b.setAdSize(it) }
            b.loadAd()
            banner = b
            b
        } catch (e: Throwable) { null }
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
