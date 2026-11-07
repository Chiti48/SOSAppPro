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
import com.sosapppro.domain.wireJson
import com.sosapppro.ui.*
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class DirectChatUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun partialOfflinePhotoBecomesTappableAndOpensInsideTheApp() {
        val context = ApplicationProvider.getApplicationContext<SOSApplication>()
        val dbs = (0..1).map { Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build() }
        val root = File(context.cacheDir, "image-viewer-${java.util.UUID.randomUUID()}").apply { mkdirs() }
        try {
            val keys = (0..1).map { DirectTestSigner() }
            val chats = dbs.mapIndexed { index, db -> DirectChatService(db, keys[index], File(root, "$index")) }
            val sender = chats[0]; val receiver = chats[1]
            val photo = File(root, "photo.png")
            Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).apply {
                val random = java.util.Random(7)
                setPixels(IntArray(400 * 300) { 0xff000000.toInt() or random.nextInt(0xffffff) }, 0, 400, 0, 0, 400, 300)
                photo.outputStream().use { compress(Bitmap.CompressFormat.PNG, 100, it) }; recycle()
            }
            val message = runBlocking {
                dbs.forEachIndexed { index, db -> SosRepository(db, keys[index]).initialize() }
                sender.dao.saveRoom(DirectRoom(receiver.nodeId, "Receiver", 1))
                sender.send(receiver.nodeId, "ภาพออฟไลน์", ChatAttachment(photo.path, photo.name, "image/png", photo.length()))
                sender.dao.pending(receiver.nodeId).single()
            }
            var response = runBlocking {
                val offset = receiver.receive(wireJson.decodeFromString<DirectPacket>(message.payload), sender.nodeId)!!
                receiver.receive(sender.nextChunk(offset, receiver.nodeId)!!, sender.nodeId)!!
            }
            var networkRequests = 0
            compose.activityRule.scenario.onActivity { it.setTurnScreenOn(true); it.setShowWhenLocked(true) }
            compose.setContent { SosTheme {
                ChatScreen(context.graph.chat, null, receiver, sender.nodeId, running = false,
                    startNetwork = { networkRequests++ })
            } }
            compose.waitUntil(5_000) { compose.onAllNodesWithText("รับไฟล์แล้ว", substring = true).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("direct-image-${message.id}").assertDoesNotExist()
            assertEquals(0L, runBlocking { receiver.dao.message(message.id)!!.readAt })
            compose.onNodeWithText("เชื่อมต่อเพื่อรับต่อ").performClick()
            assertEquals(1, networkRequests)
            runBlocking {
                while (response.body.type == "OFFSET") response = receiver.receive(sender.nextChunk(response, receiver.nodeId)!!, sender.nodeId)!!
            }
            compose.waitUntil(5_000) { compose.onAllNodesWithTag("direct-image-${message.id}").fetchSemanticsNodes().isNotEmpty() }
            compose.waitUntil(5_000) { runBlocking { receiver.dao.message(message.id)!!.readAt > 0 } }
            compose.onNodeWithTag("direct-image-${message.id}").performClick()
            compose.onNodeWithTag("image-viewer").assertIsDisplayed()
            compose.waitUntil(5_000) { compose.onAllNodesWithTag("image-viewer-content").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription("ขยายรูปภาพ").performClick()
            compose.onNodeWithText("150%").assertIsDisplayed()
            val output = androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
            if (output != null) File(output, "offline-image-viewer.png").apply { parentFile!!.mkdirs() }.outputStream().use {
                androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
            compose.onNodeWithTag("image-viewer").assertDoesNotExist()
            compose.onNodeWithTag("direct-image-${message.id}").performClick()
            compose.onNodeWithTag("image-viewer-close").performClick()
            compose.onNodeWithTag("direct-input").performTextInput("ได้รับรูปแล้ว")
            compose.onNodeWithTag("direct-send").performClick()
            compose.waitUntil(5_000) { networkRequests == 2 }
            assertNull(runBlocking { dbs[1].dao().user()!!.cloudUid })
        } finally { dbs.forEach { it.close() }; root.deleteRecursively() }
    }

    @Test fun tappingReceivedSosOpensOfflineConversationAndQueuesWithoutLogin() = receivedSosConversation(quickReply = false)

    @Test fun tappingRevealedSosHelpQueuesOneMessageAndOpensSenderConversation() = receivedSosConversation(quickReply = true)

    private fun receivedSosConversation(quickReply: Boolean) {
        compose.activityRule.scenario.onActivity {
            it.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            // Match MainActivity's manifest so the keyboard resizes instead of panning the chat.
            it.window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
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
                openDirectChat = { selected = runBlocking { service.open(it) }; signal++ },
                sendSosHelp = { selected = runBlocking { service.sendSosHelp(it) }; signal++ })
            compose.setContent {
                SosTheme {
                    SosAppScreen(user, listOf(received), emptyList(), emptyList(), true, false, false,
                        null, false, SnackbarHostState(), actions, chatOpenSignal = signal, chatConversationOpen = conversationOpen,
                        chatContent = { ChatScreen(ApplicationProvider.getApplicationContext<SOSApplication>().graph.chat, null,
                            service, selected, { selected = it }, true, emptyList(), {},
                            onConversationOpenChanged = { conversationOpen = it }) })
                }
            }
            if (quickReply) {
                compose.onNodeWithTag("sos-card-${received.id}").performScrollTo().performTouchInput { swipeLeft() }
                compose.onNodeWithTag("sos-help-${received.id}").assertIsDisplayed()
                assertTrue(runBlocking { service.dao.pending(remoteSigner.nodeId).isEmpty() })
                assertNull(selected)
                compose.onNodeWithTag("sos-help-${received.id}").performClick()
            } else compose.onNodeWithTag("sos-chat-${received.id}").performScrollTo().performClick()
            compose.onNodeWithTag("nav-4").assertDoesNotExist()
            compose.onNodeWithTag("direct-input").assertIsDisplayed()
            val expectedText = if (quickReply) "กำลังไปช่วยเหลือ" else "กำลังไปช่วย อยู่ตรงไหนครับ"
            if (!quickReply) {
                compose.onNodeWithTag("direct-input").performTextInput(expectedText)
                compose.onNodeWithTag("direct-send").performClick()
            }
            compose.waitUntil(5000) { runBlocking { service.dao.pending(remoteSigner.nodeId).size == 1 } }
            val waitingForKey = "รอกุญแจผู้รับ • เปิดเครือข่ายเพื่อแลกข้อมูลผ่านตัวกลาง"
            compose.onNodeWithContentDescription(waitingForKey).assertExists()
            val pending = runBlocking { service.dao.pending(remoteSigner.nodeId).single() }
            assertEquals(expectedText, pending.text)
            // The Room commit precedes Flow collection and the layout after clearing the draft.
            try {
                compose.waitUntil(5_000) {
                    runCatching { compose.onNodeWithText(expectedText).assertIsDisplayed() }.isSuccess
                }
            } catch (e: Exception) {
                compose.onRoot(useUnmergedTree = true).printToLog("CHAT_FAILURE")
                File(context.getExternalFilesDir(null), "chat-failure.png").outputStream().use {
                    androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                throw e
            }
            compose.onNodeWithText(expectedText).assertIsDisplayed()
            // A cloud backup must never imply delivery to the recipient.
            runBlocking { service.dao.backupAck(pending.id, pending.payload) }
            compose.onNodeWithTag("direct-status-${pending.id}").performClick()
            compose.onAllNodesWithText(waitingForKey).onLast().assertIsDisplayed()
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
            File(folder, if (quickReply) "sos-help-conversation.png" else "offline-conversation.png").outputStream().use {
                compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            compose.onNodeWithText("กลับ").performClick()
            compose.onNodeWithTag("nav-4").assertIsDisplayed()
            compose.onNodeWithTag("direct-room-${remoteSigner.nodeId}").assertIsDisplayed().performClick()
            compose.onNodeWithText(expectedText).assertIsDisplayed()
        } finally { database.close(); remote.close() }
    }
}
