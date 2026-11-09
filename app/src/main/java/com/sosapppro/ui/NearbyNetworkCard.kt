package com.sosapppro.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sosapppro.relay.*
import com.sosapppro.ui.icons.AppIcons
import com.sosapppro.ui.icons.PhosphorIcons

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable internal fun NearbyNetworkCard(localId: String, localName: String, peers: List<Peer>,
    links: Map<String, String>, nodes: List<NearbyNode>, reports: Map<String, DeviceReport>,
    running: Boolean, status: String, now: Long, search: ConnectionSearch, traces: List<TraceEntity> = emptyList(),
    scan: () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var showKnown by rememberSaveable { mutableStateOf(false) }
    val ready = if (running) peers.filter { it.connected && links.containsKey(it.id) }.distinctBy { links[it.id] } else emptyList()
    val directIds = ready.mapNotNull { links[it.id] }.toSet()
    val indirect = (reports.keys + nodes.map { it.nodeId }).distinct().filter { it != localId && it !in directIds }
    fun name(id: String): String {
        if (id == localId) return localName.ifBlank { "ผู้ใช้ชั่วคราว" }
        return reports[id]?.packet?.body?.name?.takeIf { it.isNotBlank() }
            ?: nodes.firstOrNull { it.nodeId == id }?.name?.takeIf { it.isNotBlank() }
            ?: peers.firstOrNull { it.connected && links[it.id] == id && it.name.isNotBlank() }?.name
            ?: "ยังไม่ทราบชื่อ"
    }
    Panel(Modifier.testTag("network-summary").clip(RoundedCornerShape(20.dp))
        .clickable(role = Role.Button, onClickLabel = "ดูเครื่องที่เชื่อมต่อ") { expanded = true }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Phone, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(10.dp))
            Text("เครือข่ายของคุณ", modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium)
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(PhosphorIcons.CaretRight, null)
            }
        }
        traces.firstOrNull { it.expiresAt > now }?.let { latest ->
            val rows = traces.filter { it.rootId == latest.rootId }
            Text(if (latest.trace().root.category == "SOS") "SOS • ดูเส้นทางส่งต่อ" else traceLabel(tracePaths(rows, now)),
                style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        ConnectionSearchButton(search, scan, "network-scan")
    }
    if (expanded) ModalBottomSheet(onDismissRequest = { expanded = false },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("เครื่องที่เชื่อมต่อ", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                IconButton(onClick = { expanded = false }) { Icon(PhosphorIcons.X, "ปิด") }
            }
            HopTraceList(traces, now, localId, ::name)
            NetworkDeviceRow(localName.ifBlank { "ผู้ใช้ชั่วคราว" }, "เครื่องนี้", "network-local", true) {
                Text("รหัส ${localId.take(8).ifBlank { "—" }}", color = Muted)
                BatteryLine(reports[localId], now)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !showKnown, onClick = { showKnown = false }, label = { Text("เชื่อมต่ออยู่ ${ready.size}") },
                    leadingIcon = { Icon(PhosphorIcons.WifiHigh, null, Modifier.size(18.dp)) })
                FilterChip(selected = showKnown, onClick = { showKnown = true }, label = { Text("เครื่องที่รู้จัก ${indirect.size}") },
                    modifier = Modifier.testTag("network-known-tab"),
                    leadingIcon = { Icon(PhosphorIcons.ClockCounterClockwise, null, Modifier.size(18.dp)) })
            }
            if (!showKnown) {
                if (ready.isEmpty()) Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface) {
                    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(PhosphorIcons.WifiSlash, null, Modifier.size(48.dp), tint = Muted)
                        Text("ยังไม่มีเครื่องเชื่อมต่อ", style = MaterialTheme.typography.titleMedium)
                        Text(if (running) "เปิด SOSAppPro แล้วแตะ “ค้นหาการเชื่อมต่อ” บนอีกเครื่อง"
                            else "แตะ “ค้นหาการเชื่อมต่อ” บนทั้งสองเครื่อง",
                            style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                }
                peers.forEach { peer ->
                    val node = links[peer.id]
                    val verified = running && peer.connected && node != null
                    val label = when {
                        !running -> "เครือข่ายปิดอยู่"
                        verified -> "เชื่อมต่อแล้ว"
                        peer.connected -> "กำลังยืนยัน"
                        peer.stage == PeerStage.RETRYING -> "กำลังเชื่อมต่อใหม่"
                        peer.stage == PeerStage.FOUND -> "พบอุปกรณ์"
                        else -> "กำลังเชื่อมต่อ"
                    }
                    NetworkDeviceRow(if (verified) name(node!!) else peer.name.ifBlank { "อุปกรณ์ใกล้ตัว" }, label,
                        "network-peer-${peer.id}") {
                        Text(if (verified) "รหัส ${node!!.take(8)} • เชื่อมตรง" else "จุดเชื่อมต่อ ${peer.id} • ยังไม่ยืนยัน", color = Muted)
                        BatteryLine(if (verified) reports[node] else null, now)
                        if (verified) reports[node]?.takeIf { it.fresh(now) }?.let { report ->
                            val neighbors = report.packet.body.neighbors.filter { it != localId }
                            if (neighbors.isNotEmpty()) Text("เชื่อมต่อกับ ${neighbors.joinToString { name(it) }}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            } else {
                if (indirect.isEmpty()) Text("ยังไม่มีเครื่องที่รู้จัก", color = Muted)
                indirect.forEach { id ->
                    NetworkDeviceRow(name(id), "ไม่ได้เชื่อมตรง", "network-indirect-$id") {
                        Text("รหัส ${id.take(8)}", color = Muted)
                        Text(reports[id]?.viaNode?.takeIf { it != id }?.let { "ได้รับข้อมูลล่าสุดผ่าน ${name(it)} · ${it.take(8)}" }
                            ?: "ยังไม่ยืนยันเส้นทางปัจจุบัน", style = MaterialTheme.typography.bodySmall)
                        BatteryLine(reports[id], now)
                    }
                }
            }
            ConnectionSearchButton(search, { showKnown = false; scan() }, "network-sheet-scan")
            // Keep operational feedback available without filling the list with explanatory copy.
            if (status.isNotBlank()) Text(status, color = Muted, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("relay-status"))
        }
    }
}

@Composable private fun NetworkDeviceRow(name: String, status: String, tag: String, local: Boolean = false,
    details: @Composable ColumnScope.() -> Unit) {
    var open by rememberSaveable(tag) { mutableStateOf(false) }
    Card(onClick = { open = !open }, modifier = Modifier.fillMaxWidth().testTag(tag), shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = if (local) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
                    Icon(AppIcons.Phone, null, Modifier.padding(12.dp).size(26.dp), tint = MaterialTheme.colorScheme.primary)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(status, style = MaterialTheme.typography.bodySmall, color = Muted)
                }
                Icon(if (open) PhosphorIcons.CaretUp else PhosphorIcons.CaretDown, if (open) "ซ่อนรายละเอียด" else "ดูรายละเอียด", tint = Muted)
            }
            if (open) { HorizontalDivider(); details() }
        }
    }
}

@Composable private fun BatteryLine(report: DeviceReport?, now: Long) {
    val body = report?.packet?.body
    val age = body?.let { ((now - it.issuedAt).coerceAtLeast(0) / 1_000) }
    val stale = report != null && !report.fresh(now)
    val text = when {
        body == null -> "แบตเตอรี่ — รอข้อมูลจากเครื่องนี้"
        body.battery < 0 -> "เครื่องนี้ไม่ได้รายงานระดับแบตเตอรี่"
        else -> "แบต${if (stale) "ล่าสุด" else "เตอรี่"} ${body.battery}%${if (body.charging) if (stale) " • ชาร์จขณะรายงาน" else " • กำลังชาร์จ" else ""}"
    }
    Text(text, color = if (!stale && body != null && body.battery in 0..20) SosRed else Muted,
        style = MaterialTheme.typography.bodyMedium)
    if (age != null) Text(if (stale) "ข้อมูลเก่า • ${age / 60} นาทีที่แล้ว" else "อัปเดต ${age} วินาทีที่แล้ว",
        style = MaterialTheme.typography.bodySmall, color = Muted)
}
