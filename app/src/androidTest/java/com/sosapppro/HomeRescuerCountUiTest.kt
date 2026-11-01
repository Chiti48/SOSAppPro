package com.sosapppro

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.collectAsState
import androidx.room.Room
import androidx.room.withTransaction
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.sosapppro.data.UserEntity
import com.sosapppro.data.SosDatabase
import com.sosapppro.relay.NearbyNode
import com.sosapppro.ui.*
import org.junit.Rule
import org.junit.Test
import org.junit.After
import kotlinx.coroutines.runBlocking
import java.io.File

class HomeRescuerCountUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val actions = SosActions({}, {}, {}, {}, {}, { _, _ -> }, {}, {}, { _, _, _ -> }, {}, {})
    private val db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, SosDatabase::class.java).build()
    @After fun closeDatabase() = db.close()

    @Test fun countsFreshRescueDevicesAndUpdatesWhenModeNetworkOrExpiryChanges() {
        val now = System.currentTimeMillis()
        fun node(id: String, available: Boolean = true, expiresAt: Long = now + 300_000) =
            NearbyNode(id, id, available, 1, now, expiresAt, "", "", 7)
        val dao = db.nearbyDao()
        runBlocking { db.withTransaction {
            for (entry in listOf(node("local"), node("direct"), node("relayed"), node("expired", expiresAt = now - 1))) dao.save(entry)
            // More recent non-rescuers can fill the device list without displacing a valid rescue announcement.
            repeat(200) { dao.save(node("off-$it", available = false).copy(issuedAt = now + 1)) }
        } }
        val expiries = dao.observeRescuerExpiries("local")
        val running = mutableStateOf(true)
        val user = UserEntity(localUuid = "local", nodeId = "local", displayName = "Posade",
            rescuer = true, createdAt = now, updatedAt = now)
        compose.setContent { SosTheme {
            SosAppScreen(user, emptyList(), emptyList(), emptyList(), running.value, false, false,
                null, false, SnackbarHostState(), actions, rescuerExpiries = expiries.collectAsState(emptyList()).value,
                connectedNodeIds = setOf("direct"))
        } }
        val badge = compose.onNodeWithTag("home-rescuer-count")
        fun awaitCount(count: Int) = compose.waitUntil(15_000) {
            compose.onAllNodesWithContentDescription("เครื่องใกล้ตัวที่เปิดโหมดกู้ภัย $count เครื่อง").fetchSemanticsNodes().isNotEmpty()
        }
        awaitCount(2)
        badge.assertIsDisplayed().assertContentDescriptionEquals("เครื่องใกล้ตัวที่เปิดโหมดกู้ภัย 2 เครื่อง")
        compose.onNodeWithText("Posade").assertIsDisplayed()
        compose.onNodeWithText("สวัสดี", substring = true).assertDoesNotExist()
        compose.onNodeWithTag("open-settings").assertDoesNotExist()
        val folder = File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),
            "home-rescuer-review").apply { mkdirs() }
        File(folder, "home-count.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        runBlocking { dao.save(node("direct", available = false)) }
        awaitCount(1)
        compose.runOnIdle { running.value = false }
        badge.assertContentDescriptionEquals("เครื่องใกล้ตัวที่เปิดโหมดกู้ภัย 0 เครื่อง")
        runBlocking { dao.save(node("relayed", expiresAt = System.currentTimeMillis() + 6_000)) }
        compose.runOnIdle { running.value = true }
        awaitCount(1)
        awaitCount(0)
        compose.onNodeWithTag("nav-3").performClick()
        compose.onNodeWithTag("open-settings").performClick()
        compose.onNodeWithTag("settings-back").assertIsDisplayed().performClick()
        compose.onNodeWithTag("profile-page-overview").assertIsDisplayed()
    }
}
