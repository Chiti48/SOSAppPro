package com.sosapppro

import android.graphics.Bitmap
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.sosapppro.chat.DirectChatService
import com.sosapppro.data.*
import com.sosapppro.domain.*
import com.sosapppro.relay.Peer
import com.sosapppro.ui.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID

class RescueScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val db = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
    private val helper = DirectTestSigner()
    private val repo = RescueRepository(db, DirectChatService(db, helper))
    private var openedChat: String? = null
    private val now = System.currentTimeMillis()
    private fun request(name: String, expired: Boolean = false, location: Boolean = false): MessageEntity {
        val signer = DirectTestSigner()
        val updated = if (expired) now - DAY_MS else now
        val body = SosBody(id = UUID.randomUUID().toString(), originNodeId = signer.nodeId,
            localUuid = UUID.randomUUID().toString(), authorName = name, text = if (location) "ต้องการอพยพ • มีเด็กเล็ก รออยู่หน้าโรงเรียน" else "ต้องการน้ำดื่มและอาหาร",
            revision = 1, createdAt = updated, updatedAt = updated, expiresAt = updated + DAY_MS, active = true,
            latitude = if (location) 13.7563 else null, longitude = if (location) 100.5018 else null,
            accuracy = if (location) 10f else null, capturedAt = if (location) updated else null)
        return MessageEntity(body.id, body.originNodeId, 1, wireJson.encodeToString(signer.sign(body)), false, true, false,
            updated, updated, body.expiresAt, 7)
    }
    @After fun close() { db.close() }

    private fun render(messages: List<MessageEntity>, fontScale: Float = 1f, ready: Boolean = true) {
        runBlocking {
            db.dao().insertUser(UserEntity(localUuid = "test-helper", nodeId = helper.nodeId, displayName = "ทีมอาสา", rescuer = ready, createdAt = now, updatedAt = now))
            messages.forEach { db.dao().insertMessage(it) }
        }
        compose.setContent {
            val user by db.dao().observeUser().collectAsState(null)
            val records by repo.cases.collectAsState(emptyList())
            val actions = SosActions({}, {}, {}, {}, {}, { _, _ -> }, {}, {}, { _, _, _ -> }, {}, {},
                openDirectChat = { openedChat = it.id },
                setRescuer = { value -> runBlocking { db.dao().updateUser(db.dao().user()!!.copy(rescuer = value)) } },
                setRescueStage = { id, stage -> runBlocking { repo.setStage(id, stage) } },
                saveRescueNote = { id, note -> runBlocking { repo.saveNote(id, note) } })
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                SosTheme {
                    SosAppScreen(user, messages, emptyList(), listOf(Peer("endpoint", "Milk", true)), true, false, false,
                        Fix(13.75, 100.50, 5f, now), false, SnackbarHostState(), actions,
                        rescueCases = records, connectedNodeIds = setOfNotNull(messages.firstOrNull()?.originNodeId))
                }
            }
        }
        compose.onNodeWithTag("open-rescue").performScrollTo().performClick()
        compose.onNodeWithTag("rescue-screen").assertIsDisplayed()
        compose.onNodeWithTag("nav-0").assertDoesNotExist()
    }
    private fun find(tag: String): SemanticsNodeInteraction {
        compose.onNodeWithTag("rescue-list").performScrollToNode(hasTestTag(tag))
        return compose.onNodeWithTag(tag).performScrollTo()
    }
    private fun screenshot(name: String) {
        compose.waitForIdle()
        val folder = File(context.getExternalFilesDir(null), "rescue-review").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
    @Test fun manageCaseAndNoteUsingRoomThenFilterAndOpenCorrectChat() {
        val first = request("Milk", location = true)
        val second = request("กล้า")
        val expired = request("ข้อมูลเก่า", expired = true)
        render(listOf(first, second, expired))
        screenshot("01-rescue-overview")
        find("rescue-expand-${first.id}").performClick()
        find("rescue-chat-${first.id}").performClick()
        assertEquals(first.id, openedChat)
        find("rescue-map-${first.id}").assertIsEnabled()
        screenshot("02-rescue-detail")
        find("rescue-note-${first.id}").performTextInput("เตรียมน้ำและเสื้อชูชีพ")
        compose.activityRule.scenario.onActivity { activity ->
            activity.currentFocus?.let { activity.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(it.windowToken, 0) }
        }
        find("rescue-save-note-${first.id}").performClick()
        find("rescue-accept-${first.id}").performClick()
        assertEquals(1, runBlocking { db.directDao().pending(first.originNodeId).size })
        assertTrue(runBlocking { db.directDao().pending(second.originNodeId).isEmpty() })
        find("rescue-help-${first.id}").performClick()
        assertEquals(RescueStage.HELPING, runBlocking { db.rescueDao().getCase(first.id)!!.stage })
        screenshot("06-rescue-working")
        find("rescue-done-${first.id}").performClick()
        assertEquals(RescueStage.DONE, runBlocking { db.rescueDao().getCase(first.id)!!.stage })
        assertEquals("เตรียมน้ำและเสื้อชูชีพ", runBlocking { db.rescueDao().getCase(first.id)!!.note })
        assertEquals(first, runBlocking { db.dao().message(first.id) })
        find("rescue-filter-menu").performClick()
        compose.onNodeWithTag("rescue-filter-NEW").performClick()
        find("rescue-expand-${second.id}").assertExists()
        compose.onNodeWithTag("rescue-case-${first.id}").assertDoesNotExist()
        compose.onNodeWithTag("rescue-case-${expired.id}").assertDoesNotExist()
        find("rescue-filter-menu").performClick()
        compose.onNodeWithTag("rescue-filter-ALL").performClick()
        find("rescue-search").performTextInput("ข้อมูลเก่า")
        compose.activityRule.scenario.onActivity { activity ->
            activity.currentFocus?.let { activity.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(it.windowToken, 0) }
        }
        find("rescue-expand-${expired.id}").performClick()
        find("rescue-accept-${expired.id}").assertIsNotEnabled()
        screenshot("03-rescue-expired")
        compose.onNodeWithTag("rescue-back").performClick()
        compose.onNodeWithTag("nav-0").assertIsDisplayed()
    }

    @Test fun emptyInboxShowsCountAndIllustratedState() {
        render(emptyList(), ready = false)
        find("rescue-count").assertTextEquals("0 รายการ")
        find("rescue-empty").assertIsDisplayed()
        screenshot("07-rescue-empty")
    }

    @Test fun largeTextKeepsReadinessAndCaseActionsReachable() {
        val message = request("ผู้แจ้งเหตุชื่อยาวสำหรับทดสอบหน้าจอ")
        render(listOf(message), fontScale = 1.5f, ready = false)
        find("rescue-mode-label").assertTextEquals("ปิดโหมดกู้ภัย")
        find("rescue-presence-toggle").assertIsOff()
        screenshot("04-rescue-large-text")
        find("rescue-expand-${message.id}").performClick()
        find("rescue-map-${message.id}").assertIsNotEnabled()
        find("rescue-accept-${message.id}").assertIsNotEnabled()
        find("rescue-presence-toggle").performClick()
        find("rescue-mode-label").assertTextEquals("เปิดโหมดกู้ภัย")
        find("rescue-presence-toggle").assertIsOn()
        find("rescue-accept-${message.id}").assertIsEnabled().performClick()
        find("rescue-help-${message.id}").assertIsDisplayed()
        screenshot("05-rescue-large-actions")
        find("rescue-presence-toggle").performClick()
        find("rescue-mode-label").assertTextEquals("ปิดโหมดกู้ภัย")
        find("rescue-help-${message.id}").assertIsEnabled()
    }
}
