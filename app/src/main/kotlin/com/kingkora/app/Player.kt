package com.kingkora.app

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.C
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay

/** Opens a cheap connection to the stream host so DNS/TLS are already warm when the player starts. */
object Warmup {
    private val done = java.util.Collections.synchronizedSet(HashSet<String>())

    /** Warms the image cache so posters are on screen the moment a grid is built. */
    fun img(url: String) {
        if (url.isBlank() || !url.startsWith("http") || !done.add("img:" + url)) return
        try {
            val ctx = Repo.ctx
            val req = coil.request.ImageRequest.Builder(ctx).data(url).build()
            coil.Coil.imageLoader(ctx).enqueue(req)
        } catch (_: Exception) {}
    }
    fun hit(url: String) {
        if (url.isBlank() || !url.startsWith("http") || !done.add(url)) return
        try {
            Thread {
                try {
                    val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                    c.connectTimeout = 3000; c.readTimeout = 3000; c.requestMethod = "GET"
                    c.setRequestProperty("User-Agent", "KingKora/2.0")
                    c.connect(); c.inputStream?.close(); c.disconnect()
                } catch (_: Exception) {}
            }.start()
        } catch (_: Exception) {}
    }
}

fun fmt(ms: Long): String {
    val t = (ms / 1000).coerceAtLeast(0)
    val h = t / 3600; val m = (t % 3600) / 60; val s = t % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

@Composable
fun CtlBtn(label: String, size: Int = 18, onClick: () -> Unit) {
    Text(label, color = Color.White, fontSize = size.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onClick() }.padding(horizontal = 10.dp, vertical = 6.dp))
}

