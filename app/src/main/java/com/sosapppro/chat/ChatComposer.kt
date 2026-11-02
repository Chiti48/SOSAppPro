package com.sosapppro.chat

import com.sosapppro.ui.icons.PhosphorIcons
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import android.os.SystemClock
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sosapppro.data.freshLocation
import kotlinx.coroutines.*
import java.io.File
import java.util.Locale
import java.util.UUID
import com.sosapppro.location.*
import com.sosapppro.ui.BrandPink
import com.sosapppro.ui.OnPink

val CHAT_STICKERS = listOf("👍 รับทราบ", "🙏 ขอบคุณ", "🚑 กำลังไปช่วย", "💪 สู้ ๆ", "❤️ ปลอดภัยแล้ว", "🆘 ช่วยด้วย", "👋 สวัสดี", "💧 ต้องการน้ำ")
fun stickerText(value: String) = "[สติกเกอร์] $value"

/** One draft-first composer for both transports. External activities never send on the user's behalf. */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun ChatComposer(key: String, attachments: ChatAttachments, canAttach: Boolean,
    inputTag: String = "chat-input", sendTag: String = "chat-send", enabled: Boolean = true,
    locationTarget: ShareTarget? = null, optimizeImages: Boolean = false,
    send: suspend (String, ChatAttachment?) -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    var text by rememberSaveable(key) { mutableStateOf("") }
    var locationDraft by rememberSaveable(key) { mutableStateOf("") }
    var liveDialog by remember(key) { mutableStateOf(false) }
    var path by rememberSaveable(key) { mutableStateOf("") }
    var name by rememberSaveable(key) { mutableStateOf("") }
    var mime by rememberSaveable(key) { mutableStateOf("") }
    var size by rememberSaveable(key) { mutableLongStateOf(0) }
    var cameraPath by rememberSaveable(key) { mutableStateOf("") }
    var busy by remember(key) { mutableStateOf(false) }
    var preparingVideo by remember(key) { mutableStateOf<String?>(null) }
    var viewingVideo by remember(key) { mutableStateOf<File?>(null) }
    var error by remember(key) { mutableStateOf("") }
    var menu by remember(key) { mutableStateOf(false) }
    var stickers by remember(key) { mutableStateOf(false) }
    var recorder by remember(key) { mutableStateOf<MediaRecorder?>(null) }
    var recordingFile by remember(key) { mutableStateOf<File?>(null) }
    var seconds by remember(key) { mutableIntStateOf(0) }
    val levels = remember(key) { mutableStateListOf<Int>() }
    var started by remember(key) { mutableLongStateOf(0L) }
    var voiceFilename by rememberSaveable(key) { mutableStateOf("") }
    var sendVoice by rememberSaveable(key) { mutableStateOf(false) }
    var recordingReadyPath by rememberSaveable(key) { mutableStateOf("") }
    val attachment = if (path.isBlank()) null else ChatAttachment(path, name, mime, size)
    fun action(block: suspend () -> Unit) {
        if (busy) return
        busy = true; error = ""
        scope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.message ?: "ทำรายการไม่ได้ กรุณาลองอีกครั้ง" }
            finally { busy = false }
        }
    }
    fun assign(file: ChatAttachment) {
        attachment?.let(attachments::discard)
        path = file.path; name = file.name; mime = file.mime; size = file.bytes
    }
    fun import(uri: Uri, fileName: String? = null, fileMime: String? = null, cleanup: File? = null) {
        action {
            try {
                assign(attachments.import(uri, fileName, fileMime, optimizeImage = optimizeImages, onVideoProgress = { progress ->
                    preparingVideo = if (progress == null) "กำลังบีบอัดวิดีโอให้ส่งเร็วขึ้น…" else "กำลังบีบอัดวิดีโอ $progress%"
                }))
            } finally { preparingVideo = null; cleanup?.delete() }
        }
    }
    fun captureUri(file: File) = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    fun stopRecording(keep: Boolean) {
        val active = recorder ?: return
        val file = recordingFile
        recorder = null; recordingFile = null
        var valid = false
        try { active.stop(); valid = file != null && file.length() > 0 } catch (_: Exception) {
            error = "เสียงสั้นเกินไป กรุณาลองบันทึกใหม่"
        } finally { active.release() }
        if (keep && valid) {
            voiceFilename = voiceName(((SystemClock.elapsedRealtime() - started) / 1000).toInt(), levels)
            recordingReadyPath = file!!.absolutePath
        } else { sendVoice = false; file?.delete() }
    }
    fun startRecording() {
        try {
            val folder = File(context.cacheDir, "chat_capture").apply { mkdirs() }
            val file = File(folder, "voice-${UUID.randomUUID()}.m4a")
            @Suppress("DEPRECATION") val active = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
            try {
                active.setAudioSource(MediaRecorder.AudioSource.MIC)
                active.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                active.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                active.setAudioEncodingBitRate(64000); active.setAudioSamplingRate(44100)
                active.setOutputFile(file.absolutePath); active.prepare(); active.start()
                levels.clear(); started = SystemClock.elapsedRealtime(); sendVoice = false
                recordingFile = file; recorder = active; seconds = 0
            } catch (e: Exception) { active.release(); file.delete(); throw e }
        } catch (_: Exception) { error = "เปิดไมโครโฟนไม่ได้ ตรวจว่าไม่มีแอปอื่นใช้งานอยู่" }
    }
    val microphone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecording() else error = "ยังไม่ได้รับสิทธิ์ไมโครโฟน คุณยังพิมพ์ข้อความได้"
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) import(uri) }
    var cameraMenu by remember(key) { mutableStateOf(false) }
    fun finishCapture(success: Boolean, mimeType: String) {
        val file = cameraPath.takeIf { it.isNotBlank() }?.let(::File)
        cameraPath = ""
        if (success && file != null) import(captureUri(file), file.name, mimeType, file)
        else file?.delete()
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { finishCapture(it, "image/jpeg") }
    val videoCamera = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { finishCapture(it, "video/mp4") }
    fun capture(video: Boolean) {
        cameraMenu = false
        val folder = File(context.cacheDir, "chat_capture").apply { mkdirs() }
        val filename = if (video) "video-${UUID.randomUUID()}.mp4" else "photo-${UUID.randomUUID()}.jpg"
        val file = File(folder, filename)
        try {
            cameraPath = file.absolutePath
            (if (video) videoCamera else camera).launch(captureUri(file))
        } catch (_: Exception) {
            file.delete()
            cameraPath = ""
            error = "ไม่พบแอปกล้องที่ใช้งานได้"
        }
    }
    fun location() = action {
        val manager = context.getSystemService(LocationManager::class.java)
        check(androidx.core.location.LocationManagerCompat.isLocationEnabled(manager)) { "กรุณาเปิดตำแหน่งของเครื่องแล้วลองอีกครั้ง" }
        val fix = withTimeoutOrNull(45_000) { manager.freshLocation() }
        check(fix != null) { "ยังหาตำแหน่งไม่พบ ลองบริเวณโล่งหรือเปิด Wi-Fi แล้วกดใหม่" }
        check(text.length <= 1200) { "ลดข้อความเหลือไม่เกิน 1,200 ตัวอักษรก่อนแนบพิกัด" }
        locationDraft = LocationPoint(UUID.randomUUID().toString(), fix.latitude, fix.longitude, fix.accuracy, fix.capturedAt).encode()
    }
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true || grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true) location()
        else error = "กรุณาอนุญาตตำแหน่งเพื่อแนบพิกัด"
    }
    val contact = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && uri != null) action {
            val content = withContext(Dispatchers.IO) {
                context.contentResolver.query(uri, arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null)?.use { cursor ->
                    check(cursor.moveToFirst()) { "ไม่พบข้อมูลผู้ติดต่อที่เลือก" }
                    "👤 ${cursor.getString(0).take(120)}\nโทร: ${cursor.getString(1).take(80)}"
                } ?: error("อ่านผู้ติดต่อไม่ได้")
            }
            check(text.length + content.length + 1 <= 2000) { "ข้อความยาวเกินไป" }
            text = listOf(text, content).filter { it.isNotBlank() }.joinToString("\n")
        }
    }
    val currentStop by rememberUpdatedState<(Boolean) -> Unit>(::stopRecording)
    DisposableEffect(lifecycle, key) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) currentStop(true) }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); currentStop(false) }
    }
    LaunchedEffect(recordingReadyPath) {
        val file = recordingReadyPath.takeIf { it.isNotBlank() }?.let(::File) ?: return@LaunchedEffect
        try {
            val voice = attachments.import(captureUri(file), voiceFilename, "audio/mp4")
            assign(voice)
            if (sendVoice) {
                send("", voice)
                path = ""
            }
        }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { error = "เตรียมหรือส่งข้อความเสียงไม่สำเร็จ กรุณาลองอีกครั้ง" }
        finally { file.delete(); sendVoice = false; recordingReadyPath = "" }
    }
    LaunchedEffect(recorder) {
        val active = recorder ?: return@LaunchedEffect
        while (isActive) {
            delay(100)
            if (recorder !== active) break
            val amplitude = runCatching { active.maxAmplitude }.getOrDefault(0)
            levels.add((kotlin.math.sqrt(amplitude.coerceAtLeast(0) / 32767f) * 15).toInt().coerceIn(0, 15))
            seconds = ((SystemClock.elapsedRealtime() - started) / 1000).toInt()
            if (seconds >= 120) { stopRecording(true); break }
        }
    }
    val available = enabled && !busy && recorder == null && recordingReadyPath.isBlank()
    viewingVideo?.let { LocalVideoViewer(it) { viewingVideo = null } }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        decodeLocation(locationDraft)?.let { point ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(PhosphorIcons.MapPin, null, Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("พิกัดพร้อมส่ง • ±${point.accuracy.toInt()} ม.", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { locationDraft = "" }) { Text("เอาพิกัดออก") }
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        preparingVideo?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("video-compression-progress")) }
        if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        if (attachment != null) Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(12.dp)) {
            Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    if (mime.startsWith("image/")) Text("รูปภาพพร้อมส่ง")
                    else if (mime.startsWith("audio/")) ChatVoice(name) { File(path) }
                    else if (mime.startsWith("video/")) ChatVideoPreview(path, "draft-video", enabled = available,
                        modifier = Modifier.widthIn(max = 160.dp), loadFile = { File(path) }, onOpen = { viewingVideo = File(path) })
                    else {
                        Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${attachmentSize(size)} · พร้อมส่ง", style = MaterialTheme.typography.labelSmall)
                    }
                }
                IconButton(onClick = { attachments.discard(attachment); path = "" }, enabled = available) { Icon(PhosphorIcons.X, "เอาไฟล์ออก") }
            }
        }
        val hasDraft = text.isNotBlank() || attachment != null || locationDraft.isNotBlank()
        if (recorder != null) {
            Surface(color = BrandPink, contentColor = OnPink, shape = RoundedCornerShape(28.dp)) {
                Row(Modifier.fillMaxWidth().padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { stopRecording(true) }) { Text("■", modifier = Modifier.semantics { contentDescription = "หยุดบันทึก" }) }
                    VoiceWave(levels, Modifier.weight(1f))
                    Text(voiceTime(seconds))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { stopRecording(false) }) { Icon(PhosphorIcons.Trash, "ลบเสียง") }
                Text("กำลังบันทึกเสียง", style = MaterialTheme.typography.labelMedium)
                FilledIconButton(onClick = { sendVoice = true; stopRecording(true) }, enabled = enabled && canAttach,
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = BrandPink, contentColor = OnPink)) {
                    Icon(PhosphorIcons.PaperPlaneTilt, "ส่งข้อความเสียง")
                }
            }
        } else Surface(color = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurfaceVariant, shape = RoundedCornerShape(28.dp)) {
          Row(Modifier.fillMaxWidth().padding(horizontal = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                FilledIconButton(colors = IconButtonDefaults.filledIconButtonColors(containerColor = BrandPink, contentColor = OnPink), onClick = { cameraMenu = true }, enabled = available && canAttach,
                    modifier = Modifier.testTag("composer-camera")) { Icon(PhosphorIcons.Camera, "เปิดกล้อง") }
                DropdownMenu(cameraMenu, { cameraMenu = false }) {
                    DropdownMenuItem(text = { Text("ถ่ายรูป") }, onClick = { capture(false) })
                    DropdownMenuItem(text = { Text("ถ่ายวิดีโอ") }, onClick = { capture(true) })
                }
            }
            BasicTextField(text, { text = it.take(if (locationDraft.isBlank()) 2000 else 1200) },
                Modifier.weight(1f).testTag(inputTag), enabled = available, maxLines = 4,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary), decorationBox = { inner ->
                    Box { if (text.isEmpty()) Text("ส่งข้อความ…", maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant); inner() }
                })
            if (hasDraft) FilledIconButton(onClick = { action {
                send(decodeLocation(locationDraft)?.copy(caption = text)?.encode() ?: text, attachment)
                text = ""; path = ""; locationDraft = ""
            } }, enabled = available, modifier = Modifier.testTag(sendTag),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = BrandPink, contentColor = OnPink)) {
                Icon(PhosphorIcons.PaperPlaneTilt, "ส่งข้อความ")
            } else {
            IconButton(onClick = {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startRecording()
                else microphone.launch(Manifest.permission.RECORD_AUDIO)
            }, enabled = available && canAttach, modifier = Modifier.testTag("composer-microphone")) { Icon(PhosphorIcons.Microphone, "บันทึกเสียง") }
            IconButton(onClick = { picker.launch(arrayOf("image/*", "video/*")) }, enabled = available && canAttach,
                modifier = Modifier.testTag("composer-gallery")) { Icon(PhosphorIcons.Image, "คลังภาพและวิดีโอ") }
            IconButton(onClick = { stickers = true }, enabled = available, modifier = Modifier.testTag("composer-stickers")) { Icon(PhosphorIcons.Smiley, "สติกเกอร์") }
            }
            Box {
                IconButton(onClick = { menu = true }, enabled = available, modifier = Modifier.testTag("composer-more")) { Icon(PhosphorIcons.PlusCircle, "เพิ่มเติม") }
                DropdownMenu(menu, { menu = false }) {
                    if (hasDraft) {
                        DropdownMenuItem(text = { Text("คลังภาพและวิดีโอ") }, enabled = canAttach, onClick = { menu = false; picker.launch(arrayOf("image/*", "video/*")) })
                        DropdownMenuItem(text = { Text("สติกเกอร์") }, onClick = { menu = false; stickers = true })
                    }
                    DropdownMenuItem(text = { Text("แนบเอกสาร") }, enabled = canAttach, onClick = { menu = false; picker.launch(CHAT_MIME_TYPES.filter { !it.startsWith("image/") && !it.startsWith("video/") && !it.startsWith("audio/") }.toTypedArray()) })
                    DropdownMenuItem(text = { Text("ส่งตำแหน่งที่ตั้ง") }, onClick = {
                        menu = false
                        if (listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION).any {
                            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
                        }) location()
                        else locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                    })
                    DropdownMenuItem(text = { Text("แชร์ผู้ติดต่อ") }, onClick = {
                        menu = false
                        try { contact.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)) }
                        catch (_: Exception) { error = "ไม่พบแอปรายชื่อผู้ติดต่อ คุณสามารถพิมพ์ชื่อและเบอร์ในข้อความได้" }
                    })
                    if (locationTarget != null) DropdownMenuItem(text = { Text("แชร์ตำแหน่งสด") }, onClick = { menu = false; liveDialog = true })
                }
            }
        }
        }
        if (!canAttach) Text("ห้องนี้ยังไม่พร้อมรับไฟล์แนบ กรุณาตรวจบริการเก็บไฟล์", style = MaterialTheme.typography.labelSmall)
    }
    if (liveDialog && locationTarget != null) AlertDialog(onDismissRequest = { liveDialog = false },
        title = { Text("แชร์ตำแหน่งสด") }, text = { LiveShareControl(locationTarget.kind, locationTarget.id) },
        confirmButton = { TextButton(onClick = { liveDialog = false }) { Text("ปิด") } })
    if (stickers) AlertDialog(onDismissRequest = { stickers = false }, title = { Text("เลือกสติกเกอร์") },
        text = { FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CHAT_STICKERS.forEach { value -> SuggestionChip(onClick = {
                val draft = stickerText(value)
                if (text.isBlank()) text = draft else if (text.length + draft.length + 1 <= 2000) text += "\n$draft"
                else error = "ข้อความยาวเกินไป"
                stickers = false
            }, label = { Text(value) }) }
        } }, confirmButton = { TextButton(onClick = { stickers = false }) { Text("ปิด") } })
}
