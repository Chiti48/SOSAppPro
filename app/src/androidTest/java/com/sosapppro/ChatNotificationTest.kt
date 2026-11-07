package com.sosapppro

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.rule.GrantPermissionRule
import com.sosapppro.chat.*
import com.sosapppro.data.*
import com.sosapppro.domain.wireJson
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID

class ChatNotificationTest {
    @get:Rule val permission = GrantPermissionRule.grant(*if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else emptyArray())

    @Test fun nearbyMessagesAndCompletedFilesAlertOnceAfterCommitAndSurviveReopen() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = context.getSystemService(NotificationManager::class.java)
        val namespace = "chat-notify-${UUID.randomUUID()}"
        val notifications = ChatNotifications(context, namespace)
        val filename = "$namespace.db"
        var db = Room.databaseBuilder(context, SosDatabase::class.java, filename).build()
        val senderDb = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        val sender = DirectTestSigner(); val recipient = DirectTestSigner()
        val folder = File(context.cacheDir, namespace).apply { mkdirs() }
        var callbacks = 0
        fun receiver() = DirectChatService(db, recipient, File(folder, "received"), onMessageReceived = {
            assertFalse(db.inTransaction())
            assertTrue(it.delivered)
            callbacks++
            notifications.received(it)
        })
        var chat = receiver()
        val sending = DirectChatService(senderDb, sender, File(folder, "sent"))
        val tag = "chat:$namespace:nearby:${sender.nodeId}"
        suspend fun until(condition: () -> Boolean) = withTimeout(5_000) { while (!condition()) delay(50) }
        try {
            val requester = SosRepository(db, recipient)
            val helper = SosRepository(senderDb, sender)
            requester.initialize(); helper.initialize()
            helper.saveProfile("ทีมกู้ภัย", true)
            val sosId = requester.saveSos("รออยู่หน้าโรงเรียน", null)
            helper.receive(requester.dao.message(sosId)!!.signed(), 7)
            val rescue = RescueRepository(senderDb, sending)
            coroutineScope { (1..2).map { async(Dispatchers.IO) { rescue.setStage(sosId, RescueStage.ACCEPTED) } }.awaitAll() }
            val reply = sending.dao.pending(recipient.nodeId).single()
            val packet = wireJson.decodeFromString<DirectPacket>(reply.payload)
            assertEquals("รับเคสแล้ว กำลังไปช่วยเหลือ\nคำขอ SOS ของคุณ “รออยู่หน้าโรงเรียน”", packet.body.text)
            coroutineScope { (1..5).map { async(Dispatchers.IO) { assertEquals("ACK", chat.receive(packet, sender.nodeId)?.body?.type) } }.awaitAll() }
            until { manager.activeNotifications.any { it.tag == tag } }
            assertEquals(1, callbacks)
            val notification = manager.activeNotifications.single { it.tag == tag }.notification
            assertTrue(notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString().contains("ทีมกู้ภัย"))
            assertEquals(packet.body.text, notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
            assertEquals(0, notification.flags and Notification.FLAG_ONLY_ALERT_ONCE)
            notifications.clear()
            until { manager.activeNotifications.none { it.tag == tag } }
            db.close(); db = Room.databaseBuilder(context, SosDatabase::class.java, filename).build(); chat = receiver()
            sending.receive(requireNotNull(chat.receive(packet, sender.nodeId)), recipient.nodeId)
            assertTrue(sending.dao.pending(recipient.nodeId).isEmpty())
            assertEquals(1, callbacks)
            assertTrue(manager.activeNotifications.none { it.tag == tag })
            val invalid = packet.copy(signature = "invalid")
            assertTrue(runCatching { chat.receive(invalid, sender.nodeId) }.isFailure)
            chat.send(sender.nodeId, "ข้อความของตัวเอง")
            assertEquals(1, callbacks)
            sending.dao.saveRoom(DirectRoom(recipient.nodeId, "Receiver", 1))
            val file = File(folder, "test.txt").apply { writeText("attachment body") }
            sending.send(recipient.nodeId, "", ChatAttachment(file.path, "test.txt", "text/plain", file.length()))
            val message = sending.dao.pending(recipient.nodeId).single()
            val manifest = com.sosapppro.domain.wireJson.decodeFromString<DirectPacket>(message.payload)
            assertEquals("OFFSET", chat.receive(manifest, sender.nodeId)?.body?.type)
            assertEquals(1, callbacks) // Do not notify before all bytes and checksum are verified.
            val chunk = sending.chunk(message, 0)
            assertEquals("ACK", chat.receive(chunk, sender.nodeId)?.body?.type)
            until { manager.activeNotifications.any { it.tag == tag } }
            assertEquals(2, callbacks)
            assertTrue(manager.activeNotifications.single { it.tag == tag }.notification.extras
                .getCharSequence(Notification.EXTRA_TEXT).toString().contains("test.txt"))
            chat.receive(chunk, sender.nodeId); chat.receive(manifest, sender.nodeId)
            assertEquals(2, callbacks)
        } finally {
            notifications.clear(); db.close(); senderDb.close(); context.deleteDatabase(filename); folder.deleteRecursively()
        }
    }

    @Test fun cloudAndNearbyNotificationsAreIsolatedByAccountAndConversation() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = context.getSystemService(NotificationManager::class.java)
        val firstId = "notify-a-${UUID.randomUUID()}"; val secondId = "notify-b-${UUID.randomUUID()}"
        val first = ChatNotifications(context, firstId); val second = ChatNotifications(context, secondId)
        val message = ChatMessageEntity("receiver", "message", "room", "sender", "Sender", "online", 1)
        try {
            first.received(message); second.received(message)
            runBlocking { withTimeout(5_000) { while (manager.activeNotifications.count { it.tag?.startsWith("chat:$firstId:") == true || it.tag?.startsWith("chat:$secondId:") == true } != 2) delay(50) } }
            first.clear()
            runBlocking { withTimeout(5_000) { while (manager.activeNotifications.any { it.tag?.startsWith("chat:$firstId:") == true }) delay(50) } }
            assertTrue(manager.activeNotifications.any { it.tag == "chat:$secondId:cloud:room" })
            first.received(message.copy(senderUid = "receiver"))
            assertTrue(manager.activeNotifications.none { it.tag?.startsWith("chat:$firstId:") == true })
        } finally { first.clear(); second.clear() }
    }
}
