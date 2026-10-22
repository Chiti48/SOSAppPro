package com.sosapppro

import android.Manifest
import android.location.Location
import android.location.LocationManager
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.sosapppro.data.freshLocation
import com.sosapppro.data.usableFix
import kotlinx.coroutines.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Run on the emulator only: all provider fixes are synthetic and never sent as SOS. */
@Suppress("DEPRECATION", "MissingPermission")
class FreshLocationTest {
    @get:Rule val permissions = GrantPermissionRule.grant(
        Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    private val app = ApplicationProvider.getApplicationContext<SOSApplication>()
    private val manager = app.getSystemService(LocationManager::class.java)
    private val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, "fused")
    private var scenario: ActivityScenario<ComponentActivity>? = null

    private fun shell(command: String) {
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command).use {
            ParcelFileDescriptor.AutoCloseInputStream(it).readBytes()
        }
    }
    @Before fun setup() {
        check(android.os.Build.HARDWARE in listOf("ranchu", "goldfish"))
        shell("appops set ${app.packageName} android:mock_location allow")
        providers.forEach {
            manager.addTestProvider(it, false, false, false, false, true, true, true, 1, 1)
            manager.setTestProviderEnabled(it, true)
        }
        scenario = ActivityScenario.launch(ComponentActivity::class.java)
    }
    @After fun cleanup() {
        scenario?.close()
        providers.forEach { runCatching { manager.removeTestProvider(it) } }
        shell("appops set ${app.packageName} android:mock_location default")
    }
    private fun point(provider: String, age: Long = 0L) = Location(provider).apply {
        latitude = 52.52; longitude = 13.405; accuracy = 25f
        time = System.currentTimeMillis() - age
        elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos() - age * 1_000_000
    }
    private suspend fun publishUntilFinished(result: Deferred<*>, provider: String) {
        withTimeout(5_000) {
            while (!result.isCompleted) {
                manager.setTestProviderLocation(provider, point(provider))
                delay(150)
            }
        }
    }
    @Test fun networkFixWorksWhenGpsAndFusedAreUnavailable() = runBlocking {
        manager.setTestProviderEnabled("gps", false)
        manager.setTestProviderEnabled("fused", false)
        val result = async { withTimeout(5_000) { manager.freshLocation(notBefore = System.currentTimeMillis()) } }
        publishUntilFinished(result, "network")
        assertEquals(52.52, result.await()!!.latitude, 0.00001)
    }
    @Test fun staleGpsCallbackDoesNotEndTheSearchBeforeFreshFixArrives() = runBlocking {
        manager.setTestProviderEnabled("network", false)
        manager.setTestProviderEnabled("fused", false)
        val result = async { withTimeout(5_000) { manager.freshLocation() } }
        repeat(3) {
            manager.setTestProviderLocation("gps", point("gps", age = 60_000))
            delay(150)
        }
        assertFalse("An old callback must not finish the lookup", result.isCompleted)
        publishUntilFinished(result, "gps")
        assertNotNull(result.await())
    }
    @Test fun disablingGpsKeepsWaitingForNetwork() = runBlocking {
        manager.setTestProviderEnabled("fused", false)
        val result = async { withTimeout(5_000) { manager.freshLocation(notBefore = System.currentTimeMillis()) } }
        delay(200)
        manager.setTestProviderEnabled("gps", false)
        delay(200)
        assertFalse(result.isCompleted)
        publishUntilFinished(result, "network")
        assertNotNull(result.await())
    }
    @Test fun timeoutAllowsRetryAndNoEnabledProviderReturnsImmediately() = runBlocking {
        assertNull(withTimeoutOrNull(250) { manager.freshLocation(notBefore = System.currentTimeMillis()) })
        val retry = async { withTimeout(5_000) { manager.freshLocation(notBefore = System.currentTimeMillis()) } }
        publishUntilFinished(retry, "network")
        assertNotNull(retry.await())
        providers.forEach { manager.setTestProviderEnabled(it, false) }
        assertNull(withTimeout(1_000) { manager.freshLocation() })
    }
    @Test fun freshCacheCanBeUsedButOldOrInvalidFixCannot() = runBlocking {
        manager.setTestProviderEnabled("gps", false)
        manager.setTestProviderEnabled("fused", false)
        manager.setTestProviderLocation("network", point("network"))
        withTimeout(2_000) {
            while (manager.getLastKnownLocation("network")?.usableFix() == null) delay(50)
        }
        assertNotNull(withTimeout(1_000) { manager.freshLocation() })
        assertNull(point("gps", age = 60_000).usableFix())
        assertNull(point("gps", age = -60_000).usableFix())
        assertNull(point("gps").apply { removeAccuracy() }.usableFix())
        assertNull(point("gps").apply { elapsedRealtimeNanos -= 60_000_000_000L }.usableFix())
        assertNull(point("gps").usableFix(notBefore = System.currentTimeMillis() + 1_000))
    }
}
