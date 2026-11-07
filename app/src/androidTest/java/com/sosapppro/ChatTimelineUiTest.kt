package com.sosapppro

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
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
import java.time.LocalDateTime
import java.time.ZoneId

class ChatTimelineUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun timeGroupsAndEveryOutgoingStateAreVisible() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val service = ChatService(context, database, CloudBackend(context, "timeline-preview"), scope, false)
        val start = LocalDateTime.of(2026, 11, 5, 23, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val times = listOf(start, start + 60_000, start + 31 * 60_000, start + 61 * 60_000)
        try {
            compose.activityRule.scenario.onActivity { it.setTurnScreenOn(true); it.setShowWhenLocked(true) }
            compose.setContent { SosTheme { Surface { Column(Modifier.fillMaxSize()) {
                val states = listOf("SYNCED", "SYNCED", "PENDING", "FAILED")
                val texts = listOf("ได้รับข้อความแล้วครับ", "กำลังเดินทางไปครับ", "ส่งข้อความต่อได้เลย", "ข้อความนี้ลองส่งใหม่ได้")
                times.forEachIndexed { index, time ->
                    ChatTimeSeparator(times.getOrNull(index - 1), time)
                    ChatMessageBubble(ChatMessageEntity("me", "$index", "room", "me", "ฉัน", texts[index], time,
                        state = states[index], readAt = if (index == 0) time else 0), true, service, true, sending = index == 2) {}
                }
            } } } }
            compose.onNodeWithTag("chat-time-${times[0]}").assertIsDisplayed()
            compose.onNodeWithTag("chat-time-${times[1]}").assertDoesNotExist()
            compose.onNodeWithTag("chat-time-${times[2]}").assertIsDisplayed()
            compose.onNodeWithTag("chat-time-${times[3]}").assertIsDisplayed()
            compose.onNodeWithText("อ่านแล้ว").assertDoesNotExist()
            compose.onNodeWithContentDescription("อ่านแล้ว").assertIsDisplayed()
            for (label in listOf("ส่งแล้ว", "กำลังส่ง…", "ส่งไม่สำเร็จ")) compose.onNodeWithText(label).assertIsDisplayed()
            val folder = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let(::File)
                ?: File(context.getExternalFilesDir(null), "chat-review")
            folder.mkdirs()
            File(folder, "chat-receipts-timeline.png").outputStream().use {
                compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        } finally { scope.cancel(); database.close() }
    }
}
