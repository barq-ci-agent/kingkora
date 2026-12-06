package com.kingkora.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Test build only: lets the emulator UI test post the sample notifications without tapping through screens. */
class TestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!BuildConfig.DEMO) return
        try { Notify.test(context.applicationContext) } catch (_: Exception) {}
    }
}
