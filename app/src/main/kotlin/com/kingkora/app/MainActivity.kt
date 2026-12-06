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
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.setContent
import androidx.core.app.ActivityCompat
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.graphics.Brush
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
import kotlinx.coroutines.async

val BG = Color(0xFF0B0F17)
val CARD = Color(0xFF141B29)
var ACC by mutableStateOf(Color(0xFF22C55E))
val MUTED = Color(0xFF94A3B8)
val BADGE = listOf(0xFF16A34A, 0xFF2563EB, 0xFFD97706, 0xFF9333EA, 0xFFDC2626, 0xFF0891B2, 0xFFDB2777, 0xFF4D7C0F)

sealed class Screen {
    data class Watch(val channel: Channel) : Screen()
    data class Browser(val title: String, val url: String) : Screen()
    data class Detail(val id: String) : Screen()
    object NotifScreen : Screen()
    object Search : Screen()
    data class Section(val id: String) : Screen()
    data class Item(val sectionId: String, val title: String) : Screen()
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
        is Screen.Browser -> arrayListOf("b", s.title, s.url)
        is Screen.Detail -> arrayListOf("d", s.id)
        is Screen.NotifScreen -> arrayListOf("n")
        is Screen.Search -> arrayListOf("q")
        is Screen.Section -> arrayListOf("s", s.id)
        is Screen.Item -> arrayListOf("i", s.sectionId, s.title)
        null -> arrayListOf("n") } },
    restore = { v -> @Suppress("UNCHECKED_CAST") val l = v as List<String>
        when (l[0]) {
            "w" -> Screen.Watch(Channel(l[1], l[2], l[3], l[4], l[5]))
            "b" -> Screen.Browser(l[1], l[2])
            "d" -> Screen.Detail(l[1])
            "n" -> Screen.NotifScreen
            "q" -> Screen.Search
            "s" -> Screen.Section(l[1])
            "i" -> Screen.Item(l[1], l[2])
            else -> null } })

