package com.kingkora.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import org.json.JSONObject
import java.io.File

val BG = Color(0xFF0B0F17)
val CARD = Color(0xFF141B29)
var ACC by mutableStateOf(Color(0xFF22C55E))
val MUTED = Color(0xFF94A3B8)
val BADGE = listOf(0xFF16A34A, 0xFF2563EB, 0xFFD97706, 0xFF9333EA, 0xFFDC2626, 0xFF0891B2, 0xFFDB2777, 0xFF4D7C0F)

sealed class Screen {
    data class Watch(val channel: Channel) : Screen()
    data class Play(val title: String, val kind: String, val value: String) : Screen()
    data class Browser(val title: String, val url: String) : Screen()
}

object Net {
    var online by mutableStateOf(true)
    fun init(c: Context) {
        val h = android.os.Handler(android.os.Looper.getMainLooper())
        try {
            val cm = c.getSystemService(android.net.ConnectivityManager::class.java)
            online = cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            cm.registerDefaultNetworkCallback(object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(n: android.net.Network) { h.post { online = true } }
                override fun onLost(n: android.net.Network) { h.post { online = false } }
            })
        } catch (e: Exception) {}
    }
}

fun installCrashGuard(c: Context) {
    val prev = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { t, e ->
        try {
            val sp = c.getSharedPreferences("kk", 0)
            val last = sp.getLong("crashAt", 0L)
            sp.edit().putLong("crashAt", System.currentTimeMillis()).putString("crash", android.util.Log.getStackTraceString(e).take(4000)).commit()
            if (System.currentTimeMillis() - last > 20000) {
                val pi = android.app.PendingIntent.getActivity(c, 7, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    android.app.PendingIntent.FLAG_ONE_SHOT or android.app.PendingIntent.FLAG_IMMUTABLE)
                (c.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager).set(android.app.AlarmManager.RTC, System.currentTimeMillis() + 800, pi)
            }
        } catch (_: Throwable) {}
        prev?.uncaughtException(t, e)
    }
}

val ScreenSaver: androidx.compose.runtime.saveable.Saver<Screen?, Any> = androidx.compose.runtime.saveable.Saver(
    save = { s -> when (s) {
        is Screen.Watch -> arrayListOf("w", s.channel.name, s.channel.cat, s.channel.logo, s.channel.url, s.channel.desc)
        is Screen.Play -> arrayListOf("p", s.title, s.kind, s.value)
        is Screen.Browser -> arrayListOf("b", s.title, s.url)
        null -> arrayListOf("n") } },
    restore = { v -> @Suppress("UNCHECKED_CAST") val l = v as List<String>
        when (l[0]) {
            "w" -> Screen.Watch(Channel(l[1], l[2], l[3], l[4], l[5]))
            "p" -> Screen.Play(l[1], l[2], l[3])
            "b" -> Screen.Browser(l[1], l[2])
            else -> null } })

