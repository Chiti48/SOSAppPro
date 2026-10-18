package com.sosapppro

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import com.sosapppro.data.UserEntity
import com.sosapppro.data.MessageEntity
import com.sosapppro.domain.*
import kotlinx.serialization.encodeToString
import com.sosapppro.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

class SosHeroUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val opened = AtomicInteger()
    private fun render(active: Boolean = false, enabled: Boolean = true, largeText: Boolean = false) {
        compose.activityRule.scenario.onActivity { it.setTurnScreenOn(true); it.setShowWhenLocked(true) }
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, if (largeText) 2f else 1f)) {
                SosTheme { Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
                    SosHero(active, enabled) { opened.incrementAndGet() }
                } }
            }
        }
        compose.onNodeWithTag("home-sos-button").assertIsDisplayed()
    }
    private fun screenshot(name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val folder = File(context.getExternalFilesDir(null), "home-button").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test fun earlyReleaseAndDragCancelButFullHoldOpensOnlyOnce() {
        render()
        val button = compose.onNodeWithTag("home-sos-button")
        button.performTouchInput { down(center); advanceEventTime(200); up() }
        compose.runOnIdle { assertEquals(0, opened.get()) }
        button.performTouchInput { down(center); moveTo(center.copy(y = -100f), delayMillis = 200); up() }
        compose.runOnIdle { assertEquals(0, opened.get()) }
        button.performTouchInput { down(center) }
        SystemClock.sleep(1_200)
        screenshot("half-filled")
        assertEquals(0, opened.get())
        compose.waitUntil(5_000) { opened.get() == 1 }
        SystemClock.sleep(250)
        button.performTouchInput { up() }
        compose.runOnIdle { assertEquals(1, opened.get()) }
    }

    @Test fun activeRequestRequiresHoldToCloseAndDisabledControlDoesNothing() {
        var enabled by mutableStateOf(true)
        compose.setContent { SosTheme { SosHero(active = true, enabled = enabled) { opened.incrementAndGet() } } }
        val button = compose.onNodeWithTag("home-sos-button")
        screenshot("active")
        button.performTouchInput { click() }
        compose.runOnIdle { assertEquals(0, opened.get()) }
        button.performTouchInput { down(center) }
        SystemClock.sleep(2_500)
        assertEquals(0, opened.get())
        compose.waitUntil(2_000) { opened.get() == 1 }
        button.performTouchInput { up() }
        compose.runOnIdle { enabled = false }
        button.assertIsNotEnabled().performTouchInput { click() }
        compose.runOnIdle { assertEquals(1, opened.get()) }
    }

    @Test fun accessibilityActionRequiresExplicitConfirmationWithLargeText() {
        render(largeText = true)
        screenshot("large-text")
        compose.onNodeWithTag("home-sos-button").performSemanticsAction(SemanticsActions.OnClick)
        compose.runOnIdle { assertEquals(0, opened.get()) }
        compose.onNodeWithText("ยกเลิก").performClick()
        compose.runOnIdle { assertEquals(0, opened.get()) }
        compose.onNodeWithTag("home-sos-button").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithTag("confirm-quick-sos").performClick()
        compose.runOnIdle { assertEquals(1, opened.get()) }
    }

    @Test fun goingToBackgroundCancelsPendingHold() {
        render()
        compose.onNodeWithTag("home-sos-button").performTouchInput { down(center) }
        SystemClock.sleep(250)
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        SystemClock.sleep(3_200)
        assertEquals(0, opened.get())
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
    }

    @Test fun overviewHoldSendsUrgentTextOnceAndNextHoldClosesSameRequest() {
        val now = System.currentTimeMillis()
        val saves = AtomicInteger()
        val closes = AtomicInteger()
        var messages by mutableStateOf(emptyList<MessageEntity>())
        val signer = DirectTestSigner()
        val body = SosBody(id = java.util.UUID.randomUUID().toString(), originNodeId = signer.nodeId,
            localUuid = "home-preview", authorName = "Chiti", text = "ขอความช่วยเหลือด่วน",
            revision = 1, createdAt = now, updatedAt = now, expiresAt = now + DAY_MS, active = true)
        val message = MessageEntity(body.id, body.originNodeId, 1, wireJson.encodeToString(signer.sign(body)),
            true, true, false, now, now, body.expiresAt, 7)
        compose.activityRule.scenario.onActivity { it.setTurnScreenOn(true); it.setShowWhenLocked(true) }
        compose.setContent { SosTheme {
            SosAppScreen(UserEntity(localUuid = "home-preview", nodeId = "local", displayName = "Chiti", createdAt = now, updatedAt = now),
                messages, emptyList(), emptyList(), false, false, false, null, false, SnackbarHostState(),
                SosActions({}, {}, { text ->
                    assertEquals("ขอความช่วยเหลือด่วน", text)
                    saves.incrementAndGet(); messages = listOf(message)
                }, { id ->
                    assertEquals(body.id, id)
                    closes.incrementAndGet(); messages = emptyList()
                }, {}, { _, _ -> }, {}, {}, { _, _, _ -> }, {}, {}))
        } }
        screenshot("overview")
        val button = compose.onNodeWithTag("home-sos-button").performScrollTo()
        button.performTouchInput { down(center) }
        compose.waitUntil(5_000) { saves.get() == 1 }
        // Keep holding after state changes; the same press must never toggle it back off.
        SystemClock.sleep(3_200)
        assertEquals(0, closes.get())
        button.performTouchInput { up() }
        button.assertContentDescriptionEquals("ปิด SOS")
        screenshot("overview-active")
        button.performTouchInput { down(center) }
        compose.waitUntil(5_000) { closes.get() == 1 }
        button.performTouchInput { up() }
        assertEquals(1, saves.get())
        button.assertContentDescriptionEquals("เปิด SOS ด่วน")
    }
}
