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
    var inmobi = false            // InMobi direct SDK, test mode forced by InMobi until a store listing exists

    const val STARTAPP_APP_ID = "211127165"

    const val INMOBI_ACCOUNT = "e7237e4e245d4031a90a36ccf308bbd1"
    const val INMOBI_INTERSTITIAL = 10000914251L
    const val INMOBI_BANNER = 10000914253L
    const val INMOBI_REWARDED = 10000914254L
}
