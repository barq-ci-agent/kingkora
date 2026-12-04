package com.kingkora.app

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest

/** Basic tamper check: the APK must be signed with the official King Kora key and must not be debuggable. */
object Integrity {
    private const val EXPECTED = "9A8BAAEF16CF841A5E88736F2E239B6FBADCFB24F8BDB01DFEF55275417581F8"
    fun ok(c: Context): Boolean {
        return try {
            if (c.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) return false
            val sigs = if (Build.VERSION.SDK_INT >= 28) {
                c.packageManager.getPackageInfo(c.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo.apkContentsSigners
            } else {
                @Suppress("DEPRECATION")
                c.packageManager.getPackageInfo(c.packageName, PackageManager.GET_SIGNATURES).signatures
            }
            sigs.any { s -> MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02X".format(it) } == EXPECTED }
        } catch (e: Throwable) { false }
    }
}
