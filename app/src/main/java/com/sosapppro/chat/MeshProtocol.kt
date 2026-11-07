package com.sosapppro.chat

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.sosapppro.data.IdentitySigner
import com.sosapppro.domain.*
import com.sosapppro.relay.verifyNodeSignature
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.security.*
import java.security.interfaces.RSAPublicKey
import java.security.spec.*
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.*

const val MESH_LIFETIME = 86_400_000L
const val MESH_CHUNK_BYTES = 12_000
private fun ByteArray.b64() = Base64.getEncoder().encodeToString(this)
private fun String.un64() = Base64.getDecoder().decode(this)
fun meshPublicKey(encoded: String): PublicKey {
    require(encoded.length <= 512)
    return KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(encoded.un64())).also {
        require((it as RSAPublicKey).modulus.bitLength() == 2048)
    }
}

/** The private decryption key stays in the account's Android Keystore entry. */
class MeshIdentity(private val keys: () -> KeyPair) {
    private val pair by lazy(keys)
    val publicKey get() = pair.public.encoded.b64()
    fun decrypt(packet: MeshPacket): DirectPacket {
        val secret = rsa(Cipher.DECRYPT_MODE, pair.private).doFinal(packet.body.wrappedKey.un64())
        require(secret.size == 32)
        val bytes = Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.DECRYPT_MODE, SecretKeySpec(secret, "AES"), GCMParameterSpec(128, packet.body.iv.un64()))
            updateAAD(packet.body.header.bytes()); doFinal(packet.body.ciphertext.un64())
        }
        return wireJson.decodeFromString<DirectPacket>(bytes.toString(Charsets.UTF_8)).also {
            require(it.verify() && it.body.sender == packet.body.header.sender && it.body.recipient == packet.body.header.recipient && it.body.id == packet.body.header.messageId)
            require(it.body.type in setOf("MESSAGE", "MEDIA", "CHUNK", "ACK", "READ", "READ_ACK"))
            require(packet.body.header.priority == when (it.body.type) { "ACK", "READ", "READ_ACK" -> 0; "CHUNK" -> 2; else -> 1 })
        }
    }
    companion object {
        fun android(alias: String) = MeshIdentity {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (!store.containsAlias(alias)) KeyPairGenerator.getInstance("RSA", "AndroidKeyStore").run {
                initialize(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_DECRYPT)
                    .setKeySize(2048).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_OAEP)
                    .setDigests(KeyProperties.DIGEST_SHA256).build())
                generateKeyPair()
            }
            KeyPair(store.getCertificate(alias).publicKey, store.getKey(alias, null) as PrivateKey)
        }
    }
}
// Explicit MGF1 SHA-1 is required for OAEP interoperability with Android Keystore (API 26+).
private fun rsa(mode: Int, key: Key) = Cipher.getInstance("RSA/ECB/OAEPPadding").apply {
    init(mode, key, OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA1, PSource.PSpecified.DEFAULT))
}

@Serializable data class MeshHeader(val id: String, val messageId: String, val sender: String, val recipient: String,
    val issuedAt: Long, val expiresAt: Long, val priority: Int, val sequence: Long, val replyKey: String)
@Serializable data class MeshBody(val header: MeshHeader, val wrappedKey: String, val iv: String, val ciphertext: String)
@Serializable data class MeshPacket(val kind: String = "MESH_V1", val body: MeshBody,
    val publicKey: String, val signature: String, val hops: Int = MAX_HOPS)
fun MeshHeader.bytes() = ("SOSAppPro/mesh/header/v1\n" + wireJson.encodeToString(this)).toByteArray(Charsets.UTF_8)
fun MeshBody.bytes() = ("SOSAppPro/mesh/v1\n" + wireJson.encodeToString(this)).toByteArray(Charsets.UTF_8)
fun MeshPacket.digest() = fingerprint(body.bytes())
fun MeshPacket.valid(now: Long): Boolean = runCatching {
    val h = body.header
    require(kind == "MESH_V1" && hops in 0..MAX_HOPS && UUID.fromString(h.id).toString() == h.id)
    require(UUID.fromString(h.messageId).toString() == h.messageId)
    require(h.sender != h.recipient && h.recipient.matches(Regex("[0-9a-f]{64}")))
    require(h.issuedAt > 0 && h.issuedAt <= now + 120_000 && h.expiresAt > now && h.expiresAt - h.issuedAt == MESH_LIFETIME)
    require(h.priority in 0..2 && h.sequence in 0..MAX_ATTACHMENT_BYTES)
    meshPublicKey(h.replyKey)
    require(body.wrappedKey.un64().size == 256 && body.iv.un64().size == 12 && body.ciphertext.length in 24..28_000)
    require(wireJson.encodeToString(this).toByteArray(Charsets.UTF_8).size <= 32_000)
    require(verifyNodeSignature(h.sender, publicKey, signature, body.bytes()))
}.isSuccess
fun sealMesh(packet: DirectPacket, recipientKey: String, signer: IdentitySigner, identity: MeshIdentity,
    now: Long, sequence: Long = 0): MeshPacket {
    require(packet.verify() && packet.body.sender == signer.nodeId)
    val secret = ByteArray(32).also(SecureRandom()::nextBytes)
    val iv = ByteArray(12).also(SecureRandom()::nextBytes)
    val header = MeshHeader(UUID.randomUUID().toString(), packet.body.id, signer.nodeId, packet.body.recipient, now, now + MESH_LIFETIME,
        if (packet.body.type in setOf("ACK", "READ", "READ_ACK")) 0 else if (packet.body.type == "CHUNK") 2 else 1, sequence, identity.publicKey)
    val encrypted = Cipher.getInstance("AES/GCM/NoPadding").run {
        init(Cipher.ENCRYPT_MODE, SecretKeySpec(secret, "AES"), GCMParameterSpec(128, iv))
        updateAAD(header.bytes()); doFinal(packet.encode().toByteArray(Charsets.UTF_8))
    }
    val body = MeshBody(header, rsa(Cipher.ENCRYPT_MODE, meshPublicKey(recipientKey)).doFinal(secret).b64(), iv.b64(), encrypted.b64())
    return MeshPacket(body = body, publicKey = signer.encodedPublicKey, signature = signer.signBytes(body.bytes())).also { require(it.valid(now)) }
}

@Serializable data class MeshReceipt(val kind: String = "MESH_RECEIPT_V1", val node: String, val id: String,
    val digest: String, val publicKey: String, val signature: String)
fun meshReceiptBytes(node: String, id: String, digest: String) = "SOSAppPro/mesh/receipt/v1\n$node\n$id\n$digest".toByteArray(Charsets.UTF_8)
