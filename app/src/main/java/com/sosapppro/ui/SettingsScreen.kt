package com.sosapppro.ui

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.sosapppro.BuildConfig
import com.sosapppro.relay.SosNotifications

enum class SystemSetting { BLUETOOTH, WIFI, LOCATION, PERMISSIONS, NOTIFICATIONS, BATTERY }
data class DeviceStatus(
    val bluetooth: String = "ยังไม่ได้ตรวจสอบ", val wifi: String = "ยังไม่ได้ตรวจสอบ",
    val location: String = "ยังไม่ได้ตรวจสอบ", val permissions: String = "ยังไม่ได้ตรวจสอบ",
    val notifications: String = "ยังไม่ได้ตรวจสอบ", val battery: String = "ยังไม่ได้ตรวจสอบ",
    val internet: String = "ยังไม่ได้ตรวจสอบ",
) {
    companion object {
        fun read(context: Context): DeviceStatus {
            fun granted(permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
            val permissions = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= 31) permissions += listOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_ADVERTISE)
            if (Build.VERSION.SDK_INT >= 33) permissions += Manifest.permission.NEARBY_WIFI_DEVICES
            val bluetooth = try { context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled?.let { if (it) "เปิดอยู่" else "ปิดอยู่" } ?: "อุปกรณ์ไม่รองรับ" }
                catch (_: SecurityException) { "ต้องให้สิทธิ์อุปกรณ์ใกล้เคียง" }
            val wifi = context.applicationContext.getSystemService(WifiManager::class.java)
            val location = context.getSystemService(LocationManager::class.java)
            val network = context.getSystemService(ConnectivityManager::class.java)
            val online = network.getNetworkCapabilities(network.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
            val power = context.getSystemService(PowerManager::class.java)
            return DeviceStatus(bluetooth,
                if (wifi?.isWifiEnabled == true) "เปิดอยู่" else "ปิดอยู่",
                if (location.isProviderEnabled(LocationManager.GPS_PROVIDER)) "GPS เปิดอยู่" else "GPS ปิดอยู่",
                if (permissions.all(::granted)) "สิทธิ์เชื่อมต่อครบแล้ว" else "ยังขาดสิทธิ์สำหรับเชื่อมต่อ",
                if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) "ปิดการแจ้งเตือนของแอป"
                else if (context.getSystemService(android.app.NotificationManager::class.java).getNotificationChannel(SosNotifications.CHANNEL)?.importance == android.app.NotificationManager.IMPORTANCE_NONE)
                    "ปิดหมวดคำขอความช่วยเหลือ SOS" else "อนุญาตแล้ว",
                when { power.isPowerSaveMode -> "เปิดโหมดประหยัดพลังงานอยู่"
                    power.isIgnoringBatteryOptimizations(context.packageName) -> "ไม่จำกัดการประหยัดแบตเตอรี่"
                    else -> "ใช้การจัดการแบตเตอรี่ของระบบ" },
                if (online) "ระบบตรวจพบอินเทอร์เน็ต" else "ไม่พบอินเทอร์เน็ต • Nearby ยังใช้ได้")
        }
    }
}

data class SettingsActions(
    val system: (SystemSetting) -> Unit = {},
    val refresh: () -> Unit = {},
    val activeOnly: (Boolean) -> Unit = {},
)

