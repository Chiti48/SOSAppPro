package com.sosapppro

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.os.Build
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.sosapppro.chat.*
import com.sosapppro.cloud.CloudBackend
import com.sosapppro.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.sync.withLock
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.Rule
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ChatIntegrationTest {
    @get:Rule val permission = GrantPermissionRule.grant(*if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else emptyArray())
    private suspend fun until(condition: suspend () -> Boolean) = withTimeout(20_000) { while (!condition()) delay(60) }
    @Test fun twoAccountsExchangeTextAndPrivateAttachmentWithoutDuplicateMessages() = runBlocking {
        assumeTrue(BuildConfig.CLOUD_MODE == "EMULATOR")
        val app = ApplicationProvider.getApplicationContext<SOSApplication>()
        val suffix = UUID.randomUUID().toString()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val aDb = Room.inMemoryDatabaseBuilder(app, SosDatabase::class.java).build()
        val bDb = Room.inMemoryDatabaseBuilder(app, SosDatabase::class.java).build()
        val aCloud = CloudBackend(app, "chat-test-a-$suffix")
        val bCloud = CloudBackend(app, "chat-test-b-$suffix")
        val alice = aCloud.emailSignIn("alice-$suffix@test.invalid", "test-only-123", true)
        val bob = bCloud.emailSignIn("bob-$suffix@test.invalid", "test-only-123", true)
        val aRepo = SosRepository(aDb, DeviceIdentity()); aRepo.initialize(); aRepo.bindCloud(alice); aRepo.saveProfile("Alice", false)
        val bRepo = SosRepository(bDb, DeviceIdentity()); bRepo.initialize(); bRepo.bindCloud(bob); bRepo.saveProfile("Bob", false)
        val a = ChatService(app, aDb, aCloud, scope, false)
        val received = java.util.concurrent.CopyOnWriteArrayList<String>()
        val notifications = ChatNotifications(app, "cloud-$suffix")
        val manager = app.getSystemService(NotificationManager::class.java)
        val b = ChatService(app, bDb, bCloud, scope, false, onMessageReceived = {
            assertFalse("notification before commit", bDb.inTransaction())
            notifications.received(it)
            received += it.id
        })
        val file = File(app.filesDir, "chat-integration-$suffix.txt")
        try {
            val room = a.createRoom("Integration test")
            assertNotNull(a.dao.room(alice, room))
            assertEquals(room, b.joinRoom("คำเชิญ SOSAppPro\n${room.uppercase()}\nเข้าร่วมด้วยบัญชีของคุณ"))
            // Send must work immediately, before room snapshot listeners have even started.
            assertNotNull(b.dao.room(bob, room))
            assertEquals(room, b.joinRoom(room))
            withContext(Dispatchers.Main) { a.start(); b.start() }
            until { a.dao.room(alice, room) != null && b.dao.room(bob, room) != null }
            aCloud.firestore!!.disableNetwork().await()
            val id = a.send(room, "ต้องการความช่วยเหลือ", null)
            assertEquals("PENDING", a.dao.message(alice, id)!!.state)
            aCloud.firestore!!.enableNetwork().await()
            assertTrue(a.flush())
            until { b.dao.message(bob, id) != null }
            assertFalse(b.dao.message(bob, id)!!.seen)
            assertEquals(0L, a.dao.message(alice, id)!!.readAt)
            bCloud.firestore!!.disableNetwork().await()
            b.markVisibleRead(room, listOf(id))
            assertTrue(b.dao.message(bob, id)!!.seen)
            assertEquals(listOf(id), b.dao.pendingReads(bob).map { it.id })
            assertEquals(0L, a.dao.message(alice, id)!!.readAt)
            bCloud.firestore!!.enableNetwork().await()
            assertTrue(b.flush())
            until { a.dao.message(alice, id)!!.readAt > 0 }
            assertTrue(b.dao.pendingReads(bob).isEmpty())
            val reply = b.send(room, "รับทราบ", null); assertTrue(b.flush())
            until { a.dao.message(alice, reply) != null }
            file.writeText("file attachment survives upload and private download")
            val attachmentId = a.send(room, "เอกสารแนบ", ChatAttachment(file.absolutePath, "report.txt", "text/plain", file.length()))
            assertTrue(a.flush())
            until { b.dao.message(bob, attachmentId) != null }
            val downloaded = b.download(b.dao.message(bob, attachmentId)!!)
            assertEquals(file.readText(), downloaded.readText())
            // Simulate a lost local ACK after the immutable remote object/message were committed.
            aDb.openHelper.writableDatabase.execSQL("UPDATE chat_messages SET state='PENDING' WHERE id=?", arrayOf(attachmentId))
            assertTrue(a.flush())
            withContext(Dispatchers.Main) { b.stop(); b.start() }
            until { b.dao.messages(bob).first().count { it.roomId == room } == 3 }
            delay(500)
            assertEquals(3, b.dao.messages(bob).first().size)
            assertEquals(listOf(id, attachmentId), received.toList())
            // Closing the UI must not stop receiving; reconnect catches up once, without alerting on the sender's own messages.
            withContext(Dispatchers.Main) { b.retain("main"); b.release("main") }
            bCloud.firestore!!.disableNetwork().await()
            val missed = a.send(room, "ส่งขณะผู้รับไม่มีอินเทอร์เน็ต", null); assertTrue(a.flush())
            bCloud.firestore!!.enableNetwork().await()
            until { missed in received }
            assertEquals(listOf(id, attachmentId, missed), received.toList())
            until { manager.activeNotifications.any { it.tag == "chat:cloud-$suffix:cloud:$room" &&
                it.notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString() == "ส่งขณะผู้รับไม่มีอินเทอร์เน็ต" } }
            assertTrue(a.dao.pending(alice).isEmpty())
            // A large attachment must not prevent a new text draft from entering the durable queue.
            val mediaId = a.send(room, "queued file", ChatAttachment(file.path, "report.txt", "text/plain", file.length()))
            val urgentId = aCloud.accountGate.withLock {
                withTimeout(2_000) { a.send(room, "ข้อความระหว่างอัปโหลด", null) }
            }
            assertEquals(listOf(urgentId, mediaId), a.dao.pending(alice).map { it.id })
            assertTrue(a.flush())
            until { b.dao.message(bob, urgentId) != null && b.dao.message(bob, mediaId) != null }

            // Exercise real image preparation and real video bytes through private Cloud storage.
            val captureFolder = File(app.cacheDir, "chat_capture").apply { mkdirs() }
            val photo = File(captureFolder, "cloud-photo-$suffix.png")
            val video = File(captureFolder, "cloud-video-$suffix.mp4")
            val drafts = mutableListOf<ChatAttachment>()
            try {
                val bitmap = android.graphics.Bitmap.createBitmap(1600, 1200, android.graphics.Bitmap.Config.ARGB_8888)
                try {
                    val random = java.util.Random(42)
                    bitmap.setPixels(IntArray(1600 * 1200) { random.nextInt() or 0xff000000.toInt() }, 0, 1600, 0, 0, 1600, 1200)
                    photo.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                } finally { bitmap.recycle() }
                val originalDigest = fileDigest(photo)
                val image = a.importAttachment(androidx.core.content.FileProvider.getUriForFile(app, "${app.packageName}.files", photo))
                drafts += image
                assertTrue(image.bytes < photo.length() / 4)
                assertEquals(originalDigest, fileDigest(photo))
                androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().context.assets.open("video-tiny.mp4").use { input ->
                    video.outputStream().use(input::copyTo)
                }
                drafts += a.importAttachment(androidx.core.content.FileProvider.getUriForFile(app, "${app.packageName}.files", video))
                for (draft in drafts) {
                    val sent = a.send(room, "", draft)
                    assertTrue(a.flush())
                    until { b.dao.message(bob, sent) != null }
                    assertEquals(fileDigest(File(draft.path)), fileDigest(b.download(b.dao.message(bob, sent)!!)))
                }
            } finally {
                drafts.forEach(a::discardAttachment)
                photo.delete(); video.delete()
            }
        } finally {
            withContext(Dispatchers.Main) { a.stop(); b.stop() }
            notifications.clear()
            scope.cancel(); aDb.close(); bDb.close(); aCloud.signOut(); bCloud.signOut(); file.delete()
        }
    }
    @Test fun queuedChatAndUnreadStateSurviveDatabaseReopen() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<SOSApplication>()
        val name = "chat-durability-test"
        app.deleteDatabase(name)
        var db = Room.databaseBuilder(app, SosDatabase::class.java, name).build()
        val msg = ChatMessageEntity("alice", "id", "room", "alice", "Alice", "queued", 100)
        db.chatDao().insert(msg); db.close()
        db = Room.databaseBuilder(app, SosDatabase::class.java, name).build()
        assertEquals(msg, db.chatDao().pending("alice").single())
        assertTrue(db.chatDao().pending("bob").isEmpty())
        assertEquals(-1L, db.chatDao().insert(msg))
        db.close(); app.deleteDatabase(name); Unit
    }
}
