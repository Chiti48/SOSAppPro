package com.sosapppro.ui

import com.sosapppro.ui.icons.PhosphorIcons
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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import com.sosapppro.data.ThemeMode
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
    Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(back, Modifier.testTag("settings-back")) { Icon(PhosphorIcons.ArrowLeft, "กลับจากการตั้งค่า") }
            Text("ตั้งค่า", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            IconButton(actions.refresh) { Icon(PhosphorIcons.ArrowClockwise, "ตรวจสถานะอีกครั้ง", tint = Muted) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
            .padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("ปรับให้เป็นคุณ", style = MaterialTheme.typography.headlineMedium)
                Text("หน้าตาที่สบายตา พร้อมเชื่อมต่อเมื่อคุณต้องการ", color = Muted, style = MaterialTheme.typography.bodyMedium)
            }
            SettingsSection("การแสดงผล") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SettingIcon(PhosphorIcons.Palette)
                    Column(Modifier.weight(1f)) {
                        Text("ธีมของแอป", style = MaterialTheme.typography.titleMedium)
                        Text("เปลี่ยนได้ทันที • จำไว้บนเครื่องนี้", style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                }
                ThemePicker()
                HorizontalDivider(color = Line)
                SettingToggle("เฉพาะ SOS ที่เปิดอยู่", "เลือกตัวกรองนี้ให้เมื่อเปิดหน้าภาพรวม", activeOnly,
                    actions.activeOnly, !busy, "settings-active-only")
            }
            SettingsSection("การเชื่อมต่อ") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SettingIcon(PhosphorIcons.Broadcast)
                    Column(Modifier.weight(1f)) {
                        Text("เครือข่ายใกล้ตัว", style = MaterialTheme.typography.titleMedium)
                        Text(if (running) "เปิดอยู่ • เชื่อมต่อ $peers อุปกรณ์" else "ปิดอยู่ • เปิดเพื่อรับส่งแบบออฟไลน์",
                            style = MaterialTheme.typography.bodySmall, color = if (running) SafeGreen else Muted)
                    }
                    Switch(running, relay, enabled = !busy, modifier = Modifier.testTag("settings-relay")
                        .semantics { contentDescription = "เครือข่ายใกล้ตัว" })
                }
                HorizontalDivider(color = Line)
                SystemRow(PhosphorIcons.Bluetooth, "Bluetooth", status.bluetooth) { actions.system(SystemSetting.BLUETOOTH) }
                SystemRow(PhosphorIcons.WifiHigh, "Wi-Fi", status.wifi) { actions.system(SystemSetting.WIFI) }
                SystemRow(PhosphorIcons.MapPin, "ตำแหน่ง", status.location) { actions.system(SystemSetting.LOCATION) }
                SystemRow(PhosphorIcons.ShieldPlus, "สิทธิ์ของแอป", status.permissions) { actions.system(SystemSetting.PERMISSIONS) }
                DetailDisclosure("ใช้งานออฟไลน์อย่างไร", "เปิดเครือข่ายใกล้ตัวทั้งสองเครื่อง ระบบค้นหาและเชื่อมต่ออัตโนมัติ ใช้ส่ง SOS และแชตได้โดยไม่ต้องมีอินเทอร์เน็ต\n\nแตะ SOS ที่ได้รับเพื่อดูคำขอหรือเปิดแชต ปิด SOS ของคุณก่อนเปลี่ยนบัญชี")
            }
            SettingsSection("การแจ้งเตือนและพลังงาน") {
                SystemRow(PhosphorIcons.BellRinging, "การแจ้งเตือน", status.notifications) { actions.system(SystemSetting.NOTIFICATIONS) }
                HorizontalDivider(color = Line)
                SystemRow(PhosphorIcons.BatteryFull, "แบตเตอรี่", status.battery) { actions.system(SystemSetting.BATTERY) }
                DetailDisclosure("รับแจ้งเตือนให้ต่อเนื่อง", "รับแจ้งเตือนเมื่อมี SOS หรือข้อความใหม่ แตะเพื่อเปิดคำขอหรือบทสนทนา\n\nเมื่อเข้าสู่บัญชีและมีอินเทอร์เน็ต Cloud รับ Push ได้แม้ไม่ได้เปิดหน้าจอแอป ส่วนออฟไลน์ต้องเปิดเครือข่ายใกล้ตัวไว้ หากบังคับหยุดแอปต้องเปิดแอปใหม่\n\nหากแจ้งเตือนล่าช้า ให้ตรวจสิทธิ์และข้อจำกัดการทำงานเบื้องหลังในเมนูแบตเตอรี่")
            }
            SettingsSection("ข้อมูลและการซิงก์") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SettingIcon(PhosphorIcons.CloudArrowUp)
                    Column(Modifier.weight(1f)) {
                        Text(if (signedIn) if (pending > 0) "รอซิงก์ $pending รายการ" else "ไม่มีรายการรอซิงก์" else "เก็บข้อมูลไว้ในเครื่อง",
                            style = MaterialTheme.typography.titleMedium)
                        Text(if (signedIn) status.internet else "เข้าสู่บัญชีเพื่อซิงก์กับ Cloud", color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (signedIn && pending > 0) OutlinedButton(retry, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Icon(PhosphorIcons.ArrowsClockwise, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("ลองซิงก์อีกครั้ง")
                }
                SystemRow(PhosphorIcons.Tray, "ดูรายละเอียดคิวข้อมูล", "ตรวจรายการและสถานะการส่ง", openQueue)
                DetailDisclosure("สถานะการส่งหมายถึงอะไร", "รอส่ง = เก็บในเครื่อง • Sent = เครื่องใกล้ตัวบันทึกแล้ว • Synced = Cloud ยืนยันแล้ว\n\nสถานะเหล่านี้ไม่ได้แปลว่ามีเจ้าหน้าที่รับเรื่อง การลองซิงก์อีกครั้งเป็นการจัดคิว และจะซิงก์อัตโนมัติเมื่อเข้าถึง Cloud ได้")
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AppLogo(44.dp)
                Column(Modifier.weight(1f)) {
                    Text("SOSAppPro ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleSmall)
                    Text("อยู่ใกล้กัน ช่วยกันได้", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
            }
            Text("โปรไฟล์ SOS และแชตแยกตามบัญชี การล้างข้อมูลหรือถอนการติดตั้งจะลบประวัติออฟไลน์บนเครื่อง",
                style = MaterialTheme.typography.bodySmall, color = Muted)
        }
    }
}

@Composable private fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = Muted, modifier = Modifier.padding(start = 4.dp))
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
        }
    }
}

