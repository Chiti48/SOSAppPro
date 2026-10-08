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
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64

internal class DirectTestSigner : IdentitySigner {
    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
    override val nodeId = fingerprint(keys.public.encoded)
    override val encodedPublicKey = Base64.getEncoder().encodeToString(keys.public.encoded)
    override fun signBytes(bytes: ByteArray): String = Base64.getEncoder().encodeToString(
        Signature.getInstance("SHA256withECDSA").run { initSign(keys.private); update(bytes); sign() })
    override fun sign(body: SosBody) = SignedSos(body, encodedPublicKey, signBytes(body.canonicalBytes()))
}

@RunWith(AndroidJUnit4::class)
class DirectChatTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val databases = mutableListOf<SosDatabase>()
    private fun db(name: String? = null): SosDatabase = (if (name == null)
        Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java)
        else Room.databaseBuilder(context, SosDatabase::class.java, name))
        .addMigrations(CHAT_MIGRATION, DIRECT_CHAT_MIGRATION).build().also { databases += it }
    @After fun close() { databases.forEach { it.close() }; context.deleteDatabase("direct-reopen-test") }
    @get:Rule val migration = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), SosDatabase::class.java)

    @Test fun androidKeystoreSignsChatWithExistingSosIdentity() {
        val signer = DeviceIdentity()
        val packet = signer.signDirect(DirectBody("PROOF", java.util.UUID.randomUUID().toString(), signer.nodeId, "", "Phone", "a".repeat(64), 100))
        assertTrue(packet.verify())
    }

    @Test fun offlineTapTargetRoundTripLostAckReconnectAndNoBroadcast() = runBlocking {
        data class Wire(val source: String, val target: String, val payload: String)
        val wire = ArrayDeque<Wire>()
        val keys = (0..2).map { DirectTestSigner() }
        val dbs = (0..2).map { db() }
        val repos = dbs.mapIndexed { i, database -> SosRepository(database, keys[i]) }
        repos.forEach { it.initialize(); it.saveProfile("ชื่อซ้ำ", false) }
        val chats = dbs.mapIndexed { i, database -> DirectChatService(database, keys[i]) }
        var clock = 1000L
        val links = chats.mapIndexed { i, chat -> DirectChatLink(chat, { endpoint, payload -> wire.add(Wire("$i", endpoint, payload)) }, { clock }) }
        suspend fun drain(dropAck: Boolean = false) {
            var count = 0
            while (wire.isNotEmpty()) {
                check(count++ < 100)
                val packet = wire.removeFirst()
                if (dropAck && packet.payload.contains("\"type\":\"ACK\"")) continue
                links[packet.target.toInt()].receive(packet.source, packet.payload)
            }
        }
        // A sees B's SOS; C has the same display name but must never receive the private text.
        val sosId = repos[1].saveSos("ช่วยด้วย", null)
        val sos = repos[1].dao.message(sosId)!!
        repos[0].receive(sos.signed(), 7)
        val target = chats[0].open(repos[0].dao.message(sosId)!!)
        assertEquals(keys[1].nodeId, target)
        chats[0].send(target, "กำลังไปช่วย")
        assertEquals(1, chats[0].dao.pending(target).size)
        assertNull(dbs[0].dao().user()!!.cloudUid)
        links[0].connected("1", "a".repeat(64)); links[1].connected("0", "a".repeat(64))
        links[0].connected("2", "a".repeat(64)); links[2].connected("0", "a".repeat(64))
        links.forEach { it.flush() }; drain()
        assertEquals(keys[1].nodeId, links[0].nodes.value["1"])
        links.forEach { it.flush() }; drain(dropAck = true)
        assertEquals("กำลังไปช่วย", chats[1].dao.messages(keys[0].nodeId).first().single().text)
        assertEquals(1, chats[0].dao.pending(target).size) // Radio success is not delivery.
        assertEquals(0, chats[2].dao.count())
        links[0].disconnected("1"); links[1].disconnected("0")
        links[0].connected("1", "a".repeat(64)); links[1].connected("0", "a".repeat(64))
        clock += 20_000
        links.forEach { it.flush() }; drain()
        links.forEach { it.flush() }; drain()
        assertEquals(1, chats[1].dao.count()) // Retry after lost ACK does not duplicate.
        assertTrue(chats[0].dao.pending(target).isEmpty())
        chats[1].send(keys[0].nodeId, "ขอบคุณ อยู่ชั้นสอง") // B replies without creating its own invite.
        links.forEach { it.flush() }; drain()
        assertEquals(2, chats[0].dao.messages(target).first().size)
        assertEquals(1, chats[0].dao.unread().first())
        chats[0].dao.markRead(target); assertEquals(0, chats[0].dao.unread().first())
    }

    @Test fun signaturesRecipientsAndChallengeReplayAreRejected() = runBlocking {
        val a = DirectTestSigner(); val b = DirectTestSigner(); val c = DirectTestSigner()
        val database = db(); val repo = SosRepository(database, a); repo.initialize()
        val chat = DirectChatService(database, a)
        val payloads = mutableListOf<String>()
        val link = DirectChatLink(chat, { _, payload -> payloads += payload })
        link.connected("peer", "a".repeat(64)); link.flush()
        val challenge = wireJson.decodeFromString<Packet>(payloads.single()).messageId!!
        val proof = b.signDirect(DirectBody("PROOF", challenge, b.nodeId, "", "B", "a".repeat(64), 100))
        val forwardedProof = b.signDirect(proof.body.copy(text = "b".repeat(64)))
        assertTrue(runCatching { link.receive("peer", forwardedProof.encode()) }.isFailure)
        assertNull(link.nodes.value["peer"])
        link.receive("peer", proof.encode())
        assertEquals(b.nodeId, link.nodes.value["peer"])
        link.disconnected("peer"); link.connected("peer", "a".repeat(64))
        assertTrue(runCatching { link.receive("peer", proof.encode()) }.isFailure)
        assertNull(link.nodes.value["peer"])
        val message = b.signDirect(DirectBody("MESSAGE", java.util.UUID.randomUUID().toString(), b.nodeId, a.nodeId, "B", "hello", 100))
        assertFalse(message.copy(body = message.body.copy(text = "tampered")).verify())
        assertTrue(runCatching { chat.receive(message, c.nodeId) }.isFailure)
        assertTrue(runCatching { chat.receive(b.signDirect(message.body.copy(recipient = c.nodeId)), b.nodeId) }.isFailure)
        assertEquals(0, chat.dao.count())
        // A false receipt from the right sender but with the wrong payload digest cannot complete the queue.
        chat.dao.saveRoom(DirectRoom(b.nodeId, "B", 100)); chat.send(b.nodeId, "pending")
        val queued = chat.dao.pending(b.nodeId).single()
        val badAck = b.signDirect(DirectBody("ACK", queued.id, b.nodeId, a.nodeId, "B", "0".repeat(64), 100))
        chat.receive(badAck, b.nodeId)
        assertEquals(1, chat.dao.pending(b.nodeId).size)
    }

    @Test fun queueAndReplyRoomSurviveDatabaseReopen() = runBlocking {
        context.deleteDatabase("direct-reopen-test")
        val signer = DirectTestSigner(); val peer = DirectTestSigner()
        val first = db("direct-reopen-test"); SosRepository(first, signer).initialize()
        val chat = DirectChatService(first, signer)
        chat.dao.saveRoom(DirectRoom(peer.nodeId, "Peer", 1)); chat.send(peer.nodeId, "offline")
        first.close()
        val reopened = DirectChatService(db("direct-reopen-test"), signer)
        assertEquals("offline", reopened.dao.pending(peer.nodeId).single().text)
        assertNotNull(reopened.dao.room(peer.nodeId))
    }

    @Test fun migrationFromCloudChatPreservesExistingHistory() {
        val name = "direct-migration-test"
        context.deleteDatabase(name)
        migration.createDatabase(name, 2).apply {
            execSQL("INSERT INTO users VALUES(1,'device','node','Original',NULL,1,0,0,0,100,100)")
            execSQL("INSERT INTO messages VALUES('sos','node',1,'signed',1,1,0,100,100,99999,8,0,0)")
            execSQL("INSERT INTO outbox VALUES('MESSAGE:sos','MESSAGE','sos',1,'PENDING',0,NULL)")
            execSQL("INSERT INTO chat_rooms VALUES('uid','room','Cloud room','uid',2,100)")
            execSQL("INSERT INTO chat_messages VALUES('uid','message','room','uid','Original','Keep me',100,0,'','',0,'','','PENDING','',1)")
            close()
        }
        migration.runMigrationsAndValidate(name, 3, true, DIRECT_CHAT_MIGRATION).use { upgraded ->
            for (table in listOf("users", "messages", "outbox", "chat_rooms", "chat_messages"))
                upgraded.query("SELECT COUNT(*) FROM $table").use { assertTrue(it.moveToFirst()); assertEquals(1, it.getInt(0)) }
            upgraded.query("SELECT text FROM chat_messages").use { assertTrue(it.moveToFirst()); assertEquals("Keep me", it.getString(0)) }
        }
        context.deleteDatabase(name)
    }
}
