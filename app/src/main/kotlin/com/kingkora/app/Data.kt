package com.kingkora.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors
import java.util.concurrent.Future

val SITE_URL = Obf.s("aHR0cHM6Ly9raW5na29yYS10di5ibG9nc3BvdC5jb20v")
val APK_URL = Obf.s("aHR0cHM6Ly9raW5na29yYS1hcHAucGFnZXMuZGV2L2tpbmdrb3JhLmFwaw==")
val TV_APK_URL = Obf.s("aHR0cHM6Ly9raW5na29yYS1hcHAucGFnZXMuZGV2L2tpbmdrb3JhLXR2LmFwaw==")
val VERSION_URL = Obf.s("aHR0cHM6Ly9raW5na29yYS1hcHAucGFnZXMuZGV2L3ZlcnNpb24uanNvbg==")
val ESPN = Obf.s("aHR0cHM6Ly9zaXRlLmFwaS5lc3BuLmNvbS9hcGlzL3NpdGUvdjIvc3BvcnRzL3NvY2Nlci9hbGwv")

data class Channel(val name: String, val cat: String, val logo: String, val url: String, val desc: String)
data class Server(val channel: String, val name: String, val type: String, val value: String)
data class Video(val title: String, val id: String, val source: String)
data class Item(val name: String, val cat: String, val poster: String, val url: String, val kind: String)

/** One catalog row per line: name|category|poster|url|kind */
fun parseItems(s: String): List<Item> = s.replace("\r", "").split("\n").map { it.trim() }.filter { it.isNotEmpty() }
    .map { line -> line.split("|").map { it.trim() } }
    .filter { it.size >= 4 && it[0].isNotEmpty() && it[3].isNotEmpty() }
    .map { Item(it[0], it[1], it[2], it[3], it.getOrElse(4) { "link" }) }

/** One feed row per line: name|url */
fun parseFeeds(s: String): List<Pair<String, String>> = s.replace("\r", "").split("\n").map { it.trim() }.filter { it.isNotEmpty() }
    .map { it.split("|") }.filter { it.size >= 2 && it[1].startsWith("http") }.map { it[0].trim() to it[1].trim() }

private fun rxTag(x: String, n: String): String =
    Regex("<" + n + "[^>]*>(?:<!\\[CDATA\\[)?(.*?)(?:\\]\\]>)?</" + n + ">", RegexOption.DOT_MATCHES_ALL)
        .find(x)?.groupValues?.get(1)?.trim() ?: ""

private fun rxAttr(x: String, tag: String, attr: String): String =
    Regex("<" + tag + "[^>]*" + attr + "=\"([^\"]+)\"").find(x)?.groupValues?.get(1) ?: ""

private fun unesc(s: String) = s.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
    .replace("&lt;", "<").replace("&gt;", ">").replace("<![CDATA[", "").replace("]]>", "").trim()

/** Pulls a news/media feed (RSS 2.0 or Atom) into catalog items. Official feeds only. */
fun fetchFeed(url: String, fallbackCat: String): List<Item> {
    val xml = http(url, tries = 2)
    var blocks = Regex("<item[\\s>].*?</item>", RegexOption.DOT_MATCHES_ALL).findAll(xml).map { it.value }.toList()
    if (blocks.isEmpty()) blocks = Regex("<entry[\\s>].*?</entry>", RegexOption.DOT_MATCHES_ALL).findAll(xml).map { it.value }.toList()
    val out = ArrayList<Item>()
    for (b in blocks.take(40)) {
        val title = unesc(rxTag(b, "title"))
        var link = unesc(rxTag(b, "link"))
        if (link.isEmpty() || !link.startsWith("http")) link = unesc(rxAttr(b, "link", "href"))
        var img = rxAttr(b, "media:thumbnail", "url")
        if (img.isEmpty()) img = rxAttr(b, "enclosure", "url")
        if (img.isEmpty()) img = rxAttr(b, "media:content", "url")
        if (img.isEmpty()) img = rxAttr(b, "img", "src")
        val cat = unesc(rxTag(b, "category")).ifEmpty { fallbackCat }
        if (title.isNotEmpty() && link.startsWith("http")) out.add(Item(title, cat, img, link, "link"))
    }
    return out
}
data class Match(
    val id: String, val time: Long, val league: String, val home: String, val away: String,
    val hs: String, val aws: String, val hl: String, val al: String,
    val state: String, val clock: String, val detail: String, val tv: String
)
data class AppData(
    val channels: List<Channel>, val servers: List<Server>, val videos: List<Video>,
    val av: Map<String, String>, val siteName: String
)