@Composable private fun SettingIcon(icon: ImageVector) {
    Surface(color = PinkSoft, shape = RoundedCornerShape(12.dp)) {
        Icon(icon, null, Modifier.padding(10.dp).size(22.dp), tint = PinkInk)
    }
}

@Composable private fun SettingToggle(title: String, detail: String, checked: Boolean,
    change: (Boolean) -> Unit, enabled: Boolean, tag: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        Switch(checked, change, enabled = enabled, modifier = Modifier.testTag(tag).semantics { contentDescription = title })
    }
}

@Composable private fun SystemRow(icon: ImageVector, title: String, detail: String, open: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClickLabel = "ตั้งค่า $title", onClick = open)
        .semantics(mergeDescendants = true) { contentDescription = "ตั้งค่า $title" }.heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, Modifier.size(22.dp), tint = Muted)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        Icon(PhosphorIcons.CaretRight, null, Modifier.size(18.dp), tint = Muted)
    }
}

@Composable private fun DetailDisclosure(title: String, detail: String) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column {
        TextButton(onClick = { expanded = !expanded }, contentPadding = PaddingValues(0.dp)) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
            Icon(if (expanded) PhosphorIcons.CaretUp else PhosphorIcons.CaretDown, null, Modifier.size(18.dp))
        }
        if (expanded) Text(detail, style = MaterialTheme.typography.bodySmall, color = Muted)
    }
}

@Composable private fun ThemePicker() {
    val mode = LocalThemeMode.current
    val select = LocalSetThemeMode.current
    val choices = listOf(Triple(ThemeMode.LIGHT, "สว่าง", PhosphorIcons.Sun),
        Triple(ThemeMode.DARK, "มืด", PhosphorIcons.Moon), Triple(ThemeMode.SYSTEM, "ตามระบบ", PhosphorIcons.DeviceMobile))
    val largeText = LocalDensity.current.fontScale > 1.2f
    @Composable fun Option(value: ThemeMode, label: String, icon: ImageVector, modifier: Modifier) {
        val selected = value == mode
        Surface(modifier.selectable(selected, role = Role.RadioButton, onClick = { select(value) })
            .testTag("theme-${value.name.lowercase()}"), shape = RoundedCornerShape(16.dp),
            color = if (selected) PinkSoft else Canvas, border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) PinkInk else Line)) {
            if (largeText) Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(icon, null, tint = if (selected) PinkInk else Muted)
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                if (selected) Icon(PhosphorIcons.CheckCircle, null, tint = PinkInk)
            } else Column(Modifier.padding(horizontal = 4.dp, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, null, Modifier.size(26.dp), tint = if (selected) PinkInk else Muted)
                Text(label, style = MaterialTheme.typography.labelMedium, color = if (selected) PinkInk else Muted)
            }
        }
    }
    if (largeText) Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        choices.forEach { (value, label, icon) -> Option(value, label, icon, Modifier.fillMaxWidth()) }
    } else Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        choices.forEach { (value, label, icon) -> Option(value, label, icon, Modifier.weight(1f)) }
    }
}
