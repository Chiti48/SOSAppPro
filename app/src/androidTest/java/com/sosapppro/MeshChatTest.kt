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
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class MeshChatTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    @get:Rule val migration = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), SosDatabase::class.java)
    private fun identity(): MeshIdentity {
        val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        return MeshIdentity { pair }
    }
    @Test fun moreThanOnePageOfOrphansCannotBlockAnotherFilesChunks() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        val senderDb = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        val root = File(context.cacheDir, "mesh-fair-${UUID.randomUUID()}").apply { mkdirs() }
        try {
            val a = DirectTestSigner(); val c = DirectTestSigner(); val time = System.currentTimeMillis()
            SosRepository(db, c).initialize(); SosRepository(senderDb, a).initialize()
            val ai = identity(); val ci = identity()
            val receiver = DirectChatService(db, c, File(root, "receiver"))
            val sender = DirectChatService(senderDb, a, File(root, "sender"))
            val mesh = MeshChatService(db, c, ci, receiver)
            repeat(128) {
                val chunk = DirectChunk("0".repeat(64), 0, java.util.Base64.getEncoder().encodeToString(byteArrayOf(1)))
                val packet = a.signDirect(DirectBody("CHUNK", UUID.randomUUID().toString(), a.nodeId, c.nodeId,
                    "A", com.sosapppro.domain.wireJson.encodeToString(DirectChunk.serializer(), chunk), time))
                mesh.receive(sealMesh(packet, ci.publicKey, a, ai, time), a.nodeId)
            }
            sender.dao.saveRoom(DirectRoom(c.nodeId, "C", time))
            val file = File(root, "small.jpg").apply { writeBytes(ByteArray(64) { it.toByte() }) }
            sender.send(c.nodeId, "valid file", ChatAttachment(file.path, "small.jpg", "image/jpeg", file.length()))
            val message = sender.dao.pending(c.nodeId).single()
            val manifest = com.sosapppro.domain.wireJson.decodeFromString<DirectPacket>(message.payload)
            mesh.receive(sealMesh(manifest, ci.publicKey, a, ai, time), a.nodeId)
            mesh.receive(sealMesh(sender.chunk(message, 0), ci.publicKey, a, ai, time, 1), a.nodeId)
            mesh.processIncoming()
            assertFalse(receiver.dao.message(message.id)!!.delivered)
            mesh.processIncoming()
            val received = receiver.dao.message(message.id)!!
            assertTrue(received.delivered)
            assertArrayEquals(file.readBytes(), receiver.attachmentFile(received).readBytes())
        } finally { db.close(); senderDb.close(); root.deleteRecursively() }
    }

    @Test fun sosCanUseABetterRouteAfterFirstArrivingAtHopLimit() = runBlocking {
        val databases = (0..2).map { Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build() }
        try {
            val repos = databases.map { SosRepository(it, DirectTestSigner()) }
            repos.forEach { it.initialize() }
            val id = repos[0].saveSos("three-hop-route", null)
            val signed = repos[0].dao.message(id)!!.signed()
            repos[1].receive(signed, 0)
            assertTrue(repos[1].dao.relayCandidates(System.currentTimeMillis(), "C").isEmpty())
            repos[1].receive(signed, 2)
            repos[1].peerAck(id, 1, signed.digest(), "C", hops = 0)
            val forward = repos[1].dao.relayCandidates(System.currentTimeMillis(), "C").single()
            repos[2].receive(forward.signed(), forward.hops - 1)
            assertEquals(signed, repos[2].dao.message(id)!!.signed())
            repos[1].peerAck(id, 1, signed.digest(), "C")
            repos[0].cancelSos(id)
            val closed = repos[0].dao.message(id)!!.signed()
            repos[1].receive(closed, 2); repos[2].receive(closed, 1)
            assertFalse(repos[2].dao.message(id)!!.active)
            assertFalse(repos[2].receive(signed, 5)) // An old revision cannot resurrect a closed SOS.
            assertEquals(1, repos[2].dao.messageCount())
        } finally { databases.forEach { it.close() } }
    }
    @Test fun carrierStoresEncryptedTextAndFileAcrossRestartWithoutSenderOnline() = runBlocking {
        val names = (0..2).map { "mesh-test-${UUID.randomUUID()}" }
        val root = File(context.cacheDir, names[0]).apply { mkdirs() }
        val dbs = names.map { Room.databaseBuilder(context, SosDatabase::class.java, it).build() }.toMutableList()
        val signers = (0..2).map { DirectTestSigner() }
        val identities = (0..2).map { identity() }
        try {
            dbs.forEachIndexed { i, db -> SosRepository(db, signers[i]).initialize() }
            val chats = dbs.mapIndexed { i, db -> DirectChatService(db, signers[i], File(root, "$i")) }
            val presences = dbs.mapIndexed { i, db -> NearbyPresence(db, signers[i], { identities[i].publicKey }) }
            presences.forEach { it.refresh() }
            // Signed recipient key traverses B before A ever sees C.
            presences[1].receive(presences[2].outgoing().single())
            presences[0].receive(presences[1].outgoing().single { it.body.nodeId == signers[2].nodeId })
            val meshes = dbs.mapIndexed { i, db -> MeshChatService(db, signers[i], identities[i], chats[i]) }.toMutableList()
            val a = chats[0]; val c = chats[2]
            a.dao.saveRoom(DirectRoom(c.nodeId, "C", 1))
            a.send(c.nodeId, "private-message-ไม่ใช่ของตัวกลาง")
            val input = File(root, "photo.png").apply { writeBytes(ByteArray(90_001) { (it % 251).toByte() }) }
            a.send(c.nodeId, "ภาพออฟไลน์", ChatAttachment(input.path, "photo.png", "image/png", input.length()))
            val pending = a.dao.pending(c.nodeId)
            meshes[0].prepare(setOf(c.nodeId))
            assertNull(meshes[0].dao.source("${pending.single { it.media() != null }.id}/manifest"))
            // Recipient disconnects: the same pending photo must now be queued for a carrier.
            meshes[0].prepare()
            val frames = meshes[0].outgoing(signers[1].nodeId)
            assertTrue(frames.size > 3)
            // Reconnecting must stop already-prepared local chunks from competing
            // with the direct transfer, including copies headed to a carrier.
            val connectedFrames = meshes[0].outgoing(signers[1].nodeId, setOf(c.nodeId))
            assertTrue(connectedFrames.isNotEmpty()) // Text/manifests still travel.
            assertTrue(connectedFrames.none { it.body.header.priority == 2 })
            assertEquals(frames, meshes[0].outgoing(signers[1].nodeId)) // Disconnect resumes the retained queue.
            for (frame in frames) {
                assertTrue(frame.valid(System.currentTimeMillis()))
                assertFalse(frame.body.ciphertext.contains("private-message"))
                assertTrue(runCatching { identities[1].decrypt(frame) }.isFailure)
                val custody = meshes[1].receive(frame, a.nodeId)
                meshes[0].receiveReceipt(custody, signers[1].nodeId)
            }
            assertEquals(2, a.dao.pending(c.nodeId).size) // Custody is not end-recipient delivery.
            dbs[1].close()
            dbs[1] = Room.databaseBuilder(context, SosDatabase::class.java, names[1]).build()
            val carrierChat = DirectChatService(dbs[1], signers[1], File(root, "1"))
            meshes[1] = MeshChatService(dbs[1], signers[1], identities[1], carrierChat)
            val forwarded = meshes[1].outgoing(c.nodeId).reversed() // chunks precede manifest on the wire
            assertEquals(forwarded.reversed(), meshes[1].outgoing(c.nodeId, setOf(c.nodeId))) // Carriers still deliver files.
            for (frame in forwarded) {
                meshes[2].receive(frame, signers[1].nodeId)
                meshes[2].receive(frame, signers[1].nodeId) // lost custody ACK / duplicate
            }
            // Resume a partial write that stopped between chunk boundaries.
            File(root, "2").mkdirs()
            File(root, "2/${pending.single { it.media() != null }.id}.part").writeBytes(input.readBytes().copyOf(15_003))
            meshes[2].processIncoming()
            assertEquals(2, c.dao.count())
            val photo = c.dao.message(pending.single { it.media() != null }.id)!!
            assertTrue(photo.delivered)
            assertArrayEquals(input.readBytes(), c.attachmentFile(photo).readBytes())
            assertEquals(0, carrierChat.dao.count())
            // C's signed receipt takes the return route later, while A and C remain disconnected.
            for (ack in meshes[2].outgoing(signers[1].nodeId)) meshes[1].receive(ack, c.nodeId)
            for (ack in meshes[1].outgoing(a.nodeId)) meshes[0].receive(ack, signers[1].nodeId)
            meshes[0].processIncoming()
            assertTrue(a.dao.pending(c.nodeId).isEmpty())
            meshes[0].prepare()
            for (message in pending) assertNull(meshes[0].dao.source("${message.id}/manifest"))
            assertTrue(a.attachmentFile(pending.single { it.media() != null }).isFile) // History is retained.
        } finally { dbs.forEach { it.close() }; names.forEach(context::deleteDatabase); root.deleteRecursively() }
    }
    @Test fun androidKeystoreDecryptsAndTamperingExpiryAndWrongRecipientAreRejected() {
        val alias = "mesh-test-${UUID.randomUUID()}"
        try {
            val a = DirectTestSigner(); val b = DirectTestSigner()
            val recipient = MeshIdentity.android(alias)
            val now = System.currentTimeMillis()
            val direct = a.signDirect(DirectBody("MESSAGE", UUID.randomUUID().toString(), a.nodeId, b.nodeId, "A", "private", now))
            val envelope = sealMesh(direct, recipient.publicKey, a, identity(), now)
            assertEquals(direct, recipient.decrypt(envelope))
            assertFalse(envelope.valid(now + MESH_LIFETIME))
            assertFalse(envelope.copy(hops = MAX_HOPS + 1).valid(now))
            assertFalse(envelope.copy(body = envelope.body.copy(header = envelope.body.header.copy(recipient = a.nodeId))).valid(now))
            assertTrue(runCatching { identity().decrypt(envelope) }.isFailure)
        } finally { KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) } }
    }
    @Test fun hopLimitExpiryAndForgedCustodyCannotFinishOrLoseTheSendersQueue() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        val relayDb = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        try {
            val a = DirectTestSigner(); val b = DirectTestSigner(); val c = DirectTestSigner()
            var time = System.currentTimeMillis()
            SosRepository(db, a).initialize(); SosRepository(relayDb, b).initialize()
            val ai = identity(); val ci = identity()
            val body = PresenceBody(c.nodeId, "C", true, 1, time, time + PRESENCE_LIFETIME, ci.publicKey)
            NearbyPresence(db, a, now = { time }).receive(PresencePacket(body = body, publicKey = c.encodedPublicKey, signature = c.signBytes(body.bytes())))
            val chat = DirectChatService(db, a)
            chat.dao.saveRoom(DirectRoom(c.nodeId, "C", time)); chat.send(c.nodeId, "queued")
            val sender = MeshChatService(db, a, ai, chat, now = { time })
            val carrier = MeshChatService(relayDb, b, identity(), DirectChatService(relayDb, b), now = { time })
            sender.prepare(); val packet = sender.outgoing(b.nodeId).single()
            val receipt = carrier.receive(packet.copy(hops = 0), a.nodeId)
            assertTrue(carrier.outgoing(c.nodeId).isEmpty())
            assertTrue(runCatching { sender.receiveReceipt(receipt.copy(digest = "0".repeat(64)), b.nodeId) }.isFailure)
            assertTrue(runCatching { sender.receiveReceipt(receipt, c.nodeId) }.isFailure)
            sender.receiveReceipt(receipt, b.nodeId)
            assertFalse(chat.dao.pending(c.nodeId).single().delivered)
            carrier.receive(packet.copy(hops = 2), a.nodeId)
            assertEquals(1, carrier.outgoing(c.nodeId).single().hops)
            time += MESH_LIFETIME
            assertTrue(carrier.outgoing(c.nodeId).isEmpty())
            sender.prepare()
            assertNotEquals(packet.body.header.id, sender.outgoing(b.nodeId).single().body.header.id)
            assertEquals(1, chat.dao.pending(c.nodeId).size)
        } finally { db.close(); relayDb.close() }
    }
    @Test fun preparedMessagesWaitingForDeliveryDoNotStarveNewMessages() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        try {
            val a = DirectTestSigner(); val c = DirectTestSigner(); val time = System.currentTimeMillis()
            SosRepository(db, a).initialize()
            val encryption = identity()
            val body = PresenceBody(c.nodeId, "C", true, 1, time, time + PRESENCE_LIFETIME, encryption.publicKey)
            NearbyPresence(db, a).receive(PresencePacket(body = body, publicKey = c.encodedPublicKey, signature = c.signBytes(body.bytes())))
            val chat = DirectChatService(db, a)
            chat.dao.saveRoom(DirectRoom(c.nodeId, "C", time))
            repeat(51) { chat.send(c.nodeId, "queued $it") }
            val mesh = MeshChatService(db, a, identity(), chat)
            mesh.prepare()
            assertEquals(1, chat.dao.pendingMesh().size)
            mesh.prepare()
            assertTrue(chat.dao.pendingMesh().isEmpty())
            assertEquals(51, chat.dao.count())
            assertEquals(50, chat.dao.pending(c.nodeId).size) // Legacy page limit; no recipient ACK was forged.
        } finally { db.close() }
    }
    @Test fun presenceIsSignedExpiresAndUpdatesAvailabilityWithoutNameIdentityConfusion() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        val other = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        try {
            val a = DirectTestSigner(); val b = DirectTestSigner(); var time = System.currentTimeMillis()
            val repo = SosRepository(db, a); repo.initialize(); SosRepository(other, b).initialize()
            repo.saveProfile("ชื่อซ้ำ", true)
            val presence = NearbyPresence(db, a, now = { time }); val receiver = NearbyPresence(other, b, now = { time })
            presence.refresh(); val packet = presence.outgoing().single()
            assertTrue(receiver.receive(packet)); assertFalse(receiver.receive(packet))
            assertTrue(other.nearbyDao().node(a.nodeId)!!.available)
            assertFalse(packet.copy(body = packet.body.copy(name = "ปลอม")).valid(time))
            time += PRESENCE_LIFETIME; assertFalse(packet.valid(time))
            repo.saveProfile("ชื่อซ้ำ", false); presence.refresh()
            receiver.receive(presence.outgoing().single())
            assertFalse(other.nearbyDao().node(a.nodeId)!!.available)
        } finally { db.close(); other.close() }
    }
    @Test fun migrationPreservesOldNearbyMessagesAndQueues() {
        val name = "mesh-migration-test"
        context.deleteDatabase(name)
        migration.createDatabase(name, 3).apply {
            execSQL("INSERT INTO direct_rooms VALUES('peer','Friend',100)")
            execSQL("INSERT INTO direct_messages VALUES('id','peer','Keep me',100,100,1,'signed',0,1)")
            close()
        }
        migration.runMigrationsAndValidate(name, 4, true, NEARBY_MIGRATION).use { db ->
            db.query("SELECT text,delivered FROM direct_messages").use { assertTrue(it.moveToFirst()); assertEquals("Keep me", it.getString(0)); assertEquals(0, it.getInt(1)) }
        }
        context.deleteDatabase(name)
    }
}