fun http(url: String, ua: String = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36", tries: Int = 3): String {
    var last: Exception? = null
    for (i in 0 until tries) {
        try {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 8000; c.readTimeout = 12000
            c.setRequestProperty("User-Agent", ua)
            try {
                val code = c.responseCode
                if (code !in 200..299) throw java.io.IOException("HTTP $code")
                return c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally { c.disconnect() }
        } catch (e: Exception) {
            last = e
            if (i < tries - 1) try { Thread.sleep(600L * (i + 1)) } catch (_: InterruptedException) {}
        }
    }
    throw last ?: java.io.IOException("network")
}

private fun jsonMap(s: String): Map<String, String> {
    val j = JSONObject(s); val m = HashMap<String, String>()
    for (k in j.keys()) m[k] = j.optString(k)
    return m
}

object Repo {
    val pool = Executors.newFixedThreadPool(8)
    lateinit var ctx: Context
    var lgn: Map<String, String> = emptyMap()
    var tmn: Map<String, String> = emptyMap()
    var av: Map<String, String> = emptyMap()

    fun init(c: Context) {
        ctx = c.applicationContext
        fun asset(n: String) = ctx.assets.open(n).bufferedReader(Charsets.UTF_8).use { it.readText() }
        lgn = jsonMap(asset("lgn.json")); tmn = jsonMap(asset("tmn.json")); av = jsonMap(asset("av.json"))
    }

    private fun lines(s: String?) = (s ?: "").replace("\r", "").split("\n").map { it.trim() }.filter { it.isNotEmpty() }
    private fun cols(l: String) = l.split("|").map { it.trim() }

    fun parseConfig(j: JSONObject): AppData {
        val ch = lines(j.optString("chs")).map { cols(it) }.filter { it.size >= 4 }.map {
            Channel(it[0], it[1], it[2], it[3], it.getOrElse(4) { "" })
        }
        val sv = lines(j.optString("srv")).map { cols(it) }.filter { it.size >= 4 }.map { Server(it[0], it[1], it[2], it[3]) }
        val vd = lines(j.optString("vid")).map { cols(it) }.filter { it.size >= 3 }.map { Video(it[0], it[1], it[2]) }
        val site = lines(j.optString("site")).firstOrNull() ?: "كينج كورة"
        return AppData(ch, sv, vd, av, site)
    }

    fun cached(): AppData? {
        val p = ctx.getSharedPreferences("kk", 0).getString("cfg", null)
        return try { if (p != null) parseConfig(JSONObject(p)) else null } catch (e: Exception) { null }
    }

    fun bundled(): AppData =
        parseConfig(JSONObject(ctx.assets.open("kkd.json").bufferedReader(Charsets.UTF_8).use { it.readText() }))

    /** Reads the same config the website uses (edited from Blogger), so site edits apply to the app. */
    fun loadConfig(): AppData {
        val html = http(SITE_URL)
        val i = html.indexOf("var KKD=")
        require(i >= 0) { "no config" }
        val e = html.indexOf("\n", i)
        val raw = html.substring(i + 8, e).trim().trimEnd(';')
        val j = JSONObject(raw)
        val parsed = parseConfig(j)
        require(parsed.channels.isNotEmpty()) { "empty config" }
        ctx.getSharedPreferences("kk", 0).edit().putString("cfg", raw).apply()
        return parsed
    }

    private val cairo = TimeZone.getTimeZone("Africa/Cairo")
    fun cairoKey(t: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = cairo }.format(Date(t))
    fun dayLabel(key: String): String {
        val d = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = cairo }.parse(key)!!
        return SimpleDateFormat("EEE d MMM", Locale("ar", "EG")).apply { timeZone = cairo }.format(d)
    }
    fun timeLabel(t: Long): String = SimpleDateFormat("hh:mm a", Locale("ar", "EG")).apply { timeZone = cairo }.format(Date(t))
    fun tm(n: String) = tmn[n] ?: n

    fun leagueName(e: JSONObject): String {
        var s = e.optJSONObject("season")?.optString("slug", "") ?: ""
        s = s.replace(Regex("^\\d{4}(-\\d{2,4})?-"), "")
        lgn[s]?.let { return it }
        for ((k, v) in lgn) if (s.contains(k)) return v
        val note = e.optJSONArray("competitions")?.optJSONObject(0)?.optString("altGameNote", "") ?: ""
        return if (note.isNotEmpty()) note else if (s.isNotEmpty()) s.replace("-", " ") else "مباريات أخرى"
    }

    fun saveMatches(m: List<Match>) {
        try {
            val a = JSONArray()
            for (x in m) a.put(JSONObject().put("id", x.id).put("t", x.time).put("lg", x.league).put("h", x.home).put("a", x.away)
                .put("hs", x.hs).put("as", x.aws).put("hl", x.hl).put("al", x.al).put("st", x.state).put("ck", x.clock).put("dt", x.detail).put("tv", x.tv))
            ctx.getSharedPreferences("kk", 0).edit().putString("matches", a.toString()).apply()
        } catch (e: Exception) {}
    }

    fun cachedMatches(): List<Match>? = try {
        val s = ctx.getSharedPreferences("kk", 0).getString("matches", null)
        if (s == null) null else {
            val a = JSONArray(s); val today = cairoKey(System.currentTimeMillis()); val out = ArrayList<Match>()
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                val m = Match(o.getString("id"), o.getLong("t"), o.getString("lg"), o.getString("h"), o.getString("a"), o.getString("hs"), o.getString("as"),
                    o.getString("hl"), o.getString("al"), o.getString("st"), o.getString("ck"), o.getString("dt"), o.getString("tv"))
                if (cairoKey(m.time) >= today) out.add(m)
            }
            if (out.isEmpty()) null else out
        }
    } catch (e: Exception) { null }

    /** Returns null when every day failed (offline / blocked), so the caller keeps showing cached data. */
    fun loadMatches(): List<Match>? {
        val fmt = SimpleDateFormat("yyyyMMdd", Locale.US).apply { timeZone = cairo }
        val base = System.currentTimeMillis()
        val futs = ArrayList<Future<List<Match>?>>()
        for (i in 0 until 8) {
            val k = fmt.format(Date(base + i * 86400000L))
            futs.add(pool.submit<List<Match>?> {
                try {
                    val j = JSONObject(http(ESPN + "scoreboard?dates=$k&limit=300", "KingKora/2.0"))
                    val ev = j.optJSONArray("events") ?: return@submit emptyList<Match>()
                    val out = ArrayList<Match>()
                    for (x in 0 until ev.length()) {
                        val e = ev.getJSONObject(x)
                        val c = e.getJSONArray("competitions").getJSONObject(0)
                        val a = c.getJSONArray("competitors")
                        var h: JSONObject? = null; var w: JSONObject? = null
                        for (q in 0 until a.length()) {
                            val o = a.getJSONObject(q)
                            if (o.optString("homeAway") == "home") h = o else w = o
                        }
                        if (h == null || w == null) continue
                        val st = e.getJSONObject("status")
                        val ty = st.getJSONObject("type")
                        val iso = e.getString("date")
                        val t = SimpleDateFormat("yyyy-MM-dd'T'HH:mm'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(iso)!!.time
                        val tvs = LinkedHashSet<String>()
                        val gb = c.optJSONArray("geoBroadcasts")
                        if (gb != null) for (z in 0 until gb.length()) {
                            val n = gb.getJSONObject(z).optJSONObject("media")?.optString("shortName", "") ?: ""
                            if (n.isNotEmpty()) tvs.add(n)
                        }
                        out.add(Match(
                            e.getString("id"), t, leagueName(e),
                            tm(h.getJSONObject("team").optString("displayName")), tm(w.getJSONObject("team").optString("displayName")),
                            h.optString("score"), w.optString("score"),
                            h.getJSONObject("team").optString("logo"), w.getJSONObject("team").optString("logo"),
                            ty.optString("state"), st.optString("displayClock"), ty.optString("shortDetail"), tvs.joinToString("، ")
                        ))
                    }
                    out
                } catch (e: Exception) { null }
            })
        }
        val seen = HashSet<String>(); val all = ArrayList<Match>()
        var okDays = 0; val okKeys = HashSet<String>()
        for (f in futs) { val r = try { f.get() } catch (e: Exception) { null }; if (r != null) { okDays++; for (m in r) { okKeys.add(cairoKey(m.time)); if (seen.add(m.id)) all.add(m) } } }
        val manual = try { Remote.cached().manual } catch (e: Exception) { emptyList() }
        if (okDays == 0) return if (manual.isEmpty()) null else manual.sortedBy { it.time }
        // days that failed this round keep their last known matches instead of vanishing
        if (okDays < 8) cachedMatches()?.forEach { if (!okKeys.contains(cairoKey(it.time)) && seen.add(it.id)) all.add(it) }
        manual.forEach { if (seen.add(it.id)) all.add(it) }
        all.sortBy { it.time }
        return all
    }

    fun logoFor(d: AppData, c: Channel): String {
        if (c.logo.isNotEmpty()) return c.logo
        val n = c.name.lowercase()
        if (n.startsWith("bein")) return av["UCJUCcJUeh0Cz2xyKwkw5Q1w"] ?: ""
        for (s in d.servers) if (s.channel.lowercase() == n && av.containsKey(s.value)) return av[s.value]!!
        val m = Regex("channel/(UC[\\w-]{22})").find(c.url)
        return if (m != null) av[m.groupValues[1]] ?: "" else ""
    }

    fun serversFor(d: AppData, c: Channel): List<Server> {
        val own = d.servers.filter { it.channel.equals(c.name, true) }
        // The panel's servers first, then any known backup routes, without repeating an address.
        return (own + Fallback.forChannel(c.name)).distinctBy { it.value }
    }
}
