package com.kingkora.app

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.media3.exoplayer.ExoPlayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.toIntSize
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

val BG = Color(0xFF07090D)
val CARD = Color(0xFF141B29)
val MUTED = Color(0xFF94A3B8)
val IOS_GRAY = Color(0xFF8E8E93)

/** One clean sans for the whole app, with real Arabic coverage (IBM Plex Sans Arabic, OFL). */
val KKFont = FontFamily(
    Font(R.font.noto_regular, FontWeight.Normal),
    Font(R.font.noto_medium, FontWeight.Medium),
    Font(R.font.noto_semibold, FontWeight.SemiBold),
    Font(R.font.noto_bold, FontWeight.Bold)
)

/** The same type ramp, every style switched to the app font. */
val KKTypo: Typography = Typography().let { t ->
    Typography(
        displayLarge = t.displayLarge.copy(fontFamily = KKFont),
        displayMedium = t.displayMedium.copy(fontFamily = KKFont),
        displaySmall = t.displaySmall.copy(fontFamily = KKFont),
        headlineLarge = t.headlineLarge.copy(fontFamily = KKFont),
        headlineMedium = t.headlineMedium.copy(fontFamily = KKFont),
        headlineSmall = t.headlineSmall.copy(fontFamily = KKFont),
        titleLarge = t.titleLarge.copy(fontFamily = KKFont),
        titleMedium = t.titleMedium.copy(fontFamily = KKFont),
        titleSmall = t.titleSmall.copy(fontFamily = KKFont),
        bodyLarge = t.bodyLarge.copy(fontFamily = KKFont),
        bodyMedium = t.bodyMedium.copy(fontFamily = KKFont),
        bodySmall = t.bodySmall.copy(fontFamily = KKFont),
        labelLarge = t.labelLarge.copy(fontFamily = KKFont),
        labelMedium = t.labelMedium.copy(fontFamily = KKFont),
        labelSmall = t.labelSmall.copy(fontFamily = KKFont)
    )
}

/** iOS-style glass surface: faint translucent fill, hairline edge, generous rounded corners. */
fun Modifier.glass(radius: Int = 24, fill: Float = 0.07f): Modifier = this
    .clip(RoundedCornerShape(radius.dp))
    .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = fill + 0.03f), Color.White.copy(alpha = fill - 0.03f))))
    .border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(radius.dp))
var ACC by mutableStateOf(Color(0xFF22C55E))
var CH by mutableStateOf<ChannelMap?>(null)
var SC by mutableStateOf<List<Scorer>>(emptyList())
var RELOAD by mutableStateOf(0)
var REDUCE by mutableStateOf(false)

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

object TvMode {
    var on by mutableStateOf(false)
    fun detect(c: Context): Boolean = try {
        BuildConfig.TV || c.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
            (c.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION
    } catch (e: Exception) { BuildConfig.TV }
}

class MainActivity : ComponentActivity() {
    var update by mutableStateOf<Pair<Int, String>?>(null)
    var updateMsg by mutableStateOf("")
    var resumeTick by mutableStateOf(0)
    var dlProgress by mutableStateOf<Float?>(null)
    var dlMsg by mutableStateOf("")
    var pendingApk: File? = null
    @Volatile var dlCancel = false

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
        Ads.start(this)
        val sess = getSharedPreferences("kk", 0).let { p -> p.getInt("sessions", 0) + 1.also { p.edit().putInt("sessions", it).apply() } }
        if (sess >= 2 && Build.VERSION.SDK_INT >= 33 && !Notify.granted(this) && Prayer.enabled(this)) requestPerm()
        TvMode.on = TvMode.detect(this)
        if (TvMode.on) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            hideSystemBars()
        }
        window.statusBarColor = 0xFF0B0F17.toInt()
        window.navigationBarColor = 0xFF0B0F17.toInt()
        checkUpdate(false)
        Repo.pool.execute { try { Prayer.tick(applicationContext) } catch (_: Exception) {} }
        setContent {
            val ld = LocalDensity.current
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalDensity provides if (TvMode.on) Density(ld.density * 1.2f, ld.fontScale) else ld
            ) {
                MaterialTheme(colorScheme = darkColorScheme(primary = ACC, background = BG, surface = CARD, onBackground = Color.White),
                    typography = KKTypo) {
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0C1016), Color(0xFF121821), Color(0xFF05070A))))) {
                        AppRoot(this@MainActivity)
                        dlProgress?.let { pr ->
                            AlertDialog(
                                onDismissRequest = {},
                                title = { Text("تحديث King TV") },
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
                                text = { Text(if (dlMsg.startsWith("تعذر")) dlMsg else "يتوفر إصدار جديد من King TV. سيتم تحميله وتثبيته داخل التطبيق.") },
                                confirmButton = { TextButton(onClick = { download(u.second); update = null }) { Text("تحميل وتثبيت") } },
                                dismissButton = { TextButton(onClick = { update = null }) { Text("لاحقًا") } }
                            )
                        }
                    }
                }
            }
        }
    }

    fun hideSystemBars() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = android.view.View.SYSTEM_UI_FLAG_FULLSCREEN or android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    }

    fun checkUpdate(manual: Boolean) {
        Repo.pool.execute {
            try {
                val j = try {
                    JSONObject(http("$APP_JSON_URL?t=${System.currentTimeMillis()}", "KingKora/3.0")).getJSONObject("app").also { it.getInt("versionCode") }
                } catch (e: Exception) { JSONObject(http("$VERSION_URL?t=${System.currentTimeMillis()}", "KingKora/3.0")) }
                val code = j.getInt("versionCode")
                runOnUiThread {
                    if (code > BuildConfig.VERSION_CODE) {
                        if (dlProgress == null) { update = Pair(code, if (BuildConfig.TV) j.optString("tvUrl", TV_APK_URL) else j.optString("url", APK_URL)); updateMsg = "" }
                    } else if (manual) updateMsg = "أنت على آخر إصدار (${BuildConfig.VERSION_NAME})"
                }
            } catch (e: Exception) { if (manual) runOnUiThread { updateMsg = "تعذر التحقق من التحديث. تأكد من الإنترنت" } }
        }
    }

    /** In-app update: resumable download (Range) with progress, retries on network drops, then the installer. */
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
                    c.setRequestProperty("User-Agent", "KingKora/3.0")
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
                runOnUiThread { dlProgress = null; dlMsg = "تعذر تحميل التحديث. تأكد من الإنترنت وحاول مرة أخرى"; update = Pair(0, url) }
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
            .putExtra(Intent.EXTRA_SUBJECT, "King TV").putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(i, "مشاركة عبر"))
    }
}

