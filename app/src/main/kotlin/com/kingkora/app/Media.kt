package com.kingkora.app

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem as M3Item
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val MDARK = Color(0xFF0B0E13)
private val MCARD = Color(0xFF151A23)

/** Small memory cache for posters: the grid re-uses the same 150 images while scrolling. */
object Posters {
    private val cache = object : android.util.LruCache<String, Bitmap>(60) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }
    fun cached(url: String): Bitmap? = cache.get(url)
    suspend fun load(url: String): Bitmap? = withContext(Dispatchers.IO) {
        cached(url)?.let { return@withContext it }
        try {
            val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
            c.connectTimeout = 8000
            c.readTimeout = 12000
            c.setRequestProperty("User-Agent", "KingKora/3.2 (Android)")
            c.inputStream.use { s ->
                val opts = BitmapFactory.Options()
                opts.inSampleSize = 1
                BitmapFactory.decodeStream(s, null, opts)?.also { cache.put(url, it) }
            }
        } catch (e: Throwable) { null }
    }
}

/** One poster tile: the artwork, an optional rating badge, and the title underneath. */
@Composable
fun PosterCard(item: MediaItem, onOpen: (MediaItem) -> Unit, showSub: Boolean = true) {
    val bmp = remember(item.poster) { Posters.cached(item.poster) }
    var img by remember(item.poster) { mutableStateOf(bmp) }
    LaunchedEffect(item.poster) {
        if (img == null && item.poster.isNotEmpty()) img = Posters.load(item.poster)
    }
    Column(Modifier.clickable { onOpen(item) }) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(12.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF232A36), Color(0xFF10141B))))
                .border(1.dp, Color(0x1AFFFFFF), RoundedCornerShape(12.dp))
        ) {
            val b = img
            if (b != null) {
                Image(bitmap = b.asImageBitmap(), contentDescription = item.title,
                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Text(item.title, color = Color(0xB3FFFFFF), fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.Center).padding(8.dp))
            }
            if (item.rating > 0) {
                Row(Modifier.align(Alignment.TopEnd).padding(5.dp)
                    .background(Color(0xE6F5C518), RoundedCornerShape(5.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("★", color = Color(0xFF111111), fontSize = 9.sp)
                    Text(" ${String.format(java.util.Locale.US, "%.1f", item.rating)}", color = Color(0xFF111111),
                        fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(item.title, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 13.sp)
        if (showSub && item.meta().isNotEmpty()) {
            Text(item.meta(), color = MUTED, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A rounded pill used for the genre, year and sort bars. */
@Composable
fun Chip(text: String, on: Boolean, onClick: () -> Unit) {
    Box(Modifier.padding(end = 8.dp)
        .clip(RoundedCornerShape(20.dp))
        .background(if (on) ACC else Color(0xFF1B212B))
        .border(1.dp, if (on) ACC else Color(0x14FFFFFF), RoundedCornerShape(20.dp))
        .clickable { onClick() }
        .padding(horizontal = 13.dp, vertical = 7.dp)) {
        Text(text, color = if (on) Color(0xFF06120A) else Color(0xFFCBD5E1), fontSize = 12.sp,
            fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
    }
}

/** The top tab row: films, series, channels. */
@Composable
fun MediaTabs(kind: String, onPick: (String) -> Unit) {
    val tabs = listOf("movies" to "أفلام", "series" to "مسلسلات", "channels" to "قنوات")
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.Center) {
        tabs.forEach { (id, label) ->
            val on = kind == id
            Column(Modifier.weight(1f).clickable { onPick(id) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(label, color = if (on) Color.White else IOS_GRAY, fontSize = 15.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.padding(vertical = 9.dp))
                Box(Modifier.height(3.dp).width(if (on) 46.dp else 0.dp)
                    .clip(RoundedCornerShape(2.dp)).background(if (on) ACC else Color.Transparent))
            }
        }
    }
}

/** Films / series / channels: the same screen shape, driven by media.json. */
@Composable
fun CatalogScreen(kind: String, media: Media, onOpen: (MediaItem) -> Unit, onPickTab: (String) -> Unit) {
    var searching by remember(kind) { mutableStateOf(false) }
    var genre by remember(kind) { mutableStateOf("الكل") }
    var year by remember(kind) { mutableStateOf(0) }
    var sort by remember(kind) { mutableStateOf("الأحدث") }
    val all = when (kind) { "series" -> media.series; "channels" -> media.channels; else -> media.movies }
    val genres = remember(all) { all.flatMap { it.genres }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key } }
    val years = remember(all) { all.map { it.year }.filter { it > 0 }.distinct().sortedDescending() }
    val shown = remember(all, genre, year, sort) {
        all.filter { (genre == "الكل" || it.genres.contains(genre)) && (year == 0 || it.year == year) }
            .let { if (sort == "تقييم عالي") it.sortedByDescending { m -> m.rating } else it.sortedByDescending { m -> m.year } }
    }
    // The "for you" row: the best rated titles, or the newest when no ratings are published yet.
    val featured = remember(all) {
        val rated = all.filter { it.rating > 0 }.sortedByDescending { it.rating }
        (if (rated.isNotEmpty()) rated else all.sortedByDescending { it.year }).take(12)
    }

    if (searching) {
        SearchScreen(media, onOpen) { searching = false }
        return
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(when (kind) { "movies" -> "أفلام"; "series" -> "مسلسلات"; "channels" -> "قنوات"; else -> "المكتبة" },
                color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Text("${shown.size} عنوان", color = MUTED, fontSize = 11.sp)
            Spacer(Modifier.width(10.dp))
            Icon(Icons.Filled.Search, contentDescription = "بحث", tint = Color.White,
                modifier = Modifier.size(21.dp).clickable { searching = true })
        }
        MediaTabs(kind, onPickTab)
        if (all.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(24.dp)) {
                Text("القسم لسه فاضي. أول ما ينزل محتوى هيظهر هنا.", color = MUTED, fontSize = 13.sp, textAlign = TextAlign.Center)
            }
            return@Column
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 215.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            if (kind != "channels" && genre == "الكل" && year == 0) {
                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(3) }) {
                    Column {
                        if (featured.isNotEmpty()) {
                            SectionTitle("موجود لك")
                            LazyRow(contentPadding = PaddingValues(vertical = 2.dp)) {
                                items(featured, key = { "f" + it.id.ifEmpty { it.title } }) { m ->
                                    Box(Modifier.width(104.dp).padding(end = 9.dp)) { PosterCard(m, onOpen, showSub = false) }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                        sectionRows(all, kind, media.sections).forEach { (label, rows) ->
                            SectionTitle(label)
                            LazyRow(contentPadding = PaddingValues(vertical = 2.dp)) {
                                items(rows.take(14), key = { "s" + it.id.ifEmpty { it.title } }) { m ->
                                    Box(Modifier.width(104.dp).padding(end = 9.dp)) { PosterCard(m, onOpen, showSub = false) }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                        if (shown.isNotEmpty()) SectionTitle(if (kind == "series") "كل المسلسلات" else "كل الأفلام")
                    }
                }
            }
            if (kind != "channels") {
                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(3) }) {
                    Column {
                        if (genres.isNotEmpty()) {
                            LazyRow(contentPadding = PaddingValues(bottom = 7.dp)) {
                                item { Chip("الكل", genre == "الكل") { genre = "الكل" } }
                                items(genres) { g -> Chip(g, genre == g) { genre = g } }
                            }
                        }
                        if (years.isNotEmpty()) {
                            LazyRow(contentPadding = PaddingValues(bottom = 7.dp)) {
                                item { Chip("السنة", year == 0) { year = 0 } }
                                items(years) { y -> Chip(y.toString(), year == y) { year = y } }
                            }
                        }
                        Row(Modifier.padding(bottom = 4.dp)) {
                            listOf("الأحدث", "تقييم عالي").forEach { s -> Chip(s, sort == s) { sort = s } }
                        }
                    }
                }
            }
            if (shown.isEmpty()) {
                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(3) }) {
                    Text("مفيش نتايج بالفلتر ده.", color = MUTED, fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 24.dp).fillMaxWidth(), textAlign = TextAlign.Center)
                }
            }
            items(shown, key = { it.id.ifEmpty { it.title } }) { m ->
                if (kind == "channels") ChannelTile(m, onOpen) else PosterCard(m, onOpen)
            }
        }
    }
}

@Composable
private fun SectionTitle(t: String) {
    Text(t, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 7.dp))
}

/** Channels are 16:9 tiles: the name on a dark card, no poster art needed. */
@Composable
private fun ChannelTile(m: MediaItem, onOpen: (MediaItem) -> Unit) {
    var img by remember(m.poster) { mutableStateOf(Posters.cached(m.poster)) }
    LaunchedEffect(m.poster) { if (img == null && m.poster.isNotEmpty()) img = Posters.load(m.poster) }
    Column(Modifier.clickable { onOpen(m) }) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF1D2530), Color(0xFF0E1218))))
            .border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
            val bmp = img
            if (bmp != null) {
                // The channel's own logo, fitted inside the tile. No badge over it: the line under the
                // tile already says it is a live stream.
                Image(bitmap = bmp.asImageBitmap(), contentDescription = m.title, contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(12.dp))
            } else {
                Text(m.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 8.dp))
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(m.sub, color = MUTED, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Detail page: artwork, the numbers in one row, and the play button. */
@Composable
fun DetailScreen(item: MediaItem, onPlay: (MediaItem, String) -> Unit, onBack: () -> Unit,
                 siblings: List<MediaItem> = emptyList(), more: List<MediaItem> = emptyList(),
                 onOpen: (MediaItem) -> Unit = {}) {
    var img by remember(item.poster) { mutableStateOf(Posters.cached(item.poster)) }
    LaunchedEffect(item.poster) { if (img == null && item.poster.isNotEmpty()) img = Posters.load(item.poster) }
    Column(Modifier.fillMaxSize().background(Color(0xFF05070A))) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("رجوع", color = ACC, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onBack() }.padding(6.dp))
            Spacer(Modifier.weight(1f))
            Text(item.title, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(3f, fill = false))
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(1),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 200.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            item {
                Row {
                    Box(Modifier.width(128.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF171D26))) {
                        val b = img
                        if (b != null) Image(bitmap = b.asImageBitmap(), contentDescription = item.title,
                            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        else Text(item.title, color = MUTED, fontSize = 10.sp, textAlign = TextAlign.Center,
                            modifier = Modifier.align(Alignment.Center).padding(8.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 3)
                        Spacer(Modifier.height(6.dp))
                        Text(item.meta(), color = MUTED, fontSize = 12.sp)
                        if (item.rating > 0) {
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.background(Color(0xFFF5C518), RoundedCornerShape(5.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)) {
                                    Text("★ " + String.format(java.util.Locale.US, "%.1f", item.rating),
                                        color = Color(0xFF111111), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("تقييم", color = MUTED, fontSize = 10.sp)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row { item.genres.take(3).forEach { g ->
                            Box(Modifier.padding(end = 5.dp).background(Color(0xFF1B212B), RoundedCornerShape(6.dp))
                                .padding(horizontal = 7.dp, vertical = 3.dp)) {
                                Text(g, color = Color(0xFFCBD5E1), fontSize = 10.sp)
                            }
                        } }
                    }
                }
            }
            item {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(ACC)
                    .clickable { onPlay(item, item.episodes.firstOrNull()?.url ?: item.url) }
                    .padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                    Text(if (item.episodes.isNotEmpty()) "شغّل" else "اتفرج", color = Color(0xFF06120A),
                        fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (item.episodes.size > 1) {
                item { SectionTitle("الحلقات") }
                items(item.episodes) { ep ->
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MCARD)
                        .clickable { onPlay(item, ep.url) }.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(ep.title, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            if (ep.minutes > 0) Text("${ep.minutes} د", color = MUTED, fontSize = 11.sp)
                            Spacer(Modifier.width(8.dp))
                            Text("▶", color = ACC, fontSize = 13.sp)
                        }
                    }
                }
            }
            item {
                Column {
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF0E141C)).padding(13.dp)) {
                        Column {
                            Text("ليه متاح مجانًا؟", color = Color(0xFFCBD5E1), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(5.dp))
                            Text(
                                if (item.year in 1..1929) "نُشر سنة ${item.year}، يعني قبل 1930، فبقى ملكية عامة في أمريكا. المصدر ${item.source}، والتشغيل بث جوّه التطبيق، مفيش تحميل ولا تخزين."
                                else "المصدر ${item.source}، والتشغيل بث جوّه التطبيق، مفيش تحميل ولا تخزين.",
                                color = Color(0xFF7C8798), fontSize = 11.sp, lineHeight = 17.sp)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
            if (siblings.isNotEmpty()) {
                item {
                    Column {
                        SectionTitle("زي كده")
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            items(siblings) { s -> SmallPoster(s) { onOpen(s) } }
                        }
                        if (more.isNotEmpty()) {
                            Spacer(Modifier.height(16.dp))
                            SectionTitle("من نفس السنة")
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                items(more) { s -> SmallPoster(s) { onOpen(s) } }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}

/** A compact poster tile for the "like this" row on the detail page. */
@Composable
private fun SmallPoster(item: MediaItem, onClick: () -> Unit) {
    var img by remember(item.poster) { mutableStateOf(Posters.cached(item.poster)) }
    LaunchedEffect(item.poster) { if (img == null && item.poster.isNotEmpty()) img = Posters.load(item.poster) }
    Column(Modifier.width(94.dp).clickable { onClick() }) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)).background(Color(0xFF171D26))) {
            val b = img
            if (b != null) Image(bitmap = b.asImageBitmap(), contentDescription = item.title,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.height(5.dp))
        Text(item.title, color = Color(0xFFCBD5E1), fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** The player. Streams only: nothing is downloaded or kept on the device. */
@SuppressLint("UnsafeOptInUsageError")
@Composable
fun PlayerScreen(url: String, title: String, onBack: () -> Unit,
                 shared: ExoPlayer? = null, onMinimize: (() -> Unit)? = null,
                 onFallback: ((String) -> Unit)? = null) {
    val ctx = LocalContext.current
    var err by remember(url) { mutableStateOf<String?>(null) }
    // A link the player cannot parse is usually a web page, not a file: hand it to the web
    // player instead of parking the viewer on an error card.
    var fell by remember(url) { mutableStateOf(false) }
    // One player survives shrinking into the little window, so the stream keeps running.
    val own = remember(shared) { if (shared == null) ExoPlayer.Builder(ctx).build() else null }
    val p = shared ?: own!!
    DisposableEffect(p) {
        val l = object : androidx.media3.common.Player.Listener {
            override fun onPlayerError(e: androidx.media3.common.PlaybackException) {
                if (onFallback != null && !fell) {
                    fell = true
                    runCatching { p.stop() }
                    onFallback(url)
                } else {
                    err = "تعذر التشغيل: " + (e.errorCodeName)
                }
            }
        }
        p.addListener(l)
        onDispose { p.removeListener(l); if (own != null) p.release() }
    }
    LaunchedEffect(url, p) {
        if (p.currentMediaItem?.localConfiguration?.uri?.toString() != url) {
            p.setMediaItem(M3Item.fromUri(Uri.parse(url)))
            p.prepare()
            p.playWhenReady = true
        }
    }
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("✕", color = Color.White, fontSize = 18.sp, modifier = Modifier.clickable { onBack() }.padding(6.dp))
            Spacer(Modifier.width(6.dp))
            Text(title, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f))
            if (onMinimize != null) {
                Text("تصغير", color = Color(0xFF93C5FD), fontSize = 12.sp,
                    modifier = Modifier.clickable { onMinimize() }.padding(horizontal = 8.dp, vertical = 6.dp))
            }
        }
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black), contentAlignment = Alignment.Center) {
            AndroidView(factory = { c ->
                PlayerView(c).apply {
                    useController = true
                    setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                    player = p
                }
            }, modifier = Modifier.fillMaxSize(), onRelease = { v -> v.player = null })
        }
        val e = err
        if (e != null) {
            Text(e, color = Color(0xFFFF8A80), fontSize = 12.sp, modifier = Modifier.padding(14.dp))
            Text("جرّب تشغيله تاني، أو اختار عنوان تاني من القايمة.", color = MUTED, fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 14.dp))
        }
        Text("بث مباشر من أرشيف الإنترنت جوّه التطبيق. مفيش تحميل.", color = Color(0xFF5B6577), fontSize = 10.sp,
            modifier = Modifier.padding(14.dp))
    }
}

/**
 * The shrunken player: a small window in the corner that keeps the stream running while the user
 * browses. Tapping it goes back to full screen; the cross stops it.
 */
@SuppressLint("UnsafeOptInUsageError")
@Composable
fun MiniPlayer(title: String, p: ExoPlayer, onExpand: () -> Unit, onClose: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
        Column(Modifier.padding(end = 10.dp, bottom = 108.dp).width(176.dp)
            .clip(RoundedCornerShape(12.dp)).background(Color(0xFF0B0F14))
            .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(12.dp))) {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clickable { onExpand() }) {
                AndroidView(factory = { c ->
                    PlayerView(c).apply {
                        useController = false
                        setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                        player = p
                    }
                }, modifier = Modifier.fillMaxSize(), onRelease = { v -> v.player = null })
            }
            Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = Color(0xFFCBD5E1), fontSize = 10.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text("✕", color = Color(0xFF94A3B8), fontSize = 12.sp,
                    modifier = Modifier.clickable { onClose() }.padding(6.dp))
            }
        }
    }
}

