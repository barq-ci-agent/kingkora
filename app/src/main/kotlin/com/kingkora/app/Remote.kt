package com.kingkora.app

import org.json.JSONObject

/** Ads stay off until real ad unit ids are proven to render. Banner only: nothing may cover the content. */
val ADS_LIVE: Boolean get() = BuildConfig.DEMO
val APP_JSON_URL = Obf.s("aHR0cHM6Ly9raW5na29yYS1hcHAucGFnZXMuZGV2L2FwcC5qc29u")
val REMOTE_URL = Obf.s("aHR0cHM6Ly9raW5na29yYS1hcHAucGFnZXMuZGV2L3JlbW90ZS5qc29u")
val NEWS_URL = Obf.s("aHR0cHM6Ly9raW5na29yYS1hcHAucGFnZXMuZGV2L25ld3MuanNvbg==")
val MEDIA_URL = Obf.s("aHR0cHM6Ly9raW5na29yYS1hcHAucGFnZXMuZGV2L21lZGlhLmpzb24=")

data class NewsItem(val title: String, val body: String)

/**
 * One row in the movies, series or channels sections.
 *
 * media.json v2 adds the artwork and the numbers the new grid needs (year, genres, rating,
 * minutes, poster). Every one of them is optional: a v1 row with only title/sub/url still shows,
 * and a broken file leaves the sections empty instead of crashing.
 */
data class MediaItem(
    val title: String,
    val sub: String = "",
    val url: String = "",
    val id: String = "",
    val year: Int = 0,
    val genres: List<String> = emptyList(),
    val rating: Double = 0.0,
    val minutes: Int = 0,
    val poster: String = "",
    val src: String = "",
    val yt: String = "",
    /** Section key from media.json: masri / classic / doc / world / theater / seriesclassic / live. */
    val cat: String = "",
    val episodes: List<MediaItem> = emptyList()
) {
    /** "1925 · 94 دقيقة · رعب" - only the parts we actually know. */
    fun meta(): String {
        val parts = ArrayList<String>()
        if (year > 0) parts.add(year.toString())
        if (minutes > 0) parts.add("$minutes دقيقة")
        genres.firstOrNull()?.let { parts.add(it) }
        if (parts.isEmpty()) return sub
        return parts.joinToString(" · ")
    }

    val source: String get() = src.ifEmpty { "أرشيف الإنترنت" }
}

data class MediaSection(val key: String, val label: String, val kind: String = "movies")

/** What the panel decides about ads and its own banner; Ads reads this instead of a hard-coded switch. */
/** The banner image, mirrored into compose state so a late media.json still repaints the home list. */
object BannerState {
    val url = androidx.compose.runtime.mutableStateOf("")
}
object MediaGate {
    @Volatile var adsEnabled = true
    @Volatile var adsBanner = true
    @Volatile var adsInterstitial = true
    @Volatile var bannerImage = ""
    @Volatile var bannerLink = ""
}

data class Media(
    val movies: List<MediaItem> = emptyList(),
    val series: List<MediaItem> = emptyList(),
    val channels: List<MediaItem> = emptyList(),
    val sections: List<MediaSection> = emptyList()
)

/** Remote-controlled settings. Edit app.json / remote.json on the site and the app applies it on next open. */
data class Remote(
    val adsEnabled: Boolean = ADS_LIVE,
    val accent: String = "#22c55e",
    val texts: Map<String, String> = emptyMap(),
    val bannerText: String = "",
    val bannerUrl: String = "",
    val notice: String = "",
    val adsNetwork: String = "levelplay",
    val adsBannerId: String = "",
    val adsInterstitialId: String = "",
    val adsRewardedId: String = "",
    val adsGapSec: Int = 180,
    val notices: List<RemoteNotice> = emptyList(),
    val news: List<NewsItem> = emptyList(),
    val media: Media = Media()
) {
    fun t(k: String, d: String) = texts[k]?.takeIf { it.isNotEmpty() } ?: d

    companion object {
        fun parse(s: String): Remote {
            val j = JSONObject(s)
            val tx = HashMap<String, String>()
            j.optJSONObject("texts")?.let { o -> for (k in o.keys()) tx[k] = o.optString(k) }
            val b = j.optJSONObject("banner")
            return Remote(
                ADS_LIVE && j.optBoolean("adsEnabled", true),
                j.optString("accent", "#22c55e"),
                tx,
                b?.optString("text", "") ?: "",
                b?.optString("url", "") ?: "",
                j.optString("notice", ""),
                j.optJSONObject("ads")?.optString("network", "levelplay") ?: "levelplay",
                j.optJSONObject("ads")?.optString("banner", "") ?: "",
                j.optJSONObject("ads")?.optString("interstitial", "") ?: "",
                j.optJSONObject("ads")?.optString("rewarded", "") ?: "",
                j.optJSONObject("ads")?.optInt("gapSeconds", 180) ?: 180,
                parseNotices(j.optJSONArray("notifications")),
                parseNews(j.optJSONArray("news"))
            )
        }

        fun cached(): Remote = try {
            Repo.ctx.getSharedPreferences("kk", 0).getString("remote", null)?.let { parse(it) } ?: Remote()
        } catch (e: Exception) { Remote() }

        fun fetch(): Remote {
            var raw = ""
            var r: Remote? = null
            try {
                raw = http("$APP_JSON_URL?t=${System.currentTimeMillis()}", "KingKora/3.0")
                r = parse(raw)
            } catch (e: Exception) { r = null }
            if (r == null) {
                raw = http("$REMOTE_URL?t=${System.currentTimeMillis()}", "KingKora/3.0")
                r = parse(raw)
            }
            Repo.ctx.getSharedPreferences("kk", 0).edit().putString("remote", raw).apply()
            return r!!
        }
    }
}

