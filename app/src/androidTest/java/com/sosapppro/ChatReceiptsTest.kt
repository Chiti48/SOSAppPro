package com.sosapppro

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sosapppro.chat.*
import com.sosapppro.data.*
import com.sosapppro.domain.wireJson
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.security.KeyPairGenerator

@RunWith(AndroidJUnit4::class)
class ChatReceiptsTest {
    @get:Rule val migration = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), SosDatabase::class.java)

    @Test fun migrationKeepsHistoryAndDoesNotInventReads() {
        val name = "chat-receipts-migration"
        migration.createDatabase(name, 7).use { db ->
            db.execSQL("INSERT INTO chat_messages VALUES('alice','cloud','room','alice','Alice','keep',1,2,'','',0,'','','SYNCED','',1)")
            db.execSQL("INSERT INTO direct_messages VALUES('direct','peer','keep',1,2,1,'signed',1,1,0,'')")
        }
        migration.runMigrationsAndValidate(name, 8, true, CHAT_RECEIPTS_MIGRATION).use { db ->
            for (table in listOf("chat_messages", "direct_messages")) {
                db.query("SELECT text,readAt,receiptSent FROM $table").use {
                    assertTrue(it.moveToFirst()); assertEquals("keep", it.getString(0))
                    assertEquals(0L, it.getLong(1)); assertEquals(0, it.getInt(2))
                }
            }
        }
    }

    @Test fun receiptsRequireVisibleCompleteMessageAndAuthenticPeerAndRetryLostAck() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<SOSApplication>()
        val databases = (0..1).map { Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build() }
        try {
            val signers = (0..1).map { DirectTestSigner() }
            databases.forEachIndexed { i, db -> SosRepository(db, signers[i]).initialize() }
            val a = DirectChatService(databases[0], signers[0]); val b = DirectChatService(databases[1], signers[1])
            a.dao.saveRoom(DirectRoom(b.nodeId, "B", 1))
            a.send(b.nodeId, "visible"); a.send(b.nodeId, "offscreen")
            val messages = a.dao.pending(b.nodeId)
            for (message in messages) a.receive(b.receive(wireJson.decodeFromString(message.payload), a.nodeId)!!, b.nodeId)
            val id = messages.first().id
            assertTrue(a.dao.message(id)!!.delivered)
            assertEquals(0L, a.dao.message(id)!!.readAt)
            assertTrue(b.dao.pendingReads().isEmpty())
            b.markVisibleRead(a.nodeId, listOf(id))
            assertEquals(listOf(id), b.dao.pendingReads().map { it.id })
            assertEquals(0L, b.dao.message(messages.last().id)!!.readAt)
            // Reopening the service preserves the receipt outbox.
            val reopened = DirectChatService(databases[1], signers[1])
            val receipt = reopened.readReceipt(reopened.dao.pendingReads().single())
            val wrongDigest = signers[1].signDirect(receipt.body.copy(text = "0".repeat(64)))
            assertNull(a.receive(wrongDigest, b.nodeId))
            assertEquals(0L, a.dao.message(id)!!.readAt)
            val impostor = DirectTestSigner()
            val forged = impostor.signDirect(receipt.body.copy(sender = impostor.nodeId))
            assertNull(a.receive(forged, impostor.nodeId))
            assertTrue(runCatching { a.receive(receipt, impostor.nodeId) }.isFailure)
            a.receive(receipt, b.nodeId) // Lost READ_ACK: keep receipt pending and resend.
            assertTrue(a.dao.message(id)!!.readAt > 0)
            assertEquals(1, reopened.dao.pendingReads().size)
            val ack = a.receive(receipt, b.nodeId)!!
            assertEquals("READ_ACK", ack.body.type)
            reopened.receive(ack, a.nodeId)
            assertTrue(reopened.dao.pendingReads().isEmpty())
            assertEquals(2, a.dao.count()); assertEquals(2, b.dao.count())
            // Partially received attachments must never be marked read.
            databases[1].openHelper.writableDatabase.execSQL("UPDATE direct_messages SET delivered=0 WHERE id=?", arrayOf(messages.last().id))
            b.markVisibleRead(a.nodeId, listOf(messages.last().id))
            assertEquals(0L, b.dao.message(messages.last().id)!!.readAt)
        } finally { databases.forEach { it.close() } }
    }

    @Test fun encryptedMeshReturnsReadReceiptAndReceiptAck() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<SOSApplication>()
        val databases = (0..1).map { Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build() }
        try {
            val signers = (0..1).map { DirectTestSigner() }
            val identities = (0..1).map {
                val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
                MeshIdentity { pair }
            }
            databases.forEachIndexed { i, db -> SosRepository(db, signers[i]).initialize() }
            val chats = databases.mapIndexed { i, db -> DirectChatService(db, signers[i]) }
            val meshes = databases.mapIndexed { i, db -> MeshChatService(db, signers[i], identities[i], chats[i]) }
            val a = chats[0]; val b = chats[1]; val now = System.currentTimeMillis()
            a.dao.saveRoom(DirectRoom(b.nodeId, "B", now)); a.send(b.nodeId, "mesh read")
            val message = a.dao.pending(b.nodeId).single()
            meshes[1].receive(sealMesh(wireJson.decodeFromString(message.payload), identities[1].publicKey, signers[0], identities[0], now), a.nodeId)
            meshes[1].processIncoming()
            b.markVisibleRead(a.nodeId, listOf(message.id)); meshes[1].prepare()
            for (frame in meshes[1].outgoing(a.nodeId)) meshes[0].receive(frame, b.nodeId)
            meshes[0].processIncoming()
            assertTrue(a.dao.message(message.id)!!.readAt > 0)
            for (frame in meshes[0].outgoing(b.nodeId)) meshes[1].receive(frame, a.nodeId)
            meshes[1].processIncoming()
            assertTrue(b.dao.pendingReads().isEmpty())
        } finally { databases.forEach { it.close() } }
    }
}
