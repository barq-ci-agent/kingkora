package com.kingkora.app

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors
import java.util.concurrent.Future

const val SITE_URL = "https://kingkora-tv.blogspot.com/"
const val APK_URL = "https://barq-ci-agent.github.io/kingkora/kingkora.apk"
const val VERSION_URL = "https://barq-ci-agent.github.io/kingkora/version.json"
const val ESPN = "https://site.api.espn.com/apis/site/v2/sports/soccer/all/"

data class Channel(val name: String, val cat: String, val logo: String, val url: String, val desc: String)
data class Server(val channel: String, val name: String, val type: String, val value: String)
data class Video(val title: String, val id: String, val source: String)
data class Match(
    val id: String, val time: Long, val league: String, val home: String, val away: String,
    val hs: String, val aws: String, val hl: String, val al: String,
    val state: String, val clock: String, val detail: String, val tv: String
)
data class AppData(
    val channels: List<Channel>, val servers: List<Server>, val videos: List<Video>,
    val av: Map<String, String>, val siteName: String
)

fun http(url: String, ua: String = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36"): String {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 10000; c.readTimeout = 15000
    c.setRequestProperty("User-Agent", ua)
    return c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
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
        ctx.getSharedPreferences("kk", 0).edit().putString("cfg", raw).apply()
        return parseConfig(j)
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

    fun loadMatches(): List<Match> {
        val fmt = SimpleDateFormat("yyyyMMdd", Locale.US).apply { timeZone = cairo }
        val base = System.currentTimeMillis()
        val futs = ArrayList<Future<List<Match>>>()
        for (i in 0 until 8) {
            val k = fmt.format(Date(base + i * 86400000L))
            futs.add(pool.submit<List<Match>> {
                try {
                    val j = JSONObject(http(ESPN + "scoreboard?dates=$k&limit=300", "KingKora/2.0"))
                    val ev = j.optJSONArray("events") ?: return@submit emptyList()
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
                } catch (e: Exception) { emptyList() }
            })
        }
        val seen = HashSet<String>(); val all = ArrayList<Match>()
        for (f in futs) for (m in f.get()) if (seen.add(m.id)) all.add(m)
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

    fun serversFor(d: AppData, c: Channel) = d.servers.filter { it.channel.equals(c.name, true) }
}