data class RemoteNotice(val id: String, val at: Long, val body: String, val ttlMinutes: Int = 180)

private fun parseNews(a: org.json.JSONArray?): List<NewsItem> {
    if (a == null) return emptyList()
    val out = ArrayList<NewsItem>()
    for (i in 0 until a.length()) {
        val o = a.optJSONObject(i) ?: continue
        val t = o.optString("title", "").trim()
        if (t.isEmpty()) continue
        out.add(NewsItem(t, o.optString("body", "").trim()))
    }
    return out
}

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

/** Headlines from the site's news.json, flattened across Egypt, Arab and world. */
fun loadNews(): List<NewsItem> = try {
    val j = JSONObject(http(NEWS_URL, "KingKora/3.0"))
    val cats = j.optJSONObject("categories") ?: JSONObject()
    val out = ArrayList<NewsItem>()
    listOf("egypt", "arab", "world").forEach { key ->
        val a = cats.optJSONArray(key)
        if (a != null) for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val t = o.optString("title", "").trim()
            if (t.isNotEmpty()) out.add(NewsItem(t, o.optString("source", "").trim()))
        }
    }
    out
} catch (e: Throwable) { emptyList() }

/** Films, series and channels from the site's media.json, so the lists change without a new build. */
fun loadMedia(): Media = try {
    val j = JSONObject(http(MEDIA_URL, "KingKora/3.0"))
    fun rows(key: String): List<MediaItem> {
        val a = j.optJSONArray(key) ?: return emptyList()
        val out = ArrayList<MediaItem>()
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val t = o.optString("title", "").trim()
            val u = o.optString("url", "").trim()
            val eps = ArrayList<MediaItem>()
            o.optJSONArray("episodes")?.let { ea ->
                for (k in 0 until ea.length()) {
                    val e = ea.optJSONObject(k) ?: continue
                    val eu = e.optString("url", "").trim()
                    if (eu.isEmpty()) continue
                    eps.add(MediaItem(e.optString("t", "حلقة").trim(), "", eu, minutes = e.optInt("min", 0)))
                }
            }
            val yt = o.optString("yt", "").trim()
            // A YouTube channel has no direct stream of ours: it opens in YouTube's own player.
            if (t.isEmpty() || (u.isEmpty() && eps.isEmpty() && yt.isEmpty())) continue
            val g = ArrayList<String>()
            o.optJSONArray("genres")?.let { ga -> for (k in 0 until ga.length()) g.add(ga.optString(k, "").trim()) }
            out.add(MediaItem(
                title = t, sub = o.optString("sub", "").trim(), url = u,
                id = o.optString("id", "").trim(), year = o.optInt("year", 0),
                genres = g.filter { it.isNotEmpty() },
                rating = o.optDouble("rating", 0.0).let { if (it.isNaN()) 0.0 else it },
                minutes = o.optInt("minutes", 0), poster = o.optString("poster", "").trim(),
                src = o.optString("src", "").trim(), yt = yt, cat = o.optString("cat", "").trim(), episodes = eps
            ))
        }
        return out
    }
    val secs = ArrayList<MediaSection>()
    j.optJSONArray("sections")?.let { sa ->
        for (i in 0 until sa.length()) {
            val o = sa.optJSONObject(i) ?: continue
            val k = o.optString("key", "").trim()
            if (k.isEmpty()) continue
            secs.add(MediaSection(k, o.optString("label", k).trim(), o.optString("kind", "movies").trim()))
        }
    }
    j.optJSONObject("ads")?.let { a ->
        MediaGate.adsEnabled = a.optBoolean("enabled", true)
        MediaGate.adsBanner = a.optBoolean("banner", true)
        MediaGate.adsInterstitial = a.optBoolean("interstitial", true)
    }
    val bn = j.optJSONObject("banner")
    if (bn != null && bn.optBoolean("enabled", false) && bn.optString("image", "").isNotEmpty()) {
        MediaGate.bannerImage = bn.optString("image", "").trim()
        MediaGate.bannerLink = bn.optString("link", "").trim()
    } else {
        MediaGate.bannerImage = ""
        MediaGate.bannerLink = ""
    }
    BannerState.url.value = MediaGate.bannerImage
    android.util.Log.i("KKBanner", "media.json banner=" + MediaGate.bannerImage + " link=" + MediaGate.bannerLink)
    Media(rows("movies"), rows("series"), rows("channels"), secs)
} catch (e: Throwable) { Media() }
