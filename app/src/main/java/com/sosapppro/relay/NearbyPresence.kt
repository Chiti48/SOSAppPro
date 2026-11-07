package com.sosapppro.relay

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sosapppro.data.*
import com.sosapppro.domain.*
import com.sosapppro.chat.PEER_KEY_LIFETIME
import com.sosapppro.chat.PeerKey
import com.sosapppro.chat.rememberPeerKey
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

const val PRESENCE_LIFETIME = 300_000L
@Serializable data class PresenceBody(val nodeId: String, val name: String, val available: Boolean,
    val revision: Long, val issuedAt: Long, val expiresAt: Long, val encryptionKey: String = "")
@Serializable data class PresencePacket(val kind: String = "PRESENCE_V1", val body: PresenceBody,
    val publicKey: String, val signature: String, val hops: Int = MAX_HOPS)
fun PresenceBody.bytes() = ("SOSAppPro/presence/v1\n" + wireJson.encodeToString(this)).toByteArray(Charsets.UTF_8)
fun verifyNodeSignature(node: String, publicKey: String, signature: String, bytes: ByteArray): Boolean = runCatching {
    require(publicKey.length <= 512 && signature.length <= 256)
    val key = Base64.getDecoder().decode(publicKey)
    require(fingerprint(key) == node)
    Signature.getInstance("SHA256withECDSA").run {
        initVerify(KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(key)))
        update(bytes); verify(Base64.getDecoder().decode(signature))
    }
}.getOrDefault(false)
fun PresencePacket.valid(now: Long): Boolean = body.expiresAt > now && validForRelay(now)
fun PresencePacket.validForRelay(now: Long): Boolean = runCatching {
    require(kind == "PRESENCE_V1" && hops in 0..MAX_HOPS)
    require(body.name.isNotBlank() && body.name.length <= 40 && body.revision > 0)
    require(body.issuedAt > 0 && body.issuedAt <= now + 120_000)
    require(body.expiresAt - body.issuedAt == PRESENCE_LIFETIME && body.encryptionKey.length <= 1024)
    require(body.expiresAt > now || (body.encryptionKey.isNotEmpty() && body.issuedAt > now - PEER_KEY_LIFETIME))
    if (body.encryptionKey.isNotEmpty()) com.sosapppro.chat.meshPublicKey(body.encryptionKey)
    require(verifyNodeSignature(body.nodeId, publicKey, signature, body.bytes()))
}.isSuccess

@Entity(tableName = "nearby_nodes")
data class NearbyNode(@PrimaryKey val nodeId: String, val name: String, val available: Boolean,
    val revision: Long, val issuedAt: Long, val expiresAt: Long, val encryptionKey: String,
    val payload: String, val hops: Int)
@Dao interface NearbyDao {
    @Query("SELECT * FROM nearby_nodes WHERE nodeId != :mine ORDER BY issuedAt DESC LIMIT 200") fun observeNodes(mine: String): Flow<List<NearbyNode>>
    @Query("SELECT expiresAt FROM nearby_nodes WHERE nodeId != :mine AND available = 1")
    fun observeRescuerExpiries(mine: String): Flow<List<Long>>
    @Query("SELECT * FROM nearby_nodes WHERE nodeId = :id") suspend fun node(id: String): NearbyNode?
    @Upsert suspend fun save(node: NearbyNode)
    @Query("SELECT * FROM nearby_nodes WHERE (expiresAt > :now OR (encryptionKey != '' AND issuedAt > :keyCutoff)) AND hops > 0 ORDER BY issuedAt DESC LIMIT 100")
    suspend fun candidates(now: Long, keyCutoff: Long): List<NearbyNode>
    @Query("SELECT COUNT(*) FROM nearby_nodes") suspend fun count(): Int
    @Query("SELECT COUNT(*) FROM nearby_nodes WHERE expiresAt > :now")
    suspend fun activeCount(now: Long): Int
}