/** Our own player UI on top of ExoPlayer, for official HLS/MP4 sources. */
@Composable
fun NativePlayer(act: MainActivity, url: String, full: Boolean, onFull: (Boolean) -> Unit, modifier: Modifier, onFail: (() -> Unit)? = null, onOk: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    // Adaptive selection with no hard bitrate ceiling: a cap can exclude every variant a live stream
    // offers (all Al Jazeera routes start above 900k), and then no picture ever appears. ABR already
    // starts on the lightest variant and climbs.
    val selector = remember(url) { DefaultTrackSelector(ctx) }
    val t0 = remember(url) { SystemClock.elapsedRealtime() }
    val player = remember(url) {
        val sp = ctx.getSharedPreferences("kk", 0)
        val start = sp.getLong("pos_" + url.hashCode(), 0L)
        ExoPlayer.Builder(ctx)
            .setTrackSelector(selector)
            .setLoadControl(DefaultLoadControl.Builder()
                .setBufferDurationsMs(1200, 8000, 500, 700)
                .setPrioritizeTimeOverSizeThresholds(true)
                .build())
            .setSeekBackIncrementMs(10000)
            .setSeekForwardIncrementMs(10000)
            .build().apply { setMediaItem(MediaItem.fromUri(url)); if (start > 5000) seekTo(start); prepare(); playWhenReady = true }
            .also { Log.i("KK", "playerStart url=" + url) }
    }
    var firstFrame by remember(url) { mutableStateOf(false) }
    var qOpen by remember { mutableStateOf(false) }
    var sOpen by remember { mutableStateOf(false) }
    var qualities by remember { mutableStateOf(listOf<Triple<Int, Int, Pair<androidx.media3.common.TrackGroup, Int>>>()) }
    var playing by remember { mutableStateOf(true) }
    var pos by remember { mutableStateOf(0L) }
    var dur by remember { mutableStateOf(0L) }
    var err by remember { mutableStateOf<String?>(null) }
    var buffering by remember { mutableStateOf(true) }
    var controls by remember { mutableStateOf(true) }
    var speed by remember { mutableStateOf(1f) }
    var maxH by remember { mutableStateOf(0) }
    var hint by remember { mutableStateOf("") }
    var lastTouch by remember { mutableStateOf(System.currentTimeMillis()) }
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(400); try { fr.requestFocus() } catch (_: Exception) {} }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onIsPlayingChanged(p: Boolean) { playing = p }
            override fun onPlaybackStateChanged(s: Int) { buffering = s == Player.STATE_BUFFERING }
            override fun onPlayerError(e: PlaybackException) { if (onFail != null) onFail() else err = "تعذر تشغيل هذا المصدر" }
            override fun onRenderedFirstFrame() {
                onOk?.invoke()
                Log.i("KK", "firstFrameMs=" + (SystemClock.elapsedRealtime() - t0) + " url=" + url)
                firstFrame = true
                try { selector.setParameters(selector.buildUponParameters().clearVideoSizeConstraints().setMaxVideoBitrate(Int.MAX_VALUE)) } catch (_: Exception) {}
            }
            override fun onTracksChanged(t: androidx.media3.common.Tracks) {
                val q = ArrayList<Triple<Int, Int, Pair<androidx.media3.common.TrackGroup, Int>>>()
                for (g in t.groups) {
                    if (g.type != C.TRACK_TYPE_VIDEO) continue
                    for (i in 0 until g.length) {
                        val f = g.getTrackFormat(i)
                        if (f.height > 0) q.add(Triple(f.height, f.bitrate, g.mediaTrackGroup to i))
                    }
                }
                qualities = q.distinctBy { it.first }.sortedByDescending { it.first }
            }
        }
        player.addListener(l)
        onDispose {
            try { if (!player.isCurrentMediaItemLive && player.currentPosition > 5000) ctx.getSharedPreferences("kk", 0).edit().putLong("pos_" + url.hashCode(), player.currentPosition).apply() } catch (_: Exception) {}
            player.removeListener(l); player.release()
        }
    }
    LaunchedEffect(player) {
        while (true) {
            pos = player.currentPosition; dur = player.duration.coerceAtLeast(0)
            if (controls && playing && System.currentTimeMillis() - lastTouch > (if (TvMode.on) 7000 else 3500)) controls = false
            if (hint.isNotEmpty() && System.currentTimeMillis() - lastTouch > 900) hint = ""
            delay(400)
        }
    }
    // A source that never shows a picture must not spin forever: after 12s try the next server, or say so.
    LaunchedEffect(player, url) {
        delay(12000)
        if (!firstFrame && err == null) {
            if (onFail != null) onFail() else err = "المصدر ده مش بيفتح دلوقتي. جرّب سيرفر تاني أو أعد المحاولة"
        }
    }
    val am = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    Box(modifier.background(Color.Black)
        .onKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
            when (e.nativeKeyEvent.keyCode) {
                android.view.KeyEvent.KEYCODE_DPAD_CENTER, android.view.KeyEvent.KEYCODE_ENTER, android.view.KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                    if (controls) { if (player.isPlaying) player.pause() else player.play() } else controls = true
                    lastTouch = System.currentTimeMillis(); true
                }
                android.view.KeyEvent.KEYCODE_DPAD_LEFT -> {
                    player.seekTo((player.currentPosition - 10000).coerceAtLeast(0)); controls = true
                    hint = "\u23EA 10"; lastTouch = System.currentTimeMillis(); true
                }
                android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    player.seekTo(player.currentPosition + 10000); controls = true
                    hint = "10 \u23E9"; lastTouch = System.currentTimeMillis(); true
                }
                android.view.KeyEvent.KEYCODE_DPAD_UP, android.view.KeyEvent.KEYCODE_DPAD_DOWN -> {
                    controls = true; lastTouch = System.currentTimeMillis(); true
                }
                android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                    if (player.isPlaying) player.pause() else player.play(); true
                }
                android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                    player.seekTo(player.currentPosition + 30000); true
                }
                android.view.KeyEvent.KEYCODE_MEDIA_REWIND -> {
                    player.seekTo((player.currentPosition - 30000).coerceAtLeast(0)); true
                }
                else -> false
            }
        }
        .focusRequester(fr).focusable()
        .pointerInput(Unit) { detectTapGestures(onTap = { controls = !controls; lastTouch = System.currentTimeMillis() }) }
        .pointerInput(Unit) {
            var acc = 0f
            detectVerticalDragGestures(onDragEnd = { acc = 0f }) { change, dy ->
                lastTouch = System.currentTimeMillis()
                val left = change.position.x < size.width / 2f
                acc += -dy / size.height
                if (left) {
                    val lp = act.window.attributes
                    val cur = if (lp.screenBrightness < 0) 0.5f else lp.screenBrightness
                    lp.screenBrightness = (cur + (-dy / size.height)).coerceIn(0.02f, 1f)
                    act.window.attributes = lp
                    hint = "السطوع ${(lp.screenBrightness * 100).toInt()}%"
                } else {
                    val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                    val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                    val nv = (cur + (-dy / size.height) * max * 1.5f).toInt().coerceIn(0, max)
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, nv, 0)
                    hint = "الصوت ${nv * 100 / max}%"
                }
            }
        }) {
        AndroidView(modifier = Modifier.fillMaxSize(), factory = { c ->
            PlayerView(c).apply {
                useController = false
                isFocusable = false
                isFocusableInTouchMode = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                this.player = player
                layoutParams = ViewGroup.LayoutParams(-1, -1)
            }
        })
        if ((buffering || !firstFrame) && err == null) Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = ACC, strokeWidth = 4.dp, modifier = Modifier.size(46.dp))
            Spacer(Modifier.height(10.dp))
            Text(if (!firstFrame) "بنفتح البث…" else "بنجهّز الصورة…", color = Color.White, fontSize = 13.sp)
        }
        if (hint.isNotEmpty()) Text(hint, color = Color.White, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.Center).clip(RoundedCornerShape(12.dp)).background(Color(0xAA000000)).padding(12.dp))
        if (err != null) Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(err!!, color = Color.White)
            Text("إعادة المحاولة", color = BG, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(10.dp).clip(RoundedCornerShape(20.dp)).background(ACC).clickable { err = null; player.prepare(); player.play() }.padding(horizontal = 20.dp, vertical = 8.dp))
        }
        if (qOpen || sOpen) {
            Box(Modifier.matchParentSize().clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null) { qOpen = false; sOpen = false })
        }
        if (controls) {
          CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0x99000000)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(fmt(pos), color = Color.White, fontSize = 12.sp)
                    Slider(value = if (dur > 0) pos.toFloat() / dur else 0f, onValueChange = { lastTouch = System.currentTimeMillis(); player.seekTo((it * dur).toLong()) },
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp), colors = SliderDefaults.colors(thumbColor = ACC, activeTrackColor = ACC))
                    Text(if (player.isCurrentMediaItemLive) "مباشر" else fmt(dur), color = Color.White, fontSize = 12.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    CtlBtn("\u2190", 20) { onFull(false) }
                    CtlBtn(if (playing) "\u23F8" else "\u25B6", 22) { if (player.isPlaying) player.pause() else player.play(); lastTouch = System.currentTimeMillis() }
                    CtlBtn("\u23EA 10", 14) { player.seekTo((player.currentPosition - 10000).coerceAtLeast(0)); lastTouch = System.currentTimeMillis() }
                    CtlBtn("10 \u23E9", 14) { player.seekTo(player.currentPosition + 10000); lastTouch = System.currentTimeMillis() }
                    Spacer(Modifier.weight(1f))
                    Box {
                        CtlBtn(if (speed == 1f) "1x" else "${speed}x", 14) { sOpen = true; lastTouch = System.currentTimeMillis() }
                        DropdownMenu(expanded = sOpen, onDismissRequest = { sOpen = false }) {
                            listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { sp2 ->
                                DropdownMenuItem(text = { Text(if (sp2 == 1f) "عادي" else "${sp2}x") }, onClick = {
                                    speed = sp2; player.setPlaybackSpeed(sp2); sOpen = false
                                })
                            }
                        }
                    }
                    Box {
                        CtlBtn(if (maxH == 0) "الجودة" else "${maxH}p", 13) { qOpen = true; lastTouch = System.currentTimeMillis() }
                        DropdownMenu(expanded = qOpen, onDismissRequest = { qOpen = false }) {
                            DropdownMenuItem(text = { Text("تلقائي") }, onClick = {
                                maxH = 0
                                try { selector.setParameters(selector.buildUponParameters().clearOverridesOfType(C.TRACK_TYPE_VIDEO).clearVideoSizeConstraints().setMaxVideoBitrate(Int.MAX_VALUE)) } catch (_: Exception) {}
                                qOpen = false
                            })
                            qualities.forEach { q ->
                                DropdownMenuItem(text = { Text("${q.first}p") }, onClick = {
                                    maxH = q.first
                                    try {
                                        selector.setParameters(selector.buildUponParameters()
                                            .setOverrideForType(TrackSelectionOverride(q.third.first, q.third.second))
                                            .clearVideoSizeConstraints().setMaxVideoBitrate(Int.MAX_VALUE))
                                    } catch (_: Exception) {}
                                    qOpen = false
                                })
                            }
                        }
                    }
                    CtlBtn(if (full) "\u2715" else "\u26F6", 20) { onFull(!full) }
                }
            }
          }
        }
    }
}
