package com.kingkora.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

val FOOTBALL_URL = Obf.s("aHR0cHM6Ly9raW5na29yYS1hcHAucGFnZXMuZGV2L2Zvb3RiYWxsLmpzb24=")
val CAIRO: TimeZone = TimeZone.getTimeZone("Africa/Cairo")

data class Team(val name: String, val code: String, val color: String)
data class Fx(val id: String, val round: Int, val ts: Long, val home: String, val away: String, val venue: String)
data class Rs(val id: String, val round: Int, val ts: Long, val home: String, val away: String, val hs: Int, val aws: Int)
data class Row(val rank: Int, val team: String, val played: Int, val win: Int, val draw: Int, val loss: Int, val gf: Int, val ga: Int, val gd: Int, val points: Int)

/** The whole Egyptian Premier League feed the app draws: one small JSON file produced by the site pipeline. */
data class Ball(
    val league: String,
    val season: String,
    val round: Int,
    val roundsTotal: Int,
    val teams: Map<String, Team>,
    val fixtures: List<Fx>,
    val results: List<Rs>,
    val rows: List<Row>,
    val at: Long
) {
    fun team(name: String): Team = teams[name] ?: Team(name, name.take(3), "#475569")
    fun fixturesOfRound(r: Int): List<Fx> = fixtures.filter { it.round == r }
    fun nextFixture(now: Long): Fx? = fixtures.firstOrNull { it.ts > now }
    fun todayFixtures(now: Long): List<Fx> = fixtures.filter { cairoKey(it.ts) == cairoKey(now) }
}

private val AR_DAYS = arrayOf("الأحد", "الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت")
private val AR_MONTHS = arrayOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")

private fun cal(ts: Long): Calendar = Calendar.getInstance(CAIRO).apply { timeInMillis = ts }

fun cairoKey(ts: Long): String {
    val c = cal(ts)
    return String.format(Locale.US, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
}

fun dayLabel(ts: Long): String {
    val c = cal(ts)
    return AR_DAYS[c.get(Calendar.DAY_OF_WEEK) - 1] + " " + c.get(Calendar.DAY_OF_MONTH) + " " + AR_MONTHS[c.get(Calendar.MONTH)]
}

fun shortDay(ts: Long): String {
    val c = cal(ts)
    return AR_DAYS[c.get(Calendar.DAY_OF_WEEK) - 1] + " " + c.get(Calendar.DAY_OF_MONTH) + "/" + (c.get(Calendar.MONTH) + 1)
}

fun timeLabel(ts: Long): String {
    val c = cal(ts)
    val h = c.get(Calendar.HOUR_OF_DAY)
    val m = c.get(Calendar.MINUTE)
    val h12 = if (h % 12 == 0) 12 else h % 12
    return String.format(Locale.US, "%d:%02d", h12, m) + if (h < 12) " ص" else " م"
}

fun countdown(ms: Long): String {
    if (ms <= 0) return "الآن"
    val mins = ms / 60000L
    return when {
        mins < 1 -> "بعد أقل من دقيقة"
        mins < 60 -> "بعد $mins دقيقة"
        mins < 1440 -> "بعد ${mins / 60} ساعة و${mins % 60} دقيقة"
        else -> "بعد ${mins / 1440} يوم"
    }
}

object BallRepo {
    private const val KEY = "ball"

    fun parse(raw: String): Ball {
        val j = JSONObject(raw)
        val lg = j.optJSONObject("league") ?: JSONObject()
        val teams = HashMap<String, Team>()
        j.optJSONArray("teams")?.let { a ->
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                val ar = o.optString("ar", "")
                if (ar.isEmpty()) continue
                teams[o.optString("en", ar)] = Team(ar, o.optString("code", ar.take(3)), o.optString("color", "#475569"))
            }
        }
        fun ts(s: String): Long = try {
            val f = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
            f.timeZone = TimeZone.getTimeZone("UTC")
            f.parse(s)?.time ?: 0L
        } catch (e: Exception) { 0L }

        val fixtures = ArrayList<Fx>()
        j.optJSONArray("fixtures")?.let { a ->
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                val t = ts(o.optString("ts", ""))
                if (t <= 0) continue
                fixtures.add(Fx(o.optString("id", "f$i"), o.optInt("round", 0), t, o.optString("home", ""), o.optString("away", ""), o.optString("venue", "")))
            }
        }
        val results = ArrayList<Rs>()
        j.optJSONArray("results")?.let { a ->
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                val t = ts(o.optString("ts", ""))
                if (t <= 0) continue
                results.add(Rs(o.optString("id", "r$i"), o.optInt("round", 0), t, o.optString("home", ""), o.optString("away", ""), o.optInt("hs", 0), o.optInt("as", 0)))
            }
        }
        val rows = ArrayList<Row>()
        j.optJSONArray("standings")?.let { a ->
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                rows.add(Row(o.optInt("rank", i + 1), o.optString("team", ""), o.optInt("played", 0), o.optInt("win", 0),
                    o.optInt("draw", 0), o.optInt("loss", 0), o.optInt("gf", 0), o.optInt("ga", 0), o.optInt("gd", 0), o.optInt("points", 0)))
            }
        }
        val at = try { java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(j.optString("generatedAt", "").take(19))?.time ?: 0L } catch (e: Exception) { 0L }
        return Ball(
            lg.optString("name", "الدوري المصري الممتاز"),
            lg.optString("season", ""),
            lg.optInt("round", 0),
            lg.optInt("roundsTotal", 34),
            teams,
            fixtures.sortedBy { it.ts },
            results.sortedByDescending { it.ts },
            rows,
            at
        )
    }

    fun cached(c: Context): Ball? = try {
        c.getSharedPreferences("kk", 0).getString(KEY, null)?.let { parse(it) }
    } catch (e: Exception) { null }

    fun bundled(c: Context): Ball? = try {
        parse(c.assets.open("ball.json").bufferedReader(Charsets.UTF_8).use { it.readText() })
    } catch (e: Exception) { null }

    fun load(c: Context): Ball? {
        val raw = http("$FOOTBALL_URL?t=" + System.currentTimeMillis(), "KingKora/3.0")
        val b = parse(raw)
        if (b.fixtures.isEmpty() && b.results.isEmpty()) throw java.io.IOException("empty feed")
        c.getSharedPreferences("kk", 0).edit().putString(KEY, raw).apply()
        return b
    }

    /** Whatever we can show right now: the last download, else the copy shipped inside the app. */
    fun best(c: Context): Ball? = cached(c) ?: bundled(c)
}
