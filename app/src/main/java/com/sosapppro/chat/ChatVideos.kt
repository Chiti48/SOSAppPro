package com.sosapppro.chat

import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.MediaCodecInfo
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.*
import com.google.common.collect.ImmutableList
import kotlinx.coroutines.*
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Compress only the private draft. Keep the smaller file and never trim the clip or remove audio. */
@androidx.annotation.OptIn(UnstableApi::class)
internal suspend fun prepareChatVideo(context: Context, attachment: ChatAttachment,
    onProgress: (Int?) -> Unit = {}): ChatAttachment {
    val source = File(attachment.path)
    val metadata = MediaMetadataRetriever()
    val dimensions = try {
        metadata.setDataSource(source.path)
        require(metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes") { "ไฟล์นี้ไม่มีภาพวิดีโอ" }
        var width = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
        var height = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
        require(width > 0 && height > 0) { "อ่านขนาดวิดีโอไม่ได้" }
        val rotation = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        if (rotation == 90 || rotation == 270) { val swap = width; width = height; height = swap }
        val scale = minOf(1.0, 640.0 / maxOf(width, height), 360.0 / minOf(width, height))
        // Align down for hardware codecs rather than letting fallback enlarge the frame.
        Pair(((width * scale / 16).toInt() * 16).coerceAtLeast(16),
            ((height * scale / 16).toInt() * 16).coerceAtLeast(16))
    } catch (e: Exception) {
        throw IllegalArgumentException("อ่านวิดีโอไม่ได้ กรุณาเลือกไฟล์อื่น", e)
    } finally { metadata.release() }
    // Re-encoding tiny clips costs more time than it can save on the radio.
    if (attachment.bytes <= 128 * 1024) return attachment
    val output = File(source.parentFile, "${source.name}.compressed.mp4")
    try {
        withContext(Dispatchers.Main.immediate) {
            val encoders = EncoderUtil.getSupportedEncoders(MimeTypes.VIDEO_H264)
            val cbrEncoders = encoders.filter { it.getCapabilitiesForType(MimeTypes.VIDEO_H264).encoderCapabilities
                ?.isBitrateModeSupported(MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR) == true }
            val bitrateMode = if (cbrEncoders.isNotEmpty()) MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR
                else MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR
            val encoder = DefaultEncoderFactory.Builder(context)
                // Some phones expose CBR only through their software encoder. Filter before
                // the factory's resolution/bitrate selection, retaining hardware first when usable.
                .setVideoEncoderSelector { mime -> ImmutableList.copyOf(
                    (if (cbrEncoders.isNotEmpty()) cbrEncoders else encoders)
                        .sortedByDescending { EncoderUtil.isHardwareAccelerated(it, mime) }) }
                // Android's VBR quality floor can raise low requested bitrates substantially.
                .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(300_000)
                    .setBitrateMode(bitrateMode).build())
                .setRequestedAudioEncoderSettings(AudioEncoderSettings.Builder().setBitrate(32_000).build())
                .build()
            val item = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(source)))
                .setEffects(Effects(emptyList(), listOf(
                    Presentation.createForWidthAndHeight(dimensions.first, dimensions.second, Presentation.LAYOUT_SCALE_TO_FIT),
                    FrameDropEffect.createDefaultFrameDropEffect(15f))))
                .build()
            val composition = Composition.Builder(EditedMediaItemSequence.Builder(item).build())
                .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL).build()
            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC)
                // Avoid the default in-app muxer's 400 KB reserved header on short clips.
                .setMuxerFactory(FrameworkMuxer.Factory())
                .setEncoderFactory(encoder).build()
            val progress = launch {
                val holder = ProgressHolder()
                while (isActive) {
                    onProgress(if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) holder.progress else null)
                    delay(250)
                }
            }
            try {
                suspendCancellableCoroutine<Unit> { continuation ->
                    transformer.addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (continuation.isActive) continuation.resume(Unit)
                        }
                        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                            if (continuation.isActive) continuation.resumeWithException(
                                IllegalStateException("บีบอัดวิดีโอไม่ได้ กรุณาลองคลิปอื่นหรือคลิปที่สั้นลง", exportException))
                        }
                    })
                    transformer.start(composition, output.path)
                }
            } finally {
                withContext(NonCancellable + Dispatchers.Main.immediate) { progress.cancel(); transformer.cancel() }
            }
        }
        require(output.length() > 0) { "บีบอัดวิดีโอไม่สำเร็จ" }
        if (output.length() >= source.length()) return attachment
        Files.move(output.toPath(), source.toPath(), StandardCopyOption.REPLACE_EXISTING)
        return attachment.copy(name = attachment.name.substringBeforeLast('.').take(116) + ".mp4",
            mime = "video/mp4", bytes = source.length())
    } catch (e: CancellationException) {
        throw e
    } catch (e: IllegalStateException) {
        // A playable original within the send limit remains usable on devices without an encoder.
        val exportError = e.cause as? ExportException
        if (attachment.bytes <= MAX_ATTACHMENT_BYTES && exportError?.errorCode in setOf(
                ExportException.ERROR_CODE_ENCODER_INIT_FAILED,
                ExportException.ERROR_CODE_ENCODING_FAILED,
                ExportException.ERROR_CODE_ENCODING_FORMAT_UNSUPPORTED)) return attachment
        throw e
    } finally { output.delete() }
}
