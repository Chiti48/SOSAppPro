package com.sosapppro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sosapppro.relay.NearbyNode
import com.sosapppro.ui.icons.PhosphorIcons
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable internal fun NearbyRescuerCard(node: NearbyNode, now: Long, onChat: () -> Unit) {
    val fresh = node.expiresAt > now
    val statusColor = if (fresh) SafeGreen else Muted
    val name = node.name.ifBlank { "ผู้ช่วยเหลือใกล้ตัว" }
    Surface(onClick = onChat, modifier = Modifier.fillMaxWidth().testTag("rescuer-chat-${node.nodeId}")
        .semantics { onClick(label = "แชตกับ $name", action = null) },
        shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (fresh) SafeGreen.copy(alpha = .22f) else Line)) {
        Column {
            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(48.dp).background(if (fresh) GreenSoft else Canvas, RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center) {
                    Icon(PhosphorIcons.ShieldPlus, null, Modifier.size(27.dp), tint = statusColor)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(name, style = MaterialTheme.typography.titleMedium, color = Ink)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
                        Box(Modifier.padding(top = 6.dp).size(7.dp).background(statusColor, CircleShape))
                        Text(if (fresh) "พร้อมช่วยเหลือ • ประกาศตนเอง" else "สถานะเก่า • ยังไม่ทราบว่าพร้อมช่วยเหลือหรือไม่",
                            style = MaterialTheme.typography.bodySmall, color = statusColor)
                    }
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Icon(PhosphorIcons.Clock, null, Modifier.padding(top = 3.dp).size(14.dp), tint = Muted)
                        Text("อัปเดต ${SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(node.issuedAt))}",
                            style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().background(if (fresh) GreenSoft else MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(PhosphorIcons.ChatCircle, null, Modifier.size(20.dp), tint = SafeGreen)
                Text("แตะเพื่อแชต", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = SafeGreen)
                Icon(PhosphorIcons.CaretRight, null, Modifier.size(18.dp), tint = SafeGreen)
            }
        }
    }
}
