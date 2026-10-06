package com.sosapppro

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sosapppro.data.*
import com.sosapppro.domain.*
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64

@RunWith(AndroidJUnit4::class)
class OfflineFlowTest {
    private lateinit var db: SosDatabase
    private lateinit var repo: SosRepository
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val signer = object : IdentitySigner {
        val keys = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
        override val nodeId = fingerprint(keys.public.encoded)
        override fun sign(body: SosBody) = SignedSos(body, Base64.getEncoder().encodeToString(keys.public.encoded),
            Base64.getEncoder().encodeToString(Signature.getInstance("SHA256withECDSA").run { initSign(keys.private); update(body.canonicalBytes()); sign() }))
    }
    private fun open() { db = Room.databaseBuilder(context, SosDatabase::class.java, "integration-test.db").build(); repo = SosRepository(db, signer) }
    @Before fun setup() { context.deleteDatabase("integration-test.db"); open() }
    @After fun close() { db.close(); context.deleteDatabase("integration-test.db") }
    @Test fun localIdentityAndPendingSosSurviveProcessDatabaseReopen() = runBlocking {
        val uuid = repo.initialize().localUuid
        repo.saveProfile("ทดสอบออฟไลน์", false)
        val id = repo.saveSos("ติดอยู่ชั้นสอง", null)
        db.close(); open()
        assertEquals(uuid, repo.initialize().localUuid)
        val message = requireNotNull(repo.dao.message(id))
        assertEquals(0L, message.peerAckRevision); assertEquals(0L, message.cloudAckRevision)
        assertNotNull(repo.dao.outbox("MESSAGE:$id"))
    }
    @Test fun staleCloudAckCannotEraseNewEditAndCloudBindingPreservesLocalId() = runBlocking {
        val uuid = repo.initialize().localUuid
        val id = repo.saveSos("หนึ่ง", null)
        val stale = requireNotNull(repo.dao.outbox("MESSAGE:$id"))
        repo.saveSos("สอง", null)
        repo.cloudAck(stale)
        assertEquals(2L, repo.dao.outbox("MESSAGE:$id")!!.revision)
        assertEquals(0L, repo.dao.message(id)!!.cloudAckRevision)
        repo.bindCloud("test-user"); assertEquals(uuid, repo.dao.user()!!.localUuid)
        try { repo.bindCloud("other-user"); fail("cross-account binding accepted") } catch (_: IllegalArgumentException) {}
        repo.cloudAck(repo.dao.outbox("MESSAGE:$id")!!)
        assertNull(repo.dao.outbox("MESSAGE:$id")); assertEquals(2L, repo.dao.message(id)!!.cloudAckRevision)
    }
    @Test fun threeNodeStoreForwardDuplicateAndCancelPropagation() = runBlocking {
        repo.initialize(); val id = repo.saveSos("SOS", null)
        val source = repo.dao.message(id)!!
        val dbB = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        val dbC = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        try {
            val b = SosRepository(dbB, signer); val c = SosRepository(dbC, signer)
            assertTrue(b.receive(source.signed(), 7)); assertTrue(b.receive(source.signed(), 7))
            assertEquals(1, b.dao.messageCount())
            assertTrue(c.receive(b.dao.message(id)!!.signed(), 6))
            repo.peerAck(id, 1, "bad-digest", "B"); assertEquals(0L, repo.dao.message(id)!!.peerAckRevision)
            repo.peerAck(id, 1, source.signed().digest(), "B"); assertEquals(1L, repo.dao.message(id)!!.peerAckRevision)
            repo.cancelSos(id); assertTrue(b.receive(repo.dao.message(id)!!.signed(), 7))
            assertTrue(c.receive(b.dao.message(id)!!.signed(), 6)); assertFalse(c.dao.message(id)!!.active)
            assertFalse(c.receive(source.signed(), 6))
        } finally { dbB.close(); dbC.close() }
    }
    @Test fun profileAndSosSoftDeleteRemainQueuedUntilAck() = runBlocking {
        repo.initialize(); val id = repo.saveSos("SOS", null)
        try { repo.deleteProfile(); fail("deleted profile with active SOS") } catch (_: IllegalArgumentException) {}
        repo.cancelSos(id); repo.deleteSos(id); repo.deleteProfile()
        assertTrue(repo.dao.user()!!.deleted); assertTrue(repo.dao.message(id)!!.deleted)
        assertNotNull(repo.dao.outbox("MESSAGE:$id"))
        repo.saveProfile("กลับมาใช้งาน", true); assertFalse(repo.dao.user()!!.deleted)
    }
}
