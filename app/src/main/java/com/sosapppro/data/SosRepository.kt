package com.sosapppro.data

import androidx.room.withTransaction
import com.sosapppro.domain.*
import kotlinx.serialization.encodeToString
import java.util.UUID

data class Fix(val latitude: Double, val longitude: Double, val accuracy: Float, val capturedAt: Long)

class SosRepository(val db: SosDatabase, private val signer: IdentitySigner, private val now: () -> Long = System::currentTimeMillis) {
    val dao = db.dao()
    val user = dao.observeUser()
    val messages = dao.observeMessages()
    val outbox = dao.observeOutbox()

    suspend fun initialize(): UserEntity = db.withTransaction {
        dao.user()?.also { check(it.nodeId == signer.nodeId) { "กุญแจอุปกรณ์ไม่ตรงกับข้อมูลเดิม" } } ?: run {
            val user = UserEntity(localUuid = UUID.randomUUID().toString(), nodeId = signer.nodeId,
                displayName = "ผู้ใช้ชั่วคราว", createdAt = now(), updatedAt = now())
            dao.insertUser(user); queueUser(user); user
        }
    }
    private suspend fun queueUser(user: UserEntity) = dao.enqueue(OutboxEntity("USER:${user.localUuid}", "USER", user.localUuid, user.revision))
    suspend fun saveProfile(name: String, rescuer: Boolean) = db.withTransaction {
        require(name.trim().isNotEmpty() && name.trim().length <= 40) { "กรุณาระบุชื่อ 1–40 ตัวอักษร" }
        val old = requireNotNull(dao.user())
        val next = old.copy(displayName = name.trim(), rescuer = rescuer, deleted = false,
            revision = old.revision + 1, updatedAt = maxOf(now(), old.updatedAt))
        dao.updateUser(next); queueUser(next)
    }
    suspend fun deleteProfile() = db.withTransaction {
        require(dao.activeSos() == null) { "กรุณาปิด SOS ก่อนลบโปรไฟล์" }
        val old = requireNotNull(dao.user())
        val next = old.copy(displayName = "", rescuer = false, deleted = true, revision = old.revision + 1, updatedAt = maxOf(now(), old.updatedAt))
        dao.updateUser(next); queueUser(next)
    }
    suspend fun bindCloud(uid: String) = db.withTransaction {
        val old = requireNotNull(dao.user())
        require(old.cloudUid == null || old.cloudUid == uid) { "โปรไฟล์นี้ผูกบัญชีอื่นแล้ว กรุณาใช้บัญชีเดิม" }
        if (old.cloudUid == null) {
            val next = old.copy(cloudUid = uid, revision = old.revision + 1, updatedAt = maxOf(now(), old.updatedAt))
            dao.updateUser(next); queueUser(next)
        }
        dao.retryBlocked()
    }
    suspend fun saveSos(text: String, fix: Fix?): String = db.withTransaction {
        require(text.trim().isNotEmpty() && text.trim().length <= 240) { "ข้อความ SOS ต้องมี 1–240 ตัวอักษร" }
        val user = requireNotNull(dao.user())
        require(!user.deleted) { "กรุณาตั้งชื่อโปรไฟล์ก่อนเปิด SOS" }
        val old = dao.activeSos()
        val previous = old?.signed()?.body
        val time = maxOf(now(), previous?.updatedAt ?: 0)
        val body = SosBody(id = old?.id ?: UUID.randomUUID().toString(), originNodeId = user.nodeId,
            localUuid = user.localUuid, authorName = user.displayName, text = text.trim(),
            revision = (old?.revision ?: 0) + 1, createdAt = old?.createdAt ?: time,
            updatedAt = time, expiresAt = time + DAY_MS, active = true,
            latitude = fix?.latitude ?: previous?.latitude, longitude = fix?.longitude ?: previous?.longitude,
            accuracy = fix?.accuracy ?: previous?.accuracy, capturedAt = fix?.capturedAt ?: previous?.capturedAt)
        saveOwned(body, old); body.id
    }
    suspend fun cancelSos(id: String) = db.withTransaction {
        val old = requireNotNull(dao.message(id)); require(old.mine && old.active) { "ยกเลิกได้เฉพาะ SOS ของคุณที่ยังเปิดอยู่" }
        val time = maxOf(now(), old.updatedAt)
        saveOwned(old.signed().body.copy(active = false, revision = old.revision + 1, updatedAt = time, expiresAt = time + DAY_MS), old)
    }
    suspend fun deleteSos(id: String) = db.withTransaction {
        val old = requireNotNull(dao.message(id)); require(old.mine && !old.active) { "ปิด SOS ก่อนลบประวัติ" }
        val time = maxOf(now(), old.updatedAt)
        saveOwned(old.signed().body.copy(deleted = true, revision = old.revision + 1, updatedAt = time, expiresAt = time + DAY_MS), old)
    }
    private suspend fun saveOwned(body: SosBody, old: MessageEntity?) {
        val signed = signer.sign(body)
        val next = entity(signed, true, MAX_HOPS)
        if (old == null) dao.insertMessage(next) else dao.updateMessage(next)
        dao.enqueue(OutboxEntity("MESSAGE:${body.id}", "MESSAGE", body.id, body.revision))
    }
    /** Returns true only when this exact version is durably present, including duplicates. */
    suspend fun receive(signed: SignedSos, hops: Int): Boolean {
        require(signed.verify()) { "ลายเซ็นข้อความไม่ถูกต้อง" }
        require(hops in 0..MAX_HOPS)
        require(signed.body.updatedAt <= now() + 10 * 60_000) { "เวลาของเครื่องต้นทางคลาดเคลื่อน" }
        require(signed.body.expiresAt > now()) { "ข้อความหมดอายุ" }
        return db.withTransaction {
            val old = dao.message(signed.body.id)
            if (old?.revision == signed.body.revision) return@withTransaction old.payload == wireJson.encodeToString(signed)
            if (!acceptsUpdate(old?.signed()?.body, signed.body)) return@withTransaction false
            require(old?.mine != true) { "ไม่รับการแก้ไขข้อความของเครื่องนี้จาก peer" }
            require(old != null || dao.messageCount() < 5_000) { "คิวเต็ม กรุณาจัดการพื้นที่เก็บข้อมูล" }
            val next = entity(signed, false, hops)
            if (old == null) dao.insertMessage(next) else dao.updateMessage(next)
            true
        }
    }
    suspend fun peerAck(id: String, revision: Long, digest: String, peer: String) = db.withTransaction {
        val message = dao.message(id) ?: return@withTransaction
        if (message.revision != revision || message.signed().digest() != digest) return@withTransaction
        dao.receipt(PeerReceipt(id, revision, peer, now())); dao.acknowledgePeer(id, revision)
    }
    suspend fun cloudAck(entry: OutboxEntity) = db.withTransaction {
        if (entry.type == "USER") dao.acknowledgeUser(entry.revision) else dao.acknowledgeCloud(entry.entityId, entry.revision)
        dao.acknowledgeOutbox(entry.key, entry.revision)
    }
    private fun entity(signed: SignedSos, mine: Boolean, hops: Int): MessageEntity = signed.body.let {
        MessageEntity(it.id, it.originNodeId, it.revision, wireJson.encodeToString(signed), mine, it.active, it.deleted,
            it.createdAt, it.updatedAt, it.expiresAt, hops)
    }
}
