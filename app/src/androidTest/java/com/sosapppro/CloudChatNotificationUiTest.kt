package com.sosapppro

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.room.Room
import androidx.test.rule.GrantPermissionRule
import androidx.test.platform.app.InstrumentationRegistry
import com.sosapppro.chat.*
import com.sosapppro.cloud.CloudBackend
import com.sosapppro.data.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class CloudChatNotificationUiTest {
    @get:Rule val permission = GrantPermissionRule.grant(*if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else emptyArray())
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun backgroundCloudMessageStaysUnreadAndNotificationOpensCorrectRoom() {
        assumeTrue(BuildConfig.CLOUD_MODE == "EMULATOR")
        compose.activityRule.scenario.onActivity {
            it.setTurnScreenOn(true); it.setShowWhenLocked(true)
            it.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("nav-0").fetchSemanticsNodes().isNotEmpty() }
        var activity = compose.activity
        val launchIntent = Intent(activity.intent)
        val app = activity.application as SOSApplication
        val graph = app.graph
        val suffix = UUID.randomUUID().toString()
        val senderCloud = CloudBackend(app, "notify-ui-$suffix")
        val senderDb = Room.inMemoryDatabaseBuilder(app, SosDatabase::class.java).build()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val sender = ChatService(app, senderDb, senderCloud, scope, false)
        val manager = app.getSystemService(NotificationManager::class.java)
        try {
            val room = runBlocking {
                graph.signIn { graph.cloud.emailSignIn("receiver-$suffix@test.invalid", "test-only-123", true) }
                val senderUid = senderCloud.emailSignIn("sender-$suffix@test.invalid", "test-only-123", true)
                SosRepository(senderDb, DirectTestSigner()).apply { initialize(); bindCloud(senderUid); saveProfile("ผู้ส่งออนไลน์", false) }
                graph.chat.createRoom("ห้องแจ้งเตือนออนไลน์").also { sender.joinRoom(it) }
            }
            compose.activityRule.scenario.recreate()
            activity = compose.activity
            compose.waitUntil(15_000) { compose.onAllNodesWithTag("nav-0").fetchSemanticsNodes().isNotEmpty() }
            val session = graph.session
            val uid = graph.cloud.auth!!.currentUser!!.uid
            val tag = "chat:${session.id}:cloud:$room"
            fun send(text: String) = runBlocking { sender.send(room, text, null).also { assertTrue(sender.flush()) } }
            fun openNotification() {
                compose.waitUntil(15_000) { manager.activeNotifications.any { it.tag == tag } }
                manager.activeNotifications.single { it.tag == tag }.notification.contentIntent.send()
                compose.waitUntil(15_000) { compose.onAllNodesWithTag("chat-messages").fetchSemanticsNodes().isNotEmpty() }
            }
            compose.onNodeWithTag("nav-3").performClick()
            send("เปิดห้องจากการแจ้งเตือน")
            openNotification()
            compose.onNodeWithText("ห้องแจ้งเตือนออนไลน์").assertIsDisplayed()
            compose.onNodeWithText("เปิดห้องจากการแจ้งเตือน").assertIsDisplayed()
            InstrumentationRegistry.getInstrumentation().runOnMainSync { activity.intent = launchIntent }
            compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
            val second = send("ข้อความขณะพักแอป")
            runBlocking {
                withTimeout(15_000) { while (session.chat.dao.message(uid, second) == null) delay(50) }
                assertFalse(session.chat.dao.message(uid, second)!!.seen)
                withTimeout(5_000) { while (manager.activeNotifications.none { it.tag == tag }) delay(50) }
            }
            compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            manager.activeNotifications.single { it.tag == tag }.notification.contentIntent.send()
            compose.waitUntil(15_000) { compose.onAllNodesWithText("ข้อความขณะพักแอป").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("ข้อความขณะพักแอป").assertIsDisplayed()
            runBlocking { withTimeout(5_000) { while (session.chat.dao.message(uid, second)?.seen != true) delay(50) } }
        } finally {
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            InstrumentationRegistry.getInstrumentation().runOnMainSync { activity.intent = launchIntent }
            runBlocking { graph.signOut() }
            scope.cancel(); senderDb.close(); senderCloud.signOut()
        }
    }
}
