package com.kingkora.app

import android.app.Activity
import android.view.View

/**
 * Ads are pluggable: the app only knows the three placements (bottom banner, pre-roll interstitial,
 * optional rewarded) and reads its settings from remote.json:
 *   "ads": {"enabled": true, "network": "", "banner": "", "interstitial": "", "rewarded": "", "gapSeconds": 180}
 *
 * No ad network SDK is linked right now, so every call here is a safe no-op: nothing is shown,
 * nothing is reserved on screen, and playback is never blocked. Plugging a network in means filling
 * these functions only, not touching the screens.
 */
object AdsManager {
    var ready = false
    var bannerId: String = ""
    var interId: String = ""
    var rewardedId: String = ""
    var gapSec: Int = 180

    fun applyConfig(rm: Remote) {
        bannerId = rm.adsBannerId
        interId = rm.adsInterstitialId
        rewardedId = rm.adsRewardedId
        gapSec = rm.adsGapSec.coerceAtLeast(0)
    }

    fun start(act: Activity) {}

    fun bannerView(act: Activity): View? = null

    fun onNetBack(act: Activity) {}

    fun onTabSwitch(act: Activity, every: Int) {}

    fun onPlayerOpened() {}

    /** Called when a channel or film is about to open. Must call proceed() exactly once. */
    fun beforePlay(act: Activity, rm: Remote, proceed: () -> Unit) {
        proceed()
    }

    /** Optional rewarded video. Always answers, so callers can continue on failure. */
    fun showRewarded(act: Activity, onReward: (Boolean) -> Unit) {
        onReward(false)
    }
}
