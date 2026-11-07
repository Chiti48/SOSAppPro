package com.sosapppro.location

import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.sources.GeoJsonSource
import kotlin.math.*

/** The style references only on-device tiles and GeoJSON; it has no network resources. */
class OfflineMapRenderer(private val map: MapLibreMap) {
    private var target: LocationPoint? = null
    private var own: LocationPoint? = null
    private var stale = false
    private var generation = 0
    private var centered = false
    private var focusZoom = STREET_ZOOM

    fun load(pack: OfflineMapPack, ready: () -> Unit) {
        focusZoom = STREET_ZOOM.coerceIn(pack.minZoom.toDouble(), pack.maxZoom.toDouble())
        val request = ++generation
        map.setStyle(Style.Builder().fromJson(styleJson(pack))) {
            if (request != generation) return@setStyle
            update(target, own, stale)
            ready()
        }
    }

    fun update(destination: LocationPoint?, currentOwn: LocationPoint?, isStale: Boolean) {
        target = destination; own = currentOwn; stale = isStale
        val p = destination ?: return
        val style = map.style ?: return
        fun source(id: String, geometry: JSONObject?) {
            val features = JSONArray()
            if (geometry != null) features.put(JSONObject().put("type", "Feature").put("properties", JSONObject()).put("geometry", geometry))
            style.getSourceAs<GeoJsonSource>(id)?.setGeoJson(JSONObject().put("type", "FeatureCollection").put("features", features).toString())
        }
        source("target", geometry("Point", coordinate(p)))
        source("own", currentOwn?.let { geometry("Point", coordinate(it)) })
        source("direct", currentOwn?.let { directGeometry(it, p) })
        source("accuracy", geometry("Polygon", JSONArray().put(accuracyRing(p))))
        val muted = isStale || !p.active
        style.getLayerAs<CircleLayer>("target-dot")?.setProperties(circleColor(if (muted) "#777277" else TARGET_COLOR))
        style.getLayerAs<CircleLayer>("target-halo")?.setProperties(circleColor(if (muted) "#AAA2A5" else "#DA607B"))
        if (!centered) {
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(p.latitude, p.longitude), focusZoom))
            centered = true
        }
    }

    fun center() {
        val p = target ?: return
        val o = own
        if (o == null || (abs(o.latitude - p.latitude) < 0.00001 && abs(o.longitude - p.longitude) < 0.00001))
            focus(p)
        else map.animateCamera(CameraUpdateFactory.newLatLngBounds(LatLngBounds.Builder()
            .include(LatLng(p.latitude, p.longitude)).include(LatLng(o.latitude, o.longitude)).build(), 80))
    }

    fun showArea(pack: OfflineMapPack) {
        val b = pack.bounds
        map.animateCamera(CameraUpdateFactory.newLatLngBounds(LatLngBounds.from(b[3], b[2], b[1], b[0]), 30))
    }

    fun zoomBy(steps: Double) = map.animateCamera(CameraUpdateFactory.zoomBy(steps))

    fun focus(point: LocationPoint) {
        map.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(point.latitude, point.longitude), focusZoom))
    }

    companion object {
        private const val STREET_ZOOM = 14.6
        private const val TARGET_COLOR = "#961F46"
        private fun coordinate(p: LocationPoint) = JSONArray().put(p.longitude).put(p.latitude)
        private fun geometry(type: String, coordinates: JSONArray) = JSONObject().put("type", type).put("coordinates", coordinates)
        private fun directGeometry(from: LocationPoint, to: LocationPoint): JSONObject {
            // Explicit segments avoid the dash-texture shader, which is invisible on some OpenGL drivers.
            val segments = JSONArray()
            val longitudeDelta = (to.longitude - from.longitude + 540) % 360 - 180
            fun at(fraction: Double) = JSONArray().put(from.longitude + longitudeDelta * fraction)
                .put(from.latitude + (to.latitude - from.latitude) * fraction)
            for (i in 0 until 24) segments.put(JSONArray().put(at(i / 24.0)).put(at((i + 0.55) / 24.0)))
            return geometry("MultiLineString", segments)
        }
        private fun accuracyRing(p: LocationPoint): JSONArray {
            val ring = JSONArray(); val lat = Math.toRadians(p.latitude); val lon = Math.toRadians(p.longitude)
            val distance = p.accuracy / 6371000.0
            for (i in 0..64) {
                val bearing = 2 * Math.PI * i / 64
                val y = asin(sin(lat) * cos(distance) + cos(lat) * sin(distance) * cos(bearing))
                val x = lon + atan2(sin(bearing) * sin(distance) * cos(lat), cos(distance) - sin(lat) * sin(y))
                ring.put(JSONArray().put(Math.toDegrees(x)).put(Math.toDegrees(y)))
            }
            return ring
        }

        fun styleJson(pack: OfflineMapPack): String {
            val raster = JSONObject().put("type", "raster").put("tiles", JSONArray().put("mbtiles://${pack.file.absolutePath}"))
                .put("tileSize", 256).put("minzoom", pack.minZoom).put("maxzoom", pack.maxZoom).put("bounds", JSONArray(pack.bounds))
            val sources = JSONObject().put("offline", raster)
            for (id in listOf("target", "own", "direct", "accuracy")) sources.put(id, JSONObject().put("type", "geojson")
                .put("data", JSONObject().put("type", "FeatureCollection").put("features", JSONArray())))
            val layers = JSONArray()
                .put(JSONObject("""{"id":"background","type":"background","paint":{"background-color":"#F5F0EA"}}"""))
                .put(JSONObject("""{"id":"offline-map","type":"raster","source":"offline","paint":{"raster-fade-duration":0}}"""))
                .put(JSONObject("""{"id":"accuracy-fill","type":"fill","source":"accuracy","paint":{"fill-color":"#AF7888","fill-opacity":0.10}}"""))
                .put(JSONObject("""{"id":"target-halo","type":"circle","source":"target","paint":{"circle-radius":37,"circle-color":"#DA607B","circle-opacity":0.17}}"""))
                .put(JSONObject("""{"id":"direct-line","type":"line","source":"direct","paint":{"line-color":"#8C3655","line-width":2}}"""))
            for ((id, color) in listOf("own" to "#1976D2", "target" to TARGET_COLOR)) layers.put(JSONObject()
                .put("id", "$id-dot").put("type", "circle").put("source", id)
                .put("paint", JSONObject().put("circle-radius", if (id == "target") 9 else 7).put("circle-color", color)
                    .put("circle-stroke-color", "#FFFFFF").put("circle-stroke-width", 3)))
            return JSONObject().put("version", 8).put("sources", sources).put("layers", layers).toString()
        }
    }
}
