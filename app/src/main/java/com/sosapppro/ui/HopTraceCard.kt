package com.sosapppro.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.sosapppro.relay.*
import com.sosapppro.ui.icons.AppIcons
import com.sosapppro.ui.icons.PhosphorIcons

internal fun tracePaths(rows: List<TraceEntity>, now: Long): List<HopTrace> = rows
    .filter { it.expiresAt > now }.mapNotNull { runCatching { it.trace() }.getOrNull() }
    .groupBy { it.nodes() }.values.map { versions -> versions.firstOrNull { it.delivered() } ?: versions.first() }
    .let { paths -> paths.filter { p -> paths.none { q -> q.steps.size > p.steps.size && q.nodes().take(p.nodes().size) == p.nodes() } } }

internal fun traceLabel(paths: List<HopTrace>): String {
    val delivered = paths.filter { it.delivered() }.minByOrNull { it.steps.size }
    if (delivered != null) return if (delivered.steps.size == 1) "ส่งตรง • ถึงปลายทางแล้ว" else "ผ่าน ${delivered.steps.size} hops • ถึงปลายทางแล้ว"
    val count = paths.maxOfOrNull { it.steps.size } ?: 0
    return if (count == 0) "รอยืนยันเส้นทาง" else "ยืนยันแล้ว $count hops • รอยืนยันช่วงถัดไป"
}

