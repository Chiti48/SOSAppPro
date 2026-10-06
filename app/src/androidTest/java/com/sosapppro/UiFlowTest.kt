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
        compose.waitUntil(15_000) { compose.onAllNodesWithText("โปรไฟล์", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        val graph = (compose.activity.application as SOSApplication).graph
        graph.cloud.signOut()
        compose.onNodeWithText("โปรไฟล์").performClick()
        compose.onNodeWithText("ชื่อที่แสดง").performTextReplacement("UI Offline User")
        val save = compose.onAllNodesWithText("บันทึกโปรไฟล์")
        if (save.fetchSemanticsNodes().isNotEmpty()) save[0].performScrollTo().performClick()
        else compose.onNodeWithText("สร้างโปรไฟล์อีกครั้ง").performScrollTo().performClick()
        compose.waitUntil(10_000) { runBlocking { graph.repository.dao.user()?.displayName == "UI Offline User" } }
        compose.onNodeWithText("SOS", substring = false).performClick()
        compose.onNodeWithText("ต้องการความช่วยเหลือเรื่องใด").performTextReplacement("UI emergency")
        compose.onNode(isToggleable()).performClick()
        compose.waitUntil(10_000) { runBlocking { graph.repository.dao.activeSos() != null } }
        val message = runBlocking { graph.repository.dao.activeSos()!! }
        assertEquals("UI emergency", message.signed().body.text)
        assertEquals(0L, message.peerAckRevision)
        assertEquals(0L, message.cloudAckRevision)
        assertNotNull(runBlocking { graph.repository.dao.outbox("MESSAGE:${message.id}") })
    }
}
