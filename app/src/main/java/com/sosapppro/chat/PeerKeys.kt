package com.sosapppro.chat

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sosapppro.data.SosDatabase

// A signed key binding remains useful to a moving carrier after availability goes stale.
// Count from the signed issue time, never from the time a relay receives it.
const val PEER_KEY_LIFETIME = 7 * MESH_LIFETIME

@Entity(tableName = "peer_keys")
data class PeerKey(@PrimaryKey val nodeId: String, val encryptionKey: String,
    val issuedAt: Long, val expiresAt: Long)

@Dao interface PeerKeyDao {
    @Query("SELECT * FROM peer_keys WHERE nodeId = :node") suspend fun get(node: String): PeerKey?
    @Query("SELECT encryptionKey FROM peer_keys WHERE nodeId = :node AND expiresAt > :now")
    suspend fun usable(node: String, now: Long): String?
    @Upsert suspend fun save(key: PeerKey)
}

/** Only call after verifying the owner's signature on a presence or mesh envelope. */
internal suspend fun SosDatabase.rememberPeerKey(key: PeerKey) = withTransaction {
    val previous = peerKeyDao().get(key.nodeId)
    if (previous == null || key.issuedAt > previous.issuedAt ||
        (key.issuedAt == previous.issuedAt && key.encryptionKey == previous.encryptionKey)) {
        // A short-lived reply envelope must not shorten the same key's existing certificate.
        peerKeyDao().save(if (previous?.encryptionKey == key.encryptionKey)
            key.copy(expiresAt = maxOf(previous.expiresAt, key.expiresAt)) else key)
    }
}

val PEER_KEYS_MIGRATION = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS peer_keys (nodeId TEXT NOT NULL PRIMARY KEY, encryptionKey TEXT NOT NULL, issuedAt INTEGER NOT NULL, expiresAt INTEGER NOT NULL)")
        // These bindings were already signature-checked when stored by NearbyPresence.
        db.execSQL("INSERT INTO peer_keys SELECT nodeId, encryptionKey, issuedAt, issuedAt + $PEER_KEY_LIFETIME FROM nearby_nodes WHERE encryptionKey != ''")
    }
}
