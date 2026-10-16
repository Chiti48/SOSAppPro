package com.sosapppro

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sosapppro.chat.*
import com.sosapppro.data.*
import com.sosapppro.ui.*
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class DirectChatUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun tappingReceivedSosOpensOfflineConversationAndQueuesWithoutLogin() {
        compose.activityRule.scenario.onActivity {
            it.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            it.setTurnScreenOn(true)
            it.setShowWhenLocked(true)
        }
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        val remote = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        try {
            val signer = DirectTestSigner(); val remoteSigner = DirectTestSigner()
            val repo = SosRepository(database, signer); val other = SosRepository(remote, remoteSigner)
            val service = DirectChatService(database, signer)
            val received = runBlocking {
                repo.initialize(); other.initialize(); other.saveProfile("Hello World", false)
                val id = other.saveSos("ช่วยด้วยยยย", null)
                repo.receive(other.dao.message(id)!!.signed(), 7)
                repo.dao.message(id)!!
            }
            val user = runBlocking { repo.dao.user() }
            var selected by mutableStateOf<String?>(null)
            var signal by mutableIntStateOf(0)
            var conversationOpen by mutableStateOf(false)
            val actions = SosActions({}, {}, {}, {}, {}, { _, _ -> }, {}, {}, { _, _, _ -> }, {}, {},
                openDirectChat = { selected = runBlocking { service.open(it) }; signal++ })
            compose.setContent {
                SosTheme {
                    SosAppScreen(user, listOf(received), emptyList(), emptyList(), true, false, false,
                        null, false, SnackbarHostState(), actions, chatOpenSignal = signal, chatConversationOpen = conversationOpen,
                        chatContent = { ChatScreen(ApplicationProvider.getApplicationContext<SOSApplication>().graph.chat, null,
                            service, selected, { selected = it }, true, emptyList(), {},
                            onConversationOpenChanged = { conversationOpen = it }) })
                }
            }
            compose.onNodeWithTag("sos-chat-${received.id}").performScrollTo().performClick()
            compose.onNodeWithTag("nav-4").assertDoesNotExist()
            compose.onNodeWithTag("direct-input").assertIsDisplayed().performTextInput("กำลังไปช่วย อยู่ตรงไหนครับ")
            compose.onNodeWithTag("direct-send").performClick()
            compose.waitUntil(5000) { runBlocking { service.dao.pending(remoteSigner.nodeId).size == 1 } }
            compose.onNodeWithContentDescription("รอส่งถึงอุปกรณ์ผู้รับ").assertExists()
            val pending = runBlocking { service.dao.pending(remoteSigner.nodeId).single() }
            // A cloud backup must never imply delivery to the recipient.
            runBlocking { service.dao.backupAck(pending.id, pending.payload) }
            compose.onNodeWithTag("direct-status-${pending.id}").performClick()
            compose.onNodeWithText("รอส่งถึงอุปกรณ์ผู้รับ").assertIsDisplayed()
            compose.onNodeWithText("สำรอง Cloud แล้ว").assertIsDisplayed()
            compose.onNodeWithText("ปิด").performClick()
            compose.waitUntil(5_000) {
                compose.onNodeWithTag("direct-input").fetchSemanticsNode().config[
                    androidx.compose.ui.semantics.SemanticsProperties.EditableText].text.isEmpty()
            }
            assertEquals(remoteSigner.nodeId, selected)
            assertNull(user!!.cloudUid)
            val output = androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
            val folder = if (output != null) File(output).apply { mkdirs() }
                else File(context.getExternalFilesDir(null), "direct-chat-review").apply { mkdirs() }
            File(folder, "offline-conversation.png").outputStream().use {
                compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            compose.onNodeWithText("‹ กลับ").performClick()
            compose.onNodeWithTag("nav-4").assertIsDisplayed()
            compose.onNodeWithTag("direct-room-${remoteSigner.nodeId}").assertIsDisplayed().performClick()
            compose.onNodeWithText("กำลังไปช่วย อยู่ตรงไหนครับ").assertIsDisplayed()
        } finally { database.close(); remote.close() }
    }
}
