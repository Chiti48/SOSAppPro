package com.sosapppro

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sosapppro.data.MessageEntity
import com.sosapppro.domain.*
import com.sosapppro.relay.Peer
import com.sosapppro.ui.*
import kotlinx.serialization.encodeToString
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class SosStatusUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val noActions = SosActions({}, {}, {}, {}, {}, { _, _ -> }, {}, {}, { _, _, _ -> }, {}, {})
    private val connected = mutableStateOf<Set<String>>(emptySet())
    private val running = mutableStateOf(true)

    private fun request(name: String, expiresAt: Long): MessageEntity {
        val signer = DirectTestSigner()
        val body = SosBody(id = UUID.randomUUID().toString(), originNodeId = signer.nodeId,
            localUuid = UUID.randomUUID().toString(), authorName = name, text = "ต้องการความช่วยเหลือ",
            revision = 1, createdAt = expiresAt - DAY_MS, updatedAt = expiresAt - DAY_MS,
            expiresAt = expiresAt, active = true)
        return MessageEntity(body.id, body.originNodeId, body.revision, wireJson.encodeToString(signer.sign(body)),
            false, true, false, body.createdAt, body.updatedAt, expiresAt, 7)
    }

    private fun render(messages: List<MessageEntity>) {
        compose.setContent {
            SosTheme {
                SosAppScreen(null, messages, emptyList(), connected.value.map { Peer(it, it, true) },
                    running.value, false, false, null, false, SnackbarHostState(), noActions,
                    connectedNodeIds = connected.value)
            }
        }
    }

    private fun status(message: MessageEntity, text: String) = compose.onNode(
        hasText(when (text) {
            "กำลังขอความช่วยเหลือ" -> "ขอความช่วยเหลือ"
            "รอยืนยันสถานะล่าสุด" -> "รอยืนยัน"
            "ข้อมูล SOS หมดอายุ • รออัปเดตจากผู้ส่ง" -> "ข้อมูลหมดอายุ"
            else -> text
        }) and hasAnyAncestor(hasTestTag("received-sos-${message.id}")), useUnmergedTree = true)

    @Test fun multipleSendersDisconnectIndependentlyAndExpiredRequestsLeaveActiveFilter() {
        val now = System.currentTimeMillis()
        val first = request("Milk", now + DAY_MS)
        val second = request("กล้า", now + DAY_MS)
        val expired = request("ข้อมูลเก่า", now)
        connected.value = setOf(first.originNodeId, second.originNodeId, expired.originNodeId)
        render(listOf(first, second, expired))
        status(first, "กำลังขอความช่วยเหลือ").performScrollTo().assertIsDisplayed()
        status(second, "กำลังขอความช่วยเหลือ").performScrollTo().assertIsDisplayed()
        status(expired, "ข้อมูล SOS หมดอายุ • รออัปเดตจากผู้ส่ง").performScrollTo().assertIsDisplayed()

        compose.runOnIdle { connected.value = setOf(second.originNodeId) }
        status(first, "รอยืนยันสถานะล่าสุด").performScrollTo().assertIsDisplayed()
        status(second, "กำลังขอความช่วยเหลือ").performScrollTo().assertIsDisplayed()
        // Stopping Nearby must also clear the live claim while a node snapshot is still present.
        compose.runOnIdle { running.value = false }
        status(second, "รอยืนยันสถานะล่าสุด").performScrollTo().assertIsDisplayed()
        compose.runOnIdle { connected.value = emptySet() }
        compose.onAllNodesWithText("ขอความช่วยเหลือ").assertCountEquals(0)

        compose.onNodeWithTag("received-active-filter").performScrollTo().performClick()
        compose.onNodeWithTag("received-sos-${expired.id}").assertDoesNotExist()
        status(first, "รอยืนยันสถานะล่าสุด").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("received-all-filter").performScrollTo().performClick()
        status(expired, "ข้อมูล SOS หมดอายุ • รออัปเดตจากผู้ส่ง").performScrollTo().assertIsDisplayed()

        compose.runOnIdle { running.value = true; connected.value = setOf(first.originNodeId) }
        status(first, "กำลังขอความช่วยเหลือ").performScrollTo().assertIsDisplayed()
        status(second, "รอยืนยันสถานะล่าสุด").performScrollTo().assertIsDisplayed()
    }

    @Test fun requestExpiresWhileScreenRemainsOpenWithoutDatabaseChanges() {
        val message = request("หมดอายุระหว่างเปิดหน้า", System.currentTimeMillis() + 15_000)
        connected.value = setOf(message.originNodeId)
        render(listOf(message))
        status(message, "กำลังขอความช่วยเหลือ").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("received-active-filter").performScrollTo().performClick()
        compose.waitUntil(25_000) {
            compose.onAllNodesWithTag("received-sos-${message.id}").fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithTag("received-all-filter").performScrollTo().performClick()
        status(message, "ข้อมูล SOS หมดอายุ • รออัปเดตจากผู้ส่ง").performScrollTo().assertIsDisplayed()
    }

    @Test fun searchAndExclusiveFiltersUpdateCountAndDistinguishNoMatches() {
        val now = System.currentTimeMillis()
        val fresh = request("อาสา Milk", now + DAY_MS)
        val expired = request("ผู้ส่งเก่า", now - 1)
        render(listOf(fresh, expired))
        compose.onNodeWithTag("received-all-filter").performScrollTo().assertIsSelected()
        compose.onNodeWithTag("received-count").assertTextEquals("2 รายการ")
        compose.onNodeWithTag("received-active-filter").performClick().assertIsSelected().performClick().assertIsSelected()
        compose.onNodeWithTag("received-all-filter").assertIsNotSelected()
        compose.onNodeWithTag("received-count").assertTextEquals("1 รายการ")
        compose.onNodeWithTag("received-sos-${expired.id}").assertDoesNotExist()
        compose.onNodeWithTag("received-all-filter").performClick().assertIsSelected()
        compose.onNodeWithTag("received-search").performScrollTo().performTextReplacement("ผู้ส่งเก่า")
        compose.onNodeWithTag("received-count").assertTextEquals("1 รายการ")
        compose.onNodeWithTag("received-sos-${fresh.id}").assertDoesNotExist()
        compose.onNodeWithTag("received-search").performTextReplacement("ไม่ตรงกับคำขอใด")
        compose.onNodeWithText("ไม่พบคำขอที่ตรงกับคำค้นหา").assertExists()
        compose.onNodeWithText("ยังไม่มีคำขอ SOS ใกล้ตัว").assertDoesNotExist()
        compose.onNodeWithTag("received-count").assertTextEquals("0 รายการ")
        compose.onNodeWithTag("received-clear-search").performClick()
        compose.onNodeWithTag("received-count").assertTextEquals("2 รายการ")
        compose.onNodeWithTag("received-empty").assertDoesNotExist()
    }
}
