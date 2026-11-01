package com.sosapppro

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.sosapppro.data.ThemeMode
import com.sosapppro.relay.NearbyNode
import com.sosapppro.ui.NearbyRescuersSection
import com.sosapppro.ui.SosTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File

class NearbyRescuerCardUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun capture(name: String, node: SemanticsNodeInteraction = compose.onRoot()) {
        val folder = File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),
            "nearby-rescuers-review").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use {
            node.captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test fun searchAndLatestFilterFollowExpiryAndKeepMatchingChatTarget() {
        val fresh = NearbyNode("a", "อาสา Milk", true, 1, 100L, 200L, "", "", 7)
        val stale = fresh.copy(nodeId = "b", name = "มอสซี่", expiresAt = 100L)
        var helpers by mutableStateOf(emptyList<NearbyNode>())
        var now by mutableLongStateOf(100L)
        val opened = mutableListOf<String>()
        compose.setContent {
            SosTheme(mode = ThemeMode.LIGHT) {
                var search by remember { mutableStateOf("") }
                var latest by remember { mutableStateOf(false) }
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
                    NearbyRescuersSection(helpers, now, search, { search = it }, latest, { latest = it }) { opened += it }
                }
            }
        }
        compose.onNodeWithText("ยังไม่มีผู้ช่วยเหลือใกล้ตัว").assertIsDisplayed()
        compose.onNodeWithTag("rescuer-all-filter").assertIsSelected()
        capture("empty-light", compose.onNodeWithTag("rescuer-section"))
        compose.runOnIdle { helpers = listOf(fresh, stale) }
        compose.onNodeWithTag("rescuer-count").assertTextEquals("1 สถานะล่าสุด")
        val search = compose.onNodeWithTag("rescuer-search")
        val latest = compose.onNodeWithTag("rescuer-active-filter")
        val all = compose.onNodeWithTag("rescuer-all-filter")
        search.performTextReplacement("  MILK  ")
        compose.onNodeWithTag("rescuer-chat-a").assertExists()
        compose.onNodeWithTag("rescuer-chat-b").assertDoesNotExist()
        latest.performClick().assertIsSelected()
        compose.onNodeWithTag("rescuer-count").assertTextEquals("1 สถานะล่าสุด")
        search.performTextReplacement("มอส")
        compose.onNodeWithText("ยังไม่มีผู้ช่วยเหลือที่มีสถานะล่าสุด").assertExists()
        compose.onNodeWithTag("rescuer-count").assertTextEquals("0 สถานะล่าสุด")
        all.performClick().assertIsSelected()
        compose.onNodeWithTag("rescuer-chat-b").performClick()
        assertEquals(listOf("b"), opened)
        search.performTextReplacement("missing")
        compose.onNodeWithText("ไม่พบผู้ช่วยเหลือที่ตรงกับคำค้นหา").assertExists()
        compose.onNodeWithTag("rescuer-clear-search").performClick()
        latest.performClick()
        compose.onNodeWithTag("rescuer-chat-a").assertExists()
        compose.runOnIdle { now = fresh.expiresAt }
        compose.onNodeWithTag("rescuer-chat-a").assertDoesNotExist()
        compose.onNodeWithTag("rescuer-count").assertTextEquals("0 สถานะล่าสุด")
        all.performClick()
        compose.onNodeWithTag("rescuer-chat-a").assertExists()
        compose.onNodeWithTag("rescuer-chat-b").assertExists()
    }

    @Test fun wholeCardOpensCorrectHelperIncludingStaleStatusAndLargeText() {
        val now = System.currentTimeMillis()
        val helpers = listOf(
            NearbyNode("fresh", "อาสากู้ภัยชุมชนคลองหก ทีมประสานงาน", true, 1, now, now + 300_000, "", "", 7),
            NearbyNode("stale", "ผู้ช่วยเหลือสถานะเก่า", true, 1, now - 600_000, now - 1, "", "", 7),
        )
        val opened = mutableListOf<String>()
        var darkLarge by mutableStateOf(false)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, if (darkLarge) 1.8f else 1f)) {
                SosTheme(mode = if (darkLarge) ThemeMode.DARK else ThemeMode.LIGHT) {
                    androidx.compose.material3.Surface {
                        Column(Modifier.width(360.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            var search by remember { mutableStateOf("") }
                            var latest by remember { mutableStateOf(false) }
                            NearbyRescuersSection(helpers, now, search, { search = it }, latest, { latest = it }) { opened += it }
                        }
                    }
                }
            }
        }
        capture("helpers-light")
        compose.onNodeWithTag("rescuer-chat-fresh").assertHasClickAction()
            .performTouchInput { click(Offset(width / 2f, 28f)) }
        assertEquals(listOf("fresh"), opened)
        compose.runOnIdle { darkLarge = true }
        compose.onNodeWithText(helpers[0].name).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("rescuer-chat-stale").performScrollTo().assertHasClickAction()
            .performTouchInput { click(Offset(width / 2f, 28f)) }
        compose.onNodeWithText("สถานะเก่า • ยังไม่ทราบว่าพร้อมช่วยเหลือหรือไม่").assertIsDisplayed()
        capture("helpers-dark-large")
        assertEquals(listOf("fresh", "stale"), opened)
    }
}
