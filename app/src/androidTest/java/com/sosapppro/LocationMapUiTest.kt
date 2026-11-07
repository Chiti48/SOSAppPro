package com.sosapppro

import android.content.Intent
import android.Manifest
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.sosapppro.data.Fix
import com.sosapppro.location.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.geojson.Point
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class LocationMapUiTest {
    @get:Rule val compose = createEmptyComposeRule()
    @get:Rule val permissions = GrantPermissionRule.grant(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    private fun findMap(view: View): MapView? = if (view is MapView) view else if (view is ViewGroup)
        (0 until view.childCount).firstNotNullOfOrNull { findMap(view.getChildAt(it)) } else null

    @Suppress("DEPRECATION")
    @Test fun bundledMapRendersOfflineAndFollowsSosAfterRecreation() {
        val app = ApplicationProvider.getApplicationContext<SOSApplication>()
        val store = OfflineMapStore(app)
        val bundled = store.installBundled()
        store.select(bundled)
        val session = runBlocking { app.graph.initialize() }
        val now = System.currentTimeMillis()
        val id = runBlocking { session.repository.dao.activeSos()?.let { session.repository.cancelSos(it.id) }; session.repository.saveSos("Offline map test", Fix(14.03556, 100.72635, 12f, now)) }
        val point = LocationPoint(id, 14.03556, 100.72635, 12f, now)
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        fun shell(command: String) { automation.executeShellCommand(command).use { android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes() } }
        val gps = app.getSystemService(LocationManager::class.java)
        shell("appops set ${app.packageName} android:mock_location allow")
        gps.addTestProvider(LocationManager.GPS_PROVIDER, false, true, false, false, true, true, true, 1, 1)
        gps.setTestProviderEnabled(LocationManager.GPS_PROVIDER, true)
        val intent = Intent(app, LocationMapActivity::class.java).putExtra("kind", "sos").putExtra("id", id)
            .putExtra("point", point.encode()).putExtra("workspace", session.id).putExtra("title", "แผนที่ทดสอบ • มทร.ธัญบุรี")
        val scenario = ActivityScenario.launch<LocationMapActivity>(intent)
        fun <T> onMap(action: (MapLibreMap, MapView) -> T): T {
            val latch = CountDownLatch(1); var result: T? = null
            scenario.onActivity { activity ->
                val view = findMap(activity.window.decorView)!!
                view.getMapAsync { map -> result = action(map, view); latch.countDown() }
            }
            check(latch.await(10, TimeUnit.SECONDS))
            @Suppress("UNCHECKED_CAST") return result as T
        }
        fun waitForTarget(latitude: Double) {
            compose.waitUntil(30_000) {
                onMap { map, view -> map.queryRenderedFeatures(RectF(0f,0f,view.width.toFloat(),view.height.toFloat()), "target-dot")
                    .any { feature -> (feature.geometry() as? Point)?.let { kotlin.math.abs(it.latitude()-latitude) < .00001 } == true } }
            }
        }
        try {
            waitForTarget(14.03556)
            gps.setTestProviderEnabled(LocationManager.GPS_PROVIDER, false)
            val gpsDisabled = "เปิดตำแหน่งของโทรศัพท์เพื่ออัปเดตจุดที่คุณอยู่"
            compose.waitUntil(10_000) { compose.onAllNodesWithText(gpsDisabled).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(gpsDisabled).assertIsDisplayed()
            gps.setTestProviderEnabled(LocationManager.GPS_PROVIDER, true)
            val initialZoom = onMap { map, _ -> map.cameraPosition.zoom }
            compose.onNodeWithContentDescription("ซูมเข้า").performClick()
            compose.waitUntil(5_000) { onMap { map, _ -> map.cameraPosition.zoom > initialZoom + 0.9 } }
            compose.onNodeWithContentDescription("ซูมออก").performClick()
            compose.waitUntil(5_000) { onMap { map, _ -> kotlin.math.abs(map.cameraPosition.zoom - initialZoom) < 0.1 } }
            compose.onNodeWithContentDescription("เลือกแผนที่ออฟไลน์").performClick()
            compose.onNodeWithText("นำเข้าไฟล์").assertIsDisplayed()
            compose.onNodeWithText("ปิด").performClick()
            compose.onNodeWithText("ดูพื้นที่แผนที่").performClick()
            compose.waitUntil(5_000) { onMap { map, _ -> map.cameraPosition.zoom < initialZoom - 2 } }
            compose.onNodeWithContentDescription("กลับไปที่หมุด").performClick()
            compose.waitUntil(5_000) { onMap { map, _ -> kotlin.math.abs(map.cameraPosition.zoom - initialZoom) < 0.1 } }
            gps.setTestProviderLocation(LocationManager.GPS_PROVIDER, Location(LocationManager.GPS_PROVIDER).apply {
                latitude = 14.035; longitude = 100.725; accuracy = 5f
                time = System.currentTimeMillis(); elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            })
            compose.waitUntil(10_000) {
                onMap { map, view ->
                    val viewport = RectF(0f,0f,view.width.toFloat(),view.height.toFloat())
                    map.queryRenderedFeatures(viewport, "own-dot").isNotEmpty() && map.queryRenderedFeatures(viewport, "direct-line").isNotEmpty()
                }
            }
            val packTitle = compose.onNodeWithText(bundled.name)
            packTitle.performClick()
            compose.onNodeWithText("เส้นประคือระยะตรง ไม่ใช่เส้นทางถนน").assertIsDisplayed()
            packTitle.performClick()
            compose.onNodeWithText("เส้นประคือระยะตรง ไม่ใช่เส้นทางถนน").assertIsNotDisplayed()
            // Verify actual raster colors, not just a successful style callback or a marker on an empty map.
            var bitmap: Bitmap? = null
            compose.waitUntil(30_000) {
                val done = CountDownLatch(1)
                onMap { map, _ -> map.snapshot { bitmap = it; done.countDown() } }
                check(done.await(10, TimeUnit.SECONDS))
                val b = bitmap!!
                var buildings = 0; var campus = 0; var directLine = 0
                for (x in 0 until b.width step 2) for (y in 0 until b.height step 2) {
                    val c = b.getPixel(x,y)
                    if (kotlin.math.abs(Color.red(c)-140)<8 && kotlin.math.abs(Color.green(c)-54)<8 && kotlin.math.abs(Color.blue(c)-85)<8) directLine++
                    if (kotlin.math.abs(Color.red(c)-214)<4 && kotlin.math.abs(Color.green(c)-200)<4 && kotlin.math.abs(Color.blue(c)-189)<4) buildings++
                    if (kotlin.math.abs(Color.red(c)-237)<4 && kotlin.math.abs(Color.green(c)-233)<4 && kotlin.math.abs(Color.blue(c)-221)<4) campus++
                }
                buildings > 30 && campus > 30 && directLine > 10
            }
            val output = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
                ?.let { File(it) } ?: File(app.getExternalFilesDir(null), "map-test")
            output.mkdirs()
            File(output, "offline-map-native.png").outputStream().use { bitmap!!.compress(Bitmap.CompressFormat.PNG,100,it) }
            InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()?.let { screenshot ->
                File(output, "offline-map-screen.png").outputStream().use { screenshot.compress(Bitmap.CompressFormat.PNG,100,it) }
            }
            runBlocking { session.repository.updateSosLocation(id, Fix(14.036,100.727,8f,System.currentTimeMillis())) }
            waitForTarget(14.036)
            compose.onNodeWithTag("map-coordinates").assertTextContains("14.03600", substring = true)
            scenario.recreate()
            waitForTarget(14.036)
            runBlocking { session.repository.updateSosLocation(id, Fix(13.75,100.5,8f,System.currentTimeMillis())) }
            compose.waitUntil(10_000) { compose.onAllNodesWithText("13.75000, 100.50000").fetchSemanticsNodes().isNotEmpty() }
            compose.onAllNodesWithText("หมุด SOS อยู่นอกพื้นที่แผนที่ที่เลือก").assertCountEquals(0)
            runBlocking { session.repository.updateSosLocation(id, Fix(14.5,100.5,8f,System.currentTimeMillis())) }
            compose.waitUntil(10_000) { compose.onAllNodesWithText("หมุด SOS อยู่นอกพื้นที่แผนที่ที่เลือก").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("ดูทั้งสองจุด").performClick()
            waitForTarget(14.5)
        } finally {
            scenario.close(); runBlocking { session.repository.cancelSos(id) }
            runCatching { gps.removeTestProvider(LocationManager.GPS_PROVIDER) }
            shell("appops set ${app.packageName} android:mock_location default")
        }
    }
}