object Nav { var openMatch: (Match) -> Unit = {}
    var notif: () -> Unit = {}
    var openItem: (MediaItem) -> Unit = {}
    var openSearch: () -> Unit = {} }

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
    var resumeTick by mutableStateOf(0)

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
        Notify.start(applicationContext)
        try { Notify.scheduleNotices(applicationContext, Remote.cached().notices) } catch (_: Exception) {}
        val sess = getSharedPreferences("kk", 0).let { p -> p.getInt("sessions", 0) + 1.also { p.edit().putInt("sessions", it).apply() } }
        if (sess >= 2 && Build.VERSION.SDK_INT >= 33 && !Notify.granted(this)) requestPerm()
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

    fun checkUpdate(manual: Boolean) {
        Repo.pool.execute {
            try {
                // app.json (app{} block) first; version.json for fallback and old panels.
                val j = try {
                    JSONObject(http("$APP_JSON_URL?t=${System.currentTimeMillis()}", "KingKora/2.1")).getJSONObject("app").also { it.getInt("versionCode") }
                } catch (e: Exception) { JSONObject(http("$VERSION_URL?t=${System.currentTimeMillis()}", "KingKora/2.1")) }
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
        resumeTick++
        val f = pendingApk
        if (f != null && (Build.VERSION.SDK_INT < 26 || packageManager.canRequestPackageInstalls())) installApk(f)
    }

    fun requestPerm() {
        try { ActivityCompat.requestPermissions(this, arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 77) } catch (_: Exception) {}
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
    // A real back stack: every screen pushes, back pops one step, so back never lands on an empty screen.
    var stack by remember { mutableStateOf<List<Screen>>(emptyList()) }
    val screen: Screen? = stack.lastOrNull()
    fun push(s: Screen) { stack = stack + s }
    fun pop() { if (stack.isNotEmpty()) stack = stack.dropLast(1) }
    var confirmExit by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }
    var firstNet by remember { mutableStateOf(true) }
    LaunchedEffect(reload, Net.online) {
        if (!Net.online) { refreshErr = true; loading = false; return@LaunchedEffect }
        if (!firstNet) AdsManager.onNetBack(act)
        firstNet = false
        var n = 0
        while (true) {
            val started = System.currentTimeMillis()
            // The three calls run together, so the first screen fills in one round trip instead of three.
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                kotlinx.coroutines.coroutineScope {
                    val c1 = async { runCatching { Repo.loadConfig() }.getOrNull() }
                    val c2 = async { runCatching { Remote.fetch() }.getOrNull() }
                    val c3 = async { runCatching { Repo.loadMatches() }.getOrNull() }
                    val d2 = c1.await(); val r2 = c2.await(); val m2 = c3.await()
                    if (d2 != null && d2 != base) base = d2
                    if (r2 != null && r2 != remote) remote = r2
                    if (m2 != null) { Repo.saveMatches(m2); if (m2 != matches) matches = m2; refreshErr = false } else if (matches == null) refreshErr = true
                }
            }
            loading = false
            // New builds are picked up within minutes, not every ten.
            if (n % 3 == 0 && act.update == null && act.dlProgress == null) act.checkUpdate(false)
            n++
            kotlinx.coroutines.delay((60_000L - (System.currentTimeMillis() - started)).coerceAtLeast(5_000L))
        }
    }
    // Coming back to the app refreshes at once instead of waiting for the next tick.
    LaunchedEffect(act.resumeTick) { if (act.resumeTick > 1) reload++ }
    val failed = matches == null && !loading
    ACC = try { Color(android.graphics.Color.parseColor(remote.accent)) } catch (e: Exception) { Color(0xFF22C55E) }
    Ads.enabled = remote.adsEnabled
    AdsManager.applyConfig(remote)
    if (remote.adsEnabled) AdsManager.start(act)
    val d = base.withRemote(remote).noYt()
    // One handler, in priority order: close the open screen, then go back to the home tab, then ask before leaving.
    BackHandler(enabled = true) {
        when {
            stack.isNotEmpty() -> pop()
            tab != "home" -> tab = "home"
            else -> confirmExit = true
        }
    }
    Nav.openMatch = { mm -> push(Screen.Detail(mm.id)) }
    Nav.notif = { push(Screen.NotifScreen) }
    Nav.openItem = { it -> push(Screen.Item("", it.title)) }
    Nav.openSearch = { push(Screen.Search) }
    val sections = if (BuildConfig.DEMO) Shell.demo() else Shell.fromRemote(remote)
    fun sectionRank(sec: MediaSection): Int {
        val s = (sec.id + " " + sec.title).lowercase()
        return when {
            s.contains("film") || s.contains("movie") || s.contains("أفلام") || s.contains("افلام") -> 0
            s.contains("channel") || s.contains("قناة") || s.contains("قنوات") -> 1
            else -> 2
        }
    }
    val orderedSections = sections.sortedBy { sectionRank(it) }
    val openItemDirect: (MediaItem) -> Unit = { it -> Nav.openItem(it) }
    val openChannelDirect: (Channel) -> Unit = { c -> if (Repo.serversFor(d, c).isNotEmpty()) push(Screen.Watch(c)) else push(Screen.Browser(c.name, c.url)) }
    val s = screen
    if (s != null) {
        when (s) {
            is Screen.Watch -> WatchScreen(act, d, s.channel) { pop() }
            is Screen.Browser -> BrowserScreen(s.title, s.url) { pop() }
            is Screen.Detail -> DetailScreen(matches?.firstOrNull { it.id == s.id }, sections, openItemDirect) { pop() }
            is Screen.NotifScreen -> NotificationsScreen(act) { pop() }
            is Screen.Search -> ShellSearch(sections, matches, openItemDirect)
            is Screen.Section -> SectionScreen(sections.firstOrNull { it.id == s.id } ?: MediaSection(s.id, s.id, emptyList()), openItemDirect) { pop() }
            is Screen.Item -> {
                val mi = sections.flatMap { it.items }.firstOrNull { it.title == s.title }
                if (mi == null) TopBar(s.title) { pop() } else PlayerScreen(act, mi.title, mi.servers, mi.desc) { pop() }
            }
        }
        return
    }
    val all = HashMap<String, Pair<String, androidx.compose.ui.graphics.vector.ImageVector>>()
    all["home"] = remote.t("home", "الرئيسية") to Icons.Filled.Home
    all["matches"] = remote.t("matches", "المباريات") to Icons.Filled.DateRange
    all["more"] = remote.t("more", "الإعدادات") to Icons.Filled.Settings
    sections.forEach { all[it.id] = it.title to if (sectionRank(it) == 1) Icons.Filled.List else Icons.Filled.PlayArrow }
    // Bar order he asked for: home, matches, then movies, channels, then settings.
    val secIds = orderedSections.map { it.id }.filter { all.containsKey(it) }.take(2)
    val ids = (listOf("home", "matches") + secIds + listOf("more")).distinct()
    val cur = if (ids.contains(tab)) tab else ids.first()
    // Floating and see-through: it sits over the content instead of taking a strip of the screen.
    val navBar: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 10.dp)) {
            AdSlot("bottom_banner")
            Row(Modifier.fillMaxWidth()
                .shadow(22.dp, RoundedCornerShape(30.dp), ambientColor = Color.Black, spotColor = Color.Black)
                .clip(RoundedCornerShape(30.dp)).background(Color(0xC70E1420))
                .border(1.dp, Color(0x26FFFFFF), RoundedCornerShape(30.dp)).padding(horizontal = 4.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                ids.forEach { id ->
                    val (l, ic) = all[id]!!
                    val on = cur == id
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(24.dp))
                        .background(if (on) ACC.copy(alpha = 0.20f) else Color.Transparent)
                        .kclick { if (tab != id) { tab = id; AdsManager.onTabSwitch(act, remote.interstitialEvery) } }
                        .padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(ic, contentDescription = l, tint = if (on) ACC else MUTED, modifier = Modifier.size(if (on) 26.dp else 23.dp))
                        Text(l, color = if (on) ACC else MUTED, fontSize = 10.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
    Scaffold(containerColor = BG, bottomBar = {}) { pad ->
        Box(Modifier.fillMaxSize().padding(top = pad.calculateTopPadding())) {
            Column(Modifier.fillMaxSize()) {
                NoticeBar(remote.notices)
                if (!Net.online || refreshErr) Text(if (!Net.online) "أنت غير متصل بالإنترنت. يتم عرض آخر بيانات محفوظة" else "تعذر تحديث البيانات. نعيد المحاولة تلقائيًا",
                    color = Color.White, fontSize = 12.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().background(Color(0xFFB45309)).padding(vertical = 6.dp))
                // The bar floats over the content, so the last row of every tab list has to be able to
                // scroll clear of it instead of ending up hidden behind it.
                Box(Modifier.weight(1f).fillMaxWidth().padding(bottom = 76.dp)) {
                    val openChannel: (Channel) -> Unit = { c ->
                        AdsManager.beforePlay(act, remote) { if (Repo.serversFor(d, c).isNotEmpty()) push(Screen.Watch(c)) else push(Screen.Browser(c.name, c.url)) }
                    }
                    when (cur) {
                        "home" -> ShellHome(act, orderedSections, remote, matches, { sec -> push(Screen.Section(sec.id)) }, openItemDirect, { tab = "matches" }) { push(Screen.Browser("كينج كورة", it)) }
                        "matches" -> MatchesScreen(matches, failed) { reload++ }
                        "more" -> MoreScreen(act, remote)
                        else -> {
                            val sec = orderedSections.firstOrNull { it.id == cur }
                            if (sec == null) EmptyBox("مفيش محتوى لسه", "ضيف المحتوى من لوحة التحكم")
                            else SectionScreen(sec, openItemDirect) {}
                        }
                    }
                }
            }
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) { navBar() }
        }
    }
    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("تقفل كينج كورة؟") },
            text = { Text("اضغط خروج عشان تقفل التطبيق، أو خليك تكمل.") },
            confirmButton = { TextButton(onClick = { confirmExit = false; act.finish() }) { Text("خروج", color = ACC) } },
            dismissButton = { TextButton(onClick = { confirmExit = false }) { Text("خليك", color = MUTED) } }
        )
    }
}

