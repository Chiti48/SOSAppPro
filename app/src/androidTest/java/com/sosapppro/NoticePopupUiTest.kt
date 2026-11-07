package com.sosapppro

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.sosapppro.chat.ChatAttachments
import com.sosapppro.chat.ChatComposer
import com.sosapppro.data.ThemeMode
import com.sosapppro.ui.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

class NoticePopupUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val host = SnackbarHostState()
    private lateinit var scope: CoroutineScope
    private val actions = SosActions({}, {}, {}, {}, {}, { _, _ -> }, {}, {}, { _, _, _ -> }, {}, {})

    private fun render(chat: Boolean = false, largeDark: Boolean = false) {
        compose.activityRule.scenario.onActivity {
            it.setTurnScreenOn(true); it.setShowWhenLocked(true)
            it.window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        compose.setContent {
            scope = rememberCoroutineScope()
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, if (largeDark) 1.5f else 1f)) {
                SosTheme(mode = if (largeDark) ThemeMode.DARK else ThemeMode.LIGHT) {
                    SosAppScreen(null, emptyList(), emptyList(), emptyList(), false, false, false,
                        null, false, host, actions, initialTab = if (chat) 4 else 0,
                        chatConversationOpen = chat, chatContent = {
                            Column(Modifier.fillMaxSize()) {
                                Text("ห้องสนทนาทดสอบ", Modifier.padding(20.dp))
                                Spacer(Modifier.weight(1f))
                                ChatComposer("notice-test", remember { ChatAttachments(compose.activity, "notice-test") }, canAttach = true) { _, _ -> }
                            }
                        })
                }
            }
        }
    }

    private fun show(message: String = "เตรียมไฟล์แชตไม่ได้ • ตรวจสอบพื้นที่เก็บข้อมูล") {
        compose.runOnIdle { scope.launch { host.showSnackbar(message, withDismissAction = true, duration = SnackbarDuration.Indefinite) } }
        compose.onNodeWithTag("notice-popup").assertIsDisplayed()
    }

    private fun screenshot(name: String) {
        val output = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: return
        File(output, "$name.png").outputStream().use {
            InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test fun popupDoesNotMoveViewportNavigationOrSosActionAndDismisses() {
        render()
        val content = compose.onNodeWithTag("tab-content").fetchSemanticsNode().boundsInRoot
        val nav = compose.onNodeWithTag("nav-1").fetchSemanticsNode().boundsInRoot
        val sos = compose.onNodeWithTag("home-sos-button").fetchSemanticsNode().boundsInRoot
        show()
        assertEquals(content, compose.onNodeWithTag("tab-content").fetchSemanticsNode().boundsInRoot)
        assertEquals(nav, compose.onNodeWithTag("nav-1").fetchSemanticsNode().boundsInRoot)
        assertEquals(sos, compose.onNodeWithTag("home-sos-button").fetchSemanticsNode().boundsInRoot)
        screenshot("notice-home")
        compose.onNodeWithTag("notice-dismiss").performClick()
        compose.onNodeWithTag("notice-popup").assertDoesNotExist()
        assertEquals(content, compose.onNodeWithTag("tab-content").fetchSemanticsNode().boundsInRoot)
        show("บันทึก SOS ในเครื่องแล้ว กำลังหาตำแหน่งและส่งไปยังเครื่องใกล้เคียง")
        compose.onNodeWithTag("nav-1").performClick()
        compose.onNodeWithTag("nav-1").assertIsSelected()
        compose.onNodeWithTag("notice-popup").assertDoesNotExist()
    }

    @Test fun chatComposerStaysStillAndTypingContinuesWithKeyboardOpen() {
        render(chat = true)
        compose.onNodeWithTag("chat-input").performClick().performTextInput("กำลังพิมพ์")
        compose.activityRule.scenario.onActivity {
            androidx.core.view.WindowInsetsControllerCompat(it.window, it.window.decorView)
                .show(androidx.core.view.WindowInsetsCompat.Type.ime())
        }
        compose.waitForIdle()
        // Let the system IME finish its own resize before measuring the popup's effect.
        try {
            compose.waitUntil(5_000) {
                androidx.core.view.ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
                    ?.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()) == true
            }
        } finally {
            screenshot("notice-chat-keyboard-check")
        }
        compose.waitForIdle()
        val composer = compose.onNodeWithTag("chat-input").fetchSemanticsNode().boundsInRoot
        val send = compose.onNodeWithTag("chat-send").fetchSemanticsNode().boundsInRoot
        show()
        assertEquals(composer, compose.onNodeWithTag("chat-input").fetchSemanticsNode().boundsInRoot)
        assertEquals(send, compose.onNodeWithTag("chat-send").fetchSemanticsNode().boundsInRoot)
        compose.onNodeWithTag("chat-input").assertIsFocused().performTextInput("ต่อได้")
        compose.onNodeWithTag("chat-input").assertTextContains("กำลังพิมพ์ต่อได้")
        compose.onNodeWithTag("chat-send").assertIsDisplayed().assertIsEnabled()
        screenshot("notice-chat-keyboard")
        compose.onNodeWithTag("notice-dismiss").performClick()
        assertEquals(send, compose.onNodeWithTag("chat-send").fetchSemanticsNode().boundsInRoot)
    }

    @Test fun largeThaiTextAndDarkThemeKeepPopupDismissAndComposerReachable() {
        render(chat = true, largeDark = true)
        val composer = compose.onNodeWithTag("chat-input").fetchSemanticsNode().boundsInRoot
        show("เปิดเครือข่ายไม่ได้ • ตรวจสอบ Bluetooth, Wi-Fi และสิทธิ์แอป")
        compose.onNodeWithText("เปิดเครือข่ายไม่ได้ • ตรวจสอบ Bluetooth, Wi-Fi และสิทธิ์แอป").assertIsDisplayed()
        compose.onNodeWithTag("notice-dismiss").assertIsDisplayed()
        assertEquals(composer, compose.onNodeWithTag("chat-input").fetchSemanticsNode().boundsInRoot)
        assertTrue(compose.onNodeWithTag("notice-popup").fetchSemanticsNode().boundsInRoot.bottom < composer.top)
        screenshot("notice-chat-dark-large")
        compose.onNodeWithTag("notice-dismiss").performClick()
        compose.onNodeWithTag("chat-input").performTextInput("ยังพิมพ์ได้")
    }

    @Test fun feedbackExpiresAutomatically() {
        render()
        compose.runOnIdle { scope.launch { host.showSnackbar("บันทึกแล้ว", withDismissAction = true, duration = SnackbarDuration.Short) } }
        compose.onNodeWithTag("notice-popup").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(5_000)
        compose.onNodeWithTag("notice-popup").assertDoesNotExist()
    }
}
