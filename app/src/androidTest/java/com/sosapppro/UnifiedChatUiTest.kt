package com.sosapppro

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.sosapppro.chat.*
import com.sosapppro.cloud.CloudBackend
import com.sosapppro.data.*
import com.sosapppro.ui.*
import androidx.compose.material3.SnackbarHostState
import kotlinx.coroutines.*
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.*
import java.io.File
import java.util.UUID

class UnifiedChatUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun oneInboxShowsBothTransportsAndComposerOffersDraftFirstActions() {
        compose.activityRule.scenario.onActivity {
            it.setTurnScreenOn(true); it.setShowWhenLocked(true)
            it.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val root = File(context.cacheDir, "unified-ui-${UUID.randomUUID()}").apply { mkdirs() }
        val direct = DirectChatService(db, DirectTestSigner(), root)
        val cloud = ChatService(context, db, CloudBackend(context, "unified-ui-${UUID.randomUUID()}"), scope, false)
        val peer = "b".repeat(64)
        val room = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa"
        runBlocking {
            SosRepository(db, DirectTestSigner()).initialize()
            direct.dao.saveRoom(DirectRoom(peer, "เพื่อนใกล้ตัว", System.currentTimeMillis()))
            cloud.dao.saveRoom(ChatRoomEntity("preview", room, "ห้องจากรหัสเชิญ", "preview", 1, System.currentTimeMillis()))
        }
        try {
            var selected by mutableStateOf<String?>(null)
            var conversationOpen by mutableStateOf(false)
            val actions = SosActions({}, {}, {}, {}, {}, { _, _ -> }, {}, {}, { _, _, _ -> }, {}, {})
            compose.setContent { SosTheme {
                SosAppScreen(null, emptyList(), emptyList(), emptyList(), true, true, false,
                    null, false, remember { SnackbarHostState() }, actions, initialTab = 4, chatConversationOpen = conversationOpen,
                    chatContent = { ChatScreen(cloud, "preview", direct, selected, { selected = it }, true, listOf(peer), {},
                        onConversationOpenChanged = { conversationOpen = it }) })
            } }
            compose.onNodeWithTag("nav-4").assertIsDisplayed()
            compose.onNodeWithText("เพื่อนใกล้ตัว").assertIsDisplayed()
            compose.onNodeWithText("ห้องจากรหัสเชิญ").assertIsDisplayed()
            compose.onNodeWithText("แชตผ่านอินเทอร์เน็ต").assertDoesNotExist()
            screenshot("unified-inbox")
            compose.onNodeWithText("ห้องจากรหัสเชิญ").performClick()
            compose.onNodeWithTag("nav-4").assertDoesNotExist()
            compose.onNodeWithTag("tab-content").performTouchInput { swipeRight() }
            compose.onNodeWithTag("chat-input").assertIsDisplayed()
            screenshot("cloud-conversation-no-navigation")
            compose.onNodeWithTag("chat-show-invite").performClick()
            compose.onNodeWithTag("chat-invite-code").assertTextEquals(room)
            compose.onNodeWithText("ปิด").performClick()
            compose.onNodeWithContentDescription("กลับไปห้องแชต").performClick()
            compose.onNodeWithTag("nav-4").assertIsDisplayed()
            compose.onNodeWithTag("direct-room-$peer").performClick()
            compose.onNodeWithTag("nav-4").assertDoesNotExist()
            compose.onNodeWithTag("tab-content").performTouchInput { swipeRight() }
            compose.onNodeWithTag("direct-input").assertIsDisplayed()
            for (tool in listOf("camera", "microphone", "gallery", "stickers", "more"))
                compose.onNodeWithTag("composer-$tool").assertIsDisplayed().assertIsEnabled()
            compose.onNodeWithTag("composer-more").performClick()
            compose.onNodeWithText("แนบเอกสาร").assertIsDisplayed()
            compose.onNodeWithText("ส่งตำแหน่งที่ตั้ง").assertIsDisplayed()
            compose.onNodeWithText("แชร์ผู้ติดต่อ").assertIsDisplayed()
            screenshot("composer-more")
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
            compose.onNodeWithTag("composer-stickers").performClick()
            compose.onNodeWithText("👍 รับทราบ").performClick()
            assertEquals(0, runBlocking { direct.dao.count() })
            compose.onNodeWithTag("direct-input").assertTextContains("[สติกเกอร์] 👍 รับทราบ")
            screenshot("sticker-draft")
            compose.onNodeWithTag("direct-send").performClick()
            compose.waitUntil(5000) { runBlocking { direct.dao.pending(peer).size == 1 } }
            screenshot("unified-conversation")
        } finally { scope.cancel(); db.close(); root.deleteRecursively() }
    }
    private fun screenshot(name: String) {
        compose.waitForIdle()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val exported = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
        val folder = (exported?.let(::File) ?: File(context.getExternalFilesDir(null), "chat-070-review")).apply { mkdirs() }
        File(folder, "$name.png").outputStream().use {
            InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