@Composable
fun NoticeBar(notices: List<RemoteNotice>) {
    if (notices.isEmpty()) return
    var tick by remember { mutableStateOf(0L) }
    var dismissed by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(notices) {
        while (true) { tick = System.currentTimeMillis(); kotlinx.coroutines.delay(30_000) }
    }
    val now = if (tick == 0L) System.currentTimeMillis() else tick
    val active = notices.firstOrNull { now >= it.at && now < it.at + it.ttlMinutes * 60_000L && it.id != dismissed } ?: return
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clip(RoundedCornerShape(12.dp))
        .background(Color(0xFF1E3A5F)).border(1.dp, ACC.copy(alpha = 0.6f), RoundedCornerShape(12.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(active.body, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text("\u2715", color = MUTED, fontSize = 15.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.kclick { dismissed = active.id }.padding(start = 10.dp))
    }
}

@Composable
fun Header(title: String, search: Boolean = true) {
    Row(Modifier.fillMaxWidth().background(CARD).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("\u265B", color = Color(0xFFFACC15), fontSize = 22.sp)
        Spacer(Modifier.width(8.dp))
        Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
        if (search) Icon(Icons.Filled.Search, contentDescription = "البحث", tint = MUTED, modifier = Modifier.size(24.dp).kclick { Nav.openSearch() })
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
    var failed by remember(url) { mutableStateOf(false) }
    val plain = url.isEmpty() || failed
    Box(Modifier.size(size.dp).clip(CircleShape).background(if (plain) Color(BADGE[h % BADGE.size]) else Color.White), contentAlignment = Alignment.Center) {
        if (plain) Text(letters, color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size / 3).sp)
        else AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Fit, onError = { failed = true }, modifier = Modifier.fillMaxSize().padding(4.dp))
    }
}

@Composable
fun MatchCard(m: Match) {
    val live = m.state == "in"; val fin = m.state == "post"
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp).clip(RoundedCornerShape(20.dp)).background(Brush.horizontalGradient(if (live) listOf(Color(0xFF14301F), Color(0xFF0F1A2A)) else listOf(Color(0xFF1A2438), Color(0xFF111827))))
        .border(1.dp, if (live) Color(0x6622C55E) else Color(0x22FFFFFF), RoundedCornerShape(20.dp)).kclick { Nav.openMatch(m) }.padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Logo(m.hl, m.home, 52); Spacer(Modifier.height(4.dp))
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
                Logo(m.al, m.away, 52); Spacer(Modifier.height(4.dp))
                Text(m.away, color = Color.White, fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(if (m.tv.isNotEmpty()) m.tv else "القناة غير معلنة", color = if (m.tv.isNotEmpty()) ACC else MUTED, fontSize = 12.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}

@Composable
fun LiveBadge() {
    Text("مباشر", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xFFDC2626)).padding(horizontal = 6.dp, vertical = 2.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Chips(items: List<String>, sel: Int, onSel: (Int) -> Unit) {
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEachIndexed { i, label ->
            Text(label, color = if (i == sel) BG else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(20.dp))
                    .background(if (i == sel) Brush.horizontalGradient(listOf(ACC, ACC.copy(alpha = 0.78f))) else Brush.horizontalGradient(listOf(CARD, CARD)))
                    .border(1.dp, if (i == sel) Color.Transparent else Color(0x1AFFFFFF), RoundedCornerShape(20.dp))
                    .kclick { onSel(i) }.padding(horizontal = 14.dp, vertical = 8.dp))
        }
    }
}

@Composable
fun Hero(m: Match?, title: String) {
    Box(Modifier.fillMaxWidth().padding(12.dp, 8.dp).height(210.dp).clip(RoundedCornerShape(24.dp))
        .background(Brush.linearGradient(listOf(ACC.copy(alpha = 0.60f), Color(0xFF0E2236), Color(0xFF0B0F17))))
        .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(24.dp)).kclick { }.padding(16.dp)) {
        if (m == null) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("\u265B", color = Color(0xFFFACC15), fontSize = 44.sp)
                Text(title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                Text("جدول المباريات والقنوات الرسمية", color = Color(0xCCFFFFFF), fontSize = 13.sp)
            }
        } else {
            val live = m.state == "in"; val fin = m.state == "post"
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (live) { LiveBadge(); Spacer(Modifier.width(8.dp)) }
                    Text(if (live) "مباراة مباشرة الآن" else "المباراة القادمة", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Text(m.league, color = Color(0xCCFFFFFF), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Logo(m.hl, m.home, 64)
                        Text(m.home, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                    }
                    Column(Modifier.weight(0.8f), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (live || fin) Text("${m.hs} - ${m.aws}", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                        else Text(Repo.timeLabel(m.time), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                        Text(if (live) m.clock else if (fin) "انتهت" else "بتوقيت القاهرة", color = Color(0xCCFFFFFF), fontSize = 11.sp)
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Logo(m.al, m.away, 64)
                        Text(m.away, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                    }
                }
                Spacer(Modifier.weight(1f))
                Text(if (m.tv.isNotEmpty()) m.tv else "القناة غير معلنة", color = Color.White, fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun StatusBadge(m: Match) {
    val live = m.state == "in"; val fin = m.state == "post"
    val bg = if (live) Color(0xFFDC2626) else if (fin) Color(0xFF475569) else ACC
    Text(if (live) "مباشر ${m.clock}" else if (fin) "انتهت" else Repo.timeLabel(m.time),
        color = if (live || fin) Color.White else BG, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(bg).padding(horizontal = 8.dp, vertical = 3.dp))
}

@Composable
fun TeamLine(logo: String, name: String, score: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Logo(logo, name, 30)
        Spacer(Modifier.width(8.dp))
        Text(name, color = Color.White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (score.isNotEmpty()) Text(score, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
fun PosterMatch(m: Match, modifier: Modifier = Modifier) {
    val live = m.state == "in"; val fin = m.state == "post"
    Column(modifier.height(176.dp).clip(RoundedCornerShape(18.dp))
        .background(Brush.verticalGradient(listOf(if (live) Color(0xFF173B2A) else Color(0xFF1C2638), Color(0xFF0F1522))))
        .kclick { Nav.openMatch(m) }.padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            StatusBadge(m)
            Spacer(Modifier.weight(1f))
            Text(m.league, color = MUTED, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 72.dp))
        }
        Spacer(Modifier.height(12.dp))
        TeamLine(m.hl, m.home, if (live || fin) m.hs else "")
        Spacer(Modifier.height(8.dp))
        TeamLine(m.al, m.away, if (live || fin) m.aws else "")
        Spacer(Modifier.weight(1f))
        Text(Repo.dayLabel(Repo.cairoKey(m.time)), color = MUTED, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(if (m.tv.isNotEmpty()) m.tv else "القناة غير معلنة", color = if (m.tv.isNotEmpty()) ACC else MUTED, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun MatchGrid(title: String, list: List<Match>, goAll: (() -> Unit)? = null) {
    if (list.isEmpty()) return
    Column(Modifier.fillMaxWidth()) {
        SectionTitle(title, goAll)
        list.take(6).chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp)) {
                row.forEach { m -> PosterMatch(m, Modifier.weight(1f)) ; if (m != row.last()) Spacer(Modifier.width(10.dp)) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun MatchRow(title: String, list: List<Match>, goAll: (() -> Unit)? = null) {
    if (list.isEmpty()) return
    Column {
        SectionTitle(title, goAll)
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
            items(list.take(14)) { m -> PosterMatch(m, Modifier.width(if (TvMode.on) 210.dp else 176.dp).padding(end = 10.dp)) }
        }
    }
}

@Composable
fun HomeScreen(d: AppData, rm: Remote, matches: List<Match>?, openCh: (Channel) -> Unit, goM: () -> Unit, goC: () -> Unit, openUrl: (String) -> Unit) {
    val today = Repo.cairoKey(System.currentTimeMillis())
    val tomorrow = Repo.cairoKey(System.currentTimeMillis() + 86_400_000L)
    var lg by remember { mutableStateOf(0) }
    val all = matches ?: emptyList()
    val leagues = listOf("الكل") + all.filter { it.state != "post" }.map { it.league }.distinct().take(12)
    if (lg >= leagues.size) lg = 0
    val f = if (lg == 0) all else all.filter { it.league == leagues[lg] }
    val live = f.filter { it.state == "in" }
    val todayNext = f.filter { Repo.cairoKey(it.time) == today && it.state == "pre" }
    val tomo = f.filter { Repo.cairoKey(it.time) == tomorrow }
    val done = f.filter { Repo.cairoKey(it.time) == today && it.state == "post" }
    val hero = live.firstOrNull() ?: todayNext.firstOrNull() ?: f.firstOrNull { it.state == "pre" }
    Column(Modifier.fillMaxSize()) {
        Header(d.siteName)
        LazyColumn(Modifier.weight(1f)) {
            if (rm.notice.isNotEmpty()) item { Text(rm.notice, color = Color.White, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().padding(12.dp, 8.dp, 12.dp, 0.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF1A2A22)).padding(12.dp)) }
            if (rm.bannerText.isNotEmpty()) item { Text(rm.bannerText, color = BG, fontWeight = FontWeight.Bold, fontSize = 14.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(12.dp, 8.dp, 12.dp, 0.dp).clip(RoundedCornerShape(12.dp)).background(ACC).kclick { if (rm.bannerUrl.isNotEmpty()) openUrl(rm.bannerUrl) }.padding(14.dp)) }
            item { Hero(hero, d.siteName) }
            if (matches == null) item { Text("جاري التحميل…", color = MUTED, modifier = Modifier.padding(16.dp)) }
            else {
                item { Chips(leagues, lg) { lg = it } }
                item { MatchGrid("مباشر الآن", live, goM) }
                item { MatchGrid("مباريات اليوم", todayNext, goM) }
                item { MatchGrid("مباريات الغد", tomo, goM) }
                item { MatchGrid("انتهت اليوم", done, goM) }
                if (live.isEmpty() && todayNext.isEmpty() && tomo.isEmpty() && done.isEmpty()) item { Text("لا توجد مباريات مطابقة", color = MUTED, modifier = Modifier.padding(16.dp)) }
            }
            item { SectionTitle(rm.t("home_channels", "القنوات"), goC) }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
                    items(d.channels.take(14)) { c -> ChannelTile(d, c, openCh, Modifier.width(if (TvMode.on) 150.dp else 124.dp).padding(end = 10.dp)) }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

@Composable
fun MatchesScreen(matches: List<Match>?, failed: Boolean, retry: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Header("المباريات")
        if (matches == null && !failed) { MatchesLoading(); return }
        if (matches == null) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("لا يوجد اتصال أو تعذر تحميل المباريات", color = Color.White)
                Button(onClick = retry, modifier = Modifier.padding(12.dp)) { Text("إعادة المحاولة") }
            }
            return
        }
        val liveAll = matches.filter { it.state == "in" }
        val days = matches.map { Repo.cairoKey(it.time) }.distinct()
        var sel by remember { mutableStateOf(0) }
        var lg by remember { mutableStateOf(0) }
        if (sel >= days.size) sel = 0
        val ofDay = matches.filter { Repo.cairoKey(it.time) == days[sel] }
        val leagues = listOf("كل البطولات") + ofDay.map { it.league }.distinct()
        if (lg >= leagues.size) lg = 0
        val shown = if (lg == 0) ofDay else ofDay.filter { it.league == leagues[lg] }
        ChipRow(days.map { d -> Repo.dayLabel(d) + " · " + matches.count { Repo.cairoKey(it.time) == d } }, sel) { sel = it; lg = 0 }
        if (leagues.size > 2) ChipRow(leagues, lg) { lg = it }
        LazyColumn(Modifier.weight(1f)) {
            if (liveAll.isNotEmpty() && lg == 0) {
                item { LeagueHeader("مباشر الآن", liveAll.size, true) }
                items(liveAll) { MatchCard(it) }
                item { Spacer(Modifier.height(4.dp)) }
            }
            val rest = if (lg == 0) shown.filter { it.state != "in" } else shown
            rest.groupBy { it.league }.forEach { (l, ms) ->
                item { LeagueHeader(l, ms.size) }
                items(ms) { MatchCard(it) }
            }
            if (shown.isEmpty()) item { Text("لا توجد مباريات في هذا اليوم", color = MUTED, modifier = Modifier.padding(20.dp)) }
            item { Spacer(Modifier.height(104.dp)) }
        }
    }
}

@Composable
fun LeagueHeader(name: String, count: Int, live: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(4.dp, 16.dp).clip(RoundedCornerShape(2.dp)).background(if (live) Color(0xFFEF4444) else ACC))
        Spacer(Modifier.width(8.dp))
        Text(name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("$count", color = MUTED, fontSize = 11.sp, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0x1FFFFFFF)).padding(horizontal = 8.dp, vertical = 2.dp))
    }
}

@Composable
fun ChipRow(labels: List<String>, sel: Int, onSel: (Int) -> Unit) {
    androidx.compose.foundation.lazy.LazyRow(Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(labels.size) { i ->
            Text(labels[i], color = if (i == sel) BG else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(20.dp))
                    .background(if (i == sel) Brush.horizontalGradient(listOf(ACC, ACC.copy(alpha = 0.78f))) else Brush.horizontalGradient(listOf(CARD, CARD)))
                    .border(1.dp, if (i == sel) Color.Transparent else Color(0x1AFFFFFF), RoundedCornerShape(20.dp))
                    .kclick { onSel(i) }.padding(horizontal = 13.dp, vertical = 7.dp))
        }
    }
}

@Composable
fun MatchesLoading() {
    Column(Modifier.fillMaxWidth().padding(12.dp)) {
        repeat(4) {
            Box(Modifier.fillMaxWidth().height(92.dp).padding(vertical = 5.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF141B29)))
        }
        Text("جاري تحميل المباريات…", color = MUTED, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp).align(Alignment.CenterHorizontally))
    }
}

@Composable
fun ChannelTile(d: AppData, c: Channel, open: (Channel) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(Brush.verticalGradient(listOf(Color(0xFF1C2638), Color(0xFF0F1522))))
        .kclick { open(c) }.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Logo(Repo.logoFor(d, c), c.name, if (TvMode.on) 80 else 68)
        Spacer(Modifier.height(10.dp))
        Text(c.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 2, minLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
        Text(if (c.cat.isEmpty()) "قناة" else c.cat, color = MUTED, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun ChannelsScreen(d: AppData, open: (Channel) -> Unit) {
    val cats = listOf("الكل") + d.channels.map { it.cat }.distinct()
    var sel by remember { mutableStateOf(0) }
    if (sel >= cats.size) sel = 0
    val list = if (sel == 0) d.channels else d.channels.filter { it.cat == cats[sel] }
    Column(Modifier.fillMaxSize()) {
        Header("القنوات")
        Chips(cats, sel) { sel = it }
        LazyVerticalGrid(GridCells.Adaptive(if (TvMode.on) 170.dp else 116.dp), Modifier.weight(1f),
            contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            gridItems(list) { c -> ChannelTile(d, c, open) }
        }
    }
}

@Composable
fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clip(RoundedCornerShape(14.dp)).background(CARD).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = MUTED, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(value, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun DetailScreen(m: Match?, sections: List<MediaSection>, openItem: (MediaItem) -> Unit, back: () -> Unit) {
    Column(Modifier.fillMaxSize().background(BG)) {
        TopBar(m?.league ?: "تفاصيل المباراة", back)
        if (m == null) { Text("المباراة غير متاحة الآن", color = MUTED, modifier = Modifier.padding(16.dp)); return }
        LazyColumn(Modifier.weight(1f)) {
            item { Hero(m, "") }
            item { InfoRow("الحالة", if (m.state == "in") "مباشر ${m.clock}" else if (m.state == "post") "انتهت" else "لم تبدأ") }
            item { InfoRow("الموعد (بتوقيت القاهرة)", Repo.dayLabel(Repo.cairoKey(m.time)) + " - " + Repo.timeLabel(m.time)) }
            item { InfoRow("البطولة", m.league) }
            item { InfoRow("القناة الناقلة", if (m.tv.isNotEmpty()) m.tv else "غير معلنة") }
            val chSec = sections.firstOrNull { it.id.contains("channel", true) || it.title.contains("قناة") || it.title.contains("قنوات") }
            if (chSec != null && chSec.items.isNotEmpty()) {
                item { SectionTitle("القنوات الرسمية") }
                item { PosterGrid(chSec.items.take(6)) { openItem(it) } }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
fun SearchScreen(d: AppData, matches: List<Match>?, openCh: (Channel) -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    val qq = q.trim()
    val ms = if (qq.length < 2) emptyList() else (matches ?: emptyList()).filter { it.home.contains(qq, true) || it.away.contains(qq, true) || it.league.contains(qq, true) }.take(30)
    val chs = if (qq.isEmpty()) emptyList() else d.channels.filter { it.name.contains(qq, true) || it.cat.contains(qq, true) }
    Column(Modifier.fillMaxSize()) {
        Header("البحث")
        OutlinedTextField(value = q, onValueChange = { q = it }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(12.dp),
            placeholder = { Text("ابحث عن فريق أو بطولة أو قناة") },
            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = ACC, unfocusedBorderColor = Color(0x33FFFFFF), cursorColor = ACC))
        LazyColumn(Modifier.weight(1f)) {
            if (qq.isEmpty()) item { Text("اكتب اسم فريق أو قناة", color = MUTED, modifier = Modifier.padding(16.dp)) }
            else if (ms.isEmpty() && chs.isEmpty()) item { Text("لا توجد نتائج", color = MUTED, modifier = Modifier.padding(16.dp)) }
            if (ms.isNotEmpty()) { item { SectionTitle("مباريات") }; items(ms) { MatchCard(it) } }
            if (chs.isNotEmpty()) {
                item { SectionTitle("قنوات") }
                items(chs) { c ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clip(RoundedCornerShape(14.dp)).background(CARD).kclick { openCh(c) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Logo(Repo.logoFor(d, c), c.name, 40)
                        Spacer(Modifier.width(12.dp))
                        Text(c.name, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(c.cat, color = MUTED, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun ToggleRow(title: String, sub: String, on: Boolean, set: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp).clip(RoundedCornerShape(14.dp)).background(CARD).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            if (sub.isNotEmpty()) Text(sub, color = MUTED, fontSize = 12.sp)
        }
        Switch(checked = on, onCheckedChange = set)
    }
}

@Composable
fun NotificationsScreen(act: MainActivity, back: () -> Unit) {
    val ctx = LocalContext.current
    var mOn by remember { mutableStateOf(Notify.matchesOn(ctx)) }
    var cOn by remember { mutableStateOf(Notify.contentOn(ctx)) }
    var lead by remember { mutableStateOf(Notify.lead(ctx)) }
    Column(Modifier.fillMaxSize()) {
        TopBar("الإشعارات", back)
        LazyColumn(Modifier.weight(1f)) {
            item { ToggleRow("تنبيه المباريات", "إشعار قبل بداية المباراة بوقت تحدده", mOn) { mOn = it; Notify.setMatches(ctx, it) } }
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp).clip(RoundedCornerShape(14.dp)).background(CARD).padding(14.dp)) {
                    Text("وقت التنبيه قبل المباراة", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Spacer(Modifier.height(10.dp))
                    Row {
                        Notify.leadChoices().forEach { m ->
                            val sel = m == lead
                            Text(m.toString() + " دقيقة", color = if (sel) BG else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(end = 8.dp).clip(RoundedCornerShape(10.dp)).background(if (sel) ACC else Color(0xFF243044))
                                    .kclick { lead = m; Notify.setLead(ctx, m) }.padding(horizontal = 12.dp, vertical = 7.dp))
                        }
                    }
                }
            }
            item { ToggleRow("المحتوى الجديد", "إشعار عند إضافة فيلم أو مسلسل أو قناة من اللوحة", cOn) { cOn = it; Notify.setContent(ctx, it) } }
            item {
                val ok = Notify.granted(ctx)
                ToggleRow(if (ok) "الإشعارات مسموح بها" else "الإشعارات موقوفة من النظام", if (ok) "اضغط لتجربة إشعار" else "اضغط للسماح بالإشعارات", ok) {
                    if (!ok && Build.VERSION.SDK_INT >= 33) act.requestPerm()
                }
            }
            item {
                Text("إشعار تجريبي", color = ACC, fontWeight = FontWeight.Bold, fontSize = 14.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF1A2A22)).kclick { Notify.test(ctx) }.padding(14.dp))
            }
            item { Text("التنبيهات محلية بالكامل: لا يوجد سيرفر، والتطبيق يفحص الجدول والمحتوى الجديد بنفسه.", color = MUTED, fontSize = 12.sp, modifier = Modifier.padding(16.dp)) }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

@Composable
fun MoreScreen(act: MainActivity, rm: Remote) {
    Column(Modifier.fillMaxSize()) {
        Header("الإعدادات")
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
        Row1("الإشعارات", if (Notify.granted(act)) "تنبيه المباريات والمحتوى الجديد" else "مسموح؟ لا - اضغط للتفعيل") { Nav.notif() }
        Row1("عن التطبيق", "كينج كورة. جدول المباريات والقنوات الرسمية في مكان واحد.") {}
        Spacer(Modifier.height(110.dp))
    }
}

@Composable
fun TopBar(title: String, back: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(CARD)) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            // 48dp touch target, soft circle, same spot on every screen, centered with the title.
            Box(Modifier.size(48.dp).clip(CircleShape).background(Color(0x1FFFFFFF))
                .kclick { back() }, contentAlignment = Alignment.Center) {
                Text("\u2192", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(14.dp))
            Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x14FFFFFF)))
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
    var trying by remember { mutableStateOf("") }
    val s = servers[sel.coerceIn(0, servers.lastIndex)]
    val native = s.type == "hls" || s.type == "mp4"
    BackHandler(enabled = full) { full = false; act.setFull(false) }
    DisposableEffect(Unit) { onDispose { act.setFull(false) } }
    if (full && native) {
        NativePlayer(act, s.value, true, { full = it; act.setFull(it) }, Modifier.fillMaxSize(), null)
        return
    }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Column(Modifier.fillMaxSize().background(BG)) {
        TopBar(c.name, back)
        if (s.type == "link") {
            Text("هذا المصدر يفتح في المتصفح الداخلي", color = MUTED, modifier = Modifier.padding(16.dp))
        } else if (native) {
            key(retry, s.value) { NativePlayer(act, s.value, false, { full = it; act.setFull(it) }, Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                { if (sel < servers.lastIndex) { trying = "تعذر ${s.name}، بنجرب ${servers[sel + 1].name}…"; sel++ } else trying = "كل السيرفرات لا تعمل الآن" },
                { trying = "" }) }
            if (trying.isNotEmpty()) Text(trying, color = Color(0xFFFBBF24), fontSize = 12.sp, modifier = Modifier.padding(16.dp, 8.dp, 16.dp, 0.dp))
        } else {
            Text("هذا المصدر غير مدعوم", color = MUTED, modifier = Modifier.padding(16.dp))
        }
        Text("السيرفرات", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(servers.size) { i ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clip(RoundedCornerShape(14.dp))
                    .background(if (i == sel) ACC.copy(alpha = 0.18f) else CARD)
                    .border(if (i == sel) 2.dp else 1.dp, if (i == sel) ACC else Color(0x40FFFFFF), RoundedCornerShape(14.dp))
                    .kclick { sel = i; vid = null; trying = "" }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(if (i == sel) ACC else Color(0xFF243044)), contentAlignment = Alignment.Center) {
                        Text("\u25B6", color = if (i == sel) BG else Color.White, fontSize = 14.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(servers[i].name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(if (i == sel) "السيرفر الحالي" else servers[i].type.uppercase(), color = if (i == sel) ACC else MUTED, fontSize = 11.sp)
                    }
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
