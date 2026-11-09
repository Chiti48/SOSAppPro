package com.sosapppro

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.sosapppro.relay.*
import com.sosapppro.ui.*
import kotlinx.serialization.encodeToString
import com.sosapppro.domain.wireJson
import org.junit.Rule
import org.junit.Test
import java.io.File

class HopTraceUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun showsConfirmedRouteAndOpensMessageDetails() {
        val a = DirectTestSigner(); val b = DirectTestSigner(); val c = DirectTestSigner()
        val now = System.currentTimeMillis()
        val root = TraceRoot("TEXT", "demo-message", "a".repeat(64), a.nodeId, c.nodeId, now + 60_000)
        val trace = HopTrace(root, a.encodedPublicKey, a.signBytes(root.bytes())).append(b, false).append(c, true)
        val rows = listOf(TraceEntity(trace.id(), trace.rootId(), root.messageId, wireJson.encodeToString(trace), root.expiresAt, now))
        compose.activityRule.scenario.onActivity { it.setTurnScreenOn(true); it.setShowWhenLocked(true) }
        compose.setContent { SosTheme {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                HopTraceList(rows, now, a.nodeId) { if (it == b.nodeId) "เครื่อง B" else "เครื่อง C" }
                ChatHopBadge(rows, now, a.nodeId, c.nodeId, "เครื่อง C", true)
            }
        } }
        compose.onNodeWithText("Hopping").assertIsDisplayed()
        compose.onNodeWithText("ผ่าน เครื่อง B").assertDoesNotExist()
        compose.onNodeWithTag("hop-trace-toggle").performClick()
        compose.onNodeWithText("ผ่าน เครื่อง B").assertIsDisplayed()
        compose.onNodeWithText("2 hops").assertIsDisplayed()
        compose.onNodeWithText("ถึงปลายทางแล้ว").assertIsDisplayed()
        compose.onNodeWithText("เครื่อง C").assertIsDisplayed()
        compose.onNodeWithText("ข้อความ #demo-mes").assertDoesNotExist()
        compose.onNodeWithText("ประวัติการรับข้อมูล ไม่ใช่สถานะเชื่อมต่อปัจจุบัน").assertDoesNotExist()
        compose.waitForIdle()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "hop-trace-preview.png").outputStream().use {
            InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithTag("hop-trace-toggle").performClick()
        compose.onNodeWithText("ผ่าน เครื่อง B").assertDoesNotExist()
        compose.onNodeWithTag("chat-hop-badge").assertTextEquals("ผ่าน 2 hops • ถึงปลายทางแล้ว").performClick()
        compose.onNodeWithText("เส้นทางข้อความ").assertIsDisplayed()
        compose.onNodeWithText("ปิด").performClick()
        compose.waitForIdle()

    }
}
