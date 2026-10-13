package com.sosapppro.chat

import com.sosapppro.domain.wireJson
import kotlinx.serialization.Serializable
import java.io.File
import java.security.MessageDigest

const val DIRECT_CHUNK_BYTES = 18_000
@Serializable data class DirectMedia(val caption: String, val fileName: String, val mime: String, val bytes: Long, val sha256: String)
@Serializable data class DirectChunk(val digest: String, val offset: Long, val data: String)
@Serializable data class DirectOffset(val digest: String, val offset: Long)
fun DirectMedia.validate() {
    require(caption.length <= 2000 && fileName.isNotBlank() && fileName.length <= 120)
    require(fileName.none { it.isISOControl() || it == '/' || it == '\\' })
    require(mime in CHAT_MIME_TYPES && bytes in 1..MAX_ATTACHMENT_BYTES && sha256.matches(Regex("[0-9a-f]{64}")))
}
fun DirectMessage.media(): DirectMedia? = runCatching {
    val packet = wireJson.decodeFromString<DirectPacket>(payload)
    if (packet.body.type == "MEDIA") wireJson.decodeFromString<DirectMedia>(packet.body.text) else null
}.getOrNull()
fun fileDigest(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(8192)
        while (true) { val n = input.read(buffer); if (n < 0) break; digest.update(buffer, 0, n) }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}
