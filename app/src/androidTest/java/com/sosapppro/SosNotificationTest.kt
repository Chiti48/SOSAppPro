package com.sosapppro

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.rule.GrantPermissionRule
import androidx.test.platform.app.InstrumentationRegistry
import com.sosapppro.data.*
import com.sosapppro.domain.*
import com.sosapppro.relay.SosNotifications
import com.sosapppro.chat.signDirect
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class SosNotificationTest {
    @get:Rule val permission = GrantPermissionRule.grant(*if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else emptyArray())

    @Test fun alertsAfterCommitDeduplicatesAcrossReopenAndRemovesClosedRequests() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = context.getSystemService(NotificationManager::class.java)
        val namespace = "notification-test-${UUID.randomUUID()}"
        val notifications = SosNotifications(context, namespace)
        val filename = "$namespace.db"
        var db = Room.databaseBuilder(context, SosDatabase::class.java, filename).build()
        val sender = DirectTestSigner()
        var callbackCount = 0
        fun repository() = SosRepository(db, DirectTestSigner(), onSosReceived = { previous, current ->
            assertFalse("notification before commit", db.inTransaction())
            callbackCount++
            notifications.received(previous, current)
        })
        var repo = repository()
        val time = System.currentTimeMillis()
        val original = SosBody(id = UUID.randomUUID().toString(), originNodeId = sender.nodeId,
            localUuid = UUID.randomUUID().toString(), authorName = "Synthetic sender", text = "Synthetic SOS",
            revision = 1, createdAt = time, updatedAt = time, expiresAt = time + DAY_MS, active = true)
        val signedOriginal = sender.sign(original)
        fun active() = manager.activeNotifications.filter { it.tag == "sos:$namespace:${original.id}" }
        try {
            coroutineScope { (1..5).map { async(Dispatchers.IO) { assertTrue(repo.receive(signedOriginal, 7)) } }.awaitAll() }
            assertEquals(1, callbackCount)
            withTimeout(5_000) { while (active().isEmpty()) delay(50) }
            assertEquals("Synthetic SOS", active().single().notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
            assertEquals(NotificationManager.IMPORTANCE_HIGH, manager.getNotificationChannel(SosNotifications.CHANNEL).importance)
            manager.cancel(active().single().tag, 20)
            withTimeout(5_000) { while (active().isNotEmpty()) delay(50) }
            db.close(); db = Room.databaseBuilder(context, SosDatabase::class.java, filename).build(); repo = repository()
            assertTrue(repo.receive(signedOriginal, 7))
            assertEquals(1, callbackCount)
            val moved = original.copy(revision = 2, latitude = 13.0, longitude = 100.0, accuracy = 5f, capturedAt = time)
            assertTrue(repo.receive(sender.sign(moved), 6))
            withTimeout(5_000) { while (active().isEmpty()) delay(50) }
            assertEquals(0, active().single().notification.flags and Notification.FLAG_ONLY_ALERT_ONCE)
            assertTrue(active().single().notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString().contains("อัปเดต"))
            val edited = moved.copy(revision = 3, text = "Synthetic SOS updated")
            assertTrue(repo.receive(sender.sign(edited), 6))
            withTimeout(5_000) { while (active().singleOrNull()?.notification?.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString() != edited.text) delay(50) }
            assertEquals(edited.text, active().single().notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
            assertFalse(repo.receive(signedOriginal, 7))
            assertTrue(repo.receive(sender.sign(edited.copy(revision = 4, active = false)), 6))
            withTimeout(5_000) { while (active().isNotEmpty()) delay(50) }
            val invalid = sender.sign(original.copy(id = UUID.randomUUID().toString())).copy(signature = "invalid")
            try { repo.receive(invalid, 7); fail("invalid SOS accepted") } catch (_: IllegalArgumentException) { }
            val expired = original.copy(id = UUID.randomUUID().toString(), createdAt = time - DAY_MS,
                updatedAt = time - DAY_MS, expiresAt = time - 1)
            try { repo.receive(sender.sign(expired), 7); fail("expired SOS accepted") } catch (_: IllegalArgumentException) { }
            assertEquals(4, callbackCount)
            repo.initialize(); repo.saveSos("My own test SOS", null)
            assertEquals(4, callbackCount)
        } finally { notifications.clear(); db.close(); context.deleteDatabase(filename) }
    }

    @Test fun clearingOneAccountLeavesOtherAccountNotifications() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = context.getSystemService(NotificationManager::class.java)
        val a = "notification-a-${UUID.randomUUID()}"; val b = "notification-b-${UUID.randomUUID()}"
        val first = SosNotifications(context, a); val second = SosNotifications(context, b)
        val time = System.currentTimeMillis()
        val body = SosBody(id = UUID.randomUUID().toString(), originNodeId = "a".repeat(64), localUuid = UUID.randomUUID().toString(),
            authorName = "Synthetic", text = "Account isolation test", revision = 1, createdAt = time, updatedAt = time, expiresAt = time + DAY_MS, active = true)
        try {
            first.received(null, body); second.received(null, body)
            withTimeout(5_000) { while (manager.activeNotifications.count { it.tag == "sos:$a:${body.id}" || it.tag == "sos:$b:${body.id}" } < 2) delay(50) }
            first.clear()
            withTimeout(5_000) { while (manager.activeNotifications.any { it.tag == "sos:$a:${body.id}" }) delay(50) }
            assertTrue(manager.activeNotifications.any { it.tag == "sos:$b:${body.id}" })
        } finally { first.clear(); second.clear() }
    }

}

