package com.sosapppro

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sosapppro.chat.*
import com.sosapppro.data.*
import com.sosapppro.domain.*
import com.sosapppro.relay.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.security.KeyPairGenerator
import java.util.UUID

/** Three independent durable nodes; transport is deterministic, not a radio simulation. */
class AbcReliabilityTest {
    @get:Rule val migration = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), SosDatabase::class.java)
    private class Network : AutoCloseable {
        val context: Context = ApplicationProvider.getApplicationContext()
        val prefix = "abc-audit-${UUID.randomUUID()}"
        val root = File(context.cacheDir, prefix).apply { mkdirs() }
        var now = System.currentTimeMillis()
        val signers = (0..2).map { DirectTestSigner() }
        val identities = (0..2).map {
            val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
            MeshIdentity { pair }
        }
        val db = (0..2).map { Room.databaseBuilder(context, SosDatabase::class.java, "$prefix-$it").build() }.toMutableList()
        val repos = db.mapIndexed { i, d -> SosRepository(d, signers[i], now = { now }) }
        val presence = db.mapIndexed { i, d -> NearbyPresence(d, signers[i], { identities[i].publicKey }, now = { now }) }
        val chats = db.mapIndexed { i, d -> DirectChatService(d, signers[i], File(root, "$i")) }.toMutableList()
        val mesh = db.mapIndexed { i, d -> MeshChatService(d, signers[i], identities[i], chats[i], now = { now }) }.toMutableList()
        suspend fun initialize() { repos.forEach { it.initialize() } }
        suspend fun announce(from: Int, to: Int, origin: Int = from) {
            presence[to].receive(presence[from].outgoing().single { it.body.nodeId == signers[origin].nodeId })
        }
        suspend fun transfer(from: Int, to: Int, duplicate: Boolean = false): Int {
            var total = 0
            repeat(200) {
                val page = mesh[from].outgoing(signers[to].nodeId)
                if (page.isEmpty()) return total
                for (packet in page.reversed()) {
                    val receipt = mesh[to].receive(packet, signers[from].nodeId)
                    if (duplicate) mesh[to].receive(packet, signers[from].nodeId)
                    mesh[from].receiveReceipt(receipt, signers[to].nodeId)
                    total++
                }
            }
            error("Transfer did not drain")
        }
        fun reopenNode(index: Int) {
            db[index].close()
            db[index] = Room.databaseBuilder(context, SosDatabase::class.java, "$prefix-$index").build()
            chats[index] = DirectChatService(db[index], signers[index], File(root, "$index"))
            mesh[index] = MeshChatService(db[index], signers[index], identities[index], chats[index], now = { now })
        }
        override fun close() {
            db.forEach { it.close() }
            (0..2).forEach { context.deleteDatabase("$prefix-$it") }
            root.deleteRecursively()
        }
    }

    @Test fun delayedCarrierDeliversSosAndKeyThenRecipientRepliesWithoutMeetingOrigin() = runBlocking {
        Network().use { n ->
            n.initialize()
            val id = n.repos[0].saveSos("A needs help", null)
            n.repos[1].receive(n.repos[0].dao.message(id)!!.signed(), 7)
            n.presence[0].refresh(); n.announce(0, 1)
            n.now += 30 * 60_000
            val announcement = n.presence[1].outgoing().single()
            assertFalse(announcement.valid(n.now)) // A's availability is stale.
            assertTrue(announcement.validForRelay(n.now)) // Its signed key binding is still useful.
            n.repos[2].receive(n.repos[1].dao.relayCandidates(n.now, "C").single().signed(), 6)
            n.chats[2].open(n.repos[2].dao.message(id)!!)
            n.chats[2].send(n.signers[0].nodeId, "C is coming")
            n.mesh[2].prepare()
            assertEquals(1, n.chats[2].dao.pending(n.signers[0].nodeId).size)
            assertTrue(n.mesh[2].outgoing(n.signers[1].nodeId).isEmpty())
            // B supplies the original announcement; A stays absent throughout.
            n.announce(1, 2, 0)
            assertTrue(n.db[2].nearbyDao().node(n.signers[0].nodeId)!!.expiresAt < n.now)
            n.mesh[2].prepare()
            val sent = n.chats[2].dao.pending(n.signers[0].nodeId).single()
            n.transfer(2, 1); n.transfer(1, 0); n.mesh[0].processIncoming()
            assertEquals("C is coming", n.chats[0].dao.message(sent.id)!!.text)
            assertFalse(n.chats[2].dao.message(sent.id)!!.delivered)
            n.transfer(0, 1); n.transfer(1, 2); n.mesh[2].processIncoming()
            assertTrue(n.chats[2].dao.message(sent.id)!!.delivered)
        }
    }

    @Test fun keyAlreadyCachedRemainsUsableAfterPresenceExpires() = runBlocking {
        Network().use { n ->
            n.initialize()
            n.presence[2].refresh(); n.announce(2, 1); n.announce(1, 0, 2)
            n.chats[0].openRescuer(n.signers[2].nodeId)
            n.now += 6 * 60_000
            assertFalse(n.presence[0].outgoing().single().valid(n.now))
            n.chats[0].send(n.signers[2].nodeId, "cached key still works")
            n.mesh[0].prepare()
            assertEquals(1, n.transfer(0, 1))
            assertEquals(1, n.transfer(1, 2))
            n.mesh[2].processIncoming()
            assertEquals(1, n.chats[2].dao.count())
        }
    }

    @Test fun multiBatchFileNeedsFullCarrierCopyAndSeparateAckReturnAfterReopen() = runBlocking {
        Network().use { n ->
            n.initialize()
            n.presence[2].refresh(); n.announce(2, 1); n.announce(1, 0, 2)
            n.chats[0].openRescuer(n.signers[2].nodeId)
            val input = File(n.root, "sample.bin").apply { writeBytes(ByteArray(1_048_577) { (it % 251).toByte() }) }
            n.chats[0].send(n.signers[2].nodeId, "file across B", ChatAttachment(input.path, "sample.pdf", "application/pdf", input.length()))
            val sent = n.chats[0].dao.pending(n.signers[2].nodeId).single()
            n.mesh[0].prepare()
            assertEquals(17, n.transfer(0, 1)) // Manifest + the first 16 chunks.
            val partial = n.chats[0].deliveryProgress(n.signers[2].nodeId).first().single()
            assertEquals(17, partial.carrierFrames)
            assertFalse(partial.complete == true)
            assertFalse(deliveryLabel(sent, partial, true, false, n.now).contains("รับไฟล์ครบแล้ว"))
            n.transfer(1, 2, duplicate = true); n.mesh[2].processIncoming()
            assertFalse(n.chats[2].dao.message(sent.id)!!.delivered)
            // A-B reconnect; A retains the source and supplies the rest.
            repeat(6) { n.mesh[0].prepare(); n.transfer(0, 1, duplicate = true) }
            val complete = n.chats[0].deliveryProgress(n.signers[2].nodeId).first().single()
            assertTrue(complete.complete == true)
            assertEquals(complete.preparedFrames, complete.carrierFrames)
            assertTrue(deliveryLabel(sent, complete, true, false, n.now).contains("ตัวกลางรับไฟล์ครบแล้ว"))
            n.reopenNode(1)
            assertTrue(n.transfer(1, 2, duplicate = true) > 32)
            repeat(4) { n.mesh[2].processIncoming() }
            val received = n.chats[2].dao.message(sent.id)!!
            assertTrue(received.delivered)
            assertArrayEquals(input.readBytes(), n.chats[2].attachmentFile(received).readBytes())
            assertEquals(1, n.chats[2].dao.count())
            assertEquals(0, n.chats[1].dao.count())
            assertFalse(n.chats[0].dao.message(sent.id)!!.delivered)
            n.transfer(2, 1)
            assertFalse(n.chats[0].dao.message(sent.id)!!.delivered)
            n.transfer(1, 0); n.mesh[0].processIncoming()
            assertTrue(n.chats[0].dao.message(sent.id)!!.delivered)
            // C learned A's authenticated reply key without ever receiving A's presence.
            assertNull(n.db[2].nearbyDao().node(n.signers[0].nodeId))
            n.reopenNode(2)
            assertNotNull(n.db[2].peerKeyDao().usable(n.signers[0].nodeId, n.now))
            n.chats[2].send(n.signers[0].nodeId, "new reply from C")
            n.mesh[2].prepare()
            val reply = n.chats[2].dao.pending(n.signers[0].nodeId).single()
            assertNotNull(n.mesh[2].dao.source("${reply.id}/manifest"))
            n.transfer(2, 1); n.transfer(1, 0); n.mesh[0].processIncoming()
            assertEquals("new reply from C", n.chats[0].dao.message(reply.id)!!.text)
            n.transfer(0, 1); n.transfer(1, 2); n.mesh[2].processIncoming()
            assertTrue(n.chats[2].dao.message(reply.id)!!.delivered)
        }
    }

    @Test fun carrierCannotForwardExpiredEnvelopeWithoutSourceRenewal() = runBlocking {
        Network().use { n ->
            n.initialize()
            n.presence[2].refresh(); n.announce(2, 1); n.announce(1, 0, 2)
            n.chats[0].openRescuer(n.signers[2].nodeId)
            n.chats[0].send(n.signers[2].nodeId, "late arrival")
            n.mesh[0].prepare(); n.transfer(0, 1)
            n.now += MESH_LIFETIME + 1
            assertTrue(n.mesh[1].outgoing(n.signers[2].nodeId).isEmpty())
            assertEquals(0, n.chats[2].dao.count())
            assertFalse(n.chats[0].dao.pending(n.signers[2].nodeId).single().delivered)
            n.mesh[0].prepare() // Only the origin can reseal its queued content.
            assertEquals(1, n.transfer(0, 1)); assertEquals(1, n.transfer(1, 2))
            n.mesh[2].processIncoming(); assertEquals(1, n.chats[2].dao.count())
        }
    }

    @Test fun expiredOrTamperedKeysCannotSendAndOlderReplyCannotReplaceRotatedKey() = runBlocking {
        Network().use { n ->
            n.initialize()
            val oldTime = n.now
            n.presence[0].refresh(); n.announce(0, 2)
            n.chats[0].dao.saveRoom(DirectRoom(n.signers[2].nodeId, "C", n.now))
            n.chats[0].send(n.signers[2].nodeId, "old envelope")
            val direct = wireJson.decodeFromString<DirectPacket>(n.chats[0].dao.pending(n.signers[2].nodeId).single().payload)
            val old = sealMesh(direct, n.identities[2].publicKey, n.signers[0], n.identities[0], n.now)
            val tampered = old.copy(body = old.body.copy(header = old.body.header.copy(replyKey = n.identities[1].publicKey)))
            assertTrue(runCatching { n.mesh[2].receive(tampered, n.signers[1].nodeId) }.isFailure)
            assertEquals(n.identities[0].publicKey, n.db[2].peerKeyDao().usable(n.signers[0].nodeId, n.now))
            n.now += 1_000
            val body = PresenceBody(n.signers[0].nodeId, "A", true, 2, n.now, n.now + PRESENCE_LIFETIME, n.identities[1].publicKey)
            val newer = PresencePacket(body = body, publicKey = n.signers[0].encodedPublicKey, signature = n.signers[0].signBytes(body.bytes()))
            n.presence[2].receive(newer)
            n.mesh[2].receive(old, n.signers[1].nodeId); n.mesh[2].processIncoming()
            assertEquals(n.identities[1].publicKey, n.db[2].peerKeyDao().usable(n.signers[0].nodeId, n.now))
            n.now = oldTime + 1_000 + PEER_KEY_LIFETIME
            assertNull(n.db[2].peerKeyDao().usable(n.signers[0].nodeId, n.now))
            assertTrue(n.presence[2].outgoing().isEmpty())
            assertTrue(runCatching { n.presence[2].receive(newer) }.isFailure)
            n.chats[2].send(n.signers[0].nodeId, "must wait for a fresh key")
            n.mesh[2].prepare()
            val queued = n.chats[2].dao.pending(n.signers[0].nodeId).single()
            assertNull(n.mesh[2].dao.source("${queued.id}/manifest"))
            val progress = n.chats[2].deliveryProgress(n.signers[0].nodeId).first().single()
            assertTrue(deliveryLabel(queued, progress, true, false, n.now).startsWith("รอกุญแจผู้รับ"))
        }
    }

    @Test fun incompleteCopiesOnDifferentCarriersNeverCountAsOneCompleteCopy() = runBlocking {
        Network().use { n ->
            n.initialize()
            n.presence[2].refresh(); n.announce(2, 0)
            n.chats[0].openRescuer(n.signers[2].nodeId)
            val input = File(n.root, "small.pdf").apply { writeBytes(ByteArray(24_000)) }
            n.chats[0].send(n.signers[2].nodeId, "split custody", ChatAttachment(input.path, input.name, "application/pdf", input.length()))
            n.mesh[0].prepare()
            val frames = n.mesh[0].outgoing(n.signers[1].nodeId)
            assertEquals(3, frames.size)
            frames.take(2).forEach { n.mesh[0].receiveReceipt(n.mesh[1].receive(it, n.signers[0].nodeId), n.signers[1].nodeId) }
            val other = DirectTestSigner()
            val last = frames.last()
            n.mesh[0].receiveReceipt(MeshReceipt(node = other.nodeId, id = last.body.header.id, digest = last.digest(),
                publicKey = other.encodedPublicKey, signature = other.signBytes(meshReceiptBytes(other.nodeId, last.body.header.id, last.digest()))), other.nodeId)
            val sent = n.chats[0].dao.pending(n.signers[2].nodeId).single()
            val partial = n.chats[0].deliveryProgress(n.signers[2].nodeId).first().single()
            assertEquals(2, partial.carrierFrames)
            assertTrue(deliveryLabel(sent, partial, true, false, n.now).contains("ยังรับไม่ครบ"))
            n.transfer(0, 1)
            val complete = n.chats[0].deliveryProgress(n.signers[2].nodeId).first().single()
            assertTrue(deliveryLabel(sent, complete, true, false, n.now).contains("ตัวกลางรับไฟล์ครบแล้ว"))
            assertFalse(n.chats[0].dao.message(sent.id)!!.delivered)
            n.now += MESH_LIFETIME
            assertTrue(deliveryLabel(sent, complete, true, false, n.now).contains("หมดอายุ"))
        }
    }

    @Test fun migrationKeepsPendingMessagesAndKeyAgeWithoutExtendingFromUpgradeTime() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val name = "peer-key-migration-${UUID.randomUUID()}"
        try {
            migration.createDatabase(name, 5).apply {
                execSQL("INSERT INTO direct_rooms VALUES('peer','Friend',100)")
                execSQL("INSERT INTO direct_messages VALUES('id','peer','Keep me',100,100,1,'signed',0,1,0,'')")
                execSQL("INSERT INTO nearby_nodes VALUES('peer','Friend',1,1,100,300100,'signed-key','packet',7)")
                close()
            }
            migration.runMigrationsAndValidate(name, 6, true, PEER_KEYS_MIGRATION).use { db ->
                db.query("SELECT encryptionKey,issuedAt,expiresAt FROM peer_keys").use {
                    assertTrue(it.moveToFirst()); assertEquals("signed-key", it.getString(0))
                    assertEquals(100L, it.getLong(1)); assertEquals(100L + PEER_KEY_LIFETIME, it.getLong(2))
                }
                db.query("SELECT text,delivered FROM direct_messages").use {
                    assertTrue(it.moveToFirst()); assertEquals("Keep me", it.getString(0)); assertEquals(0, it.getInt(1))
                }
            }
        } finally { context.deleteDatabase(name) }
    }
}