object TvMode {
    var on by mutableStateOf(false)
    fun detect(c: Context): Boolean = try {
        BuildConfig.TV || c.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
            (c.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION
    } catch (e: Exception) { BuildConfig.TV }
}

/** Clickable that also shows a visible focus ring, so the app is usable with a TV remote / D-pad. */
fun Modifier.kclick(onClick: () -> Unit): Modifier = this.composed {
    var f by remember { mutableStateOf(false) }
    Modifier
        .onFocusChanged { f = it.isFocused }
        .then(
            if (f) Modifier.border(2.dp, ACC, RoundedCornerShape(14.dp)).background(ACC.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
            else Modifier
        )
        .clickable(onClick = onClick)
}

object Ads {
    var enabled by mutableStateOf(false)
    var act: MainActivity? = null
    fun onPlayerOpened() { }
}

@Composable
fun AdSlot(placement: String) {
    val a = Ads.act
    if (Ads.enabled && AdsManager.ready && a != null) {
        AndroidView(modifier = Modifier.fillMaxWidth(), factory = { c ->
            val v = AdsManager.bannerView(a) ?: View(c)
            (v.parent as? ViewGroup)?.removeView(v)
            v
        })
    }
}

class MainActivity : ComponentActivity() {
    var fsView by mutableStateOf<View?>(null)
    var fsCb: WebChromeClient.CustomViewCallback? = null
    var update by mutableStateOf<Pair<Int, String>?>(null)
    var updateMsg by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Repo.init(this)
        Net.init(applicationContext)
        installCrashGuard(applicationContext)
        if (!Integrity.ok(this)) {
            setContent { Box(Modifier.fillMaxSize().background(BG), contentAlignment = Alignment.Center) {
                Text("هذه النسخة غير أصلية. حمّل التطبيق الرسمي من الموقع.", color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.padding(24.dp))
            } }
            return
        }
        Ads.act = this
        TvMode.on = TvMode.detect(this)
        if (TvMode.on) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            hideSystemBars()
        }
        window.statusBarColor = 0xFF0B0F17.toInt()
        window.navigationBarColor = 0xFF141B29.toInt()
        checkUpdate(false)
        setContent {
            val ld = LocalDensity.current
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalDensity provides if (TvMode.on) Density(ld.density * 1.25f, ld.fontScale) else ld
            ) {
                MaterialTheme(colorScheme = darkColorScheme(primary = ACC, background = BG, surface = CARD)) {
                    Box(Modifier.fillMaxSize().background(BG)) {
                        AppRoot(this@MainActivity)
                        fsView?.let { v ->
                            BackHandler { hideFs() }
                            AndroidView(factory = { (v.parent as? ViewGroup)?.removeView(v); v }, modifier = Modifier.fillMaxSize().background(Color.Black))
                        }
                        dlProgress?.let { pr ->
                            AlertDialog(
                                onDismissRequest = {},
                                title = { Text("تحديث كينج كورة") },
                                text = { Column {
                                    Text(dlMsg)
                                    Spacer(Modifier.height(12.dp))
                                    LinearProgressIndicator(progress = { pr }, modifier = Modifier.fillMaxWidth(), color = ACC)
                                    Text("${(pr * 100).toInt()}%", modifier = Modifier.padding(top = 6.dp))
                                } },
                                confirmButton = { TextButton(onClick = { dlCancel = true }) { Text("إلغاء") } }
                            )
                        }
                        update?.let { u ->
                            AlertDialog(
                                onDismissRequest = { update = null },
                                title = { Text("تحديث جديد") },
                                text = { Text(if (dlMsg.startsWith("تعذر")) dlMsg else "يتوفر إصدار جديد من كينج كورة. سيتم تحميله وتثبيته داخل التطبيق.") },
                                confirmButton = { TextButton(onClick = { download(u.second); update = null }) { Text("تحميل وتثبيت") } },
                                dismissButton = { TextButton(onClick = { update = null }) { Text("لاحقًا") } }
                            )
                        }
                    }
                }
            }
        }
    }

    fun showFs(v: View, cb: WebChromeClient.CustomViewCallback) {
        fsView = v; fsCb = cb
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
    }

    var landscape = false
    fun hideSystemBars() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    }
    fun toggleRotate() {
        if (TvMode.on) { hideSystemBars(); return }
        landscape = !landscape
        requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }
    fun setFull(on: Boolean) {
        requestedOrientation = if (on || TvMode.on) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        landscape = on
        if (on || TvMode.on) hideSystemBars()
        else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
        }
    }

    fun hideFs() {
        fsView = null; fsCb?.onCustomViewHidden(); fsCb = null
        requestedOrientation = if (TvMode.on) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        if (TvMode.on) hideSystemBars() else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
        }
    }

    /** Opens the official YouTube app on TV (fallback: the site). */
    fun openYouTube(kind: String, value: String) {
        val vid = if (kind == "live") "" else value
        val web = if (kind == "live") "https://www.youtube.com/channel/$value/live" else "https://www.youtube.com/watch?v=$value"
        if (TvMode.on && vid.isNotEmpty()) {
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube:$vid"))); return } catch (e: Exception) {}
        }
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(web))) } catch (e: Exception) {}
    }

    fun checkUpdate(manual: Boolean) {
        Repo.pool.execute {
            try {
                val j = JSONObject(http("$VERSION_URL?t=${System.currentTimeMillis()}", "KingKora/2.1"))
                val code = j.getInt("versionCode")
                runOnUiThread {
                    if (code > BuildConfig.VERSION_CODE) { if (dlProgress == null) { update = Pair(code, if (BuildConfig.TV) j.optString("tvUrl", TV_APK_URL) else j.optString("url", APK_URL)); updateMsg = "" } }
                    else if (manual) updateMsg = "أنت على آخر إصدار (${BuildConfig.VERSION_NAME})"
                }
            } catch (e: Exception) { if (manual) runOnUiThread { updateMsg = "تعذر التحقق من التحديث. تأكد من الإنترنت" } }
        }
    }

    var dlProgress by mutableStateOf<Float?>(null)
    var dlMsg by mutableStateOf("")
    var pendingApk: File? = null
    @Volatile var dlCancel = false

    /** In-app update: resumable download (Range) with progress, retries on network drops, then the package installer. */
    fun download(url: String) {
        if (dlProgress != null) return
        dlCancel = false; dlProgress = 0f; dlMsg = "جاري تحميل التحديث…"
        val dir = getExternalFilesDir(null) ?: filesDir
        val part = File(dir, "kingkora-update.part"); val f = File(dir, "kingkora-update.apk")
        Repo.pool.execute {
            var ok = false; var attempt = 0
            while (!ok && !dlCancel && attempt < 8) {
                attempt++
                try {
                    var have = if (part.exists()) part.length() else 0L
                    val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                    c.connectTimeout = 15000; c.readTimeout = 20000
                    c.setRequestProperty("User-Agent", "KingKora/2.1")
                    if (have > 0) c.setRequestProperty("Range", "bytes=$have-")
                    val code = c.responseCode
                    if (code == 416 && have > 500_000) { c.disconnect(); ok = true; break }
                    if (code == 200) { have = 0; part.delete() } else if (code != 206) throw java.io.IOException("HTTP $code")
                    val len = c.contentLengthLong
                    val total = if (len > 0) have + len else -1L
                    var done = have
                    runOnUiThread { dlMsg = "جاري تحميل التحديث…" }
                    c.inputStream.use { ins -> java.io.FileOutputStream(part, have > 0).use { out ->
                        val buf = ByteArray(32 * 1024); var lastUi = 0L
                        while (!dlCancel) {
                            val n = ins.read(buf); if (n < 0) break
                            out.write(buf, 0, n); done += n
                            val now = System.currentTimeMillis()
                            if (total > 0 && now - lastUi > 150) { lastUi = now; val pr = done.toFloat() / total; runOnUiThread { dlProgress = pr } }
                        }
                    } }
                    c.disconnect()
                    if (dlCancel) break
                    if (total > 0 && part.length() != total) throw java.io.IOException("short")
                    ok = true
                } catch (e: Exception) {
                    if (!dlCancel) { runOnUiThread { dlMsg = "انقطع الاتصال. سيُستكمل التحميل تلقائيًا…" }; try { Thread.sleep(3000) } catch (_: InterruptedException) {} }
                }
            }
            if (dlCancel) { runOnUiThread { dlProgress = null; dlMsg = ""; update = Pair(0, url) }; return@execute }
            if (!ok || part.length() < 500_000) {
                runOnUiThread { dlProgress = null; dlMsg = "تعذر تحميل التحديث. تأكد من الإنترنت وحاول مرة أخرى، سيُستكمل التحميل من حيث توقف"; update = Pair(0, url) }
                return@execute
            }
            f.delete(); part.renameTo(f)
            val info = try { packageManager.getPackageArchiveInfo(f.path, 0) } catch (e: Exception) { null }
            if (info == null || info.packageName != packageName) {
                f.delete()
                runOnUiThread { dlProgress = null; dlMsg = "تعذر التحقق من ملف التحديث. حاول مرة أخرى"; update = Pair(0, url) }
                return@execute
            }
            runOnUiThread { dlProgress = null; installApk(f) }
        }
    }

    fun installApk(f: File) {
        if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
            pendingApk = f
            dlMsg = "اسمح للتطبيق بتثبيت التحديثات ثم ارجع إلى التطبيق"
            try { startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))) } catch (e: Exception) {}
            return
        }
        pendingApk = null
        val uri = FileProvider.getUriForFile(this, "$packageName.files", f)
        startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }

    override fun onResume() {
        super.onResume()
        val f = pendingApk
        if (f != null && (Build.VERSION.SDK_INT < 26 || packageManager.canRequestPackageInstalls())) installApk(f)
    }

    fun share(text: String) {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, "كينج كورة").putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(i, "مشاركة عبر"))
    }
}