/** The named rows the catalog shows above the grid: مصري / عربي / كلاسيكي / وثائقي / مسرحيات. */
private fun sectionRows(all: List<MediaItem>, kind: String, custom: List<MediaSection> = emptyList()): List<Pair<String, List<MediaItem>>> {
    // The panel decides the sections; these are only the fallback when media.json has none yet.
    val wanted = custom.filter { it.kind == if (kind == "series") "series" else "movies" }
    val order = if (wanted.isNotEmpty()) wanted.map { it.key to it.label }
    else if (kind == "series")
        listOf("theater" to "مسرحيات", "seriesclassic" to "مسلسلات كلاسيكية")
    else
        listOf("masri" to "مصري", "arabi" to "عربي", "classic" to "كلاسيكي وأفلام زمان",
            "doc" to "وثائقي", "world" to "أفلام عالمية")
    return order.mapNotNull { (cat, label) ->
        val rows = all.filter { it.cat == cat }.sortedByDescending { it.year }
        if (rows.isEmpty()) null else label to rows
    }
}

/**
 * YouTube titles play in YouTube's own player inside the app: the video stays on YouTube, the channel
 * keeps the views and the ads, and nothing is downloaded or re-streamed. Three ways of reaching that
 * player are tried in order, because YouTube rejects an embed whose request carries no Referer
 * (it answers "Video player configuration error 153"):
 *   1. our own /player page on the site, which frames the embed and so sends our Referer naturally
 *   2. the embed URL directly, with our site sent as the Referer header
 *   3. the m.youtube.com watch page in the same WebView
 * The line under the video reports what the page actually did, so a dead player is never silent.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebPlayerScreen(ytId: String, title: String, onBack: () -> Unit, directUrl: String = "") {
    val methods = remember(ytId, directUrl) {
        if (directUrl.isNotEmpty()) return@remember listOf(directUrl)
        // Test hook: "__plain" loads a normal page in the same WebView, to check whether this
        // device paints WebView content at all (a control next to the YouTube tests).
        if (ytId == "__plain") return@remember listOf("https://kingkora-app.pages.dev/")
        listOf(
            "https://kingkora-app.pages.dev/player?yt=" + ytId,
            "https://www.youtube.com/embed/" + ytId +
                "?autoplay=1&playsinline=1&rel=0&origin=https://kingkora-app.pages.dev",
            "https://m.youtube.com/watch?v=" + ytId
        )
    }
    var method by remember(ytId) { mutableStateOf(0) }
    var status by remember(ytId) { mutableStateOf("بنجهّز المشغل...") }
    val url = methods[method]
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("✕", color = Color.White, fontSize = 18.sp, modifier = Modifier.clickable { onBack() }.padding(6.dp))
            Spacer(Modifier.width(6.dp))
            Text(title, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f))
        }
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black)) {
            AndroidView(
                factory = { c ->
                    android.webkit.WebView(c).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        settings.userAgentString =
                            "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) " +
                                "Chrome/121.0.0.0 Mobile Safari/537.36"
                        webChromeClient = android.webkit.WebChromeClient()
                        webViewClient = object : android.webkit.WebViewClient() {
                            override fun onPageFinished(view: android.webkit.WebView?, u: String?) {
                                status = "الصفحة فتحت (طريقة " + (method + 1) + ")"
                                view?.evaluateJavascript(
                                    "(function(){var d=document.getElementById('dbg');" +
                                        "var t=d?d.textContent:'';" +
                                        "var b=document.body?document.body.innerText.replace(/\\s+/g,' ').slice(0,90):'';" +
                                        "return 'ready='+document.readyState+' | dbg='+t+' | txt='+b})()"
                                ) { r ->
                                    status = "طريقة " + (method + 1) + " · " + (r ?: "").replace("\"", "")
                                }
                            }

                            override fun onReceivedError(
                                view: android.webkit.WebView?,
                                req: android.webkit.WebResourceRequest?,
                                err: android.webkit.WebResourceError?
                            ) {
                                status = "تعذر التحميل: " + (err?.description?.toString() ?: "")
                            }
                        }
                        loadUrl(url, mapOf("Referer" to "https://kingkora-app.pages.dev/"))
                    }
                },
                modifier = Modifier.fillMaxSize(),
                update = { w ->
                    if (w.url != url) w.loadUrl(url, mapOf("Referer" to "https://kingkora-app.pages.dev/"))
                }
            )
        }
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("طريقة التشغيل", color = MUTED, fontSize = 11.sp)
            Spacer(Modifier.width(10.dp))
            methods.indices.forEach { k ->
                Chip((k + 1).toString(), method == k) {
                    method = k
                    status = "بنجهّز المشغل..."
                }
            }
        }
        Text(status, color = Color(0xFFCBD5E1), fontSize = 11.sp, modifier = Modifier.padding(14.dp))
        if (ytId.isNotEmpty()) {
            Text("بيتشغّل على مشغل يوتيوب الرسمي. الإعلانات اللي بتظهر إعلانات يوتيوب نفسها.",
                color = Color(0xFF5B6577), fontSize = 10.sp, modifier = Modifier.padding(horizontal = 14.dp))
        }
    }
}


/**
 * Arabic-friendly search: ignores tashkeel and tatweel, treats أ إ آ as ا, ى/ئ/ي as one letter,
 * ة as ه, and drops a leading "ال" from every word so "مومياء" finds "المومياء".
 */
