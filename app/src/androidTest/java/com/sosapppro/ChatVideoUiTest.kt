package com.sosapppro

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.media3.ui.PlayerView
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import com.sosapppro.chat.*
import com.sosapppro.cloud.CloudBackend
import com.sosapppro.data.*
import com.sosapppro.domain.wireJson
import com.sosapppro.ui.SosTheme
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class ChatVideoUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun fixture(): File = File(context.cacheDir, "video-ui-${UUID.randomUUID()}.mp4").also { file ->
        InstrumentationRegistry.getInstrumentation().context.assets.open("video-silent.mp4").use { input -> file.outputStream().use(input::copyTo) }
    }
    private fun wake() { compose.activityRule.scenario.onActivity { it.setTurnScreenOn(true); it.setShowWhenLocked(true) } }
    private fun checkCover(tag: String, video: File, screenshot: String) {
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("$tag-cover", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("clip.mp4").assertDoesNotExist()
        compose.onNodeWithText(attachmentSize(video.length()), substring = true).assertDoesNotExist()
        compose.onNodeWithText("พร้อมส่งผ่านตัวกลาง", substring = true).assertDoesNotExist()
        val directory = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let(::File) ?: return
        directory.mkdirs()
        InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()?.let { bitmap ->
            File(directory, "$screenshot.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
    }
    private fun checkViewer() {
        compose.onNodeWithTag("video-viewer").assertIsDisplayed()
        compose.waitUntil(20_000) { compose.onAllNodesWithTag("video-player-ready").fetchSemanticsNodes().isNotEmpty() }
        var player: androidx.media3.common.Player? = null
        onView(isAssignableFrom(PlayerView::class.java)).check { view, error ->
            if (error != null) throw error
            player = (view as PlayerView).player
            assertTrue(view.useController)
            player!!.pause()
            player!!.seekTo(1_000)
            assertEquals(1_000L, player!!.currentPosition)
            player!!.play()
        }
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        InstrumentationRegistry.getInstrumentation().runOnMainSync { assertFalse(player!!.playWhenReady) }
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        val directory = (InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let(::File)
            ?: File(context.getExternalFilesDir(null), "video-review")).apply { mkdirs() }
        InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()?.let { bitmap ->
            File(directory, "player.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
        compose.onNodeWithTag("video-viewer-close").performClick()
        compose.onNodeWithTag("video-viewer").assertDoesNotExist()
    }

    @Test fun voiceBubblePlaysAndPausesInline() {
        wake()
        val clip = File.createTempFile("voice-ui-", ".mp4", context.cacheDir)
        try {
            InstrumentationRegistry.getInstrumentation().context.assets.open("video-portrait.mp4").use { input ->
                clip.outputStream().use(input::copyTo)
            }
            compose.setContent { SosTheme { ChatVoice(voiceName(4, listOf(0, 8, 15))) { clip } } }
            compose.onNodeWithContentDescription("ฟังข้อความเสียง").performClick()
            compose.waitUntil(10_000) {
                compose.onAllNodesWithContentDescription("พักข้อความเสียง").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithContentDescription("พักข้อความเสียง").performClick()
            compose.waitUntil(2_000) {
                compose.onAllNodesWithContentDescription("ฟังข้อความเสียง").fetchSemanticsNodes().isNotEmpty()
            }
        } finally { clip.delete() }
    }

    @Test fun receivedNearbyVideoOnlyOpensAfterCompleteAndPlaysInsideApp() {
        wake()
        val dbs = (0..1).map { Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build() }
        val root = File(context.cacheDir, "video-receive-${UUID.randomUUID()}").apply { mkdirs() }
        val video = fixture()
        val attachments = ChatAttachments(context, "video-ui")
        try {
            val signers = (0..1).map { DirectTestSigner() }
            val chats = dbs.mapIndexed { i, db -> DirectChatService(db, signers[i], File(root, "$i")) }
            val message = runBlocking {
                dbs.forEachIndexed { i, db -> SosRepository(db, signers[i]).initialize() }
                chats[0].dao.saveRoom(DirectRoom(chats[1].nodeId, "ผู้รับ", 1))
                chats[0].send(chats[1].nodeId, "วิดีโอทดสอบ", ChatAttachment(video.path, "clip.mp4", "video/mp4", video.length()))
                chats[0].dao.pending(chats[1].nodeId).single()
            }
            var reply = runBlocking { chats[1].receive(wireJson.decodeFromString<DirectPacket>(message.payload), chats[0].nodeId)!! }
            compose.setContent { SosTheme { DirectConversation(chats[1], chats[0].nodeId, "ผู้ส่ง", false, false, {}, attachments, {}) } }
            compose.waitUntil(5_000) { compose.onAllNodesWithText("รับไฟล์แล้ว", substring = true).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("direct-attachment-${message.id}").assertDoesNotExist()
            runBlocking {
                while (reply.body.type == "OFFSET") reply = chats[1].receive(chats[0].nextChunk(reply, chats[1].nodeId)!!, chats[0].nodeId)!!
            }
            compose.waitUntil(5_000) { compose.onAllNodesWithTag("direct-attachment-${message.id}").fetchSemanticsNodes().isNotEmpty() }
            checkCover("direct-attachment-${message.id}", video, "nearby-video-cover")
            compose.onNodeWithTag("direct-attachment-${message.id}").performClick()
            checkViewer()
            val sent = runBlocking {
                chats[1].send(chats[0].nodeId, "", ChatAttachment(video.path, "clip.mp4", "video/mp4", video.length()))
                chats[1].dao.pending(chats[0].nodeId).single()
            }
            checkCover("direct-attachment-${sent.id}", video, "sent-video-cover")
        } finally {
            compose.activityRule.scenario.moveToState(Lifecycle.State.DESTROYED)
            dbs.forEach { it.close() }; root.deleteRecursively(); video.delete()
        }
    }

    @Test fun cachedCloudVideoOpensInAppAndCanBeReopened() {
        wake()
        val db = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val service = ChatService(context, db, CloudBackend(context, "video-preview-${UUID.randomUUID()}"), scope, false)
        val video = fixture()
        try {
            runBlocking {
                db.chatDao().saveRoom(ChatRoomEntity("preview", "room", "ห้องวิดีโอ", "preview", 2, 1))
                db.chatDao().insert(ChatMessageEntity("preview", "clip", "room", "peer", "เพื่อน", "", 1,
                    fileName = "clip.mp4", mime = "video/mp4", bytes = video.length(), localPath = video.path, state = "SYNCED"))
            }
            compose.setContent { SosTheme { ChatScreen(service, "preview") } }
            compose.waitUntil(5_000) { compose.onAllNodesWithText("ห้องวิดีโอ").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("ห้องวิดีโอ").performClick()
            repeat(2) {
                checkCover("chat-video-clip", video, "cloud-video-cover")
                compose.onNodeWithTag("chat-video-clip").performClick()
                checkViewer()
            }
        } finally {
            compose.activityRule.scenario.moveToState(Lifecycle.State.DESTROYED)
            service.stop(); scope.cancel(); db.close(); video.delete()
        }
    }
}
