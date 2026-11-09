package com.sosapppro.chat

import androidx.room.withTransaction
import com.sosapppro.data.*
import com.sosapppro.domain.*
import com.sosapppro.relay.verifyNodeSignature
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString

/** Durable encrypted store-and-forward. Custody receipts never mark a chat delivered. */
class MeshChatService(private val db: SosDatabase, private val signer: IdentitySigner,
    private val identity: MeshIdentity, private val direct: DirectChatService,
    private val now: () -> Long = System::currentTimeMillis,
    private val trace: com.sosapppro.relay.HopTraceService? = null) {
    val dao = db.meshDao()
    private val lock = Mutex()
    private var incomingCursor: MeshFrame? = null
    val nodeId get() = signer.nodeId
    private suspend fun save(packet: MeshPacket, source: String? = null) {
        val h = packet.body.header
        val encoded = wireJson.encodeToString(packet)
        // Leave a small reserve for recipient ACKs when attachment traffic fills the queue.
        require(dao.bytes() + encoded.length < if (h.priority == 0) 129L * 1024 * 1024 else 128L * 1024 * 1024) { "คิวส่งต่อเต็ม" }
        dao.insert(MeshFrame(h.id, h.messageId, source, h.recipient, encoded, packet.digest(), h.expiresAt,
            packet.hops, h.priority, h.sequence))
        if (source != null && h.priority == 1 && h.sequence == 0L) trace?.safely {
            val message = direct.dao.message(h.messageId)
            if (message != null && message.media() == null && com.sosapppro.location.decodeLocation(message.text) == null && wireJson.decodeFromString<DirectPacket>(message.payload).body.type == "MESSAGE")
                originate("TEXT", h.messageId, packet.digest(), h.recipient, h.expiresAt)
        }
    }
    suspend fun receive(packet: MeshPacket, peer: String): MeshReceipt = lock.withLock {
        require(packet.valid(now()))
        db.withTransaction {
            val old = dao.frame(packet.body.header.id)
            if (old == null) save(packet) else {
                require(old.digest == packet.digest())
                if (packet.hops > old.hops) { dao.hops(old.id, packet.hops); dao.clearReceipts(old.id) }
            }
            dao.receipt(MeshPeerReceipt(packet.body.header.id, peer))
        }
        val id = packet.body.header.id
        val digest = packet.digest()
        MeshReceipt(node = nodeId, id = id, digest = digest, publicKey = signer.encodedPublicKey,
            signature = signer.signBytes(meshReceiptBytes(nodeId, id, digest)))
    }
    suspend fun receiveReceipt(receipt: MeshReceipt, peer: String) {
        require(receipt.kind == "MESH_RECEIPT_V1" && receipt.node == peer)
        require(verifyNodeSignature(peer, receipt.publicKey, receipt.signature, meshReceiptBytes(peer, receipt.id, receipt.digest)))
        val frame = dao.frame(receipt.id) ?: return
        require(frame.digest == receipt.digest)
        dao.receipt(MeshPeerReceipt(frame.id, peer))
    }
    suspend fun outgoing(peer: String, directPeers: Set<String> = emptySet()): List<MeshPacket> = dao.outgoing(nodeId, peer, now(), directPeers).map {
        wireJson.decodeFromString<MeshPacket>(it.payload).copy(hops = it.hops - 1)
    }
    suspend fun prepare(directPeers: Set<String> = emptySet()) = lock.withLock {
        db.withTransaction { dao.expire(now()); dao.releaseDelivered(); dao.expireProgress(now()); dao.pruneReceipts() }
        for (message in direct.dao.pendingReads()) {
            val key = db.peerKeyDao().usable(message.peerNodeId, now()) ?: continue
            val source = "${message.id}/read"
            if (dao.source(source) == null) {
                try { save(sealMesh(direct.readReceipt(message), key, signer, identity, now()), source) }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { /* Keep the receipt queued until transport is available. */ }
            }
        }
        // Queue the complete file in bounded batches, so a carrier can leave before the recipient is online.
        var budget = 16
        for (message in direct.dao.pendingMesh(now())) {
            try {
            // Connected recipients can resume files with OFFSETs without building hundreds
            // of encrypted carrier frames. Fall back to Mesh as soon as they disconnect.
            if (message.peerNodeId in directPeers && message.media() != null) continue
            val key = db.peerKeyDao().usable(message.peerNodeId, now()) ?: continue
            val manifest = wireJson.decodeFromString<DirectPacket>(message.payload)
            val source = "${message.id}/manifest"
            if (dao.source(source) == null) save(sealMesh(manifest, key, signer, identity, now()), source)
            val media = message.media()
            if (media == null) {
                dao.progress(MeshProgress(message.id, 0, requireNotNull(dao.source(source)).expiresAt, complete = true))
                continue
            }
            var progress = dao.progress(message.id) ?: MeshProgress(message.id, 0, now() + MESH_LIFETIME)
            while (progress.offset < media.bytes && budget > 0) {
                val chunk = direct.chunk(message, progress.offset)
                val packet = sealMesh(chunk, key, signer, identity, now(), progress.offset + 1)
                val sourceKey = "${message.id}/chunk/${progress.offset}"
                val offset = minOf(progress.offset + MESH_CHUNK_BYTES, media.bytes)
                val next = progress.copy(offset = offset, complete = offset == media.bytes)
                db.withTransaction {
                    if (dao.source(sourceKey) == null) save(packet, sourceKey)
                    dao.progress(next)
                }
                progress = next; budget--
            }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { /* A missing attachment must not block another conversation's queue. */ }
        }
    }
    suspend fun processIncoming() = lock.withLock {
        val cursor = incomingCursor
        var page = dao.incoming(nodeId, now(), cursor?.priority ?: -1, cursor?.sequence ?: -1, cursor?.id.orEmpty())
        if (page.isEmpty() && cursor != null) page = dao.incoming(nodeId, now())
        // Deferred chunks remain durable, but cannot monopolize the first page forever.
        incomingCursor = page.lastOrNull()?.takeIf { page.size == 128 }
        for (frame in page) {
            try {
            val outer = wireJson.decodeFromString<MeshPacket>(frame.payload)
            require(outer.valid(now()))
            val packet = try { identity.decrypt(outer) } catch (e: CancellationException) { throw e }
                catch (_: Exception) { dao.processed(frame.id); continue }
            require(packet.body.id == frame.messageId)
            if (packet.body.type == "CHUNK") {
                val message = direct.dao.message(packet.body.id) ?: continue
                val chunk = wireJson.decodeFromString<DirectChunk>(packet.body.text)
                if (chunk.offset > direct.receivedBytes(message)) continue
            }
            val reply = try { direct.receive(packet, packet.body.sender) }
            catch (e: CancellationException) { throw e }
            catch (_: IllegalArgumentException) { dao.processed(frame.id); continue }
            val header = outer.body.header
            db.rememberPeerKey(PeerKey(header.sender, header.replyKey, header.issuedAt, header.expiresAt))
            if (reply?.body?.type in setOf("ACK", "READ_ACK")) {
                val receipt = requireNotNull(reply)
                val source = "${receipt.body.id}/${if (receipt.body.type == "ACK") "ack" else "read_ack"}/${receipt.body.text}"
                if (dao.source(source) == null) save(sealMesh(receipt, outer.body.header.replyKey, signer, identity, now()), source)
            }
            if (packet.body.type == "CHUNK" && reply?.body?.type == "OFFSET" &&
                wireJson.decodeFromString<DirectOffset>(reply.body.text).offset == 0L) {
                // Recover after a partial disk write or a failed final checksum.
                dao.replay(packet.body.id, nodeId)
            } else dao.processed(frame.id)
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { /* Retain transient storage failures and continue unrelated messages. */ }
        }
    }
}
