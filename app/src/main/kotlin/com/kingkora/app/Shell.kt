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
        if (mv.isNotEmpty()) out.add(MediaSection("movies", "أفلام ومسلسلات", mv))
        val vd = lines(r.videos).filter { it.size >= 2 && it[0].isNotEmpty() && it[1].startsWith("http") }
            .map { MediaItem(it[0], it.getOrElse(2) { "" }, "", "", listOf(MediaServer("سيرفر 1", typeOf(it[1]), it[1]))) }
        if (vd.isNotEmpty()) out.add(MediaSection("videos", "فيديوهات", vd))
        return out
    }

    /** Test-only sections so the UI and the player can be exercised without the panel. */
    fun demo(): List<MediaSection> = listOf(
        MediaSection("movies", "أفلام", listOf(
            MediaItem("فيلم تجريبي 1", "أكشن", "", "بث تجريبي لاختبار المشغل", listOf(
                MediaServer("سيرفر 1", "hls", "https://example.invalid/none.m3u8"),
                MediaServer("سيرفر 2", "hls", "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"),
                MediaServer("سيرفر 3", "hls", "https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8"))),
            MediaItem("فيلم تجريبي 2", "دراما", "", "", listOf(MediaServer("سيرفر 1", "hls", "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8")))
        )),
        MediaSection("series", "مسلسلات", listOf(
            MediaItem("مسلسل تجريبي - حلقة 1", "دراما", "", "", listOf(MediaServer("سيرفر 1", "hls", "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8")))
        )),
        MediaSection("channels", "قنوات", listOf(
            MediaItem("قناة تجريبية", "اختبار", "", "بث تجريبي لاختبار المشغل", listOf(
                MediaServer("سيرفر 1", "hls", "https://example.invalid/none.m3u8"),
                MediaServer("سيرفر 2", "hls", "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8")))
        ))
    )
}