class NearbyPresence(private val db: SosDatabase, private val signer: IdentitySigner,
    private val encryptionKey: () -> String = { "" }, private val now: () -> Long = System::currentTimeMillis) {
    val nodes = db.nearbyDao().observeNodes(signer.nodeId)
    val rescuerExpiries = db.nearbyDao().observeRescuerExpiries(signer.nodeId)
    suspend fun hasEncryptionKey(node: String) = db.peerKeyDao().usable(node, now()) != null
    suspend fun refresh(): Unit = db.withTransaction {
        val user = db.dao().user() ?: return@withTransaction
        val previous = db.nearbyDao().node(signer.nodeId)
        val available = user.rescuer && !user.deleted
        val name = user.displayName.ifBlank { "ผู้ใช้ชั่วคราว" }
        val key = encryptionKey()
        if (previous != null && now() - previous.issuedAt in 0 until 60_000 && previous.available == available && previous.name == name && previous.encryptionKey == key) return@withTransaction
        val time = now()
        val body = PresenceBody(signer.nodeId, name, available, (previous?.revision ?: 0) + 1, time, time + PRESENCE_LIFETIME, key)
        val packet = PresencePacket(body = body, publicKey = signer.encodedPublicKey, signature = signer.signBytes(body.bytes()))
        store(packet)
    }
    suspend fun receive(packet: PresencePacket): Boolean = db.withTransaction {
        require(packet.validForRelay(now())) { "ประกาศสถานะไม่ถูกต้องหรือกุญแจหมดอายุ" }
        if (packet.body.nodeId == signer.nodeId) return@withTransaction false
        val previous = db.nearbyDao().node(packet.body.nodeId)
        if (previous != null && previous.revision >= packet.body.revision) {
            if (previous.revision == packet.body.revision && packet.hops > previous.hops &&
                wireJson.decodeFromString<PresencePacket>(previous.payload).body == packet.body) store(packet)
            return@withTransaction false
        }
        require(previous != null || db.nearbyDao().activeCount(now()) < 2_000) { "รายชื่อเครือข่ายเต็ม" }
        store(packet); true
    }
    private suspend fun store(packet: PresencePacket) = packet.body.let { body ->
        db.nearbyDao().save(NearbyNode(body.nodeId, body.name, body.available, body.revision, body.issuedAt,
            body.expiresAt, body.encryptionKey, wireJson.encodeToString(packet), packet.hops))
        if (body.encryptionKey.isNotEmpty()) db.rememberPeerKey(
            PeerKey(body.nodeId, body.encryptionKey, body.issuedAt, body.issuedAt + PEER_KEY_LIFETIME))
    }
    suspend fun outgoing(): List<PresencePacket> = db.nearbyDao().candidates(now(), now() - PEER_KEY_LIFETIME).map {
        wireJson.decodeFromString<PresencePacket>(it.payload).copy(hops = it.hops - 1)
    }
}

val NEARBY_MIGRATION = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE direct_messages ADD COLUMN cloudSynced INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE direct_messages ADD COLUMN cloudError TEXT NOT NULL DEFAULT ''")
        db.execSQL("CREATE TABLE IF NOT EXISTS nearby_nodes (nodeId TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, available INTEGER NOT NULL, revision INTEGER NOT NULL, issuedAt INTEGER NOT NULL, expiresAt INTEGER NOT NULL, encryptionKey TEXT NOT NULL, payload TEXT NOT NULL, hops INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS mesh_frames (id TEXT NOT NULL PRIMARY KEY, messageId TEXT NOT NULL, sourceKey TEXT, recipient TEXT NOT NULL, payload TEXT NOT NULL, digest TEXT NOT NULL, expiresAt INTEGER NOT NULL, hops INTEGER NOT NULL, priority INTEGER NOT NULL, sequence INTEGER NOT NULL, processed INTEGER NOT NULL)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_mesh_frames_sourceKey ON mesh_frames(sourceKey)")
        db.execSQL("CREATE TABLE IF NOT EXISTS mesh_receipts (frameId TEXT NOT NULL, peer TEXT NOT NULL, PRIMARY KEY(frameId, peer))")
        db.execSQL("CREATE TABLE IF NOT EXISTS mesh_progress (messageId TEXT NOT NULL PRIMARY KEY, offset INTEGER NOT NULL, expiresAt INTEGER NOT NULL, complete INTEGER NOT NULL)")
    }
}
