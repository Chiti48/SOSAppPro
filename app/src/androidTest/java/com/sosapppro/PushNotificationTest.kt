package com.sosapppro

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.rule.GrantPermissionRule
import com.sosapppro.chat.ChatMessageEntity
import com.sosapppro.chat.ChatNotifications
import com.sosapppro.domain.*
import com.sosapppro.push.applyPush
import kotlinx.coroutines.*
import kotlinx.serialization.encodeToString
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class PushNotificationTest {
    @get:Rule val permission = GrantPermissionRule.grant(*if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else emptyArray())

    @Test fun pushDeduplicatesListenerAndRejectsOtherAccountsAndExpiredMessages() = runBlocking {
        assumeTrue(BuildConfig.CLOUD_MODE == "EMULATOR")
        val app = ApplicationProvider.getApplicationContext<SOSApplication>()
        val graph = app.graph
        val suffix = UUID.randomUUID().toString()
        graph.signIn { graph.cloud.emailSignIn("push-$suffix@test.invalid", "test-only-123", true) }
        val session = graph.session
        val uid = requireNotNull(session.ownerUid)
        val manager = app.getSystemService(NotificationManager::class.java)
        val room = UUID.randomUUID().toString()
        val id = UUID.randomUUID().toString()
        val tag = "chat:${session.id}:cloud:$room"
        val at = System.currentTimeMillis()
        val data = mapOf("kind" to "chat", "accountUid" to uid, "roomId" to room, "messageId" to id,
            "senderUid" to "sender", "senderName" to "ผู้ส่ง", "text" to "ทดสอบ Push", "serverAt" to at.toString())
        suspend fun until(predicate: () -> Boolean) = withTimeout(5000) { while (!predicate()) delay(30) }
        try {
            applyPush(app, data + ("accountUid" to "someone-else"))
            applyPush(app, data + ("serverAt" to "1"))
            assertTrue(manager.activeNotifications.none { it.tag == tag })
            applyPush(app, data)
            until { manager.activeNotifications.any { it.tag == tag } }
            assertEquals("ทดสอบ Push", manager.activeNotifications.single { it.tag == tag }.notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
            manager.cancel(tag, 21)
            until { manager.activeNotifications.none { it.tag == tag } }
            // Recreate notifier to prove persistent dedup, then simulate the Firestore callback.
            applyPush(app, data)
            ChatNotifications(app, session.id).received(ChatMessageEntity(uid, id, room, "sender", "ผู้ส่ง", "ทดสอบ Push", at))
            delay(150)
            assertTrue(manager.activeNotifications.none { it.tag == tag })
            graph.signOut()
            applyPush(app, data + ("messageId" to UUID.randomUUID().toString()))
            assertTrue(manager.activeNotifications.none { it.tag == tag })
        } finally { graph.signOut() }
    }

    @Test fun signedSosPushUpdatesOnlyKnownIncidentAndUsesRevisionDedup() = runBlocking {
        assumeTrue(BuildConfig.CLOUD_MODE == "EMULATOR")
        val app = ApplicationProvider.getApplicationContext<SOSApplication>()
        val graph = app.graph
        val suffix = UUID.randomUUID().toString()
        graph.signIn { graph.cloud.emailSignIn("sos-push-$suffix@test.invalid", "test-only-123", true) }
        val session = graph.session
        val uid = requireNotNull(session.ownerUid)
        val signer = DirectTestSigner()
        val now = System.currentTimeMillis()
        val first = SosBody(id = UUID.randomUUID().toString(), originNodeId = signer.nodeId,
            localUuid = UUID.randomUUID().toString(), authorName = "ผู้ขอความช่วยเหลือ", text = "ก่อนอัปเดต",
            revision = 1, createdAt = now, updatedAt = now, expiresAt = now + DAY_MS, active = true)
        val next = signer.sign(first.copy(revision = 2, text = "อัปเดตผ่าน Push"))
        val data = mapOf("kind" to "sos", "accountUid" to uid, "payload" to wireJson.encodeToString(next))
        try {
            applyPush(app, data)
            assertNull(session.repository.dao.message(first.id))
            session.repository.receive(signer.sign(first), 4)
            applyPush(app, data)
            assertEquals(2L, session.repository.dao.message(first.id)!!.revision)
            assertEquals("อัปเดตผ่าน Push", session.repository.dao.message(first.id)!!.signed().body.text)
            applyPush(app, data)
            assertEquals(2L, session.repository.dao.message(first.id)!!.revision)
            val forged = next.copy(body = next.body.copy(revision = 3, text = "ปลอม"))
            assertTrue(runCatching { applyPush(app, data + ("payload" to wireJson.encodeToString(forged))) }.isFailure)
            assertEquals(2L, session.repository.dao.message(first.id)!!.revision)
        } finally { graph.signOut() }
    }
}
