package com.sosapppro.chat

import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.os.Build
import android.provider.MediaStore
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Read a bounded frame from the actual clip, without starting playback. */
internal fun readVideoCover(file: File): ImageBitmap {
    if (Build.VERSION.SDK_INT < 27) {
        @Suppress("DEPRECATION")
        val thumbnail = ThumbnailUtils.createVideoThumbnail(file.path, MediaStore.Images.Thumbnails.MINI_KIND)
        return requireNotNull(thumbnail).asImageBitmap()
    }
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(file.path)
        val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        val timeUs = if (durationMs > 0) minOf(1_000L, durationMs / 3) * 1_000 else -1L
        return requireNotNull(retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST, 640, 640)).asImageBitmap()
    } finally { retriever.release() }
}

@Composable internal fun ChatVideoPreview(key: String, tag: String, enabled: Boolean = true,
    modifier: Modifier = Modifier, loadFile: suspend () -> File, onOpen: () -> Unit) {
    var cover by remember(key) { mutableStateOf<ImageBitmap?>(null) }
    var loading by remember(key) { mutableStateOf(true) }
    LaunchedEffect(key) {
        try { cover = withContext(Dispatchers.IO) { readVideoCover(loadFile()) } }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { /* The play button still allows opening/retrying a clip with no decodable cover. */ }
        finally { loading = false }
    }
    val ratio = cover?.let { (it.width.toFloat() / it.height).coerceIn(0.75f, 16f / 9f) } ?: (16f / 9f)
    Box(modifier.width(240.dp).aspectRatio(ratio).clip(RoundedCornerShape(12.dp))
        .background(Color(0xFF25252B)).testTag(tag)
        .clickable(enabled = enabled && !loading, onClickLabel = "ดูวิดีโอในแอป", onClick = onOpen)
        .semantics { contentDescription = "ดูวิดีโอในแอป" }, contentAlignment = Alignment.Center) {
        cover?.let { Image(it, null, Modifier.fillMaxSize().testTag("$tag-cover"), contentScale = ContentScale.Crop) }
        if (loading) CircularProgressIndicator(Modifier.size(28.dp), color = Color.White, strokeWidth = 2.dp)
        else Canvas(Modifier.size(52.dp)) {
            drawCircle(Color.Black.copy(alpha = 0.48f))
            drawPath(Path().apply {
                moveTo(size.width * 0.41f, size.height * 0.28f)
                lineTo(size.width * 0.73f, size.height * 0.5f)
                lineTo(size.width * 0.41f, size.height * 0.72f)
                close()
            }, Color.White)
        }
    }
}
