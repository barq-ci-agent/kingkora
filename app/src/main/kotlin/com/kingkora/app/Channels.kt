package com.kingkora.app

import android.content.Context
import org.json.JSONObject

val CHANNELS_URL = Obf.s("aHR0cHM6Ly9raW5na29yYS1hcHAucGFnZXMuZGV2L2NoYW5uZWxzLmpzb24=")

/**
 * Which TV channel shows a match. Names only: the app never streams or links to a broadcast.
 * The whole map is editable on the site (channels.json) without shipping a new build, and the
 * copy inside the app is the offline fallback.
 */
data class ChannelMap(
    val default: String,
    val byTeam: Map<String, String>,
    val byMatch: Map<String, String>
) {
    fun of(id: String, home: String, away: String): String {
        byMatch[id]?.takeIf { it.isNotEmpty() }?.let { return it }
        byTeam[home]?.takeIf { it.isNotEmpty() }?.let { return it }
        byTeam[away]?.takeIf { it.isNotEmpty() }?.let { return it }
        return default
    }

    companion object {
        fun parse(raw: String): ChannelMap {
            val j = JSONObject(raw)
            fun m(key: String): Map<String, String> {
                val out = HashMap<String, String>()
                j.optJSONObject(key)?.let { o -> for (k in o.keys()) out[k] = o.optString(k, "") }
                return out
            }
            return ChannelMap(j.optString("default", "أون سبورت"), m("byTeam"), m("byMatch"))
        }
    }
}

object Channels {
    private const val KEY = "channels"

    fun bundled(c: Context): ChannelMap? = try {
        ChannelMap.parse(c.assets.open("channels.json").bufferedReader(Charsets.UTF_8).use { it.readText() })
    } catch (e: Exception) { null }

    fun cached(c: Context): ChannelMap? = try {
        c.getSharedPreferences("kk", 0).getString(KEY, null)?.let { ChannelMap.parse(it) }
    } catch (e: Exception) { null }

    fun best(c: Context): ChannelMap? = cached(c) ?: bundled(c)

    fun fetch(c: Context): ChannelMap? {
        val raw = http("$CHANNELS_URL?t=" + System.currentTimeMillis(), "KingKora/3.1")
        val m = ChannelMap.parse(raw)
        if (m.default.isEmpty() && m.byTeam.isEmpty()) throw java.io.IOException("empty channels")
        c.getSharedPreferences("kk", 0).edit().putString(KEY, raw).apply()
        return m
    }
}