@Composable
fun AppRoot(act: MainActivity) {
    var base by remember { mutableStateOf(Repo.cached() ?: Repo.bundled()) }
    var remote by remember { mutableStateOf(Remote.cached()) }
    var matches by remember { mutableStateOf(Repo.cachedMatches()) }
    var loading by remember { mutableStateOf(true) }
    var refreshErr by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf("home") }
    var screen by rememberSaveable(stateSaver = ScreenSaver) { mutableStateOf<Screen?>(null) }
    var reload by remember { mutableStateOf(0) }
    var firstNet by remember { mutableStateOf(true) }
    LaunchedEffect(reload, Net.online) {
        if (!Net.online) { refreshErr = true; loading = false; return@LaunchedEffect }
        if (!firstNet) AdsManager.onNetBack(act)
        firstNet = false
        var n = 0
        while (true) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                try { val d = Repo.loadConfig(); if (d != base) base = d } catch (e: Exception) {}
                try { val r = Remote.fetch(); if (r != remote) remote = r } catch (e: Exception) {}
                val m = try { Repo.loadMatches() } catch (e: Exception) { null }
                if (m != null) { Repo.saveMatches(m); matches = m; refreshErr = false } else refreshErr = true
            }
            loading = false
            if (n % 10 == 0 && act.update == null && act.dlProgress == null) act.checkUpdate(false)
            n++
            kotlinx.coroutines.delay(60_000)
        }
    }
    val failed = matches == null && !loading
    ACC = try { Color(android.graphics.Color.parseColor(remote.accent)) } catch (e: Exception) { Color(0xFF22C55E) }
    Ads.enabled = remote.adsEnabled
    if (remote.adsEnabled) AdsManager.start(act)
    val d = base.withRemote(remote)
    BackHandler(enabled = screen != null) { screen = null }
    BackHandler(enabled = screen == null && tab != "home") { tab = "home" }
    val s = screen
    if (s != null) {
        when (s) {
            is Screen.Watch -> WatchScreen(act, d, s.channel, { screen = null })
            is Screen.Play -> PlayScreen(act, s.title, s.kind, s.value, emptyList(), { screen = null })
            is Screen.Browser -> BrowserScreen(s.title, s.url) { screen = null }
        }
        return
    }
    val all = mapOf("home" to ("الرئيسية" to Icons.Filled.Home), "matches" to ("المباريات" to Icons.Filled.DateRange), "channels" to ("القنوات" to Icons.Filled.List),
        "videos" to ("الفيديو" to Icons.Filled.PlayArrow), "more" to ("المزيد" to Icons.Filled.Menu))
    val ids = remote.tabs.filter { all.containsKey(it) }.ifEmpty { listOf("home", "more") }
    val cur = if (ids.contains(tab)) tab else ids.first()
    Scaffold(
        containerColor = BG,
        bottomBar = {
            Column {
                AdSlot("bottom_banner")
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp)
                    .shadow(18.dp, RoundedCornerShape(32.dp), ambientColor = ACC, spotColor = Color.Black)
                    .clip(RoundedCornerShape(32.dp)).background(Color(0xF2141B29))
                    .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(32.dp)).padding(6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    ids.forEach { id ->
                        val (l, ic) = all[id]!!
                        val on = cur == id
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(26.dp))
                            .background(if (on) ACC.copy(alpha = 0.18f) else Color.Transparent)
                            .kclick { if (tab != id) { tab = id; AdsManager.onTabSwitch(act, remote.interstitialEvery) } }
                            .padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(ic, contentDescription = l, tint = if (on) ACC else MUTED, modifier = Modifier.size(if (on) 28.dp else 25.dp))
                            Text(l, color = if (on) ACC else MUTED, fontSize = 11.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
            }
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
        if (!Net.online || refreshErr) Text(if (!Net.online) "أنت غير متصل بالإنترنت. يتم عرض آخر بيانات محفوظة" else "تعذر تحديث البيانات. نعيد المحاولة تلقائيًا",
            color = Color.White, fontSize = 12.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().background(Color(0xFFB45309)).padding(vertical = 6.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val openChannel: (Channel) -> Unit = { c ->
                AdsManager.beforePlay(act, remote) { if (Repo.serversFor(d, c).isNotEmpty()) screen = Screen.Watch(c) else screen = Screen.Browser(c.name, c.url) }
            }
            val openVideo: (Video) -> Unit = { v -> AdsManager.beforePlay(act, remote) { screen = Screen.Play(v.title, "yt", v.id) } }
            when (cur) {
                "home" -> HomeScreen(d, remote, matches, openChannel, openVideo, { tab = "matches" }, { tab = "channels" }, { tab = "videos" }, { screen = Screen.Browser("كينج كورة", it) })
                "matches" -> MatchesScreen(matches, failed) { reload++ }
                "channels" -> ChannelsScreen(d, openChannel)
                "videos" -> VideosScreen(d, openVideo)
                else -> MoreScreen(act, remote)
            }
        }
        }
    }
}

