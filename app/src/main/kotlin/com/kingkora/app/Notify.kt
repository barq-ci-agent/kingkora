package com.kingkora.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Local notifications, no server involved:
 * - the adhan for the next prayer (off until the user turns it on)
 * - a reminder before a King Kora match kicks off
 */
object Notify {
    const val CH_PRAYER = "prayer"
    const val CH_MATCH = "matches"

    fun prefs(c: Context) = c.getSharedPreferences("notif", 0)
    fun matchesOn(c: Context) = prefs(c).getBoolean("matches", true)
    fun lead(c: Context) = prefs(c).getInt("lead", 30).let { if (it in listOf(15, 30, 60, 120)) it else 30 }
    fun setMatches(c: Context, on: Boolean) = prefs(c).edit().putBoolean("matches", on).apply()
    fun setLead(c: Context, m: Int) = prefs(c).edit().putInt("lead", m).apply()

    fun granted(c: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun ensureChannels(c: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = c.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CH_PRAYER, "الأذان", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "تنبيه بوقت كل صلاة"
        })
        nm.createNotificationChannel(NotificationChannel(CH_MATCH, "تنبيه المباريات", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "تنبيه قبل بداية مباراة في الدوري المصري"
        })
    }

    private fun tapIntent(c: Context): PendingIntent {
        val i = Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val f = if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
        return PendingIntent.getActivity(c, 1, i, PendingIntent.FLAG_UPDATE_CURRENT or f)
    }

    fun post(c: Context, id: Int, channel: String, title: String, body: String) {
        if (!granted(c)) return
        ensureChannels(c)
        val n = NotificationCompat.Builder(c, channel)
            .setSmallIcon(R.drawable.ic_stat_k)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setPriority(if (channel == CH_PRAYER) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(tapIntent(c))
            .build()
        try { NotificationManagerCompat.from(c).notify(id, n) } catch (_: SecurityException) {}
    }

    /** One sample of each kind, used from the settings screen. */
    fun test(c: Context) {
        post(c, 9001, CH_PRAYER, "حان وقت صلاة العصر", Prayer.line())
        post(c, 9002, CH_MATCH, "مباراة بعد 30 دقيقة", "الأهلي × الزمالك - الدوري المصري")
    }

    fun start(c: Context) {
        ensureChannels(c)
        val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        val matches = PeriodicWorkRequestBuilder<MatchWorker>(15, TimeUnit.MINUTES).setConstraints(net).build()
        val guard = PeriodicWorkRequestBuilder<PrayerWorker>(6, TimeUnit.HOURS).build()
        try {
            WorkManager.getInstance(c).enqueueUniquePeriodicWork("kk_matches", ExistingPeriodicWorkPolicy.UPDATE, matches)
            WorkManager.getInstance(c).enqueueUniquePeriodicWork("kk_prayer", ExistingPeriodicWorkPolicy.UPDATE, guard)
        } catch (_: Exception) {}
    }
}

/** Posts a reminder before each match, using the cached league feed. */
class MatchWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val c = applicationContext
        if (!Notify.matchesOn(c) || !Notify.granted(c)) return Result.success()
        val kk = c.getSharedPreferences("kk", 0)
        val stale = System.currentTimeMillis() - kk.getLong("ball_at", 0L) > 6 * 3600_000L
        var ball = BallRepo.best(c)
        if (stale) {
            try { BallRepo.load(c)?.let { ball = it; kk.edit().putLong("ball_at", System.currentTimeMillis()).apply() } } catch (_: Exception) {}
        }
        val b = ball ?: return Result.success()
        val now = System.currentTimeMillis()
        val lead = Notify.lead(c) * 60_000L
        val p = Notify.prefs(c)
        val sent = HashSet(p.getStringSet("sent", emptySet()) ?: emptySet())
        var posted = 0
        for (m in b.fixtures) {
            if (posted >= 3) break
            val left = m.ts - now
            if (left <= 0 || left > lead) continue
            if (sent.contains(m.id)) continue
            sent.add(m.id)
            posted++
            Notify.post(c, m.id.hashCode(), Notify.CH_MATCH, "مباراة بعد " + (left / 60_000L).coerceAtLeast(1) + " دقيقة",
                b.team(m.home).name + " × " + b.team(m.away).name + " - " + b.league + " - " + timeLabel(m.ts))
        }
        val cutoff = now - 86400_000L
        p.edit().putStringSet("sent", sent.filter { s -> b.fixtures.any { it.id == s && it.ts > cutoff } }.toSet()).apply()
        return Result.success()
    }
}

/** Safety net for the adhan alarm: refreshes the month and re-arms the next prayer. */
class PrayerWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val c = applicationContext
        if (!Prayer.enabled(c)) return Result.success()
        Prayer.tick(c)
        return Result.success()
    }
}
