package com.sosapppro.chat

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sosapppro.location.*
import com.sosapppro.ui.*
import com.sosapppro.ui.icons.PhosphorIcons
import java.io.File
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatScreen(
        service: ChatService,
        uid: String?,
        direct: DirectChatService? = null,
        directPeer: String? = null,
        selectDirect: (String?) -> Unit = {},
        running: Boolean = false,
        connectedNodes: Collection<String> = emptyList(),
        startNetwork: () -> Unit = {},
        onConversationOpenChanged: (Boolean) -> Unit = {},
        requestedRoom: String? = null,
        roomOpenSignal: Int = 0
) {
    val directRooms by
            remember(direct) { direct?.dao?.rooms() ?: flowOf(emptyList()) }
                    .collectAsState(emptyList())
    val directMessages by
            remember(direct) { direct?.dao?.allMessages() ?: flowOf(emptyList()) }
                    .collectAsState(emptyList())
    val rooms by
            remember(uid) { uid?.let(service.dao::rooms) ?: flowOf(emptyList()) }
                    .collectAsState(emptyList())
    val storedMessages by
            remember(uid) { uid?.let(service.dao::messages) ?: flowOf(emptyList()) }
                    .collectAsState(emptyList())
    val messages =
            remember(storedMessages) {
                collapseLocations(storedMessages, { it.text }, { it.roomId + ":" + it.senderUid })
            }
    val status by service.status.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    var roomId by rememberSaveable { mutableStateOf<String?>(null) }
    var consumedRoomSignal by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(roomOpenSignal) {
        if (roomOpenSignal != consumedRoomSignal) {
            consumedRoomSignal = roomOpenSignal
            roomId = requestedRoom
        }
    }
    val notifyConversationOpen by rememberUpdatedState(onConversationOpenChanged)
    val conversationOpen = roomId != null || (directPeer != null && direct != null)
    SideEffect { notifyConversationOpen(conversationOpen) }
    DisposableEffect(Unit) { onDispose { notifyConversationOpen(false) } }
    var search by rememberSaveable(roomId) { mutableStateOf("") }
    var filter by rememberSaveable(roomId) { mutableStateOf("ทั้งหมด") }
    var showSearch by rememberSaveable(roomId) { mutableStateOf(false) }
    var viewingImage by remember(uid, roomId) { mutableStateOf<File?>(null) }
    var viewingVideo by remember(uid, roomId) { mutableStateOf<File?>(null) }

    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var dialog by remember { mutableStateOf("") }
    var showInvite by rememberSaveable { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    val room = rooms.firstOrNull { it.id == roomId }

    val keyboardVisible = WindowInsets.isImeVisible
    val focus = LocalFocusManager.current
    fun runAction(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = ""
        scope.launch {
            try {
                action()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                error =
                        if (e is IllegalArgumentException || e is IllegalStateException)
                                e.message.orEmpty()
                        else "ทำรายการไม่ได้ ตรวจอินเทอร์เน็ต บัญชี และสิทธิ์ห้อง แล้วลองใหม่"
            } finally {
                busy = false
            }
        }
    }
    DisposableEffect(roomId, uid, lifecycleState) {
        service.openRoom =
                if (uid != null && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)) roomId
                else null
        onDispose { service.openRoom = null }
    }
    LaunchedEffect(roomId, uid, lifecycleState, messages.count { !it.seen }) {
        if (uid != null && roomId != null && lifecycleState.isAtLeast(Lifecycle.State.RESUMED))
                service.dao.markRead(uid, roomId!!)
    }
    LaunchedEffect(directPeer) { if (directPeer != null) roomId = null }
    if (directPeer != null && direct != null) {
        DirectConversation(
                direct,
                directPeer,
                directRooms.firstOrNull { it.nodeId == directPeer }?.name ?: "อุปกรณ์",
                running,
                directPeer in connectedNodes,
                startNetwork,
                service.attachments
        ) { selectDirect(null) }
        return
    }
    BackHandler(roomId != null) { roomId = null }
    Column(
            Modifier.fillMaxSize().padding(horizontal = 20.dp).padding(top = 16.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
        ) {
            if (roomId != null) {
                IconButton(
                        onClick = {
                            roomId = null
                            focus.clearFocus()
                        },
                        enabled = !busy
                ) { Icon(PhosphorIcons.ArrowLeft, "กลับไปห้องแชต") }
                ChatAvatar(room?.title.orEmpty(), small = true)
                Spacer(Modifier.width(8.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                        if (roomId == null) "แชต" else room?.title ?: "กำลังโหลดห้อง…",
                        style =
                                if (roomId == null) MaterialTheme.typography.headlineSmall
                                else MaterialTheme.typography.titleMedium,
                        color = Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                )
                if (roomId != null)
                        Text(
                                "${room?.memberCount ?: 1}/2 คน · Cloud",
                                style = MaterialTheme.typography.bodySmall,
                                color = Muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                        )
            }
            if (roomId == null)
                    HelpButton(
                            "การใช้งานแชต",
                            "แชตใกล้ตัวใช้ได้ทันที เปิดเครือข่ายใกล้ตัวบนทั้งสองเครื่องเพื่อค้นหาและเชื่อมต่อ\n\nเข้าสู่ระบบที่หน้าโปรไฟล์เพื่อสร้างห้องหรือเข้าร่วมด้วยรหัส ห้องออนไลน์รองรับ 2 คน\n\nค้นหาชื่อห้องและข้อความที่เก็บในเครื่องได้จากช่องค้นหา"
                    )
            if (roomId != null)
                    IconButton(
                            onClick = {
                                showSearch = !showSearch
                                if (!showSearch) {
                                    search = ""
                                    filter = "ทั้งหมด"
                                    focus.clearFocus()
                                }
                            },
                            modifier = Modifier.testTag("chat-toggle-search")
                    ) { Icon(PhosphorIcons.MagnifyingGlass, "ค้นหาและกรอง") }
            if (roomId != null && room?.memberCount == 1)
                    IconButton(
                            onClick = { showInvite = true },
                            modifier = Modifier.testTag("chat-show-invite")
                    ) { Icon(PhosphorIcons.UserPlus, "แสดงรหัสเชิญ") }
            IconButton(
                    onClick = {
                        service.stop()
                        service.start()
                    },
                    enabled = uid != null && !busy
            ) { Icon(PhosphorIcons.ArrowClockwise, "รีเฟรช") }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (error.isNotEmpty()) Text(error, color = SosRed)
        if (status.isNotEmpty())
                Text(status, color = Muted, style = MaterialTheme.typography.bodySmall)
        if (roomId == null || showSearch) {
            OutlinedTextField(
                    search,
                    { search = it },
                    modifier = Modifier.fillMaxWidth().testTag("chat-search"),
                    singleLine = true,
                    shape = RoundedCornerShape(20.dp),
                    placeholder = {
                        Text(
                                if (roomId == null) "ค้นหาห้องหรือข้อความ"
                                else "ค้นหาข้อความ / ชื่อไฟล์ที่โหลดแล้ว"
                        )
                    },
                    leadingIcon = { Icon(PhosphorIcons.MagnifyingGlass, null) }
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (if (roomId == null) listOf("ทั้งหมด", "ยังไม่อ่าน")
                        else listOf("ทั้งหมด", "รูปภาพ", "ไฟล์", "รอส่ง"))
                        .forEach { item ->
                            FilterChip(
                                    selected = filter == item,
                                    onClick = { filter = item },
                                    label = { Text(item) }
                            )
                        }
            }
        }
        if (roomId == null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                        onClick = {
                            dialog = "สร้างห้อง"
                            input = ""
                        },
                        colors = pinkButtonColors(),
                        enabled = !busy && uid != null,
                        modifier = Modifier.testTag("chat-create")
                ) {
                    Icon(PhosphorIcons.Plus, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("สร้างห้อง")
                }
                OutlinedButton(
                        onClick = {
                            dialog = "เข้าร่วมด้วยรหัส"
                            input = ""
                        },
                        enabled = !busy && uid != null,
                        modifier = Modifier.testTag("chat-join")
                ) { Text("เข้าร่วมด้วยรหัส") }
            }
            if (uid == null)
                    Text(
                            "เข้าสู่ระบบที่โปรไฟล์เพื่อใช้ห้องออนไลน์",
                            style = MaterialTheme.typography.bodySmall,
                            color = Muted
                    )
            if (direct != null) NearbyBanner(running, connectedNodes.size, startNetwork)
            val visible =
                    rooms
                            .filter { r ->
                                val roomMessages = messages.filter { it.roomId == r.id }
                                (filter != "ยังไม่อ่าน" || roomMessages.any { !it.seen }) &&
                                        (search.isBlank() ||
                                                r.title.contains(search, true) ||
                                                roomMessages.any {
                                                    it.text.contains(search, true) ||
                                                            it.fileName.contains(search, true)
                                                })
                            }
                            .sortedByDescending { r ->
                                messages.lastOrNull { it.roomId == r.id }?.createdAt ?: r.createdAt
                            }
            val nearbyVisible =
                    directRooms.filter { r ->
                        val history = directMessages.filter { it.peerNodeId == r.nodeId }
                        (filter != "ยังไม่อ่าน" || history.any { !it.seen }) &&
                                (search.isBlank() ||
                                        r.name.contains(search, true) ||
                                        history.any {
                                            it.text.contains(search, true) ||
                                                    it.media()?.fileName?.contains(search, true) ==
                                                            true
                                        })
                    }
            val entries =
                    (visible.map {
                                Triple(
                                        "cloud:" + it.id,
                                        messages.lastOrNull { m -> m.roomId == it.id }?.createdAt
                                                ?: it.createdAt,
                                        false
                                )
                            } +
                                    nearbyVisible.map {
                                        Triple("nearby:" + it.nodeId, it.updatedAt, true)
                                    })
                            .sortedByDescending { it.second }
            LazyColumn(Modifier.weight(1f)) {
                if (entries.isEmpty())
                        item {
                            ChatEmptyState(
                                    "ยังไม่มีบทสนทนา",
                                    "แตะ SOS ที่ได้รับเพื่อเริ่มแชต\nหรือสร้างห้องและแชร์รหัสเชิญ"
                            )
                        }
                itemsIndexed(entries, key = { _, entry -> entry.first }) { index, entry ->
                    if (entry.third) {
                        val r = nearbyVisible.first { "nearby:" + it.nodeId == entry.first }
                        val history = directMessages.filter { it.peerNodeId == r.nodeId }
                        Surface(
                                onClick = {
                                    roomId = null
                                    selectDirect(r.nodeId)
                                    focus.clearFocus()
                                },
                                modifier =
                                        Modifier.fillMaxWidth().testTag("direct-room-${r.nodeId}"),
                                color = Color.Transparent
                        ) {
                            Row(
                                    Modifier.padding(horizontal = 2.dp, vertical = 18.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                            ) {
                                ChatAvatar(
                                        r.name,
                                        connectionColor =
                                                if (r.nodeId in connectedNodes) PinkInk else Muted
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                            r.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                            history.lastOrNull()?.let {
                                                locationPreview(it.text).ifBlank {
                                                    it.media()?.let { media ->
                                                        when {
                                                            media.mime.startsWith("image/") ->
                                                                    "รูปภาพ"
                                                            media.mime.startsWith("video/") ->
                                                                    "วิดีโอ"
                                                            else -> media.fileName
                                                        }
                                                    }
                                                            ?: "ไฟล์แนบ"
                                                }
                                            }
                                                    ?: "เริ่มสนทนา",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Muted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                            if (r.nodeId in connectedNodes)
                                                    "ใกล้ตัว • เชื่อมต่อแล้ว"
                                            else "ใกล้ตัว • รอเชื่อมต่อ",
                                            color = Muted,
                                            style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                val count = history.count { !it.seen }
                                Column(
                                        horizontalAlignment = Alignment.End,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                            chatTime(entry.second),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Muted
                                    )
                                    if (count > 0)
                                            Badge { Text(if (count > 99) "99+" else "$count") }
                                }
                            }
                        }
                    } else {
                        val r = visible.first { "cloud:" + it.id == entry.first }
                        ChatRoomCard(r, messages.filter { it.roomId == r.id }) {
                            roomId = r.id
                            selectDirect(null)
                            search = ""
                            filter = "ทั้งหมด"
                            focus.clearFocus()
                        }
                    }
                    if (index < entries.lastIndex)
                            HorizontalDivider(Modifier.padding(start = 68.dp), color = Line)
                }
            }
        } else {
            if (!keyboardVisible)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (room?.memberCount == 1)
                                TextButton(
                                        onClick = {
                                            (context.getSystemService(Context.CLIPBOARD_SERVICE) as
                                                            ClipboardManager)
                                                    .setPrimaryClip(
                                                            ClipData.newPlainText(
                                                                    "รหัสเชิญ SOSAppPro",
                                                                    roomId
                                                            )
                                                    )
                                            error = "คัดลอกรหัสแล้ว ส่งให้ผู้ที่ต้องการเชิญเท่านั้น"
                                        }
                                ) { Text("คัดลอกรหัสเชิญ • 1/2 คน") }
                        TextButton(
                                onClick = {
                                    runAction {
                                        if (!service.loadOlder(roomId!!))
                                                error = "โหลดประวัติที่มีครบแล้ว"
                                    }
                                },
                                enabled = !busy
                        ) { Text("โหลดข้อความก่อนหน้า") }
                    }
            val visible =
                    messages.filter {
                        it.roomId == roomId &&
                                (search.isBlank() ||
                                        it.text.contains(search, true) ||
                                        it.fileName.contains(search, true)) &&
                                when (filter) {
                                    "รูปภาพ" -> it.mime.startsWith("image/")
                                    "ไฟล์" ->
                                            it.fileName.isNotEmpty() &&
                                                    !it.mime.startsWith("image/")
                                    "รอส่ง" -> it.state != "SYNCED"
                                    else -> true
                                }
                    }
            val listState = rememberLazyListState()
            val lastVisibleIndex by rememberUpdatedState(visible.lastIndex)
            // On older Android versions the resize arrives after the IME visibility event.
            LaunchedEffect(roomId, listState) {
                snapshotFlow { listState.layoutInfo.viewportSize.height }.collect { height ->
                    if (height > 0 && lastVisibleIndex >= 0)
                            listState.scrollToItem(lastVisibleIndex)
                }
            }
            LaunchedEffect(roomId, visible.lastOrNull()?.id, keyboardVisible) {
                if (visible.isNotEmpty()) {
                    withFrameNanos {}
                    listState.animateScrollToItem(visible.lastIndex)
                }
            }
            LazyColumn(
                    Modifier.weight(1f).testTag("chat-messages"),
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (visible.isEmpty())
                        item {
                            val filtering = search.isNotBlank() || filter != "ทั้งหมด"
                            ChatEmptyState(
                                    if (filtering) "ไม่พบข้อความ" else "พร้อมรับฟังคุณ",
                                    if (filtering) "ลองเปลี่ยนคำค้นหาหรือตัวกรอง"
                                    else "ส่งข้อความ รูปภาพ หรือไฟล์\nเพื่อเริ่มประสานความช่วยเหลือ"
                            )
                        }
                itemsIndexed(visible, key = { _, it -> it.id }) { index, message ->
                    val day = chatTime(message.createdAt, "dd MMM yyyy")
                    if (index == 0 || chatTime(visible[index - 1].createdAt, "dd MMM yyyy") != day
                    ) {
                        Box(
                                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                        ) {
                            Surface(color = PinkSoft, shape = RoundedCornerShape(20.dp)) {
                                Text(
                                        day,
                                        Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PinkInk
                                )
                            }
                        }
                    }
                    ChatMessageBubble(message, message.senderUid == uid, service, !busy) {
                        runAction {
                            val file =
                                    File(message.localPath).takeIf {
                                        message.localPath.isNotEmpty() && it.isFile
                                    }
                                            ?: service.download(message)
                            if (message.mime.startsWith("image/")) viewingImage = file
                            else if (message.mime.startsWith("video/")) viewingVideo = file
                            else {
                                val uri =
                                        FileProvider.getUriForFile(
                                                context,
                                                "${context.packageName}.files",
                                                file,
                                                message.fileName
                                        )
                                val intent =
                                        Intent(Intent.ACTION_VIEW)
                                                .setDataAndType(uri, message.mime)
                                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                context.startActivity(Intent.createChooser(intent, "เปิดไฟล์แนบ"))
                            }
                        }
                    }
                }
            }
            if (messages.any { it.roomId == roomId && it.state == "FAILED" })
                    TextButton(
                            onClick = {
                                runAction {
                                    service.dao.retry(requireNotNull(uid))
                                    service.schedule()
                                }
                            }
                    ) { Text("ลองส่งรายการที่ไม่สำเร็จอีกครั้ง") }
            ChatComposer(
                    "cloud:$uid:$roomId",
                    service.attachments,
                    service.canAttach,
                    enabled = room != null,
                    locationTarget = roomId?.let { ShareTarget("cloud", it) }
            ) { draft, file -> service.send(requireNotNull(roomId), draft, file) }
        }
    }
    viewingImage?.let { file -> LocalImageViewer(file) { viewingImage = null } }
    viewingVideo?.let { file -> LocalVideoViewer(file) { viewingVideo = null } }
    if (dialog.isNotEmpty())
            AlertDialog(
                    onDismissRequest = { if (!busy) dialog = "" },
                    title = { Text(dialog) },
                    text = {
                        Column {
                            OutlinedTextField(
                                    input,
                                    { input = it.take(if (dialog == "สร้างห้อง") 60 else 500) },
                                    modifier = Modifier.testTag("chat-invite-input"),
                                    label = {
                                        Text(
                                                if (dialog == "สร้างห้อง") "ชื่อห้อง"
                                                else "รหัสเชิญหรือข้อความเชิญ"
                                        )
                                    }
                            )
                            if (error.isNotEmpty()) Text(error, color = SosRed)
                        }
                    },
                    confirmButton = {
                        TextButton(
                                enabled = !busy && input.isNotBlank(),
                                onClick = {
                                    runAction {
                                        roomId =
                                                if (dialog == "สร้างห้อง") service.createRoom(input)
                                                else service.joinRoom(input)
                                        search = ""
                                        filter = "ทั้งหมด"
                                        dialog = ""
                                        focus.clearFocus()
                                    }
                                }
                        ) { Text(if (busy) "กำลังดำเนินการ…" else "ยืนยัน") }
                    },
                    dismissButton = {
                        TextButton(enabled = !busy, onClick = { dialog = "" }) { Text("ยกเลิก") }
                    }
            )
    if (showInvite && roomId != null)
            AlertDialog(
                    onDismissRequest = { showInvite = false },
                    title = { Text("เชิญคู่สนทนา") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                    "ให้อีกฝ่ายเข้าสู่ระบบ แล้วเลือกเข้าร่วมด้วยรหัส ห้องนี้รับคู่สนทนาได้หนึ่งคน"
                            )
                            androidx.compose.foundation.text.selection.SelectionContainer {
                                Text(roomId!!, modifier = Modifier.testTag("chat-invite-code"))
                            }
                            TextButton(
                                    onClick = {
                                        val invite =
                                                "เข้าร่วมแชต SOSAppPro\n$roomId\nเปิดแอปแล้วเลือกเข้าร่วมด้วยรหัส"
                                        context.startActivity(
                                                Intent.createChooser(
                                                        Intent(Intent.ACTION_SEND)
                                                                .setType("text/plain")
                                                                .putExtra(
                                                                        Intent.EXTRA_TEXT,
                                                                        invite
                                                                ),
                                                        "แชร์รหัสเชิญ"
                                                )
                                        )
                                    }
                            ) { Text("แชร์คำเชิญ") }
                        }
                    },
                    confirmButton = {
                        TextButton(
                                onClick = {
                                    (context.getSystemService(Context.CLIPBOARD_SERVICE) as
                                                    ClipboardManager)
                                            .setPrimaryClip(
                                                    ClipData.newPlainText(
                                                            "รหัสเชิญ SOSAppPro",
                                                            roomId
                                                    )
                                            )
                                    showInvite = false
                                    error = "คัดลอกรหัสเชิญแล้ว"
                                }
                        ) { Text("คัดลอกรหัส") }
                    },
                    dismissButton = { TextButton(onClick = { showInvite = false }) { Text("ปิด") } }
            )
}
