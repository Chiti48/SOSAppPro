package com.sosapppro.data

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sosapppro.domain.SignedSos
import com.sosapppro.domain.wireJson
import kotlinx.coroutines.flow.Flow
import com.sosapppro.chat.*
import com.sosapppro.relay.NearbyNode
import com.sosapppro.relay.NearbyDao

@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey val slot: Int = 1,
    val localUuid: String,
    val nodeId: String,
    val displayName: String,
    val cloudUid: String? = null,
    val revision: Long = 1,
    val syncedRevision: Long = 0,
    val rescuer: Boolean = false,
    val deleted: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "messages", indices = [Index("originNodeId"), Index("updatedAt")])
data class MessageEntity(
    @PrimaryKey val id: String,
    val originNodeId: String,
    val revision: Long,
    val payload: String,
    val mine: Boolean,
    val active: Boolean,
    val deleted: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val expiresAt: Long,
    val hops: Int,
    val peerAckRevision: Long = 0,
    val cloudAckRevision: Long = 0,
) { fun signed(): SignedSos = wireJson.decodeFromString(payload) }

@Entity(tableName = "outbox")
data class OutboxEntity(
    @PrimaryKey val key: String,
    val type: String,
    val entityId: String,
    val revision: Long,
    val state: String = "PENDING",
    val attempts: Int = 0,
    val errorCode: String? = null,
)

@Entity(tableName = "peer_receipts", primaryKeys = ["messageId", "revision", "peerId"])
data class PeerReceipt(val messageId: String, val revision: Long, val peerId: String, val receivedAt: Long)

// Local list dismissal only; retain the sender's signed request for relay and replay protection.
@Entity(tableName = "hidden_sos")
data class HiddenSos(@PrimaryKey val messageId: String)

val HIDDEN_SOS_MIGRATION = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS hidden_sos (messageId TEXT NOT NULL PRIMARY KEY)")
    }
}

@Dao
interface SosDao {
    @Query("SELECT * FROM users WHERE slot = 1") fun observeUser(): Flow<UserEntity?>
    @Query("SELECT * FROM users WHERE slot = 1") suspend fun user(): UserEntity?
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertUser(user: UserEntity)
    @Update suspend fun updateUser(user: UserEntity)
    @Query("SELECT * FROM messages ORDER BY active DESC, updatedAt DESC LIMIT 500") fun observeMessages(): Flow<List<MessageEntity>>
    @Query("SELECT * FROM messages WHERE id NOT IN (SELECT messageId FROM hidden_sos) ORDER BY active DESC, updatedAt DESC LIMIT 500")
    fun observeVisibleMessages(): Flow<List<MessageEntity>>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun hideReceivedSos(entry: HiddenSos)
    @Query("SELECT * FROM messages WHERE id = :id") suspend fun message(id: String): MessageEntity?
    @Query("SELECT * FROM messages WHERE mine = 1 AND active = 1 LIMIT 1") suspend fun activeSos(): MessageEntity?
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertMessage(message: MessageEntity)
    @Update suspend fun updateMessage(message: MessageEntity)
    @Upsert suspend fun enqueue(entry: OutboxEntity)
    @Query("SELECT * FROM outbox ORDER BY type DESC, key") fun observeOutbox(): Flow<List<OutboxEntity>>
    @Query("SELECT * FROM outbox WHERE state != 'BLOCKED' ORDER BY type DESC LIMIT 100") suspend fun pending(): List<OutboxEntity>
    @Query("SELECT * FROM outbox WHERE key = :key") suspend fun outbox(key: String): OutboxEntity?
    @Query("DELETE FROM outbox WHERE `key` = :key AND revision = :revision") suspend fun acknowledgeOutbox(key: String, revision: Long)
    @Query("UPDATE users SET syncedRevision = :revision WHERE slot = 1 AND revision = :revision") suspend fun acknowledgeUser(revision: Long)
    @Query("UPDATE messages SET cloudAckRevision = :revision WHERE id = :id AND revision = :revision") suspend fun acknowledgeCloud(id: String, revision: Long)
    @Query("UPDATE messages SET peerAckRevision = :revision WHERE id = :id AND revision = :revision") suspend fun acknowledgePeer(id: String, revision: Long)
    @Query("UPDATE outbox SET state = :state, errorCode = :code, attempts = attempts + 1 WHERE `key` = :key AND revision = :revision") suspend fun failure(key: String, revision: Long, state: String, code: String)
    @Query("UPDATE outbox SET state = 'PENDING', errorCode = NULL") suspend fun retryBlocked()
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun receipt(receipt: PeerReceipt)
    @Query("SELECT COUNT(*) FROM peer_receipts WHERE messageId = :id AND revision = :revision AND peerId = :peer") suspend fun hasReceipt(id: String, revision: Long, peer: String): Int
    @Query("SELECT * FROM messages m WHERE hops > 0 AND expiresAt > :now AND NOT EXISTS (SELECT 1 FROM peer_receipts r WHERE r.messageId = m.id AND r.revision = m.revision AND r.peerId = :peer) ORDER BY active DESC, updatedAt DESC LIMIT 100") suspend fun relayCandidates(now: Long, peer: String?): List<MessageEntity>
    @Query("SELECT COUNT(*) FROM messages") suspend fun messageCount(): Int
    @Query("SELECT COUNT(*) FROM messages WHERE active = 1 AND deleted = 0 AND expiresAt > :now")
    suspend fun activeMessageCount(now: Long): Int
    @Query("UPDATE messages SET hops = :hops WHERE id = :id AND revision = :revision AND mine = 0 AND hops < :hops")
    suspend fun improveHops(id: String, revision: Long, hops: Int)
    @Query("DELETE FROM peer_receipts WHERE messageId = :id AND revision = :revision")
    suspend fun retryRelay(id: String, revision: Long)
    @Query("SELECT * FROM messages WHERE mine = 0 AND active = 1 AND deleted = 0 AND expiresAt > :now")
    suspend fun pushSubscriptions(now: Long): List<MessageEntity>
    // A tombstone retains signed IDs/revisions to prevent replay. No automatic destructive TTL for SOS.
}

@Database(entities = [UserEntity::class, MessageEntity::class, OutboxEntity::class, PeerReceipt::class,
    ChatRoomEntity::class, ChatMessageEntity::class, DirectRoom::class, DirectMessage::class, NearbyNode::class,
    MeshFrame::class, MeshPeerReceipt::class, MeshProgress::class, RescueCase::class, PeerKey::class,
    HiddenSos::class, com.sosapppro.relay.TraceEntity::class, com.sosapppro.relay.TraceObservation::class], version = 9, exportSchema = true)
abstract class SosDatabase : RoomDatabase() {
    abstract fun traceDao(): com.sosapppro.relay.TraceDao
    abstract fun dao(): SosDao
    abstract fun chatDao(): ChatDao
    abstract fun directDao(): DirectDao
    abstract fun nearbyDao(): NearbyDao
    abstract fun meshDao(): MeshDao
    abstract fun peerKeyDao(): PeerKeyDao
    abstract fun rescueDao(): RescueDao
}
