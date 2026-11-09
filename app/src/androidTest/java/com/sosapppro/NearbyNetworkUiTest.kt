package com.sosapppro

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.sosapppro.relay.*
import com.sosapppro.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

class NearbyNetworkUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun sheetSearchShrinksShowsVerifiedSuccessAndExpandsAgain() {
        val phase = mutableStateOf(ConnectionSearch.IDLE)
        var scans = 0
        compose.activityRule.scenario.onActivity { it.setTurnScreenOn(true); it.setShowWhenLocked(true) }
        compose.setContent { SosTheme {
            NearbyNetworkCard("local", "เครื่องนี้", emptyList(), emptyMap(), emptyList(), emptyMap(),
                false, "", 0L, phase.value) { scans++; phase.value = ConnectionSearch.STARTING }
        } }
        compose.onNodeWithTag("network-scan").assertTextEquals("ค้นหาการเชื่อมต่อ")
        compose.onNodeWithText("เครือข่ายของคุณ", useUnmergedTree = true).performTouchInput { click() }
        val button = compose.onNodeWithTag("network-sheet-scan")
        button.performScrollTo().assertTextEquals("ค้นหาการเชื่อมต่อ").performClick()
        button.assertIsNotEnabled().assertWidthIsEqualTo(52.dp)
        button.assertContentDescriptionEquals("กำลังเตรียมค้นหาการเชื่อมต่อ")
        compose.runOnIdle { phase.value = ConnectionSearch.SEARCHING }
        button.assertContentDescriptionEquals("กำลังค้นหาการเชื่อมต่อ")
        assertEquals(1, scans)
        compose.runOnIdle { phase.value = ConnectionSearch.CONNECTED }
        button.assertContentDescriptionEquals("เชื่อมต่อเครื่องใหม่แล้ว").assertWidthIsEqualTo(52.dp)
        compose.runOnIdle { phase.value = ConnectionSearch.IDLE }
        button.assertIsEnabled().assertTextEquals("ค้นหาการเชื่อมต่อ").assertWidthIsAtLeast(120.dp)
    }
    @Test fun distinguishesDirectRelayUnverifiedAndStaleBatteryAndOffersScan() {
        val a = DirectTestSigner(); val b = DirectTestSigner(); val c = DirectTestSigner()
        val time = System.currentTimeMillis()
        val now = mutableStateOf(time)
        val at = NearbyTelemetry(a, { BatterySnapshot(88, false) }, { time })
        val bt = NearbyTelemetry(b, { BatterySnapshot(64, true) }, { time })
        val ct = NearbyTelemetry(c, { BatterySnapshot(19, false) }, { time })
        at.refresh("เครื่อง A", listOf(b.nodeId)); bt.refresh("เครื่อง B", listOf(a.nodeId, c.nodeId)); ct.refresh("เครื่อง C", listOf(b.nodeId))
        bt.receive(ct.outgoing(b.nodeId).single(), c.nodeId)
        bt.outgoing(a.nodeId).forEach { at.receive(it, b.nodeId) }
        val reports = at.reports.value
        var scans = 0
        compose.activityRule.scenario.onActivity { it.setTurnScreenOn(true); it.setShowWhenLocked(true) }
        compose.setContent { SosTheme { Column {
            NearbyNetworkCard(a.nodeId, "เครื่อง A", listOf(Peer("B", "เครื่อง B", true), Peer("D", "กำลังตรวจ", true)),
                mapOf("B" to b.nodeId), emptyList(), reports, true, "กำลังค้นหาเครื่องเพิ่ม", now.value, ConnectionSearch.IDLE, scan = { scans++ })
        } } }
        compose.onNodeWithText("เครือข่ายของคุณ", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("network-scan").performTouchInput { click() }
        assertEquals(1, scans)
        compose.onNodeWithTag("network-local").assertDoesNotExist()
        compose.onNodeWithTag("network-summary").performTouchInput {
            click(androidx.compose.ui.geometry.Offset(10.dp.toPx(), height - 14.dp.toPx()))
        }
        compose.onNodeWithText("แบตเตอรี่ 64% • กำลังชาร์จ").assertDoesNotExist()
        compose.onNodeWithTag("network-peer-B").performScrollTo().performClick()
        compose.onNodeWithText("แบตเตอรี่ 64% • กำลังชาร์จ").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("กำลังยืนยัน").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("network-known-tab").performScrollTo().performClick()
        compose.onNodeWithTag("network-indirect-${c.nodeId}").performScrollTo().performClick()
        compose.onNodeWithText("ได้รับข้อมูลล่าสุดผ่าน เครื่อง B · ${b.nodeId.take(8)}").assertIsDisplayed()
        compose.onNodeWithText("แบตเตอรี่ 19%").assertIsDisplayed()
        val output = androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
        if (output != null) File(output, "network-fresh.png").outputStream().use {
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
                .compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.runOnIdle { now.value = time + DEVICE_STATUS_LIFETIME }
        compose.onNodeWithText("แบตล่าสุด 19%").performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText("ข้อมูลเก่า • 1 นาทีที่แล้ว").assertCountEquals(1)
        if (output != null) File(output, "network-details.png").outputStream().use {
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
                .compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
