package com.sosapppro.ui

import com.sosapppro.ui.icons.PhosphorIcons
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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
    Column(Modifier.widthIn(max = 640.dp).fillMaxSize().testTag("rescue-screen")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(back, Modifier.testTag("rescue-back")) { Icon(PhosphorIcons.ArrowLeft, "กลับหน้าภาพรวม") }
            Icon(PhosphorIcons.Siren, null, Modifier.size(24.dp), tint = SosRed)
            Text("ศูนย์กู้ภัย", Modifier.weight(1f).padding(start = 10.dp), style = MaterialTheme.typography.headlineSmall)
            IconButton(actions.refreshRescue, enabled = !busy, modifier = Modifier.testTag("rescue-refresh")) {
                Icon(PhosphorIcons.ArrowClockwise, "ตรวจข้อมูลล่าสุด", tint = PinkInk)
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(Modifier.fillMaxSize().testTag("rescue-list"),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                RescuePanel {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        IconTile(if (ready) PhosphorIcons.ShieldPlus else PhosphorIcons.Moon,
                            if (ready) SafeGreen else PinkInk, if (ready) GreenSoft else PinkSoft, size = 44)
                        Column(Modifier.weight(1f)) {
                            Text(if (ready) "เปิดโหมดกู้ภัย" else "ปิดโหมดกู้ภัย", style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold, modifier = Modifier.testTag("rescue-mode-label"))
                            Text(if (ready) "พร้อมรับเคสใหม่" else "พักรับเคสชั่วคราว",
                                style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                        Switch(ready, actions.setRescuer, enabled = user != null && !user.deleted && !busy,
                            colors = SwitchDefaults.colors(checkedTrackColor = SafeGreen, checkedThumbColor = MaterialTheme.colorScheme.surface),
                            thumbContent = { Icon(if (ready) PhosphorIcons.Check else PhosphorIcons.X, null, Modifier.size(16.dp)) },
                            modifier = Modifier.testTag("rescue-presence-toggle").semantics {
                                contentDescription = "โหมดกู้ภัย"
                                stateDescription = if (ready) "เปิด พร้อมรับเคส" else "ปิด พักรับเคส"
                            })
                    }
                    HorizontalDivider(color = Line)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(PhosphorIcons.User, null, Modifier.size(16.dp), tint = Muted)
                        Text("อาสาทั่วไป", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Muted)
                        if (running) {
                            StatusPill("เชื่อมต่อ $connected เครื่อง", PhosphorIcons.Broadcast, SafeGreen, GreenSoft)
                        } else {
                            TextButton({ actions.relay(true) }, enabled = !busy, modifier = Modifier.testTag("rescue-network")) {
                                Icon(PhosphorIcons.WifiSlash, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("เชื่อมต่อ")
                            }
                        }
                    }
                }
            }
            item {
                val pink = lerp(BrandPink, MaterialTheme.colorScheme.surface, .25f)
                SearchSection(tag = "rescue", title = "รายการแจ้งเหตุ", badge = "${shown.size} รายการ",
                    searchHint = "ค้นหาเหตุ / ชื่อผู้แจ้ง", search = query, onSearch = { query = it },
                    accent = PinkInk, accentBackground = pink) {
                    RescueListControls(filter = filter, onFilter = { filter = it }, count = { option ->
                        received.count { rescueMatches(it, records[it.id]?.stage ?: RescueStage.NEW, option, now) }
                    }, accentBackground = pink, nearest = nearest && freshFix, locating = locating, sortEnabled = !busy && !locating) {
                        nearest = !(nearest && freshFix)
                        if (nearest && !freshFix) actions.location()
                    }
                    if (shown.isEmpty()) {
                        val (title, detail) = when {
                            received.isEmpty() -> "ยังไม่มีเหตุ SOS ที่ได้รับ" to "เหตุที่ได้รับผ่านเครือข่ายจะแสดงที่นี่"
                            query.isNotBlank() -> "ไม่พบเหตุที่ตรงกับคำค้นหา" to "ลองเปลี่ยนชื่อผู้แจ้งหรือคำที่ใช้ค้นหา"
                            else -> "ยังไม่มีเหตุในสถานะนี้" to "เลือกทั้งหมดเพื่อดูเหตุในสถานะอื่น"
                        }
                        SectionEmptyState(title, detail, Modifier.testTag("rescue-empty")) { SosInboxIllustration() }
                    }
                }
            }
            items(shown, key = { it.id }) { message ->
                RescueIncident(message, records[message.id], now, connectedNodes, distances[message.id],
                    expanded == message.id, ready, busy, actions) { expanded = if (expanded == message.id) null else message.id }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun RescueListControls(filter: RescueFilter, onFilter: (RescueFilter) -> Unit,
    count: (RescueFilter) -> Int, accentBackground: Color, nearest: Boolean, locating: Boolean,
    sortEnabled: Boolean, toggleNearest: () -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    val padding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        FlowRow(maxItemsInEachRow = if (maxWidth < 280.dp || LocalDensity.current.fontScale > 1.3f) 1 else 2,
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                Button({ menuOpen = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .testTag("rescue-filter-menu"), shape = shape, contentPadding = padding,
                    colors = ButtonDefaults.buttonColors(containerColor = accentBackground, contentColor = PinkInk)) {
                    Icon(PhosphorIcons.ListBullets, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(filter.label, style = MaterialTheme.typography.labelMedium)
                    Icon(PhosphorIcons.CaretDown, "เลือกสถานะเคส", Modifier.padding(start = 4.dp).size(14.dp))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false },
                    shape = shape, containerColor = MaterialTheme.colorScheme.surface) {
                    RescueFilter.entries.forEach { option ->
                        DropdownMenuItem(text = { Text(option.label) }, onClick = {
                            onFilter(option)
                            menuOpen = false
                        }, leadingIcon = {
                            if (filter == option) Icon(PhosphorIcons.Check, "เลือกแล้ว", tint = PinkInk)
                        }, trailingIcon = { Text(count(option).toString(), color = Muted) },
                            modifier = Modifier.testTag("rescue-filter-${option.name}"))
                    }
                }
            }
            OutlinedButton(toggleNearest, enabled = sortEnabled,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("rescue-nearest").semantics {
                    contentDescription = "เรียงเหตุใกล้ฉัน"
                    toggleableState = ToggleableState(nearest)
                }, shape = shape, contentPadding = padding, border = BorderStroke(1.dp, if (nearest) accentBackground else Line),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = if (nearest) accentBackground else Color.Transparent,
                    contentColor = if (nearest) PinkInk else Muted)) {
                if (locating) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Icon(PhosphorIcons.NavigationArrow, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (locating) "กำลังหาพิกัด" else "ใกล้ฉันก่อน", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable private fun RescuePanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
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
                IconTile(if (current) PhosphorIcons.FirstAidKit else PhosphorIcons.ClockCounterClockwise,
                    tint, if (current) PinkSoft else Canvas)
                Column(Modifier.weight(1f)) {
                    Text(body.authorName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(statusText, Modifier.testTag("rescue-source-${message.id}"), style = MaterialTheme.typography.bodySmall,
                        color = if (status == SosStatus.UNCONFIRMED) Amber else Muted)
                }
                Icon(if (expanded) PhosphorIcons.CaretUp else PhosphorIcons.CaretDown, "รายละเอียดเหตุ", Modifier.size(20.dp), tint = Muted)
            }
        }
        Text(body.text, maxLines = if (expanded) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
        Surface(shape = RoundedCornerShape(50),
            color = when { !current -> Canvas; stage == RescueStage.DONE -> GreenSoft; else -> PinkSoft }) {
            Text(if (stage == RescueStage.NEW && !current) "ข้อมูลเดิม" else stage.label,
                Modifier.padding(horizontal = 12.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium, color = tint)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            RescueLine(PhosphorIcons.Clock, rescueTime(message.updatedAt))
            RescueLine(PhosphorIcons.MapPin, when {
                body.latitude == null || body.longitude == null -> "ไม่มีพิกัดแนบ"
                distance != null -> "≈ ${if (distance < 1) "${(distance * 1000).toInt()} ม." else String.format(Locale.US, "%.1f กม.", distance)} (เส้นตรง)"
                else -> "มีพิกัด"
            })
        }
        if (expanded && body.capturedAt != null) {
            RescueLine(PhosphorIcons.Crosshair,
                "${rescueTime(body.capturedAt)} • ±${body.accuracy?.toInt() ?: 0} ม.")
        }
        HorizontalDivider(color = Line)
        if (stage == RescueStage.NEW && current && !ready) {
            Text("เปิดโหมดกู้ภัยเพื่อรับเคส", color = Amber, style = MaterialTheme.typography.bodySmall)
        }
        val shape = RoundedCornerShape(14.dp)
        val padding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton({ actions.openDirectChat(message) }, shape = shape, contentPadding = padding,
                border = BorderStroke(1.dp, Line), modifier = Modifier.testTag("rescue-chat-${message.id}")) {
                Icon(PhosphorIcons.ChatCircle, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("แชต")
            }
            OutlinedButton({
                if (body.latitude != null && body.longitude != null && body.capturedAt != null) {
                    openLocationMap(context, "sos", body.id, body.originNodeId,
                        LocationPoint(body.id, body.latitude, body.longitude, body.accuracy ?: 0f, body.capturedAt, body.revision, active = body.active), body.authorName)
                }
            }, enabled = body.latitude != null && body.longitude != null && body.capturedAt != null,
                shape = shape, contentPadding = padding, border = BorderStroke(1.dp, Line), modifier = Modifier.testTag("rescue-map-${message.id}")) {
                Icon(PhosphorIcons.MapTrifold, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("แผนที่")
            }
            when (stage) {
                RescueStage.NEW -> Button({ actions.setRescueStage(message.id, RescueStage.ACCEPTED) },
                    shape = shape, contentPadding = padding, colors = pinkButtonColors(), enabled = current && ready && !busy,
                    modifier = Modifier.testTag("rescue-accept-${message.id}")) { Text("รับเคส") }
                RescueStage.ACCEPTED -> Button({ actions.setRescueStage(message.id, RescueStage.HELPING) },
                    shape = shape, contentPadding = padding, colors = pinkButtonColors(), enabled = !busy,
                    modifier = Modifier.testTag("rescue-help-${message.id}")) { Text("เริ่มช่วย") }
                else -> Unit
            }
            if (stage == RescueStage.ACCEPTED || stage == RescueStage.HELPING) {
                Button({ actions.setRescueStage(message.id, RescueStage.DONE) }, enabled = !busy,
                    shape = shape, contentPadding = padding, modifier = Modifier.testTag("rescue-done-${message.id}"),
                    colors = ButtonDefaults.buttonColors(containerColor = GreenSoft, contentColor = SafeGreen)) { Text("เสร็จสิ้น") }
            }
            if (stage != RescueStage.NEW) {
                IconButton({ actions.setRescueStage(message.id, RescueStage.NEW) }, enabled = !busy,
                    modifier = Modifier.testTag("rescue-release-${message.id}")) {
                    Icon(PhosphorIcons.ArrowCounterClockwise, if (stage == RescueStage.DONE) "กลับไปรอรับเคส" else "คืนเคส")
                }
            }
        }
        if (expanded) {
            HorizontalDivider(color = Line)
            OutlinedTextField(note, { note = it.take(500) }, modifier = Modifier.fillMaxWidth().testTag("rescue-note-${message.id}"),
                label = { Text("โน้ตส่วนตัว") }, shape = shape, minLines = 2, maxLines = 5,
                trailingIcon = {
                    IconButton({ actions.saveRescueNote(message.id, note) }, enabled = !busy && note.trim() != record?.note.orEmpty(),
                        modifier = Modifier.testTag("rescue-save-note-${message.id}")) {
                        Icon(PhosphorIcons.FloppyDisk, "บันทึกโน้ต")
                    }
                })
        }
    }
}

private fun rescueTime(time: Long) = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(time))