@Composable internal fun HopTraceDetails(rows: List<TraceEntity>, now: Long, localId: String,
    name: (String) -> String = { "เครื่อง ${it.take(6)}" }) {
    val paths = tracePaths(rows, now)
    if (paths.isEmpty()) Text("ไม่มีข้อมูลเส้นทาง หรือประวัติหมดอายุแล้ว")
    else {
        val sos = paths.first().root.category == "SOS"
        Text(if (sos) "SOS • ยืนยันรับ ${paths.flatMap { it.steps }.map { it.to }.distinct().size} เครื่อง" else traceLabel(paths),
            style = MaterialTheme.typography.titleSmall)
        paths.take(8).forEach { path ->
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                path.nodes().forEachIndexed { index, node ->
                    if (index > 0) Text("✓ →", color = SafeGreen, style = MaterialTheme.typography.labelMedium)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(AppIcons.Phone, null, Modifier.size(28.dp), tint = if (index == 0) PinkInk else SafeGreen)
                        Text(if (node == localId) "คุณ" else name(node), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Text(if (path.steps.isEmpty()) "รอยืนยันเส้นทาง" else
                "✓ ${path.steps.size} hops" + if (path.delivered()) " • ถึงปลายทางแล้ว" else if (sos) " • รับข้อมูลแล้ว" else " • รอปลายทางยืนยัน",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable internal fun HopTraceList(rows: List<TraceEntity>, now: Long, localId: String, name: (String) -> String) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val groups = rows.filter { it.expiresAt > now }.groupBy { it.rootId }.values.take(10)
    Column(Modifier.fillMaxWidth().testTag("hop-trace-list"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button,
            onClickLabel = if (expanded) "ซ่อน Hopping" else "ดู Hopping") { expanded = !expanded }
            .heightIn(min = 48.dp).testTag("hop-trace-toggle"),
            verticalAlignment = Alignment.CenterVertically) {
            val routeColor = PinkInk
            Canvas(Modifier.padding(end = 12.dp).size(24.dp)) {
                val start = Offset(size.width * .16f, size.height * .8f)
                val end = Offset(size.width * .84f, size.height * .2f)
                drawLine(routeColor, start, Offset(end.x, start.y), 1.5.dp.toPx())
                drawLine(routeColor, Offset(end.x, start.y), end, 1.5.dp.toPx())
                drawCircle(routeColor, 3.dp.toPx(), start, style = Stroke(1.5.dp.toPx()))
                drawCircle(routeColor, 3.dp.toPx(), end, style = Stroke(1.5.dp.toPx()))
            }
            Text("Hopping", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Icon(if (expanded) PhosphorIcons.CaretUp else PhosphorIcons.CaretDown,
                if (expanded) "ซ่อน Hopping" else "ดู Hopping", tint = Muted)
        }
        if (expanded) {
            if (groups.isEmpty()) Text("ยังไม่มีข้อมูลเส้นทาง", color = Muted)
            groups.forEach { group ->
                tracePaths(group, now).take(8).forEach { path -> HopRouteCard(path, localId, name) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun HopRouteCard(path: HopTrace, localId: String, name: (String) -> String) {
    val sos = path.root.category == "SOS"
    val confirmed = path.steps.isNotEmpty() && (sos || path.delivered())
    val status = when {
        path.delivered() -> "ถึงปลายทางแล้ว"
        sos && path.steps.isNotEmpty() -> "รับข้อมูลแล้ว"
        path.steps.isEmpty() -> "รอยืนยันเส้นทาง"
        else -> "รอปลายทางยืนยัน"
    }
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f))) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (sos) Surface(shape = RoundedCornerShape(5.dp), color = PinkSoft, border = BorderStroke(1.dp, PinkInk)) {
                        Text("SOS", Modifier.padding(horizontal = 4.dp), color = PinkInk, style = MaterialTheme.typography.labelMedium)
                    } else Icon(PhosphorIcons.ChatCircle, null, Modifier.size(22.dp), tint = PinkInk)
                    Text(if (sos) "SOS" else "ข้อความ", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.width(8.dp))
                }
                val statusColor = if (confirmed) SafeGreen else Muted
                Surface(shape = CircleShape, color = statusColor.copy(alpha = .10f)) {
                    Row(Modifier.padding(horizontal = 8.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(if (confirmed) PhosphorIcons.Check else PhosphorIcons.Clock, null, Modifier.size(14.dp), tint = statusColor)
                        Text(status, color = statusColor, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            val nodes = path.nodes()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                HopRouteNode(nodes.first(), localId, name, Modifier.weight(1f))
                if (nodes.size > 1) {
                    Box(Modifier.weight(1.7f).height(36.dp), contentAlignment = Alignment.Center) {
                        val lineColor = MaterialTheme.colorScheme.outline.copy(alpha = .65f)
                        Canvas(Modifier.fillMaxWidth().height(12.dp)) {
                            val y = size.height / 2
                            drawLine(lineColor, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                            drawLine(lineColor, Offset(size.width - 5.dp.toPx(), y - 4.dp.toPx()), Offset(size.width, y), 1.dp.toPx())
                            drawLine(lineColor, Offset(size.width - 5.dp.toPx(), y + 4.dp.toPx()), Offset(size.width, y), 1.dp.toPx())
                        }
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                            Text("${path.steps.size} ${if (path.steps.size == 1) "hop" else "hops"}",
                                Modifier.padding(horizontal = 10.dp, vertical = 1.dp), color = PinkInk,
                                style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    HopRouteNode(nodes.last(), localId, name, Modifier.weight(1f))
                }
            }
            if (nodes.size > 2) Text("ผ่าน " + nodes.drop(1).dropLast(1).joinToString(" → ") {
                if (it == localId) "คุณ" else name(it)
            }, color = Muted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable private fun HopRouteNode(node: String, localId: String, name: (String) -> String, modifier: Modifier) {
    val tint = if (node == localId) PinkInk else SafeGreen
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Surface(shape = CircleShape, color = tint.copy(alpha = .10f)) {
            Icon(AppIcons.Phone, null, Modifier.padding(7.dp).size(22.dp), tint = tint)
        }
        Text(if (node == localId) "คุณ" else name(node), style = MaterialTheme.typography.labelSmall,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable internal fun ChatHopBadge(rows: List<TraceEntity>, now: Long, localId: String, peer: String, peerName: String, delivered: Boolean) {
    var expanded by remember { mutableStateOf(false) }
    val paths = tracePaths(rows, now)
    Text(if (paths.isEmpty() && delivered) "ไม่มีข้อมูลเส้นทาง" else traceLabel(paths), Modifier.clickable { expanded = true }.padding(4.dp).testTag("chat-hop-badge"),
        color = Muted, style = MaterialTheme.typography.labelSmall)
    if (expanded) AlertDialog(onDismissRequest = { expanded = false }, title = { Text("เส้นทางข้อความ") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HopTraceDetails(rows, now, localId) { if (it == peer) peerName else "เครื่อง ${it.take(6)}" }
            }
        }, confirmButton = { TextButton(onClick = { expanded = false }) { Text("ปิด") } })
}
