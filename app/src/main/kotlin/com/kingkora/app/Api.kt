package com.kingkora.app

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Points and ad-free time.
 *
 * The Worker owns every number: it decides what an event is worth, caps it per Cairo day and keeps
 * the ad-free expiry on the account. This object only registers the device, asks for a credit, and
 * reads the balance back. Points buy ad-free time and nothing else - there is no cash, payout or
 * brand discount anywhere in this path.
 */
object Api {
    private val BASE = Obf.s("aHR0cHM6Ly9raW5na29yYS1wb2ludHMubWlkb2FyYmwyNC53b3JrZXJzLmRldg==")

    private fun prefs(c: Context) = c.getSharedPreferences("kk_api", Context.MODE_PRIVATE)

    fun deviceId(c: Context): String {
        val p = prefs(c)
        p.getString("device", null)?.let { return it }
        var d = try {
            android.provider.Settings.Secure.getString(c.contentResolver, android.provider.Settings.Secure.ANDROID_ID)
        } catch (e: Throwable) { null }
        if (d == null || d.length < 8) d = java.util.UUID.randomUUID().toString().replace("-", "")
        p.edit().putString("device", d).apply()
        return d
    }

    fun userId(c: Context): String? = prefs(c).getString("user", null)

    fun cairoDay(): String {
        val f = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        f.timeZone = java.util.TimeZone.getTimeZone("Africa/Cairo")
        return f.format(java.util.Date())
    }

    private fun call(path: String, body: JSONObject?): JSONObject? = try {
        val conn = URL(BASE + path).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        if (body == null) conn.requestMethod = "GET" else {
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("content-type", "application/json; charset=utf-8")
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
        }
        val ok = conn.responseCode in 200..299
        val txt = (if (ok) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() } ?: "{}"
        JSONObject(txt)
    } catch (e: Throwable) { null }

    /** Registers this device once. Safe to call on every start; the Worker returns the same account. */
    fun ensureUser(c: Context): String? {
        userId(c)?.let { return it }
        val j = call("/v1/user", JSONObject().put("deviceId", deviceId(c))) ?: return null
        val id = j.optString("userId", "")
        if (id.isEmpty()) return null
        prefs(c).edit().putString("user", id).putString("code", j.optString("referralCode", "")).apply()
        return id
    }

    fun credit(c: Context, kind: String, ref: String) {
        val id = ensureUser(c) ?: return
        call("/v1/credit", JSONObject().put("userId", id).put("kind", kind).put("ref", ref))
    }

    fun refresh(c: Context) {
        val id = ensureUser(c) ?: return
        val j = call("/v1/me?userId=" + java.net.URLEncoder.encode(id, "UTF-8"), null) ?: return
        prefs(c).edit().putInt("balance", j.optInt("balance", 0)).putLong("adfree", j.optLong("adFreeUntil", 0L)).apply()
    }

    fun balance(c: Context): Int = prefs(c).getInt("balance", -1)
    fun adFreeUntil(c: Context): Long = prefs(c).getLong("adfree", 0L)
    fun adFree(c: Context): Boolean = adFreeUntil(c) > System.currentTimeMillis()

    /** Buys ad-free days with points. Returns true when the Worker accepted the redemption. */
    fun redeem(c: Context, plan: String): Boolean {
        val id = ensureUser(c) ?: return false
        val j = call("/v1/redeem", JSONObject().put("userId", id).put("plan", plan)) ?: return false
        if (!j.optBoolean("redeemed", false)) return false
        prefs(c).edit().putLong("adfree", j.optLong("adFreeUntil", 0L)).putInt("balance", j.optInt("balance", 0)).apply()
        return true
    }

    /** True once this install has used its free trial of the ad blocker switch. */
    fun trialUsed(c: Context): Boolean = prefs(c).getBoolean("adtrial", false)

    /** The blocker switch itself: free for [days] days, once per install. Points plans cover longer. */
    fun startTrial(c: Context, days: Int = 7): Boolean {
        if (trialUsed(c)) return false
        prefs(c).edit()
            .putLong("adfree", System.currentTimeMillis() + days.toLong() * 86_400_000L)
            .putBoolean("adtrial", true)
            .apply()
        return true
    }

    fun stopAdFree(c: Context) {
        prefs(c).edit().putLong("adfree", 0L).apply()
    }
}