@Composable
fun Header(title: String) {
    Row(Modifier.fillMaxWidth().background(CARD).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("\u265B", color = Color(0xFFFACC15), fontSize = 22.sp)
        Spacer(Modifier.width(8.dp))
        Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
fun SectionTitle(t: String, more: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(t, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (more != null) Text("الكل \u2190", color = ACC, fontSize = 13.sp, modifier = Modifier.kclick { more() })
    }
}

@Composable
fun Logo(url: String, name: String, size: Int = 44) {
    val h = name.fold(0) { a, c -> (a * 31 + c.code) % 997 }
    val letters = name.filter { it.isLetterOrDigit() }.take(2).uppercase().ifEmpty { "TV" }
    Box(Modifier.size(size.dp).clip(CircleShape).background(if (url.isEmpty()) Color(BADGE[h % BADGE.size]) else Color.White), contentAlignment = Alignment.Center) {
        if (url.isEmpty()) Text(letters, color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size / 3).sp)
        else AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(4.dp))
    }
}

@Composable
fun MatchCard(m: Match) {
    val live = m.state == "in"; val fin = m.state == "post"
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp).clip(RoundedCornerShape(16.dp)).background(CARD)
        .then(if (live) Modifier.background(Color(0xFF1A2A22)) else Modifier).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Logo(m.hl, m.home, 40); Spacer(Modifier.height(4.dp))
                Text(m.home, color = Color.White, fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Column(Modifier.weight(0.9f), horizontalAlignment = Alignment.CenterHorizontally) {
                if (live || fin) {
                    Text("${m.hs} - ${m.aws}", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                    Text(if (live) "مباشر ${m.clock}" else "انتهت", color = if (live) Color(0xFFEF4444) else MUTED, fontSize = 12.sp)
                } else {
                    Text(Repo.timeLabel(m.time), color = ACC, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    Text("بتوقيت القاهرة", color = MUTED, fontSize = 11.sp)
                }
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Logo(m.al, m.away, 40); Spacer(Modifier.height(4.dp))
                Text(m.away, color = Color.White, fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(if (m.tv.isNotEmpty()) m.tv else "القناة غير معلنة", color = if (m.tv.isNotEmpty()) ACC else MUTED, fontSize = 12.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}

@Composable
fun HomeScreen(d: AppData, rm: Remote, matches: List<Match>?, openCh: (Channel) -> Unit, openVid: (Video) -> Unit, goM: () -> Unit, goC: () -> Unit, goV: () -> Unit, openUrl: (String) -> Unit) {
    val today = Repo.cairoKey(System.currentTimeMillis())
    val todays = matches?.filter { Repo.cairoKey(it.time) == today }
    Column(Modifier.fillMaxSize()) {
        Header(d.siteName)
        LazyColumn(Modifier.weight(1f)) {
            if (rm.notice.isNotEmpty()) item { Text(rm.notice, color = Color.White, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().padding(12.dp, 8.dp, 12.dp, 0.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF1A2A22)).padding(12.dp)) }
            if (rm.bannerText.isNotEmpty()) item { Text(rm.bannerText, color = BG, fontWeight = FontWeight.Bold, fontSize = 14.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(12.dp, 8.dp, 12.dp, 0.dp).clip(RoundedCornerShape(12.dp)).background(ACC).kclick { if (rm.bannerUrl.isNotEmpty()) openUrl(rm.bannerUrl) }.padding(14.dp)) }
            item { SectionTitle(rm.t("home_matches", "مباريات اليوم"), goM) }
            if (todays == null) item { Text("جاري التحميل…", color = MUTED, modifier = Modifier.padding(16.dp)) }
            else if (todays.isEmpty()) item { Text("لا توجد مباريات اليوم", color = MUTED, modifier = Modifier.padding(16.dp)) }
            else items(todays.take(6)) { MatchCard(it) }
            item { SectionTitle(rm.t("home_channels", "القنوات"), goC) }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
                    items(d.channels.take(12)) { c ->
                        Column(Modifier.width(88.dp).kclick { openCh(c) }.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Logo(Repo.logoFor(d, c), c.name, 52)
                            Text(c.name, color = Color.White, fontSize = 11.sp, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            item { SectionTitle(rm.t("home_videos", "أحدث الفيديوهات"), goV) }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
                    items(d.videos.take(10)) { v -> VideoCard(v, Modifier.width(210.dp).padding(end = 8.dp)) { openVid(v) } }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

@Composable
fun VideoCard(v: Video, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(CARD).kclick { onClick() }) {
        Box {
            AsyncImage(model = "https://img.youtube.com/vi/${v.id}/mqdefault.jpg", contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f))
            Text("\u25B6", color = Color.White, fontSize = 28.sp, modifier = Modifier.align(Alignment.Center))
        }
        Text(v.title, color = Color.White, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(8.dp, 6.dp, 8.dp, 0.dp))
        Text(v.source, color = MUTED, fontSize = 11.sp, modifier = Modifier.padding(8.dp, 0.dp, 8.dp, 8.dp))
    }
}

@Composable
fun MatchesScreen(matches: List<Match>?, failed: Boolean, retry: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Header("المباريات")
        if (matches == null && !failed) { Text("جاري التحميل…", color = MUTED, modifier = Modifier.padding(16.dp)); return }
        if (matches == null) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("لا يوجد اتصال أو تعذر تحميل المباريات", color = Color.White)
                Button(onClick = retry, modifier = Modifier.padding(12.dp)) { Text("إعادة المحاولة") }
            }
            return
        }
        val days = matches!!.map { Repo.cairoKey(it.time) }.distinct()
        var sel by remember { mutableStateOf(0) }
        if (sel >= days.size) sel = 0
        LazyRow(contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)) {
            items(days.size) { i ->
                Text(Repo.dayLabel(days[i]), color = if (i == sel) BG else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp).clip(RoundedCornerShape(20.dp)).background(if (i == sel) ACC else CARD)
                        .kclick { sel = i }.padding(horizontal = 14.dp, vertical = 8.dp))
            }
        }
        val list = matches!!.filter { Repo.cairoKey(it.time) == days[sel] }.groupBy { it.league }
        LazyColumn(Modifier.weight(1f)) {
            list.forEach { (lg, ms) ->
                item { Text(lg, color = ACC, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(16.dp, 10.dp, 16.dp, 2.dp)) }
                items(ms) { MatchCard(it) }
            }
        }
    }
}

@Composable
fun ChannelTile(d: AppData, c: Channel, open: (Channel) -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CARD).kclick { open(c) }.padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Logo(Repo.logoFor(d, c), c.name, if (TvMode.on) 74 else 60)
        Spacer(Modifier.height(8.dp))
        Text(c.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
        Text(if (c.cat.isEmpty()) "قناة" else c.cat, color = MUTED, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun ChannelsScreen(d: AppData, open: (Channel) -> Unit) {
    val groups = d.channels.groupBy { it.cat }
    Column(Modifier.fillMaxSize()) {
        Header("القنوات")
        LazyVerticalGrid(GridCells.Adaptive(if (TvMode.on) 190.dp else 145.dp), Modifier.weight(1f),
            contentPadding = PaddingValues(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            groups.forEach { (cat, chs) ->
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(cat, color = ACC, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(6.dp, 10.dp))
                }
                gridItems(chs) { c -> ChannelTile(d, c, open) }
            }
        }
    }
}

@Composable
fun VideosScreen(d: AppData, open: (Video) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Header("الفيديو والملخصات")
        LazyVerticalGrid(GridCells.Adaptive(if (TvMode.on) 280.dp else 180.dp), Modifier.weight(1f), contentPadding = PaddingValues(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            gridItems(d.videos) { v -> VideoCard(v, Modifier.fillMaxWidth()) { open(v) } }
        }
    }
}

@Composable
fun MoreScreen(act: MainActivity, rm: Remote) {
    Column(Modifier.fillMaxSize()) {
        Header("المزيد")
        @Composable fun Row1(t: String, sub: String, f: () -> Unit) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp).clip(RoundedCornerShape(14.dp)).background(CARD).kclick { f() }.padding(16.dp)) {
                Text(t, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                if (sub.isNotEmpty()) Text(sub, color = MUTED, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row1("مشاركة التطبيق", "شارك كينج كورة مع أصدقائك على واتساب وتليجرام وغيرها") {
            act.share("كينج كورة: جدول المباريات والقنوات الرسمية والملخصات في مكان واحد\n$SITE_URL\nحمّل التطبيق: $APK_URL")
        }
        Row1("التحقق من التحديث", if (act.updateMsg.isNotEmpty()) act.updateMsg else "الإصدار الحالي ${BuildConfig.VERSION_NAME}") { act.checkUpdate(true) }
        Row1("عن التطبيق", rm.t("about", "كينج كورة. مصادر رسمية فقط.")) {}
    }
}

@Composable
fun TopBar(title: String, back: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(CARD).padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("\u2192", color = Color.White, fontSize = 24.sp, modifier = Modifier.kclick { back() }.padding(horizontal = 12.dp))
        Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

const val ORIGIN = "https://kingkora-tv.blogspot.com"

fun embedUrl(kind: String, v: String, host: String = "www.youtube.com"): String {
    val p = "autoplay=1&playsinline=1&rel=0&enablejsapi=1&origin=$ORIGIN&widget_referrer=$ORIGIN"
    return when (kind) {
        "live" -> "https://$host/embed/live_stream?channel=$v&$p"
        "list" -> "https://$host/embed/videoseries?list=$v&$p"
        "iframe" -> if (v.contains("youtube.com/embed") && !v.contains("enablejsapi")) v + (if (v.contains("?")) "&" else "?") + p else v
        else -> "https://$host/embed/$v?$p"
    }
}

fun ytErrorText(c: Int): String = when (c) {
    2 -> "رابط الفيديو غير صالح"
    5 -> "تعذر تشغيل الفيديو على هذا الجهاز"
    100 -> "الفيديو غير متاح أو تم حذفه"
    101, 150 -> "صاحب الفيديو لا يسمح بتشغيله داخل التطبيقات"
    152, 153 -> "تعذر التشغيل داخل التطبيق بسبب قيود المصدر، جرّب إعادة المحاولة"
    else -> "حدث خطأ أثناء التشغيل (رمز $c)"
}

class YtBridge(val onReady: () -> Unit, val onErr: (Int) -> Unit) {
    @android.webkit.JavascriptInterface fun ready() = onReady()
    @android.webkit.JavascriptInterface fun error(c: Int) = onErr(c)
}

/** YouTube IFrame Player API inside a WebView with a proper origin/referrer. Errors are shown with an in-app retry. */
@Composable
fun YtPlayer(act: MainActivity, kind: String, value: String) {
    if (value.isBlank()) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black), contentAlignment = Alignment.Center) {
            Text("هذا البث غير متاح حاليًا", color = Color.White, fontSize = 14.sp)
        }
        return
    }
    var nonce by remember { mutableStateOf(0) }
    var err by remember { mutableStateOf<String?>(null) }
    var ready by remember { mutableStateOf(false) }
    val isYt = kind != "iframe" || value.contains("youtube.com") || value.contains("youtu.be")
    LaunchedEffect(nonce) {
        ready = false
        if (isYt) { kotlinx.coroutines.delay(15000); if (!ready && err == null) err = "تعذر تحميل المشغل. تأكد من الاتصال ثم أعد المحاولة" }
    }
    LaunchedEffect(Net.online) { if (Net.online && err != null) { err = null; nonce++ } }
    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black)) {
        key(nonce) {
            val host = if (nonce % 2 == 1) "www.youtube-nocookie.com" else "www.youtube.com"
            val src = embedUrl(kind, value, host)
            AndroidView(modifier = Modifier.fillMaxSize(), factory = { c ->
                WebView(c).apply {
                    setBackgroundColor(android.graphics.Color.BLACK)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    addJavascriptInterface(YtBridge({ ready = true; err = null }, { code -> err = ytErrorText(code) }), "KK")
                    webViewClient = object : WebViewClient() {
                        override fun onReceivedError(v: WebView, r: android.webkit.WebResourceRequest, e: android.webkit.WebResourceError) {
                            if (r.isForMainFrame) err = "لا يوجد اتصال بالإنترنت"
                        }
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onShowCustomView(view: View, cb: CustomViewCallback) { act.showFs(view, cb) }
                        override fun onHideCustomView() { act.hideFs() }
                    }
                    if (isYt) {
                        val html = "<html><head><meta name=viewport content='width=device-width,initial-scale=1'><style>html,body{margin:0;height:100%;background:#000}iframe{position:absolute;left:0;top:0;width:100%;height:100%;border:0}</style></head><body>" +
                            "<iframe id=p src='" + src.replace("'", "%27") + "' allow='autoplay; encrypted-media; fullscreen; picture-in-picture' allowfullscreen></iframe>" +
                            "<script>var t=document.createElement('script');t.src='https://www.youtube.com/iframe_api';document.head.appendChild(t);" +
                            "function onYouTubeIframeAPIReady(){new YT.Player('p',{events:{onReady:function(e){KK.ready()},onError:function(e){KK.error(e.data)}}});}</script></body></html>"
                        loadDataWithBaseURL(ORIGIN + "/", html, "text/html", "utf-8", null)
                    } else loadUrl(src, mapOf("Referer" to SITE_URL))
                }
            }, onRelease = { it.destroy() })
        }
        if (err != null) Column(Modifier.fillMaxSize().background(Color(0xEE000000)).padding(16.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(err!!, color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center)
            Text("إعادة المحاولة", color = BG, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(10.dp).clip(RoundedCornerShape(20.dp)).background(ACC).kclick { err = null; nonce++ }.padding(horizontal = 20.dp, vertical = 8.dp))
        }
    }
}

@Composable
fun PlayScreen(act: MainActivity, title: String, kind: String, value: String, more: List<Video>, back: () -> Unit) {
    LaunchedEffect(Unit) { Ads.onPlayerOpened() }
    Column(Modifier.fillMaxSize().background(BG)) {
        TopBar(title, back)
        var rt by remember { mutableStateOf(0) }
        key(rt) { YtPlayer(act, kind, value) }
        CtlBtn("\u21BB إعادة المحاولة", 14) { rt++ }
        Text(title, color = Color.White, fontSize = 15.sp, modifier = Modifier.padding(16.dp))
        Text("بث رسمي عبر يوتيوب داخل التطبيق", color = MUTED, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp))
        val ctx = androidx.compose.ui.platform.LocalContext.current
        Text("إذا لم يعمل الفيديو: افتح في يوتيوب", color = ACC, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(16.dp).kclick { act.openYouTube(kind, value) })
        AdSlot("player_banner")
    }
}

@Composable
fun WatchScreen(act: MainActivity, d: AppData, c: Channel, back: () -> Unit) {
    LaunchedEffect(Unit) { Ads.onPlayerOpened() }
    val servers = Repo.serversFor(d, c)
    var sel by remember { mutableStateOf(0) }
    var vid by remember { mutableStateOf<String?>(null) }
    var full by remember { mutableStateOf(false) }
    var retry by remember { mutableStateOf(0) }
    val s = servers[sel]
    val native = s.type == "hls" || s.type == "mp4"
    BackHandler(enabled = full) { full = false; act.setFull(false) }
    DisposableEffect(Unit) { onDispose { act.setFull(false) } }
    if (full && native) {
        NativePlayer(act, s.value, true, { full = it; act.setFull(it) }, Modifier.fillMaxSize())
        return
    }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Column(Modifier.fillMaxSize().background(BG)) {
        TopBar(c.name, back)
        if (s.type == "link") {
            Text("هذا المصدر يفتح في المتصفح الداخلي", color = MUTED, modifier = Modifier.padding(16.dp))
        } else if (native) {
            key(retry) { NativePlayer(act, s.value, false, { full = it; act.setFull(it) }, Modifier.fillMaxWidth().aspectRatio(16f / 9f)) }
        } else {
            val ids = if (s.type == "ids") s.value.split(",").map { it.trim() } else emptyList()
            val kind = if (s.type == "ids") "yt" else s.type
            val value = if (s.type == "ids") (vid ?: ids.first()) else s.value
            key(retry) { YtPlayer(act, kind, value) }
            Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                CtlBtn("\u21BB إعادة المحاولة", 14) { retry++ }
                CtlBtn("فتح في يوتيوب", 14) { act.openYouTube(kind, value) }
            }
        }
        Text("السيرفرات", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(servers.size) { i ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clip(RoundedCornerShape(14.dp))
                    .background(if (i == sel) ACC.copy(alpha = 0.18f) else CARD)
                    .border(if (i == sel) 1.dp else 0.dp, if (i == sel) ACC else Color.Transparent, RoundedCornerShape(14.dp))
                    .kclick { sel = i; vid = null }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(if (i == sel) ACC else Color(0xFF243044)), contentAlignment = Alignment.Center) {
                        Text("\u25B6", color = if (i == sel) BG else Color.White, fontSize = 14.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(servers[i].name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text(if (i == sel) "محدد" else "", color = ACC, fontSize = 11.sp)
                }
            }
        }
        if (s.type == "ids") {
            val ids = s.value.split(",").map { it.trim() }
            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
                items(ids) { id ->
                    AsyncImage(model = "https://img.youtube.com/vi/$id/mqdefault.jpg", contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.padding(end = 8.dp).width(150.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).kclick { vid = id })
                }
            }
        }
        Text(c.desc, color = MUTED, fontSize = 12.sp, modifier = Modifier.padding(16.dp))
        AdSlot("player_banner")
    }
}

@Composable
fun BrowserScreen(title: String, url: String, back: () -> Unit) {
    var err by remember { mutableStateOf(false) }
    var nonce by remember { mutableStateOf(0) }
    LaunchedEffect(Net.online) { if (Net.online && err) { err = false; nonce++ } }
    Column(Modifier.fillMaxSize().background(BG)) {
        TopBar(title, back)
        Box(Modifier.fillMaxSize()) {
            key(nonce) {
                AndroidView(modifier = Modifier.fillMaxSize(), factory = { c ->
                    WebView(c).apply {
                        settings.javaScriptEnabled = true; settings.domStorageEnabled = true
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        webViewClient = object : WebViewClient() {
                            override fun onReceivedError(v: WebView, r: android.webkit.WebResourceRequest, e: android.webkit.WebResourceError) {
                                if (r.isForMainFrame) err = true
                            }
                        }
                        loadUrl(url)
                    }
                }, onRelease = { it.destroy() })
            }
            if (err) Column(Modifier.fillMaxSize().background(BG).padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("تعذر فتح الصفحة. تأكد من الاتصال بالإنترنت", color = Color.White, textAlign = TextAlign.Center)
                Text("إعادة المحاولة", color = BG, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(12.dp).clip(RoundedCornerShape(20.dp)).background(ACC).kclick { err = false; nonce++ }.padding(horizontal = 20.dp, vertical = 8.dp))
            }
        }
    }
}
