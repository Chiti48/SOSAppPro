package com.sosapppro.chat

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.util.UUID

const val MAX_ATTACHMENT_BYTES = 10L * 1024 * 1024
val CHAT_MIME_TYPES = arrayOf("image/jpeg", "image/png", "image/webp", "video/mp4", "video/3gpp", "video/webm",
    "audio/mp4", "audio/mpeg", "audio/ogg", "audio/wav", "audio/x-wav", "audio/3gpp",
    "application/pdf", "text/plain", "text/vcard", "text/x-vcard", "application/msword",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "application/vnd.ms-excel", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "application/vnd.ms-powerpoint", "application/vnd.openxmlformats-officedocument.presentationml.presentation")
data class ChatAttachment(val path: String, val name: String, val mime: String, val bytes: Long)

class ChatAttachments(private val context: Context, namespace: String) {
    private val folder = File(context.filesDir, "chat_uploads/$namespace").apply { mkdirs() }
    suspend fun import(uri: Uri, nameOverride: String? = null, mimeOverride: String? = null,
        optimizeImage: Boolean = false, onVideoProgress: (Int?) -> Unit = {}): ChatAttachment = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val mime = mimeOverride ?: resolver.getType(uri).orEmpty()
        require(mime in CHAT_MIME_TYPES) { "ไม่รองรับไฟล์ชนิดนี้ กรุณาเลือกภาพ วิดีโอ เสียง หรือเอกสารที่รองรับ" }
        val name = (nameOverride ?: resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }).orEmpty().replace(Regex("[\\p{Cntrl}/\\\\]"), "_").take(120).ifBlank { "attachment" }
        val file = File(folder, UUID.randomUUID().toString())
        // Camera originals can exceed the send limit; shrink the private draft first.
        val importLimit = when {
            mime.startsWith("video/") -> 256L * 1024 * 1024
            optimizeImage && mime in setOf("image/jpeg", "image/png") -> 32L * 1024 * 1024
            else -> MAX_ATTACHMENT_BYTES
        }
        try {
            var size = 0L
            requireNotNull(resolver.openInputStream(uri)).use { input -> file.outputStream().use { output ->
                val buffer = ByteArray(8192)
                while (true) {
                    ensureActive()
                    val count = input.read(buffer); if (count < 0) break
                    size += count; require(size <= importLimit) { "ไฟล์ต้นฉบับต้องไม่เกิน ${importLimit / (1024 * 1024)} MB" }
                    output.write(buffer, 0, count)
                }
            } }
            require(size > 0) { "ไฟล์ว่างเปล่า" }
            val attachment = ChatAttachment(file.absolutePath, name, mime, size)
            (when {
                mime.startsWith("video/") -> prepareChatVideo(context, attachment, onVideoProgress)
                optimizeImage -> prepareNearbyImage(attachment)
                else -> attachment
            }).also {
                require(it.bytes <= MAX_ATTACHMENT_BYTES) { "ไฟล์หลังเตรียมยังเกิน 10 MB กรุณาเลือกคลิปที่สั้นลงหรือไฟล์ที่เล็กลง" }
            }
        } catch (e: Exception) { file.delete(); throw e }
    }
    fun discard(attachment: ChatAttachment) {
        val file = File(attachment.path)
        if (file.parentFile?.canonicalFile == folder.canonicalFile) file.delete()
    }
}
