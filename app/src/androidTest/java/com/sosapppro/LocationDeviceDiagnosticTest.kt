package com.sosapppro

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

/** Opt-in check on a connected device. Reads location through the UI; never sends an SOS. */
class LocationDeviceDiagnosticTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun latestLocationButtonFindsAFreshFix() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("verifyRealLocation") == "true")
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(20_000) {
                compose.onAllNodesWithTag("nav-1").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("nav-1").performClick()
            compose.waitUntil(55_000) {
                compose.onAllNodesWithText("แนบพิกัดล่าสุดแล้ว").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("ใช้พิกัดล่าสุด").performScrollTo().assertIsEnabled().performClick()
            compose.waitUntil(55_000) {
                compose.onAllNodesWithText("แนบพิกัดล่าสุดแล้ว").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("แนบพิกัดล่าสุดแล้ว").assertIsDisplayed()
        }
    }
}