@Composable fun SettingsScreen(
    status: DeviceStatus, activeOnly: Boolean, running: Boolean, peers: Int, pending: Int,
    signedIn: Boolean, busy: Boolean, actions: SettingsActions, relay: (Boolean) -> Unit,
    retry: () -> Unit, openQueue: () -> Unit, back: () -> Unit,
) {
    Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().verticalScroll(rememberScrollState())
        .padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(back, Modifier.testTag("settings-back")) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "กลับจากการตั้งค่า") }
            Text("ตั้งค่า", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            IconButton(actions.refresh) { Icon(Icons.Outlined.Refresh, "ตรวจสถานะอีกครั้ง") }
        }
        Text("ปรับการแสดงผล และตรวจความพร้อมของเครื่อง", color = Muted)
        SettingsCard("เครือข่ายใกล้ตัว") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (running) "เปิดเครือข่ายอยู่" else "เครือข่ายปิดอยู่", style = MaterialTheme.typography.titleMedium)
                    Text("เชื่อมต่อ $peers อุปกรณ์", color = Muted)
                }
                Switch(running, relay, enabled = !busy, modifier = Modifier.testTag("settings-relay"))
            }
            Text("เปิดทั้งสองเครื่อง ระบบจะค้นหาและเชื่อมต่ออัตโนมัติ ใช้ส่ง SOS และแชตได้โดยไม่ต้องมีอินเทอร์เน็ต", color = Muted)
            SystemRow("Bluetooth", status.bluetooth) { actions.system(SystemSetting.BLUETOOTH) }
            SystemRow("Wi-Fi", status.wifi) { actions.system(SystemSetting.WIFI) }
            SystemRow("ตำแหน่ง", status.location) { actions.system(SystemSetting.LOCATION) }
            SystemRow("สิทธิ์ของแอป", status.permissions) { actions.system(SystemSetting.PERMISSIONS) }
        }
        SettingsCard("การแสดง SOS") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("เริ่มต้นแสดงเฉพาะคำขอที่เปิดอยู่", style = MaterialTheme.typography.titleMedium)
                    Text("ซ่อนคำขอที่ปิดแล้วหรือหมดอายุ ดูข้อมูลเดิมได้โดยปิดตัวกรองในหน้าภาพรวม การตั้งค่านี้ใช้ร่วมกันบนเครื่องนี้", color = Muted)
                }
                Switch(activeOnly, actions.activeOnly, enabled = !busy, modifier = Modifier.testTag("settings-active-only"))
            }
        }
        SettingsCard("การซิงก์ข้อมูล") {
            Text(status.internet, color = Muted)
            Text(if (signedIn) "คิว SOS / โปรไฟล์ของบัญชีนี้: $pending รายการ" else "ยังไม่ได้เข้าสู่บัญชี • ข้อมูลเก็บไว้ในเครื่อง")
            Text("ซิงก์อัตโนมัติเมื่อเข้าถึง Cloud ได้ การกดลองอีกครั้งเป็นการจัดคิว ยังไม่ใช่การยืนยันว่าปลายทางได้รับแล้ว", color = Muted)
            OutlinedButton(retry, enabled = signedIn && pending > 0 && !busy, modifier = Modifier.fillMaxWidth()) { Text("ลองซิงก์ SOS / โปรไฟล์อีกครั้ง") }
            TextButton(openQueue, modifier = Modifier.fillMaxWidth()) { Text("ดูรายละเอียดคิวข้อมูล") }
        }
        SettingsCard("การแจ้งเตือนและแบตเตอรี่") {
            SystemRow("การแจ้งเตือน", status.notifications) { actions.system(SystemSetting.NOTIFICATIONS) }
            Text("แจ้งเมื่อรับ SOS ใหม่หรือข้อมูลคำขอที่ยังเปิดอยู่มีการอัปเดต รวมพิกัด และเมื่อมีข้อความใหม่จากแชตออนไลน์หรือใกล้ตัว แตะเพื่อเปิดคำขอหรือบทสนทนา", color = Muted)
            Text("เมื่อเข้าสู่บัญชี Cloud และมีอินเทอร์เน็ต จะรับ Push แชตและอัปเดต SOS ที่เคยได้รับได้แม้ไม่ได้เปิดหน้าจอแอป หากกดบังคับหยุดแอป ต้องเปิดแอปใหม่ ส่วนออฟไลน์ต้องเปิดเครือข่ายใกล้ตัวไว้", color = Muted)
            SystemRow("แบตเตอรี่", status.battery) { actions.system(SystemSetting.BATTERY) }
            Text("เปิดเครือข่ายเฉพาะช่วงที่ต้องการรับส่งข้อมูล หากระบบจำกัดการทำงานเบื้องหลัง ให้ตรวจการตั้งค่าแบตเตอรี่ของเครื่อง", color = Muted)
        }
        SettingsCard("คู่มือออฟไลน์") {
            Text("1. เปิดเครือข่ายใกล้ตัวทั้งสองเครื่อง ระบบเชื่อมต่อให้อัตโนมัติ\n2. แตะ SOS ที่ได้รับหรือการแจ้งเตือนเพื่อดูคำขอ แล้วเปิดแชตกับเครื่องต้นทาง\n3. ไอคอนกากบาทหมายถึงคำขอถูกปิดแล้ว\n4. ปิด SOS ของคุณก่อนออกจากบัญชีหรือเปลี่ยนบัญชี", color = Muted)
            Text("รอส่ง = เก็บในเครื่อง • Sent = เครื่องใกล้ตัวบันทึกแล้ว • Synced = Cloud ยืนยันแล้ว สถานะเหล่านี้ไม่ได้แปลว่ามีเจ้าหน้าที่รับเรื่อง")
        }
        SettingsCard("เกี่ยวกับแอป") {
            AppLogo(64.dp)
            Text("SOSAppPro ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
            Text("โปรไฟล์ SOS และแชตแยกตามบัญชี การล้างข้อมูลแอปหรือถอนการติดตั้งทำให้ประวัติออฟไลน์บนเครื่องสูญหาย", color = Muted)
        }
    }
}

@Composable private fun SettingsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, Line),
        colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            content()
        }
    }
}

@Composable private fun SystemRow(title: String, detail: String, open: () -> Unit) {
    HorizontalDivider(color = Line)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        IconButton(open) { Icon(Icons.AutoMirrored.Outlined.ArrowForward, "ตั้งค่า $title") }
    }
}
