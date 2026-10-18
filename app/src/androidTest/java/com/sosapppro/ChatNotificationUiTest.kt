package com.sosapppro

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.rule.GrantPermissionRule
import androidx.test.platform.app.InstrumentationRegistry
import com.sosapppro.chat.*
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class ChatNotificationUiTest {
    @get:Rule val permission = GrantPermissionRule.grant(*if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else emptyArray())
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun tapOpensNearbyConversationFromAnotherScreenAndRejectsAnotherAccount() {
        compose.activityRule.scenario.onActivity {
            it.setTurnScreenOn(true); it.setShowWhenLocked(true)
            it.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("nav-0").fetchSemanticsNodes().isNotEmpty() }
        var activity = compose.activity
        val launchIntent = Intent(activity.intent)
        val session = (activity.application as SOSApplication).graph.session
        val manager = activity.getSystemService(NotificationManager::class.java)
        val signer = DirectTestSigner()
        val packet = signer.signDirect(DirectBody("MESSAGE", UUID.randomUUID().toString(), signer.nodeId,
            session.directChat.nodeId, "ทดสอบแชตแจ้งเตือน", "ข้อความทดสอบจากแจ้งเตือน", System.currentTimeMillis()))
        val notifications = ChatNotifications(activity, session.id)
        val other = ChatNotifications(activity, "other-chat-account")
        try {
            compose.onNodeWithTag("nav-0").performClick()
            compose.onNodeWithTag("open-rescue").performScrollTo().performClick()
            runBlocking { session.directChat.receive(packet, signer.nodeId) }
            val tag = "chat:${session.id}:nearby:${signer.nodeId}"
            compose.waitUntil(5_000) { manager.activeNotifications.any { it.tag == tag } }
            manager.activeNotifications.single { it.tag == tag }.notification.contentIntent.send()
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("direct-input").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(packet.body.text).assertIsDisplayed()
            // ActivityScenario tracks the original launch intent, which onNewIntent replaces.
            InstrumentationRegistry.getInstrumentation().runOnMainSync { activity.intent = launchIntent }
            compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
            compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
            compose.activityRule.scenario.recreate()
            activity = compose.activity
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("direct-input").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(packet.body.text).assertIsDisplayed()
            compose.onNodeWithText("‹ กลับ").performClick()
            compose.onNodeWithTag("nav-3").performClick()
            val message = runBlocking { session.directChat.dao.message(packet.body.id)!! }
            other.received(message)
            compose.waitUntil(5_000) { manager.activeNotifications.any { it.tag == "chat:other-chat-account:nearby:${signer.nodeId}" } }
            manager.activeNotifications.single { it.tag == "chat:other-chat-account:nearby:${signer.nodeId}" }.notification.contentIntent.send()
            compose.waitForIdle()
            compose.onNodeWithTag("nav-3").assertIsSelected()
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync { activity.intent = launchIntent }
            notifications.clear(); other.clear()
        }
    }
}
