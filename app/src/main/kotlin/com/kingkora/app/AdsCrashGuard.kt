package com.kingkora.app

/**
 * The Google ads SDK runs a background "GassClient" thread that talks to Play services. On devices
 * and emulators where that service does not match the SDK (a common emulator case) it throws
 * SecurityException: "Binder invocation to an incorrect interface" on that thread, and an uncaught
 * exception there kills the whole app.
 *
 * This handler swallows exactly that one fault and hands everything else to the handler that was
 * installed before, so real crashes still behave normally.
 */
object AdsCrashGuard {
    fun install() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            val message = e?.message ?: ""
            val gmsBinderFault = e is SecurityException && message.contains("Binder invocation to an incorrect interface")
            if (gmsBinderFault) {
                try { System.err.println("KKAds: ignored Play services binder fault on " + (t?.name ?: "?")) } catch (_: Throwable) {}
            } else {
                previous?.uncaughtException(t, e)
            }
        }
    }
}
