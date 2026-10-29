package com.sosapppro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.sosapppro.relay.*
import com.sosapppro.ui.icons.PhosphorIcons

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable internal fun NearbyNetworkCard(localId: String, localName: String, peers: List<Peer>,
    links: Map<String, String>, nodes: List<NearbyNode>, reports: Map<String, DeviceReport>,
    running: Boolean, status: String, now: Long, scan: () -> Unit, start: () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val ready = if (running) peers.filter { it.connected && links.containsKey(it.id) }.distinctBy { links[it.id] } else emptyList()
    val directIds = ready.mapNotNull { links[it.id] }.toSet()
    val indirect = (reports.keys + nodes.map { it.nodeId }).distinct().filter { it != localId && it !in directIds }
    fun name(id: String) = if (id == localId) "เครื่องนี้" else
        reports[id]?.packet?.body?.name ?: nodes.firstOrNull { it.nodeId == id }?.name ?: "เครื่อง ${id.take(8)}"
    Panel(Modifier.testTag("network-summary")) {
        Text("เครือข่ายของคุณ", style = MaterialTheme.typography.titleMedium)
        Text(if (running) "เชื่อมตรงพร้อมใช้งาน ${ready.size} เครื่อง" else "เครือข่ายใกล้ตัวปิดอยู่",
            color = if (ready.isNotEmpty()) SafeGreen else Muted)
        if (ready.isNotEmpty()) Text(ready.joinToString(" • ") { name(links.getValue(it.id)) }, style = MaterialTheme.typography.bodyMedium)
        if (status.isNotBlank()) Text(status, color = Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("relay-status"))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { expanded = true }, modifier = Modifier.testTag("network-details")) { Text("ดูเครื่องและแบตเตอรี่") }
            TextButton(onClick = if (running) scan else start, modifier = Modifier.testTag("network-scan")) {
                Text(if (running) "ค้นหาอีกครั้ง" else "เปิดเครือข่าย")
            }
        }
    }
    if (expanded) ModalBottomSheet(onDismissRequest = { expanded = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("เครื่องที่เชื่อมต่อ", style = MaterialTheme.typography.headlineSmall)
            Panel {
                Text("เครื่องนี้ • ${localName.ifBlank { "ผู้ใช้ชั่วคราว" }}", style = MaterialTheme.typography.titleMedium)
                Text("รหัส ${localId.take(8).ifBlank { "—" }}", color = Muted)
                BatteryLine(reports[localId], now)
            }
            Text("เชื่อมตรง • ${ready.size} เครื่องพร้อมใช้งาน", style = MaterialTheme.typography.titleMedium)
            Text("พร้อมใช้งาน = เชื่อมต่อและยืนยันอุปกรณ์แล้ว ชื่อเหมือนกันให้เทียบรหัสเครื่อง", color = Muted, style = MaterialTheme.typography.bodySmall)
            if (peers.isEmpty()) Text(if (running) "ยังไม่พบเครื่องอื่น เปิดเครือข่ายบนทุกเครื่อง แล้วกดค้นหาอีกครั้ง" else "เปิดเครือข่ายใกล้ตัวเพื่อค้นหาเครื่องอื่น", color = Muted)
            peers.forEach { peer ->
                val node = links[peer.id]
                val verified = running && peer.connected && node != null
                Panel(Modifier.testTag("network-peer-${peer.id}")) {
                    Text(if (verified) name(node!!) else peer.name.ifBlank { "อุปกรณ์ใกล้ตัว" }, style = MaterialTheme.typography.titleMedium)
                    Text(if (verified) "รหัส ${node!!.take(8)} • เชื่อมตรงกับเครื่องนี้" else "จุดเชื่อมต่อ ${peer.id} • ยังไม่ยืนยันตัวตน", color = Muted, style = MaterialTheme.typography.bodySmall)
                    val label = when {
                        !running -> "เครือข่ายปิดอยู่"
                        verified -> "พร้อมรับและส่งต่อ"
                        peer.connected -> "กำลังยืนยันอุปกรณ์ • ยังไม่พร้อมส่งแชต"
                        peer.stage == PeerStage.RETRYING -> peer.detail.ifBlank { "หลุด • กำลังลองใหม่" }
                        peer.stage == PeerStage.FOUND -> "พบอุปกรณ์ • รอเชื่อมต่อ"
                        else -> "กำลังเชื่อมต่อ"
                    }
                    StatusPill(label, if (verified) PhosphorIcons.CheckCircle else PhosphorIcons.ArrowsClockwise,
                        if (verified) SafeGreen else Amber, if (verified) GreenSoft else AmberSoft)
                    BatteryLine(if (verified) reports[node] else null, now)
                    if (verified) reports[node]?.takeIf { it.fresh(now) }?.let { report ->
                        val neighbors = report.packet.body.neighbors.filter { it != localId }
                        Text(if (neighbors.isEmpty()) "เครื่องนี้ยังไม่รายงานการเชื่อมต่อไปเครื่องอื่น"
                            else "${name(node!!)} รายงานว่าเชื่อมตรงกับ: ${neighbors.joinToString { name(it) + " · " + it.take(8) }}",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (indirect.isNotEmpty()) {
                Text("รู้จักจากเครือข่าย • ไม่ได้เชื่อมตรง", style = MaterialTheme.typography.titleMedium)
                Text("ข้อมูลส่งต่อช่วยบอกว่ามีเครื่องใดบ้าง แต่ไม่ได้ยืนยันว่าเส้นทางยังต่อถึงกัน หรือข้อความถึงปลายทางแล้ว", color = Muted, style = MaterialTheme.typography.bodySmall)
                indirect.forEach { id -> Panel(Modifier.testTag("network-indirect-$id")) {
                    val report = reports[id]
                    Text(name(id), style = MaterialTheme.typography.titleMedium)
                    Text("รหัส ${id.take(8)}", color = Muted)
                    Text(report?.viaNode?.takeIf { it != id }?.let { "ได้รับข้อมูลล่าสุดผ่าน ${name(it)} · ${it.take(8)}" }
                        ?: "มีข้อมูลเดิม • ยังไม่ยืนยันเส้นทางปัจจุบัน", style = MaterialTheme.typography.bodySmall)
                    BatteryLine(report, now)
                } }
            }
            Text("แบตเตอรี่อัปเดตประมาณทุก 15 วินาทีเมื่อส่งถึงกัน ข้อมูลเกิน 90 วินาทีจะแสดงว่าเก่า", color = Muted, style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { expanded = false }) { Text("ปิดรายละเอียด") }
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
