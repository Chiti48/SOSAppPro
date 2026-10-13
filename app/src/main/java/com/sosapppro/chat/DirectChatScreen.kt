package com.sosapppro.chat

import android.content.Intent
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.sosapppro.ui.Teal
import kotlinx.coroutines.*
import com.sosapppro.location.*

@Composable internal fun DirectConversation(chat: DirectChatService, peer: String, name: String,
    running: Boolean, connected: Boolean, startNetwork: () -> Unit, attachments: ChatAttachments, back: () -> Unit) {
    val storedMessages by remember(chat, peer) { chat.dao.messages(peer) }.collectAsState(emptyList())
    val messages = remember(storedMessages) { collapseLocations(storedMessages, { it.text }, { it.mine.toString() }) }
    val scroll = rememberLazyListState()
    var viewport by remember { mutableIntStateOf(0) }
    BackHandler(onBack = back)
    LaunchedEffect(peer, messages.count { !it.seen }) { withContext(Dispatchers.IO) { chat.dao.markRead(peer) } }
    LaunchedEffect(peer, messages.size, viewport) { if (messages.isNotEmpty()) scroll.requestScrollToItem(messages.lastIndex) }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp).padding(top = 10.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = back) { Text("‹ กลับ") }
            ChatAvatar(name, small = true)
            Text(name, Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
        }
        Text(if (connected) "ใกล้ตัว • เชื่อมต่อแล้ว" else "ใกล้ตัว • ส่งผ่านตัวกลางได้เมื่อมีเส้นทาง", style = MaterialTheme.typography.bodySmall)
        if (!running) TextButton(onClick = startNetwork) { Text("เปิดเครือข่ายใกล้ตัว") }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().onSizeChanged { viewport = it.height }, state = scroll,
            verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
            items(messages, key = { it.id }) { DirectBubble(it, chat) }
        }
        ChatComposer("nearby:$peer", attachments, chat.canAttach, "direct-input", "direct-send", locationTarget = ShareTarget("nearby", peer)) { text, file ->
            withContext(Dispatchers.IO) { chat.send(peer, text, file) }
            file?.let(attachments::discard)
        }
    }
}

@Composable private fun DirectBubble(message: DirectMessage, chat: DirectChatService) {
    val context = LocalContext.current
    val media = remember(message.payload) { message.media() }
    var error by remember(message.id) { mutableStateOf("") }
    var image by remember(message.id) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(message.id, message.delivered) {
        if (media?.mime?.startsWith("image/") == true && (message.mine || message.delivered)) {
            image = withContext(Dispatchers.IO) {
                runCatching {
                    val file = chat.attachmentFile(message)
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.path, bounds)
                    var sample = 1
                    while (bounds.outWidth / sample > 1024 || bounds.outHeight / sample > 1024) sample *= 2
                    BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
                }.getOrNull()
            }
        }
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (message.mine) Alignment.End else Alignment.Start) {
        Surface(Modifier.widthIn(max = 300.dp), color = if (message.mine) Teal else Color.White, shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val foreground = if (message.mine) Color.White else MaterialTheme.colorScheme.onSurface
                val point = decodeLocation(message.text) ?: legacyLocation(message.text, message.id, message.createdAt)
                if (point != null) LocationMessageCard(point, foreground) {
                    openLocationMap(context, "nearby", message.peerNodeId, if (message.mine) chat.nodeId else message.peerNodeId, point, "ตำแหน่งคู่สนทนา")
                } else if (message.text.isNotEmpty()) ChatMessageText(message.text, foreground)
                image?.let { Image(it, media?.fileName, Modifier.size(220.dp, 150.dp), contentScale = ContentScale.Fit) }
                if (media != null) {
                    Text(media.fileName, color = foreground, style = MaterialTheme.typography.labelMedium)
                    Text(attachmentSize(media.bytes), color = foreground, style = MaterialTheme.typography.labelSmall)
                    if (message.mine || message.delivered) TextButton(onClick = {
                        try {
                            val file = chat.attachmentFile(message)
                            check(file.isFile) { "ไม่พบไฟล์ในเครื่อง" }
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file, media.fileName)
                            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW).setDataAndType(uri, media.mime)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "เปิดไฟล์แนบ"))
                        } catch (_: Exception) { error = "เปิดไฟล์ไม่ได้ ตรวจว่ามีแอปที่รองรับไฟล์ชนิดนี้" }
                    }) { Text("เปิดไฟล์แนบ", color = foreground) }
                    else Text("กำลังรับไฟล์ • กลับมาเชื่อมต่อเพื่อรับต่อ", color = foreground, style = MaterialTheme.typography.labelSmall)
                }
                Text(chatTime(message.createdAt), color = foreground, style = MaterialTheme.typography.labelSmall)
                if (message.mine) Text(if (message.delivered) "อุปกรณ์ผู้รับบันทึกแล้ว" else "รอส่งถึงอุปกรณ์ผู้รับ",
                    color = foreground, style = MaterialTheme.typography.labelSmall)
                Text(when {
                    message.cloudSynced -> "สำรอง Cloud แล้ว"
                    message.cloudError.isNotEmpty() -> "สำรองไม่สำเร็จ • กดลองซิงก์ใหม่ที่หน้าภาพรวม"
                    else -> "รอสำรองเมื่อออนไลน์และลงชื่อเข้าใช้"
                }, color = foreground, style = MaterialTheme.typography.labelSmall)
            }
        }
        if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
    }
}
