package com.sosapppro.chat

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sosapppro.location.*
import com.sosapppro.ui.*
import com.sosapppro.ui.icons.PhosphorIcons
import java.io.File
import kotlinx.coroutines.*

@Composable
internal fun DirectConversation(
        chat: DirectChatService,
        peer: String,
        name: String,
        running: Boolean,
        connected: Boolean,
        startNetwork: () -> Unit,
        attachments: ChatAttachments,
        back: () -> Unit
) {
    val storedMessages by
            remember(chat, peer) { chat.dao.messages(peer) }.collectAsState(emptyList())
    val hopTraces by remember(chat) { chat.hopTraces() }.collectAsState(emptyList())
    val progress by remember(chat, peer) { chat.deliveryProgress(peer) }.collectAsState(emptyList())
    val byMessage = remember(progress) { progress.associateBy { it.id } }
    val now by
            produceState(System.currentTimeMillis(), peer) {
                while (true) {
                    delay(1_000)
                    value = System.currentTimeMillis()
                }
            }
    val messages =
            remember(storedMessages) {
                collapseLocations(storedMessages, { it.text }, { it.mine.toString() })
            }
    val scroll = rememberLazyListState()
    val latestDeliveredId = messages.lastOrNull { it.mine && it.delivered }?.id
    var viewport by remember { mutableIntStateOf(0) }
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    BackHandler(onBack = back)
    LaunchedEffect(peer, lifecycleState, messages) {
        if (!lifecycleState.isAtLeast(Lifecycle.State.RESUMED)) return@LaunchedEffect
        snapshotFlow {
            scroll.layoutInfo.visibleItemsInfo.mapNotNull { item ->
                messages.firstOrNull { it.id == item.key && !it.mine && it.delivered && it.readAt == 0L }?.id
            }
        }.collect { ids -> withContext(Dispatchers.IO) { chat.markVisibleRead(peer, ids) } }
    }
    LaunchedEffect(peer, messages.size, viewport) {
        if (messages.isNotEmpty()) scroll.requestScrollToItem(messages.lastIndex)
    }
    Column(
            Modifier.fillMaxSize().padding(horizontal = 18.dp).padding(top = 10.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = back) {
                Icon(PhosphorIcons.ArrowLeft, null, Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("กลับ")
            }
            ChatAvatar(name, small = true, connectionColor = if (connected) PinkInk else Muted)
            Text(
                    name,
                    Modifier.weight(1f).padding(start = 8.dp),
                    style = MaterialTheme.typography.titleMedium
            )
        }
        Text(
                if (connected) "ใกล้ตัว • เชื่อมต่อแล้ว • พร้อมส่งข้อความ" else "ใกล้ตัว • รอเชื่อมต่อ • เก็บข้อความไว้ส่งให้อัตโนมัติ",
                style = MaterialTheme.typography.bodySmall
        )
        if (!running) NearbyBanner(false, 0, startNetwork)
        LazyColumn(
                Modifier.weight(1f).fillMaxWidth().onSizeChanged { viewport = it.height },
                state = scroll,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            itemsIndexed(messages, key = { _, it -> it.id }) { index, message ->
                ChatTimeSeparator(messages.getOrNull(index - 1)?.createdAt, message.createdAt)
                DirectBubble(
                        message,
                        chat,
                        running,
                        startNetwork,
                        deliveryLabel(message, byMessage[message.id], running, connected, now),
                        when {
                            message.readAt > 0 -> "อ่านแล้ว"
                            message.delivered -> if (message.id == latestDeliveredId) "ส่งแล้ว" else ""
                            connected -> "กำลังส่ง • รอผู้รับยืนยัน"
                            else -> "รอเชื่อมต่อ"
                        }
                )
                if (message.mine && message.media() == null && decodeLocation(message.text) == null) {
                    ChatHopBadge(hopTraces.filter { it.messageId == message.id && it.trace().root.category == "TEXT" },
                        now, chat.nodeId, peer, name, message.delivered)
                }
            }
        }
        ChatComposer(
                "nearby:$peer",
                attachments,
                chat.canAttach,
                "direct-input",
                "direct-send",
                locationTarget = ShareTarget("nearby", peer),
                optimizeImages = true
        ) { text, file ->
            withContext(Dispatchers.IO) { chat.send(peer, text, file) }
            file?.let(attachments::discard)
            if (!running) startNetwork()
        }
    }
}

