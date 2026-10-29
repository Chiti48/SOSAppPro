package com.sosapppro

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sosapppro.chat.*
import com.sosapppro.data.*
import com.sosapppro.domain.wireJson
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Base64
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class DirectMediaTest {
    @Test fun photoBatchesReduceRoundTripsAndRecoverAMissingMiddleChunk() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<SOSApplication>()
        for (loseChunk in listOf(false, true)) {
            val root = File(app.cacheDir, "photo-speed-${UUID.randomUUID()}").apply { mkdirs() }
            val dbs = (0..1).map { Room.inMemoryDatabaseBuilder(app, SosDatabase::class.java).build() }
            try {
                val keys = (0..1).map { DirectTestSigner() }
                dbs.forEachIndexed { i, db -> SosRepository(db, keys[i]).initialize() }
                val chats = dbs.mapIndexed { i, db -> DirectChatService(db, keys[i], File(root, "$i")) }
                val wire = ArrayDeque<Triple<Int, Int, String>>()
                var clock = 1_000L
                val links = chats.mapIndexed { i, chat -> DirectChatLink(chat,
                    { endpoint, payload -> wire.add(Triple(i, endpoint.toInt(), payload)) }, { clock }) }
                links[0].connected("1", "b".repeat(64)); links[1].connected("0", "b".repeat(64))
                links.forEach { it.flush() }
                repeat(4) {
                    repeat(wire.size) { val (from, to, payload) = wire.removeFirst(); links[to].receive(from.toString(), payload) }
                }
                assertTrue(wire.isEmpty())
                chats[0].dao.saveRoom(DirectRoom(chats[1].nodeId, "Receiver", clock))
                val input = File(root, "photo.jpg").apply { writeBytes(ByteArray(300_013) { (it % 251).toByte() }) }
                chats[0].send(chats[1].nodeId, "batched photo", ChatAttachment(input.path, input.name, "image/jpeg", input.length()))
                val message = chats[0].dao.pending(chats[1].nodeId).single()
                links[0].flush()
                var rounds = 0
                var dropped = false
                var largestBatch = 0
                while (!chats[0].dao.message(message.id)!!.delivered && rounds < 60) {
                    if (wire.isEmpty()) { clock += 3_001; links.forEach { it.flush() } }
                    val count = wire.size
                    // Nearby callbacks may reorder the four in-flight chunks.
                    val flight = List(count) { wire.removeFirst() }
                    if (!loseChunk && flight.all { wireJson.decodeFromString<DirectPacket>(it.third).body.type == "CHUNK" })
                        wire.addAll(flight.reversed()) else wire.addAll(flight)
                    var chunks = 0
                    repeat(count) {
                        val (from, to, payload) = wire.removeFirst()
                        val packet = wireJson.decodeFromString<DirectPacket>(payload)
                        if (packet.body.type == "CHUNK") {
                            chunks++
                            assertTrue(payload.toByteArray(Charsets.UTF_8).size < 32_000)
                            val offset = wireJson.decodeFromString<DirectChunk>(packet.body.text).offset
                            if (loseChunk && !dropped && offset == DIRECT_CHUNK_BYTES.toLong()) {
                                dropped = true
                                return@repeat
                            }
                        }
                        links[to].receive(from.toString(), payload)
                    }
                    largestBatch = maxOf(largestBatch, chunks)
                    rounds++; clock += 50 // Deterministic link steps, not a real-radio speed claim.
                }
                assertEquals(4, largestBatch)
                assertTrue(chats[0].dao.message(message.id)!!.delivered)
                assertArrayEquals(input.readBytes(), chats[1].attachmentFile(chats[1].dao.message(message.id)!!).readBytes())
                assertEquals(1, chats[1].dao.count())
                if (loseChunk) assertTrue(dropped) else {
                    val chunkCount = (input.length() + DIRECT_CHUNK_BYTES - 1) / DIRECT_CHUNK_BYTES
                    assertTrue("Expected batch latency rather than one round trip per chunk", rounds <= 2 * ((chunkCount + 3) / 4) + 2)
                    println("Photo transfer: $chunkCount chunks, $rounds one-way link steps; stop-and-wait needs ${chunkCount * 2 + 2}")
                }
            } finally { dbs.forEach { it.close() }; root.deleteRecursively() }
        }
    }
    @Test fun meshCapablePeersResumeLargeOfflinePhotoDirectlyAfterDisconnectAndLostAck() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<SOSApplication>()
        val root = File(app.cacheDir, "media-link-${UUID.randomUUID()}").apply { mkdirs() }
        val dbs = (0..1).map { Room.inMemoryDatabaseBuilder(app, SosDatabase::class.java).build() }
        try {
            val keys = (0..1).map { DirectTestSigner() }
            dbs.forEachIndexed { index, db -> SosRepository(db, keys[index]).initialize() }
            val chats = dbs.mapIndexed { index, db -> DirectChatService(db, keys[index], File(root, "$index")) }
            val sender = chats[0]; val receiver = chats[1]
            sender.dao.saveRoom(DirectRoom(receiver.nodeId, "Receiver", 1))
            val input = File(root, "offline.jpg").apply { writeBytes(ByteArray(2_400_013) { (it % 251).toByte() }) }
            sender.send(receiver.nodeId, "offline photo", ChatAttachment(input.path, "offline.jpg", "image/jpeg", input.length()))
            val message = sender.dao.pending(receiver.nodeId).single()
            val wire = ArrayDeque<Triple<Int, Int, String>>()
            var clock = 1000L
            val links = chats.mapIndexed { index, chat -> DirectChatLink(chat,
                { endpoint, payload -> wire.add(Triple(index, endpoint.toInt(), payload)) }, { clock }, meshEnabled = { true }) }
            suspend fun drain(limit: Int = 1000, dropAck: Boolean = false) {
                var count = 0
                while (wire.isNotEmpty() && count++ < limit) {
                    val (from, to, payload) = wire.removeFirst()
                    if (dropAck && wireJson.decodeFromString<DirectPacket>(payload).body.type == "ACK") continue
                    links[to].receive(from.toString(), payload)
                }
            }
            fun connect() {
                links[0].connected("1", "a".repeat(64)); links[1].connected("0", "a".repeat(64))
            }
            connect(); links.forEach { it.flush() }; drain()
            links.forEach { it.flush() }; drain(limit = 50)
            val partial = receiver.dao.message(message.id)
            assertNotNull("Mesh support must not disable a connected file transfer", partial)
            val savedBytes = receiver.receivedBytes(partial!!)
            assertTrue(savedBytes in 1 until input.length())
            assertFalse(partial.delivered)
            // Disconnect with an in-flight offset/chunk; neither device has a Cloud account.
            links[0].disconnected("1"); links[1].disconnected("0"); wire.clear()
            clock += 20_000
            connect(); links.forEach { it.flush() }; drain()
            // Only the receiver pumps: older senders may wait for an OFFSET instead of
            // restarting MEDIA themselves once they know a recipient supports Mesh.
            links[1].flush(); drain(dropAck = true)
            assertTrue(receiver.dao.message(message.id)!!.delivered)
            assertFalse(sender.dao.message(message.id)!!.delivered)
            assertArrayEquals(input.readBytes(), receiver.attachmentFile(partial).readBytes())
            clock += 20_000
            links.forEach { it.flush() }; drain()
            assertTrue(sender.dao.pending(receiver.nodeId).isEmpty())
            assertEquals(1, receiver.dao.count())
            dbs.forEach { assertNull(it.dao().user()!!.cloudUid) }
        } finally { dbs.forEach { it.close() }; root.deleteRecursively() }
    }

    @Test fun fileResumesAfterLostOffsetAndAckOnlyFollowsCompleteVerifiedFile() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<SOSApplication>()
        val root = File(app.cacheDir, "media-test-${UUID.randomUUID()}").apply { mkdirs() }
        val aDb = Room.inMemoryDatabaseBuilder(app, SosDatabase::class.java).build()
        val bDb = Room.inMemoryDatabaseBuilder(app, SosDatabase::class.java).build()
        val aKey = DirectTestSigner(); val bKey = DirectTestSigner()
        try {
            SosRepository(aDb, aKey).initialize(); SosRepository(bDb, bKey).initialize()
            val a = DirectChatService(aDb, aKey, File(root, "a"))
            var b = DirectChatService(bDb, bKey, File(root, "b"))
            a.dao.saveRoom(DirectRoom(b.nodeId, "B", 1))
            val input = File(root, "clip.mp4").apply { writeBytes(ByteArray(70_000) { (it % 251).toByte() }) }
            a.send(b.nodeId, "วิดีโอทดสอบ", ChatAttachment(input.path, "clip.mp4", "video/mp4", input.length()))
            val message = a.dao.pending(b.nodeId).single()
            val manifest = wireJson.decodeFromString<DirectPacket>(message.payload)
            var response = b.receive(manifest, a.nodeId)!!
            assertEquals("OFFSET", response.body.type)
            val first = a.nextChunk(response, b.nodeId)!!
            assertTrue(first.encode().toByteArray(Charsets.UTF_8).size < 32_000)
            response = b.receive(first, a.nodeId)!!
            assertFalse(b.dao.message(message.id)!!.delivered)
            assertFalse(a.dao.message(message.id)!!.delivered)
            // Recreate handler, then resend manifest: offset is recovered from the durable partial file.
            b = DirectChatService(bDb, bKey, File(root, "b"))
            response = b.receive(manifest, a.nodeId)!!
            assertEquals(DIRECT_CHUNK_BYTES.toLong(), wireJson.decodeFromString<DirectOffset>(response.body.text).offset)
            // Duplicate chunk cannot append the bytes twice.
            assertEquals(response.body.text, b.receive(first, a.nodeId)!!.body.text)
            var rounds = 0
            while (response.body.type == "OFFSET") {
                check(rounds++ < 10)
                response = b.receive(a.nextChunk(response, b.nodeId)!!, a.nodeId)!!
            }
            assertEquals("ACK", response.body.type)
            assertArrayEquals(input.readBytes(), b.attachmentFile(b.dao.message(message.id)!!).readBytes())
            assertTrue(b.dao.message(message.id)!!.delivered)
            assertEquals("ACK", b.receive(manifest, a.nodeId)!!.body.type)
            a.receive(response, b.nodeId)
            assertTrue(a.dao.pending(b.nodeId).isEmpty())
            assertEquals(1, b.dao.count())
        } finally { aDb.close(); bDb.close(); root.deleteRecursively() }
    }
    @Test fun corruptBytesNeverBecomeDeliveredAndAnotherPeerCannotSupplyChunks() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<SOSApplication>()
        val root = File(app.cacheDir, "media-test-${UUID.randomUUID()}").apply { mkdirs() }
        val aDb = Room.inMemoryDatabaseBuilder(app, SosDatabase::class.java).build()
        val bDb = Room.inMemoryDatabaseBuilder(app, SosDatabase::class.java).build()
        val aKey = DirectTestSigner(); val bKey = DirectTestSigner(); val other = DirectTestSigner()
        try {
            SosRepository(aDb, aKey).initialize(); SosRepository(bDb, bKey).initialize()
            val a = DirectChatService(aDb, aKey, File(root, "a")); val b = DirectChatService(bDb, bKey, File(root, "b"))
            a.dao.saveRoom(DirectRoom(b.nodeId, "B", 1))
            val input = File(root, "voice.m4a").apply { writeBytes(byteArrayOf(1,2,3)) }
            a.send(b.nodeId, "", ChatAttachment(input.path, "voice.m4a", "audio/mp4", input.length()))
            val message = a.dao.pending(b.nodeId).single()
            val manifest = wireJson.decodeFromString<DirectPacket>(message.payload)
            val offset = b.receive(manifest, a.nodeId)!!
            val chunk = a.nextChunk(offset, b.nodeId)!!
            assertTrue(runCatching { b.receive(chunk, other.nodeId) }.isFailure)
            val decoded = wireJson.decodeFromString<DirectChunk>(chunk.body.text)
            val corrupt = aKey.signDirect(chunk.body.copy(text = wireJson.encodeToString(decoded.copy(data = Base64.getEncoder().encodeToString(byteArrayOf(4,5,6))))))
            val retry = b.receive(corrupt, a.nodeId)!!
            assertEquals("OFFSET", retry.body.type)
            assertEquals(0L, wireJson.decodeFromString<DirectOffset>(retry.body.text).offset)
            assertFalse(b.dao.message(message.id)!!.delivered)
            assertFalse(b.attachmentFile(b.dao.message(message.id)!!).exists())
            assertEquals("ACK", b.receive(chunk, a.nodeId)!!.body.type)
        } finally { aDb.close(); bDb.close(); root.deleteRecursively() }
    }
}
