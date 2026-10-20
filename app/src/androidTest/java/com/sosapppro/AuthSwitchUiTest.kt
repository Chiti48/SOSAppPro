package com.sosapppro

import android.os.Build
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID

class AuthSwitchUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    @Test fun profileSwitchButtonOpensLoginAndRestoresAccountA() {
        compose.activityRule.scenario.onActivity {
            it.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (Build.VERSION.SDK_INT >= 27) { it.setTurnScreenOn(true); it.setShowWhenLocked(true) }
        }
        compose.waitUntil(20_000) { compose.onAllNodesWithTag("nav-3").fetchSemanticsNodes().isNotEmpty() }
        val graph = (compose.activity.application as SOSApplication).graph
        runBlocking { graph.repository.dao.activeSos()?.let { graph.repository.cancelSos(it.id) } }
        fun openAccount() {
            if (compose.onAllNodesWithTag("nav-3").fetchSemanticsNodes().isNotEmpty()) compose.onNodeWithTag("nav-3").performClick()
            if (compose.onAllNodesWithTag("profile-account").fetchSemanticsNodes().isNotEmpty())
                compose.onNodeWithTag("profile-account").performScrollTo().performClick()
        }
        openAccount()
        if (graph.cloud.auth!!.currentUser != null) {
            compose.onNodeWithText("ออกจากบัญชี / เปลี่ยนบัญชี").performScrollTo().performClick()
            compose.waitUntil(15_000) { graph.cloud.auth!!.currentUser == null && compose.onAllNodesWithTag("auth-email").fetchSemanticsNodes().isNotEmpty() }
        }
        val suffix = UUID.randomUUID().toString().take(8)
        val emailA = "ui-a-$suffix@example.test"
        val emailB = "ui-b-$suffix@example.test"
        fun login(email: String, register: Boolean) {
            compose.onNodeWithTag("auth-email").performScrollTo().performTextReplacement(email)
            compose.onNodeWithTag("auth-password").performScrollTo().performTextReplacement("test-only-123")
            compose.onNodeWithText(if (register) "สร้างบัญชี" else "เข้าสู่ระบบ").performScrollTo().performClick()
            compose.waitUntil(20_000) { graph.cloud.auth!!.currentUser?.email == email && runBlocking { graph.repository.dao.user()?.cloudUid == graph.cloud.auth!!.currentUser?.uid } }
            openAccount()
            compose.onNodeWithText(email).performScrollTo().assertIsDisplayed()
        }
        fun logout() {
            compose.onNodeWithText("ออกจากบัญชี / เปลี่ยนบัญชี").performScrollTo().performClick()
            compose.waitUntil(15_000) { graph.cloud.auth!!.currentUser == null && compose.onAllNodesWithTag("auth-email").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("auth-email").performScrollTo().assertIsDisplayed()
        }
        login(emailA, true)
        val original = graph.session
        val sos = runBlocking {
            graph.repository.saveProfile("UI Account A", false)
            graph.repository.saveSos("SOS before switching", null)
        }
        compose.onNodeWithText("ออกจากบัญชี / เปลี่ยนบัญชี").performScrollTo().assertIsNotEnabled()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("กรุณาปิด SOS ที่ยังเปิดอยู่ก่อนเปลี่ยนหรือลบบัญชี").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("กรุณาปิด SOS ที่ยังเปิดอยู่ก่อนเปลี่ยนหรือลบบัญชี").assertExists()
        compose.onNodeWithTag("delete-account").performScrollTo().assertIsNotEnabled()
        runBlocking { graph.repository.cancelSos(sos) }
        compose.waitUntil(10_000) {
            !compose.onNodeWithText("ออกจากบัญชี / เปลี่ยนบัญชี").fetchSemanticsNode().config.contains(
                androidx.compose.ui.semantics.SemanticsProperties.Disabled)
        }
        compose.onNodeWithText("ออกจากบัญชี / เปลี่ยนบัญชี").assertIsEnabled()
        logout()
        login(emailB, true)
        assertNotEquals(original.id, graph.session.id)
        assertNull(runBlocking { graph.repository.dao.message(sos) })
        logout()
        login(emailA, false)
        assertEquals(original.id, graph.session.id)
        assertEquals("UI Account A", runBlocking { graph.repository.dao.user()!!.displayName })
        assertNotNull(runBlocking { graph.repository.dao.message(sos) })
        val args = InstrumentationRegistry.getArguments()
        val target = File(args.getString("additionalTestOutputDir") ?: compose.activity.getExternalFilesDir(null)!!.path, "auth-account-restored.png")
        target.parentFile!!.mkdirs()
        target.outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        logout()
    }
}
