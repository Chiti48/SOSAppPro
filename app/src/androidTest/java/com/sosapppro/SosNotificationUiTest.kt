package com.sosapppro

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.rule.GrantPermissionRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.lifecycle.Lifecycle
import com.sosapppro.domain.*
import com.sosapppro.relay.SosNotifications
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID

class SosNotificationUiTest {
    @get:Rule val permission = GrantPermissionRule.grant(*if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else emptyArray())
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun notificationLeavesRescueAndReopensReceivedSosAfterRecreate() {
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
        val time = System.currentTimeMillis()
        val body = SosBody(id = UUID.randomUUID().toString(), originNodeId = signer.nodeId, localUuid = UUID.randomUUID().toString(),
            authorName = "ทดสอบแจ้งเตือน", text = "คำขอทดสอบระบบแจ้งเตือน SOS", revision = 1, createdAt = time,
            updatedAt = time, expiresAt = time + DAY_MS, active = true)
        val other = SosNotifications(activity, "other-test-session")
        val tag = "sos:${session.id}:${body.id}"
        try {
            compose.onNodeWithTag("nav-0").performClick()
            compose.onNodeWithTag("open-rescue").performScrollTo().performClick()
            compose.onNodeWithTag("rescue-screen").assertIsDisplayed()
            runBlocking { session.repository.receive(signer.sign(body), 7) }
            compose.waitUntil(5_000) { manager.activeNotifications.any { it.tag == tag } }
            manager.activeNotifications.single { it.tag == tag }.notification.contentIntent.send()
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("received-sos-${body.id}").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("nav-0").assertIsSelected()
            compose.onNode(hasText(body.text) and hasAnyAncestor(hasTestTag("received-sos-${body.id}")),
                useUnmergedTree = true).assertIsDisplayed()
            compose.onNodeWithTag("rescue-screen").assertDoesNotExist()
            File(activity.getExternalFilesDir(null), "sos-notification-open.png").outputStream().use {
                compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            // ActivityScenario matches the original launch intent; onNewIntent changes it.
            InstrumentationRegistry.getInstrumentation().runOnMainSync { activity.intent = launchIntent }
            compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
            compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            compose.activityRule.scenario.recreate()
            activity = compose.activity
            compose.waitUntil(15_000) { compose.onAllNodesWithTag("received-sos-${body.id}").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("nav-0").assertIsSelected()
            compose.onNodeWithTag("nav-3").performClick()
            other.received(null, body)
            compose.waitUntil(5_000) { manager.activeNotifications.any { it.tag == "sos:other-test-session:${body.id}" } }
            manager.activeNotifications.single { it.tag == "sos:other-test-session:${body.id}" }.notification.contentIntent.send()
            compose.waitForIdle()
            compose.onNodeWithTag("nav-3").assertIsSelected()
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync { activity.intent = launchIntent }
            runBlocking { session.repository.receive(signer.sign(body.copy(revision = 2, active = false)), 7) }
            other.clear()
        }
    }
}
