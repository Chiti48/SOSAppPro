package com.sosapppro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sosapppro.data.MessageEntity
import com.sosapppro.data.OutboxEntity
import com.sosapppro.ui.icons.AppIcons
import com.sosapppro.ui.icons.PhosphorIcons
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun SyncQueueContent(
    outbox: List<OutboxEntity>, messages: List<MessageEntity>, pendingBackups: Int,
    signedIn: Boolean, syncing: Boolean, busy: Boolean,
    connect: () -> Unit, retry: () -> Unit, openChat: () -> Unit,
    openRoutes: (() -> Unit)? = null,
) {
    val total = outbox.size + pendingBackups
    val active = syncing && signedIn && total > 0
    val status = when {
        !signedIn -> "ยังไม่เชื่อมบัญชี"
        active -> "กำลังซิงก์ข้อมูล"
        total == 0 -> "ซิงก์ครบแล้ว"
        outbox.any { it.state == "BLOCKED" } -> "มีรายการต้องแก้ไข"
        else -> "รอเชื่อมต่อ Cloud"
    }
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            SyncCloudEmblem(active, total == 0, status)
            Text("$total", style = MaterialTheme.typography.displayLarge.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Default, fontSize = 48.sp, lineHeight = 52.sp), color = Ink)
            Text("รายการรอซิงก์", style = MaterialTheme.typography.titleLarge, color = Muted)
            Spacer(Modifier.height(4.dp))
            Surface(shape = CircleShape, color = if (total == 0 && signedIn) GreenSoft else AmberSoft) {
                Text(status, Modifier.padding(horizontal = 16.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelLarge, color = if (total == 0 && signedIn) SafeGreen else Amber)
            }
            Spacer(Modifier.height(10.dp))
            PrimaryAction(if (!signedIn) "เชื่อมบัญชี Cloud" else if (active) "กำลังซิงก์ข้อมูล" else "ลองซิงก์อีกครั้ง",
                if (!signedIn) PhosphorIcons.UserPlus else PhosphorIcons.ArrowClockwise,
                enabled = !busy && (!signedIn || (!active && total > 0)), onClick = if (!signedIn) connect else retry)
        }
    }
    if (openRoutes != null) TextButton(onClick = openRoutes) {
        Icon(AppIcons.Phone, null)
        Spacer(Modifier.width(8.dp))
        Text("ดูเส้นทางส่งต่อ Nearby")
    }
    val profiles = outbox.filter { it.type == "USER" }
    val requests = outbox.filter { it.type != "USER" }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        QueueMetric(Modifier.weight(1f), PhosphorIcons.ChatCircle, pendingBackups, true)
        QueueMetric(Modifier.weight(1f), PhosphorIcons.User, profiles.size, false)
        QueueMetric(Modifier.weight(1f), PhosphorIcons.Warning, requests.size, false)
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("รายการรอส่ง", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        Text("$total", color = Muted)
    }
    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            QueueRow("แชต Nearby", pendingBackups, PhosphorIcons.ChatCircle, true,
                if (pendingBackups > 0) "รอสำรอง" else "ไม่มีรายการค้าง", onClick = openChat)
            HorizontalDivider(color = Line)
            QueueGroup("โปรไฟล์", profiles, messages, PhosphorIcons.User)
            HorizontalDivider(color = Line)
            QueueGroup("คำขอ SOS", requests, messages, PhosphorIcons.Warning)
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        val lockColor = Muted
        Canvas(Modifier.size(18.dp)) {
            val stroke = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx())
            drawRoundRect(lockColor, Offset(size.width * .2f, size.height * .45f),
                androidx.compose.ui.geometry.Size(size.width * .6f, size.height * .45f),
                androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()), style = stroke)
            drawArc(lockColor, 180f, 180f, false, Offset(size.width * .33f, size.height * .12f),
                androidx.compose.ui.geometry.Size(size.width * .34f, size.height * .6f), style = stroke)
        }
        Spacer(Modifier.width(8.dp))
        Text("ข้อมูลยังอยู่ในเครื่อง", style = MaterialTheme.typography.bodySmall, color = Muted)
    }
}

