package com.sosapppro

import android.content.Intent
import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.sosapppro.data.Fix
import com.sosapppro.location.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class LocationMapUiTest {
    @get:Rule val compose = createEmptyComposeRule()
    private fun findWeb(view: View): WebView? = if (view is WebView) view else if (view is ViewGroup)
        (0 until view.childCount).firstNotNullOfOrNull { findWeb(view.getChildAt(it)) } else null
    @Test fun mapFollowsNewSosCoordinatesAndRendersRealOnlineWalkingRoute() {
        val app = ApplicationProvider.getApplicationContext<SOSApplication>()
        val session = runBlocking { app.graph.initialize() }
        val now = System.currentTimeMillis()
        val id = runBlocking { session.repository.dao.activeSos()?.let { session.repository.cancelSos(it.id) }; session.repository.saveSos("Map test", Fix(52.52, 13.405, 5f, now - 30_000)) }
        val point = LocationPoint(id, 52.52, 13.405, 5f, now - 30_000)
        val intent = Intent(app, LocationMapActivity::class.java).putExtra("kind", "sos").putExtra("id", id)
            .putExtra("point", point.encode()).putExtra("workspace", session.id).putExtra("title", "แผนที่ทดสอบ • Berlin")
        val scenario = ActivityScenario.launch<LocationMapActivity>(intent)
        fun js(script: String): String {
            val latch = CountDownLatch(1); var result = ""
            scenario.onActivity { activity ->
                val web = findWeb(activity.window.decorView)
                if (web == null) latch.countDown() else web.evaluateJavascript(script) { result = it; latch.countDown() }
            }
            check(latch.await(5, TimeUnit.SECONDS)); return result
        }
        fun waitFor(script: String, timeout: Long = 15_000) {
            val end = System.currentTimeMillis() + timeout
            while (System.currentTimeMillis() < end) {
                compose.waitForIdle()
                if (js(script) == "true") return
                Thread.sleep(200)
            }
            fail("Map condition failed: $script; state=" + js("JSON.stringify({ready:document.readyState,update:typeof window.updateLocation,point:typeof destination==='undefined'?null:destination.getLatLng(),size:map.getSize(),viewport:[innerWidth,innerHeight],rect:document.getElementById('map').getBoundingClientRect(),tiles:[...document.querySelectorAll('.leaflet-tile')].map(t=>[t.complete,t.naturalWidth]),body:document.body.innerText})"))
        }
        try {
            scenario.onActivity { it.setTurnScreenOn(true); it.setShowWhenLocked(true) }
            waitFor("typeof window.updateLocation === 'function' && Math.abs(destination.getLatLng().lat - 52.52) < 0.00001")
            runBlocking { session.repository.updateSosLocation(id, Fix(52.521, 13.406, 4f, now - 1000)) }
            waitFor("Math.abs(destination.getLatLng().lat - 52.521) < 0.00001")
            js("window.updateLocation({target:[52.521,13.406],own:[52.517037,13.38886],accuracy:4,stale:false,stopped:false,navigate:true,mode:'foot'});true")
            waitFor("road !== null && routePanel.innerText.includes('เส้นทางเดิน')", 25_000)
            js("window.centerLocations();true")
            waitFor("map.getSize().x > 200 && map.getSize().y > 200 && [...document.querySelectorAll('.leaflet-tile')].some(t => t.complete && t.naturalWidth > 0)", 25_000)
            waitFor("routePanel.getBoundingClientRect().top >= 0 && routePanel.getBoundingClientRect().bottom <= innerHeight && routePanel.getBoundingClientRect().height > 40")
            val rendered = CountDownLatch(1)
            scenario.onActivity { activity -> findWeb(activity.window.decorView)!!.postVisualStateCallback(1,
                object : WebView.VisualStateCallback() { override fun onComplete(requestId: Long) { rendered.countDown() } }) }
            assertTrue(rendered.await(5, TimeUnit.SECONDS))
            Thread.sleep(500)
            val output = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")!!
            File(output, "live-map-route.png").outputStream().use {
                InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            js("window.updateLocation({target:[52.521,13.406],own:null,accuracy:4,stale:true,stopped:false,navigate:true,mode:'foot'});true")
            waitFor("road === null && !map.hasLayer(you) && status.textContent.includes('ล้าสมัย')")
        } finally { scenario.close(); runBlocking { session.repository.cancelSos(id) } }
    }
}