fun arNorm(raw: String): String {
    val sb = StringBuilder()
    for (ch in raw) {
        if (ch in '\u064B'..'\u0652' || ch == '\u0670' || ch == '\u0640') continue
        val c = when (ch) {
            'أ', 'إ', 'آ', 'ٱ' -> 'ا'
            'ى', 'ئ', 'ي' -> 'ي'
            'ؤ' -> 'و'
            'ة' -> 'ه'
            else -> ch
        }
        sb.append(if (c.isLetterOrDigit()) c.lowercaseChar() else ' ')
    }
    return sb.toString().split(' ').filter { it.isNotEmpty() }
        .map { if (it.length > 3 && it.startsWith("ال")) it.substring(2) else it }
        .joinToString(" ")
}

@Composable
fun SearchScreen(media: Media, onOpen: (MediaItem) -> Unit, onClose: () -> Unit) {
    var q by remember { mutableStateOf("") }
    val nq = remember(q) { arNorm(q) }
    val results = remember(nq, media) {
        if (nq.isEmpty()) emptyList() else {
            val pool = media.movies.map { "movie" to it } + media.series.map { "series" to it } + media.channels.map { "channel" to it }
            pool.filter { (_, m) ->
                val n = arNorm(m.title)
                n.contains(nq) || arNorm(m.sub).contains(nq) || nq.split(' ').all { n.contains(it) }
            }.map { it.second }
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("بحث", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Icon(Icons.Filled.Close, contentDescription = "إغلاق", tint = MUTED,
                modifier = Modifier.size(22.dp).clickable { onClose() })
        }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x1FFFFFFF))
            .padding(horizontal = 14.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = MUTED, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(9.dp))
            Box(Modifier.weight(1f)) {
                if (q.isEmpty()) Text("اكتب اسم فيلم أو مسلسل أو قناة", color = MUTED, fontSize = 13.sp)
                BasicTextField(
                    value = q, onValueChange = { q = it }, singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 14.sp),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(ACC),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        if (nq.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(top = 30.dp), contentAlignment = Alignment.Center) {
                Text("دوّر بالعربي أو الإنجليزي، من غير ما تقلق من الهمزات والتشكيل.", color = MUTED, fontSize = 12.sp, textAlign = TextAlign.Center)
            }
        } else if (results.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(top = 30.dp), contentAlignment = Alignment.Center) {
                Text("مفيش حاجة اسمها «" + q + "».", color = MUTED, fontSize = 13.sp)
            }
        } else {
            Text("${results.size} نتيجة", color = MUTED, fontSize = 11.sp, modifier = Modifier.padding(bottom = 6.dp))
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(bottom = 215.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(results, key = { "q" + it.id.ifEmpty { it.title } }) { m ->
                    PosterCard(m, onOpen, showSub = false)
                }
            }
        }
    }
}


