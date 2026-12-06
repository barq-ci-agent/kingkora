package com.kingkora.app

/** Keeps endpoint literals out of the dex; they are decoded at runtime. */
internal object Obf {
    fun s(b: String): String = String(android.util.Base64.decode(b, android.util.Base64.NO_WRAP), Charsets.UTF_8)
}
