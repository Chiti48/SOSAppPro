package com.sosapppro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sosapppro.data.*
import com.sosapppro.location.LocationPoint
import com.sosapppro.location.openLocationMap
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable internal fun RescueScreen(
    user: UserEntity?, messages: List<MessageEntity>, cases: List<RescueCase>, running: Boolean,
    connected: Int, busy: Boolean, now: Long, connectedNodes: Set<String>, fix: Fix?, locating: Boolean,
    actions: SosActions, back: () -> Unit,
) {
    var filter by rememberSaveable { mutableStateOf(RescueFilter.ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    var nearest by rememberSaveable { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    val ready = user?.let { it.rescuer && !it.deleted } == true
    val received = messages.filter { !it.mine && !it.deleted }
    val records = cases.associateBy { it.messageId }
    val bodies = received.associate { it.id to it.signed().body }
    val distances = bodies.mapValues { (_, body) -> rescueDistanceKm(fix, body.latitude, body.longitude, now) }
    val freshFix = fix != null && now - fix.capturedAt in 0..300_000
    val shown = received.filter { message ->
        val body = bodies.getValue(message.id)
        rescueMatches(message, records[message.id]?.stage ?: RescueStage.NEW, filter, now) &&
            (query.isBlank() || body.authorName.contains(query.trim(), true) || body.text.contains(query.trim(), true))
    }.let { list -> if (nearest && freshFix) list.sortedWith(compareBy<MessageEntity> { distances[it.id] ?: Double.MAX_VALUE }.thenByDescending { it.updatedAt })
        else list.sortedByDescending { it.updatedAt } }
    Column(Modifier.widthIn(max = 680.dp).fillMaxSize().testTag("rescue-screen")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(back, Modifier.testTag("rescue-back")) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "กลับหน้าภาพรวม") }
            Column(Modifier.weight(1f)) {
                Text("ศูนย์กู้ภัย", style = MaterialTheme.typography.headlineMedium)
                Text("จัดการเหตุ SOS และภารกิจของคุณ", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            IconButton(actions.refreshRescue, enabled = !busy, modifier = Modifier.testTag("rescue-refresh")) {
                Icon(Icons.Outlined.Refresh, "ตรวจข้อมูลล่าสุด", tint = NearbyBlue)
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(Modifier.fillMaxSize().testTag("rescue-list"), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Surface(shape = RoundedCornerShape(26.dp), color = Ink) {
                    Row(Modifier.fillMaxWidth().background(Brush.linearGradient(
                        if (ready && running) listOf(Color(0xFF125A91), Color(0xFF007A78)) else listOf(Ink, Color(0xFF526B85))))
                        .padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Outlined.HealthAndSafety, null, Modifier.size(38.dp), tint = Color.White)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(if (ready) "พร้อมช่วยเหลือ" else "เปิดโหมดช่วยเหลือ", style = MaterialTheme.typography.titleLarge, color = Color.White)
                            Text(when { !ready -> "ดูเหตุและเตรียมรับเคส"; !running -> "รอเปิดเครือข่ายใกล้ตัว"; else -> "เปิดรับข้อมูล • $connected เครื่องเชื่อมต่อ" },
                                style = MaterialTheme.typography.bodySmall, color = Color.White)
                        }
                        Switch(ready, actions.setRescuer, enabled = user != null && !user.deleted && !busy,
                            modifier = Modifier.testTag("rescue-presence-toggle"),
                            colors = SwitchDefaults.colors(checkedTrackColor = Color.White, checkedThumbColor = SafeGreen))
                    }
                }
            }
            item {
                RescueLine(Icons.Outlined.VerifiedUser, "ผู้ช่วยเหลือทั่วไป • ยังไม่มีการยืนยันหน่วยงาน")
                if (!running) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.WifiTethering, null, tint = Muted)
                        Text("เครือข่ายใกล้ตัวปิดอยู่", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        TextButton({ actions.relay(true) }, enabled = !busy, modifier = Modifier.testTag("rescue-network")) {
                            Text("เปิดเครือข่าย")
                        }
                    }
                }
            }
            item {
                Text("ภาพรวมการช่วยเหลือ", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    RescueMetric(Modifier.weight(1f), "รอรับเคส", received.count { rescueMatches(it, records[it.id]?.stage ?: RescueStage.NEW, RescueFilter.NEW, now) }, Icons.Outlined.NotificationsActive, SosRed) { filter = RescueFilter.NEW }
                    RescueMetric(Modifier.weight(1f), "กำลังช่วย", received.count { records[it.id]?.stage == RescueStage.HELPING }, Icons.Outlined.VolunteerActivism, NearbyBlue) { filter = RescueFilter.HELPING }
                    RescueMetric(Modifier.weight(1f), "เสร็จสิ้น", received.count { records[it.id]?.stage == RescueStage.DONE }, Icons.Outlined.TaskAlt, SafeGreen) { filter = RescueFilter.DONE }
                }
                Spacer(Modifier.height(10.dp))
                Text("บันทึกเคสเฉพาะบัญชีนี้บนเครื่อง • ประสานผู้แจ้งผ่านแชต",
                    style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("รายการแจ้งเหตุ", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    Text("${shown.size} / ${received.size} รายการ", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(query, { query = it }, modifier = Modifier.fillMaxWidth().testTag("rescue-search"),
                    placeholder = { Text("ค้นหาผู้ส่ง / รายละเอียดเหตุ") }, leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    singleLine = true, shape = RoundedCornerShape(16.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RescueFilter.entries.forEach { option ->
                        FilterChip(filter == option, { filter = option }, label = { Text(option.label) }, modifier = Modifier.testTag("rescue-filter-${option.name}"))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(nearest && freshFix, { nearest = !nearest }, enabled = freshFix,
                        label = { Text("ใกล้ฉันก่อน") }, leadingIcon = { Icon(Icons.Outlined.NearMe, null, Modifier.size(16.dp)) }, modifier = Modifier.testTag("rescue-nearest"))
                    TextButton(actions.location, enabled = !locating && !busy, modifier = Modifier.testTag("rescue-location")) {
                        Text(if (locating) "กำลังหาพิกัด…" else if (freshFix) "อัปเดตพิกัดฉัน" else "ใช้ตำแหน่งฉัน")
                    }
                }
                Text(if (nearest && freshFix) "ระยะเส้นตรงจากพิกัดที่แนบ • ไม่ใช่ระยะเดินทาง" else "เรียงข้อมูลอัปเดตล่าสุดก่อน • รับ SOS ผ่านเครือข่ายใกล้ตัว",
                    style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            if (shown.isEmpty()) item {
                RescuePanel {
                    Icon(Icons.Outlined.Inbox, null, Modifier.size(32.dp), tint = Muted)
                    Text(if (received.isEmpty()) "ยังไม่มีเหตุ SOS ที่ได้รับ" else "ไม่พบเหตุที่ตรงกับตัวกรอง", style = MaterialTheme.typography.titleMedium)
                    Text(if (received.isEmpty()) "เปิดเครือข่ายใกล้ตัวเพื่อรับคำขอจากอุปกรณ์รอบตัว" else "ลองเปลี่ยนตัวกรองหรือคำค้นหา", color = Muted)
                }
            }
            items(shown, key = { it.id }) { message ->
                RescueIncident(message, records[message.id], now, connectedNodes, distances[message.id],
                    expanded == message.id, ready, busy, actions) { expanded = if (expanded == message.id) null else message.id }
            }
        }
    }
}

@Composable private fun RescueMetric(modifier: Modifier, title: String, count: Int, icon: ImageVector, tint: Color, onClick: () -> Unit) {
    Surface(onClick, modifier, shape = RoundedCornerShape(20.dp), color = Color.White, border = BorderStroke(1.dp, Line)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, null, tint = tint)
            Text("$count", style = MaterialTheme.typography.headlineLarge)
            Text(title, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
    }
}

@Composable private fun RescuePanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = Color.White, border = BorderStroke(1.dp, Line)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable private fun RescueLine(icon: ImageVector, text: String, tint: Color = Muted) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, null, Modifier.size(18.dp), tint = tint)
        Text(text, style = MaterialTheme.typography.bodySmall, color = tint)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun RescueIncident(message: MessageEntity, record: RescueCase?, now: Long, connectedNodes: Set<String>,
    distance: Double?, expanded: Boolean, ready: Boolean, busy: Boolean, actions: SosActions, toggle: () -> Unit) {
    val body = message.signed().body
    val stage = record?.stage ?: RescueStage.NEW
    val status = message.displayStatus(now, connectedNodes)
    val current = message.isCurrentRequest(now)
    val context = LocalContext.current
    var note by rememberSaveable(message.id, record?.note) { mutableStateOf(record?.note.orEmpty()) }
    val statusText = when (status) {
        SosStatus.CLOSED -> "ผู้ส่งปิดคำขอแล้ว"
        SosStatus.EXPIRED -> "ข้อมูลหมดอายุ • รออัปเดต"
        SosStatus.UNCONFIRMED -> "รอยืนยันสถานะผู้ส่ง"
        SosStatus.ACTIVE -> "ผู้ส่งเชื่อมต่ออยู่"
    }
    val tint = when { !current -> Muted; stage == RescueStage.DONE -> SafeGreen; stage == RescueStage.NEW -> SosRed; else -> NearbyBlue }
    RescuePanel(Modifier.testTag("rescue-case-${message.id}")) {
        Surface(onClick = toggle, color = Color.Transparent, modifier = Modifier.fillMaxWidth().testTag("rescue-expand-${message.id}")) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(shape = RoundedCornerShape(14.dp), color = if (current) BlueSoft else Canvas) {
                    Icon(if (current) Icons.Outlined.NotificationsActive else Icons.Outlined.History, null, Modifier.padding(12.dp), tint = tint)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(body.authorName, style = MaterialTheme.typography.titleMedium)
                    Text(body.text, maxLines = if (expanded) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                }
                Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, "รายละเอียดเหตุ", tint = NearbyBlue)
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(color = if (stage == RescueStage.DONE) GreenSoft else Canvas, shape = RoundedCornerShape(8.dp)) {
                Text(if (stage == RescueStage.NEW && !current) "ข้อมูลเดิม" else stage.label,
                    Modifier.padding(horizontal = 10.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium, color = tint)
            }
            Text(statusText, Modifier.padding(vertical = 6.dp).testTag("rescue-source-${message.id}"),
                style = MaterialTheme.typography.bodySmall, color = if (status == SosStatus.UNCONFIRMED) Amber else Muted)
        }
        RescueLine(Icons.Outlined.Schedule, "อัปเดต ${rescueTime(message.updatedAt)}")
        RescueLine(Icons.Outlined.LocationOn, when {
            body.latitude == null || body.longitude == null -> "ไม่มีพิกัดแนบ"
            distance != null -> "≈ ${if (distance < 1) "${(distance * 1000).toInt()} ม." else String.format(Locale.US, "%.1f กม.", distance)} • จากพิกัดที่แนบ"
            else -> "มีพิกัดแนบ • เปิดดูตำแหน่งได้"
        })
        if (expanded) {
            HorizontalDivider(color = Line)
            if (body.capturedAt != null) RescueLine(Icons.Outlined.MyLocation,
                "พิกัดเมื่อ ${rescueTime(body.capturedAt)} • คลาดเคลื่อน ±${body.accuracy?.toInt() ?: 0} ม.")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Button({ actions.openDirectChat(message) }, modifier = Modifier.testTag("rescue-chat-${message.id}")) {
                    Icon(Icons.Outlined.ChatBubbleOutline, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("แชตผู้แจ้ง")
                }
                OutlinedButton({
                    if (body.latitude != null && body.longitude != null && body.capturedAt != null) {
                        openLocationMap(context, "sos", body.id, body.originNodeId,
                            LocationPoint(body.id, body.latitude, body.longitude, body.accuracy ?: 0f, body.capturedAt, body.revision, active = body.active), body.authorName)
                    }
                }, enabled = body.latitude != null && body.longitude != null && body.capturedAt != null, modifier = Modifier.testTag("rescue-map-${message.id}")) {
                    Icon(Icons.Outlined.Map, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("พิกัด / นำทาง")
                }
            }
            Text("ภารกิจของฉัน", style = MaterialTheme.typography.titleSmall)
            Text("สถานะนี้บันทึกบนเครื่องของคุณ และไม่ปิด SOS ของผู้แจ้ง", style = MaterialTheme.typography.bodySmall, color = Muted)
            if (stage == RescueStage.NEW && !current) Text("คำขอปิดแล้วหรือข้อมูลหมดอายุ • ติดต่อผู้แจ้งเพื่อยืนยันก่อนรับเคสใหม่", color = Muted, style = MaterialTheme.typography.bodySmall)
            if (stage == RescueStage.NEW && current && !ready) Text("เปิดโหมดช่วยเหลือเพื่อรับเคส", color = Amber, style = MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when (stage) {
                    RescueStage.NEW -> Button({ actions.setRescueStage(message.id, RescueStage.ACCEPTED) }, enabled = current && ready && !busy,
                        modifier = Modifier.testTag("rescue-accept-${message.id}")) { Text("รับเคสนี้") }
                    RescueStage.ACCEPTED -> Button({ actions.setRescueStage(message.id, RescueStage.HELPING) }, enabled = !busy,
                        modifier = Modifier.testTag("rescue-help-${message.id}")) { Text("เริ่มช่วยเหลือ") }
                    else -> Unit
                }
                if (stage == RescueStage.ACCEPTED || stage == RescueStage.HELPING) Button({ actions.setRescueStage(message.id, RescueStage.DONE) }, enabled = !busy,
                    modifier = Modifier.testTag("rescue-done-${message.id}"), colors = ButtonDefaults.buttonColors(containerColor = SafeGreen)) { Text("บันทึกเสร็จสิ้น") }
                if (stage != RescueStage.NEW) TextButton({ actions.setRescueStage(message.id, RescueStage.NEW) }, enabled = !busy,
                    modifier = Modifier.testTag("rescue-release-${message.id}")) { Text(if (stage == RescueStage.DONE) "กลับไปรอรับเคส" else "คืนเคส") }
            }
            OutlinedTextField(note, { note = it.take(500) }, modifier = Modifier.fillMaxWidth().testTag("rescue-note-${message.id}"),
                label = { Text("บันทึกภารกิจส่วนตัว") }, placeholder = { Text("เช่น จุดนัดพบ สิ่งของที่ต้องเตรียม") },
                minLines = 2, maxLines = 5, supportingText = { Text("${note.length}/500 • เก็บในบัญชีนี้บนเครื่อง") })
            OutlinedButton({ actions.saveRescueNote(message.id, note) }, enabled = !busy && note.trim() != record?.note.orEmpty(),
                modifier = Modifier.testTag("rescue-save-note-${message.id}")) { Text("บันทึกภารกิจ") }
            record?.let { Text("บันทึกภารกิจล่าสุด ${rescueTime(it.updatedAt)}", color = Muted, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

private fun rescueTime(time: Long) = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(time))