@Composable
private fun SyncCloudEmblem(active: Boolean, empty: Boolean, status: String) {
    // Only create the infinite transition while the actual cloud worker is running.
    val rotation = if (active) {
        val transition = rememberInfiniteTransition(label = "cloud-sync")
        val angle by transition.animateFloat(0f, 360f,
            infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "cloud-orbit")
        angle
    } else 0f
    val ringColor = BrandPink
    Box(Modifier.size(112.dp).semantics { stateDescription = status }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            rotate(rotation) {
                repeat(48) { index ->
                    val angle = Math.toRadians(index * 7.5)
                    val radius = size.minDimension / 2 - 5.dp.toPx()
                    drawCircle(ringColor.copy(alpha = if (active) 0.25f + 0.75f * index / 47f else 0.65f),
                        1.1.dp.toPx(), Offset(center.x + cos(angle).toFloat() * radius, center.y + sin(angle).toFloat() * radius))
                }
                if (active) drawArc(ringColor, 245f, 65f, false,
                    topLeft = Offset(5.dp.toPx(), 5.dp.toPx()),
                    size = androidx.compose.ui.geometry.Size(size.width - 10.dp.toPx(), size.height - 10.dp.toPx()),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
            }
        }
        Box(Modifier.size(88.dp).background(PinkSoft, CircleShape), contentAlignment = Alignment.Center) {
            Icon(if (empty) PhosphorIcons.CloudCheck else PhosphorIcons.CloudArrowUp,
                null, Modifier.size(60.dp), tint = if (empty) SafeGreen else Amber)
        }
        Surface(Modifier.align(Alignment.BottomEnd).padding(10.dp).size(26.dp), shape = CircleShape,
            color = if (empty) SafeGreen else WarningOrange, border = androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.surface)) {
            Box(contentAlignment = Alignment.Center) {
                if (empty || active) Icon(if (empty) PhosphorIcons.Check else PhosphorIcons.ArrowClockwise,
                    null, Modifier.size(17.dp), tint = Color.White)
                else Canvas(Modifier.size(12.dp)) {
                    for (x in listOf(0.3f, 0.7f)) drawLine(Color.White,
                        Offset(size.width * x, 2.dp.toPx()), Offset(size.width * x, size.height - 2.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
                }
            }
        }
    }
}

@Composable
private fun QueueMetric(modifier: Modifier, icon: ImageVector, count: Int, pink: Boolean) {
    Surface(modifier, shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon, if (pink) PinkInk else Amber, if (pink) PinkSoft else AmberSoft, 36)
            Spacer(Modifier.width(10.dp))
            Text("$count", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun QueueRow(title: String, count: Int, icon: ImageVector, pink: Boolean, subtitle: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        IconTile(icon, if (pink) PinkInk else Amber, if (pink) PinkSoft else AmberSoft, 44)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        Surface(shape = CircleShape, color = if (pink) PinkSoft else AmberSoft) {
            Text("$count", Modifier.padding(horizontal = 12.dp, vertical = 2.dp), style = MaterialTheme.typography.labelLarge)
        }
        Icon(PhosphorIcons.CaretRight, null, Modifier.size(18.dp), tint = Muted)
    }
}

@Composable
private fun QueueGroup(title: String, entries: List<OutboxEntity>, messages: List<MessageEntity>, icon: ImageVector) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    QueueRow(title, entries.size, icon, false, when {
        entries.any { it.state == "BLOCKED" } -> "ต้องแก้ไขก่อนส่ง"
        entries.isEmpty() -> "ไม่มีรายการค้าง"
        else -> "รอซิงก์"
    }) { expanded = !expanded }
    AnimatedVisibility(expanded) {
        Column(Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (entries.isEmpty()) Text("ไม่มีรายการรอซิงก์", color = Muted, style = MaterialTheme.typography.bodySmall)
            entries.forEach { item ->
                Column {
                    Text(if (item.type == "USER") "โปรไฟล์ของคุณ" else
                        messages.firstOrNull { it.id == item.entityId }?.signed()?.body?.text ?: item.entityId.take(8),
                        style = MaterialTheme.typography.bodyMedium)
                    item.errorCode?.let { Text(errorLabel(it), color = SosRed, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
    }
}
