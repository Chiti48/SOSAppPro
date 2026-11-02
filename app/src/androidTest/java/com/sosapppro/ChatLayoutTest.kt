package com.sosapppro

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.sosapppro.chat.*
import com.sosapppro.cloud.CloudBackend
import com.sosapppro.data.SosDatabase
import com.sosapppro.ui.SosTheme
import kotlinx.coroutines.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID

class ChatLayoutTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun searchUnreadFilterAndComposerAreUsable() {
        compose.activityRule.scenario.onActivity {
            it.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            it.setTurnScreenOn(true)
            it.setShowWhenLocked(true)
            it.window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val service = ChatService(context, database, CloudBackend(context, "chat-preview-${UUID.randomUUID()}"), scope, false)
        val now = System.currentTimeMillis() - 180_000
        val preview = File(context.cacheDir, "chat-layout-preview.png")
        Bitmap.createBitmap(480, 240, Bitmap.Config.ARGB_8888).apply {
            val canvas = android.graphics.Canvas(this)
            canvas.drawColor(android.graphics.Color.rgb(229, 244, 239))
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            paint.color = android.graphics.Color.rgb(8, 127, 121)
            canvas.drawRoundRect(80f, 65f, 400f, 175f, 20f, 20f, paint)
            paint.color = android.graphics.Color.WHITE; paint.textSize = 32f
            canvas.drawText("SOS · MEETING POINT", 86f, 130f, paint)
            preview.outputStream().use { compress(Bitmap.CompressFormat.PNG, 100, it) }
            recycle()
        }
        runBlocking {
            database.chatDao().saveRoom(ChatRoomEntity("preview", "room", "ทีมช่วยเหลือใกล้บ้าน", "preview", 2, 100))
            database.chatDao().saveRoom(ChatRoomEntity("preview", "other", "เพื่อนบ้าน", "preview", 2, 99))
            database.chatDao().insert(ChatMessageEntity("preview", "1", "room", "peer", "ทีมอาสา", "ต้องการน้ำดื่มกี่คนครับ", now, state = "SYNCED", seen = false))
            database.chatDao().insert(ChatMessageEntity("preview", "2", "room", "preview", "คุณ", "มี 3 คน อยู่ที่บ้านครับ", now + 30_000, state = "SYNCED"))
            database.chatDao().insert(ChatMessageEntity("preview", "3", "room", "peer", "ทีมอาสา", "รับทราบครับ กำลังประสานงาน", now + 60_000, state = "SYNCED", seen = false))
            database.chatDao().insert(ChatMessageEntity("preview", "image", "room", "peer", "ทีมอาสา", "จุดนัดรับสิ่งของครับ", now + 90_000,
                fileName = "จุดนัดรับ.png", mime = "image/png", bytes = preview.length(), localPath = preview.path, state = "SYNCED", seen = false))
        }
        try {
            compose.setContent { SosTheme { Surface(color = com.sosapppro.ui.Canvas) { Box(Modifier.fillMaxSize().imePadding()) { ChatScreen(service, "preview") } } } }
            compose.onNodeWithText("ยังไม่อ่าน").performClick()
            compose.onNodeWithText("เพื่อนบ้าน").assertDoesNotExist()
            screenshot("chat-rooms")
            compose.onNodeWithText("ทีมช่วยเหลือใกล้บ้าน").performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("chat-image-image").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("chat-image-image").assertIsDisplayed()
            screenshot("chat-attachments")
            // Cached Cloud-room photos also open locally, without an Android app chooser.
            compose.onNodeWithTag("chat-image-image").performClick()
            compose.onNodeWithTag("image-viewer").assertIsDisplayed()
            compose.waitUntil(5_000) { compose.onAllNodesWithTag("image-viewer-content").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription("ขยายรูปภาพ").performClick()
            compose.onNodeWithText("150%").assertIsDisplayed()
            screenshot("cloud-image-in-app")
            compose.onNodeWithTag("image-viewer-close").performClick()
            compose.onNodeWithTag("image-viewer").assertDoesNotExist()
            compose.onNodeWithTag("chat-send").assertDoesNotExist()
            compose.onNodeWithTag("composer-microphone").assertIsDisplayed()
            compose.onNodeWithTag("chat-toggle-search").performClick()
            compose.onNodeWithTag("chat-search").performTextReplacement("ประสานงาน")
            compose.onNodeWithText("รับทราบครับ กำลังประสานงาน").assertExists()
            compose.onNodeWithText("มี 3 คน อยู่ที่บ้านครับ").assertDoesNotExist()
            compose.onNodeWithTag("chat-search").performTextClearance()
            compose.onNodeWithTag("chat-toggle-search").performClick()
            compose.onNodeWithTag("chat-input").performTextReplacement("ขอบคุณครับ")
            compose.onNodeWithTag("chat-send").assertIsEnabled().assertIsDisplayed()
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("chat-image-image").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("chat-image-image").assertIsDisplayed()
            screenshot("chat-conversation")
        } finally { scope.cancel(); database.close(); preview.delete() }
    }
    private fun screenshot(name: String) {
        compose.mainClock.advanceTimeBy(500); compose.waitForIdle()
        val folder = File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null), "chat-review").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use {
            InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
