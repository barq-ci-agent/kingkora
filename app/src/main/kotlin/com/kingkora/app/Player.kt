package com.kingkora.app

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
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
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay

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
    val player = remember(url) {
        val sp = ctx.getSharedPreferences("kk", 0)
        val start = sp.getLong("pos_" + url.hashCode(), 0L)
        ExoPlayer.Builder(ctx)
            .setLoadControl(androidx.media3.exoplayer.DefaultLoadControl.Builder().setBufferDurationsMs(2500, 20000, 1000, 2000).build())
            .build().apply { setMediaItem(MediaItem.fromUri(url)); if (start > 5000) seekTo(start); prepare(); playWhenReady = true }
    }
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
            override fun onRenderedFirstFrame() { onOk?.invoke() }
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
        if (buffering && err == null) Text("جاري التحميل…", color = Color.White, modifier = Modifier.align(Alignment.Center))
        if (hint.isNotEmpty()) Text(hint, color = Color.White, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.Center).clip(RoundedCornerShape(12.dp)).background(Color(0xAA000000)).padding(12.dp))
        if (err != null) Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(err!!, color = Color.White)
            Text("إعادة المحاولة", color = BG, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(10.dp).clip(RoundedCornerShape(20.dp)).background(ACC).clickable { err = null; player.prepare(); player.play() }.padding(horizontal = 20.dp, vertical = 8.dp))
        }
        if (controls) {
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0x99000000)).padding(horizontal = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(fmt(pos), color = Color.White, fontSize = 12.sp)
                    Slider(value = if (dur > 0) pos.toFloat() / dur else 0f, onValueChange = { lastTouch = System.currentTimeMillis(); player.seekTo((it * dur).toLong()) },
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp), colors = SliderDefaults.colors(thumbColor = ACC, activeTrackColor = ACC))
                    Text(if (player.isCurrentMediaItemLive) "مباشر" else fmt(dur), color = Color.White, fontSize = 12.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CtlBtn(if (playing) "\u23F8" else "\u25B6", 22) { if (player.isPlaying) player.pause() else player.play(); lastTouch = System.currentTimeMillis() }
                    CtlBtn("\u23EA 10") { player.seekTo((player.currentPosition - 10000).coerceAtLeast(0)); lastTouch = System.currentTimeMillis() }
                    CtlBtn("10 \u23E9") { player.seekTo(player.currentPosition + 10000); lastTouch = System.currentTimeMillis() }
                    Spacer(Modifier.weight(1f))
                    CtlBtn("${if (speed == speed.toInt().toFloat()) speed.toInt().toString() else speed.toString()}x") {
                        speed = when (speed) { 1f -> 1.5f; 1.5f -> 2f; 2f -> 0.5f; else -> 1f }
                        player.setPlaybackSpeed(speed); lastTouch = System.currentTimeMillis()
                    }
                    CtlBtn(if (maxH == 0) "تلقائي" else "${maxH}p", 14) {
                        maxH = when (maxH) { 0 -> 720; 720 -> 480; 480 -> 360; else -> 0 }
                        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                            .setMaxVideoSize(if (maxH == 0) Int.MAX_VALUE else 99999, if (maxH == 0) Int.MAX_VALUE else maxH).build()
                        lastTouch = System.currentTimeMillis()
                    }
                    if (Build.VERSION.SDK_INT >= 26) CtlBtn("PiP", 14) { try { act.enterPictureInPictureMode(android.app.PictureInPictureParams.Builder().build()) } catch (e: Exception) {} }
                    CtlBtn("\u21BB") { act.toggleRotate() }
                    CtlBtn(if (full) "\u2715" else "\u26F6", 20) { onFull(!full) }
                }
            }
        }
    }
}
