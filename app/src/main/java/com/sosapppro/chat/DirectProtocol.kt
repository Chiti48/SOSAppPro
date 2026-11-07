package com.sosapppro.chat

import com.sosapppro.data.IdentitySigner
import com.sosapppro.domain.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.UUID

/** Signed chat content: direct authenticated links or encrypted MeshPacket envelopes. */
@Serializable
data class DirectBody(val type: String, val id: String, val sender: String, val recipient: String,
    val name: String, val text: String, val createdAt: Long, val protocol: Int = 1)

@Serializable
data class DirectPacket(val kind: String = "CHAT_V1", val body: DirectBody,
    val publicKey: String, val signature: String)

fun DirectBody.bytes() = ("SOSAppPro/direct-chat/v1\n" + wireJson.encodeToString(this)).toByteArray(Charsets.UTF_8)
fun IdentitySigner.signDirect(body: DirectBody) = DirectPacket(body = body,
    publicKey = encodedPublicKey, signature = signBytes(body.bytes()))
fun DirectPacket.encode() = wireJson.encodeToString(this)
fun DirectPacket.digest() = fingerprint(encode().toByteArray(Charsets.UTF_8))

fun DirectPacket.verify(): Boolean = runCatching {
    require(kind == "CHAT_V1" && body.protocol == 1)
    require(body.type in setOf("PROOF", "MESSAGE", "ACK", "MEDIA", "CHUNK", "OFFSET", "READ", "READ_ACK"))
    require(UUID.fromString(body.id).toString() == body.id)
    require(body.sender.matches(Regex("[0-9a-f]{64}")))
    require(body.name.isNotBlank() && body.name.length <= 40 && body.createdAt > 0)
    if (body.type == "PROOF") require(body.recipient.isEmpty() && body.text.matches(Regex("[0-9a-f]{64}")))
    else {
        require(body.recipient.matches(Regex("[0-9a-f]{64}")))
        require(body.recipient != body.sender)
        when (body.type) {
            "MESSAGE" -> require(body.text.isNotBlank() && body.text.length <= 2000)
            "MEDIA" -> { require(body.text.length <= 15000); wireJson.decodeFromString<DirectMedia>(body.text).validate() }
            "CHUNK" -> {
                require(body.text.length <= 25000)
                val chunk = wireJson.decodeFromString<DirectChunk>(body.text)
                require(chunk.digest.matches(Regex("[0-9a-f]{64}")) && chunk.offset in 0 until MAX_ATTACHMENT_BYTES)
                require(chunk.data.length in 1..24000)
            }
            "OFFSET" -> {
                require(body.text.length <= 200)
                val offset = wireJson.decodeFromString<DirectOffset>(body.text)
                require(offset.digest.matches(Regex("[0-9a-f]{64}")) && offset.offset in 0..MAX_ATTACHMENT_BYTES)
            }
            else -> require(body.text.matches(Regex("[0-9a-f]{64}")))
        }
    }
    require(publicKey.length <= 512 && signature.length <= 256)
    val keyBytes = Base64.getDecoder().decode(publicKey)
    require(fingerprint(keyBytes) == body.sender)
    val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(keyBytes))
    Signature.getInstance("SHA256withECDSA").run {
        initVerify(key); update(body.bytes()); verify(Base64.getDecoder().decode(signature))
    }
}.getOrDefault(false)
