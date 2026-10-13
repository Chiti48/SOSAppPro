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
