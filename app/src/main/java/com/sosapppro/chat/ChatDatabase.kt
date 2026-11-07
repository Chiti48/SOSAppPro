package com.sosapppro.chat

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "chat_rooms", primaryKeys = ["accountUid", "id"])
data class ChatRoomEntity(val accountUid: String, val id: String, val title: String, val ownerUid: String,
    val memberCount: Int, val createdAt: Long)

@Entity(tableName = "chat_messages", primaryKeys = ["accountUid", "id"],
    indices = [Index(value = ["accountUid", "roomId", "createdAt"])])
data class ChatMessageEntity(
    val accountUid: String, val id: String, val roomId: String, val senderUid: String, val senderName: String,
    val text: String, val createdAt: Long, val serverAt: Long = 0,
    val fileName: String = "", val mime: String = "", val bytes: Long = 0, val localPath: String = "",
    val storagePath: String = "", val state: String = "PENDING", val error: String = "", val seen: Boolean = true,
    @ColumnInfo(defaultValue = "0") val readAt: Long = 0,
    @ColumnInfo(defaultValue = "0") val receiptSent: Boolean = false,
)

@Dao interface ChatDao {
    @Query("UPDATE chat_messages SET seen = 1, readAt = :time WHERE accountUid = :uid AND roomId = :room AND id IN (:ids) AND senderUid != :uid AND state = 'SYNCED' AND readAt = 0")
    suspend fun markVisibleRead(uid: String, room: String, ids: List<String>, time: Long)
    @Query("SELECT * FROM chat_messages WHERE accountUid = :uid AND senderUid != :uid AND readAt > 0 AND receiptSent = 0 LIMIT 100")
    suspend fun pendingReads(uid: String): List<ChatMessageEntity>
    @Query("UPDATE chat_messages SET readAt = :time, receiptSent = 1, seen = 1, state = 'SYNCED', error = '' WHERE accountUid = :uid AND id = :id")
    suspend fun confirmRead(uid: String, id: String, time: Long)
    @Query("DELETE FROM chat_messages WHERE accountUid = :uid AND senderUid = :uid AND roomId = :room AND state = 'PENDING' AND fileName = '' AND text LIKE :prefix")
    suspend fun removePendingLocation(uid: String, room: String, prefix: String)
    @Query("SELECT * FROM chat_rooms WHERE accountUid = :uid ORDER BY createdAt DESC") fun rooms(uid: String): Flow<List<ChatRoomEntity>>
    @Query("SELECT * FROM chat_messages WHERE accountUid = :uid ORDER BY createdAt, id") fun messages(uid: String): Flow<List<ChatMessageEntity>>
    @Query("SELECT * FROM chat_rooms WHERE accountUid = :uid AND id = :id") suspend fun room(uid: String, id: String): ChatRoomEntity?
    @Upsert suspend fun saveRoom(room: ChatRoomEntity)
    @Query("SELECT * FROM chat_messages WHERE accountUid = :uid AND id = :id") suspend fun message(uid: String, id: String): ChatMessageEntity?
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(message: ChatMessageEntity): Long
    @Query("SELECT * FROM chat_messages WHERE accountUid = :uid AND state = 'PENDING' ORDER BY CASE WHEN storagePath = '' THEN 0 ELSE 1 END, createdAt, id LIMIT 50") suspend fun pending(uid: String): List<ChatMessageEntity>
    @Query("UPDATE chat_messages SET state = 'SYNCED', serverAt = :time, error = '' WHERE accountUid = :uid AND id = :id") suspend fun acknowledge(uid: String, id: String, time: Long)
    @Query("UPDATE chat_messages SET state = :state, error = :error WHERE accountUid = :uid AND id = :id AND state != 'SYNCED'") suspend fun failure(uid: String, id: String, state: String, error: String)
    @Query("UPDATE chat_messages SET state = 'PENDING', error = '' WHERE accountUid = :uid AND state = 'FAILED'") suspend fun retry(uid: String)
    @Query("UPDATE chat_messages SET seen = 1 WHERE accountUid = :uid AND roomId = :roomId") suspend fun markRead(uid: String, roomId: String)
    @Query("UPDATE chat_messages SET localPath = :path WHERE accountUid = :uid AND id = :id") suspend fun cacheFile(uid: String, id: String, path: String)
}

val CHAT_RECEIPTS_MIGRATION = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        for (table in listOf("chat_messages", "direct_messages")) {
            db.execSQL("ALTER TABLE $table ADD COLUMN readAt INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE $table ADD COLUMN receiptSent INTEGER NOT NULL DEFAULT 0")
        }
    }
}

val CHAT_MIGRATION = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS chat_rooms (accountUid TEXT NOT NULL, id TEXT NOT NULL, title TEXT NOT NULL, ownerUid TEXT NOT NULL, memberCount INTEGER NOT NULL, createdAt INTEGER NOT NULL, PRIMARY KEY(accountUid,id))")
        db.execSQL("CREATE TABLE IF NOT EXISTS chat_messages (accountUid TEXT NOT NULL, id TEXT NOT NULL, roomId TEXT NOT NULL, senderUid TEXT NOT NULL, senderName TEXT NOT NULL, text TEXT NOT NULL, createdAt INTEGER NOT NULL, serverAt INTEGER NOT NULL, fileName TEXT NOT NULL, mime TEXT NOT NULL, bytes INTEGER NOT NULL, localPath TEXT NOT NULL, storagePath TEXT NOT NULL, state TEXT NOT NULL, error TEXT NOT NULL, seen INTEGER NOT NULL, PRIMARY KEY(accountUid,id))")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_chat_messages_accountUid_roomId_createdAt ON chat_messages(accountUid,roomId,createdAt)")
    }
}
