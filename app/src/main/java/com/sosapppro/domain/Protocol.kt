package com.sosapppro.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.UUID

val wireJson = Json { encodeDefaults = true; ignoreUnknownKeys = false }
const val DAY_MS = 86_400_000L
const val MAX_HOPS = 8

@Serializable
data class SosBody(
    val protocol: Int = 1,
    val id: String,
    val originNodeId: String,
    val localUuid: String,
    val authorName: String,
    val text: String,
    val revision: Long,
    val createdAt: Long,
    val updatedAt: Long,
    val expiresAt: Long,
    val active: Boolean,
    val deleted: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracy: Float? = null,
    val capturedAt: Long? = null,
)

@Serializable
data class SignedSos(val body: SosBody, val publicKey: String, val signature: String)

@Serializable
data class Packet(
    val kind: String,
    val sos: SignedSos? = null,
    val hops: Int = MAX_HOPS,
    val messageId: String? = null,
    val revision: Long? = null,
    val digest: String? = null,
)

fun fingerprint(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes)
    .joinToString("") { "%02x".format(it) }
fun SignedSos.digest() = fingerprint(wireJson.encodeToString(this).toByteArray(Charsets.UTF_8))
fun SosBody.canonicalBytes() = wireJson.encodeToString(this).toByteArray(Charsets.UTF_8)

fun validateBody(body: SosBody) {
    require(body.protocol == 1) { "รุ่นข้อความไม่รองรับ" }
    require(runCatching { UUID.fromString(body.id); UUID.fromString(body.localUuid) }.isSuccess)
    require(body.originNodeId.matches(Regex("[0-9a-f]{64}")))
    require(body.authorName.isNotBlank() && body.authorName.length <= 40)
    require(body.text.isNotBlank() && body.text.length <= 240)
    require(body.revision in 1..1_000_000)
    require(body.createdAt > 0 && body.updatedAt >= body.createdAt)
    require(body.expiresAt > body.updatedAt && body.expiresAt - body.updatedAt <= DAY_MS)
    require(!body.deleted || !body.active)
    val noLocation = body.latitude == null && body.longitude == null && body.accuracy == null && body.capturedAt == null
    val validLocation = body.latitude?.let { it.isFinite() && it in -90.0..90.0 } == true &&
        body.longitude?.let { it.isFinite() && it in -180.0..180.0 } == true &&
        body.accuracy?.let { it.isFinite() && it in 0f..100_000f } == true &&
        body.capturedAt?.let { it > 0 && it <= body.updatedAt } == true
    require(noLocation || validLocation)
}

fun SignedSos.verify(): Boolean = runCatching {
    validateBody(body)
    require(publicKey.length <= 512 && signature.length <= 256)
    val keyBytes = Base64.getDecoder().decode(publicKey)
    require(fingerprint(keyBytes) == body.originNodeId)
    val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(keyBytes))
    Signature.getInstance("SHA256withECDSA").run {
        initVerify(key); update(body.canonicalBytes()); verify(Base64.getDecoder().decode(signature))
    }
}.getOrDefault(false)

/** Revisions, never wall clocks, decide which immutable incident version wins. */
fun acceptsUpdate(current: SosBody?, incoming: SosBody): Boolean = current == null ||
    (current.originNodeId == incoming.originNodeId && current.localUuid == incoming.localUuid &&
        current.createdAt == incoming.createdAt && incoming.revision > current.revision &&
        (!current.deleted || incoming.deleted) && (!incoming.active || current.active))

fun isCleanupEligible(active: Boolean, pending: Boolean, cloudAck: Long, revision: Long, updatedAt: Long, now: Long): Boolean =
    !active && !pending && cloudAck >= revision && now - updatedAt > 7 * DAY_MS