@Composable
private fun DirectBubble(
        message: DirectMessage,
        chat: DirectChatService,
        running: Boolean,
        startNetwork: () -> Unit,
        delivery: String,
        shortStatus: String
) {
    val context = LocalContext.current
    val media = remember(message.payload) { message.media() }
    val isImage = media?.mime?.startsWith("image/") == true
    val isVoice = media?.mime?.startsWith("audio/") == true
    val isVideo = media?.mime?.startsWith("video/") == true
    var error by remember(message.id) { mutableStateOf("") }
    var image by remember(message.id) { mutableStateOf<ImageBitmap?>(null) }
    var viewing by remember(message.id) { mutableStateOf<File?>(null) }
    var viewingVideo by remember(message.id) { mutableStateOf<File?>(null) }
    var showStatus by remember(message.id) { mutableStateOf(false) }
    val backup =
            when {
                message.cloudSynced -> "สำรอง Cloud แล้ว"
                message.cloudError.isNotEmpty() -> "สำรองไม่สำเร็จ • กดลองซิงก์ใหม่ที่หน้าคิวซิงก์"
                else -> "รอสำรองเมื่อออนไลน์และลงชื่อเข้าใช้"
            }
    LaunchedEffect(message.id, message.delivered) {
        if (media?.mime?.startsWith("image/") == true && (message.mine || message.delivered)) {
            image =
                    withContext(Dispatchers.IO) {
                        runCatching { readChatImage(chat.attachmentFile(message), 1024) }
                                .getOrNull()
                    }
        }
    }
    Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = if (message.mine) Alignment.End else Alignment.Start
    ) {
        Surface(
                Modifier.widthIn(max = 300.dp),
                color = if (message.mine) BrandPink else MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp)
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val foreground = if (message.mine) OnPink else MaterialTheme.colorScheme.onSurface
                val point =
                        decodeLocation(message.text)
                                ?: legacyLocation(message.text, message.id, message.createdAt)
                if (point != null)
                        LocationMessageCard(point, foreground) {
                            openLocationMap(
                                    context,
                                    "nearby",
                                    message.peerNodeId,
                                    if (message.mine) chat.nodeId else message.peerNodeId,
                                    point,
                                    "ตำแหน่งคู่สนทนา"
                            )
                        }
                else if (message.text.isNotEmpty()) ChatMessageText(message.text, foreground)
                image?.let {
                    Image(
                            it,
                            "รูปภาพ",
                            Modifier.width(240.dp)
                                    .aspectRatio(it.width.toFloat() / it.height)
                                    .clip(RoundedCornerShape(12.dp))
                                    .testTag("direct-image-${message.id}")
                                    .clickable(onClickLabel = "ดูรูปภาพในแอป") {
                                        viewing = chat.attachmentFile(message)
                                    },
                            contentScale = ContentScale.Fit
                    )
                }
                if (media != null) {
                    if (isVoice && (message.mine || message.delivered)) ChatVoice(media.fileName) { chat.attachmentFile(message) }
                    if (isVideo && (message.mine || message.delivered))
                            ChatVideoPreview(
                                    key = message.id,
                                    tag = "direct-attachment-${message.id}",
                                    loadFile = { chat.attachmentFile(message) },
                                    onOpen = { viewingVideo = chat.attachmentFile(message) }
                            )
                    if (!message.mine && !message.delivered) {
                        val received by
                                produceState(0L, message.id, message.delivered) {
                                    while (true) {
                                        value =
                                                withContext(Dispatchers.IO) {
                                                    chat.receivedBytes(message)
                                                }
                                        delay(750)
                                    }
                                }
                        val progress =
                                if (media.bytes > 0)
                                        (received.toFloat() / media.bytes).coerceIn(0f, 1f)
                                else 0f
                        Surface(color = PinkSoft, shape = RoundedCornerShape(12.dp)) {
                            Column(
                                    Modifier.widthIn(max = 240.dp).fillMaxWidth().padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                        if (media.mime.startsWith("image/")) PhosphorIcons.Image
                                        else PhosphorIcons.FileText,
                                        null,
                                        tint = PinkInk,
                                        modifier = Modifier.size(38.dp)
                                )
                                Text(
                                        "รับไฟล์แล้ว ${(progress * 100).toInt()}%",
                                        color = Ink,
                                        style = MaterialTheme.typography.labelMedium
                                )
                                LinearProgressIndicator(
                                        progress = { progress },
                                        modifier = Modifier.fillMaxWidth(),
                                        color = PinkInk
                                )
                                if (!running)
                                        TextButton(onClick = startNetwork) {
                                            Text("เชื่อมต่อเพื่อรับต่อ")
                                        }
                                else if (!isImage && !isVideo)
                                        Text(
                                                "รอเชื่อมต่อผู้ส่งหรืออุปกรณ์ที่มีส่วนที่เหลือ • ไม่ต้องใช้อินเทอร์เน็ต",
                                                color = Muted,
                                                style = MaterialTheme.typography.bodySmall
                                        )
                            }
                        }
                    }
                    if (!isImage && !isVideo && !isVoice) {
                        Text(
                                media.fileName,
                                color = foreground,
                                style = MaterialTheme.typography.labelMedium
                        )
                        Text(
                                attachmentSize(media.bytes),
                                color = foreground,
                                style = MaterialTheme.typography.labelSmall
                        )
                    }
                    if (!isVoice && !isVideo &&
                                    (message.mine || message.delivered) &&
                                    (!isImage || image == null)
                    )
                            TextButton(
                                    onClick = {
                                        try {
                                            val file = chat.attachmentFile(message)
                                            check(file.isFile) { "ไม่พบไฟล์ในเครื่อง" }
                                            if (media.mime.startsWith("image/")) viewing = file
                                            else {
                                                val uri =
                                                        FileProvider.getUriForFile(
                                                                context,
                                                                "${context.packageName}.files",
                                                                file,
                                                                media.fileName
                                                        )
                                                context.startActivity(
                                                        Intent.createChooser(
                                                                Intent(Intent.ACTION_VIEW)
                                                                        .setDataAndType(
                                                                                uri,
                                                                                media.mime
                                                                        )
                                                                        .addFlags(
                                                                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                                                                        ),
                                                                "เปิดไฟล์แนบ"
                                                        )
                                                )
                                            }
                                        } catch (_: Exception) {
                                            error =
                                                    "เปิดไฟล์ไม่ได้ ตรวจว่ามีแอปที่รองรับไฟล์ชนิดนี้"
                                        }
                                    },
                                    modifier = Modifier.testTag("direct-attachment-${message.id}")
                            ) {
                                Text(
                                        when {
                                            media.mime.startsWith("image/") -> "ดูรูปภาพ"
                                            else -> "เปิดไฟล์แนบ"
                                        },
                                        color = foreground
                                )
                            }
                }
                TextButton(
                        onClick = { showStatus = true },
                        modifier =
                                Modifier.align(Alignment.End)
                                        .testTag("direct-status-${message.id}"),
                        contentPadding = PaddingValues(horizontal = 4.dp),
                        colors = ButtonDefaults.textButtonColors(contentColor = foreground)
                ) {
                    Text(chatTime(message.createdAt), style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.width(8.dp))
                    if (message.mine && !message.delivered) {
                        Icon(
                                PhosphorIcons.Clock,
                                delivery,
                                Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Icon(
                            if (message.cloudSynced) PhosphorIcons.CloudCheck
                            else if (message.cloudError.isNotEmpty()) PhosphorIcons.WarningCircle
                            else PhosphorIcons.CloudArrowUp,
                            backup,
                            Modifier.size(18.dp)
                    )
                }
                if (!isVideo && message.cloudError.isNotEmpty())
                        Text(
                                "สำรองไม่สำเร็จ • แตะสถานะเพื่อดูรายละเอียด",
                                color = foreground,
                                style = MaterialTheme.typography.labelSmall
                        )
            }
        }
        if (message.mine) {
            val statusModifier = Modifier.padding(top = 4.dp, end = 4.dp).testTag("direct-read-status-${message.id}")
            if (message.readAt > 0) ReadReceiptIcon(statusModifier)
            else if (shortStatus.isNotEmpty()) Row(
                    statusModifier,
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (message.delivered) Icon(
                        PhosphorIcons.Check,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = Muted
                )
                Text(shortStatus, color = Muted, style = MaterialTheme.typography.labelSmall)
            }
        }
        if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
    }
    viewing?.let { LocalImageViewer(it) { viewing = null } }
    viewingVideo?.let { LocalVideoViewer(it) { viewingVideo = null } }
    if (showStatus)
            AlertDialog(
                    onDismissRequest = { showStatus = false },
                    title = { Text("สถานะข้อความ") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("บันทึกในเครื่อง • ${chatTime(message.createdAt, "dd/MM HH:mm")}")
                            if (message.mine) Text(delivery)
                            Text(backup)
                            Text(
                                    "การสำรอง Cloud ไม่ได้ยืนยันว่าผู้รับอ่านแล้ว",
                                    style = MaterialTheme.typography.bodySmall
                            )
                        }
                    },
                    confirmButton = { TextButton(onClick = { showStatus = false }) { Text("ปิด") } }
            )
}
