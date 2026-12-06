package com.kingkora.app

import android.app.Activity
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * Ad slots stay wired to remote.json (placements, gap) but no ad network is bundled in this build.
 * Every entry point is a no-op that never blocks playback; a later build can plug a network back in
 * without touching the screens.
 */
object AdsManager {
    var ready by androidx.compose.runtime.mutableStateOf(false)
    var bannerId: String = ""
    var interId: String = ""
    var rewardedId: String = ""
    var gapSec: Int = 0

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
    fun beforePlay(act: Activity, rm: Remote, proceed: () -> Unit) = proceed()
    fun showRewarded(act: Activity, onReward: (Boolean) -> Unit) = onReward(false)
}
