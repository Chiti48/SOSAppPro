package com.sosapppro

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.sosapppro.data.AppPreferences
import kotlinx.coroutines.*
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File

class SettingsUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private fun screenshot(name: String) {
        val folder = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
            ?: compose.activity.getExternalFilesDir(null)!!.path
        File(folder, name).outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
    @Test fun displayPreferencePersistsAndSettingsReturnsToPreviousPage() {
        compose.activityRule.scenario.onActivity {
            it.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (Build.VERSION.SDK_INT >= 27) { it.setTurnScreenOn(true); it.setShowWhenLocked(true) }
        }
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("nav-3").fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
        compose.onNodeWithTag("nav-3").performClick()
        val graph = (compose.activity.application as SOSApplication).graph
        val previous = graph.preferences.receivedActiveOnly.value
        try {
            compose.onNodeWithTag("open-settings").performScrollTo().performClick()
            compose.onNodeWithText("เครือข่ายใกล้ตัว").performScrollTo().assertIsDisplayed()
            compose.onNodeWithContentDescription("ตั้งค่า Bluetooth").assertExists()
            compose.onNodeWithContentDescription("ตั้งค่า สิทธิ์ของแอป").assertExists()
            screenshot("settings-network.png")
            compose.onNodeWithTag("settings-active-only").performScrollTo().performClick()
            compose.waitUntil(10_000) { graph.preferences.receivedActiveOnly.value != previous }
            assertEquals(!previous, AppPreferences(compose.activity).receivedActiveOnly.value)
            compose.activityRule.scenario.recreate()
            compose.activityRule.scenario.onActivity {
                it.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                if (Build.VERSION.SDK_INT >= 27) { it.setTurnScreenOn(true); it.setShowWhenLocked(true) }
            }
            compose.waitUntil(15_000) { compose.onAllNodesWithTag("settings-back").fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
            compose.onNodeWithTag("settings-active-only").performScrollTo().let { if (previous) it.assertIsOff() else it.assertIsOn() }
            screenshot("settings-display.png")
            compose.onNodeWithText("ใช้งานออฟไลน์อย่างไร").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("SOSAppPro ${BuildConfig.VERSION_NAME}").performScrollTo().assertIsDisplayed()
            screenshot("settings-guide.png")
            compose.onNodeWithTag("settings-back").performClick()
            compose.onNodeWithTag("profile-page-overview").assertIsDisplayed()
            compose.onNodeWithTag("nav-0").performClick()
            compose.onNodeWithTag("received-active-filter").performScrollTo().let { if (previous) it.assertIsNotSelected() else it.assertIsSelected() }
        } finally {
            runBlocking(Dispatchers.IO) { graph.preferences.setReceivedActiveOnly(previous) }
        }
    }
}
