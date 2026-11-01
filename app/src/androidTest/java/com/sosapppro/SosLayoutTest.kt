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
import com.sosapppro.data.MessageEntity
import com.sosapppro.domain.*
import kotlinx.serialization.encodeToString
import com.sosapppro.ui.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class SosLayoutTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val noActions = SosActions({}, {}, {}, {}, {}, { _, _ -> }, {}, {}, { _, _, _ -> }, {}, {})
    private fun render(fontScale: Float, ownedHistory: Boolean = false, themeMode: com.sosapppro.data.ThemeMode = com.sosapppro.data.ThemeMode.LIGHT,
        emptyInbox: Boolean = false) {
        compose.activityRule.scenario.onActivity {
            it.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            it.setTurnScreenOn(true)
            it.setShowWhenLocked(true)
        }
        val now = System.currentTimeMillis()
        val signer = DirectTestSigner()
        val body = SosBody(id = java.util.UUID.randomUUID().toString(), originNodeId = signer.nodeId,
            localUuid = java.util.UUID.randomUUID().toString(), authorName = "Hello World", text = "ช่วยด้วยยยย",
            revision = 2, createdAt = now, updatedAt = now, expiresAt = now + DAY_MS, active = false)
        val closed = MessageEntity(body.id, body.originNodeId, body.revision, wireJson.encodeToString(signer.sign(body)),
            ownedHistory, false, false, now, now, body.expiresAt, 7)
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
                SosTheme(mode = themeMode) {
                    SosAppScreen(
                        user = UserEntity(localUuid = "ui-preview-device", nodeId = "preview", displayName = "ธนกร", createdAt = 1, updatedAt = 1),
                        messages = if (emptyInbox) emptyList() else listOf(closed), outbox = listOf(OutboxEntity("preview", "USER", "preview", 1)), peers = emptyList(),
                        running = false, signedIn = false, busy = false, fix = null, locating = false,
                        snackbar = SnackbarHostState(), actions = noActions,
                    )
                }
            }
        }
    }
    @Test fun emptyReceivedSectionMatchesReferenceAndOffersBothFilters() {
        render(1f, emptyInbox = true)
        compose.onNodeWithTag("received-section").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("ยังไม่มีคำขอ SOS ใกล้ตัว").assertIsDisplayed()
        compose.onNodeWithTag("received-count").assertTextEquals("0 รายการ")
        compose.onNodeWithTag("received-all-filter").assertIsDisplayed().assertIsSelected()
        compose.onNodeWithTag("received-active-filter").assertIsDisplayed().assertIsNotSelected()
        screenshot("15-received-empty")
    }
    @Test fun emptyReceivedSectionSupportsDarkLargeThaiText() {
        render(1.8f, themeMode = com.sosapppro.data.ThemeMode.DARK, emptyInbox = true)
        compose.onNodeWithTag("received-all-filter").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("received-active-filter").performScrollTo().assertIsDisplayed().performClick().assertIsSelected()
        compose.onNodeWithText("ยังไม่มีคำขอ SOS ใกล้ตัว").performScrollTo().assertIsDisplayed()
        screenshot("16-received-empty-dark-large")
    }
    private fun screenshot(name: String) {
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val output = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
        val folder = (if (output != null) File(output) else File(context.getExternalFilesDir(null), "ui-review")).apply { mkdirs() }
        File(folder, "$name.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
    @Test fun darkThemeKeepsMainScreensAndSettingsUsable() {
        render(1f, themeMode = com.sosapppro.data.ThemeMode.DARK)
        compose.onNodeWithTag("home-sos-button").assertIsDisplayed()
        screenshot("11-home-dark")
        compose.onNodeWithTag("nav-1").performClick()
        screenshot("12-sos-dark")
        compose.onNodeWithTag("nav-3").performClick()
        screenshot("13-profile-dark")
        compose.onNodeWithTag("open-settings").performClick()
        compose.onNodeWithTag("theme-dark").assertIsSelected()
        screenshot("14-settings-dark")
    }
    @Test fun captureFourScreensAndVerifySuggestionsDoNotSubmit() {
        render(1f)
        compose.onNodeWithTag("home-sos-button").assertIsDisplayed()
        screenshot("01-home")
        compose.onNodeWithText("ปิดคำขอแล้ว").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("แชตกับ Hello World").performScrollTo().assertIsDisplayed()
        screenshot("08-closed-sos")
        compose.onNodeWithTag("nav-1").performClick()
        compose.onAllNodesWithText("ขอความช่วยเหลือ", substring = false).assertCountEquals(1)
        compose.onNodeWithContentDescription("ข้อมูลเพิ่มเติม: การส่ง SOS").performClick()
        compose.onNodeWithText("การเลือกประเภทเพียงอย่างเดียวจะยังไม่ส่งคำขอ", substring = true).assertIsDisplayed()
        compose.onNodeWithText("เข้าใจแล้ว").performClick()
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
        compose.onNodeWithContentDescription("แชตกับ Hello World").performScrollTo().assertIsDisplayed()
        screenshot("10-received-large-text")
        compose.onNodeWithTag("nav-1").performClick()
        compose.onNodeWithText("ต้องการน้ำ / อาหาร", substring = false).performScrollTo().performClick()
        compose.onNodeWithTag("save-sos").performScrollTo().assertIsDisplayed().assertIsEnabled()
        screenshot("06-large-text")
        compose.onNodeWithTag("nav-3").performClick()
        compose.onNodeWithTag("profile-edit").performScrollTo().performClick()
        compose.onNodeWithText("บันทึกโปรไฟล์แล้ว").performScrollTo().assertIsDisplayed().assertIsNotEnabled()
        compose.onNodeWithTag("open-settings").performScrollTo().performClick()
        compose.onNodeWithTag("settings-active-only").performScrollTo().assertIsDisplayed()
        screenshot("07-settings-large-text")
        compose.onNodeWithContentDescription("ตั้งค่า การแจ้งเตือน").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("SOSAppPro ${BuildConfig.VERSION_NAME}").performScrollTo().assertIsDisplayed()
    }

    @Test fun closedRequestsOnlyAppearInHistoryAndSosTabDoesNotSubmit() {
        render(1f, ownedHistory = true)
        compose.onNodeWithTag("nav-1").performClick()
        compose.onNodeWithText("ปิดคำขอแล้ว").assertDoesNotExist()
        compose.onNodeWithTag("sos-history-1").performScrollTo().performClick()
        compose.onNodeWithText("ปิดคำขอแล้ว").performScrollTo().assertIsDisplayed()
        screenshot("09-sos-history")
        compose.onNodeWithTag("sos-history-0").performScrollTo().performClick()
        compose.onNodeWithText("ปิดคำขอแล้ว").assertDoesNotExist()
        compose.onNodeWithTag("save-sos").performScrollTo().assertIsNotEnabled()
    }
}
