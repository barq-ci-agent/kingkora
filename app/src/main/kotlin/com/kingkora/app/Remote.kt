package com.kingkora.app

import org.json.JSONObject

/** Ads stay off until real ad unit ids are proven to render (2.6.4). */
val ADS_LIVE: Boolean get() = BuildConfig.DEMO  // flip to true for release builds once an ad is proven to render
val APP_JSON_URL = Obf.s("aHR0cHM6Ly9raW5na29yYS1hcHAucGFnZXMuZGV2L2FwcC5qc29u")
val REMOTE_URL = Obf.s("aHR0cHM6Ly9raW5na29yYS1hcHAucGFnZXMuZGV2L3JlbW90ZS5qc29u")

/** Remote-controlled settings. Edit remote.json on the Pages site and the app applies it on next open. */
data class Remote(
    val adsEnabled: Boolean = ADS_LIVE,
    val interstitialEvery: Int = 4,
    val adBeforePlay: Boolean = true,
    val adBeforePlayEvery: Int = 2,
    val accent: String = "#22c55e",
    val tabs: List<String> = listOf("home", "matches", "channels", "videos", "more"),
    val texts: Map<String, String> = emptyMap(),
    val bannerText: String = "",
    val bannerUrl: String = "",
    val notice: String = "",
    val channels: String = "",
    val servers: String = "",
    val videos: String = "",
    val items: String = "",
    val feeds: String = "",
    val sections: List<MediaSection> = emptyList(),
    val adsNetwork: String = "levelplay",
    val adsBannerId: String = "",
    val adsInterstitialId: String = "",
    val adsRewardedId: String = "",
    val adsGapSec: Int = 180,
    // Panel-written notices: [{id, at:"2026-12-06T15:45:00+02:00", tz, body, ttlMinutes?}]
    val notices: List<RemoteNotice> = emptyList(),
    // Panel matches: [{id, league, home, away, startsAt (ISO UTC), status: scheduled|live|ended, channelTitle, manual}]
    val manual: List<Match> = emptyList()
) {
    fun t(k: String, d: String) = texts[k]?.takeIf { it.isNotEmpty() } ?: d

    companion object {
        fun parse(s: String): Remote {
            val j = JSONObject(s)
            val tabs = ArrayList<String>()
            j.optJSONArray("tabs")?.let { for (i in 0 until it.length()) tabs.add(it.getString(i)) }
            val tx = HashMap<String, String>()
            j.optJSONObject("texts")?.let { o -> for (k in o.keys()) tx[k] = o.optString(k) }
            val b = j.optJSONObject("banner")
            return Remote(
                (ADS_LIVE && j.optBoolean("adsEnabled", true)), j.optInt("interstitialEvery", 4), j.optBoolean("adBeforePlay", true), j.optInt("adBeforePlayEvery", 2), j.optString("accent", "#22c55e"),
                if (tabs.isEmpty()) Remote().tabs else tabs, tx,
                b?.optString("text", "") ?: "", b?.optString("url", "") ?: "",
                j.optString("notice", ""), j.optString("channels", ""), j.optString("servers", ""), j.optString("videos", ""),
                j.optString("items", ""), j.optString("feeds", ""),
                Shell.parseSections(j.optJSONArray("sections")),
                j.optJSONObject("ads")?.optString("network", "levelplay") ?: "levelplay",
                j.optJSONObject("ads")?.optString("banner", "") ?: "",
                j.optJSONObject("ads")?.optString("interstitial", "") ?: "",
                j.optJSONObject("ads")?.optString("rewarded", "") ?: "",
                j.optJSONObject("ads")?.optInt("gapSeconds", 180) ?: 180,
                parseNotices(j.optJSONArray("notifications")),
                parseManualMatches(j.optJSONArray("matches"))
            )
        }
        fun cached(): Remote = try {
            Repo.ctx.getSharedPreferences("kk", 0).getString("remote", null)?.let { parse(it) } ?: Remote()
        } catch (e: Exception) { Remote() }
        fun fetch(): Remote {
            // The panel's app.json first; the old remote.json if it is missing or broken.
            var raw = ""
            var r: Remote? = null
            try {
                raw = http("$APP_JSON_URL?t=${System.currentTimeMillis()}", "KingKora/2.0")
                r = parse(raw)
            } catch (e: Exception) { r = null }
            if (r == null) {
                raw = http("$REMOTE_URL?t=${System.currentTimeMillis()}", "KingKora/2.0")
                r = parse(raw)
            }
            Repo.ctx.getSharedPreferences("kk", 0).edit().putString("remote", raw).apply()
            return r!!
        }
    }
}

data class RemoteNotice(val id: String, val at: Long, val body: String, val ttlMinutes: Int = 180)

