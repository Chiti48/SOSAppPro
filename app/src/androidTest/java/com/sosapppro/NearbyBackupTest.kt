package com.sosapppro

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.firebase.firestore.Source
import com.sosapppro.chat.*
import com.sosapppro.cloud.*
import com.sosapppro.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class NearbyBackupTest {
    @Test fun privateTextAndFileBackupsAreIdempotentAndRequireServerAndAccountReceipts() = runBlocking {
        assumeTrue(BuildConfig.CLOUD_MODE == "EMULATOR")
        val app = ApplicationProvider.getApplicationContext<SOSApplication>()
        val name = "backup-test-${UUID.randomUUID()}"
        val root = File(app.cacheDir, name).apply { mkdirs() }
        val db = Room.inMemoryDatabaseBuilder(app, SosDatabase::class.java).build()
        val cloud = CloudBackend(app, name)
        val key = DirectTestSigner(); val peer = DirectTestSigner()
        val repo = SosRepository(db, key)
        try {
            repo.initialize()
            val uid = cloud.emailSignIn("$name@example.test", "test-only-123", true)
            repo.bindCloud(uid)
            val user = repo.dao.user()!!
            val profile = repo.dao.pending().single { it.type == "USER" }
            cloud.upload(profile, user, null); repo.cloudAck(profile)
            val chat = DirectChatService(db, key, File(root, "files"))
            chat.dao.saveRoom(DirectRoom(peer.nodeId, "Peer", 1))
            chat.send(peer.nodeId, "offline text")
            val input = File(root, "photo.png").apply { writeBytes(ByteArray(12345) { (it % 251).toByte() }) }
            chat.send(peer.nodeId, "picture", ChatAttachment(input.path, "photo.png", "image/png", input.length()))
            val backup = NearbyBackup(cloud)
            val text = chat.dao.backupPending().single { it.media() == null }
            val unreachable = CloudBackend(app, "$name-unreachable")
            unreachable.firestore!!.useEmulator("127.0.0.1", 65534)
            unreachable.emailSignIn("$name@example.test", "test-only-123", false)
            assertTrue(runCatching { withTimeout(1500) { NearbyBackup(unreachable).upload(user, text, null) } }.isFailure)
            assertFalse(chat.dao.message(text.id)!!.cloudSynced)
            unreachable.auth?.signOut(); unreachable.firestore?.terminate()?.await()
            val document = cloud.firestore!!.collection("users").document(uid).collection("devices").document(user.localUuid)
                .collection("nearbyMessages")
            for (message in chat.dao.backupPending()) {
                val file = if (message.media() == null) null else chat.attachmentFile(message)
                backup.upload(user, message, file)
                val firstReceipt = document.document(message.id).get(Source.SERVER).await().getTimestamp("serverAt")
                assertNotNull(firstReceipt)
                // Simulate a process dying after server commit but before the local receipt.
                assertFalse(chat.dao.message(message.id)!!.cloudSynced)
                backup.upload(user, message, file)
                assertEquals(firstReceipt, document.document(message.id).get(Source.SERVER).await().getTimestamp("serverAt"))
                chat.dao.backupAck(message.id, message.payload)
            }
            assertTrue(chat.dao.backupPending().isEmpty())
            assertEquals(2, document.get(Source.SERVER).await().size())
            val photo = chat.dao.pending(peer.nodeId).single { it.media() != null }
            assertArrayEquals(input.readBytes(), cloud.storage!!.reference.child("nearby/$uid/${user.localUuid}/${photo.id}").getBytes(20000).await())
            assertFalse(chat.dao.message(photo.id)!!.delivered) // A backup is not a recipient ACK.
            cloud.emailSignIn("other-$name@example.test", "test-only-123", true)
            assertTrue(runCatching { backup.upload(user, text, null) }.exceptionOrNull() is AccountRequired)
            assertTrue(runCatching { document.document(text.id).get(Source.SERVER).await() }.isFailure)
        } finally {
            cloud.auth?.signOut(); cloud.firestore?.terminate()?.await()
            db.close(); root.deleteRecursively()
        }
    }
}
