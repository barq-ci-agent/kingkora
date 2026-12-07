package com.kingkora.app

/**
 * The one place where each ad network is switched on or off.
 *
 * Turn a network off by setting its flag to false; every call site asks this object first, so a
 * network that is off is never initialised, never loaded and never shown.
 *
 * InMobi stays off until its SDK is verified to build and run inside this app; its ids are kept
 * here so switching it on is a one-line change.
 */
object AdSwitches {
    var levelPlay = true          // Unity LevelPlay mediation (already in the build)
    var startIo = true            // Start.io direct SDK
    // Start.io test ads (StartAppSDK.setTestAdsEnabled). TEST BUILDS ONLY: it must stay false in the
    // production build, because a test-mode app never monetizes.
    const val startioTest = false
    var admob = false            // AdMob: code kept behind a flag. Google's policy requires a listed store, so it stays off.
    var inmobi = false            // InMobi direct SDK, test mode forced by InMobi until a store listing exists

    // Google's public test banner unit: renders immediately, earns nothing. Replace with the real unit id.
    const val ADMOB_BANNER = "ca-app-pub-3940256099942544/6300978111"

    const val STARTAPP_APP_ID = "211127165"

    const val INMOBI_ACCOUNT = "e7237e4e245d4031a90a36ccf308bbd1"
    const val INMOBI_INTERSTITIAL = 10000914251L
    const val INMOBI_BANNER = 10000914253L
    const val INMOBI_REWARDED = 10000914254L
}
