package com.sosapppro.relay

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sosapppro.data.*
import com.sosapppro.chat.media
import com.sosapppro.domain.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

const val TRACE_LIFETIME = 6 * 60 * 60 * 1000L
private const val TRACE_LIMIT = 256

@Serializable data class TraceRoot(val category: String, val messageId: String, val version: String,
    val origin: String, val recipient: String, val expiresAt: Long)
@Serializable data class TraceStep(val from: String, val to: String, val parent: String,
    val delivered: Boolean, val publicKey: String, val signature: String)
@Serializable data class HopTrace(val root: TraceRoot, val publicKey: String, val signature: String,
    val steps: List<TraceStep> = emptyList()) {
    fun rootId() = fingerprint(root.bytes())
    fun id() = steps.lastOrNull()?.let { fingerprint(wireJson.encodeToString(it).toByteArray()) } ?: rootId()
    fun nodes() = listOf(root.origin) + steps.map { it.to }
    fun end() = steps.lastOrNull()?.to ?: root.origin
    fun delivered() = steps.lastOrNull()?.delivered == true
}
@Serializable data class TracePacket(val kind: String = "HOP_TRACE_V1", val offer: Boolean, val trace: HopTrace)
fun TraceRoot.bytes() = ("SOSAppPro/trace/root/v1\n" + wireJson.encodeToString(this)).toByteArray(Charsets.UTF_8)
private fun stepBytes(from: String, to: String, parent: String, delivered: Boolean) =
    "SOSAppPro/trace/step/v1\n$from\n$to\n$parent\n$delivered".toByteArray(Charsets.UTF_8)

fun HopTrace.valid(now: Long): Boolean = runCatching {
    val node = Regex("[0-9a-f]{64}")
    require(root.category in setOf("SOS", "TEXT"))
    require(root.messageId.length in 1..80 && root.version.matches(node))
    require(root.origin.matches(node) && (root.recipient.isEmpty() || root.recipient.matches(node)))
    require((root.category == "SOS") == root.recipient.isEmpty())
    require(root.expiresAt > now && root.expiresAt <= now + TRACE_LIFETIME + 120_000)
    require(steps.size <= MAX_HOPS && nodes().distinct().size == nodes().size)
    require(verifyNodeSignature(root.origin, publicKey, signature, root.bytes()))
    var previous = root.origin
    var parent = rootId()
    steps.forEachIndexed { index, step ->
        require(step.from == previous && step.to.matches(node) && step.parent == parent)
        require(!step.delivered || (step.to == root.recipient && index == steps.lastIndex))
        require(verifyNodeSignature(step.to, step.publicKey, step.signature,
            stepBytes(step.from, step.to, step.parent, step.delivered)))
        previous = step.to
        parent = fingerprint(wireJson.encodeToString(step).toByteArray())
    }
}.isSuccess

fun HopTrace.append(signer: IdentitySigner, delivered: Boolean): HopTrace {
    require(steps.size < MAX_HOPS && signer.nodeId !in nodes())
    val from = end()
    val parent = id()
    val step = TraceStep(from, signer.nodeId, parent, delivered, signer.encodedPublicKey,
        signer.signBytes(stepBytes(from, signer.nodeId, parent, delivered)))
    return copy(steps = steps + step)
}

@Entity(tableName = "hop_traces")
data class TraceEntity(@PrimaryKey val id: String, val rootId: String, val messageId: String,
    val payload: String, val expiresAt: Long, val observedAt: Long) {
    fun trace(): HopTrace = wireJson.decodeFromString(payload)
}
// A local observation proves the actual data was stored from this authenticated peer.
@Entity(tableName = "hop_observations", primaryKeys = ["version", "peer"])
data class TraceObservation(val version: String, val peer: String, val messageId: String,
    val origin: String, val recipient: String, val expiresAt: Long)