@Composable
fun TeamBadge(name: String, color: String, size: Int = 42) {
    val ctx = LocalContext.current
    val crest = remember(name, size) { Crests.of(ctx, name) }
    if (crest != null) {
        Image(crest, contentDescription = name, modifier = Modifier.size(size.dp))
        return
    }
    val c = try { Color(android.graphics.Color.parseColor(color)) } catch (e: Exception) { Color(0xFF475569) }
    val core = name.trim().removePrefix("ال").trim().ifEmpty { name.trim() }
    val letters = core.take(2)
    Box(Modifier.size(size.dp).clip(CircleShape).background(c.copy(alpha = 0.22f)).border(1.5.dp, c.copy(alpha = 0.7f), CircleShape), contentAlignment = Alignment.Center) {
        Text(letters, color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size / 3.2f).sp)
    }
}

/** "القناة: أون سبورت" — the name only. The app never streams or links to a broadcast. */
@Composable
fun ChannelLine(id: String, home: String, away: String, size: Int = 10) {
    val ch = CH?.of(id, home, away) ?: return
    if (ch.isEmpty()) return
    Text("القناة: $ch", color = MUTED, fontSize = size.sp)
}

@Composable
fun SectionTitle(text: String, more: String? = null, onMore: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (more != null && onMore != null) Text(more, color = ACC, fontSize = 13.sp, modifier = Modifier.clickable { onMore() })
    }
}

@Composable
fun CardBox(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp).glass(26).padding(16.dp), content = content)
}

/** Quiet placeholder while the first feed is still on its way, so the screen never jumps. */
@Composable
fun SkeletonCard(h: Int = 96) {
    val t = rememberInfiniteTransition(label = "skeleton")
    val x by t.animateFloat(-0.4f, 1.4f, infiniteRepeatable(tween(1300, easing = LinearEasing)), label = "shimmer")
    val w = 900f
    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp).height(h.dp)
        .clip(RoundedCornerShape(20.dp)).background(Color(0x12FFFFFF))
        .background(if (REDUCE) Brush.linearGradient(listOf(Color(0x00FFFFFF), Color(0x00FFFFFF)))
        else Brush.linearGradient(listOf(Color(0x00FFFFFF), Color(0x24FFFFFF), Color(0x00FFFFFF)),
            start = Offset(x * w, 0f), end = Offset(x * w + 320f, 320f))))
}

/** iOS-style pull to refresh: drag past the top, release, and the feed reloads. */
@Composable
fun PullRefreshBox(onRefresh: () -> Unit, content: @Composable () -> Unit) {
    var pull by remember { mutableFloatStateOf(0f) }
    val threshold = 90f
    val conn = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.Drag && available.y > 0f) {
                    pull = (pull + available.y * 0.5f).coerceAtMost(150f)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pull >= threshold) onRefresh()
                pull = 0f
                return Velocity.Zero
            }
        }
    }
    Box(Modifier.fillMaxSize().nestedScroll(conn)) {
        content()
        if (pull > 0f) {
            Box(Modifier.align(Alignment.TopCenter).padding(top = 10.dp).size(30.dp).clip(CircleShape)
                .background(Color(0x33000000)), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(progress = { (pull / threshold).coerceIn(0f, 1f) },
                    modifier = Modifier.size(20.dp), color = ACC, strokeWidth = 2.dp)
            }
        }
    }
}

/** iOS-style switch: a small pill with a white knob that springs across. */
@Composable
fun IosSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    // iOS metrics: 51x31 track, 27dp knob, 2dp inset, spring with a small overshoot.
    val t by animateFloatAsState(if (checked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 620f), label = "ios-switch")
    val trackW = 51.dp; val trackH = 31.dp; val knob = 27.dp; val inset = 2.dp
    val travel = (trackW - knob - inset * 2).value
    val trackColor = lerp(Color(0xFF39393D), Color(0xFF34C759), t)
    Box(Modifier.size(trackW, trackH).clip(RoundedCornerShape(50)).background(trackColor)
        .border(0.5.dp, Color(0x33FFFFFF), RoundedCornerShape(50))
        .clickable { onChange(!checked) }.padding(inset), contentAlignment = Alignment.CenterStart) {
        Box(Modifier.offset(x = (-travel * t).dp).size(knob).shadow(if (t > 0.01f) 3.dp else 1.5.dp, CircleShape, clip = false)
            .clip(CircleShape).background(Color.White))
    }
}

/** A crescent for the prayer tab, drawn so the bar needs no extra icon pack. */
@Composable
fun CrescentIcon(tint: Color, size: Int = 21) {
    Canvas(Modifier.size(size.dp)) {
        val r = this.size.minDimension / 2f
        drawCircle(tint, radius = r, center = Offset(this.size.width / 2f, this.size.height / 2f))
        drawCircle(Color(0xFA0E1420), radius = r * 0.80f,
            center = Offset(this.size.width / 2f + r * 0.42f, this.size.height / 2f - r * 0.16f))
    }
}

