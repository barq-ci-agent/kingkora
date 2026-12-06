package com.kingkora.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.clickable

val PALETTE = listOf(Color(0xFF1E3A5F), Color(0xFF3B1E5F), Color(0xFF1F4E3D), Color(0xFF5F1E2A), Color(0xFF4A3B12), Color(0xFF133B4A))

@Composable
fun EmptyBox(title: String, sub: String) {
    Column(Modifier.fillMaxWidth().padding(24.dp).clip(RoundedCornerShape(18.dp)).background(CARD).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("\uD83C\uDFAC", fontSize = 30.sp)
        Spacer(Modifier.height(10.dp))
        Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, textAlign = TextAlign.Center)
        if (sub.isNotEmpty()) Text(sub, color = MUTED, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
fun PosterCard(it: MediaItem, open: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF141C2B)).clickable { open() }) {
        var bad by remember(it.poster) { mutableStateOf(false) }
        val h = it.title.fold(7) { a, c -> (a * 31 + c.code) % 997 }
        val grad = Brush.verticalGradient(listOf(PALETTE[h % PALETTE.size], PALETTE[(h / 7) % PALETTE.size]))
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).background(if (it.poster.isNotEmpty() && !bad) Color(0xFF1B2434) else Color.Transparent)) {
            if (it.poster.isNotEmpty() && !bad) AsyncImage(model = it.poster, contentDescription = it.title, contentScale = ContentScale.Crop, onError = { bad = true }, modifier = Modifier.fillMaxSize())
            else {
                Box(Modifier.fillMaxSize().background(grad))
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("\u25B6", color = Color.White.copy(alpha = 0.85f), fontSize = 26.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(it.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                        maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 10.dp))
                }
            }
            if (it.cat.isNotEmpty()) Text(it.cat, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(8.dp).clip(RoundedCornerShape(8.dp)).background(ACC.copy(alpha = 0.92f)).padding(horizontal = 7.dp, vertical = 3.dp))
        }
        Text(it.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(10.dp, 8.dp, 10.dp, 10.dp))
    }
}

@Composable
fun PosterGrid(list: List<MediaItem>, open: (MediaItem) -> Unit) {
    LaunchedEffect(list) { list.take(6).forEach { it.servers.firstOrNull()?.url?.let { u -> Warmup.hit(u) } } }
    list.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { it2 -> Box(Modifier.weight(1f)) { PosterCard(it2) { open(it2) } } }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** WebView player for panel items whose servers are web pages rather than stream files. */
@Composable
fun WebPlayer(ctx: android.content.Context, url: String, modifier: Modifier) {
    androidx.compose.ui.viewinterop.AndroidView(modifier = modifier, factory = {
        android.webkit.WebView(it).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            webChromeClient = object : android.webkit.WebChromeClient() {
                override fun onShowCustomView(view: android.view.View?, cb: android.webkit.WebChromeClient.CustomViewCallback?) {
                    if (view != null && cb != null) (ctx as? MainActivity)?.showFs(view, cb)
                }
                override fun onHideCustomView() { (ctx as? MainActivity)?.hideFs() }
            }
            webViewClient = android.webkit.WebViewClient()
            loadUrl(url)
        }
    })
}

@Composable
fun ShellHome(act: MainActivity, sections: List<MediaSection>, rm: Remote, matches: List<Match>?, openSection: (MediaSection) -> Unit, openItem: (MediaItem) -> Unit, goM: () -> Unit, openUrl: (String) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Header(rm.t("app_title", "كينج كورة"))
        LazyColumn(Modifier.weight(1f)) {
            if (rm.notice.isNotEmpty()) item { Text(rm.notice, color = Color.White, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().padding(12.dp, 8.dp, 12.dp, 0.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF1A2A22)).padding(12.dp)) }
            if (rm.bannerText.isNotEmpty()) item { Text(rm.bannerText, color = BG, fontWeight = FontWeight.Bold, fontSize = 14.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(12.dp, 8.dp, 12.dp, 0.dp).clip(RoundedCornerShape(12.dp)).background(ACC).clickable { if (rm.bannerUrl.isNotEmpty()) openUrl(rm.bannerUrl) }.padding(14.dp)) }
            item { Hero(matches?.firstOrNull { it.state == "in" } ?: matches?.firstOrNull { it.state == "pre" }, rm.t("app_title", "كينج كورة")) }
            if (sections.isEmpty()) {
                item { EmptyBox("مفيش محتوى لسه", "ضيف الأفلام والمسلسلات والقنوات من لوحة التحكم وهتظهر هنا تلقائيًا") }
            }
            sections.forEach { sec ->
                item {
                    SectionTitle(sec.title) { openSection(sec) }
                    val live = sec.items.filter { it.servers.isNotEmpty() }
                    if (live.isEmpty()) EmptyBox("القسم فاضي", "أضف عناصر من لوحة التحكم")
                    else PosterGrid(live.take(9)) { openItem(it) }
                }
            }
            item { Spacer(Modifier.height(14.dp)) }
        }
    }
}

