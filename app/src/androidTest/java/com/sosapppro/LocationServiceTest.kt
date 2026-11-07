package com.sosapppro

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.sosapppro.chat.DirectRoom
import com.sosapppro.location.decodeLocation
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Uses an Android test GPS provider: no real coordinates are collected or sent. */
class LocationServiceTest {
    @get:Rule val permissions = GrantPermissionRule.grant(Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.POST_NOTIFICATIONS)

    @Suppress("DEPRECATION")
    @Test fun locationContinuesInBackgroundAndNotificationActionStopsIt() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<SOSApplication>()
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        fun shell(command: String) { automation.executeShellCommand(command).use { android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes() } }
        val gps = app.getSystemService(LocationManager::class.java)
        val notifications = app.getSystemService(NotificationManager::class.java)
        val session = app.graph.initialize()
        val peer = "d".repeat(64)
        session.directChat.dao.saveRoom(DirectRoom(peer, "Synthetic GPS test", System.currentTimeMillis()))
        shell("appops set ${app.packageName} android:mock_location allow")
        var scenario: ActivityScenario<MainActivity>? = null
        try {
            gps.addTestProvider(LocationManager.GPS_PROVIDER, false, true, false, false, true, true, true, 1, 1)
            gps.setTestProviderEnabled(LocationManager.GPS_PROVIDER, true)
            scenario = ActivityScenario.launch(MainActivity::class.java)
            scenario.onActivity { session.liveLocation.start("nearby", peer) }
            withTimeout(15_000) { while (!session.liveLocation.running.value) delay(100) }
            fun fix(lat: Double) {
                gps.setTestProviderLocation(LocationManager.GPS_PROVIDER, Location(LocationManager.GPS_PROVIDER).apply {
                    latitude = lat; longitude = 13.405; accuracy = 5f
                    time = System.currentTimeMillis(); elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
                })
            }
            fix(52.52)
            withTimeout(10_000) { while (session.directChat.dao.pending(peer).none { decodeLocation(it.text)?.latitude == 52.52 }) delay(100) }
            assertTrue(notifications.activeNotifications.any { it.id == 30 && it.isOngoing })
            shell("input keyevent KEYCODE_HOME")
            shell("input keyevent KEYCODE_SLEEP")
            delay(16_000)
            fix(52.521)
            withTimeout(10_000) { while (session.directChat.dao.pending(peer).none { decodeLocation(it.text)?.latitude == 52.521 }) delay(100) }
            val notification = notifications.activeNotifications.single { it.id == 30 }.notification
            assertEquals("ยังแชร์ตำแหน่งเมื่อปิดหน้าจอ แตะ “หยุดแชร์” เพื่อจบการแชร์",
                notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())
            notification.actions.single { it.title.toString() == "หยุดแชร์" }.actionIntent.send()
            withTimeout(10_000) { while (session.liveLocation.target.value != null || notifications.activeNotifications.any { it.id == 30 }) delay(100) }
            withTimeout(10_000) { while (session.directChat.dao.pending(peer).none { decodeLocation(it.text)?.active == false }) delay(100) }
            assertFalse(session.liveLocation.running.value)
            val stopped = session.directChat.dao.pending(peer).single { decodeLocation(it.text) != null }
            fix(52.522); delay(1000)
            assertEquals(stopped.id, session.directChat.dao.pending(peer).single { decodeLocation(it.text) != null }.id)
        } finally {
            shell("input keyevent KEYCODE_WAKEUP")
            session.liveLocation.stop(); scenario?.close()
            runCatching { gps.removeTestProvider(LocationManager.GPS_PROVIDER) }
            shell("appops set ${app.packageName} android:mock_location default")
        }
    }
}
