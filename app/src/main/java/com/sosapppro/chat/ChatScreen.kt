package com.sosapppro.chat

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.sosapppro.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable fun ChatScreen(service: ChatService, uid: String?) {
    val rooms by remember(uid) { uid?.let(service.dao::rooms) ?: flowOf(emptyList()) }.collectAsState(emptyList())
    val messages by remember(uid) { uid?.let(service.dao::messages) ?: flowOf(emptyList()) }.collectAsState(emptyList())
    val status by service.status.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var roomId by rememberSaveable { mutableStateOf<String?>(null) }
    var search by rememberSaveable(roomId) { mutableStateOf("") }
    var filter by rememberSaveable(roomId) { mutableStateOf("ทั้งหมด") }
    var showSearch by rememberSaveable(roomId) { mutableStateOf(false) }
    var text by rememberSaveable(roomId) { mutableStateOf("") }
    var path by rememberSaveable(roomId) { mutableStateOf("") }
    var fileName by rememberSaveable(roomId) { mutableStateOf("") }
    var mime by rememberSaveable(roomId) { mutableStateOf("") }
    var bytes by rememberSaveable(roomId) { mutableLongStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var dialog by remember { mutableStateOf("") }
    var input by remember { mutableStateOf("") }
    val room = rooms.firstOrNull { it.id == roomId }
    val attachment = if (path.isEmpty()) null else ChatAttachment(path, fileName, mime, bytes)
    val keyboardVisible = WindowInsets.isImeVisible
    val focus = LocalFocusManager.current
    fun runAction(action: suspend () -> Unit) {
        if (busy) return
        busy = true; error = ""
        scope.launch {
            try { action() }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { error = if (e is IllegalArgumentException || e is IllegalStateException) e.message.orEmpty()
                else "ทำรายการไม่ได้ ตรวจอินเทอร์เน็ต บัญชี และสิทธิ์ห้อง แล้วลองใหม่" }
            finally { busy = false }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runAction {
            val imported = service.importAttachment(uri)
            attachment?.let { withContext(Dispatchers.IO) { service.discardAttachment(it) } }
            path = imported.path; fileName = imported.name; mime = imported.mime; bytes = imported.bytes
        }
    }
    DisposableEffect(roomId, uid) {
        service.openRoom = if (uid == null) null else roomId
        onDispose { service.openRoom = null }
    }
    LaunchedEffect(roomId, uid, messages.count { !it.seen }) {
        if (uid != null && roomId != null) service.dao.markRead(uid, roomId!!)
    }
    BackHandler(roomId != null) { roomId = null }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp).padding(top = 10.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            if (roomId != null) {
                IconButton(onClick = { roomId = null; focus.clearFocus() }, enabled = !busy) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "กลับไปห้องแชต") }
                ChatAvatar(room?.title.orEmpty(), small = true)
                Spacer(Modifier.width(8.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(if (roomId == null) "แชต" else room?.title ?: "กำลังโหลดห้อง…", style = if (roomId == null) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.titleMedium,
                    color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (roomId == null) "ติดต่อกัน ให้ความช่วยเหลือใกล้ขึ้น" else "${room?.memberCount ?: 1}/2 คน · Cloud",
                    style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (roomId != null) IconButton(onClick = { showSearch = !showSearch; if (!showSearch) { search = ""; filter = "ทั้งหมด"; focus.clearFocus() } }, modifier = Modifier.testTag("chat-toggle-search")) { Icon(Icons.Outlined.Search, "ค้นหาและกรอง") }
            IconButton(onClick = { service.stop(); service.start() }, enabled = uid != null && !busy) { Icon(Icons.Outlined.Refresh, "รีเฟรช") }
        }
        if (uid == null) {
            ChatEmptyState("เริ่มต้นบทสนทนาของคุณ", "ผูกบัญชี Cloud ที่หน้าโปรไฟล์เพื่อเริ่มแชต\nข้อความที่รอส่งจะเก็บในเครื่องจนกว่าอินเทอร์เน็ตจะพร้อม")
            return@Column
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (error.isNotEmpty()) Text(error, color = SosRed)
        if (status.isNotEmpty()) Text(status, color = Muted, style = MaterialTheme.typography.bodySmall)
        if (roomId == null || showSearch) {
        OutlinedTextField(search, { search = it }, modifier = Modifier.fillMaxWidth().testTag("chat-search"), singleLine = true, shape = RoundedCornerShape(20.dp),
            placeholder = { Text(if (roomId == null) "ค้นหาห้องหรือข้อความในเครื่อง" else "ค้นหาข้อความ / ชื่อไฟล์ที่โหลดแล้ว") },
            leadingIcon = { Icon(Icons.Outlined.Search, null) })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (if (roomId == null) listOf("ทั้งหมด", "ยังไม่อ่าน") else listOf("ทั้งหมด", "รูปภาพ", "ไฟล์", "รอส่ง")).forEach { item ->
                FilterChip(selected = filter == item, onClick = { filter = item }, label = { Text(item) })
            }
        }
        }
        if (roomId == null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { dialog = "สร้างห้อง"; input = "" }, enabled = !busy, modifier = Modifier.testTag("chat-create")) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("สร้างห้อง") }
                OutlinedButton(onClick = { dialog = "เข้าร่วมด้วยรหัส"; input = "" }, enabled = !busy) { Text("เข้าร่วมด้วยรหัส") }
            }
            Text("แชต 1:1 ผ่านอินเทอร์เน็ต • แจ้งเตือนเมื่อเปิดแอป", style = MaterialTheme.typography.bodySmall, color = Muted)
            val visible = rooms.filter { r ->
                val roomMessages = messages.filter { it.roomId == r.id }
                (filter != "ยังไม่อ่าน" || roomMessages.any { !it.seen }) &&
                    (search.isBlank() || r.title.contains(search, true) || roomMessages.any { it.text.contains(search, true) || it.fileName.contains(search, true) })
            }.sortedByDescending { r -> messages.lastOrNull { it.roomId == r.id }?.createdAt ?: r.createdAt }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (visible.isEmpty()) item { ChatEmptyState(if (rooms.isEmpty()) "เริ่มแชตห้องแรก" else "ไม่พบรายการ",
                    if (rooms.isEmpty()) "สร้างห้องแล้วส่งรหัสเชิญให้คู่สนทนา\nหรือเข้าร่วมด้วยรหัสที่ได้รับ" else "ลองเปลี่ยนคำค้นหาหรือตัวกรอง") }
                items(visible, key = { it.id }) { r ->
                    ChatRoomCard(r, messages.filter { it.roomId == r.id }) {
                        roomId = r.id; search = ""; filter = "ทั้งหมด"; focus.clearFocus()
                    }
                }
            }
        } else {
            if (!keyboardVisible) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (room?.memberCount == 1) TextButton(onClick = {
                    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("รหัสเชิญ SOSAppPro", roomId))
                    error = "คัดลอกรหัสแล้ว ส่งให้ผู้ที่ต้องการเชิญเท่านั้น"
                }) { Text("คัดลอกรหัสเชิญ • 1/2 คน") }
                TextButton(onClick = { runAction { if (!service.loadOlder(roomId!!)) error = "โหลดประวัติที่มีครบแล้ว" } }, enabled = !busy) { Text("โหลดข้อความก่อนหน้า") }
            }
            val visible = messages.filter { it.roomId == roomId &&
                (search.isBlank() || it.text.contains(search, true) || it.fileName.contains(search, true)) && when (filter) {
                    "รูปภาพ" -> it.mime.startsWith("image/")
                    "ไฟล์" -> it.fileName.isNotEmpty() && !it.mime.startsWith("image/")
                    "รอส่ง" -> it.state != "SYNCED"
                    else -> true
                } }
            val listState = rememberLazyListState()
            val lastVisibleIndex by rememberUpdatedState(visible.lastIndex)
            // On older Android versions the resize arrives after the IME visibility event.
            LaunchedEffect(roomId, listState) {
                snapshotFlow { listState.layoutInfo.viewportSize.height }.collect { height ->
                    if (height > 0 && lastVisibleIndex >= 0) listState.scrollToItem(lastVisibleIndex)
                }
            }
            LaunchedEffect(roomId, visible.lastOrNull()?.id, keyboardVisible) {
                if (visible.isNotEmpty()) {
                    withFrameNanos { }
                    listState.animateScrollToItem(visible.lastIndex)
                }
            }
            LazyColumn(Modifier.weight(1f).testTag("chat-messages"), state = listState, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (visible.isEmpty()) item {
                    val filtering = search.isNotBlank() || filter != "ทั้งหมด"
                    ChatEmptyState(if (filtering) "ไม่พบข้อความ" else "พร้อมรับฟังคุณ",
                        if (filtering) "ลองเปลี่ยนคำค้นหาหรือตัวกรอง" else "ส่งข้อความ รูปภาพ หรือไฟล์\nเพื่อเริ่มประสานความช่วยเหลือ")
                }
                itemsIndexed(visible, key = { _, it -> it.id }) { index, message ->
                    val day = chatTime(message.createdAt, "dd MMM yyyy")
                    if (index == 0 || chatTime(visible[index - 1].createdAt, "dd MMM yyyy") != day) {
                        Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                            Surface(color = TealSoft, shape = RoundedCornerShape(20.dp)) {
                                Text(day, Modifier.padding(horizontal = 12.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall, color = Teal)
                            }
                        }
                    }
                    ChatMessageBubble(message, message.senderUid == uid, service, !busy) {
                        runAction {
                                val file = service.download(message)
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file, message.fileName)
                                val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, message.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                context.startActivity(Intent.createChooser(intent, "เปิดไฟล์แนบ"))
                        }
                    }
                }
            }
            if (messages.any { it.roomId == roomId && it.state == "FAILED" }) TextButton(onClick = { runAction { service.dao.retry(uid); service.schedule() } }) { Text("ลองส่งรายการที่ไม่สำเร็จอีกครั้ง") }
            if (attachment != null) Surface(color = TealSoft, shape = RoundedCornerShape(16.dp)) {
                Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (mime.startsWith("image/")) Icons.Outlined.Image else Icons.Outlined.Description, null, tint = Teal)
                    Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                        Text(fileName, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                        Text("${attachmentSize(bytes)} · พร้อมแนบ", color = Muted, style = MaterialTheme.typography.labelSmall)
                    }
                    IconButton(onClick = { service.discardAttachment(attachment); path = "" }, enabled = !busy) { Icon(Icons.Outlined.Close, "เอาไฟล์ออก") }
                }
            }
            Surface(color = Color.White, shape = RoundedCornerShape(26.dp), shadowElevation = 1.dp) {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(onClick = { picker.launch(CHAT_MIME_TYPES) }, enabled = !busy && service.canAttach) { Icon(Icons.Outlined.AddCircleOutline, "แนบไฟล์") }
                OutlinedTextField(text, { text = it.take(2000) }, modifier = Modifier.weight(1f).testTag("chat-input"),
                    placeholder = { Text("พิมพ์ข้อความ…") }, maxLines = 4, enabled = !busy, shape = RoundedCornerShape(20.dp),
                    colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Color.Transparent, focusedBorderColor = TealSoft))
                FilledIconButton(onClick = { runAction { service.send(roomId!!, text, attachment); text = ""; path = "" } },
                    enabled = !busy && room != null && (text.isNotBlank() || attachment != null), modifier = Modifier.size(48.dp).testTag("chat-send")) { Icon(Icons.AutoMirrored.Outlined.Send, "ส่งข้อความ") }
            }
            }
            if (!keyboardVisible) Text(if (service.canAttach) "JPG / PNG / WebP / PDF / TXT • สูงสุด 10 MB" else "แนบไฟล์ได้เมื่อเปิดบริการ Storage แล้ว",
                style = MaterialTheme.typography.bodySmall, color = Muted)
        }
    }
    if (dialog.isNotEmpty()) AlertDialog(onDismissRequest = { if (!busy) dialog = "" }, title = { Text(dialog) },
        text = { Column { OutlinedTextField(input, { input = it.take(if (dialog == "สร้างห้อง") 60 else 36) }, label = { Text(if (dialog == "สร้างห้อง") "ชื่อห้อง" else "รหัสเชิญ") })
            if (error.isNotEmpty()) Text(error, color = SosRed) } },
        confirmButton = { TextButton(enabled = !busy && input.isNotBlank(), onClick = { runAction {
            roomId = if (dialog == "สร้างห้อง") service.createRoom(input) else service.joinRoom(input)
            search = ""; filter = "ทั้งหมด"; dialog = ""
        } }) { Text(if (busy) "กำลังดำเนินการ…" else "ยืนยัน") } },
        dismissButton = { TextButton(enabled = !busy, onClick = { dialog = "" }) { Text("ยกเลิก") } })
}
