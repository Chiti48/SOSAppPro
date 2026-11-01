package com.sosapppro

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sosapppro.data.MessageEntity
import com.sosapppro.domain.*
import com.sosapppro.ui.*
import kotlinx.serialization.encodeToString
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ReceivedSosActionsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val signer = DirectTestSigner()
    private fun request(active: Boolean = true, expired: Boolean = false): MessageEntity {
        val now = System.currentTimeMillis()
        val updatedAt = if (expired) now - 2 * DAY_MS else now
        val body = SosBody(id = UUID.randomUUID().toString(), originNodeId = signer.nodeId,
            localUuid = UUID.randomUUID().toString(), authorName = "กล้า", text = "ขอความช่วยเหลือด่วน",
            revision = 1, createdAt = updatedAt, updatedAt = updatedAt,
            expiresAt = updatedAt + DAY_MS, active = active)
        return MessageEntity(body.id, body.originNodeId, body.revision, wireJson.encodeToString(signer.sign(body)),
            false, active, false, body.createdAt, body.updatedAt, body.expiresAt, 7)
    }
    private val messages = mutableStateOf(emptyList<MessageEntity>())
    private val busy = mutableStateOf(false)
    private val chats = mutableListOf<String>()
    private val replies = mutableListOf<String>()
    private val deletions = mutableListOf<String>()
    private fun render(message: MessageEntity) {
        messages.value = listOf(message)
        compose.setContent {
            SosTheme {
                SosAppScreen(null, messages.value, emptyList(), emptyList(), true, false, busy.value,
                    null, false, SnackbarHostState(),
                    SosActions({}, {}, {}, {}, {}, { _, _ -> }, {}, {}, { _, _, _ -> }, {}, {},
                        openDirectChat = { chats += it.id }, sendSosHelp = { replies += it.id },
                        deleteReceivedSos = { id -> deletions += id; messages.value = messages.value.filterNot { it.id == id } }))
            }
        }
        card(message).performScrollTo()
    }
    private fun card(message: MessageEntity) = compose.onNodeWithTag("sos-card-${message.id}")
    private fun screenshot(name: String, dialog: Boolean = false) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val folder = File(context.getExternalFilesDir(null), "sos-card-review").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use {
            (if (dialog) compose.onNode(isDialog()) else compose.onRoot()).captureToImage()
                .asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test fun cardTapOpensChatAndDeletionRequiresConfirmationWhileCancelAndBackKeepCard() {
        val message = request()
        render(message)
        compose.onNodeWithText("SOS ยังเปิดอยู่").assertIsDisplayed()
        compose.onNodeWithText("รอยืนยัน", useUnmergedTree = true).assertIsDisplayed()
        screenshot("01-open-sos")
        card(message).performClick()
        assertEquals(listOf(message.id), chats)
        card(message).performTouchInput { swipeRight() }
        compose.onNodeWithTag("sos-delete-${message.id}").assertIsDisplayed()
        assertTrue(deletions.isEmpty())
        assertTrue(replies.isEmpty())
        compose.onNodeWithTag("nav-0").assertIsSelected()
        screenshot("02-delete-action")
        compose.onNodeWithTag("sos-delete-${message.id}").performClick()
        compose.onNodeWithText("ลบการ์ดนี้ออกจากรายการ?").assertIsDisplayed()
        assertTrue(deletions.isEmpty())
        screenshot("05-delete-confirmation", dialog = true)
        compose.onNodeWithTag("sos-cancel-delete-${message.id}").performClick()
        card(message).assertIsDisplayed()
        assertTrue(deletions.isEmpty())
        card(message).performTouchInput { swipeRight() }
        compose.onNodeWithTag("sos-delete-${message.id}").performClick()
        androidx.test.espresso.Espresso.pressBack()
        compose.onNodeWithTag("sos-confirm-delete-${message.id}").assertDoesNotExist()
        card(message).assertIsDisplayed()
        assertTrue(deletions.isEmpty())
        card(message).performTouchInput { swipeRight() }
        compose.onNodeWithTag("sos-delete-${message.id}").performClick()
        compose.runOnIdle { busy.value = true }
        compose.onNodeWithTag("sos-confirm-delete-${message.id}").assertIsNotEnabled()
        assertTrue(deletions.isEmpty())
        compose.runOnIdle { busy.value = false }
        compose.onNodeWithTag("sos-confirm-delete-${message.id}").assertIsEnabled().performClick()
        compose.onNodeWithTag("received-sos-${message.id}").assertDoesNotExist()
        assertEquals(listOf(message.id), deletions)
        compose.onNodeWithTag("nav-0").assertIsSelected()
    }

    @Test fun leftSwipeStaysOpenAndOnlyButtonTapSendsWhileCardTapClosesActions() {
        val message = request()
        render(message)
        card(message).performTouchInput { swipe(center, Offset(center.x - 35, center.y), 300) }
        assertTrue(replies.isEmpty())
        compose.onNodeWithTag("sos-help-${message.id}").assertDoesNotExist()
        card(message).performTouchInput { swipeLeft() }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(2_000)
        compose.onNodeWithTag("sos-help-${message.id}").assertIsDisplayed()
        assertTrue(replies.isEmpty())
        assertTrue(chats.isEmpty())
        assertTrue(deletions.isEmpty())
        compose.onNodeWithTag("nav-0").assertIsSelected()
        screenshot("04-help-action")
        card(message).performClick()
        compose.onNodeWithTag("sos-help-${message.id}").assertDoesNotExist()
        assertTrue(chats.isEmpty())
        card(message).performTouchInput { swipeLeft() }
        compose.onNodeWithTag("sos-help-${message.id}").performClick()
        assertEquals(listOf(message.id), replies)
        compose.onNodeWithTag("sos-help-${message.id}").assertDoesNotExist()
        compose.runOnIdle { busy.value = true }
        card(message).performTouchInput { swipeLeft() }
        assertEquals(1, replies.size)
    }

    @Test fun closedCaseCannotSendHelpAndExpiredCaseIsNotMarkedAsConfirmedOpen() {
        val closed = request(active = false)
        render(closed)
        compose.onNodeWithText("SOS ยังเปิดอยู่").assertDoesNotExist()
        card(closed).performTouchInput { swipeLeft() }
        assertTrue(replies.isEmpty())
        compose.onNodeWithTag("nav-0").assertIsSelected()
        val expired = request(expired = true)
        compose.runOnIdle { messages.value = listOf(expired) }
        card(expired).performScrollTo()
        compose.onNode(hasText("SOS", substring = false) and hasAnyAncestor(hasTestTag("sos-card-${expired.id}")),
            useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("SOS ยังเปิดอยู่").assertDoesNotExist()
        screenshot("03-expired-sos")
    }
}
