package com.sosapppro.chat

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import com.sosapppro.ui.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun chatTime(time: Long, pattern: String = "HH:mm") =
    SimpleDateFormat(pattern, Locale.getDefault()).format(Date(time))

internal fun attachmentSize(bytes: Long) = if (bytes < 1024 * 1024) "${(bytes / 1024).coerceAtLeast(1)} KB"
    else String.format(Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024))

@Composable internal fun NearbyBanner(running: Boolean, connected: Int, startNetwork: () -> Unit) {
    Surface(Modifier.fillMaxWidth(), color = BlueSoft, shape = RoundedCornerShape(18.dp)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Outlined.WifiTethering, null, tint = NearbyBlue)
            Column(Modifier.weight(1f)) {
                Text(if (running) "เครือข่ายใกล้ตัวเปิดอยู่" else "แชตได้แม้ไม่มีอินเทอร์เน็ต", style = MaterialTheme.typography.titleSmall, color = BlueInk)
                Text(if (running) "เชื่อมต่อตรง $connected เครื่อง" else "เปิดทั้งสองเครื่องเพื่อค้นหาและเชื่อมต่อ", style = MaterialTheme.typography.bodySmall, color = Ink)
            }
            if (!running) Button(onClick = startNetwork) { Text("เปิด", maxLines = 1) }
        }
    }
}

@Composable internal fun ChatAvatar(title: String, small: Boolean = false, connectionColor: Color? = null) {
    Box(Modifier.size(if (small) 40.dp else 52.dp)
        .then(if (connectionColor != null) Modifier.border(2.dp, connectionColor, CircleShape) else Modifier)
        .padding(4.dp).background(BlueSoft, CircleShape), contentAlignment = Alignment.Center) {
        Text(title.trim().take(1).ifEmpty { "ค" }, color = BlueInk,
            style = if (small) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall)
    }
}