@Dao interface TraceDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(row: TraceEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun observe(row: TraceObservation)
    @Query("SELECT * FROM hop_observations WHERE version = :version AND peer = :peer AND expiresAt > :now")
    suspend fun observation(version: String, peer: String, now: Long): TraceObservation?
    @Query("SELECT * FROM hop_traces ORDER BY observedAt DESC, id LIMIT 256") fun watch(): Flow<List<TraceEntity>>
    @Query("SELECT * FROM hop_traces WHERE expiresAt > :now ORDER BY observedAt DESC, id LIMIT 256") suspend fun recent(now: Long): List<TraceEntity>
    @Query("DELETE FROM hop_traces WHERE expiresAt <= :now OR id NOT IN (SELECT id FROM hop_traces ORDER BY observedAt DESC, id LIMIT 256)") suspend fun prune(now: Long)
    @Query("DELETE FROM hop_observations WHERE expiresAt <= :now OR rowid NOT IN (SELECT rowid FROM hop_observations ORDER BY expiresAt DESC LIMIT 512)") suspend fun pruneObservations(now: Long)
}
val HOP_TRACE_MIGRATION = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS hop_traces (id TEXT NOT NULL PRIMARY KEY, rootId TEXT NOT NULL, messageId TEXT NOT NULL, payload TEXT NOT NULL, expiresAt INTEGER NOT NULL, observedAt INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS hop_observations (version TEXT NOT NULL, peer TEXT NOT NULL, messageId TEXT NOT NULL, origin TEXT NOT NULL, recipient TEXT NOT NULL, expiresAt INTEGER NOT NULL, PRIMARY KEY(version, peer))")
    }
}

/** Optional diagnostics. Never participates in the transport's ACK or delivered decision. */
class HopTraceService(private val db: SosDatabase, private val signer: IdentitySigner,
    private val now: () -> Long = System::currentTimeMillis) {
    val dao = db.traceDao()
    suspend fun safely(block: suspend HopTraceService.() -> Unit) {
        try { block() } catch (e: CancellationException) { throw e } catch (_: Exception) { /* Diagnostics cannot fail delivery. */ }
    }
    private suspend fun store(trace: HopTrace) {
        dao.insert(TraceEntity(trace.id(), trace.rootId(), trace.root.messageId, wireJson.encodeToString(trace), trace.root.expiresAt, now()))
        dao.prune(now())
    }
    suspend fun originate(category: String, messageId: String, version: String, recipient: String, expiry: Long) = db.withTransaction {
        if (dao.recent(now()).any { it.trace().let { t -> t.root.version == version && t.root.origin == signer.nodeId } }) return@withTransaction
        val root = TraceRoot(category, messageId, version, signer.nodeId, recipient, minOf(expiry, now() + TRACE_LIFETIME))
        if (root.expiresAt <= now()) return@withTransaction
        store(HopTrace(root, signer.encodedPublicKey, signer.signBytes(root.bytes())))
    }
    suspend fun observed(messageId: String, version: String, origin: String, recipient: String, peer: String, expiry: Long) {
        dao.observe(TraceObservation(version, peer, messageId, origin, recipient, minOf(expiry, now() + TRACE_LIFETIME)))
        dao.pruneObservations(now())
    }
    suspend fun receive(packet: TracePacket, peer: String) {
        val t = packet.trace
        require(packet.kind == "HOP_TRACE_V1" && t.valid(now()))
        db.withTransaction {
            if (packet.offer) {
                require(t.end() == peer && signer.nodeId !in t.nodes() && !t.delivered())
                val o = dao.observation(t.root.version, peer, now()) ?: return@withTransaction
                require(o.messageId == t.root.messageId && o.origin == t.root.origin && o.recipient == t.root.recipient)
                val delivered = t.root.category == "TEXT" && t.root.recipient == signer.nodeId &&
                    db.directDao().message(t.root.messageId)?.let { !it.mine && it.delivered && it.media() == null } == true
                if (dao.recent(now()).any { row -> row.trace().let { existing ->
                    existing.rootId() == t.rootId() && existing.end() == signer.nodeId &&
                        existing.steps.lastOrNull()?.parent == t.id() && existing.delivered() == delivered
                } }) return@withTransaction
                store(t.append(signer, delivered))
            } else {
                // Receipts travel backwards only to participants in this exact signed path.
                val path = t.nodes()
                require(signer.nodeId in path && path.indexOf(peer) > path.indexOf(signer.nodeId))
                val known = dao.recent(now()).any { it.rootId == t.rootId() }
                require(known)
                store(t)
            }
        }
    }

    suspend fun outgoing(peer: String): List<TracePacket> {
        dao.prune(now()); dao.pruneObservations(now())
        return dao.recent(now()).take(TRACE_LIMIT).mapNotNull { row ->
            val t = row.trace()
            val path = t.nodes()
            when {
                t.end() == signer.nodeId && peer !in path && t.steps.size < MAX_HOPS && !t.delivered() -> TracePacket(offer = true, trace = t)
                peer in path && path.indexOf(peer) < path.indexOf(signer.nodeId) -> TracePacket(offer = false, trace = t)
                else -> null
            }
        }
    }
}
