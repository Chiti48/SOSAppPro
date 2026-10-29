package com.sosapppro.chat

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "mesh_frames", indices = [Index(value = ["sourceKey"], unique = true)])
data class MeshFrame(@PrimaryKey val id: String, val messageId: String, val sourceKey: String?, val recipient: String,
    val payload: String, val digest: String, val expiresAt: Long, val hops: Int, val priority: Int,
    val sequence: Long, val processed: Boolean = false)
@Entity(tableName = "mesh_receipts", primaryKeys = ["frameId", "peer"])
data class MeshPeerReceipt(val frameId: String, val peer: String)
@Entity(tableName = "mesh_progress")
data class MeshProgress(@PrimaryKey val messageId: String, val offset: Long, val expiresAt: Long, val complete: Boolean = false)
@Dao interface MeshDao {
    @Query("""SELECT d.id, k.expiresAt AS keyExpiresAt, p.complete,
        (SELECT MIN(f.expiresAt) FROM mesh_frames f WHERE f.messageId = d.id AND f.sourceKey IS NOT NULL AND f.priority > 0) AS expiresAt,
        (SELECT COUNT(*) FROM mesh_frames f WHERE f.messageId = d.id AND f.sourceKey IS NOT NULL AND f.priority > 0) AS preparedFrames,
        COALESCE((SELECT MAX(c.parts) FROM (
            SELECT f.messageId, r.peer, COUNT(*) AS parts FROM mesh_frames f
            JOIN mesh_receipts r ON r.frameId = f.id
            WHERE f.sourceKey IS NOT NULL AND f.priority > 0 AND r.peer != f.recipient
            GROUP BY f.messageId, r.peer) c WHERE c.messageId = d.id), 0) AS carrierFrames
        FROM direct_messages d LEFT JOIN peer_keys k ON k.nodeId = d.peerNodeId
        LEFT JOIN mesh_progress p ON p.messageId = d.id
        WHERE d.peerNodeId = :peer AND d.mine = 1 AND d.delivered = 0""")
    fun deliveryProgress(peer: String): Flow<List<DeliveryProgress>>
    @Query("SELECT * FROM mesh_frames WHERE id = :id") suspend fun frame(id: String): MeshFrame?
    @Query("SELECT * FROM mesh_frames WHERE sourceKey = :key") suspend fun source(key: String): MeshFrame?
    @Insert suspend fun insert(frame: MeshFrame)
    @Query("SELECT COALESCE(SUM(LENGTH(payload)), 0) FROM mesh_frames") suspend fun bytes(): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun receipt(receipt: MeshPeerReceipt)
    @Query("SELECT * FROM mesh_frames f WHERE expiresAt > :now AND hops > 0 AND recipient != :mine AND NOT (priority = 2 AND sourceKey IS NOT NULL AND recipient IN (:directPeers)) AND NOT EXISTS (SELECT 1 FROM mesh_receipts r WHERE r.frameId = f.id AND r.peer = :peer) ORDER BY priority, sequence, id LIMIT 32")
    suspend fun outgoing(mine: String, peer: String, now: Long, directPeers: Set<String>): List<MeshFrame>
    @Query("SELECT * FROM mesh_frames WHERE recipient = :mine AND processed = 0 AND expiresAt > :now AND (priority > :priority OR (priority = :priority AND sequence > :sequence) OR (priority = :priority AND sequence = :sequence AND id > :afterId)) ORDER BY priority, sequence, id LIMIT 128")
    suspend fun incoming(mine: String, now: Long, priority: Int = -1, sequence: Long = -1, afterId: String = ""): List<MeshFrame>
    @Query("UPDATE mesh_frames SET processed = 1 WHERE id = :id") suspend fun processed(id: String)
    @Query("UPDATE mesh_frames SET hops = :hops WHERE id = :id") suspend fun hops(id: String, hops: Int)
    @Query("DELETE FROM mesh_receipts WHERE frameId = :id") suspend fun clearReceipts(id: String)
    @Query("UPDATE mesh_frames SET processed = 0 WHERE messageId = :id AND recipient = :mine") suspend fun replay(id: String, mine: String)
    @Query("DELETE FROM mesh_frames WHERE expiresAt <= :now") suspend fun expire(now: Long)
    @Query("DELETE FROM mesh_frames WHERE sourceKey IS NOT NULL AND priority > 0 AND messageId IN (SELECT id FROM direct_messages WHERE mine = 1 AND delivered = 1)") suspend fun releaseDelivered()
    @Query("DELETE FROM mesh_receipts WHERE frameId NOT IN (SELECT id FROM mesh_frames)") suspend fun pruneReceipts()
    @Query("DELETE FROM mesh_progress WHERE expiresAt <= :now") suspend fun expireProgress(now: Long)
    @Query("SELECT * FROM mesh_progress WHERE messageId = :id") suspend fun progress(id: String): MeshProgress?
    @Upsert suspend fun progress(progress: MeshProgress)
}
