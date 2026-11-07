package com.sosapppro.chat

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "direct_rooms")
data class DirectRoom(@PrimaryKey val nodeId: String, val name: String, val updatedAt: Long)

@Entity(tableName = "direct_messages", indices = [Index(value = ["peerNodeId", "receivedAt"])])
data class DirectMessage(@PrimaryKey val id: String, val peerNodeId: String, val text: String,
    val createdAt: Long, val receivedAt: Long, val mine: Boolean, val payload: String,
    val delivered: Boolean = false, val seen: Boolean = true,
    @ColumnInfo(defaultValue = "0") val cloudSynced: Boolean = false,
    @ColumnInfo(defaultValue = "''") val cloudError: String = "",
    @ColumnInfo(defaultValue = "0") val readAt: Long = 0,
    @ColumnInfo(defaultValue = "0") val receiptSent: Boolean = false)

@Dao interface DirectDao {
    @Query("UPDATE direct_messages SET seen = 1, readAt = :time WHERE peerNodeId = :peer AND id IN (:ids) AND mine = 0 AND delivered = 1 AND readAt = 0")
    suspend fun markVisibleRead(peer: String, ids: List<String>, time: Long)
    @Query("SELECT * FROM direct_messages WHERE mine = 0 AND delivered = 1 AND readAt > 0 AND receiptSent = 0 ORDER BY receivedAt, id")
    suspend fun pendingReads(): List<DirectMessage>
    @Query("UPDATE direct_messages SET delivered = 1, readAt = CASE WHEN readAt = 0 THEN :time ELSE readAt END WHERE id = :id AND peerNodeId = :peer AND mine = 1")
    suspend fun confirmRead(id: String, peer: String, time: Long)
    @Query("UPDATE direct_messages SET receiptSent = 1 WHERE id = :id AND peerNodeId = :peer AND mine = 0 AND readAt > 0")
    suspend fun acknowledgeRead(id: String, peer: String)
    @Query("SELECT COUNT(*) FROM direct_messages WHERE cloudSynced = 0 AND (mine = 1 OR delivered = 1)") fun backupCount(): Flow<Int>
    @Query("SELECT * FROM direct_messages WHERE cloudSynced = 0 AND cloudError = '' AND (mine = 1 OR delivered = 1) ORDER BY receivedAt, id LIMIT 100") suspend fun backupPending(): List<DirectMessage>
    @Query("UPDATE direct_messages SET cloudSynced = 1, cloudError = '' WHERE id = :id AND payload = :payload") suspend fun backupAck(id: String, payload: String)
    @Query("UPDATE direct_messages SET cloudError = :error WHERE id = :id") suspend fun backupError(id: String, error: String)
    @Query("UPDATE direct_messages SET cloudError = '' WHERE cloudSynced = 0") suspend fun retryBackup()
    @Query("SELECT d.* FROM direct_messages d JOIN peer_keys k ON k.nodeId = d.peerNodeId LEFT JOIN mesh_progress p ON p.messageId = d.id WHERE d.mine = 1 AND d.delivered = 0 AND k.expiresAt > :now AND (p.messageId IS NULL OR p.complete = 0) ORDER BY d.receivedAt, d.id LIMIT 50")
    suspend fun pendingMesh(now: Long = System.currentTimeMillis()): List<DirectMessage>
    @Query("DELETE FROM direct_messages WHERE peerNodeId = :peer AND mine = 1 AND delivered = 0 AND text LIKE :prefix")
    suspend fun removePendingLocation(peer: String, prefix: String)
    @Query("SELECT * FROM direct_messages ORDER BY receivedAt, id") fun allMessages(): Flow<List<DirectMessage>>
    @Query("SELECT * FROM direct_rooms ORDER BY updatedAt DESC") fun rooms(): Flow<List<DirectRoom>>
    @Query("SELECT * FROM direct_messages WHERE peerNodeId = :peer ORDER BY receivedAt, id") fun messages(peer: String): Flow<List<DirectMessage>>
    @Query("SELECT COUNT(*) FROM direct_messages WHERE seen = 0") fun unread(): Flow<Int>
    @Query("SELECT * FROM direct_rooms WHERE nodeId = :peer") suspend fun room(peer: String): DirectRoom?
    @Upsert suspend fun saveRoom(room: DirectRoom)
    @Query("SELECT * FROM direct_messages WHERE id = :id") suspend fun message(id: String): DirectMessage?
    @Insert suspend fun insert(message: DirectMessage)
    @Query("SELECT * FROM direct_messages WHERE peerNodeId = :peer AND mine = 1 AND delivered = 0 ORDER BY receivedAt, id LIMIT 50") suspend fun pending(peer: String): List<DirectMessage>
    @Query("SELECT * FROM direct_messages WHERE peerNodeId = :peer AND mine = 0 AND delivered = 0 ORDER BY receivedAt, id LIMIT 50") suspend fun incompleteFiles(peer: String): List<DirectMessage>
    @Query("UPDATE direct_messages SET delivered = 1 WHERE id = :id AND peerNodeId = :peer AND mine = 1") suspend fun acknowledge(id: String, peer: String)
    @Query("UPDATE direct_messages SET delivered = 1 WHERE id = :id AND mine = 0") suspend fun completeFile(id: String)
    @Query("UPDATE direct_messages SET seen = 1 WHERE peerNodeId = :peer") suspend fun markRead(peer: String)
    @Query("SELECT COUNT(*) FROM direct_messages") suspend fun count(): Int
    @Query("SELECT COUNT(*) FROM direct_messages WHERE delivered = 0")
    suspend fun pendingCount(): Int
}

val DIRECT_CHAT_MIGRATION = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS direct_rooms (nodeId TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, updatedAt INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS direct_messages (id TEXT NOT NULL PRIMARY KEY, peerNodeId TEXT NOT NULL, text TEXT NOT NULL, createdAt INTEGER NOT NULL, receivedAt INTEGER NOT NULL, mine INTEGER NOT NULL, payload TEXT NOT NULL, delivered INTEGER NOT NULL, seen INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_direct_messages_peerNodeId_receivedAt ON direct_messages(peerNodeId,receivedAt)")
    }
}
