package com.kingkora.app

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import org.json.JSONObject

/**
 * Club crests shipped inside the app (assets/crests/<slug>.png), keyed by the Arabic club name
 * in assets/crests/index.json. If a crest is missing the badge falls back to the club initials.
 */
object Crests {
    private var index: Map<String, String> = emptyMap()
    private val cache = HashMap<String, ImageBitmap?>()

    private fun load(ctx: Context) {
        if (index.isNotEmpty()) return
        try {
            val raw = ctx.assets.open("crests/index.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            val j = JSONObject(raw)
            val m = HashMap<String, String>()
            for (k in j.keys()) {
                val v = j.optString(k, "")
                if (v.isNotEmpty()) m[k] = v
            }
            index = m
        } catch (e: Exception) {
            index = emptyMap()
        }
    }

    fun of(ctx: Context, arabicName: String): ImageBitmap? {
        load(ctx)
        val key = arabicName.trim()
        if (cache.containsKey(key)) return cache[key]
        val slug = index[key]
        val bmp = if (slug == null) null else try {
            ctx.assets.open("crests/$slug.png").use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
        } catch (e: Exception) { null }
        cache[key] = bmp
        return bmp
    }
}
