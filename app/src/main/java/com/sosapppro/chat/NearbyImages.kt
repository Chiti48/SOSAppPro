package com.sosapppro.chat

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.core.graphics.scale
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.IOException

private const val NEARBY_IMAGE_EDGE = 1280
private const val NEARBY_IMAGE_BYTES = 256 * 1024

/** Runs on the import IO dispatcher and changes only our private draft, never the gallery original. */
internal fun prepareNearbyImage(attachment: ChatAttachment): ChatAttachment {
    // WebP can be animated; keep it intact, along with videos and documents.
    if (attachment.mime !in setOf("image/jpeg", "image/png") || attachment.bytes <= NEARBY_IMAGE_BYTES) return attachment
    val source = File(attachment.path)
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(source.path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return attachment
    val options = BitmapFactory.Options().apply {
        inSampleSize = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / inSampleSize > NEARBY_IMAGE_EDGE * 2) inSampleSize *= 2
    }
    var bitmap = BitmapFactory.decodeFile(source.path, options) ?: return attachment
    val output = File(source.parentFile, "${source.name}.optimized")
    try {
        val orientation = try {
            ExifInterface(source.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } catch (_: IOException) { ExifInterface.ORIENTATION_NORMAL }
        val transform = Matrix().apply {
            when (orientation) {
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
                ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> { setRotate(90f); postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
                ExifInterface.ORIENTATION_TRANSVERSE -> { setRotate(270f); postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(270f)
            }
            val scale = minOf(1f, NEARBY_IMAGE_EDGE.toFloat() / maxOf(bitmap.width, bitmap.height))
            postScale(scale, scale)
        }
        val resized = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, transform, true)
        if (resized !== bitmap) { bitmap.recycle(); bitmap = resized }
        val alpha = bitmap.hasAlpha()
        @Suppress("DEPRECATION")
        val format = if (alpha) Bitmap.CompressFormat.WEBP else Bitmap.CompressFormat.JPEG
        var quality = 82
        while (true) {
            output.outputStream().use { check(bitmap.compress(format, quality, it)) { "เตรียมรูปไม่สำเร็จ" } }
            if (output.length() <= NEARBY_IMAGE_BYTES || maxOf(bitmap.width, bitmap.height) <= 640) break
            if (quality > 62) quality -= 10 else {
                val smaller = bitmap.scale((bitmap.width * 0.8f).toInt().coerceAtLeast(1),
                    (bitmap.height * 0.8f).toInt().coerceAtLeast(1), true)
                bitmap.recycle(); bitmap = smaller
            }
        }
        if (output.length() >= source.length()) return attachment
        check(output.renameTo(source)) { "บันทึกรูปไม่สำเร็จ" }
        val extension = if (alpha) ".webp" else ".jpg"
        return attachment.copy(name = attachment.name.substringBeforeLast('.', attachment.name).take(120 - extension.length) + extension,
            mime = if (alpha) "image/webp" else "image/jpeg", bytes = source.length())
    } finally { bitmap.recycle(); output.delete() }
}
