package com.sosapppro.chat

import android.content.Context
import android.net.Uri

import androidx.room.withTransaction
import androidx.work.*

import com.google.firebase.firestore.*
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.StorageException
import com.sosapppro.SOSApplication
import com.sosapppro.cloud.CloudBackend
import com.sosapppro.cloud.classifySyncError
import com.sosapppro.data.SosDatabase
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

class ChatService(private val context: Context, private val database: SosDatabase,
    private val cloud: CloudBackend, private val scope: CoroutineScope, private val enqueueWork: Boolean = true,
    private val fileNamespace: String = "legacy", private val ownerUid: (() -> String?)? = null,
    private val onMessageReceived: (ChatMessageEntity) -> Unit = {}) {
    val dao = database.chatDao()
    val status = MutableStateFlow("")
    private val watchers = mutableSetOf<String>()
    fun retain(owner: String) { watchers.add(owner); start() }
    // Keep receiving while the app process is alive, including when its screens are closed.
    fun release(owner: String) { watchers.remove(owner); if (watchers.isEmpty()) openRoom = null }
    val canAttach get() = cloud.storage != null
    val attachments = ChatAttachments(context, fileNamespace)
    private val listeners = mutableMapOf<String, ListenerRegistration>()
    private val cursors = mutableMapOf<String, DocumentSnapshot>()
    private var roomsListener: ListenerRegistration? = null
    @Volatile private var sessionUid: String? = null
    @Volatile private var listenerGeneration = 0
    @Volatile var openRoom: String? = null
    private val db get() = requireNotNull(cloud.firestore) { "รุ่นนี้ยังไม่ได้เชื่อม Cloud" }
    fun uid(): String = requireNotNull(cloud.auth?.currentUser?.uid) { "กรุณาผูกบัญชีที่หน้าโปรไฟล์ก่อนใช้แชต" }
    private suspend fun checkedUid(): String {
        check(scope.isActive) { "บัญชีนี้ไม่ได้ใช้งานแล้ว กรุณาเปิดแชตจากบัญชีปัจจุบัน" }
        val uid = uid()
        check(database.dao().user()?.cloudUid == uid) { "กรุณาใช้บัญชีเดิมของอุปกรณ์นี้" }
        return uid
    }
    suspend fun createRoom(title: String): String = invitationAction { createRoomLocked(title) }
    private suspend fun createRoomLocked(title: String): String {
        val uid = checkedUid()
        require(title.trim().length in 1..60) { "ระบุชื่อห้อง 1–60 ตัวอักษร" }
        val id = UUID.randomUUID().toString()
        db.collection("conversations").document(id).set(mapOf("ownerUid" to uid, "memberUids" to listOf(uid),
            "title" to title.trim(), "createdAt" to FieldValue.serverTimestamp())).await()
        cacheRoom(uid, db.collection("conversations").document(id).get(Source.SERVER).await())
        return id
    }
    suspend fun joinRoom(code: String): String = invitationAction { joinRoomLocked(code) }
    private suspend fun <T> invitationAction(block: suspend () -> T): T {
        try { return withTimeout(20_000) { cloud.accountGate.withLock { block() } } }
        catch (_: TimeoutCancellationException) { throw IllegalStateException("เชื่อมต่อไม่สำเร็จ การสร้างหรือเข้าร่วมด้วยรหัสต้องใช้อินเทอร์เน็ต กรุณาลองอีกครั้ง") }
        catch (e: FirebaseFirestoreException) {
            throw IllegalStateException(when (e.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED -> "เข้าร่วมห้องไม่ได้ รหัสอาจถูกใช้โดยบัญชีอื่นแล้ว หรือสิทธิ์ห้องบนเซิร์ฟเวอร์ยังไม่พร้อม"
                FirebaseFirestoreException.Code.UNAUTHENTICATED -> "กรุณาเข้าสู่ระบบอีกครั้งก่อนใช้รหัสเชิญ"
                FirebaseFirestoreException.Code.UNAVAILABLE -> "ยังเชื่อมต่ออินเทอร์เน็ตไม่ได้ กรุณาลองเข้าร่วมอีกครั้งเมื่อออนไลน์"
                else -> "ติดต่อห้องไม่สำเร็จ (${e.code}) กรุณาลองอีกครั้ง"
            }, e)
        }
    }
    private suspend fun cacheRoom(uid: String, doc: DocumentSnapshot) {
        check(doc.exists()) { "ไม่พบห้องนี้ กรุณาตรวจรหัสกับผู้เชิญ" }
        dao.saveRoom(ChatRoomEntity(uid, doc.id, doc.getString("title").orEmpty(), doc.getString("ownerUid").orEmpty(),
            (doc.get("memberUids") as? List<*>)?.size ?: 0, doc.getTimestamp("createdAt")?.toDate()?.time ?: 0))
    }
    private suspend fun joinRoomLocked(code: String): String {
        val uid = checkedUid()
        val id = parseChatInvite(code)
        val ref = db.collection("conversations").document(id)
        db.runTransaction { tx ->
            val room = tx.get(ref)
            check(room.exists()) { "ไม่พบห้องนี้" }
            val members = (room.get("memberUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
            if (uid !in members) {
                check(members.size == 1) { "ห้องนี้มีผู้สนทนาครบแล้ว" }
                tx.update(ref, "memberUids", members + uid)
            }
        }.await()
        cacheRoom(uid, ref.get(Source.SERVER).await())
        return id
    }
    fun start() {
        val current = cloud.auth?.currentUser?.uid ?: run { stop(); return }
        if (!scope.isActive || (ownerUid != null && ownerUid.invoke() != current)) { stop(); return }
        if (sessionUid == current && roomsListener != null) return
        stop(); sessionUid = current
        roomsListener = db.collection("conversations").whereArrayContains("memberUids", current)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (sessionUid != current) return@addSnapshotListener
                if (error != null) { status.value = "รับห้องไม่ได้ ตรวจการเชื่อมต่อหรือสิทธิ์ แล้วกดรีเฟรช"; return@addSnapshotListener }
                status.value = if (snapshot?.metadata?.isFromCache == true) "กำลังเชื่อมต่อ • แสดงประวัติในเครื่อง" else ""
                snapshot?.documents?.forEach { doc ->
                    val room = ChatRoomEntity(current, doc.id, doc.getString("title").orEmpty(), doc.getString("ownerUid").orEmpty(),
                        (doc.get("memberUids") as? List<*>)?.size ?: 0, doc.getTimestamp("createdAt")?.toDate()?.time ?: 0)
                    scope.launch { dao.saveRoom(room) }
                    // A locally pending room does not exist for server-side membership rules yet.
                    if (snapshot.metadata.isFromCache == false && !doc.metadata.hasPendingWrites() && !listeners.containsKey(doc.id))
                        listenMessages(current, doc.id)
                }
            }
        schedule()
    }
    fun stop() {
        listenerGeneration++
        roomsListener?.remove(); roomsListener = null
        listeners.values.forEach { it.remove() }; listeners.clear(); cursors.clear(); sessionUid = null; openRoom = null
    }
    private fun messages(room: String) = db.collection("conversations").document(room).collection("messages")
    private fun listenMessages(uid: String, room: String) {
        val generation = listenerGeneration
        listeners[room] = messages(room).orderBy("serverAt", Query.Direction.DESCENDING)
            .orderBy(FieldPath.documentId(), Query.Direction.DESCENDING).limit(100).addSnapshotListener { snapshot, error ->
                if (sessionUid != uid) return@addSnapshotListener
                if (error != null) { status.value = "รับข้อความไม่ได้ กดรีเฟรชเพื่อลองใหม่"; return@addSnapshotListener }
                if (snapshot != null && !snapshot.metadata.isFromCache) {
                    if (!cursors.containsKey(room)) snapshot.documents.lastOrNull()?.let { cursors[room] = it }
                    scope.launch {
                        cloud.accountGate.withLock {
                            if (sessionUid == uid && generation == listenerGeneration && cloud.auth?.currentUser?.uid == uid)
                                snapshot.documents.asReversed().forEach { receive(uid, room, it) }
                        }
                    }
                }
            }
    }
    suspend fun loadOlder(room: String): Boolean = cloud.accountGate.withLock { loadOlderLocked(room) }
    private suspend fun loadOlderLocked(room: String): Boolean {
        val uid = checkedUid()
        val cursor = cursors[room] ?: return false
        val page = messages(room).orderBy("serverAt", Query.Direction.DESCENDING)
            .orderBy(FieldPath.documentId(), Query.Direction.DESCENDING).startAfter(cursor).limit(100).get(Source.SERVER).await()
        page.documents.forEach { receive(uid, room, it, notify = false) }
        page.documents.lastOrNull()?.let { cursors[room] = it }
        return page.size() == 100
    }
    private suspend fun receive(uid: String, room: String, doc: DocumentSnapshot, notify: Boolean = true) {
        val serverAt = doc.getTimestamp("serverAt")?.toDate()?.time ?: return
        var received: ChatMessageEntity? = null
        database.withTransaction {
            val old = dao.message(uid, doc.id)
            if (old != null) { dao.acknowledge(uid, doc.id, serverAt); return@withTransaction }
            val sender = doc.getString("senderUid") ?: return@withTransaction
            val message = ChatMessageEntity(uid, doc.id, room, sender, doc.getString("senderName").orEmpty(),
                doc.getString("text").orEmpty(), doc.getLong("createdAt") ?: serverAt, serverAt,
                doc.getString("fileName").orEmpty(), doc.getString("mime").orEmpty(), doc.getLong("bytes") ?: 0,
                storagePath = doc.getString("storagePath").orEmpty(), state = "SYNCED", seen = sender == uid || openRoom == room)
            if (dao.insert(message) != -1L && sender != uid) received = message
        }
        if (notify) received?.let(onMessageReceived)
    }
    suspend fun send(room: String, text: String, file: ChatAttachment?): String = cloud.accountGate.withLock { sendLocked(room, text, file) }
    private suspend fun sendLocked(room: String, text: String, file: ChatAttachment?): String {
        val uid = checkedUid()
        val trimmed = text.trim()
        require(trimmed.length <= 2000 && (trimmed.isNotBlank() || file != null)) { "พิมพ์ข้อความไม่เกิน 2,000 ตัวอักษร หรือแนบไฟล์" }
        require(dao.room(uid, room) != null) { "ยังไม่ได้เข้าร่วมห้องนี้" }
        if (file != null) {
            check(canAttach) { "ยังไม่ได้เปิดบริการเก็บไฟล์ Cloud" }
            require(file.bytes in 1..MAX_ATTACHMENT_BYTES && file.mime in CHAT_MIME_TYPES && File(file.path).isFile)
        }
        val name = database.dao().user()?.displayName.orEmpty().ifBlank { "ผู้ใช้" }
        val id = UUID.randomUUID().toString()
        // The durable message row is also the outbox; one insert atomically queues the send.
        database.withTransaction {
        com.sosapppro.location.decodeLocation(trimmed)?.takeIf { it.live && file == null }?.let { dao.removePendingLocation(uid, room, it.prefix() + "%") }
        dao.insert(ChatMessageEntity(uid, id, room, uid, name, trimmed, System.currentTimeMillis(),
            fileName = file?.name.orEmpty(), mime = file?.mime.orEmpty(), bytes = file?.bytes ?: 0,
            localPath = file?.path.orEmpty(), storagePath = if (file == null) "" else "chat/$room/$uid/$id"))
        }
        schedule(); return id
    }
    suspend fun importAttachment(uri: Uri): ChatAttachment {
        check(canAttach) { "ยังไม่ได้เปิดบริการเก็บไฟล์ Cloud" }
        return attachments.import(uri)
    }
    fun discardAttachment(file: ChatAttachment) = attachments.discard(file)
    suspend fun download(message: ChatMessageEntity): File = cloud.accountGate.withLock { downloadLocked(message) }
    private suspend fun downloadLocked(message: ChatMessageEntity): File = withContext(Dispatchers.IO) {
        val uid = checkedUid(); require(message.accountUid == uid)
        if (message.localPath.isNotEmpty() && File(message.localPath).isFile) return@withContext File(message.localPath)
        require(message.storagePath == "chat/${message.roomId}/${message.senderUid}/${message.id}")
        require(message.bytes in 1..MAX_ATTACHMENT_BYTES && message.mime in CHAT_MIME_TYPES)
        val storage = requireNotNull(cloud.storage) { "ยังไม่ได้เปิดบริการเก็บไฟล์ Cloud" }
        val ref = storage.reference.child(message.storagePath)
        val metadata = ref.metadata.await()
        require(metadata.sizeBytes == message.bytes && metadata.contentType == message.mime) { "ข้อมูลไฟล์ไม่ตรงกับข้อความ" }
        val folder = File(context.cacheDir, "chat_files/$fileNamespace").apply { mkdirs() }
        val file = File(folder, message.id)
        // Bounded byte download guards against an oversized remote object.
        file.writeBytes(ref.getBytes(MAX_ATTACHMENT_BYTES).await())
        dao.cacheFile(uid, message.id, file.absolutePath); file
    }
    suspend fun flush(): Boolean = cloud.accountGate.withLock { flushLocked() }
    private suspend fun flushLocked(): Boolean {
        val uid = checkedUid()
        val pending = dao.pending(uid)
        for (message in pending) {
            try {
                withTimeout(90_000) {
                    if (message.storagePath.isNotBlank()) {
                        val storage = requireNotNull(cloud.storage) { "ยังไม่ได้เปิดบริการเก็บไฟล์ Cloud" }
                        val local = File(message.localPath)
                        require(local.isFile && local.length() == message.bytes) { "ไม่พบไฟล์ต้นฉบับ กรุณาแนบใหม่" }
                        val ref = storage.reference.child(message.storagePath)
                        val existing = try { ref.metadata.await() } catch (e: StorageException) {
                            if (e.errorCode == StorageException.ERROR_OBJECT_NOT_FOUND) null else throw e
                        }
                        if (existing == null) ref.putFile(Uri.fromFile(local), StorageMetadata.Builder().setContentType(message.mime).build()).await()
                        else require(existing.sizeBytes == message.bytes && existing.contentType == message.mime) { "ไฟล์บน Cloud ไม่ตรงกัน" }
                    }
                    val values = mapOf("senderUid" to uid, "senderName" to message.senderName, "text" to message.text,
                        "createdAt" to message.createdAt, "fileName" to message.fileName, "mime" to message.mime,
                        "bytes" to message.bytes, "storagePath" to message.storagePath)
                    val ref = messages(message.roomId).document(message.id)
                    db.runTransaction { tx ->
                        val previous = tx.get(ref)
                        if (previous.exists()) check(values.all { (key, value) -> previous.get(key) == value }) { "ข้อความบน Cloud ไม่ตรงกัน" }
                        else tx.set(ref, values + ("serverAt" to FieldValue.serverTimestamp()))
                    }.await()
                    val confirmed = ref.get(Source.SERVER).await()
                    dao.acknowledge(uid, message.id, confirmed.getTimestamp("serverAt")!!.toDate().time)
                }
            } catch (e: Exception) {
                if (e is CancellationException && e !is TimeoutCancellationException) throw e
                val retry = classifySyncError(e).retry || (e is StorageException && e.errorCode == StorageException.ERROR_RETRY_LIMIT_EXCEEDED)
                dao.failure(uid, message.id, if (retry) "PENDING" else "FAILED",
                    if (retry) "รอเชื่อมต่อ แล้วจะลองส่งอีกครั้ง" else "ส่งไม่สำเร็จ ตรวจบัญชี สิทธิ์ และบริการเก็บไฟล์")
                if (retry) return false
            }
        }
        return dao.pending(uid).isEmpty()
    }
    fun schedule() {
        if (!enqueueWork) return
        WorkManager.getInstance(context).enqueueUniqueWork("chat-outbox", ExistingWorkPolicy.APPEND_OR_REPLACE,
            OneTimeWorkRequestBuilder<ChatSyncWorker>().setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build())
    }
}

class ChatSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val graph = (applicationContext as SOSApplication).graph
        if (graph.cloud.auth?.currentUser == null) return Result.success()
        val chat = graph.initialize().chat
        return try { if (chat.flush()) Result.success() else Result.retry() }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { Result.retry() }
    }
}