private fun parseNotices(a: org.json.JSONArray?): List<RemoteNotice> {
    if (a == null) return emptyList()
    val out = ArrayList<RemoteNotice>()
    val fmts = listOf("yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ss.SSSXXX", "yyyy-MM-dd'T'HH:mm:ssZ", "yyyy-MM-dd'T'HH:mm")
    for (i in 0 until a.length()) {
        val o = a.optJSONObject(i) ?: continue
        val body = o.optString("body", "").trim()
        val at = o.optString("at", "").trim()
        if (body.isEmpty() || at.isEmpty()) continue
        var t = 0L
        for (p in fmts) {
            try {
                val f = java.text.SimpleDateFormat(p, java.util.Locale.US)
                if (!p.endsWith("Z") && !p.endsWith("XXX")) f.timeZone = java.util.TimeZone.getTimeZone("Africa/Cairo")
                t = f.parse(at)?.time ?: 0L
                if (t > 0) break
            } catch (_: Exception) {}
        }
        if (t <= 0) continue
        val id = o.optString("id", "").ifEmpty { "n" + t }
        out.add(RemoteNotice(id, t, body, o.optInt("ttlMinutes", 180)))
    }
    return out.sortedBy { it.at }
}

/** Applies remote channel/server/video overrides on top of the site config. */
fun AppData.withRemote(r: Remote): AppData {
    fun lines(s: String) = s.replace("\r", "").split("\n").map { it.trim() }.filter { it.isNotEmpty() }.map { l -> l.split("|").map { it.trim() } }
    val ch = (if (r.channels.isNotBlank()) lines(r.channels).filter { it.size >= 4 }.map { Channel(it[0], it[1], it[2], it[3], it.getOrElse(4) { "" }) } else channels).ifEmpty { channels }
    val sv = (if (r.servers.isNotBlank()) lines(r.servers).filter { it.size >= 4 }.map { Server(it[0], it[1], it[2], it[3]) } else servers).ifEmpty { servers }
    val vd = (if (r.videos.isNotBlank()) lines(r.videos).filter { it.size >= 3 }.map { Video(it[0], it[1], it[2]) } else videos).ifEmpty { videos }
    return copy(channels = ch, servers = sv, videos = vd, siteName = r.t("app_title", siteName))
}

/** The app has no YouTube content: keep only official-site channels and native (HLS/MP4) or link servers. */
fun AppData.noYt(): AppData {
    val base = copy(
        channels = channels.filter { !it.url.contains("youtube.com", true) && !it.url.contains("youtu.be", true) },
        servers = servers.filter { it.type == "hls" || it.type == "mp4" || it.type == "link" },
        videos = emptyList()
    )
    if (!BuildConfig.DEMO) return base
    // Test build only: public test streams, used to exercise the player and server switching.
    val n = "قناة تجريبية (اختبار)"
    return base.copy(
        channels = listOf(Channel(n, "اختبار", "", "https://test-streams.mux.dev/", "بث تجريبي لاختبار المشغل")) + base.channels,
        servers = listOf(
            Server(n, "سيرفر 1", "hls", "https://example.invalid/none.m3u8"),
            Server(n, "سيرفر 2", "hls", "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"),
            Server(n, "سيرفر 3", "hls", "https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8")
        ) + base.servers
    )
}

private fun parseManualMatches(a: org.json.JSONArray?): List<Match> {
    if (a == null) return emptyList()
    val out = ArrayList<Match>()
    val fmts = listOf("yyyy-MM-dd'T'HH:mm:ss.SSSX", "yyyy-MM-dd'T'HH:mm:ssX", "yyyy-MM-dd'T'HH:mm'Z'")
    for (i in 0 until a.length()) {
        val o = a.optJSONObject(i) ?: continue
        val home = o.optString("home", "").trim(); val away = o.optString("away", "").trim()
        val at = o.optString("startsAt", "").trim()
        if (home.isEmpty() || away.isEmpty() || at.isEmpty()) continue
        var t = 0L
        for (p in fmts) {
            try {
                val f = java.text.SimpleDateFormat(p, java.util.Locale.US)
                f.timeZone = java.util.TimeZone.getTimeZone("UTC")
                t = f.parse(at)?.time ?: 0L
                if (t > 0) break
            } catch (_: Exception) {}
        }
        if (t <= 0) continue
        val state = when (o.optString("status", "scheduled")) { "live" -> "in"; "ended" -> "post"; else -> "pre" }
        val id = o.optString("id", "").ifEmpty { "m" + t + home }
        out.add(Match("manual-" + id, t, o.optString("league", ""), home, away, "", "", "", "", state, "", "", o.optString("channelTitle", "")))
    }
    return out
}