@Composable
fun NextMatchCard(b: Ball, fx: Fx, now: Long, onOpen: (Fx) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(28.dp))
        .background(Brush.linearGradient(listOf(ACC.copy(alpha = 0.30f), Color(0x14FFFFFF), Color(0x08FFFFFF))))
        .border(1.dp, ACC.copy(alpha = 0.28f), RoundedCornerShape(28.dp)).clickable { onOpen(fx) }.padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text("المباراة القادمة · الجولة ${fx.round}", color = Color(0xCCFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                TeamBadge(b.team(fx.home).name, b.team(fx.home).color, 54)
                Text(b.team(fx.home).name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
            }
            Column(Modifier.weight(0.9f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(timeLabel(fx.ts), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                Text(dayLabel(fx.ts), color = Color(0xCCFFFFFF), fontSize = 12.sp)
                Text(countdown(fx.ts - now), color = ACC, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                ChannelLine(fx.id, fx.home, fx.away, 11)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                TeamBadge(b.team(fx.away).name, b.team(fx.away).color, 54)
                Text(b.team(fx.away).name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

@Composable
fun FixtureRow(b: Ball, fx: Fx, now: Long, onOpen: (Fx) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).glass(22)
        .clickable { onOpen(fx) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(timeLabel(fx.ts), color = ACC, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(shortDay(fx.ts), color = MUTED, fontSize = 10.sp, maxLines = 1)
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TeamBadge(b.team(fx.home).name, b.team(fx.home).color, 26)
                Spacer(Modifier.width(8.dp))
                Text(b.team(fx.home).name, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TeamBadge(b.team(fx.away).name, b.team(fx.away).color, 26)
                Spacer(Modifier.width(8.dp))
                Text(b.team(fx.away).name, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(6.dp))
            ChannelLine(fx.id, fx.home, fx.away, 10)
        }
    }
}

@Composable
fun ResultRow(b: Ball, r: Rs, onOpen: (Rs) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).glass(22)
        .clickable { onOpen(r) }.padding(vertical = 10.dp, horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(b.team(r.home).name, color = Color.White, fontSize = 13.sp, textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            // Each score sits next to its own team, so a 1-0 can never be read the wrong way round.
            Row(Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${r.hs}", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                Text(" - ", color = MUTED, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("${r.aws}", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
            }
            Text(b.team(r.away).name, color = Color.White, fontSize = 13.sp, textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Text("انتهت · " + shortDay(r.ts) + " · الجولة ${r.round}", color = MUTED, fontSize = 10.sp,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp), textAlign = TextAlign.Center)
    }
}

@Composable
fun PrayerStrip(now: Long, next: Pair<String, Long>?, goPrayer: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp).glass(26)
        .clickable { goPrayer() }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("الصلاة القادمة", color = MUTED, fontSize = 11.sp)
            Text(if (next == null) "فعّل مواقيت الصلاة" else "صلاة ${next.first}", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        if (next != null) {
            Column(horizontalAlignment = Alignment.End) {
                Text(timeLabel(next.second), color = ACC, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                Text(countdown(next.second - now), color = MUTED, fontSize = 11.sp)
            }
        }
    }
}

@Composable
fun HomeScreen(b: Ball?, now: Long, next: Pair<String, Long>?, remote: Remote, goTab: (String) -> Unit, onFixture: (Fx) -> Unit, onBanner: (String) -> Unit = {}) {
    val enter = remember { Animatable(if (REDUCE) 1f else 0f) }
    LaunchedEffect(Unit) { if (!REDUCE) enter.animateTo(1f, tween(560, easing = LinearOutSlowInEasing)) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text("King TV", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("الدوري المصري الممتاز" + if (b != null && b.season.isNotEmpty()) " · ${b.season}" else "", color = ACC, fontSize = 11.sp)
            }
            if (b != null && b.at > 0) Text(timeLabel(b.at), color = MUTED, fontSize = 10.sp, modifier = Modifier.padding(bottom = 2.dp))
        }
        PullRefreshBox({ RELOAD++ }, {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 150.dp)) {
            if (remote.notice.isNotEmpty()) item {
                Text(remote.notice, color = Color.White, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().padding(12.dp, 4.dp)
                    .clip(RoundedCornerShape(12.dp)).background(Color(0xFF1A2A22)).padding(12.dp))
            }
            if (b == null) {
                item { SkeletonCard(150) }
                item { SkeletonCard(74) }
                item { SkeletonCard(120) }
                item { SkeletonCard(96) }
            } else {
                val nextFx = b.nextFixture(now)
                if (nextFx != null) item { Reveal(enter.value, 0) { NextMatchCard(b, nextFx, now, onFixture) } }
                item { Reveal(enter.value, 2) { PrayerStrip(now, next, { goTab("prayer") }) } }
                item { PromoBanner(onBanner) }
                if (b.rows.isNotEmpty()) {
                    item { SectionTitle("الترتيب", "الجدول كامل", { goTab("table") }) }
                    item { Reveal(enter.value, 4) { MiniTable(b) } }
                }
                val last = b.results.take(4)
                if (last.isNotEmpty()) {
                    item { SectionTitle("آخر النتائج", "كل النتائج", { goTab("matches") }) }
                    items(last, key = { it.id }) { r -> ResultRow(b, r) {} }
                }
            }
        }
        })
    }
}

@Composable
fun MiniTable(b: Ball) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).glass(26).padding(vertical = 6.dp)) {
        b.rows.take(5).forEach { r ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${r.rank}", color = if (r.rank <= 3) ACC else MUTED, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(22.dp))
                Text(b.team(r.team).name, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${r.played}", color = MUTED, fontSize = 12.sp, modifier = Modifier.width(26.dp), textAlign = TextAlign.Center)
                Text("${countUp(r.points)}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.width(30.dp), textAlign = TextAlign.End)
            }
        }
    }
}

@Composable
fun MatchesScreen(b: Ball?, now: Long, onFixture: (Fx) -> Unit, onResult: (Rs) -> Unit, retry: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Text("المباريات", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(16.dp, 10.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x1FFFFFFF)).padding(3.dp)) {
            listOf("القادمة", "النتائج").forEachIndexed { i, label ->
                val on = tab == i
                Text(label, color = if (on) Color.White else IOS_GRAY, fontSize = 13.sp,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(11.dp))
                        .background(if (on) Color(0x33FFFFFF) else Color.Transparent)
                        .clickable { tab = i }.padding(vertical = 7.dp))
            }
        }
        if (b == null) {
            if (!Net.online) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("تعذر تحميل بيانات الدوري", color = Color.White)
                    Button(onClick = retry, modifier = Modifier.padding(12.dp)) { Text("إعادة المحاولة") }
                }
            } else {
                Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    repeat(4) { SkeletonCard(88) }
                }
            }
            return
        }
        PullRefreshBox(retry, {
        LazyColumn(Modifier.weight(1f).padding(top = 6.dp), contentPadding = PaddingValues(bottom = 150.dp)) {
            if (tab == 0) {
                val groups = b.fixtures.groupBy { it.round }.toList().sortedBy { it.first }
                if (groups.isEmpty()) item { Text("لا توجد مباريات قادمة مسجلة", color = MUTED, modifier = Modifier.padding(16.dp)) }
                groups.forEach { (round, list) ->
                    item { SectionTitle("الجولة $round") }
                    items(list, key = { it.id }) { fx -> FixtureRow(b, fx, now, onFixture) }
                }
            } else {
                val groups = b.results.groupBy { it.round }.toList().sortedByDescending { it.first }
                if (groups.isEmpty()) item { Text("لا توجد نتائج بعد", color = MUTED, modifier = Modifier.padding(16.dp)) }
                groups.forEach { (round, list) ->
                    item { SectionTitle("الجولة $round") }
                    items(list, key = { it.id }) { r -> ResultRow(b, r) { onResult(r) } }
                }
            }
        }
        })
    }
}

