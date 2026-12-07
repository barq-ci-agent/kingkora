package com.kingkora.app

import android.app.Activity
import android.view.View

/**
 * Single entry point for every ad in the app.
 *
 * Call sites never talk to a network SDK directly: they ask [Ads], and [AdSwitches] decides which
 * networks exist at all. Turning a network off in [AdSwitches] removes it from every placement.
 */
object Ads {
    fun start(act: Activity) {
        if (AdSwitches.admob) AdMobAds.start(act)
        if (AdSwitches.startIo) StartIoAds.start(act)
        if (AdSwitches.levelPlay) try { AdsManager.start(act) } catch (_: Throwable) {}
    }

    /** Banner for the quiet spot above the tab bar: Start.io first, LevelPlay as the fallback. */
    fun bannerView(act: Activity): View? {
        // AdMob fills first (its test unit always renders), then LevelPlay, then Start.io.
        val m = if (AdSwitches.admob) AdMobAds.bannerView(act) else null
        if (m != null) return m
        val a = if (AdSwitches.levelPlay) try { AdsManager.bannerView(act) } catch (_: Throwable) { null } else null
        if (a != null) return a
        return if (AdSwitches.startIo) StartIoAds.bannerView(act) else null
    }

    /** Interstitial at a natural transition. Always calls [proceed]. */
    fun beforeContent(act: Activity, proceed: () -> Unit) {
        if (AdSwitches.startIo) { StartIoAds.beforeContent(act, proceed); return }
        if (AdSwitches.levelPlay) { try { AdsManager.beforePlay(act, Remote.cached()) { proceed() }; return } catch (_: Throwable) {} }
        proceed()
    }

    /** Rewarded video for the points screen. Grants only when the network confirms the reward. */
    fun rewarded(act: Activity, onReward: (Boolean) -> Unit) {
        if (AdSwitches.startIo) { StartIoAds.showRewarded(act, onReward); return }
        onReward(false)
    }
}
