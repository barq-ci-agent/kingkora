package com.kingkora.app

import android.content.Context
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/** Plain HTTP with retries. Every feed the app reads is a small JSON file. */
fun http(url: String, ua: String = "KingKora/3.0 (Android)", tries: Int = 3): String {
    var last: Exception? = null
    for (i in 0 until tries) {
        try {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 8000
            c.readTimeout = 12000
            c.setRequestProperty("User-Agent", ua)
            try {
                val code = c.responseCode
                if (code !in 200..299) throw java.io.IOException("HTTP $code")
                return c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally { c.disconnect() }
        } catch (e: Exception) {
            last = e
            if (i < tries - 1) try { Thread.sleep(700L * (i + 1)) } catch (_: InterruptedException) {}
        }
    }
    throw last ?: java.io.IOException("network")
}

object Repo {
    val pool = Executors.newFixedThreadPool(4)
    lateinit var ctx: Context
    fun init(c: Context) { ctx = c.applicationContext }
}
