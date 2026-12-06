package com.kingkora.app

import org.json.JSONArray

/** One playback source for an item. type: hls | mp4 | web */
data class MediaServer(val name: String, val type: String, val url: String)

/** One entry from the control panel: a movie, a series episode or a channel. */
data class MediaItem(val title: String, val cat: String, val poster: String, val desc: String, val servers: List<MediaServer>)

/** One tab/section from the control panel. */
data class MediaSection(val id: String, val title: String, val items: List<MediaItem>)

/**
 * The whole content of the app comes from the panel's remote.json.
 * Primary shape: "sections": [ {id,title,items:[{title,cat,poster,desc,servers:[{name,type,url}]}]} ]
 * The older line fields (channels / items / videos) are still accepted so nothing breaks while the panel moves over.
 */
object Shell {
    fun typeOf(url: String, hint: String = ""): String {
        val h = hint.lowercase()
        if (h == "hls" || h == "mp4" || h == "web") return h
        val u = url.lowercase()
        return when {
            u.contains(".m3u8") -> "hls"
            u.contains(".mp4") || u.contains(".webm") -> "mp4"
            else -> "web"
        }
    }

    private fun lines(s: String) = s.replace("\r", "").split("\n").map { it.trim() }.filter { it.isNotEmpty() }.map { l -> l.split("|").map { it.trim() } }

    fun parseSections(arr: JSONArray?): List<MediaSection> {
        if (arr == null) return emptyList()
        val out = ArrayList<MediaSection>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "").ifEmpty { "s$i" }
            val title = o.optString("title", id)
            val items = ArrayList<MediaItem>()
            val ia = o.optJSONArray("items") ?: JSONArray()
            for (k in 0 until ia.length()) {
                val it = ia.optJSONObject(k) ?: continue
                val t = it.optString("title", "").trim()
                if (t.isEmpty()) continue
                val sv = ArrayList<MediaServer>()
                val sa = it.optJSONArray("servers") ?: JSONArray()
                for (z in 0 until sa.length()) {
                    val s = sa.optJSONObject(z) ?: continue
                    val u = s.optString("url", "").trim()
                    if (u.isEmpty()) continue
                    sv.add(MediaServer(s.optString("name", "سيرفر " + (z + 1)), typeOf(u, s.optString("type", "")), u))
                }
                val one = it.optString("url", "").trim()
                if (sv.isEmpty() && one.isNotEmpty()) sv.add(MediaServer("سيرفر 1", typeOf(one, it.optString("type", "")), one))
                items.add(MediaItem(t, it.optString("cat", ""), it.optString("poster", it.optString("img", "")), it.optString("desc", ""), sv))
            }
            if (items.isNotEmpty()) out.add(MediaSection(id, title, items))
        }
        return out
    }

    /** Sections for the app: the panel's sections, or the older line fields converted. */
    fun fromRemote(r: Remote): List<MediaSection> {
        if (r.sections.isNotEmpty()) return r.sections
        val out = ArrayList<MediaSection>()
        val ch = lines(r.channels).filter { it.size >= 4 && it[0].isNotEmpty() && it[3].startsWith("http") }
            .map { MediaItem(it[0], it.getOrElse(1) { "" }, it.getOrElse(2) { "" }, it.getOrElse(4) { "" }, listOf(MediaServer("سيرفر 1", typeOf(it[3]), it[3]))) }
        if (ch.isNotEmpty()) out.add(MediaSection("channels", "القنوات", ch))
        val mv = lines(r.items).filter { it.size >= 4 && it[0].isNotEmpty() && it[3].startsWith("http") }
            .map { MediaItem(it[0], it.getOrElse(1) { "" }, it.getOrElse(2) { "" }, "", listOf(MediaServer("سيرفر 1", typeOf(it[3], it.getOrElse(4) { "" }), it[3]))) }
        if (mv.isNotEmpty()) out.add(MediaSection("movies", "أفلام", mv))
        val vd = lines(r.videos).filter { it.size >= 2 && it[0].isNotEmpty() && it[1].startsWith("http") }
            .map { MediaItem(it[0], it.getOrElse(2) { "" }, "", "", listOf(MediaServer("سيرفر 1", typeOf(it[1]), it[1]))) }
        if (vd.isNotEmpty()) out.add(MediaSection("videos", "فيديوهات", vd))
        return out
    }

    /** Test-only content: 12 HLS channels + 6 mp4 films, in the same JSON shape the panel publishes. */
    fun demo(): List<MediaSection> {
        val hls = listOf(
            "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
            "https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8",
            "https://test-streams.mux.dev/pts_shift/master.m3u8"
        )
        val mp4 = listOf(
            "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
            "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4",
            "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4",
            "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4",
            "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerFun.mp4",
            "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerJoyrides.mp4"
        )
        val sb = StringBuilder("{\"sections\":[")
        sb.append("{\"id\":\"movies\",\"title\":\"أفلام\",\"items\":[")
        mp4.forEachIndexed { i, u ->
            if (i > 0) sb.append(",")
            sb.append("{\"title\":\"فيلم " + (i + 1) + "\",\"cat\":\"أكشن\",\"poster\":\"\",\"desc\":\"اختبار المشغل\",")
            sb.append("\"servers\":[{\"name\":\"سيرفر 1\",\"type\":\"hls\",\"url\":\"" + hls[i % hls.size] + "\"},")
            sb.append("{\"name\":\"سيرفر 2\",\"type\":\"mp4\",\"url\":\"" + u + "\"}]}")
        }
        sb.append("]},")
        sb.append("{\"id\":\"channels\",\"title\":\"قنوات\",\"items\":[")
        for (i in 0 until 12) {
            if (i > 0) sb.append(",")
            sb.append("{\"title\":\"قناة " + (i + 1) + "\",\"cat\":\"اختبار\",\"poster\":\"\",\"desc\":\"بث تجريبي\",")
            sb.append("\"servers\":[{\"name\":\"سيرفر 1\",\"type\":\"hls\",\"url\":\"https://example.invalid/none.m3u8\"},")
            sb.append("{\"name\":\"سيرفر 2\",\"type\":\"hls\",\"url\":\"" + hls[i % hls.size] + "\"}]}")
        }
        sb.append("]}]}")
        return parseSections(org.json.JSONArray(org.json.JSONObject(sb.toString()).getJSONArray("sections").toString()))
    }
}

/**
 * Backup stream addresses for channels whose official stream has more than one route.
 * Appended after the panel's own servers, so a dead route never leaves the channel unusable.
 */
object Fallback {
    private val AJM = listOf(
        "https://live-hls-web-ajm.getaj.net/AJM/index.m3u8",
        "https://live-hls-web-ajm.getaj.net/AJM/02.m3u8",
        "https://live-hls-web-ajm.getaj.net/AJM/04.m3u8"
    )
    private val AJA = listOf(
        "https://live-hls-web-aja.getaj.net/AJA/index.m3u8",
        "https://live-hls-web-aja.getaj.net/AJA/02.m3u8",
        "https://live-hls-web-aja.getaj.net/AJA/03.m3u8"
    )
    fun forChannel(name: String): List<Server> {
        val n = name.replace("\u200f", "").trim()
        val urls = when {
            n.contains("مباشر") && n.contains("جزيرة") -> AJM
            n.contains("جزيرة") -> AJA
            else -> emptyList()
        }
        return urls.mapIndexed { i, u -> Server(n, if (i == 0) "الرئيسي (احتياطي)" else "احتياطي " + (i + 1), "hls", u) }
    }
}
