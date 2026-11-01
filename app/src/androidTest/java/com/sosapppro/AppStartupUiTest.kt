package com.sosapppro

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.platform.app.InstrumentationRegistry
import com.sosapppro.ui.AppStartupScreen
import com.sosapppro.ui.SosTheme
import com.sosapppro.data.ThemeMode
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

class AppStartupUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private fun screenshot(name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val folder = File(context.getExternalFilesDir(null), "startup").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test fun loadingWaitsForReadinessThenCompletesWithoutAnySosAction() {
        var ready by mutableStateOf(false)
        var theme by mutableStateOf(ThemeMode.LIGHT)
        val finished = AtomicInteger()
        compose.mainClock.autoAdvance = false
        compose.setContent { SosTheme(mode = theme) { AppStartupScreen(ready, null, {}, { finished.incrementAndGet() }) } }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithTag("app-startup").assertIsDisplayed()
        compose.onNodeWithText("กำลังเตรียมแอป…").assertIsDisplayed()
        compose.onNodeWithTag("home-sos-button").assertDoesNotExist()
        screenshot("loading")
        compose.runOnIdle { theme = ThemeMode.DARK }
        compose.mainClock.advanceTimeBy(800)
        screenshot("loading-dark")
        compose.mainClock.advanceTimeBy(10_000)
        assertEquals(0, finished.get())
        compose.runOnIdle { ready = true }
        compose.mainClock.advanceTimeBy(900)
        compose.waitForIdle()
        assertEquals(1, finished.get())
        compose.mainClock.advanceTimeBy(2_000)
        assertEquals(1, finished.get())
    }

    @Test fun failureOffersReachableRetryWithLargeTextAndReturnsToLoading() {
        var error by mutableStateOf<String?>("เปิดข้อมูลในเครื่องไม่ได้ กรุณาตรวจสอบพื้นที่เก็บข้อมูล แล้วลองอีกครั้ง")
        val retries = AtomicInteger()
        val finished = AtomicInteger()
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.8f)) {
                SosTheme { AppStartupScreen(false, error, { retries.incrementAndGet(); error = null }, { finished.incrementAndGet() }) }
            }
        }
        compose.onNodeWithTag("startup-retry").performScrollTo().assertIsDisplayed()
        screenshot("error-large-text")
        compose.onNodeWithTag("startup-retry").performClick()
        compose.onNodeWithTag("startup-retry").assertDoesNotExist()
        compose.onNodeWithText("กำลังเตรียมแอป…").performScrollTo().assertIsDisplayed()
        assertEquals(1, retries.get())
        assertEquals(0, finished.get())
    }
}
