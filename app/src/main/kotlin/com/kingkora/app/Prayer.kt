package com.kingkora.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

/**
 * Prayer times for Egyptian cities, from the public Aladhan API (no key), method 5 = Egyptian General
 * Authority of Survey. The whole month is downloaded once and kept on the device, so the app never
 * needs the network to show a time or to fire an adhan alarm.
 */
object Prayer {
    val CITIES = listOf(
        "القاهرة" to "Cairo", "الجيزة" to "Giza", "الإسكندرية" to "Alexandria", "طنطا" to "Tanta",
        "المنصورة" to "Mansoura", "الزقازيق" to "Zagazig", "دمياط" to "Damietta", "بورسعيد" to "Port Said",
        "الإسماعيلية" to "Ismailia", "السويس" to "Suez", "كفر الشيخ" to "Kafr El Sheikh", "دمنهور" to "Damanhour",
        "بنها" to "Banha", "شبين الكوم" to "Shebin El Kom", "الفيوم" to "Fayoum", "بني سويف" to "Beni Suef",
        "المنيا" to "Minya", "أسيوط" to "Asyut", "سوهاج" to "Sohag", "قنا" to "Qena", "الأقصر" to "Luxor",
        "أسوان" to "Aswan", "الغردقة" to "Hurghada", "شرم الشيخ" to "Sharm El Sheikh", "مرسى مطروح" to "Marsa Matruh"
    )
    val NAMES = arrayOf("الفجر", "الظهر", "العصر", "المغرب", "العشاء")
    private val KEYS = arrayOf("f", "d", "a", "m", "i")

    private val LINES = listOf(
        "قوم صلّي، الكورة مش هتطير. الأهم الصلاة.",
        "الأذان أذّن. قوم صلّي وارجع كمّل الماتش.",
        "الصلاة أولى من أي ماتش. قوم صلّي دلوقتي.",
        "وقت الصلاة. قوم صلّي، والكورة مستنياك بعدها."
    )

    fun prefs(c: Context) = c.getSharedPreferences("prayer", 0)
    fun enabled(c: Context) = prefs(c).getBoolean("enabled", false)
    fun setEnabled(c: Context, on: Boolean) = prefs(c).edit().putBoolean("enabled", on).apply()
    fun cityIndex(c: Context) = prefs(c).getInt("city", 0).coerceIn(0, CITIES.size - 1)
    fun city(c: Context) = CITIES[cityIndex(c)]
    fun setCity(c: Context, i: Int) {
        prefs(c).edit().putInt("city", i.coerceIn(0, CITIES.size - 1)).apply()
        prefs(c).edit().putString("days", "").apply()
    }

    private fun days(c: Context): JSONObject = try { JSONObject(prefs(c).getString("days", "") ?: "") } catch (e: Exception) { JSONObject() }
    private fun saveDays(c: Context, j: JSONObject) = prefs(c).edit().putString("days", j.toString()).apply()

    private fun key(y: Int, m: Int, d: Int) = String.format(Locale.US, "%04d-%02d-%02d", y, m, d)

