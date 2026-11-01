package com.sosapppro.ui

import com.sosapppro.ui.icons.PhosphorIcons
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sosapppro.data.UserEntity

@Composable internal fun RescuerCount(count: Int) {
    val tint = if (count > 0) SafeGreen else Muted
    Surface(shape = RoundedCornerShape(16.dp),
        color = if (count > 0) GreenSoft else MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.testTag("home-rescuer-count").semantics(mergeDescendants = true) {
            contentDescription = "เครื่องใกล้ตัวที่เปิดโหมดกู้ภัย $count เครื่อง"
            liveRegion = LiveRegionMode.Polite
        }) {
        Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(PhosphorIcons.ShieldPlus, null, Modifier.size(24.dp), tint = tint)
            Text("$count", style = MaterialTheme.typography.titleLarge, color = tint)
        }
    }
}

@Composable internal fun StatusControls(running: Boolean, ready: Boolean, connected: Int,
    onNetwork: (Boolean) -> Unit, openRescue: () -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(PhosphorIcons.Broadcast, null, tint = PinkInk)
                Column(Modifier.weight(1f)) {
                    Text("เครือข่ายใกล้ตัว", style = MaterialTheme.typography.titleSmall)
                    Text(if (running) "กำลังค้นหา • เชื่อมต่อ $connected เครื่อง" else "เปิดเพื่อรับและส่งต่อ SOS",
                        style = MaterialTheme.typography.bodySmall, color = if (running) PinkInk else Muted)
                }
                Switch(running, onNetwork, modifier = Modifier.testTag("relay-toggle"))
            }
            HorizontalDivider(color = Line)
            Surface(onClick = openRescue, modifier = Modifier.testTag("open-rescue"),
                shape = RoundedCornerShape(14.dp), color = Color.Transparent) {
            Row(Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(PhosphorIcons.ShieldPlus, null, tint = if (ready) SafeGreen else Muted)
                Column(Modifier.weight(1f)) {
                    Text("ศูนย์กู้ภัย", style = MaterialTheme.typography.titleMedium)
                    Text(if (ready) "เปิดโหมดกู้ภัย • พร้อมรับเคส" else "ปิดโหมดกู้ภัย • พักรับเคส",
                        style = MaterialTheme.typography.bodySmall, color = if (ready) SafeGreen else Muted)
                }
                Icon(PhosphorIcons.CaretRight, null, tint = PinkInk)
            }
            }
        }
    }
}

@Composable internal fun SosCategories(draft: String, enabled: Boolean, onSelect: (String) -> Unit) {
    val labels = listOf("บาดเจ็บ", "ติดอยู่ในพื้นที่", "ต้องการอพยพ", "ต้องการน้ำ / อาหาร")
    val icons = listOf(PhosphorIcons.FirstAidKit, PhosphorIcons.Waves, PhosphorIcons.PersonSimpleRun, PhosphorIcons.Drop)
    val colors = listOf(SosRed, Amber, if (LocalDarkAppearance.current) Color(0xFFC5A7FF) else Color(0xFF6530CB), PinkInk)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(2) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(2) { column ->
                    val index = row * 2 + column
                    val chosen = draft == labels[index]
                    Surface(onClick = { onSelect(labels[index]) }, enabled = enabled,
                        modifier = Modifier.weight(1f).semantics { selected = chosen },
                        shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(if (chosen) 2.dp else 1.dp, if (chosen) MaterialTheme.colorScheme.primary else Color.Transparent)) {
                        Column(Modifier.padding(16.dp).heightIn(min = 78.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Icon(icons[index], null, tint = colors[index], modifier = Modifier.size(28.dp))
                                if (chosen) Icon(PhosphorIcons.CheckCircle, "เลือกแล้ว", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            }
                            Text(labels[index], color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable internal fun RescueId(profile: UserEntity) {
    val ready = profile.rescuer && !profile.deleted
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(52.dp).background(if (ready) SafeGreen else BrandPink, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(PhosphorIcons.User, null, tint = if (ready) if (LocalDarkAppearance.current) Color(0xFF123321) else Color.White else OnPink, modifier = Modifier.size(30.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text("RESCUE ID • โปรไฟล์ในแอป", style = MaterialTheme.typography.labelSmall, color = if (ready) SafeGreen else PinkInk)
                    Text(profile.displayName.ifBlank { "ยังไม่มีชื่อโปรไฟล์" }, style = MaterialTheme.typography.headlineSmall, color = Ink)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (ready) Box(Modifier.size(10.dp).background(ReadyGreen, CircleShape))
                Text(if (ready) "พร้อมช่วยเหลือ • ระบุด้วยตนเอง" else "ใช้ระบุตัวตนเมื่อขอความช่วยเหลือ",
                    color = if (ready) SafeGreen else Ink, style = MaterialTheme.typography.titleSmall)
            }
            Text(if (profile.syncedRevision == profile.revision) "โปรไฟล์ซิงก์แล้ว" else "โปรไฟล์บันทึกในเครื่อง",
                style = MaterialTheme.typography.bodySmall, color = Muted)
        }
    }
}
