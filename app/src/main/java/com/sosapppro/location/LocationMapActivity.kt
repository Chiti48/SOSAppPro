package com.sosapppro.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.*
import android.content.pm.PackageManager
import android.location.*
import android.net.Uri
import android.os.*
import android.webkit.*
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
import com.sosapppro.ui.pinkButtonColors
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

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
    private var mapView: WebView? = null
    private val gps by lazy { getSystemService(LocationManager::class.java) }
    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            val p = LocationPoint(UUID.randomUUID().toString(), location.latitude, location.longitude, location.accuracy, location.time)
            if (p.valid() && !p.stale(System.currentTimeMillis())) own = p
        }
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) { notice = "GPS ปิดอยู่ • ตำแหน่งของคุณจะไม่อัปเดต"; own = null }
        @Deprecated("Legacy") override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    }
    private val permission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (it[Manifest.permission.ACCESS_FINE_LOCATION] == true) startGps() else notice = "อนุญาตตำแหน่งแบบแม่นยำเพื่อคำนวณเส้นทางจากคุณ"
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        point = decodeLocation(intent.getStringExtra("point").orEmpty())
        if (point == null) { finish(); return }
        setContent { SosTheme { MapScreen() } }
    }
    override fun onStart() {
        super.onStart()
        mapView?.onResume(); mapView?.evaluateJavascript("window.resumeNavigation && window.resumeNavigation()", null)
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
        try { gps.requestLocationUpdates(LocationManager.GPS_PROVIDER, 3000L, 2f, listener, Looper.getMainLooper()); notice = "กำลังรอ GPS ของคุณ" }
        catch (_: Exception) { notice = "เปิด GPS ไม่สำเร็จ กรุณาตรวจสิทธิ์ตำแหน่ง" }
    }
    override fun onStop() {
        runCatching { gps.removeUpdates(listener) }; watch?.cancel(); selected?.chat?.release("map")
        mapView?.evaluateJavascript("window.pauseNavigation && window.pauseNavigation()", null); mapView?.onPause()
        super.onStop()
    }

    @Composable private fun MapScreen() {
        val destination = point ?: return
        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        var navigate by remember { mutableStateOf(false) }
        var mode by remember { mutableStateOf("foot") }
        var view by remember { mutableStateOf<WebView?>(null) }
        var loaded by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { while (isActive) { delay(5000); now = System.currentTimeMillis() } }
        val currentOwn = own?.takeUnless { it.stale(now) }
        val state = JSONObject().put("target", JSONArray(listOf(destination.latitude, destination.longitude)))
            .put("accuracy", destination.accuracy).put("stale", destination.live && destination.stale(now))
            .put("stopped", !destination.active).put("own", currentOwn?.let { JSONArray(listOf(it.latitude, it.longitude)) } ?: JSONObject.NULL)
            .put("navigate", navigate).put("mode", mode).toString()
        LaunchedEffect(loaded, state) { if (loaded) view?.evaluateJavascript("window.updateLocation($state)", null) }
        DisposableEffect(Unit) { onDispose { view?.apply { stopLoading(); destroy() }; view = null; mapView = null } }
        Surface { Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { finish() }) { Text("‹ กลับ") }
                TextButton(onClick = { view?.evaluateJavascript("window.centerLocations()", null) }) { Text("ดูทั้งสองจุด") }
            }
            Text(intent.getStringExtra("title").orEmpty(), Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.titleLarge)
            Text(locationStatus(destination, now), Modifier.padding(horizontal = 16.dp, vertical = 6.dp), style = MaterialTheme.typography.bodySmall)
            AndroidView(factory = { context -> createMap(context) { loaded = true }.also { view = it; mapView = it } }, modifier = Modifier.weight(1f).fillMaxWidth())
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                if (currentOwn == null) TextButton(onClick = { permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }) { Text("เปิดตำแหน่งของฉัน • ${notice.ifBlank { "ใช้ GPS เพื่อนำทาง" }}") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(mode == "foot", { mode = "foot" }, label = { Text("เดิน") })
                    FilterChip(mode == "car", { mode = "car" }, label = { Text("รถยนต์") })
                    Button(onClick = { navigate = !navigate }, colors = pinkButtonColors(), enabled = currentOwn != null) { Text(if (navigate) "หยุดเส้นทาง" else "เริ่มนำทาง") }
                }
                Text("แผนที่ออนไลน์: OpenStreetMap • คำนวณเส้นทางส่งพิกัดทั้งสองจุดไป OSRM/FOSSGIS", style = MaterialTheme.typography.labelSmall)
                TextButton(onClick = {
                    val url = "https://www.google.com/maps/dir/?api=1&destination=${destination.latitude},${destination.longitude}&travelmode=${if (mode == "foot") "walking" else "driving"}&dir_action=navigate"
                    try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: ActivityNotFoundException) { notice = "ไม่พบแอปแผนที่หรือเบราว์เซอร์" }
                }) { Text("เปิด Google Maps ไปพิกัดล่าสุด") }
            }
        } }
    }

    @SuppressLint("SetJavaScriptEnabled") private fun createMap(context: Context, ready: () -> Unit) = WebView(context).apply {
        settings.javaScriptEnabled = true
        settings.allowFileAccess = false; settings.allowContentAccess = false
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.userAgentString += " SOSAppPro/${com.sosapppro.BuildConfig.VERSION_NAME} (Android; th.ac.rmutt.sosapppro)"
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                if (com.sosapppro.BuildConfig.DEBUG) android.util.Log.d("LocationMap", "${message.messageLevel()}: ${message.message()} (${message.lineNumber()})")
                return true
            }
        }
        webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest): WebResourceResponse? {
                val uri = request.url
                if (uri.host == "sosapppro.local") {
                    val file = uri.lastPathSegment.orEmpty()
                    if (file !in setOf("index.html", "map.js", "map.css", "leaflet.js", "leaflet.css")) return blocked()
                    val mime = when { file.endsWith(".js") -> "application/javascript"; file.endsWith(".css") -> "text/css"; else -> "text/html" }
                    return WebResourceResponse(mime, "utf-8", assets.open("map/$file"))
                }
                return if (uri.scheme == "https" && uri.host in setOf("tile.openstreetmap.org", "routing.openstreetmap.de")) null else blocked()
            }
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest): Boolean {
                if (request.url.host == "sosapppro.local") return false
                if (request.url.scheme == "https" && request.url.host == "www.openstreetmap.org")
                    runCatching { startActivity(Intent(Intent.ACTION_VIEW, request.url)) }
                return true
            }
            override fun onPageFinished(view: WebView?, url: String?) { if (url == "https://sosapppro.local/map/index.html") ready() }
            private fun blocked() = WebResourceResponse("text/plain", "utf-8", 403, "Blocked", emptyMap(), "".byteInputStream())
        }
        loadUrl("https://sosapppro.local/map/index.html")
    }
}

fun locationStatus(point: LocationPoint, now: Long): String {
    val status = when { !point.active -> "หยุดแชร์แล้ว"; point.live && point.stale(now) -> "ขาดการอัปเดต • ไม่ใช่ตำแหน่งปัจจุบันที่ยืนยันแล้ว"; point.live -> "ตำแหน่งสด"; else -> "พิกัดล่าสุดที่บันทึก" }
    return "$status • ${SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()).format(Date(point.capturedAt))} • ±${point.accuracy.toInt()} ม."
}
