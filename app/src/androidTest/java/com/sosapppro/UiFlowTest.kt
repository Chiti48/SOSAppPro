package com.sosapppro

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sosapppro.data.SosRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UiFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    @Test fun profileFormWritesRoomAndSosQueuesWithoutCloudSignIn() {
        compose.activityRule.scenario.onActivity {
            it.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (android.os.Build.VERSION.SDK_INT >= 27) { it.setTurnScreenOn(true); it.setShowWhenLocked(true) }
        }
        compose.waitUntil(15_000) { compose.onAllNodesWithText("โปรไฟล์", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        val graph = (compose.activity.application as SOSApplication).graph
        runBlocking {
            graph.initialize()
            graph.repository.dao.activeSos()?.let { graph.repository.cancelSos(it.id) }
            graph.signOut()
        }
        compose.onNodeWithTag("nav-3").performClick()
        compose.onNodeWithTag("profile-edit").performScrollTo().performClick()
        val name = "UI ${java.util.UUID.randomUUID().toString().take(8)}"
        compose.onNodeWithText("ชื่อที่แสดง").performTextReplacement(name)
        val save = compose.onAllNodesWithText("บันทึกโปรไฟล์")
        if (save.fetchSemanticsNodes().isNotEmpty()) save[0].performScrollTo().performClick()
        else compose.onNodeWithText("สร้างโปรไฟล์อีกครั้ง").performScrollTo().performClick()
        compose.waitUntil(10_000) { runBlocking { graph.repository.dao.user()?.displayName == name } }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("บันทึกโปรไฟล์แล้ว").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("save-profile").assertIsNotEnabled()
        compose.onNodeWithTag("profile-name").performScrollTo().performTextReplacement("Edited $name")
        compose.onNodeWithTag("save-profile").performScrollTo().assertIsEnabled()
        compose.onNodeWithTag("open-settings").performScrollTo().performClick()
        compose.onNodeWithTag("settings-back").performClick()
        compose.onNodeWithTag("profile-name").performScrollTo().assertTextContains("Edited $name")
        compose.onNodeWithTag("save-profile").performScrollTo().assertIsEnabled()
        compose.onNodeWithTag("profile-name").performScrollTo().performTextReplacement(name)
        compose.onNodeWithTag("save-profile").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("rescuer-toggle").performScrollTo().performClick()
        compose.onNodeWithTag("save-profile").performScrollTo().assertIsEnabled()
        compose.onNodeWithTag("rescuer-toggle").performScrollTo().performClick()
        compose.onNodeWithTag("save-profile").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("profile-back").performScrollTo().performClick()
        compose.onNodeWithTag("nav-1").performClick()
        compose.onNodeWithTag("save-sos").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("sos-message").performScrollTo().performTextReplacement("UI emergency")
        compose.onNodeWithTag("nav-2").performClick()
        compose.onNodeWithTag("nav-1").performClick()
        compose.onNodeWithTag("sos-message").assertTextContains("UI emergency")
        compose.onNodeWithTag("save-sos").performScrollTo().assertIsEnabled().performClick()
        try {
            compose.waitUntil(10_000) { runBlocking { graph.repository.dao.activeSos() != null } }
        } catch (failure: Throwable) {
            compose.onRoot().printToLog("SOS_UI_FAILURE")
            throw failure
        }
        val message = runBlocking { graph.repository.dao.activeSos()!! }
        assertEquals("UI emergency", message.signed().body.text)
        assertEquals(0L, message.peerAckRevision)
        assertEquals(0L, message.cloudAckRevision)
        assertNotNull(runBlocking { graph.repository.dao.outbox("MESSAGE:${message.id}") })
        compose.onNodeWithTag("close-sos").performScrollTo().performClick()
        compose.onNodeWithText("กลับ").performClick()
        assertNotNull(runBlocking { graph.repository.dao.activeSos() })
        compose.onNodeWithTag("close-sos").performScrollTo().performClick()
        compose.onNodeWithTag("confirm-action").performClick()
        compose.waitUntil(10_000) { runBlocking { graph.repository.dao.activeSos() == null } }
        val closed = runBlocking { graph.repository.dao.message(message.id)!! }
        assertFalse(closed.active)
        assertTrue(closed.revision > message.revision)
    }
}
