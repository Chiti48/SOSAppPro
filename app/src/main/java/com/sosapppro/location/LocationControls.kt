package com.sosapppro.location

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import com.sosapppro.ui.icons.PhosphorIcons
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.sosapppro.SOSApplication
import kotlinx.coroutines.*
import java.util.Locale

@Composable fun LiveShareControl(kind: String, id: String) {
    val context = LocalContext.current
    val controller = (context.applicationContext as SOSApplication).graph.session.liveLocation
    val target by controller.target.collectAsState()
    val running by controller.running.collectAsState()
    val status by controller.status.collectAsState()
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf("") }
    val selected = target?.let { it.kind == kind && it.id == id } == true
    fun start() {
        try {
            check(ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) { "กรุณาอนุญาตตำแหน่งแบบแม่นยำ" }
            check(NotificationManagerCompat.from(context).areNotificationsEnabled()) { "กรุณาเปิดการแจ้งเตือน เพื่อให้เห็นสถานะแชร์และปุ่มหยุดตลอดเวลา" }
            val channel = context.getSystemService(android.app.NotificationManager::class.java).getNotificationChannel("live_location")
            check(channel?.importance != android.app.NotificationManager.IMPORTANCE_NONE) { "กรุณาเปิดหมวดการแจ้งเตือนแชร์ตำแหน่งสด" }
            check(context.getSystemService(LocationManager::class.java).isProviderEnabled(LocationManager.GPS_PROVIDER)) { "กรุณาเปิด GPS ก่อนเริ่มแชร์" }
            controller.start(kind, id); error = ""
        } catch (e: Exception) { error = e.message ?: "เริ่มแชร์ไม่ได้" }
    }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { start() }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(if (selected) if (running) "กำลังแชร์ตำแหน่งสด" else "การแชร์หยุดชั่วคราว • กดเริ่มต่อ" else "แชร์ตำแหน่งต่อเนื่องจนกดหยุด", style = MaterialTheme.typography.titleSmall)
        Text(if (kind == "sos") "พิกัด SOS จะอัปเดตให้เครื่องที่รับ SOS ผ่านเครือข่ายใกล้ตัว"
            else if (kind == "nearby") "ส่งให้คู่สนทนาผ่าน Nearby เมื่อเชื่อมต่อกัน"
            else "ส่งให้สมาชิกห้องผ่าน Cloud เมื่อมีอินเทอร์เน็ต", style = MaterialTheme.typography.bodySmall)
        Text("อัปเดตประมาณทุก 15 วินาทีเมื่อ GPS หา fix ได้ ทำงานต่อเมื่อดับจอ พร้อมแจ้งเตือนและปุ่มหยุด", style = MaterialTheme.typography.bodySmall)
        if (selected && status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall)
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!selected || !running) OutlinedButton(onClick = {
                val requested = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                if (Build.VERSION.SDK_INT >= 33) requested += Manifest.permission.POST_NOTIFICATIONS
                permissions.launch(requested.toTypedArray())
            }, enabled = target == null || selected, modifier = Modifier.testTag("live-location-start")) { Text(if (selected) "เริ่มแชร์ต่อ" else "เริ่มแชร์ตำแหน่งสด") }
            if (selected) TextButton(onClick = { scope.launch { try { controller.stop() } catch (_: Exception) { error = "หยุด GPS แล้ว แต่แจ้งปลายทางไม่สำเร็จ" } } },
                modifier = Modifier.testTag("live-location-stop")) { Text("หยุดแชร์") }
        }
        if (target != null && !selected) Text("กำลังแชร์ในอีกห้อง กรุณาหยุดจากการแจ้งเตือนก่อน", style = MaterialTheme.typography.bodySmall)
        if (error.isNotEmpty()) TextButton(onClick = { context.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${context.packageName}"))) }) { Text("เปิดสิทธิ์แอป / การแจ้งเตือน") }
    }
}

@Composable fun LocationMessageCard(point: LocationPoint, color: Color, open: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(point) { while (isActive) { delay(5000); now = System.currentTimeMillis() } }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("location-card")) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(PhosphorIcons.MapPin, null, Modifier.size(20.dp), tint = color)
            Text(if (point.live) "แชร์ตำแหน่งสด" else "ตำแหน่งที่แชร์", color = color, style = MaterialTheme.typography.titleMedium)
        }
        if (point.caption.isNotBlank()) Text(point.caption, color = color)
        Text(locationStatus(point, now), color = color, style = MaterialTheme.typography.bodySmall)
        Text(String.format(Locale.US, "%.6f, %.6f", point.latitude, point.longitude), color = color, style = MaterialTheme.typography.labelSmall)
        OutlinedButton(onClick = open, colors = ButtonDefaults.outlinedButtonColors(contentColor = color), modifier = Modifier.testTag("location-open-map")) { Text("ดูแผนที่ / นำทาง") }
    }
}

fun locationPreview(text: String): String = decodeLocation(text)?.let { if (it.live) if (it.active) "📍 แชร์ตำแหน่งสด" else "📍 หยุดแชร์ตำแหน่งแล้ว" else "📍 แชร์ตำแหน่ง" } ?: text
