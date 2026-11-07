package com.sosapppro.cloud

import android.net.Uri
import com.google.firebase.firestore.FieldValue
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageMetadata
import com.sosapppro.chat.*
import com.sosapppro.data.UserEntity
import com.sosapppro.domain.wireJson
import kotlinx.coroutines.tasks.await
import java.io.File
import java.security.MessageDigest
import java.util.Base64

/** The account owner backs up their own copy, including received messages, under their device ID. */
class NearbyBackup(private val cloud: CloudBackend) {
    suspend fun upload(user: UserEntity, message: DirectMessage, file: File?) = cloud.transfers.transfer {
        val uid = cloud.auth?.currentUser?.uid ?: throw AccountRequired()
        if (user.cloudUid != uid) throw AccountRequired()
        val db = cloud.firestore ?: throw CloudNotConfigured()
        val packet = wireJson.decodeFromString<DirectPacket>(message.payload)
        require(packet.verify() && packet.body.type in setOf("MESSAGE", "MEDIA"))
        require(packet.body.id == message.id)
        require(if (message.mine) packet.body.sender == user.nodeId && packet.body.recipient == message.peerNodeId
            else packet.body.recipient == user.nodeId && packet.body.sender == message.peerNodeId)
        val media = message.media()
        require(message.mine || message.delivered)
        val path = if (media == null) "" else "nearby/$uid/${user.localUuid}/${message.id}"
        if (media != null) {
            val source = requireNotNull(file)
            require(source.isFile && source.length() == media.bytes && fileDigest(source) == media.sha256) { "ไฟล์สำรองไม่ครบ" }
            val storage = cloud.storage ?: throw CloudNotConfigured()
            val ref = storage.reference.child(path)
            val existing = try { ref.metadata.await() } catch (e: StorageException) {
                if (e.errorCode != StorageException.ERROR_OBJECT_NOT_FOUND) throw e
                null
            }
            if (existing == null) {
                val upload = ref.putFile(Uri.fromFile(source), StorageMetadata.Builder()
                    .setContentType(media.mime).setCustomMetadata("sha256", media.sha256).build())
                try { upload.await() } finally { if (!upload.isComplete) upload.cancel() }
            }
            val server = ref.metadata.await()
            val digest = MessageDigest.getInstance("MD5")
            source.inputStream().use { input -> val buffer = ByteArray(8192); var size = input.read(buffer)
                while (size >= 0) { digest.update(buffer, 0, size); size = input.read(buffer) } }
            val md5 = Base64.getEncoder().encodeToString(digest.digest())
            if (server.sizeBytes != media.bytes || server.contentType != media.mime || server.md5Hash != md5 ||
                server.getCustomMetadata("sha256") != media.sha256) throw RevisionConflict()
        }
        val document = db.collection("users").document(uid).collection("devices").document(user.localUuid)
            .collection("nearbyMessages").document(message.id)
        val values: Map<String, Any> = mapOf("id" to message.id, "ownerUid" to uid, "localUuid" to user.localUuid,
            "nodeId" to user.nodeId, "peerNodeId" to message.peerNodeId, "mine" to message.mine,
            "payload" to message.payload, "digest" to packet.digest(), "createdAt" to message.createdAt,
            "fileName" to (media?.fileName ?: ""), "mime" to (media?.mime ?: ""), "bytes" to (media?.bytes ?: 0L),
            "sha256" to (media?.sha256 ?: ""), "storagePath" to path)
        // This transaction requires the server; cached reads and Storage upload alone cannot set Synced.
        db.runTransaction { tx ->
            val server = tx.get(document)
            if (server.exists()) {
                if (values.any { (key, value) -> server.get(key) != value }) throw RevisionConflict()
            } else tx.set(document, values + ("serverAt" to FieldValue.serverTimestamp()))
            true
        }.await()
    }
}
