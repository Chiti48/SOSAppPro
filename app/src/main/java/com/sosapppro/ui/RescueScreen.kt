package com.sosapppro.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
            }
            IconButton(actions.refreshRescue, enabled = !busy, modifier = Modifier.testTag("rescue-refresh")) {
                Icon(Icons.Outlined.Refresh, "ตรวจข้อมูลล่าสุด", tint = PinkInk)
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(Modifier.fillMaxSize().testTag("rescue-list"), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Surface(shape = RoundedCornerShape(24.dp), color = PinkSoft, border = BorderStroke(1.dp, BrandPink)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Outlined.HealthAndSafety, null, Modifier.size(32.dp), tint = PinkInk)
                            Text(if (ready) "พร้อมช่วยเหลือ" else "พักรับเคส", Modifier.weight(1f),
                                style = MaterialTheme.typography.titleMedium, color = OnPink)
                            Switch(ready, actions.setRescuer, enabled = user != null && !user.deleted && !busy,
                                modifier = Modifier.testTag("rescue-presence-toggle").semantics { contentDescription = "พร้อมช่วยเหลือ" })
                        }
                        HorizontalDivider(color = BrandPink)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.PersonOutline, null, Modifier.size(18.dp), tint = Muted)
                            Text("อาสาทั่วไป", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Muted)
                            if (running) {
                                Icon(Icons.Outlined.WifiTethering, "เครือข่ายเปิดอยู่", Modifier.size(18.dp), tint = SafeGreen)
                                Text("$connected", style = MaterialTheme.typography.labelMedium, color = SafeGreen)
                            } else {
                                TextButton({ actions.relay(true) }, enabled = !busy, modifier = Modifier.testTag("rescue-network")) {
                                    Icon(Icons.Outlined.WifiTetheringOff, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("เชื่อมต่อ")
                                }
                            }
                        }
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("รายการแจ้งเหตุ", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    Text("${shown.size} รายการ", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(query, { query = it }, modifier = Modifier.weight(1f).testTag("rescue-search"),
                        placeholder = { Text("ค้นหาเหตุ") }, leadingIcon = { Icon(Icons.Outlined.Search, null) },
                        singleLine = true, shape = RoundedCornerShape(16.dp))
                    FilledTonalIconToggleButton(nearest && freshFix, {
                        nearest = it
                        if (it && !freshFix) actions.location()
                    }, enabled = !locating && !busy, modifier = Modifier.testTag("rescue-nearest").semantics { contentDescription = "เรียงเหตุใกล้ฉัน" }) {
                        if (locating) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Outlined.NearMe, "เรียงเหตุใกล้ฉัน")
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RescueFilter.entries.forEach { option ->
                        val count = received.count { rescueMatches(it, records[it.id]?.stage ?: RescueStage.NEW, option, now) }
                        FilterChip(filter == option, { filter = option },
                            label = { Text("${option.label} $count") },
                            modifier = Modifier.testTag("rescue-filter-${option.name}"))
                    }
                }
            }
            if (shown.isEmpty()) item {
                RescuePanel {
                    Icon(Icons.Outlined.Inbox, null, Modifier.size(32.dp), tint = Muted)
                    Text(if (received.isEmpty()) "ยังไม่มีเหตุ SOS ที่ได้รับ" else "ไม่พบเหตุที่ตรงกับตัวกรอง", style = MaterialTheme.typography.titleMedium)
                }
            }
            items(shown, key = { it.id }) { message ->
                RescueIncident(message, records[message.id], now, connectedNodes, distances[message.id],
                    expanded == message.id, ready, busy, actions) { expanded = if (expanded == message.id) null else message.id }
            }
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
        SosStatus.CLOSED -> "ปิดคำขอแล้ว"
        SosStatus.EXPIRED -> "หมดอายุ"
        SosStatus.UNCONFIRMED -> "รอยืนยัน"
        SosStatus.ACTIVE -> "ออนไลน์"
    }
    val tint = when { !current -> Muted; stage == RescueStage.DONE -> SafeGreen; stage == RescueStage.NEW -> SosRed; else -> PinkInk }
    RescuePanel(Modifier.testTag("rescue-case-${message.id}")) {
        Surface(onClick = toggle, color = Color.Transparent, modifier = Modifier.fillMaxWidth().testTag("rescue-expand-${message.id}")) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(shape = RoundedCornerShape(14.dp), color = if (current) PinkSoft else Canvas) {
                    Icon(if (current) Icons.Outlined.NotificationsActive else Icons.Outlined.History, null, Modifier.padding(12.dp), tint = tint)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(body.authorName, style = MaterialTheme.typography.titleMedium)
                    Text(body.text, maxLines = if (expanded) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                }
                Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, "รายละเอียดเหตุ", tint = PinkInk)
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
        RescueLine(Icons.Outlined.Schedule, rescueTime(message.updatedAt))
        RescueLine(Icons.Outlined.LocationOn, when {
            body.latitude == null || body.longitude == null -> "ไม่มีพิกัดแนบ"
            distance != null -> "≈ ${if (distance < 1) "${(distance * 1000).toInt()} ม." else String.format(Locale.US, "%.1f กม.", distance)} (เส้นตรง)"
            else -> "มีพิกัด"
        })
        if (expanded) {
            HorizontalDivider(color = Line)
            if (body.capturedAt != null) RescueLine(Icons.Outlined.MyLocation,
                "${rescueTime(body.capturedAt)} • ±${body.accuracy?.toInt() ?: 0} ม.")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FilledTonalIconButton({ actions.openDirectChat(message) }, modifier = Modifier.testTag("rescue-chat-${message.id}")) {
                    Icon(Icons.Outlined.ChatBubbleOutline, "แชตผู้แจ้ง")
                }
                FilledTonalIconButton({
                    if (body.latitude != null && body.longitude != null && body.capturedAt != null) {
                        openLocationMap(context, "sos", body.id, body.originNodeId,
                            LocationPoint(body.id, body.latitude, body.longitude, body.accuracy ?: 0f, body.capturedAt, body.revision, active = body.active), body.authorName)
                    }
                }, enabled = body.latitude != null && body.longitude != null && body.capturedAt != null, modifier = Modifier.testTag("rescue-map-${message.id}")) {
                    Icon(Icons.Outlined.Map, "เปิดแผนที่ / นำทาง")
                }
            }
            Text("ภารกิจส่วนตัว", style = MaterialTheme.typography.titleSmall)
            if (stage == RescueStage.NEW && current && !ready) Text("เปิดโหมดช่วยเหลือเพื่อรับเคส", color = Amber, style = MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when (stage) {
                    RescueStage.NEW -> Button({ actions.setRescueStage(message.id, RescueStage.ACCEPTED) }, colors = pinkButtonColors(), enabled = current && ready && !busy,
                        modifier = Modifier.testTag("rescue-accept-${message.id}")) { Icon(Icons.Outlined.AddTask, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("รับเคส") }
                    RescueStage.ACCEPTED -> Button({ actions.setRescueStage(message.id, RescueStage.HELPING) }, colors = pinkButtonColors(), enabled = !busy,
                        modifier = Modifier.testTag("rescue-help-${message.id}")) { Icon(Icons.Outlined.VolunteerActivism, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("เริ่มช่วย") }
                    else -> Unit
                }
                if (stage == RescueStage.ACCEPTED || stage == RescueStage.HELPING) Button({ actions.setRescueStage(message.id, RescueStage.DONE) }, enabled = !busy,
                    modifier = Modifier.testTag("rescue-done-${message.id}"), colors = ButtonDefaults.buttonColors(containerColor = SafeGreen)) { Icon(Icons.Outlined.TaskAlt, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("เสร็จสิ้น") }
                if (stage != RescueStage.NEW) IconButton({ actions.setRescueStage(message.id, RescueStage.NEW) }, enabled = !busy,
                    modifier = Modifier.testTag("rescue-release-${message.id}")) { Icon(Icons.Outlined.RestartAlt, if (stage == RescueStage.DONE) "กลับไปรอรับเคส" else "คืนเคส") }
            }
            OutlinedTextField(note, { note = it.take(500) }, modifier = Modifier.fillMaxWidth().testTag("rescue-note-${message.id}"),
                label = { Text("โน้ตส่วนตัว") }, minLines = 2, maxLines = 5,
                trailingIcon = {
                    IconButton({ actions.saveRescueNote(message.id, note) }, enabled = !busy && note.trim() != record?.note.orEmpty(),
                        modifier = Modifier.testTag("rescue-save-note-${message.id}")) {
                        Icon(Icons.Outlined.Save, "บันทึกโน้ต")
                    }
                })
        }
    }
}

private fun rescueTime(time: Long) = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(time))
