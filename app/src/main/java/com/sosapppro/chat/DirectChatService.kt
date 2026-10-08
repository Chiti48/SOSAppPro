package com.sosapppro.chat

import androidx.room.withTransaction
import com.sosapppro.data.*
import com.sosapppro.domain.*
import java.util.UUID

class DirectChatService(private val db: SosDatabase, private val signer: IdentitySigner) {
    val dao = db.directDao()
    val nodeId get() = signer.nodeId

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
    suspend fun send(peer: String, text: String) {
        require(dao.room(peer) != null) { "ไม่พบอุปกรณ์คู่สนทนา" }
        val packet = packet("MESSAGE", UUID.randomUUID().toString(), peer, text.trim())
        require(packet.verify()) { "พิมพ์ข้อความ 1–2,000 ตัวอักษร" }
        db.withTransaction {
            require(dao.count() < 10_000) { "พื้นที่คิวแชตเต็ม" }
            dao.insert(DirectMessage(packet.body.id, peer, packet.body.text, packet.body.createdAt,
                packet.body.createdAt, true, packet.encode()))
            dao.saveRoom(requireNotNull(dao.room(peer)).copy(updatedAt = packet.body.createdAt))
        }
    }
    suspend fun proof(challenge: String, binding: String) = packet("PROOF", challenge, "", binding)

    /** Caller must bind the endpoint to a public key by challenge/response first. */
    suspend fun receive(packet: DirectPacket, authenticatedNode: String): DirectPacket? {
        require(packet.verify() && packet.body.sender == authenticatedNode && packet.body.recipient == nodeId)
        val body = packet.body
        when (body.type) {
            "MESSAGE" -> {
                db.withTransaction {
                    val old = dao.message(body.id)
                    if (old != null) require(!old.mine && old.payload == packet.encode())
                    else {
                        require(dao.count() < 10_000) { "พื้นที่คิวแชตเต็ม" }
                        val now = System.currentTimeMillis()
                        dao.saveRoom(DirectRoom(body.sender, body.name, now))
                        dao.insert(DirectMessage(body.id, body.sender, body.text, body.createdAt, now,
                            false, packet.encode(), delivered = true, seen = false))
                    }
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
            else -> error("Unexpected chat packet")
        }
        return null
    }
}