@Composable
fun TableScreen(b: Ball?, onTeam: (String) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Text("الترتيب", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(16.dp, 10.dp))
        if (b == null || b.rows.isEmpty()) {
            Text("لا يوجد جدول متاح", color = MUTED, modifier = Modifier.padding(16.dp))
            return
        }
        Text("الدوري المصري الممتاز · ${b.season}", color = ACC, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("#", color = MUTED, fontSize = 11.sp, modifier = Modifier.width(24.dp))
            Text("الفريق", color = MUTED, fontSize = 11.sp, modifier = Modifier.weight(1f))
            listOf("ل", "ف", "ت", "خ", "له", "عليه", "نقاط").forEach {
                Text(it, color = MUTED, fontSize = 10.sp, modifier = Modifier.width(30.dp), textAlign = TextAlign.Center)
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 150.dp)) {
            items(b.rows, key = { it.team }) { r ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp).glass(18)
                    .clickable { onTeam(r.team) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${r.rank}", color = if (r.rank <= 3) ACC else MUTED, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(24.dp))
                    TeamBadge(b.team(r.team).name, b.team(r.team).color, 24)
                    Spacer(Modifier.width(8.dp))
                    Text(b.team(r.team).name, color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    listOf("${r.played}", "${r.win}", "${r.draw}", "${r.loss}", "${r.gf}", "${r.ga}").forEach {
                        Text(it, color = MUTED, fontSize = 11.sp, modifier = Modifier.width(30.dp), textAlign = TextAlign.Center)
                    }
                    Text("${r.points}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.width(30.dp), textAlign = TextAlign.Center)
                }
            }
            if (SC.isNotEmpty()) {
                item { SectionTitle("الهدافون") }
                items(SC.take(10), key = { it.name }) { sc ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp).glass(18).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("${sc.goals}", color = ACC, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.width(28.dp))
                        Text(sc.name, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (sc.team.isNotEmpty()) Text(sc.team, color = MUTED, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun PrayerScreen(act: MainActivity, now: Long) {
    val ctx = LocalContext.current
    var enabled by remember { mutableStateOf(Prayer.enabled(ctx)) }
    var cityIdx by remember { mutableStateOf(Prayer.cityIndex(ctx)) }
    var times by remember { mutableStateOf(Prayer.todayTimes(ctx)) }
    var pick by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    LaunchedEffect(enabled, cityIdx) {
        withContext(Dispatchers.IO) { runCatching { Prayer.refresh(ctx, true) } }
        times = Prayer.todayTimes(ctx)
        Prayer.schedule(ctx)
    }
    Column(Modifier.fillMaxSize()) {
        Text("مواقيت الصلاة", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(16.dp, 10.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).glass(24)
            .clickable { pick = true }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("المدينة", color = MUTED, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text(Prayer.CITIES[cityIdx].first, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        if (times.isEmpty()) {
            Text("جاري تحميل المواقيت…", color = MUTED, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
        } else {
            val nextAt = times.firstOrNull { it.second > now }?.second ?: -1L
            times.forEach { pair ->
                val passed = pair.second <= now
                val isNext = pair.second == nextAt
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp).clip(RoundedCornerShape(14.dp))
                    .background(if (isNext) Color(0xFF16283C) else CARD).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(pair.first, color = if (isNext) Color.White else MUTED, fontSize = 14.sp,
                        fontWeight = if (isNext) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
                    Text(timeLabel(pair.second), color = if (isNext) ACC else if (passed) MUTED else Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("تنبيه الأذان", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("إشعار بوقت كل صلاة، حتى لو التطبيق مقفول", color = MUTED, fontSize = 11.sp)
            }
            IosSwitch(checked = enabled, onChange = { on ->
                if (on && Build.VERSION.SDK_INT >= 33 && !Notify.granted(ctx)) { act.requestPerm(); note = "وافق على إشعارات التطبيق عشان الأذان يوصلك" }
                enabled = on; Prayer.setEnabled(ctx, on); Prayer.schedule(ctx)
            })
        }
        if (note.isNotEmpty()) Text(note, color = ACC, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp))
        Column(Modifier.padding(16.dp)) {
            Text("المواقيت محسوبة بطريقة الهيئة المصرية العامة للمساحة. المصدر: Aladhan.",
                color = MUTED, fontSize = 11.sp)
            Spacer(Modifier.height(4.dp))
            Text("المواقيت تقريبية، ولو لقيت فرق دقايق مع أذان مسجدك اعتمد على المسجد.",
                color = MUTED, fontSize = 11.sp)
        }
        Spacer(Modifier.weight(1f))
        if (pick) {
            AlertDialog(
                onDismissRequest = { pick = false },
                title = { Text("اختار المدينة") },
                text = {
                    LazyColumn(Modifier.heightIn(max = 380.dp)) {
                        items(Prayer.CITIES.size) { i ->
                            Text(Prayer.CITIES[i].first, color = if (i == cityIdx) ACC else Color.White, fontSize = 14.sp,
                                modifier = Modifier.fillMaxWidth().clickable { cityIdx = i; Prayer.setCity(ctx, i); pick = false }.padding(vertical = 10.dp))
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { pick = false }) { Text("إغلاق") } }
            )
        }
    }
}

@Composable
fun NewsScreen(news: List<NewsItem>, onClose: () -> Unit) {
    Column(Modifier.fillMaxSize().background(BG)) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("الأخبار", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text("رجوع", color = ACC, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable { onClose() }.padding(horizontal = 12.dp, vertical = 6.dp))
        }
        if (news.isEmpty()) {
            Text("مفيش أخبار دلوقتي، جرّب تسحب لتحت للتحديث", color = MUTED, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(news) { n ->
                    CardBox {
                        Text(n.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        if (n.body.isNotEmpty()) { Spacer(Modifier.height(4.dp)); Text(n.body, color = MUTED, fontSize = 12.sp) }
                    }
                }
            }
        }
    }
}

@Composable
fun MoreScreen(act: MainActivity, remote: Remote, now: Long, openNews: () -> Unit) {
    val ctx = LocalContext.current
    var matchOn by remember { mutableStateOf(Notify.matchesOn(ctx)) }
    var lead by remember { mutableStateOf(Notify.lead(ctx)) }
    Column(Modifier.fillMaxSize()) {
        Text("المزيد", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(16.dp, 10.dp))
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 150.dp)) {
            item {
                CardBox {
                    Text("تحديث التطبيق", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text("الإصدار الحالي ${BuildConfig.VERSION_NAME}", color = MUTED, fontSize = 12.sp)
                    if (act.updateMsg.isNotEmpty()) Text(act.updateMsg, color = ACC, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { act.checkUpdate(true) }, colors = ButtonDefaults.buttonColors(containerColor = ACC, contentColor = BG)) { Text("تحقق من التحديث") }
                }
            }
            item {
                CardBox {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("تنبيه المباريات", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(3.dp))
                            Text("إشعار قبل بداية المباراة", color = MUTED, fontSize = 11.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        IosSwitch(checked = matchOn, onChange = { matchOn = it; Notify.setMatches(ctx, it) })
                    }
                    if (matchOn) {
                        Spacer(Modifier.height(14.dp))
                        listOf(listOf(15, 30), listOf(60, 120)).forEachIndexed { rowIndex, pair ->
                            if (rowIndex > 0) Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pair.forEach { m ->
                                    val on = lead == m
                                    Box(Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(13.dp))
                                        .background(if (on) ACC else Color(0x1FFFFFFF))
                                        .clickable { lead = m; Notify.setLead(ctx, m) },
                                        contentAlignment = Alignment.Center) {
                                        Text("قبلها $m د", color = if (on) BG else Color.White, fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item {
                val scope = rememberCoroutineScope()
                var bal by remember { mutableStateOf(Api.balance(ctx)) }
                var freeUntil by remember { mutableStateOf(Api.adFreeUntil(ctx)) }
                var trial by remember { mutableStateOf(Api.trialUsed(ctx)) }
                var note by remember { mutableStateOf("") }
                LaunchedEffect(Unit) {
                    withContext(Dispatchers.IO) { runCatching { Api.ensureUser(ctx); Api.credit(ctx, "daily_open", Api.cairoDay()); Api.refresh(ctx) } }
                    bal = Api.balance(ctx); freeUntil = Api.adFreeUntil(ctx); trial = Api.trialUsed(ctx)
                }
                val nowMs = System.currentTimeMillis()
                val blocking = freeUntil > nowMs
                CardBox {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("مانع الإعلانات", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(3.dp))
                            Text(
                                if (blocking) "الإعلانات مقفولة لحد " + dayLabel(freeUntil)
                                else if (trial) "الإعلانات شغالة. النقاط بتشيلها."
                                else "اقفله مجانًا ٧ أيام.",
                                color = if (blocking) ACC else MUTED, fontSize = 11.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        IosSwitch(checked = blocking, onChange = { want ->
                            if (!want) { Api.stopAdFree(ctx); freeUntil = 0L; note = "" }
                            else if (!trial) { Api.startTrial(ctx); freeUntil = Api.adFreeUntil(ctx); trial = true; note = "" }
                            else if (bal >= 1000) {
                                scope.launch {
                                    withContext(Dispatchers.IO) { runCatching { Api.redeem(ctx, "7") } }
                                    bal = Api.balance(ctx); freeUntil = Api.adFreeUntil(ctx)
                                    if (freeUntil <= System.currentTimeMillis()) note = "مش عارف أشحنه دلوقتي، جرّب تاني."
                                }
                            } else note = "التجربة المجانية خلصت. محتاج ١٠٠٠ نقطة."
                        })
                    }
                    if (note.isNotEmpty()) Text(note, color = ACC, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
                    Spacer(Modifier.height(10.dp))
                    Text(if (bal < 0) "بنحسب رصيدك..." else "$bal نقطة", color = ACC, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("7" to "١٠٠٠ نقطة = ٧ أيام", "30" to "٣٠٠٠ نقطة = ٣٠ يوم").forEach { pair ->
                            val cost = if (pair.first == "7") 1000 else 3000
                            val on = bal >= cost
                            Text(pair.second, color = if (on) BG else MUTED, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(RoundedCornerShape(14.dp))
                                    .background(if (on) ACC else Color(0x1FFFFFFF))
                                    .clickable(enabled = on) {
                                        scope.launch {
                                            withContext(Dispatchers.IO) { runCatching { Api.redeem(ctx, pair.first) } }
                                            bal = Api.balance(ctx); freeUntil = Api.adFreeUntil(ctx)
                                        }
                                    }.padding(horizontal = 10.dp, vertical = 7.dp))
                        }
                    }
                }
            }
            item {
                CardBox(Modifier.clickable { openNews() }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("الأخبار", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(if (remote.news.isEmpty()) "مفيش أخبار دلوقتي" else "آخر ${remote.news.size} خبر", color = MUTED, fontSize = 11.sp)
                        }
                        Text("افتح", color = ACC, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            item {
                CardBox {
                    Text("مشاركة التطبيق", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth()
                        .clickable { act.share("King TV - كورة وأفلام ومسلسلات وقنوات: https://kingkora-app.pages.dev") }.padding(vertical = 6.dp))
                    Text("الموقع", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth()
                        .clickable { act.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://kingkora-app.pages.dev"))) }.padding(vertical = 6.dp))
                    Text("إشعار تجريبي", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth()
                        .clickable { Notify.test(ctx) }.padding(vertical = 6.dp))
                }
            }
            item {
                CardBox {
                    Text("عن التطبيق", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text("King TV: كورة وأفلام ومسلسلات وقنوات. قسم الكورة غير رسمي وغير تابع للاتحاد المصري لكرة القدم أو لأي نادي، والأفلام والمسلسلات والقنوات بتتفتح من مصادرها الرسمية.",
                        color = MUTED, fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    Text("بيانات المباريات: TheSportsDB · مواقيت الصلاة: Aladhan", color = MUTED, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
fun AppRoot(act: MainActivity) {
    val ctx = LocalContext.current
    var ball by remember { mutableStateOf(BallRepo.best(ctx)) }
    var remote by remember { mutableStateOf(Remote.cached()) }
    var err by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf("home") }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var reload by remember { mutableStateOf(0) }
    var confirmExit by remember { mutableStateOf(false) }
    var openFx by remember { mutableStateOf<Fx?>(null) }
    var openRs by remember { mutableStateOf<Rs?>(null) }
    var prayerNext by remember { mutableStateOf(Prayer.next(ctx)) }
    var openTeam by remember { mutableStateOf<String?>(null) }
    var newsOpen by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<MediaItem?>(null) }
    var playing by remember { mutableStateOf<Pair<String, String>?>(null) }
    var mini by remember { mutableStateOf<Pair<String, String>?>(null) }
    // One ExoPlayer for the whole app: the full-screen player and the small window share it.
    val exo = remember { ExoPlayer.Builder(act.applicationContext).build() }
    DisposableEffect(Unit) { onDispose { runCatching { exo.release() } } }
    var ytPlay by remember { mutableStateOf<MediaItem?>(null) }
    var bannerUrl by remember { mutableStateOf("") }
    // A web page source (embed host, watch page) opens in the web player, never in the ExoPlayer.
    var webPlay by remember { mutableStateOf<Pair<String, String>?>(null) }
    // Test hook: `adb shell am start ... --es ytTest <videoId>` opens the YouTube player directly, so
    // the player can be checked on the emulator without putting a YouTube row in the public catalog.
    LaunchedEffect(Unit) {
        act.intent?.getStringExtra("ytTest")?.takeIf { it.isNotBlank() }?.let { id ->
            ytPlay = MediaItem(title = "اختبار مشغل يوتيوب", yt = id)
        }
    }

    LaunchedEffect(reload, RELOAD, Net.online) {
        if (!Net.online) { err = ball == null; return@LaunchedEffect }
        var n = 0
        while (true) {
            val started = System.currentTimeMillis()
            val r = withContext(Dispatchers.IO) { runCatching { Remote.fetch() }.getOrNull() }
            val b = withContext(Dispatchers.IO) { runCatching { BallRepo.load(ctx) }.getOrNull() }
            val ch = withContext(Dispatchers.IO) { runCatching { Channels.fetch(ctx) }.getOrNull() }
            val sc = withContext(Dispatchers.IO) { runCatching { Scorers.fetch(ctx) }.getOrNull() }
            val nw = withContext(Dispatchers.IO) { runCatching { loadNews() }.getOrNull() }
            val md = withContext(Dispatchers.IO) { runCatching { loadMedia() }.getOrNull() }
            withContext(Dispatchers.IO) { runCatching { Api.refresh(ctx) } }
            if (r != null) remote = r.copy(news = nw ?: r.news, media = md ?: r.media)
            if (ch != null) CH = ch
            if (sc != null && sc.isNotEmpty()) SC = sc
            if (b != null) { ball = b; err = false } else if (ball == null) err = true
            withContext(Dispatchers.IO) { runCatching { Prayer.refresh(ctx) } }
            prayerNext = Prayer.next(ctx)
            if (n % 5 == 0 && act.update == null && act.dlProgress == null) act.checkUpdate(false)
            n++
            // A kick-off within three hours either way is worth a fast poll; otherwise ten minutes is plenty.
            val soon = System.currentTimeMillis()
            val nearKickOff = ball?.fixtures?.any { it.ts > soon - 3 * 3600_000L && it.ts < soon + 3 * 3600_000L } == true
            val wait = if (nearKickOff) 120_000L else 600_000L
            delay((wait - (System.currentTimeMillis() - started)).coerceAtLeast(20_000L))
        }
    }
    LaunchedEffect(Unit) {
        CH = Channels.best(ctx)
        SC = Scorers.best(ctx)
    }
    LaunchedEffect(Unit) {
        while (true) { now = System.currentTimeMillis(); delay(20_000) }
    }
    LaunchedEffect(tab) { prayerNext = Prayer.next(ctx) }
    LaunchedEffect(act.resumeTick) { if (act.resumeTick > 1) reload++ }
    ACC = try { Color(android.graphics.Color.parseColor(remote.accent)) } catch (e: Exception) { Color(0xFF22C55E) }

    BackHandler(enabled = true) {
        when {
            ytPlay != null -> ytPlay = null
            playing != null -> playing = null
            detail != null -> detail = null
            newsOpen -> newsOpen = false
            openFx != null -> openFx = null
            openRs != null -> openRs = null
            openTeam != null -> openTeam = null
            tab != "home" -> tab = "home"
            else -> confirmExit = true
        }
    }

    REDUCE = remember {
        try { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f } catch (e: Exception) { false }
    }
    var splash by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(if (REDUCE) 260L else 900L); splash = false }
    var introAdDone by remember { mutableStateOf(false) }
    LaunchedEffect(ball) {
        if (ball != null && !introAdDone) {
            introAdDone = true
            delay(1_200L)
            Ads.beforeContent(act) { }
        }
    }
    val hap = LocalHapticFeedback.current
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (!Net.online || err) Text(if (!Net.online) "لا يوجد اتصال. بنعرض آخر بيانات محفوظة" else "تعذر تحديث البيانات، بنعيد المحاولة",
                color = Color.White, fontSize = 12.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().background(Color(0xFFB45309)).padding(vertical = 5.dp))
            Box(Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = {
                        val order = listOf("home", "movies", "series", "channels", "more")
                        val dir = if (order.indexOf(targetState) > order.indexOf(initialState)) 1 else -1
                        val sp = spring<IntOffset>(dampingRatio = 0.9f, stiffness = 780f)
                        (fadeIn(tween(210)) + slideInHorizontally(sp) { w -> dir * (w / 12) })
                            .togetherWith(fadeOut(tween(150)) + slideOutHorizontally(sp) { w -> -dir * (w / 24) })
                    },
                    label = "tab"
                ) { t ->
                    when (t) {
                        "home" -> HomeScreen(ball, now, prayerNext, remote, { tab = it }, { openFx = it }, { bannerUrl = it })
                        "matches" -> MatchesScreen(ball, now, { openFx = it }, { openRs = it }) { reload++ }
                        "table" -> TableScreen(ball) { openTeam = it }
                        "prayer" -> PrayerScreen(act, now)
                        "movies", "series", "channels" -> CatalogScreen(t, remote.media, { mi ->
                            detail = mi
                        }) { tab = it }
                        else -> MoreScreen(act, remote, now) { newsOpen = true }
                    }
                }
            }
        }
        Box(Modifier.fillMaxSize()) {
            val adBanner = remember { Ads.bannerView(act) }
            if (adBanner != null) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .padding(horizontal = 12.dp).padding(bottom = 84.dp).height(50.dp)) {
                AndroidView(factory = { adBanner }, modifier = Modifier.fillMaxSize())
            }
            // Floating rounded bar: it sits off the bottom edge with a curve and a soft shadow,
            // instead of a flat strip glued to the screen edge.
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(bottom = 10.dp)
                .height(74.dp)
                .shadow(16.dp, RoundedCornerShape(26.dp), clip = false)
                .clip(RoundedCornerShape(26.dp))
                .background(Color(0xFF101915))
                .border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(26.dp))
                .padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            val tabs = listOf(
                Triple("home", "الرئيسية", Icons.Filled.Home),
                Triple("movies", "الأفلام", Icons.Filled.PlayArrow),
                Triple("series", "المسلسلات", Icons.Filled.List),
                Triple("channels", "القنوات", Icons.Filled.MoreVert),
                Triple("more", "المزيد", Icons.Filled.MoreVert)
            )
            tabs.forEach { t ->
                val id = t.first
                val on = tab == id || (id == "home" && (tab == "matches" || tab == "table" || tab == "prayer"))
                Column(Modifier.weight(1f).padding(horizontal = 2.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (on) Color(0x1F22C55E) else Color.Transparent)
                    .clickable { if (tab != id) { hap.performHapticFeedback(HapticFeedbackType.TextHandleMove); tab = id } }
                    .padding(vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    if (id == "prayer") CrescentIcon(if (on) ACC else IOS_GRAY, 22)
                    else if (id == "channels") TvIcon(if (on) ACC else IOS_GRAY, 22)
                    else Icon(t.third, contentDescription = t.second, tint = if (on) ACC else IOS_GRAY, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.height(4.dp))
                    Text(t.second, color = if (on) ACC else IOS_GRAY, fontSize = 10.sp,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, textAlign = TextAlign.Center)
                }
            }
            }
        }
        }
    }

    if (newsOpen) NewsScreen(remote.news) { newsOpen = false }

    // Detail page, then the player. The ad gate runs on the play tap and never blocks: if no ad
    // answers within a few seconds the stream starts anyway.
    detail?.let { d ->
        DetailScreen(d, onPlay = { mi, url ->
            // YouTube titles keep YouTube's own player: no ad gate of ours runs on them.
            if (mi.yt.isNotEmpty()) ytPlay = mi
            else if (url.isNotEmpty()) {
                if (isDirectMedia(url)) Ads.beforeContent(act) { playing = url to mi.title }
                else webPlay = url to mi.title
            }
        }, onBack = { detail = null },
            siblings = (remote.media.movies + remote.media.series)
                .filter { it.id != d.id && it.genres.any { g -> d.genres.contains(g) } }.take(12),
            more = (remote.media.movies + remote.media.series)
                .filter { it.id != d.id && it.year == d.year }.take(12),
            onOpen = { detail = it })
    }
    playing?.let { (url, title) ->
        PlayerScreen(url, title, shared = exo, onBack = { playing = null },
            onMinimize = { mini = url to title; playing = null },
            onFallback = { u -> webPlay = u to title; playing = null })
    }
    mini?.let { (url, title) ->
        MiniPlayer(title, exo, onExpand = { playing = url to title; mini = null },
            onClose = { mini = null; runCatching { exo.pause() } })
    }
    if (bannerUrl.isNotEmpty()) WebPlayerScreen("", "إعلان", { bannerUrl = "" }, directUrl = bannerUrl)
    webPlay?.let { (u, t) -> WebPlayerScreen("", t, onBack = { webPlay = null }, directUrl = u) }
    ytPlay?.let { m -> WebPlayerScreen(m.yt, m.title, onBack = { ytPlay = null }) }

    AnimatedVisibility(visible = splash, enter = EnterTransition.None, exit = fadeOut(tween(300))) {
        SplashScreen()
    }

    openFx?.let { fx ->
        val b = ball
        AlertDialog(
            onDismissRequest = { openFx = null },
            title = { Text(if (b == null) "مباراة" else b.team(fx.home).name + " × " + b.team(fx.away).name, fontSize = 16.sp) },
            text = {
                Column {
                    Text("الجولة ${fx.round}", color = MUTED, fontSize = 12.sp)
                    Text(dayLabel(fx.ts) + " - " + timeLabel(fx.ts), color = MUTED, fontSize = 12.sp)
                    Text("التوقيت بتوقيت القاهرة", color = MUTED, fontSize = 11.sp)
                    if (fx.venue.isNotEmpty()) Text(fx.venue, color = MUTED, fontSize = 12.sp)
                    ChannelLine(fx.id, fx.home, fx.away, 12)
                }
            },
            confirmButton = { TextButton(onClick = { openFx = null }) { Text("تمام", color = ACC) } }
        )
    }
    openRs?.let { r ->
        val b = ball
        AlertDialog(
            onDismissRequest = { openRs = null },
            title = { Text(if (b == null) "نتيجة" else b.team(r.home).name + " " + r.hs + " - " + r.aws + " " + b.team(r.away).name, fontSize = 15.sp) },
            text = { Text("الجولة ${r.round} - " + dayLabel(r.ts), color = MUTED, fontSize = 12.sp) },
            confirmButton = { TextButton(onClick = { openRs = null }) { Text("تمام", color = ACC) } }
        )
    }
    openTeam?.let { name ->
        val b = ball
        if (b != null) TeamSheet(b, name) { openTeam = null } else openTeam = null
    }
    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("تقفل King TV؟") },
            text = { Text("اضغط خروج عشان تقفل التطبيق.") },
            confirmButton = { TextButton(onClick = { confirmExit = false; act.finish() }) { Text("خروج", color = ACC) } },
            dismissButton = { TextButton(onClick = { confirmExit = false }) { Text("خليك", color = MUTED) } }
        )
    }
}

/** Everything the feed knows about one club: table row, home/away split, form, and its matches. */
@Composable
fun TeamSheet(b: Ball, name: String, onClose: () -> Unit) {
    val t = b.team(name)
    val row = b.rows.firstOrNull { it.team == name }
    val mine = b.results.filter { it.home == name || it.away == name }
    val upcoming = b.fixtures.filter { it.home == name || it.away == name }

    fun record(list: List<Rs>): Triple<Int, Int, Int> {
        var w = 0; var d = 0; var l = 0
        list.forEach { r ->
            val h = r.home == name
            val gf = if (h) r.hs else r.aws
            val ga = if (h) r.aws else r.hs
            if (gf > ga) w++ else if (gf == ga) d++ else l++
        }
        return Triple(w, d, l)
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TeamBadge(t.name, t.color, 36)
                Spacer(Modifier.width(10.dp))
                Text(t.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
        },
        text = {
            Column(Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState())) {
                if (row != null) {
                    Text("المركز ${row.rank} · ${row.points} نقطة من ${row.played} ماتش", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text("فوز ${row.win} · تعادل ${row.draw} · خسارة ${row.loss}", color = MUTED, fontSize = 12.sp)
                    Text("سجل ${row.gf} · دخل عليه ${row.ga} · الفارق ${row.gd}", color = MUTED, fontSize = 12.sp)
                    val home = mine.filter { it.home == name }
                    val away = mine.filter { it.away == name }
                    val (hw, hd, hl) = record(home)
                    val (aw, ad, al) = record(away)
                    Spacer(Modifier.height(6.dp))
                    Text("على أرضه: ${home.size} ماتش · $hw فوز · $hd تعادل · $hl خسارة", color = MUTED, fontSize = 12.sp)
                    Text("بره أرضه: ${away.size} ماتش · $aw فوز · $ad تعادل · $al خسارة", color = MUTED, fontSize = 12.sp)
                    val form = mine.sortedByDescending { it.ts }.take(5).map { r ->
                        val h = r.home == name
                        val gf = if (h) r.hs else r.aws
                        val ga = if (h) r.aws else r.hs
                        if (gf > ga) "ف" else if (gf == ga) "ت" else "خ"
                    }
                    if (form.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text("آخر ٥ ماتشات: " + form.joinToString(" "), color = ACC, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Text("مفيش جدول للفريق ده لسه", color = MUTED, fontSize = 12.sp)
                }
                if (upcoming.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text("الماتشات الجاية", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    upcoming.take(4).forEach { fx ->
                        val other = if (fx.home == name) fx.away else fx.home
                        val where = if (fx.home == name) "ضد" else "بره"
                        Text("$where ${b.team(other).name} · ${shortDay(fx.ts)} · ${timeLabel(fx.ts)}", color = MUTED, fontSize = 12.sp)
                    }
                }
                if (mine.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text("آخر النتائج", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    mine.sortedByDescending { it.ts }.take(5).forEach { r ->
                        Text("${b.team(r.home).name} ${r.hs} - ${r.aws} ${b.team(r.away).name} · ${shortDay(r.ts)}", color = MUTED, fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("تمام", color = ACC) } }
    )
}

/** Numbers roll up once when they first appear (skipped when the system asks for less motion). */
@Composable
fun countUp(target: Int): Int {
    val v = remember { Animatable(0f) }
    LaunchedEffect(target) {
        if (REDUCE) v.snapTo(target.toFloat())
        else v.animateTo(target.toFloat(), tween(700, easing = FastOutSlowInEasing))
    }
    return v.value.roundToInt()
}

/** Entrance reveal shared by a screen: items fade+rise in sequence, later ones are already settled. */
@Composable
fun Reveal(progress: Float, index: Int, content: @Composable () -> Unit) {
    val start = index * 0.07f
    val p = ((progress - start) / 0.55f).coerceIn(0f, 1f)
    val eased = 1f - (1f - p) * (1f - p)
    Box(Modifier.graphicsLayer {
        alpha = if (REDUCE) 1f else eased
        translationY = if (REDUCE) 0f else (1f - eased) * 26f
    }) { content() }
}

/** Logo reveal: scale + fade with a single light sweep. Total on screen under 1.2s. */
@Composable
fun SplashScreen() {
    val a = remember { Animatable(0f) }
    val sc = remember { Animatable(0.80f) }
    val sweep = remember { Animatable(-0.6f) }
    LaunchedEffect(Unit) {
        if (REDUCE) { a.snapTo(1f); sc.snapTo(1f); sweep.snapTo(1f) } else {
            launch { sc.animateTo(1f, spring(dampingRatio = 0.68f, stiffness = 300f)) }
            a.animateTo(1f, tween(340))
            sweep.animateTo(1f, tween(620, easing = LinearOutSlowInEasing))
        }
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF05070A)), contentAlignment = Alignment.Center) {
        Box(Modifier.size(132.dp).graphicsLayer { alpha = a.value; scaleX = sc.value; scaleY = sc.value },
            contentAlignment = Alignment.Center) {
            Image(painter = painterResource(R.mipmap.ic_launcher), contentDescription = null,
                modifier = Modifier.size(112.dp).clip(RoundedCornerShape(28.dp)))
            if (!REDUCE) {
                Box(Modifier.fillMaxSize().clip(RoundedCornerShape(28.dp)).background(
                    Brush.linearGradient(listOf(Color(0x00FFFFFF), Color(0x33FFFFFF), Color(0x00FFFFFF)),
                        start = Offset(sweep.value * 320f, 0f), end = Offset(sweep.value * 320f + 140f, 140f))))
            }
        }
        Text("King TV", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.Center).graphicsLayer { alpha = a.value; translationY = 96f * sc.value })
    }
}

/** Opens a film, series or channel at its own source in the browser. Nothing is re-hosted here. */
fun openUrl(act: android.app.Activity, url: String) {
    try { act.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) {}
}

@Composable
fun TvIcon(tint: Color, size: Int = 22) {
    Canvas(Modifier.size(size.dp)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.09f
        drawRoundRect(color = tint, topLeft = Offset(w * 0.06f, h * 0.24f),
            size = androidx.compose.ui.geometry.Size(w * 0.88f, h * 0.56f),
            cornerRadius = CornerRadius(w * 0.15f, w * 0.15f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = sw))
        drawLine(color = tint, start = Offset(w * 0.32f, h * 0.10f), end = Offset(w * 0.68f, h * 0.10f), strokeWidth = sw)
        drawLine(color = tint, start = Offset(w * 0.36f, h * 0.86f), end = Offset(w * 0.64f, h * 0.86f), strokeWidth = sw)
    }
}

/** One list screen for films, series and channels: same shape, different source. */
@Composable
fun MediaScreen(title: String, sub: String, items: List<MediaItem>, empty: String, onOpen: (String) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Text(title, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(16.dp, 10.dp))
        Text(sub, color = MUTED, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 0.dp))
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 10.dp, bottom = 172.dp)) {
            if (items.isEmpty()) {
                item {
                    CardBox {
                        Text("لسه فاضي", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text(empty, color = MUTED, fontSize = 12.sp)
                    }
                }
            } else {
                items(items) { mi ->
                    CardBox(Modifier.clickable { onOpen(mi.url) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(mi.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                if (mi.sub.isNotEmpty()) { Spacer(Modifier.height(3.dp)); Text(mi.sub, color = MUTED, fontSize = 11.sp) }
                            }
                            Spacer(Modifier.width(10.dp))
                            Text("افتح", color = ACC, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
