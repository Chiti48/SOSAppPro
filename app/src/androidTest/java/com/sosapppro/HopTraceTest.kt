package com.sosapppro

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sosapppro.chat.*
import com.sosapppro.data.*
import com.sosapppro.domain.*
import com.sosapppro.relay.*
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.security.KeyPairGenerator
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class HopTraceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    @get:Rule val migration = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), SosDatabase::class.java)
    private val dbs = mutableListOf<SosDatabase>()
    private fun db() = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build().also { dbs += it }
    private fun identity(): MeshIdentity {
        val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        return MeshIdentity { pair }
    }
    @After fun close() { dbs.forEach { it.close() } }

    @Test fun migrationPreservesExistingData() {
        val name = "hop-migration-${UUID.randomUUID()}"
        try {
            migration.createDatabase(name, 8).apply {
                execSQL("INSERT INTO hidden_sos (messageId) VALUES ('keep-me')")
                close()
            }
            migration.runMigrationsAndValidate(name, 9, true, HOP_TRACE_MIGRATION).apply {
                query("SELECT messageId FROM hidden_sos").use { assertTrue(it.moveToFirst()); assertEquals("keep-me", it.getString(0)) }
                close()
            }
        } finally { context.deleteDatabase(name) }
    }

    @Test fun encryptedTextABCNeedsDurableReceiveAndRecipientProcessing() = runBlocking {
        val a = DirectTestSigner(); val b = DirectTestSigner(); val c = DirectTestSigner()
        val ad = db(); val bd = db(); val cd = db()
        val at = HopTraceService(ad, a); val bt = HopTraceService(bd, b); val ct = HopTraceService(cd, c)
        val ai = identity(); val bi = identity(); val ci = identity()
        listOf(ad to a, bd to b, cd to c).forEach { (d, s) -> SosRepository(d, s).initialize() }
        val ac = DirectChatService(ad, a); val bc = DirectChatService(bd, b); val cc = DirectChatService(cd, c)
        val am = MeshChatService(ad, a, ai, ac, trace = at)
        val bm = MeshChatService(bd, b, bi, bc, trace = bt)
        val cm = MeshChatService(cd, c, ci, cc, trace = ct)
        val now = System.currentTimeMillis()
        ad.peerKeyDao().save(PeerKey(c.nodeId, ci.publicKey, now, now + PEER_KEY_LIFETIME))
        ac.dao.saveRoom(DirectRoom(c.nodeId, "C", now))
        ac.send(c.nodeId, "ABC text")
        val message = ac.dao.pending(c.nodeId).single()
        am.prepare()
        val first = am.outgoing(b.nodeId).single()
        val offerA = at.outgoing(b.nodeId).single()
        bt.receive(offerA, a.nodeId) // Cannot claim a hop before the data exists.
        assertTrue(bt.dao.recent(now).isEmpty())
        bm.receive(first, a.nodeId)
        bt.observed(message.id, first.digest(), a.nodeId, c.nodeId, a.nodeId, first.body.header.expiresAt)
        bt.receive(offerA, a.nodeId)
        repeat(4) { bt.receive(offerA, a.nodeId) }
        assertEquals(1, bt.dao.recent(now).size)
        val toC = bm.outgoing(c.nodeId).single()
        cm.receive(toC, b.nodeId)
        ct.observed(message.id, toC.digest(), a.nodeId, c.nodeId, b.nodeId, toC.body.header.expiresAt)
        val offerB = bt.outgoing(c.nodeId).single()
        ct.receive(offerB, b.nodeId)
        assertFalse(ct.dao.recent(now).single().trace().delivered())
        cm.processIncoming()
        assertEquals("ABC text", cc.dao.message(message.id)!!.text)
        ct.receive(offerB, b.nodeId)
        val receipt = ct.outgoing(b.nodeId).first { it.trace.delivered() }
        bt.receive(receipt, c.nodeId)
        assertFalse(ac.dao.message(message.id)!!.delivered) // Trace never replaces real ACK.
        assertFalse(at.dao.recent(now).any { it.trace().delivered() }) // Return path still missing.
        val restartedB = HopTraceService(bd, b)
        at.receive(restartedB.outgoing(a.nodeId).first { it.trace.delivered() }, b.nodeId)
        val complete = at.dao.recent(now).first { it.trace().delivered() }.trace()
        assertEquals(listOf(a.nodeId, b.nodeId, c.nodeId), complete.nodes())
        assertEquals(2, complete.steps.size)
        assertTrue(complete.valid(now))
        assertFalse(complete.copy(steps = complete.steps.reversed()).valid(now))
        assertFalse(complete.copy(root = complete.root.copy(version = "0".repeat(64))).valid(now))
    }

    @Test fun sosBranchesVersionsExpiryAndRestartStaySeparate() = runBlocking {
        val a = DirectTestSigner(); val b = DirectTestSigner(); val c = DirectTestSigner()
        var now = System.currentTimeMillis()
        val ad = db(); val bd = db(); val cd = db()
        val at = HopTraceService(ad, a) { now }; val bt = HopTraceService(bd, b) { now }; val ct = HopTraceService(cd, c) { now }
        val id = UUID.randomUUID().toString(); val digest = "a".repeat(64)
        at.originate("SOS", id, digest, "", now + TRACE_LIFETIME)
        val offer = at.outgoing(b.nodeId).single()
        bt.observed(id, digest, a.nodeId, "", a.nodeId, now + TRACE_LIFETIME)
        ct.observed(id, digest, a.nodeId, "", a.nodeId, now + TRACE_LIFETIME)
        bt.receive(offer, a.nodeId); ct.receive(offer, a.nodeId)
        at.receive(bt.outgoing(a.nodeId).single(), b.nodeId)
        at.receive(ct.outgoing(a.nodeId).single(), c.nodeId)
        assertEquals(2, at.dao.recent(now).count { it.trace().steps.size == 1 })
        at.originate("SOS", id, "b".repeat(64), "", now + TRACE_LIFETIME)
        val revision2 = at.outgoing(b.nodeId).first { it.trace.root.version != digest }
        bt.receive(revision2, a.nodeId)
        assertFalse(bt.dao.recent(now).any { it.trace().root.version != digest })
        val restarted = HopTraceService(ad, a) { now }
        assertEquals(4, restarted.dao.recent(now).size)
        now += TRACE_LIFETIME + 1
        assertTrue(restarted.outgoing(b.nodeId).isEmpty())
    }

    @Test fun invalidTraceCannotBreakPrimaryWorkAndLoopsAreRejected() = runBlocking {
        val a = DirectTestSigner(); val b = DirectTestSigner()
        val now = System.currentTimeMillis()
        val service = HopTraceService(db(), a)
        service.originate("SOS", "id", "a".repeat(64), "", now + 60_000)
        val trace = service.outgoing(b.nodeId).single().trace
        val path = trace.append(b, false)
        assertTrue(path.valid(now))
        assertFalse(path.copy(steps = path.steps + path.steps).valid(now))
        service.safely { receive(TracePacket(offer = false, trace = path.copy(signature = "bad")), b.nodeId) }
        assertEquals(1, service.dao.recent(now).size)
        assertTrue(service.outgoing(b.nodeId).isNotEmpty())
    }

    @Test fun tracesSurviveDatabaseReopenAndStayBounded() = runBlocking {
        val name = "hop-reopen-${UUID.randomUUID()}"
        val a = DirectTestSigner(); val b = DirectTestSigner(); val now = System.currentTimeMillis()
        var disk = Room.databaseBuilder(context, SosDatabase::class.java, name).build()
        try {
            HopTraceService(disk, a).originate("SOS", "persist", "a".repeat(64), "", now + 60_000)
            disk.close()
            disk = Room.databaseBuilder(context, SosDatabase::class.java, name).build()
            assertEquals("persist", HopTraceService(disk, a).outgoing(b.nodeId).single().trace.root.messageId)
            repeat(300) {
                disk.traceDao().insert(TraceEntity("bounded-$it", "root", "message", "{}", now + 60_000, now + it))
            }
            disk.traceDao().prune(now)
            disk.openHelper.readableDatabase.query("SELECT COUNT(*) FROM hop_traces").use {
                assertTrue(it.moveToFirst()); assertEquals(256, it.getInt(0))
            }
        } finally { disk.close(); context.deleteDatabase(name) }
    }
}
