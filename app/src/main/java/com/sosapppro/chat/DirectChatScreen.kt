package com.sosapppro.chat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable fun DirectChatHub(chat: DirectChatService, peer: String?, selectPeer: (String?) -> Unit,
    running: Boolean, connectedNodes: Collection<String>, startNetwork: () -> Unit,
    cloudContent: @Composable () -> Unit) {
    var cloud by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(peer) { if (peer != null) cloud = false }
    val rooms by remember(chat) { chat.dao.rooms() }.collectAsState(emptyList())
    when {
        peer != null -> {
            BackHandler { selectPeer(null) }
            DirectConversation(chat, peer, rooms.firstOrNull { it.nodeId == peer }?.name ?: "อุปกรณ์",
                running, peer in connectedNodes, startNetwork) { selectPeer(null) }
        }
        cloud -> {
            BackHandler { cloud = false }
            Column(Modifier.fillMaxSize()) {
                TextButton(onClick = { cloud = false }) { Text("‹ แชตออฟไลน์") }
                Box(Modifier.weight(1f)) { cloudContent() }
            }
        }
        else -> Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("แชตออฟไลน์", style = MaterialTheme.typography.headlineSmall)
            Text("แตะ SOS ที่ได้รับเพื่อคุยกับอุปกรณ์ต้นทาง ไม่ต้องเข้าสู่ระบบ")
            if (!running) Button(onClick = startNetwork) { Text("เปิดเครือข่ายใกล้ตัว") }
            OutlinedButton(onClick = { cloud = true }) { Text("แชตผ่านอินเทอร์เน็ต") }
            if (rooms.isEmpty()) Text("ยังไม่มีบทสนทนา • เริ่มจากการ์ด SOS ในหน้าภาพรวม")
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(rooms, key = { it.nodeId }) { room ->
                    Card(onClick = { selectPeer(room.nodeId) }, modifier = Modifier.fillMaxWidth().testTag("direct-room-${room.nodeId}")) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(room.name, style = MaterialTheme.typography.titleMedium)
                            Text(if (room.nodeId in connectedNodes) "เชื่อมต่อโดยตรงแล้ว" else "รอเชื่อมต่ออุปกรณ์ต้นทาง", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun DirectConversation(chat: DirectChatService, peer: String, name: String,
    running: Boolean, connected: Boolean, startNetwork: () -> Unit, back: () -> Unit) {
    val messages by remember(peer) { chat.dao.messages(peer) }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    val scroll = rememberLazyListState()
    var text by rememberSaveable(peer) { mutableStateOf("") }
    var sending by remember(peer) { mutableStateOf(false) }
    var error by remember(peer) { mutableStateOf("") }
    var viewport by remember { mutableIntStateOf(0) }
    LaunchedEffect(peer, messages.count { !it.seen }) {
        withContext(Dispatchers.IO) { chat.dao.markRead(peer) }
    }
    LaunchedEffect(peer, messages.size, viewport) {
        // Schedule the next layout, avoiding an immediate remeasure while the keyboard resizes it.
        if (messages.isNotEmpty()) scroll.requestScrollToItem(messages.lastIndex)
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = back) { Text("‹ กลับ") }
            Text(name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        }
        Text(if (connected) "แชตส่วนตัว • เชื่อมต่อโดยตรง • ไม่ใช้อินเทอร์เน็ต"
            else "บันทึกข้อความรอส่งได้ • รออุปกรณ์ต้นทางเชื่อมต่อโดยตรง", style = MaterialTheme.typography.bodySmall)
        if (!connected) Text("เปิดเครือข่ายและใช้แอปรุ่นที่รองรับแชตออฟไลน์ทั้งสองเครื่อง", style = MaterialTheme.typography.bodySmall)
        Text("ยังไม่ยืนยันชื่อจริง • รหัสอุปกรณ์ ${peer.take(12)}", style = MaterialTheme.typography.bodySmall)
        if (!running) Button(onClick = startNetwork) { Text("เปิดเครือข่ายใกล้ตัว") }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().onSizeChanged { viewport = it.height }, state = scroll,
            verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
            items(messages, key = { it.id }) { message ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (message.mine) Arrangement.End else Arrangement.Start) {
                    Card(Modifier.widthIn(max = 290.dp), colors = CardDefaults.cardColors(
                        containerColor = if (message.mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(message.text)
                            Text(SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(message.createdAt)), style = MaterialTheme.typography.labelSmall)
                            if (message.mine) Text(if (message.delivered) "อุปกรณ์ผู้รับบันทึกแล้ว" else "รอส่งถึงอุปกรณ์ผู้รับ",
                                style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
        if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(text, { text = it.take(2000) }, modifier = Modifier.weight(1f).testTag("direct-input"),
                label = { Text("ข้อความออฟไลน์") }, maxLines = 4, enabled = !sending)
            Button(enabled = text.isNotBlank() && !sending, modifier = Modifier.testTag("direct-send"), onClick = {
                sending = true; error = ""
                scope.launch {
                    try { withContext(Dispatchers.IO) { chat.send(peer, text) }; text = "" }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { error = "ยังบันทึกไม่ได้ ตรวจสอบพื้นที่เก็บข้อมูลแล้วลองใหม่" }
                    finally { sending = false }
                }
            }) { Text("ส่ง") }
        }
    }
}
