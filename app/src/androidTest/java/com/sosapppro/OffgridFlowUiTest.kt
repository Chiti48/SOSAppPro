package com.sosapppro

import android.Manifest
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.SystemClock
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.sosapppro.domain.*
import com.sosapppro.relay.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class OffgridFlowUiTest {
    @get:Rule val permissions = GrantPermissionRule.grant(*(listOf(Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION) +
        (if (Build.VERSION.SDK_INT >= 31) listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE) else emptyList()) +
        (if (Build.VERSION.SDK_INT >= 33) listOf(Manifest.permission.NEARBY_WIFI_DEVICES, Manifest.permission.POST_NOTIFICATIONS) else emptyList())).toTypedArray())
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private fun ready() {
        compose.activityRule.scenario.onActivity { it.setTurnScreenOn(true); it.setShowWhenLocked(true) }
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("nav-0").fetchSemanticsNodes().isNotEmpty() }
    }
    @Test fun signedHelperPresenceOpensCorrectNearbyChatAndStaleStatusIsVisible() {
        ready()
        val session = (compose.activity.application as SOSApplication).graph.session
        val signer = DirectTestSigner(); val staleSigner = DirectTestSigner(); val now = System.currentTimeMillis()
        fun announcement(key: DirectTestSigner, name: String, issued: Long): PresencePacket {
            val body = PresenceBody(key.nodeId, name, true, 1, issued, issued + PRESENCE_LIFETIME)
            return PresencePacket(body = body, publicKey = key.encodedPublicKey, signature = key.signBytes(body.bytes()))
        }
        runBlocking {
            session.presence.receive(announcement(signer, "ผู้ช่วยทดสอบ", now))
            session.presence.receive(announcement(staleSigner, "ผู้ช่วยสถานะเก่า", now - PRESENCE_LIFETIME + 1000))
        }
        compose.onNodeWithTag("nav-0").performClick()
        compose.onNodeWithTag("rescuer-chat-${signer.nodeId}").performScrollTo().assertIsDisplayed()
        assertTrue(compose.onAllNodesWithText("พร้อมช่วยเหลือ • ประกาศตนเอง").fetchSemanticsNodes().isNotEmpty())
        compose.waitUntil(10_000) { compose.onAllNodesWithText("สถานะเก่า • ยังไม่ทราบว่าพร้อมช่วยเหลือหรือไม่").fetchSemanticsNodes().isNotEmpty() }
        val helperCard = compose.onNodeWithTag("rescuer-chat-${signer.nodeId}").performScrollTo().assertHasClickAction()
        val folder = java.io.File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),
            "startup-card-review").apply { mkdirs() }
        java.io.File(folder, "nearby-rescuers.png").outputStream().use {
            InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
                .compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        // Tap the card body, away from its footer, and verify the actual room belongs to this helper.
        helperCard.performTouchInput { click(androidx.compose.ui.geometry.Offset(width / 2f, 28f)) }
        compose.onNodeWithTag("direct-input").assertIsDisplayed()
        assertNotNull(runBlocking { session.directChat.dao.room(signer.nodeId) })
        assertNull(runBlocking { session.directChat.dao.room(staleSigner.nodeId) })
    }
    @Test fun oneSosActionSavesImmediatelyAndAttachesGpsWithoutLocationButton() = verifySosWithGps(quick = false)
    @Test fun quickHoldSendsUrgentTextWithFreshGpsAndSecondHoldCloses() = verifySosWithGps(quick = true)
    @Test fun quickHoldStillSavesAndClosesWhenGpsIsDisabled() = verifySosWithGps(quick = true, gpsEnabled = false)

    @Suppress("DEPRECATION")
    private fun verifySosWithGps(quick: Boolean, gpsEnabled: Boolean = true) {
        ready()
        val app = compose.activity.application as SOSApplication
        val graph = app.graph
        runBlocking {
            graph.repository.dao.activeSos()?.let { graph.repository.cancelSos(it.id) }
            graph.signOut(); graph.repository.saveProfile("SOS flow test", false)
        }
        val session = graph.session
        val gps = app.getSystemService(LocationManager::class.java)
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        fun shell(command: String) { automation.executeShellCommand(command).use { android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes() } }
        shell("appops set ${app.packageName} android:mock_location allow")
        try {
            gps.addTestProvider(LocationManager.GPS_PROVIDER, false, true, false, false, true, true, true, 1, 1)
            gps.setTestProviderEnabled(LocationManager.GPS_PROVIDER, gpsEnabled)
            fun publish(lat: Double) = gps.setTestProviderLocation(LocationManager.GPS_PROVIDER, Location(LocationManager.GPS_PROVIDER).apply {
                latitude = lat; longitude = 13.405; accuracy = 5f; time = System.currentTimeMillis()
                elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            })
            if (gpsEnabled) publish(52.52)
            if (quick) {
                compose.onNodeWithTag("nav-0").performClick()
                compose.onNodeWithTag("home-sos-button").performScrollTo().performTouchInput { down(center) }
                SystemClock.sleep(2_500)
                assertNull(runBlocking { session.repository.dao.activeSos() })
            } else {
                compose.onNodeWithTag("nav-1").performClick()
                compose.onNodeWithTag("sos-message").performScrollTo().performTextReplacement("ทดสอบ SOS กดครั้งเดียว")
                compose.activityRule.scenario.onActivity { activity ->
                    activity.currentFocus?.let { view -> activity.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                        .hideSoftInputFromWindow(view.windowToken, 0) }
                }
                compose.waitForIdle()
                compose.onNodeWithTag("save-sos").performScrollTo().assertIsEnabled().performClick()
            }
            try { compose.waitUntil(10_000) { runBlocking { session.repository.dao.activeSos() != null } } }
            catch (failure: Throwable) { compose.onRoot().printToLog("OFFGRID_SOS_FAILURE"); throw failure }
            if (quick) compose.onNodeWithTag("home-sos-button").performTouchInput { up() }
            if (gpsEnabled) compose.waitUntil(15_000) {
                publish(52.521)
                runBlocking { session.repository.dao.activeSos()?.signed()?.body?.latitude == 52.521 }
            }
            val message = runBlocking { session.repository.dao.activeSos()!! }
            assertEquals(if (quick) "ขอความช่วยเหลือด่วน" else "ทดสอบ SOS กดครั้งเดียว", message.signed().body.text)
            assertEquals(0, message.peerAckRevision.toInt())
            assertNotNull(runBlocking { session.repository.dao.outbox("MESSAGE:${message.id}") })
            if (quick) {
                val button = compose.onNodeWithTag("home-sos-button").performScrollTo().assertIsEnabled()
                button.performTouchInput { down(center) }
                SystemClock.sleep(2_500)
                assertNotNull(runBlocking { session.repository.dao.activeSos() })
                compose.waitUntil(5_000) { runBlocking { session.repository.dao.activeSos() == null } }
                button.performTouchInput { up() }
                assertFalse(runBlocking { session.repository.dao.message(message.id)!!.active })
                assertNotNull(runBlocking { session.repository.dao.outbox("MESSAGE:${message.id}") })
            }
        } finally {
            runBlocking { session.repository.dao.activeSos()?.let { session.repository.cancelSos(it.id) } }
            app.stopService(Intent(app, RelayService::class.java))
            runCatching { gps.removeTestProvider(LocationManager.GPS_PROVIDER) }
            shell("appops set ${app.packageName} android:mock_location default")
        }
    }
}
