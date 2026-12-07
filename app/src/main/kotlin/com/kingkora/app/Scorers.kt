package com.kingkora.app

import android.content.Context
import org.json.JSONObject

val SCORERS_URL = Obf.s("aHR0cHM6Ly9raW5na29yYS1hcHAucGFnZXMuZGV2L3Njb3JlcnMuanNvbg==")

data class Scorer(val name: String, val team: String, val goals: Int)

/**
 * League scorers. No free feed publishes them for the Egyptian Premier League, so the list lives in
 * a small editable file on the site (scorers.json) and the copy inside the app is the fallback.
 */
object Scorers {
    private const val KEY = "scorers"

    fun parse(raw: String): List<Scorer> {
        val j = JSONObject(raw)
        val a = j.optJSONArray("list") ?: return emptyList()
        val out = ArrayList<Scorer>()
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val name = o.optString("name", "")
            if (name.isEmpty()) continue
            out.add(Scorer(name, o.optString("team", ""), o.optInt("goals", 0)))
        }
        return out.sortedByDescending { it.goals }
    }

    fun bundled(c: Context): List<Scorer> = try {
        parse(c.assets.open("scorers.json").bufferedReader(Charsets.UTF_8).use { it.readText() })
    } catch (e: Exception) { emptyList() }

    fun cached(c: Context): List<Scorer> = try {
        c.getSharedPreferences("kk", 0).getString(KEY, null)?.let { parse(it) } ?: emptyList()
    } catch (e: Exception) { emptyList() }

    fun best(c: Context): List<Scorer> = cached(c).ifEmpty { bundled(c) }

    fun fetch(c: Context): List<Scorer> {
        val raw = http("$SCORERS_URL?t=" + System.currentTimeMillis(), "KingKora/3.1")
        val list = parse(raw)
        if (list.isNotEmpty()) c.getSharedPreferences("kk", 0).edit().putString(KEY, raw).apply()
        return list
    }
}