@Composable internal fun ChatEmptyState(title: String, description: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(64.dp).background(TealSoft, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Forum, null, tint = Teal, modifier = Modifier.size(30.dp))
        }
        Text(title, style = MaterialTheme.typography.titleMedium, color = Ink)
        Text(description, style = MaterialTheme.typography.bodyMedium, color = Muted,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable internal fun ChatRoomCard(room: ChatRoomEntity, messages: List<ChatMessageEntity>, onClick: () -> Unit) {
    val last = messages.lastOrNull()
    val unread = messages.count { !it.seen }
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ChatAvatar(room.title)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(room.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(last?.let { com.sosapppro.location.locationPreview(it.text).ifEmpty { if (it.mime.startsWith("image/")) "รูปภาพ · ${it.fileName}" else it.fileName } }
                    ?: "${room.memberCount}/2 คน · เริ่มบทสนทนาได้เลย", color = Muted,
                    style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (last != null) Text(chatTime(last.createdAt, if (chatTime(last.createdAt, "yyyyMMdd") == chatTime(System.currentTimeMillis(), "yyyyMMdd")) "HH:mm" else "dd/MM"),
                    color = if (unread > 0) Teal else Muted, style = MaterialTheme.typography.labelSmall)
                if (unread > 0) Badge(containerColor = Teal, contentColor = Color.White) {
                    Text(if (unread > 99) "99+" else "$unread", Modifier.padding(horizontal = 3.dp))
                } else Icon(Icons.Outlined.ChevronRight, null, tint = Muted, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable internal fun ChatMessageBubble(message: ChatMessageEntity, mine: Boolean, service: ChatService, enabled: Boolean, onOpen: () -> Unit) {
    val mapContext = androidx.compose.ui.platform.LocalContext.current
    val foreground = if (mine) Color.White else Ink
    val secondary = if (mine) Color.White else Muted
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (!mine) Text(message.senderName, Modifier.padding(start = 12.dp), color = Muted, style = MaterialTheme.typography.labelMedium)
        Surface(Modifier.widthIn(max = 300.dp).padding(start = if (mine) 24.dp else 0.dp, end = if (mine) 0.dp else 24.dp),
            color = if (mine) Teal else Color.White,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = if (mine) 20.dp else 5.dp, bottomEnd = if (mine) 5.dp else 20.dp)) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (message.mime.startsWith("image/")) ChatImagePreview(message, service, enabled, onOpen)
                val point = com.sosapppro.location.decodeLocation(message.text) ?: com.sosapppro.location.legacyLocation(message.text, message.id, message.createdAt)
                if (point != null) com.sosapppro.location.LocationMessageCard(point, foreground) {
                    com.sosapppro.location.openLocationMap(mapContext, "cloud", message.roomId, message.senderUid, point, message.senderName)
                } else if (message.text.isNotEmpty()) ChatMessageText(message.text, foreground)
                if (message.fileName.isNotEmpty()) Surface(onClick = onOpen, enabled = enabled,
                    color = if (mine) Color.White.copy(alpha = .12f) else Canvas, shape = RoundedCornerShape(12.dp)) {
                    Row(Modifier.padding(10.dp).widthIn(max = 230.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(if (message.mime.startsWith("image/")) Icons.Outlined.Image else Icons.Outlined.Description, null, tint = foreground)
                        Column(Modifier.weight(1f)) {
                            Text(message.fileName, color = foreground, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                            Text("${attachmentSize(message.bytes)} · แตะเพื่อเปิด", color = secondary, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(chatTime(message.createdAt), color = secondary, style = MaterialTheme.typography.labelSmall)
                    if (mine) {
                        Icon(when (message.state) { "SYNCED" -> Icons.Outlined.CloudDone; "FAILED" -> Icons.Outlined.ErrorOutline; else -> Icons.Outlined.Schedule },
                            null, tint = secondary, modifier = Modifier.size(14.dp))
                        Text(when (message.state) { "SYNCED" -> "Cloud เก็บแล้ว"; "FAILED" -> "ส่งไม่สำเร็จ"; else -> "รอส่ง" },
                            color = secondary, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        if (message.error.isNotEmpty()) Text(message.error, color = SosRed, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable private fun ChatImagePreview(message: ChatMessageEntity, service: ChatService, enabled: Boolean, onOpen: () -> Unit) {
    var bitmap by remember(message.accountUid, message.id) { mutableStateOf<ImageBitmap?>(null) }
    var failed by remember(message.id) { mutableStateOf(false) }
    var attempt by remember(message.id) { mutableIntStateOf(0) }
    LaunchedEffect(message.accountUid, message.id, attempt) {
        failed = false
        try {
            bitmap = withContext(Dispatchers.IO) {
                val local = File(message.localPath)
                val file = if (message.localPath.isNotEmpty() && local.isFile) local else service.download(message)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.path, bounds)
                require(bounds.outWidth > 0 && bounds.outHeight > 0)
                var sample = 1
                while (bounds.outWidth / sample > 1024 || bounds.outHeight / sample > 1024) sample *= 2
                requireNotNull(BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })).asImageBitmap()
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { failed = true }
    }
    Box(Modifier.width(240.dp).height(150.dp).clip(RoundedCornerShape(12.dp)).background(TealSoft), contentAlignment = Alignment.Center) {
        bitmap?.let { Image(it, "รูปแนบ ${message.fileName}", Modifier.fillMaxSize().testTag("chat-image-${message.id}")
            .clickable(enabled = enabled, onClickLabel = "เปิดรูปภาพ", onClick = onOpen), contentScale = ContentScale.Fit) }
            ?: if (failed) TextButton(onClick = { attempt++ }, enabled = enabled) { Text("แตะเพื่อลองโหลดรูปอีกครั้ง") }
            else CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
    }
}

@Composable internal fun ChatMessageText(text: String, color: Color) {
    if (text.startsWith("[สติกเกอร์] ") && text.removePrefix("[สติกเกอร์] ") in CHAT_STICKERS) {
        val sticker = text.removePrefix("[สติกเกอร์] ")
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(8.dp)) {
            Text(sticker.substringBefore(' '), fontSize = 52.sp)
            Text(sticker.substringAfter(' '), color = color, style = MaterialTheme.typography.titleMedium)
        }
    } else {
        val linked = buildAnnotatedString {
            var previous = 0
            Regex("https://maps\\.google\\.com/\\?q=[0-9.,-]+").findAll(text).forEach { match ->
                append(text.substring(previous, match.range.first))
                withLink(LinkAnnotation.Url(match.value)) { append(match.value) }
                previous = match.range.last + 1
            }
            append(text.substring(previous))
        }
        Text(linked, color = color, style = MaterialTheme.typography.bodyLarge)
    }
}
