package com.sosapppro

import android.graphics.Bitmap
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.activity.ComponentActivity
import androidx.compose.ui.unit.Density
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sosapppro.data.UserEntity
import com.sosapppro.data.OutboxEntity
import com.sosapppro.ui.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class SosLayoutTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val noActions = SosActions({}, {}, {}, {}, {}, { _, _ -> }, {}, {}, { _, _, _ -> }, {}, {}, { _, _ -> })
    private fun render(fontScale: Float) {
        compose.activityRule.scenario.onActivity {
            it.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            it.setTurnScreenOn(true)
            it.setShowWhenLocked(true)
        }
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
                SosTheme {
                    SosAppScreen(
                        user = UserEntity(localUuid = "ui-preview-device", nodeId = "preview", displayName = "ธนกร", createdAt = 1, updatedAt = 1),
                        messages = emptyList(), outbox = listOf(OutboxEntity("preview", "USER", "preview", 1)), peers = emptyList(),
                        running = false, signedIn = false, busy = false, fix = null, locating = false,
                        snackbar = SnackbarHostState(), actions = noActions,
                    )
                }
            }
        }
    }
    private fun screenshot(name: String) {
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val folder = File(context.getExternalFilesDir(null), "ui-review").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
    @Test fun captureFourScreensAndVerifySuggestionsDoNotSubmit() {
        render(1f)
        compose.onNodeWithText("สร้างคำขอ SOS").assertIsDisplayed()
        screenshot("01-home")
        compose.onNodeWithTag("nav-1").performClick()
        screenshot("02-sos")
        compose.onNodeWithTag("save-sos").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("บาดเจ็บ", substring = false).performScrollTo().performClick()
        compose.onNodeWithTag("sos-message").assertTextContains("บาดเจ็บ")
        compose.onNodeWithTag("save-sos").performScrollTo().assertIsEnabled()
        screenshot("03-sos-action")
        compose.onNodeWithTag("nav-2").performClick()
        screenshot("04-sync")
        compose.onNodeWithTag("nav-3").performClick()
        screenshot("05-profile")
    }
    @Test fun largeThaiTextKeepsPrimaryActionsReachable() {
        render(1.5f)
        compose.onNodeWithText("สร้างคำขอ SOS").performScrollTo().performClick()
        compose.onNodeWithText("ต้องการน้ำ / อาหาร", substring = false).performScrollTo().performClick()
        compose.onNodeWithTag("save-sos").performScrollTo().assertIsDisplayed().assertIsEnabled()
        screenshot("06-large-text")
        compose.onNodeWithTag("nav-3").performClick()
        compose.onNodeWithText("บันทึกโปรไฟล์").performScrollTo().assertIsDisplayed()
    }
}
