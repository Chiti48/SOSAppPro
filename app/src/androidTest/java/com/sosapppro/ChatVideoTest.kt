package com.sosapppro

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sosapppro.chat.*
import kotlinx.coroutines.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.RandomAccessFile
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ChatVideoTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val namespace = "video-test-${UUID.randomUUID()}"
    private val root = File(context.cacheDir, namespace).apply { mkdirs() }
    private val uploads = File(context.filesDir, "chat_uploads/$namespace")
    private val attachments = ChatAttachments(context, namespace)
    private fun fixture(name: String) = File(root, name).also { file ->
        InstrumentationRegistry.getInstrumentation().context.assets.open(name).use { input -> file.outputStream().use(input::copyTo) }
    }
    @After fun cleanup() { root.deleteRecursively(); uploads.deleteRecursively() }

    @Test fun oversizedPortraitVideoCompressesBeforeLimitAndKeepsOrientationDurationAndAudio() = runBlocking {
        val original = fixture("video-portrait.mp4")
        val encodedBytes = original.length()
        RandomAccessFile(original, "rw").use { it.setLength(11L * 1024 * 1024) }
        val digest = fileDigest(original)
        var progressSeen = false
        val started = System.nanoTime()
        val result = withTimeout(120_000) {
            attachments.import(Uri.fromFile(original), "portrait.mp4", "video/mp4", onVideoProgress = { progressSeen = true })
        }
        assertTrue(progressSeen)
        assertEquals("video/mp4", result.mime)
        assertTrue(result.name.endsWith(".mp4"))
        println("VIDEO_SIZE: $encodedBytes -> ${result.bytes}")
        assertTrue("Expect substantial reduction from encoded source, not just removed padding", result.bytes < encodedBytes / 2)
        assertEquals(result.bytes, File(result.path).length())
        assertEquals(digest, fileDigest(original))
        InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let { output ->
            File(output).mkdirs()
            File(result.path).copyTo(File(output, "compressed-portrait.mp4"), overwrite = true)
        }
        val metadata = MediaMetadataRetriever()
        try {
            metadata.setDataSource(result.path)
            var width = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)!!.toInt()
            var height = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)!!.toInt()
            val rotation = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toInt() ?: 0
            if (rotation == 90 || rotation == 270) { val swap = width; width = height; height = swap }
            assertTrue("Portrait must remain portrait: $width x $height", height > width)
            assertTrue(width <= 360 && height <= 640)
            assertEquals(4000.0, metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toDouble(), 250.0)
            assertEquals("yes", metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO))
            assertNotNull(metadata.getFrameAtTime(1_000_000)?.also { it.recycle() })
        } finally { metadata.release() }
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(result.path)
            val tracks = (0 until extractor.trackCount).map { extractor.getTrackFormat(it) }
            assertTrue(tracks.any { it.getString(MediaFormat.KEY_MIME) == "video/avc" })
            assertTrue(tracks.any { it.getString(MediaFormat.KEY_MIME) == "audio/mp4a-latm" })
            extractor.selectTrack(tracks.indexOfFirst { it.getString(MediaFormat.KEY_MIME) == "video/avc" })
            var frames = 0
            while (extractor.sampleTime >= 0) { frames++; extractor.advance() }
            assertTrue("4 second video should contain about 60 frames, got $frames", frames in 55..65)
        } finally { extractor.release() }
        assertTrue(uploads.listFiles()!!.none { it.name.endsWith(".compressed.mp4") })
        println("VIDEO_COMPRESSION: $encodedBytes -> ${result.bytes} bytes; prepare ${(System.nanoTime() - started) / 1_000_000} ms")
    }

    @Test fun silentLandscapeVideoStaysSilentAndPlayable() = runBlocking {
        val original = fixture("video-silent.mp4")
        val result = withTimeout(120_000) { attachments.import(Uri.fromFile(original), original.name, "video/mp4", optimizeImage = true) }
        println("SILENT_VIDEO_SIZE: ${original.length()} -> ${result.bytes}")
        assertTrue(result.bytes < original.length())
        val metadata = MediaMetadataRetriever()
        try {
            metadata.setDataSource(result.path)
            assertNotEquals("yes", metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO))
            assertNotNull(metadata.getFrameAtTime(1_000_000)?.also { it.recycle() })
        } finally { metadata.release() }
    }

    @Test fun cancelAndInvalidVideoLeaveNoDraftsAndPreserveOriginal() = runBlocking {
        val original = fixture("video-portrait.mp4")
        val digest = fileDigest(original)
        val started = CompletableDeferred<Unit>()
        val task = launch { attachments.import(Uri.fromFile(original), original.name, "video/mp4", onVideoProgress = { started.complete(Unit) }) }
        withTimeout(30_000) { started.await() }
        task.cancelAndJoin()
        assertTrue(uploads.listFiles()!!.isEmpty())
        assertEquals(digest, fileDigest(original))
        val invalid = File(root, "broken.mp4").apply { writeBytes(ByteArray(200_000)) }
        assertTrue(runCatching { attachments.import(Uri.fromFile(invalid), invalid.name, "video/mp4") }.isFailure)
        assertTrue(uploads.listFiles()!!.isEmpty())
    }

    @Test fun tinyVideoKeepsItsOriginalBytesWithoutWaitingForEncoding() = runBlocking {
        val original = fixture("video-tiny.mp4")
        assertTrue(original.length() < 128 * 1024)
        val result = attachments.import(Uri.fromFile(original), original.name, "video/mp4",
            onVideoProgress = { fail("Tiny clips should not start an encoder") })
        assertEquals(fileDigest(original), fileDigest(File(result.path)))
    }
}
