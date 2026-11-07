package com.sosapppro.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.*
import android.content.pm.PackageManager
import android.location.*
import android.net.Uri
import android.os.*
import android.provider.Settings
import org.maplibre.android.MapLibre
import org.maplibre.android.maps.MapView
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.sosapppro.SOSApplication
import com.sosapppro.LocalSession
import com.sosapppro.ui.SosTheme
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import java.text.SimpleDateFormat
import java.util.*

private const val GPS_DISABLED_NOTICE = "เปิดตำแหน่งของโทรศัพท์เพื่ออัปเดตจุดที่คุณอยู่"

fun openLocationMap(context: Context, kind: String, id: String, sender: String, point: LocationPoint, title: String) {
    val graph = (context.applicationContext as SOSApplication).graph
    context.startActivity(Intent(context, LocationMapActivity::class.java).putExtra("kind", kind).putExtra("id", id)
        .putExtra("sender", sender).putExtra("point", point.encode()).putExtra("title", title).putExtra("workspace", graph.session.id))
}

class LocationMapActivity : ComponentActivity() {
    private val graph get() = (application as SOSApplication).graph
    private var selected: LocalSession? = null
    private var point by mutableStateOf<LocationPoint?>(null)
    private var own by mutableStateOf<LocationPoint?>(null)
    private var notice by mutableStateOf("")
    private var watch: Job? = null
    private var mapView: MapView? = null
    private var renderer: OfflineMapRenderer? = null
    private val mapStore by lazy { OfflineMapStore(this) }
    private var pack by mutableStateOf<OfflineMapPack?>(null)
    private var packs by mutableStateOf<List<OfflineMapPack>>(emptyList())
    private var mapReady by mutableStateOf(false)
    private var busy by mutableStateOf(false)
    private var mapNotice by mutableStateOf("")
    private var camera by mutableStateOf(Triple(14.03556, 100.72635, 16.0))
    private val importMap = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) lifecycleScope.launch {
            busy = true
            try {
                val imported = withContext(Dispatchers.IO) { mapStore.import(uri) }
                activate(imported)
                packs = withContext(Dispatchers.IO) { mapStore.packs() }
                mapNotice = "นำเข้าแผนที่แล้ว"
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                mapNotice = "นำเข้าไม่สำเร็จ: ${e.message.orEmpty().take(160)}"
            } finally { busy = false }
        }
    }

    private fun activate(value: OfflineMapPack) {
        pack = value; mapStore.select(value); mapReady = false
        renderer?.load(value) { mapReady = true }
    }
    private val gps by lazy { getSystemService(LocationManager::class.java) }
    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            val p = LocationPoint(UUID.randomUUID().toString(), location.latitude, location.longitude, location.accuracy, location.time)
            if (p.valid() && !p.stale(System.currentTimeMillis())) own = p
        }
        override fun onProviderEnabled(provider: String) { notice = "" }
        override fun onProviderDisabled(provider: String) { notice = GPS_DISABLED_NOTICE; own = null }
        @Deprecated("Legacy") override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    }
    private val permission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (it[Manifest.permission.ACCESS_FINE_LOCATION] == true) startGps() else notice = "รอสิทธิ์ GPS"
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        point = decodeLocation(intent.getStringExtra("point").orEmpty())
        if (point == null) { finish(); return }
        MapLibre.getInstance(this)
        mapView = MapView(this).apply {
            onCreate(savedInstanceState)
            addOnDidFailLoadingMapListener { mapNotice = "เปิดแผนที่ไม่สำเร็จ กรุณาเลือกหรือนำเข้าแผนที่ใหม่" }
            getMapAsync { map ->
                renderer = OfflineMapRenderer(map)
                map.uiSettings.isAttributionEnabled = false // Attribution is shown in the Compose panel.
                map.uiSettings.isLogoEnabled = false
                map.uiSettings.compassGravity = android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL
                map.uiSettings.setCompassMargins(0, 0, 0, (24 * resources.displayMetrics.density).toInt())
                map.addOnCameraIdleListener {
                    val position = map.cameraPosition
                    position.target?.let { camera = Triple(it.latitude, it.longitude, position.zoom) }
                }
                pack?.let { renderer?.load(it) { mapReady = true } }
            }
        }
        lifecycleScope.launch {
            busy = true
            try {
                val initial = withContext(Dispatchers.IO) { mapStore.selected() }
                packs = withContext(Dispatchers.IO) { mapStore.packs() }
                activate(initial)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                mapNotice = "เปิดแผนที่ไม่ได้: ${e.message.orEmpty().take(160)}"
            } finally { busy = false }
        }
        setContent { val themeMode by graph.preferences.themeMode.collectAsState(); SosTheme(mode = themeMode) { MapScreen() } }
    }
    override fun onStart() {
        super.onStart()
        mapView?.onStart()
        watch = lifecycleScope.launch {
            val s = withContext(Dispatchers.IO) { graph.initialize() }
            if (s.id != intent.getStringExtra("workspace")) { finish(); return@launch }
            selected = s; s.chat.retain("map")
            val id = intent.getStringExtra("id").orEmpty()
            val sender = intent.getStringExtra("sender").orEmpty()
            val token = point!!.session
            when (intent.getStringExtra("kind")) {
                "sos" -> s.repository.messages.collectLatest { list ->
                    val body = list.firstOrNull { it.id == id }?.signed()?.body ?: return@collectLatest
                    if (body.latitude != null && body.longitude != null && body.capturedAt != null)
                        point = LocationPoint(token, body.latitude, body.longitude, body.accuracy ?: 0f, body.capturedAt, body.revision, active = body.active)
                }
                "cloud" -> s.ownerUid?.let { uid -> s.chat.dao.messages(uid).collectLatest { list ->
                    list.filter { it.roomId == id && it.senderUid == sender }.mapNotNull { decodeLocation(it.text) }
                        .filter { it.session == token }.maxByOrNull { it.sequence }?.let { if (it.sequence >= point!!.sequence) point = it }
                } }
                "nearby" -> s.directChat.dao.messages(id).collectLatest { list ->
                    list.filter { (if (it.mine) s.directChat.nodeId else it.peerNodeId) == sender }.mapNotNull { decodeLocation(it.text) }
                        .filter { it.session == token }.maxByOrNull { it.sequence }?.let { if (it.sequence >= point!!.sequence) point = it }
                }
            }
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) startGps()
    }
    @SuppressLint("MissingPermission") private fun startGps() {
        try {
            gps.requestLocationUpdates(LocationManager.GPS_PROVIDER, 3000L, 2f, listener, Looper.getMainLooper())
            notice = if (gps.isProviderEnabled(LocationManager.GPS_PROVIDER)) "" else GPS_DISABLED_NOTICE
        } catch (_: Exception) { notice = "ยังหาตำแหน่งไม่ได้ กรุณาตรวจว่าอนุญาตให้แอปใช้ตำแหน่งแล้ว" }
    }

    private fun showMyLocation(current: LocationPoint?) {
        when {
            current != null -> renderer?.focus(current)
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED ->
                permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            !gps.isProviderEnabled(LocationManager.GPS_PROVIDER) -> startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            else -> startGps()
        }
    }
    override fun onStop() {
        runCatching { gps.removeUpdates(listener) }; watch?.cancel(); selected?.chat?.release("map")
        mapView?.onStop()
        super.onStop()
    }

    override fun onResume() { super.onResume(); mapView?.onResume() }
    override fun onPause() { mapView?.onPause(); super.onPause() }
    override fun onDestroy() { mapView?.onDestroy(); mapView = null; renderer = null; super.onDestroy() }
    override fun onLowMemory() { super.onLowMemory(); mapView?.onLowMemory() }
    override fun onSaveInstanceState(outState: Bundle) { super.onSaveInstanceState(outState); mapView?.onSaveInstanceState(outState) }

    @Composable private fun MapScreen() {
        val destination = point ?: return
        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        var chooseMap by remember { mutableStateOf(false) }
        var coverage by remember { mutableStateOf("") }
        LaunchedEffect(Unit) { while (isActive) { delay(5000); now = System.currentTimeMillis() } }
        val currentOwn = own?.takeUnless { it.stale(now) }
        LaunchedEffect(mapReady, destination, currentOwn, now) {
            if (mapReady) renderer?.update(destination, currentOwn, destination.stale(now))
        }
        LaunchedEffect(pack, camera, destination.latitude, destination.longitude) {
            val selected = pack ?: return@LaunchedEffect
            coverage = withContext(Dispatchers.IO) {
                when {
                    !selected.contains(destination.latitude, destination.longitude) -> "หมุด SOS อยู่นอกพื้นที่แผนที่ที่เลือก"
                    camera.third < selected.minZoom -> "ซูมเข้าเพื่อดูรายละเอียดแผนที่ที่บันทึกไว้"
                    !runCatching { selected.hasTile(camera.first, camera.second, camera.third) }.getOrDefault(false) -> "บริเวณที่ดูไม่มีภาพแผนที่ • หมุดยังแสดงพิกัดได้"
                    camera.third > selected.maxZoom -> "ซูมเกินรายละเอียดที่บันทึกไว้ • ภาพอาจไม่คมชัด"
                    else -> ""
                }
            }
        }
        LocationMapLayout(
            title = intent.getStringExtra("title").orEmpty(), destination = destination, now = now,
            own = currentOwn, gpsStatus = notice.ifBlank { "รอ GPS" }, pack = pack,
            busy = busy, ready = mapReady, coverage = coverage, mapNotice = mapNotice,
            onBack = { finish() }, onFit = { renderer?.center() }, onFocus = { renderer?.focus(destination) },
            onZoom = { renderer?.zoomBy(it) }, onMyLocation = { showMyLocation(currentOwn) },
            onShowArea = { pack?.let { renderer?.showArea(it) } }, onManage = { chooseMap = true },
            onCredit = { runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.openstreetmap.org/copyright"))) } },
        ) { modifier -> AndroidView(factory = { mapView!! }, modifier = modifier) }
        if (chooseMap) AlertDialog(onDismissRequest = { chooseMap = false }, title = { Text("แผนที่ออฟไลน์") }, text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                Text("นำเข้าไฟล์ .mbtiles แบบภาพ PNG/JPEG/WebP ไม่เกิน 512 MB • ไฟล์จะเก็บอยู่ในเครื่อง")
                packs.forEach { item ->
                    TextButton(onClick = { activate(item); chooseMap = false }) {
                        Text((if (item.file == pack?.file) "✓ " else "") + item.name + " • %.1f MB".format(item.file.length() / 1048576.0))
                    }
                    if (item.file.name != OfflineMapStore.BUNDLED_FILE_NAME && item.file != pack?.file) TextButton(onClick = {
                        lifecycleScope.launch {
                            try {
                                withContext(Dispatchers.IO) { mapStore.delete(item) }
                                packs = withContext(Dispatchers.IO) { mapStore.packs() }
                            } catch (e: Exception) {
                                if (e is CancellationException) throw e
                                mapNotice = "ลบแผนที่ไม่สำเร็จ"
                            }
                        }
                    }) { Text("ลบ ${item.name}") }
                }
            }
        }, confirmButton = { TextButton(onClick = { chooseMap = false; importMap.launch(arrayOf("*/*")) }) { Text("นำเข้าไฟล์") } },
            dismissButton = { TextButton(onClick = { chooseMap = false }) { Text("ปิด") } })
    }
}

fun locationStatus(point: LocationPoint, now: Long): String {
    val status = if (point.active && point.stale(now)) "พิกัดเก่า • ไม่ใช่ตำแหน่งปัจจุบันที่ยืนยันแล้ว" else locationStateLabel(point, now)
    return "$status • ${SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()).format(Date(point.capturedAt))} • ±${point.accuracy.toInt()} ม."
}

internal fun locationStateLabel(point: LocationPoint, now: Long) = when {
    !point.active -> "หยุดแชร์แล้ว"
    point.stale(now) -> "พิกัดเก่า"
    point.live -> "ตำแหน่งสด"
    else -> "พิกัดล่าสุดที่บันทึก"
}