/** The panel's own banner: an image the owner uploads, with a link that opens inside the app. */
@Composable
fun PromoBanner(onOpen: (String) -> Unit) {
    val url = BannerState.url.value
    LaunchedEffect(url) { android.util.Log.i("KKBanner", "promo url='" + url + "'") }
    if (url.isEmpty()) return
    val bmp = remember(url) { Posters.cached(url) }
    var img by remember(url) { mutableStateOf(bmp) }
    LaunchedEffect(url) {
        if (img == null) img = Posters.load(url)
        android.util.Log.i("KKBanner", "promo image " + (if (img != null) "loaded" else "FAILED") + " " + url)
    }
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(18.dp)).background(Color(0x14FFFFFF))
            .border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(18.dp))
            .clickable { if (MediaGate.bannerLink.isNotEmpty()) onOpen(MediaGate.bannerLink) }
    ) {
        val b = img
        if (b != null) {
            // Fit, not Crop: a square upload must show whole inside the strip instead of a cut band.
            Image(bitmap = b.asImageBitmap(), contentDescription = "إعلان", contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().height(150.dp))
        } else {
            Box(Modifier.fillMaxWidth().height(150.dp))
        }
    }
}

/** True when the link itself is a media file the ExoPlayer can open; anything else is a web page. */
fun isDirectMedia(u: String): Boolean {
    val s = u.lowercase().substringBefore('?').substringBefore('#')
    if (s.endsWith(".mp4") || s.endsWith(".m4v") || s.endsWith(".mkv") || s.endsWith(".webm") ||
        s.endsWith(".mov") || s.endsWith(".ts") || s.endsWith(".m3u8") || s.endsWith(".mpd")) return true
    return s.contains("googlevideo.com")
}
