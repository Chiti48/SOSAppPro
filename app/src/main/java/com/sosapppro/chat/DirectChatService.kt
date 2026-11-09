package com.sosapppro.chat

import androidx.room.withTransaction
import com.sosapppro.data.*
import com.sosapppro.domain.*
import java.util.UUID
import java.util.Base64
import java.io.File
import java.io.RandomAccessFile
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString

class DirectChatService(private val db: SosDatabase, private val signer: IdentitySigner, private val files: File? = null,
    private val onChanged: () -> Unit = {}, private val onMessageReceived: (DirectMessage) -> Unit = {}) {
    val dao = db.directDao()
    val nodeId get() = signer.nodeId
    val canAttach get() = files != null
    fun hopTraces() = db.traceDao().watch()
    fun deliveryProgress(peer: String) = db.meshDao().deliveryProgress(peer)
    private val mediaLock = Mutex()
    // Only authenticated chunks enter this bounded reorder buffer. Durable OFFSETs
    // still come from disk; losing this cache on restart simply requests those bytes again.
    private val reorderedChunks = linkedMapOf<Pair<String, Long>, ByteArray>()
    fun attachmentFile(message: DirectMessage): File {
        require(UUID.fromString(message.id).toString() == message.id)
        return File(requireNotNull(files) { "ยังไม่พร้อมเก็บไฟล์แนบ" }.apply { mkdirs() }, "${message.id}.bin")
    }

    private suspend fun packet(type: String, id: String, recipient: String, text: String): DirectPacket {
        val user = requireNotNull(db.dao().user())
        return signer.signDirect(DirectBody(type, id, nodeId, recipient,
            user.displayName.ifBlank { "ผู้ใช้ชั่วคราว" }, text, System.currentTimeMillis()))
    }
    suspend fun open(sos: MessageEntity): String {
        require(!sos.mine && sos.signed().verify())
        val body = sos.signed().body
        db.withTransaction {
            dao.saveRoom(DirectRoom(body.originNodeId, body.authorName, System.currentTimeMillis()))
        }
        return body.originNodeId
    }
    suspend fun sendSosHelp(sos: MessageEntity): String {
        val peer = db.withTransaction {
            val latest = requireNotNull(db.dao().message(sos.id)) { "ไม่พบคำขอ SOS" }
            require(latest.active && !latest.deleted) { "คำขอ SOS นี้ปิดแล้ว" }
            queueSosReply(latest, "กำลังไปช่วยเหลือ")
        }
        onChanged()
        return peer
    }

    /** Called inside the transaction that accepts a case or records a quick reply. */
    internal suspend fun queueSosReply(sos: MessageEntity, text: String): String {
        val peer = open(sos)
        enqueue(peer, text, null)
        return peer
    }
    suspend fun openRescuer(nodeId: String): String {
        val node = requireNotNull(db.nearbyDao().node(nodeId)) { "ไม่พบผู้ช่วยเหลือ" }
        require(node.nodeId != this.nodeId)
        dao.saveRoom(DirectRoom(node.nodeId, node.name, System.currentTimeMillis()))
        return node.nodeId
    }
    suspend fun send(peer: String, text: String, attachment: ChatAttachment? = null) {
        enqueue(peer, text, attachment)
        onChanged()
    }
    private suspend fun enqueue(peer: String, text: String, attachment: ChatAttachment?) {
        require(dao.room(peer) != null) { "ไม่พบอุปกรณ์คู่สนทนา" }
        val id = UUID.randomUUID().toString()
        var copied: File? = null
        try {
        val content = if (attachment == null) text.trim() else {
            require(attachment.mime in CHAT_MIME_TYPES && attachment.bytes in 1..MAX_ATTACHMENT_BYTES)
            val original = File(attachment.path)
            require(original.isFile && original.length() == attachment.bytes)
            val target = File(requireNotNull(files).apply { mkdirs() }, "$id.bin")
            try { original.copyTo(target); copied = target } catch (e: Exception) { target.delete(); throw e }
            wireJson.encodeToString(DirectMedia(text.trim(), attachment.name, attachment.mime, target.length(), fileDigest(target)))
        }
        val packet = packet(if (attachment == null) "MESSAGE" else "MEDIA", id, peer, content)
        require(packet.verify()) { "พิมพ์ข้อความ 1–2,000 ตัวอักษร" }
        db.withTransaction {
            com.sosapppro.location.decodeLocation(text.trim())?.takeIf { it.live && attachment == null }?.let { dao.removePendingLocation(peer, it.prefix() + "%") }
            require(dao.pendingCount() < 10_000) { "พื้นที่คิวแชตเต็ม" }
            dao.insert(DirectMessage(packet.body.id, peer, text.trim(), packet.body.createdAt,
                packet.body.createdAt, true, packet.encode()))
            dao.saveRoom(requireNotNull(dao.room(peer)).copy(updatedAt = packet.body.createdAt))
        }
        } catch (e: Exception) { copied?.delete(); throw e }
    }
    suspend fun proof(challenge: String, binding: String) = packet("PROOF", challenge, "", binding)

    suspend fun markVisibleRead(peer: String, ids: List<String>) {
        if (ids.isEmpty()) return
        dao.markVisibleRead(peer, ids, System.currentTimeMillis())
        onChanged()
    }

    suspend fun readReceipt(message: DirectMessage): DirectPacket {
        require(!message.mine && message.delivered && message.readAt > 0)
        return packet("READ", message.id, message.peerNodeId,
            wireJson.decodeFromString<DirectPacket>(message.payload).digest())
    }

    /** Caller must bind the endpoint to a public key by challenge/response first. */
    suspend fun receive(packet: DirectPacket, authenticatedNode: String): DirectPacket? {
        require(packet.verify() && packet.body.sender == authenticatedNode && packet.body.recipient == nodeId)
        val body = packet.body
        if (body.type == "MEDIA" || body.type == "CHUNK") return mediaLock.withLock { receiveMedia(packet) }
        when (body.type) {
            "MESSAGE" -> {
                var inserted = false
                db.withTransaction {
                    val old = dao.message(body.id)
                    if (old != null) require(!old.mine && old.payload == packet.encode())
                    else {
                        check(dao.pendingCount() < 10_000) { "พื้นที่คิวแชตเต็ม" }
                        val now = System.currentTimeMillis()
                        dao.saveRoom(DirectRoom(body.sender, body.name, now))
                        dao.insert(DirectMessage(body.id, body.sender, body.text, body.createdAt, now,
                            false, packet.encode(), delivered = true, seen = false))
                        inserted = true
                    }
                }
                if (inserted) {
                    onMessageReceived(requireNotNull(dao.message(body.id)))
                    onChanged()
                }
                // A receiver ACK is sent only after the message transaction commits, also on retries.
                return packet("ACK", body.id, body.sender, packet.digest())
            }
            "ACK" -> db.withTransaction {
                val old = dao.message(body.id)
                if (old != null && old.mine && old.peerNodeId == body.sender &&
                    wireJson.decodeFromString<DirectPacket>(old.payload).digest() == body.text)
                    dao.acknowledge(body.id, body.sender)
            }
            "READ", "READ_ACK" -> {
                val accepted = db.withTransaction {
                    val old = dao.message(body.id) ?: return@withTransaction false
                    if (old.peerNodeId != body.sender || old.mine != (body.type == "READ") ||
                        wireJson.decodeFromString<DirectPacket>(old.payload).digest() != body.text)
                        return@withTransaction false
                    if (body.type == "READ") dao.confirmRead(body.id, body.sender, body.createdAt)
                    else dao.acknowledgeRead(body.id, body.sender)
                    true
                }
                if (accepted && body.type == "READ") return packet("READ_ACK", body.id, body.sender, body.text)
            }
            else -> error("Unexpected chat packet")
        }
        return null
    }

    /** A signed offset only controls transfer of the same signed manifest to the intended recipient. */
    suspend fun nextChunk(offsetPacket: DirectPacket, peer: String): DirectPacket? {
        require(offsetPacket.verify() && offsetPacket.body.type == "OFFSET" && offsetPacket.body.sender == peer && offsetPacket.body.recipient == nodeId)
        val old = dao.message(offsetPacket.body.id) ?: return null
        require(old.mine && old.peerNodeId == peer)
        if (old.delivered) return null
        val manifest = wireJson.decodeFromString<DirectPacket>(old.payload)
        val media = requireNotNull(old.media())
        val offset = wireJson.decodeFromString<DirectOffset>(offsetPacket.body.text)
        require(offset.digest == manifest.digest() && offset.offset < media.bytes)
        return chunk(old, offset.offset, DIRECT_CHUNK_BYTES)
    }
    suspend fun chunk(old: DirectMessage, offset: Long, chunkBytes: Int = MESH_CHUNK_BYTES): DirectPacket {
        require(old.mine && offset >= 0 && chunkBytes in 1..DIRECT_CHUNK_BYTES)
        val manifest = wireJson.decodeFromString<DirectPacket>(old.payload)
        val media = requireNotNull(old.media())
        require(offset < media.bytes)
        val file = attachmentFile(old)
        require(file.isFile && file.length() == media.bytes) { "ไม่พบไฟล์ต้นฉบับ" }
        val bytes = ByteArray(minOf(chunkBytes.toLong(), media.bytes - offset).toInt())
        RandomAccessFile(file, "r").use { it.seek(offset); it.readFully(bytes) }
        return packet("CHUNK", old.id, old.peerNodeId, wireJson.encodeToString(DirectChunk(manifest.digest(), offset, Base64.getEncoder().encodeToString(bytes))))
    }
    fun receivedBytes(message: DirectMessage): Long {
        val target = attachmentFile(message)
        return if (target.isFile) target.length() else File(target.parentFile, "${message.id}.part").length()
    }
    private suspend fun receiveMedia(incoming: DirectPacket): DirectPacket {
        val body = incoming.body
        if (body.type == "MEDIA") db.withTransaction {
            val old = dao.message(body.id)
            if (old != null) require(!old.mine && old.payload == incoming.encode())
            else {
                check(files != null && dao.pendingCount() < 10_000) { "พื้นที่รับไฟล์ไม่พร้อม" }
                val media = wireJson.decodeFromString<DirectMedia>(body.text)
                val now = System.currentTimeMillis()
                dao.saveRoom(DirectRoom(body.sender, body.name, now))
                dao.insert(DirectMessage(body.id, body.sender, media.caption, body.createdAt, now, false, incoming.encode(), delivered = false, seen = false))
            }
        }
        val message = requireNotNull(dao.message(body.id))
        require(!message.mine && message.peerNodeId == body.sender)
        val media = requireNotNull(message.media())
        val manifest = wireJson.decodeFromString<DirectPacket>(message.payload)
        val target = attachmentFile(message)
        if (target.isFile && target.length() == media.bytes && fileDigest(target) == media.sha256) {
            dao.completeFile(message.id)
            if (!message.delivered) {
                onMessageReceived(message.copy(delivered = true))
                onChanged()
            }
            return packet("ACK", message.id, body.sender, manifest.digest())
        }
        val part = File(target.parentFile, "${message.id}.part")
        if (body.type == "CHUNK") {
            val chunk = wireJson.decodeFromString<DirectChunk>(body.text)
            require(chunk.digest == manifest.digest())
            val data = Base64.getDecoder().decode(chunk.data)
            require(data.size in 1..DIRECT_CHUNK_BYTES && chunk.offset + data.size <= media.bytes)
            if (chunk.offset + data.size > part.length()) {
                reorderedChunks[message.id to chunk.offset] = data
                while (reorderedChunks.size > 32) reorderedChunks.remove(reorderedChunks.keys.first())
                val ready = reorderedChunks.entries.filter { it.key.first == message.id }.sortedBy { it.key.second }
                if (ready.firstOrNull()?.key?.second?.let { it <= part.length() } == true) {
                    check(requireNotNull(files).usableSpace > ready.sumOf { it.value.size } + 1024 * 1024) { "พื้นที่จัดเก็บไม่พอ" }
                    RandomAccessFile(part, "rw").use { output ->
                        output.seek(output.length())
                        for ((key, bytes) in ready) {
                            if (key.second > output.length()) break
                            val skip = (output.length() - key.second).coerceAtMost(bytes.size.toLong()).toInt()
                            output.write(bytes, skip, bytes.size - skip)
                        }
                        output.fd.sync()
                    }
                    reorderedChunks.entries.removeAll { it.key.first == message.id && it.key.second + it.value.size <= part.length() }
                }
            }
        }
        if (part.length() == media.bytes) {
            reorderedChunks.keys.removeAll { it.first == message.id }
            if (fileDigest(part) == media.sha256) {
                check(part.renameTo(target)) { "บันทึกไฟล์ไม่สำเร็จ" }
                dao.completeFile(message.id)
                if (!message.delivered) onMessageReceived(message.copy(delivered = true))
                onChanged()
                return packet("ACK", message.id, body.sender, manifest.digest())
            }
            check(part.delete())
        }
        return packet("OFFSET", message.id, body.sender, wireJson.encodeToString(DirectOffset(manifest.digest(), part.length())))
    }
}
