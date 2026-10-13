package com.sosapppro

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.sosapppro.chat.*
import com.sosapppro.cloud.CloudBackend
import com.sosapppro.data.*
import com.sosapppro.ui.SosTheme
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class ChatInviteUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun pasteSharedInvitationJoinAndSendThroughActualUi() {
        assumeTrue(BuildConfig.CLOUD_MODE == "EMULATOR")
        compose.activityRule.scenario.onActivity { it.setTurnScreenOn(true); it.setShowWhenLocked(true) }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val suffix = UUID.randomUUID().toString()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val aDb = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        val bDb = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        val aCloud = CloudBackend(context, "invite-a-$suffix"); val bCloud = CloudBackend(context, "invite-b-$suffix")
        val a = ChatService(context, aDb, aCloud, scope, false)
        val b = ChatService(context, bDb, bCloud, scope, false)
        try {
            val (bob, room) = runBlocking {
                val alice = aCloud.emailSignIn("invite-a-$suffix@test.invalid", "test-only-123", true)
                val bob = bCloud.emailSignIn("invite-b-$suffix@test.invalid", "test-only-123", true)
                SosRepository(aDb, DirectTestSigner()).apply { initialize(); bindCloud(alice) }
                SosRepository(bDb, DirectTestSigner()).apply { initialize(); bindCloud(bob) }
                bob to a.createRoom("ห้องทดสอบรหัสเชิญ")
            }
            // Intentionally no room listener: the join operation itself must populate Room.
            compose.setContent { SosTheme { ChatScreen(b, bob) } }
            compose.onNodeWithTag("chat-join").performClick()
            compose.onNodeWithTag("chat-invite-input").performTextInput("เข้าร่วมแชต SOSAppPro\n${room.uppercase()}\nเปิดแอปแล้วเลือกเข้าร่วมด้วยรหัส")
            compose.onNodeWithText("ยืนยัน").performClick()
            compose.waitUntil(20_000) { compose.onAllNodesWithTag("chat-input").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("chat-input").performTextInput("เข้าร่วมและส่งได้แล้ว")
            compose.onNodeWithTag("chat-send").performClick()
            compose.waitUntil(5000) { runBlocking { b.dao.pending(bob).size == 1 } }
            runBlocking {
                val queued = b.dao.pending(bob).single()
                assertEquals(room, queued.roomId)
                assertTrue(b.flush())
                val remote = aCloud.firestore!!.collection("conversations").document(room).collection("messages").document(queued.id).get(com.google.firebase.firestore.Source.SERVER).await()
                assertEquals("เข้าร่วมและส่งได้แล้ว", remote.getString("text"))
            }
        } finally { scope.cancel(); aDb.close(); bDb.close(); aCloud.signOut(); bCloud.signOut() }
    }
}
