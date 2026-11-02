package com.sosapppro.chat

import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import com.sosapppro.ui.BrandPink
import com.sosapppro.ui.OnPink
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.*
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale

internal fun voiceTime(seconds: Int) = String.format(Locale.US, "%d:%02d", seconds / 60, seconds % 60)

// Store a compact amplitude preview in the attachment name so both transports carry it.
internal fun voiceName(seconds: Int, samples: List<Int>): String {
    val count = minOf(samples.size, 48)
    val bars = (0 until count).joinToString("") { i ->
        samples.subList(i * samples.size / count, (i + 1) * samples.size / count)
            .max().toString(16)
    }
    return "voice-${System.currentTimeMillis()}-${seconds}sec-$bars.m4a"
}

@Composable internal fun VoiceWave(levels: List<Int>, modifier: Modifier) {
    val waveColor = LocalContentColor.current
    Canvas(modifier.height(30.dp)) {
        val step = size.width / 48
        levels.takeLast(48).forEachIndexed { i, value ->
            val x = (i + 0.5f) * step
            val h = (size.height - 3.dp.toPx()) * value / 30f
            drawLine(waveColor, Offset(x, center.y - h), Offset(x, center.y + h),
                minOf(step * 0.6f, 3.dp.toPx()), StrokeCap.Round)
        }
    }
}

@Composable internal fun ChatVoice(name: String, loadFile: suspend () -> File) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val preview = remember(name) { Regex("""voice-\d+-(\d{1,3})sec-([0-9a-f]{0,48})\.m4a""").matchEntire(name) }
    val bars = remember(name) { preview?.groupValues?.get(2)?.map { it.digitToInt(16) }.orEmpty() }
    var requested by remember(name) { mutableStateOf(false) }
    var playing by remember(name) { mutableStateOf(false) }
    var failed by remember(name) { mutableStateOf(false) }
    var player by remember(name) { mutableStateOf<ExoPlayer?>(null) }
    var duration by remember(name) { mutableIntStateOf(preview?.groupValues?.get(1)?.toIntOrNull() ?: 0) }
    var position by remember(name) { mutableIntStateOf(0) }
    LaunchedEffect(requested, name, lifecycle) {
        if (!requested) return@LaunchedEffect
        try {
            val file = loadFile()
            val active = ExoPlayer.Builder(context).build()
            val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) active.pause() }
            try {
                lifecycle.addObserver(observer)
                active.setAudioAttributes(AudioAttributes.DEFAULT, true)
                active.setHandleAudioBecomingNoisy(true)
                active.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                active.prepare()
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) active.play()
                while (true) {
                    active.playerError?.let { throw it }
                    if (active.playbackState == Player.STATE_ENDED) break
                    if (active.playbackState == Player.STATE_READY) player = active
                    playing = active.isPlaying
                    if (active.duration > 0) duration = (active.duration / 1000).toInt()
                    position = (active.currentPosition / 1000).toInt()
                    delay(100)
                }
            } finally {
                lifecycle.removeObserver(observer)
                active.release()
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { failed = true }
        finally { player = null; playing = false; requested = false; position = 0 }
    }
    Surface(onClick = {
        val active = player
        if (!requested) { failed = false; requested = true }
        else if (active != null) { if (active.playWhenReady) active.pause() else active.play() }
    }, modifier = Modifier.semantics {
        contentDescription = if (playing) "พักข้อความเสียง" else "ฟังข้อความเสียง"
    }, color = BrandPink, contentColor = OnPink, shape = RoundedCornerShape(18.dp)) {
        Row(Modifier.widthIn(max = 240.dp).padding(horizontal = 12.dp).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (failed) "ลองอีกครั้ง" else if (requested && player == null) "…" else if (playing) "Ⅱ" else "▶")
            if (bars.isEmpty()) Text("ข้อความเสียง", Modifier.weight(1f)) else VoiceWave(bars, Modifier.weight(1f))
            if (duration > 0 || requested) Text(voiceTime(if (requested) position else duration))
        }
    }
}
