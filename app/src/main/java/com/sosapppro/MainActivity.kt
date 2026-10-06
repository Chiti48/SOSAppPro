package com.sosapppro

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteFullException
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.sosapppro.data.*
import com.sosapppro.relay.RelayService
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val graph get() = (application as SOSApplication).graph
    private val snackbar = SnackbarHostState()
    private var ready by mutableStateOf(false)
    private var startupError by mutableStateOf<String?>(null)
    private var fix by mutableStateOf<Fix?>(null)
    private var busy by mutableStateOf(false)
    private var signedIn by mutableStateOf(false)
    private val nearbyPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        if (results.filterKeys { it != Manifest.permission.POST_NOTIFICATIONS }.values.all { it }) startRelay()
        else notice("ยังไม่ได้รับสิทธิ์เครือข่าย ข้อมูลยังบันทึกในเครื่องได้")
    }
    private val locationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) readLocation() else notice("ไม่ได้รับสิทธิ์ตำแหน่ง ส่ง SOS โดยไม่มีพิกัดได้")
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        initialize()
        lifecycleScope.launch { graph.relay.notices.collectLatest { snackbar.showSnackbar(it) } }
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF246BFD), secondary = Color(0xFF426D74),
                background = Color(0xFFF4F7FB), surface = Color.White, onSurface = Color(0xFF172A46),
                error = Color(0xFFD83B50)), typography = Typography()) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (!ready) Column(Modifier.safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("SOSAppPro", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        if (startupError == null) CircularProgressIndicator() else {
                            Text(startupError!!); Button(onClick = { initialize() }) { Text("ลองเปิดข้อมูลอีกครั้ง") }
                        }
                    } else App()
                }
            }
        }
    }
    private fun initialize() { lifecycleScope.launch {
        try {
            withContext(Dispatchers.IO) { graph.repository.initialize() }
            signedIn = graph.cloud.auth?.currentUser != null
            ready = true; startupError = null; graph.scheduler.schedule()
        } catch (_: Exception) { startupError = "เปิดข้อมูลในเครื่องไม่ได้ กรุณาตรวจสอบพื้นที่เก็บข้อมูล แล้วลองอีกครั้ง" }
    } }
    private fun notice(message: String) { lifecycleScope.launch { snackbar.showSnackbar(message) } }
    private fun action(success: String, block: suspend () -> Unit) {
        if (busy) return
        busy = true
        lifecycleScope.launch {
            try { withContext(Dispatchers.IO) { block() }; graph.scheduler.schedule(); notice(success) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                notice(when (e) {
                    is SQLiteFullException -> "พื้นที่เก็บข้อมูลเต็ม ยังไม่ได้บันทึก กรุณาเพิ่มพื้นที่แล้วลองใหม่"
                    is IllegalArgumentException, is IllegalStateException -> e.message ?: "ข้อมูลไม่ถูกต้อง"
                    else -> "ทำรายการไม่สำเร็จ ตรวจสอบข้อมูล การเชื่อมต่อ หรือพื้นที่เก็บข้อมูล แล้วลองใหม่"
                })
            } finally { busy = false }
        }
    }
    private fun startRelay() {
        try { ContextCompat.startForegroundService(this, Intent(this, RelayService::class.java)) }
        catch (_: Exception) { notice("เปิดเครือข่ายไม่ได้ ตรวจสอบสิทธิ์ Bluetooth และ Wi-Fi") }
    }
    private fun requestRelay() {
        val permissions = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION)
        if (Build.VERSION.SDK_INT >= 31) permissions += listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE)
        if (Build.VERSION.SDK_INT >= 33) permissions += listOf(Manifest.permission.NEARBY_WIFI_DEVICES, Manifest.permission.POST_NOTIFICATIONS)
        nearbyPermissions.launch(permissions.toTypedArray())
    }
    private fun readLocation() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            locationPermission.launch(Manifest.permission.ACCESS_FINE_LOCATION); return
        }
        lifecycleScope.launch {
            try {
                val manager = getSystemService(LocationManager::class.java)
                val location = withContext(Dispatchers.IO) {
                    manager.getProviders(true).mapNotNull { manager.getLastKnownLocation(it) }.maxByOrNull { it.time }
                }
                val age = location?.let { System.currentTimeMillis() - it.time }
                if (location != null && age != null && age in 0..300_000 && location.hasAccuracy()) {
                    fix = Fix(location.latitude, location.longitude, location.accuracy, location.time)
                    notice("ใช้พิกัดล่าสุด ความคลาดเคลื่อนประมาณ ${location.accuracy.toInt()} เมตร")
                } else {
                    notice("กำลังหาพิกัด GPS • ส่ง SOS โดยไม่รอพิกัดได้")
                    fix = withTimeoutOrNull(15_000) { manager.freshGps() }
                    notice(if (fix != null) "ได้พิกัด GPS แล้ว" else "ยังหา GPS ไม่พบ ส่งโดยไม่มีพิกัดได้ และแนบพิกัดภายหลัง")
                }
            } catch (_: Exception) { notice("อ่านตำแหน่งไม่ได้ ส่ง SOS โดยไม่มีพิกัดได้") }
        }
    }

    @Composable private fun App() {
        val user by graph.repository.user.collectAsState(initial = null)
        val messages by graph.repository.messages.collectAsState(initial = emptyList())
        val outbox by graph.repository.outbox.collectAsState(initial = emptyList())
        val peers by graph.relay.peers.collectAsState()
        val running by graph.relay.running.collectAsState()
        var tab by remember { mutableIntStateOf(0) }
        var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
        val active = messages.firstOrNull { it.mine && it.active }
        Scaffold(containerColor = MaterialTheme.colorScheme.background, snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = { NavigationBar(containerColor = Color.White) {
                listOf("ภาพรวม" to Icons.Outlined.Home, "SOS" to Icons.Outlined.WarningAmber,
                    "คิวข้อมูล" to Icons.Outlined.CloudUpload, "โปรไฟล์" to Icons.Outlined.PersonOutline).forEachIndexed { index, pair ->
                    NavigationBarItem(selected = tab == index, onClick = { tab = index },
                        icon = { Icon(pair.second, null) }, label = { Text(pair.first) })
                }
            } }) { padding ->
            Column(Modifier.padding(padding).consumeWindowInsets(padding).imePadding().padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column { Text("SOSAppPro", fontSize = 25.sp, fontWeight = FontWeight.Bold); Text("เชื่อมถึงกัน แม้ไม่มีอินเทอร์เน็ต", color = Color(0xFF687A94), fontSize = 12.sp) }
                    Text(if (BuildConfig.CLOUD_MODE == "EMULATOR") "EMULATOR" else "LOCAL FIRST", fontSize = 10.sp, color = MaterialTheme.colorScheme.primary)
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                when (tab) {
                    0 -> {
                        Panel {
                            Text("สวัสดี ${user?.displayName.orEmpty()}", fontWeight = FontWeight.Bold, fontSize = 21.sp)
                            Text("ข้อมูลบันทึกในเครื่องเสมอ เปิดเครือข่ายเพื่อส่งต่อ SOS ไปยังอุปกรณ์ใกล้ตัว", color = Color(0xFF687A94))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) { Text("เครือข่ายใกล้ตัว", fontWeight = FontWeight.SemiBold); Text(if (running) "เชื่อมต่อ ${peers.count { it.connected }} อุปกรณ์" else "ปิดอยู่ • ยังบันทึก SOS ได้", fontSize = 12.sp) }
                                Switch(checked = running, onCheckedChange = { if (it) requestRelay() else stopService(Intent(this@MainActivity, RelayService::class.java)) })
                            }
                        }
                        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEBEE)), shape = RoundedCornerShape(24.dp)) {
                            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Outlined.WarningAmber, null, tint = MaterialTheme.colorScheme.error)
                                Text(if (active != null) "SOS ของคุณกำลังเปิดอยู่" else "ต้องการความช่วยเหลือ?", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                Text("ระบุสิ่งที่ต้องการและพิกัด เพื่อให้อุปกรณ์ที่รับสัญญาณเห็นคำขอของคุณ")
                                Button(onClick = { tab = 1 }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error), modifier = Modifier.fillMaxWidth()) { Text(if (active == null) "สร้างคำขอ SOS" else "ดูและอัปเดต SOS") }
                            }
                        }
                        Text("อุปกรณ์ใกล้ตัว", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        if (peers.isEmpty()) Panel { Text("ยังไม่พบอุปกรณ์"); Text("เปิดแอปและเครือข่ายใกล้ตัวบนอีกเครื่อง แล้วตรวจสอบรหัสเชื่อมต่อร่วมกัน", fontSize = 13.sp, color = Color(0xFF687A94)) }
                        peers.forEach { peer -> Panel {
                            Text(peer.name, fontWeight = FontWeight.Bold)
                            if (peer.connected) Text("เชื่อมต่อแล้ว • พร้อมรับและส่งต่อ SOS", color = MaterialTheme.colorScheme.primary)
                            else {
                                Text("ตรวจสอบรหัส ${peer.token} ให้ตรงกันทั้งสองเครื่อง")
                                Row { TextButton(onClick = { graph.relay.approve(peer.id, false) }) { Text("ปฏิเสธ") }; Button(onClick = { graph.relay.approve(peer.id, true) }) { Text("รหัสตรงกัน") } }
                            }
                        } }
                        Text("SOS ที่ได้รับ", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        val received = messages.filter { !it.mine && !it.deleted }
                        if (received.isEmpty()) Text("ยังไม่มีคำขอที่รับผ่านเครือข่ายใกล้ตัว", color = Color(0xFF687A94))
                        received.forEach { message -> SosCard(message) }
                    }
                    1 -> {
                        var text by remember(active?.id) { mutableStateOf(active?.signed()?.body?.text ?: "ต้องการความช่วยเหลือ") }
                        Text("ขอความช่วยเหลือ", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Panel {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(if (active != null) "เปิด SOS อยู่" else "SOS ปิดอยู่", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                                Switch(checked = active != null, enabled = !busy, onCheckedChange = { on ->
                                    if (on) action("บันทึก SOS แล้ว จะส่งต่อเมื่อพบอุปกรณ์") { graph.repository.saveSos(text, fix) }
                                    else confirm = "ปิด SOS? คำยกเลิกจะส่งต่อเมื่อพบอุปกรณ์อีกครั้ง" to { action("บันทึกการปิด SOS แล้ว") { graph.repository.cancelSos(active!!.id) } }
                                })
                            }
                            OutlinedTextField(value = text, onValueChange = { text = it.take(240) }, label = { Text("ต้องการความช่วยเหลือเรื่องใด") }, minLines = 3, modifier = Modifier.fillMaxWidth(), supportingText = { Text("${text.length}/240 ตัวอักษร") })
                            OutlinedButton(onClick = { readLocation() }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Outlined.MyLocation, null); Spacer(Modifier.width(8.dp)); Text("ใช้พิกัดล่าสุด") }
                            Text(fix?.let { "${it.latitude}, ${it.longitude} • ±${it.accuracy.toInt()} ม." } ?: "ยังไม่ได้แนบพิกัดใหม่ • ส่ง SOS ได้แม้หา GPS ไม่พบ", fontSize = 12.sp, color = Color(0xFF687A94))
                            if (active != null) Button(enabled = !busy && text.isNotBlank(), onClick = { action("อัปเดต SOS ในเครื่องแล้ว") { graph.repository.saveSos(text, fix) } }, modifier = Modifier.fillMaxWidth()) { Text("บันทึกการแก้ไข") }
                        }
                        Text("คำขอของคุณ", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        messages.filter { it.mine && !it.deleted }.forEach { message ->
                            SosCard(message)
                            if (!message.active) TextButton(onClick = { confirm = "ซ่อนประวัตินี้? ระบบยังเก็บรหัสและข้อมูลยกเลิกเพื่อป้องกัน SOS เก่ากลับมาอีกครั้ง" to { action("ซ่อนประวัติแล้ว") { graph.repository.deleteSos(message.id) } } }) { Text("ซ่อนประวัติ") }
                        }
                    }
                    2 -> {
                        Text("คิวและการส่งข้อมูล", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Panel {
                            Text("${outbox.size} รายการรอซิงก์", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            Text(if (!signedIn) "ผูกบัญชีที่หน้าโปรไฟล์เพื่อซิงก์ Cloud" else "จะซิงก์เมื่อเชื่อมต่อเซิร์ฟเวอร์ได้")
                            Text("Pending = บันทึกในเครื่อง\nSent = อุปกรณ์ใกล้ตัวบันทึกแล้ว\nSynced = Cloud ยืนยันแล้ว\nสถานะเหล่านี้ไม่ได้หมายถึงเจ้าหน้าที่อ่านแล้ว", fontSize = 13.sp)
                            Button(enabled = !busy, onClick = { action("จัดคิวลองซิงก์ใหม่แล้ว") { graph.repository.dao.retryBlocked() } }) { Text("ลองซิงก์อีกครั้ง") }
                        }
                        outbox.forEach { item -> Panel {
                            Text(if (item.type == "USER") "โปรไฟล์ของคุณ" else "SOS • ${item.entityId.take(8)}", fontWeight = FontWeight.Bold)
                            Text("Revision ${item.revision} • ${if (item.state == "BLOCKED") "ต้องแก้ไขก่อนซิงก์" else "รอส่งขึ้น Cloud"}")
                            item.errorCode?.let { Text(errorLabel(it), color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
                        } }
                        if (outbox.isEmpty()) Text("ไม่มีข้อมูลค้างซิงก์", color = Color(0xFF687A94))
                    }
                    3 -> user?.let { profile ->
                        var name by remember(profile.revision) { mutableStateOf(profile.displayName) }
                        var rescuer by remember(profile.revision) { mutableStateOf(profile.rescuer) }
                        var email by remember { mutableStateOf("") }; var password by remember { mutableStateOf("") }
                        Text("โปรไฟล์ของคุณ", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Panel {
                            OutlinedTextField(name, { name = it.take(40) }, label = { Text("ชื่อที่แสดง") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("โหมดผู้ช่วยเหลือ", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold); Text("ระบุด้วยตนเอง • ยังไม่ใช่การยืนยันเจ้าหน้าที่", fontSize = 11.sp) }; Switch(rescuer, { rescuer = it }) }
                            Button(enabled = !busy && name.isNotBlank(), onClick = { action("บันทึกโปรไฟล์ในเครื่องแล้ว") { graph.repository.saveProfile(name, rescuer) } }, modifier = Modifier.fillMaxWidth()) { Text(if (profile.deleted) "สร้างโปรไฟล์อีกครั้ง" else "บันทึกโปรไฟล์") }
                            Text("Local ID: ${profile.localUuid}", fontSize = 11.sp, color = Color(0xFF687A94))
                            Text(if (profile.syncedRevision == profile.revision) "Synced • โปรไฟล์ซิงก์แล้ว" else "Pending • โปรไฟล์รอซิงก์", fontSize = 12.sp)
                        }
                        Panel {
                            Text("บัญชี Cloud", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text(if (signedIn) "ลงชื่อเข้าใช้แล้ว" else "ใช้แอปออฟไลน์ได้โดยไม่ต้องลงชื่อเข้าใช้", fontSize = 13.sp)
                            if (BuildConfig.CLOUD_MODE == "EMULATOR" && !signedIn) {
                                Text("บัญชีทดสอบ Firebase Emulator เท่านั้น", color = MaterialTheme.colorScheme.primary, fontSize = 12.sp)
                                OutlinedTextField(email, { email = it }, label = { Text("อีเมลทดสอบ") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(password, { password = it }, label = { Text("รหัสผ่านทดสอบ (6 ตัวขึ้นไป)") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(true to "สร้างบัญชี", false to "เข้าสู่ระบบ").forEach { (register, label) ->
                                        OutlinedButton(enabled = !busy, onClick = { action("ผูกบัญชีทดสอบแล้ว") {
                                            val uid = graph.cloud.emailSignIn(email.trim(), password, register)
                                            try { graph.repository.bindCloud(uid) } catch (e: Exception) { graph.cloud.signOut(); throw e }
                                            withContext(Dispatchers.Main) { signedIn = true; password = "" }
                                        } }) { Text(label) }
                                    }
                                }
                            } else if (BuildConfig.CLOUD_MODE == "CLOUD" && !signedIn) {
                                Button(enabled = !busy, onClick = {
                                    action("ผูกบัญชี Google แล้ว") {
                                        val uid = withContext(Dispatchers.Main) { graph.cloud.googleSignIn(this@MainActivity) }
                                        try { graph.repository.bindCloud(uid) } catch (e: Exception) { graph.cloud.signOut(); throw e }
                                        withContext(Dispatchers.Main) { signedIn = true }
                                    }
                                }) { Text("ผูกบัญชี Google") }
                            } else if (BuildConfig.CLOUD_MODE == "OFFLINE") Text("รุ่น Offline • ไม่มีการเชื่อมต่อ Cloud", fontSize = 13.sp)
                            if (signedIn) TextButton(onClick = { graph.cloud.signOut(); signedIn = false; notice("ออกจากบัญชีแล้ว ข้อมูลในเครื่องยังอยู่") }) { Text("ออกจากบัญชี Cloud") }
                            Text("Local ID จะคงเดิมหลังผูกบัญชี • อุปกรณ์นี้ผูกกับบัญชี Cloud ได้หนึ่งบัญชี", fontSize = 11.sp, color = Color(0xFF687A94))
                        }
                        if (!profile.deleted) TextButton(enabled = !busy, onClick = { confirm = "ลบชื่อและสถานะโปรไฟล์? ต้องปิด SOS ก่อน ข้อมูลประวัติและรหัสอุปกรณ์ยังอยู่ การลบนี้ไม่ใช่การลบบัญชี Cloud" to { action("ลบชื่อและสถานะโปรไฟล์แล้ว") { graph.repository.deleteProfile() } } }) { Text("ลบโปรไฟล์", color = MaterialTheme.colorScheme.error) }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
        confirm?.let { value -> AlertDialog(onDismissRequest = { confirm = null }, title = { Text("ยืนยันรายการ") }, text = { Text(value.first) },
            confirmButton = { TextButton(onClick = { confirm = null; value.second() }) { Text("ยืนยัน") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("กลับ") } }) }
    }
}

@Composable private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}
@Composable private fun SosCard(message: MessageEntity) {
    val body = message.signed().body
    Panel {
        Text(if (message.active) "SOS • ${body.authorName}" else "ปิด SOS แล้ว • ${body.authorName}", color = if (message.active) MaterialTheme.colorScheme.error else Color(0xFF687A94), fontWeight = FontWeight.Bold)
        Text(body.text)
        Text(body.latitude?.let { "พิกัด $it, ${body.longitude}\n±${body.accuracy?.toInt()} เมตร • ${timeLabel(body.capturedAt!!)}" } ?: "ไม่มีพิกัดแนบ", fontSize = 12.sp)
        val status = if (message.cloudAckRevision == message.revision) "Synced • Cloud ยืนยันแล้ว" else if (message.peerAckRevision == message.revision) "Sent • อุปกรณ์ใกล้ตัวบันทึกแล้ว" else "Pending • รออุปกรณ์ใกล้ตัว"
        Text(if (message.mine) status else "รับข้อมูลแล้ว • ไม่ได้ยืนยันตัวตนผู้ส่ง", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
        if (message.expiresAt < System.currentTimeMillis()) Text("หมดเวลาส่งต่อ • อัปเดต SOS เพื่อส่งอีกครั้ง", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
    }
}
private fun timeLabel(time: Long) = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(time))
private fun errorLabel(code: String) = when (code) {
    "NETWORK" -> "ยังเชื่อมต่อเซิร์ฟเวอร์ไม่ได้ จะลองใหม่อัตโนมัติ"
    "AUTH_REQUIRED" -> "กรุณาลงชื่อเข้าใช้บัญชีเดิมที่หน้าโปรไฟล์"
    "PERMISSION_DENIED" -> "เซิร์ฟเวอร์ปฏิเสธสิทธิ์ กรุณาตรวจสอบการตั้งค่า"
    "REVISION_CONFLICT" -> "ข้อมูล Cloud ขัดแย้ง เก็บข้อมูลในเครื่องไว้แล้ว"
    else -> "ซิงก์ไม่สำเร็จ ($code) • ข้อมูลในเครื่องยังอยู่"
}
