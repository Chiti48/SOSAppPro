package com.sosapppro

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.exifinterface.media.ExifInterface
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sosapppro.chat.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Random
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class NearbyImageTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val namespace = "image-test-${UUID.randomUUID()}"
    private val root = File(context.cacheDir, namespace).apply { mkdirs() }
    private val attachments = ChatAttachments(context, namespace)

    @After fun cleanup() { root.deleteRecursively(); File(context.filesDir, "chat_uploads/$namespace").deleteRecursively() }

    private fun image(name: String, alpha: Boolean = false): File {
        val bitmap = Bitmap.createBitmap(if (alpha) 1536 else 2048, if (alpha) 1152 else 1536, Bitmap.Config.ARGB_8888)
        val random = Random(7)
        val pixels = IntArray(bitmap.width * bitmap.height) {
            (if (alpha) 0x80000000.toInt() else 0xff000000.toInt()) or random.nextInt(0x1000000)
        }
        bitmap.setPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        bitmap.setHasAlpha(alpha)
        val file = File(root, name)
        try { file.outputStream().use { assertTrue(bitmap.compress(if (alpha) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 95, it)) } }
        finally { bitmap.recycle() }
        assertTrue(file.length() > 256 * 1024)
        return file
    }

    @Test fun nearbyPhotoIsSmallerCorrectlyOrientedAndOriginalAndCloudImportStayIntact() = runBlocking {
        val original = image("camera.jpg")
        ExifInterface(original.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString()); saveAttributes()
        }
        val digest = fileDigest(original)
        val cloud = attachments.import(Uri.fromFile(original), "camera.jpg", "image/jpeg")
        assertEquals(digest, fileDigest(File(cloud.path)))
        val nearby = attachments.import(Uri.fromFile(original), "camera.jpg", "image/jpeg", optimizeImage = true)
        assertTrue("Large photos should need far fewer radio chunks", nearby.bytes < original.length() / 4)
        assertTrue(nearby.bytes <= 128 * 1024)
        assertEquals(nearby.bytes, File(nearby.path).length())
        assertEquals("image/jpeg", nearby.mime)
        val bitmap = BitmapFactory.decodeFile(nearby.path)!!
        try {
            assertTrue(bitmap.height <= 1280)
            assertTrue(bitmap.width < bitmap.height)
            assertEquals(0.75, bitmap.width.toDouble() / bitmap.height, 0.01)
        }
        finally { bitmap.recycle() }
        assertEquals(digest, fileDigest(original))
        assertTrue(File(nearby.path).parentFile!!.listFiles()!!.none { it.name.endsWith(".optimized") })
        println("Nearby photo bytes: ${original.length()} -> ${nearby.bytes}; 18 KB chunks: ${(original.length() + DIRECT_CHUNK_BYTES - 1) / DIRECT_CHUNK_BYTES} -> ${(nearby.bytes + DIRECT_CHUNK_BYTES - 1) / DIRECT_CHUNK_BYTES}")
    }

    @Test fun transparentPngStaysTransparentWithMatchingFileNameAndMime() = runBlocking {
        val original = image("transparent.png", alpha = true)
        val nearby = attachments.import(Uri.fromFile(original), "x".repeat(116) + ".png", "image/png", optimizeImage = true)
        assertEquals("image/webp", nearby.mime)
        assertTrue(nearby.name.endsWith(".webp"))
        assertTrue(nearby.name.length <= 120)
        assertTrue(nearby.bytes < original.length())
        val bitmap = BitmapFactory.decodeFile(nearby.path)!!
        try { assertTrue(bitmap.hasAlpha()); assertEquals(128, bitmap.getPixel(100, 100) ushr 24) }
        finally { bitmap.recycle() }
    }

    @Test fun cameraOriginalOverTenMegabytesIsOptimizedBeforeTheSendLimit() = runBlocking {
        val original = image("large-camera.jpg")
        java.io.RandomAccessFile(original, "rw").use { it.setLength(11L * 1024 * 1024) }
        val before = fileDigest(original)
        val nearby = attachments.import(Uri.fromFile(original), "large-camera.jpg", "image/jpeg", optimizeImage = true)
        assertTrue(nearby.bytes <= 128 * 1024)
        assertNotNull(BitmapFactory.decodeFile(nearby.path)?.also { it.recycle() })
        assertEquals(before, fileDigest(original))
        assertTrue(runCatching { attachments.import(Uri.fromFile(original), "large-camera.jpg", "image/jpeg") }.isFailure)
    }

    @Test fun smallPhotosDocumentsWebpAndUndecodableImagesAreNotReencoded() = runBlocking {
        val tiny = File(root, "tiny.jpg")
        val bitmap = Bitmap.createBitmap(20, 10, Bitmap.Config.ARGB_8888)
        try { tiny.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) } }
        finally { bitmap.recycle() }
        val small = attachments.import(Uri.fromFile(tiny), "tiny.jpg", "image/jpeg", optimizeImage = true)
        assertEquals(fileDigest(tiny), fileDigest(File(small.path)))
        for (mime in listOf("text/plain", "image/webp", "image/jpeg")) {
            val input = File(root, "original").apply { writeBytes(ByteArray(300_000) { (it % 251).toByte() }) }
            val imported = attachments.import(Uri.fromFile(input), "original", mime, optimizeImage = true)
            assertEquals(mime, imported.mime)
            assertEquals(fileDigest(input), fileDigest(File(imported.path)))
        }
    }
}
