package com.sosapppro

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.sosapppro.data.AppPreferences
import com.sosapppro.data.ThemeMode
import com.sosapppro.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID

class SettingsThemeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var darkAppearance = false
    private fun capture(name: String) {
        compose.waitForIdle()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val folder = File(context.getExternalFilesDir(null), "settings-review").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test fun selectingThemeUpdatesImmediatelyAndSurvivesPreferenceReopening() {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val storeName = "theme-test-${UUID.randomUUID()}"
        val context = object : ContextWrapper(base) {
            override fun getSharedPreferences(name: String, mode: Int) = base.getSharedPreferences(storeName, mode)
        }
        val preferences = AppPreferences(context)
        try {
            assertEquals(ThemeMode.SYSTEM, preferences.themeMode.value)
            compose.setContent {
                val mode by preferences.themeMode.collectAsState()
                SosTheme(mode = mode, onThemeChange = preferences::setThemeMode) {
                    val dark = LocalDarkAppearance.current
                    SideEffect { darkAppearance = dark }
                    Surface(Modifier.fillMaxSize(), color = Canvas) { SettingsScreen(DeviceStatus(), false, false,
                        0, 0, false, false, SettingsActions(), {}, {}, {}, {}) }
                }
            }
            compose.onNodeWithTag("theme-light").performClick().assertIsSelected()
            compose.runOnIdle { assertFalse(darkAppearance) }
            capture("01-settings-light")
            compose.onNodeWithTag("theme-dark").performClick().assertIsSelected()
            compose.runOnIdle { assertTrue(darkAppearance) }
            capture("02-settings-dark")
            assertEquals(ThemeMode.DARK, AppPreferences(context).themeMode.value)
            compose.onNodeWithTag("theme-system").performClick().assertIsSelected()
            assertEquals(ThemeMode.SYSTEM, AppPreferences(context).themeMode.value)
        } finally { base.deleteSharedPreferences(storeName) }
    }

    @Test fun systemThemeFollowsConfigurationAndExplicitChoiceOverridesIt() {
        val systemDark = mutableStateOf(false)
        val mode = mutableStateOf(ThemeMode.SYSTEM)
        compose.setContent {
            val config = Configuration(LocalConfiguration.current).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    if (systemDark.value) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            }
            CompositionLocalProvider(LocalConfiguration provides config) {
                SosTheme(mode = mode.value) {
                    val dark = LocalDarkAppearance.current
                    SideEffect { darkAppearance = dark }
                }
            }
        }
        compose.runOnIdle { assertFalse(darkAppearance); systemDark.value = true }
        compose.runOnIdle { assertTrue(darkAppearance); mode.value = ThemeMode.LIGHT }
        compose.runOnIdle { assertFalse(darkAppearance); systemDark.value = false; mode.value = ThemeMode.DARK }
        compose.runOnIdle { assertTrue(darkAppearance) }
    }

    @Test fun largeTextRetainsThemeChoicesSystemLinksAndToggles() {
        val mode = mutableStateOf(ThemeMode.DARK)
        var opened: SystemSetting? = null
        var activeOnly = false
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, 1.5f)) {
                SosTheme(mode = mode.value, onThemeChange = { mode.value = it }) {
                    Surface(Modifier.fillMaxSize(), color = Canvas) { SettingsScreen(DeviceStatus(), false, false,
                        0, 0, false, false, SettingsActions(system = { opened = it }, activeOnly = { activeOnly = it }), {}, {}, {}, {}) }
                }
            }
        }
        compose.onNodeWithTag("theme-system").performScrollTo().assertIsDisplayed().performClick().assertIsSelected()
        capture("03-settings-large-text")
        compose.onNodeWithTag("settings-active-only").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(activeOnly) }
        compose.onNodeWithContentDescription("ตั้งค่า การแจ้งเตือน").performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(SystemSetting.NOTIFICATIONS, opened) }
        compose.onNodeWithText("SOSAppPro ${BuildConfig.VERSION_NAME}").performScrollTo().assertIsDisplayed()
    }
}