/** Run separately with POST_NOTIFICATIONS revoked before instrumentation starts. */
class SosNotificationPermissionTest {
    @Test fun blockedNotificationsStillStoreSosAndAllowDuplicateAck() = runBlocking {
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("sosPermissionDenied") == "true")
        val context = ApplicationProvider.getApplicationContext<Context>()
        check(context.packageName.endsWith(".emulator"))
        val manager = context.getSystemService(NotificationManager::class.java)
        val namespace = "notification-denied-${UUID.randomUUID()}"
        val notifications = SosNotifications(context, namespace)
        val db = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        val repo = SosRepository(db, DirectTestSigner(), onSosReceived = notifications::received)
        val sender = DirectTestSigner(); val time = System.currentTimeMillis()
        val body = SosBody(id = UUID.randomUUID().toString(), originNodeId = sender.nodeId, localUuid = UUID.randomUUID().toString(),
            authorName = "Synthetic", text = "Permission denied test", revision = 1, createdAt = time, updatedAt = time, expiresAt = time + DAY_MS, active = true)
        val packet = sender.sign(body)
        try {
            assertFalse(manager.areNotificationsEnabled())
            assertTrue(repo.receive(packet, 7))
            assertTrue(repo.receive(packet, 7))
            assertEquals(body.text, repo.dao.message(body.id)!!.signed().body.text)
            assertTrue(manager.activeNotifications.none { it.tag == "sos:$namespace:${body.id}" })
            val chatNotifications = com.sosapppro.chat.ChatNotifications(context, namespace)
            val recipient = DirectTestSigner()
            SosRepository(db, recipient).initialize()
            val chat = com.sosapppro.chat.DirectChatService(db, recipient, onMessageReceived = chatNotifications::received)
            val message = sender.signDirect(com.sosapppro.chat.DirectBody("MESSAGE", UUID.randomUUID().toString(),
                sender.nodeId, recipient.nodeId, "Sender", "Blocked notification", time))
            assertEquals("ACK", chat.receive(message, sender.nodeId)?.body?.type)
            assertEquals("ACK", chat.receive(message, sender.nodeId)?.body?.type)
            assertNotNull(chat.dao.message(message.body.id))
            assertTrue(manager.activeNotifications.none { it.tag?.startsWith("chat:$namespace:") == true })
        } finally { notifications.clear(); db.close() }
    }
}