    /** Downloads the month that contains today (and next month late in the month). */
    fun refresh(c: Context, force: Boolean = false) {
        val now = Calendar.getInstance(CAIRO)
        val have = days(c)
        val today = key(now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1, now.get(Calendar.DAY_OF_MONTH))
        if (!force && have.has(today) && have.length() > 20) return
        val city = city(c).second
        val out = JSONObject()
        val months = ArrayList<Pair<Int, Int>>()
        months.add(now.get(Calendar.YEAR) to now.get(Calendar.MONTH) + 1)
        if (now.get(Calendar.DAY_OF_MONTH) >= 25) {
            val n = Calendar.getInstance(CAIRO); n.timeInMillis = now.timeInMillis; n.add(Calendar.MONTH, 1)
            months.add(n.get(Calendar.YEAR) to n.get(Calendar.MONTH) + 1)
        }
        for ((y, m) in months) {
            val url = "https://api.aladhan.com/v1/calendarByCity/$y/$m?city=" + city.replace(" ", "%20") + "&country=Egypt&method=5"
            val j = JSONObject(http(url, "KingKora/3.0"))
            val arr = j.optJSONArray("data") ?: continue
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val g = o.optJSONObject("date")?.optJSONObject("gregorian")?.optString("date", "") ?: ""
                val t = o.optJSONObject("timings") ?: continue
                val parts = g.split("-")
                if (parts.size != 3) continue
                val day = JSONObject()
                day.put("f", t.optString("Fajr", "").substringBefore(" ").trim())
                day.put("d", t.optString("Dhuhr", "").substringBefore(" ").trim())
                day.put("a", t.optString("Asr", "").substringBefore(" ").trim())
                day.put("m", t.optString("Maghrib", "").substringBefore(" ").trim())
                day.put("i", t.optString("Isha", "").substringBefore(" ").trim())
                out.put(parts[2] + "-" + parts[1] + "-" + parts[0], day)
            }
        }
        if (out.length() > 0) saveDays(c, out)
    }

    /** Today's five times as epoch millis, in order. Empty when nothing is cached yet. */
    fun todayTimes(c: Context): List<Pair<String, Long>> {
        val now = Calendar.getInstance(CAIRO)
        val k = key(now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1, now.get(Calendar.DAY_OF_MONTH))
        val day = days(c).optJSONObject(k) ?: return emptyList()
        val out = ArrayList<Pair<String, Long>>()
        for (i in KEYS.indices) {
            val v = day.optString(KEYS[i], "")
            val hm = v.split(":")
            if (hm.size != 2) continue
            val h = hm[0].trim().toIntOrNull() ?: continue
            val mi = hm[1].trim().toIntOrNull() ?: continue
            val cal = Calendar.getInstance(CAIRO)
            cal.set(now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH), h, mi, 0)
            cal.set(Calendar.MILLISECOND, 0)
            out.add(NAMES[i] to cal.timeInMillis)
        }
        return out
    }

    /** The next prayer from now: today's remaining one, or tomorrow's Fajr. */
    fun next(c: Context, now: Long = System.currentTimeMillis()): Pair<String, Long>? {
        todayTimes(c).firstOrNull { it.second > now }?.let { return it }
        val t = todayTimes(c)
        if (t.isNotEmpty()) {
            val last = t.last().second
            return "الفجر" to last + 24L * 3600_000L
        }
        return null
    }

    fun line(now: Long = System.currentTimeMillis()): String {
        val day = ((now / 86_400_000L) % LINES.size).toInt()
        return LINES[day]
    }

    fun post(c: Context, name: String) {
        if (!enabled(c) || !Notify.granted(c)) return
        Notify.post(c, 7100 + name.hashCode() % 100, Notify.CH_PRAYER, "حان وقت صلاة $name", line())
    }

    private fun pending(c: Context): PendingIntent {
        val i = Intent(c, PrayerReceiver::class.java).setAction("kk.prayer")
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
        return PendingIntent.getBroadcast(c, 4021, i, flags)
    }

    /** Arms the next adhan. Exact when the system allows it, otherwise the closest inexact alarm. */
    fun schedule(c: Context) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = pending(c)
        if (!enabled(c)) { try { am.cancel(pi) } catch (_: Exception) {}; return }
        val nx = next(c) ?: return
        if (nx.second <= System.currentTimeMillis()) return
        try {
            val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nx.second, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nx.second, pi)
        } catch (e: Exception) {
            try { am.set(AlarmManager.RTC_WAKEUP, nx.second, pi) } catch (_: Exception) {}
        }
    }

    /** Called on app start and from the safety worker: keep the cache fresh and the next alarm armed. */
    fun tick(c: Context) {
        try { refresh(c) } catch (_: Exception) {}
        schedule(c)
    }
}

class PrayerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val c = context.applicationContext
        val now = System.currentTimeMillis()
        // The alarm can land a little early or late; announce the prayer whose minute we are in.
        val hit = Prayer.todayTimes(c).lastOrNull { now >= it.second - 60_000L && now <= it.second + 20 * 60_000L }
        if (hit != null) Prayer.post(c, hit.first)
        Prayer.tick(c)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val c = context.applicationContext
        Notify.start(c)
        if (Prayer.enabled(c)) Prayer.tick(c)
    }
}