@Composable
fun SectionScreen(sec: MediaSection, openItem: (MediaItem) -> Unit, back: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        TopBar(sec.title, back)
        if (sec.items.isEmpty()) EmptyBox("القسم فاضي", "أضف عناصر من لوحة التحكم")
        else LazyColumn(Modifier.weight(1f)) {
            item { PosterGrid(sec.items) { openItem(it) } }
            item { Spacer(Modifier.height(14.dp)) }
        }
    }
}

/** One player for everything: ExoPlayer for hls/mp4, WebView for web servers, switch or auto-fallback without leaving. */
@Composable
fun PlayerScreen(act: MainActivity, title: String, servers: List<MediaServer>, desc: String, back: () -> Unit) {
    LaunchedEffect(Unit) { Ads.onPlayerOpened() }
    if (servers.isEmpty()) {
        Column(Modifier.fillMaxSize()) { TopBar(title, back); EmptyBox("مفيش سيرفرات", "أضف سيرفرات للعنصر من لوحة التحكم") }
        return
    }
    var sel by remember { mutableStateOf(0) }
    var full by remember { mutableStateOf(false) }
    var retry by remember { mutableStateOf(0) }
    var trying by remember { mutableStateOf("") }
    val s = servers[sel.coerceIn(0, servers.lastIndex)]
    val native = s.type == "hls" || s.type == "mp4"
    BackHandler(enabled = full) { full = false; act.setFull(false) }
    DisposableEffect(Unit) { onDispose { act.setFull(false) } }
    if (full && native) {
        NativePlayer(act, s.url, true, { full = it; act.setFull(it) }, Modifier.fillMaxSize(), null)
        return
    }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Column(Modifier.fillMaxSize().background(BG)) {
        TopBar(title, back)
        if (native) {
            key(retry, s.url) {
                NativePlayer(act, s.url, false, { full = it; act.setFull(it) }, Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                    { if (sel < servers.lastIndex) { trying = "تعذر ${s.name}، بنجرب ${servers[sel + 1].name}…"; sel++ } else trying = "كل السيرفرات لا تعمل الآن" },
                    { trying = "" })
            }
        } else {
            key(s.url) { WebPlayer(ctx, s.url, Modifier.fillMaxWidth().aspectRatio(16f / 9f)) }
        }
        if (trying.isNotEmpty()) Text(trying, color = Color(0xFFFBBF24), fontSize = 12.sp, modifier = Modifier.padding(16.dp, 8.dp, 16.dp, 0.dp))
        Text("السيرفرات", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(servers.size) { i ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clip(RoundedCornerShape(14.dp))
                    .background(if (i == sel) ACC.copy(alpha = 0.18f) else CARD)
                    .border(if (i == sel) 2.dp else 1.dp, if (i == sel) ACC else Color(0x40FFFFFF), RoundedCornerShape(14.dp))
                    .clickable { sel = i; trying = "" }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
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
        if (desc.isNotEmpty()) Text(desc, color = MUTED, fontSize = 12.sp, modifier = Modifier.padding(16.dp))
        AdSlot("player_banner")
    }
}

@Composable
fun ShellSearch(sections: List<MediaSection>, matches: List<Match>?, openItem: (MediaItem) -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    val qq = q.trim()
    val items = if (qq.isEmpty()) emptyList() else sections.flatMap { it.items }.filter { it.title.contains(qq, true) || it.cat.contains(qq, true) }
    val ms = if (qq.length < 2) emptyList() else (matches ?: emptyList()).filter { it.home.contains(qq, true) || it.away.contains(qq, true) || it.league.contains(qq, true) }.take(30)
    Column(Modifier.fillMaxSize()) {
        Header("البحث")
        OutlinedTextField(value = q, onValueChange = { q = it }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(12.dp),
            placeholder = { Text("ابحث عن فيلم أو مسلسل أو قناة أو فريق") },
            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = ACC, unfocusedBorderColor = Color(0x33FFFFFF), cursorColor = ACC))
        LazyColumn(Modifier.weight(1f)) {
            if (qq.isEmpty()) item { Text("اكتب حرفين على الأقل", color = MUTED, modifier = Modifier.padding(16.dp)) }
            else if (items.isEmpty() && ms.isEmpty()) item { Text("لا توجد نتائج", color = MUTED, modifier = Modifier.padding(16.dp)) }
            if (items.isNotEmpty()) { item { SectionTitle("محتوى") }; item { PosterGrid(items.take(12)) { openItem(it) } } }
            if (ms.isNotEmpty()) { item { SectionTitle("مباريات") }; items(ms) { MatchCard(it) } }
        }
    }
}
