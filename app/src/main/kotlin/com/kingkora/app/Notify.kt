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
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Local notifications, no server involved:
 * - match reminders a configurable number of minutes before kickoff
 * - a notification when new items are added to the panel's remote.json
 */
object Notify {
    const val CH_MATCH = "matches"
    const val CH_CONTENT = "content"

    fun prefs(c: Context) = c.getSharedPreferences("notif", 0)
    fun matchesOn(c: Context) = prefs(c).getBoolean("matches", true)
    fun contentOn(c: Context) = prefs(c).getBoolean("content", true)
    fun lead(c: Context) = prefs(c).getInt("lead", 15).let { if (it in listOf(5, 15, 30, 60)) it else 15 }
    fun leadChoices() = listOf(5, 15, 30, 60)

    fun setMatches(c: Context, on: Boolean) = prefs(c).edit().putBoolean("matches", on).apply()
    fun setContent(c: Context, on: Boolean) = prefs(c).edit().putBoolean("content", on).apply()
    fun setLead(c: Context, m: Int) = prefs(c).edit().putInt("lead", m).apply()

    fun granted(c: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun ensureChannels(c: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = c.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CH_MATCH, "تنبيه المباريات", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "تنبيه قبل بداية المباراة"
        })
        nm.createNotificationChannel(NotificationChannel(CH_CONTENT, "محتوى جديد", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "إشعار عند إضافة فيلم أو مسلسل أو قناة جديدة"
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
            .setPriority(if (channel == CH_MATCH) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(tapIntent(c))
            .build()
        try { NotificationManagerCompat.from(c).notify(id, n) } catch (_: SecurityException) {}
    }

    /** One sample of each type, used from the settings screen and by the UI test. */
    fun test(c: Context) {
        post(c, 9001, CH_MATCH, "مباراة بعد 15 دقيقة", "الأهلي × الزمالك - الدوري المصري - 8:00 م")
        post(c, 9002, CH_CONTENT, "محتوى جديد على كينج كورة", "تمت إضافة: مسلسل جديد و2 قنوات")
    }

    /** One local notification per future panel notice. WorkManager keeps them across reboots. */
    fun scheduleNotices(c: Context, notices: List<RemoteNotice>) {
        if (notices.isEmpty()) return
        val now = System.currentTimeMillis()
        try {
            val wm = WorkManager.getInstance(c)
            for (nt in notices) {
                if (nt.at <= now) continue
                if (nt.at - now > 30L * 86400_000L) continue
                val req = OneTimeWorkRequestBuilder<NoticeWorker>()
                    .setInitialDelay(nt.at - now, TimeUnit.MILLISECONDS)
                    .setInputData(workDataOf("id" to nt.id, "body" to nt.body))
                    .build()
                wm.enqueueUniqueWork("notice_" + nt.id, ExistingWorkPolicy.REPLACE, req)
            }
        } catch (_: Exception) {}
    }

    /** Schedules the local checks. Safe to call on every app start. */
    fun start(c: Context) {
        ensureChannels(c)
        val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        val matches = PeriodicWorkRequestBuilder<MatchWorker>(15, TimeUnit.MINUTES).setConstraints(net).build()
        val content = PeriodicWorkRequestBuilder<ContentWorker>(3, TimeUnit.HOURS).setConstraints(net).build()
        try {
            WorkManager.getInstance(c).enqueueUniquePeriodicWork("kk_matches", ExistingPeriodicWorkPolicy.UPDATE, matches)
            WorkManager.getInstance(c).enqueueUniquePeriodicWork("kk_content", ExistingPeriodicWorkPolicy.UPDATE, content)
        } catch (_: Exception) {}
    }
}

/** Reads the cached schedule (refreshing it when stale) and posts reminders for matches starting soon. */
class MatchWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val c = applicationContext
        if (!Notify.matchesOn(c) || !Notify.granted(c)) return Result.success()
        val kk = c.getSharedPreferences("kk", 0)
        val stale = System.currentTimeMillis() - kk.getLong("matches_at", 0L) > 2 * 3600_000L
        var list = Repo.cachedMatches()
        if (stale || list == null) {
            try { Repo.loadMatches()?.let { Repo.saveMatches(it); kk.edit().putLong("matches_at", System.currentTimeMillis()).apply(); list = it } } catch (_: Exception) {}
        }
        val ms = list ?: return Result.success()
        val now = System.currentTimeMillis()
        val lead = Notify.lead(c) * 60_000L
        val p = Notify.prefs(c)
        val sent = HashSet(p.getStringSet("sent", emptySet()) ?: emptySet())
        var posted = 0
        for (m in ms) {
            if (posted >= 4) break
            if (m.state != "pre") continue
            val left = m.time - now
            if (left <= 0 || left > lead) continue
            if (sent.contains(m.id)) continue
            sent.add(m.id)
            posted++
            Notify.post(c, m.id.hashCode(), Notify.CH_MATCH, "مباراة بعد " + (left / 60_000L).coerceAtLeast(1) + " دقيقة",
                m.home + " × " + m.away + " - " + m.league + " - " + Repo.timeLabel(m.time) + if (m.tv.isNotEmpty()) " - " + m.tv else "")
        }
        val cutoff = now - 86400_000L
        p.edit().putStringSet("sent", sent.filter { s -> ms.any { it.id == s && it.time > cutoff } }.toSet()).apply()
        return Result.success()
    }
}

/** Posts one panel-written notice when its time comes, even if the app is closed. */
class NoticeWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val c = applicationContext
        if (!Notify.granted(c)) return Result.success()
        val body = inputData.getString("body") ?: return Result.success()
        val id = inputData.getString("id") ?: ""
        Notify.post(c, ("n" + id).hashCode(), Notify.CH_CONTENT, "كينج كورة", body)
        return Result.success()
    }
}

/** Compares the panel's remote.json with what this device already saw and reports additions. */
class ContentWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val c = applicationContext
        if (!Notify.contentOn(c)) return Result.success()
        val r = try { Remote.fetch() } catch (_: Exception) { return Result.retry() }
        try { Notify.scheduleNotices(c, r.notices) } catch (_: Exception) {}
        fun lines(s: String) = s.replace("\r", "").split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        val keys = LinkedHashSet<String>()
        for (l in lines(r.items)) { val a = l.split("|"); if (a.size >= 4 && a[0].trim().isNotEmpty()) keys.add("i:" + a[0].trim()) }
        for (l in lines(r.channels)) l.split("|").getOrNull(0)?.trim()?.takeIf { it.isNotEmpty() }?.let { keys.add("c:" + it) }
        for (l in lines(r.videos)) l.split("|").getOrNull(0)?.trim()?.takeIf { it.isNotEmpty() }?.let { keys.add("v:" + it) }
        if (keys.isEmpty()) return Result.success()
        val p = Notify.prefs(c)
        val old = p.getStringSet("keys", null)
        if (old == null) { p.edit().putStringSet("keys", keys).apply(); return Result.success() }
        val fresh = keys.filter { !old.contains(it) }
        if (fresh.isNotEmpty()) {
            val names = fresh.map { it.substring(2) }
            val body = if (names.size == 1) "تمت إضافة: " + names[0] else "تمت إضافة " + names.size + " عناصر جديدة: " + names.take(3).joinToString("، ")
            Notify.post(c, 8000 + (System.currentTimeMillis() / 1000 % 900).toInt(), Notify.CH_CONTENT, "محتوى جديد على كينج كورة", body)
        }
        p.edit().putStringSet("keys", keys).apply()
        return Result.success()
    }
}
