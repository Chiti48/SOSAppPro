package com.sosapppro

import android.app.Application
import android.content.Context
import android.content.Intent
import com.sosapppro.cloud.*
import com.sosapppro.data.*
import com.sosapppro.relay.NearbyRelay
import com.sosapppro.relay.RelayService
import com.sosapppro.relay.SosNotifications
import com.sosapppro.chat.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

class SOSApplication : Application() {
    val graph: AppGraph by lazy { AppGraph(this) }
    override fun onCreate() { super.onCreate(); com.sosapppro.push.initializePush(this) }
}

class LocalSession(context: Context, val id: String, stores: AccountWorkspaces, cloud: CloudBackend) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val database = stores.database(id)
    private val identity = stores.identity(id)
    private val sosNotifications = SosNotifications(context, id)
    private val chatNotifications = ChatNotifications(context, id)
    val repository = SosRepository(database, identity, onSosReceived = { previous, current ->
        sosNotifications.received(previous, current)
        if (previous == null) com.sosapppro.push.PushRegistration.schedule(context)
    })
    private val meshIdentity = MeshIdentity.android("sos-mesh-$id")
    val presence = com.sosapppro.relay.NearbyPresence(database, identity, { meshIdentity.publicKey })
    val directChat = DirectChatService(database, identity, java.io.File(context.filesDir, "chat_uploads/$id/direct"),
        onChanged = { SyncScheduler(context).schedule() }, onMessageReceived = chatNotifications::received)
    val rescue = RescueRepository(database, directChat)
    val hopTrace = com.sosapppro.relay.HopTraceService(database, identity)
    val meshChat = MeshChatService(database, identity, meshIdentity, directChat, trace = hopTrace)
    val relay = NearbyRelay(context, repository, scope, directChat, presence = presence, mesh = meshChat, trace = hopTrace,
        telemetry = com.sosapppro.relay.NearbyTelemetry(identity, { com.sosapppro.relay.readBattery(context) }))
    @Volatile var ownerUid: String? = null
        internal set
    val chat = ChatService(context, database, cloud, scope, fileNamespace = id, ownerUid = { ownerUid },
        onMessageReceived = chatNotifications::received)
    val liveLocation = com.sosapppro.location.LiveLocationController(context, this)
    suspend fun requireSwitchAllowed() {
        check(liveLocation.target.value == null) { "กรุณาหยุดแชร์ตำแหน่งสดก่อนเปลี่ยนหรือลบบัญชี" }
        check(repository.dao.activeSos() == null) { "กรุณาปิด SOS ที่ยังเปิดอยู่ก่อนออกจากบัญชี เปลี่ยนบัญชี หรือลบบัญชี" }
    }
    suspend fun stop() {
        withContext(Dispatchers.Main.immediate) { relay.stop(); chat.stop() }
        scope.coroutineContext[Job]?.cancelAndJoin()
        sosNotifications.clear()
        chatNotifications.clear()
    }
}

class AppGraph(private val context: Context) {
    val cloud = CloudBackend(context)
    val scheduler = SyncScheduler(context)
    val preferences = AppPreferences(context)
    private val stores = AccountWorkspaces(context)
    private val current = MutableStateFlow(LocalSession(context, stores.legacyId, stores, cloud))
    val sessions = current.asStateFlow()
    val session get() = current.value
    val database get() = session.database
    val repository get() = session.repository
    val directChat get() = session.directChat
    val relay get() = session.relay
    val chat get() = session.chat
    private var initialized = false

    suspend fun initialize(): LocalSession = cloud.accountGate.withLock {
        stores.initialize()
        if (stores.deletionPending()) {
            activate(null, false)
            stores.finishDeletion()
        }
        if (!initialized) {
            activate(cloud.auth?.currentUser?.uid, adoptGuest = true)
            initialized = true
        }
        session
    }
    private suspend fun activate(uid: String?, adoptGuest: Boolean) {
        val id = stores.select(uid, adoptGuest)
        val next = if (session.id == id && session.scope.isActive) session else LocalSession(context, id, stores, cloud)
        try {
            next.repository.initialize()
            if (uid != null) next.repository.bindCloud(uid)
            next.ownerUid = uid
        } catch (e: Exception) { if (next !== session) next.stop(); throw e }
        if (next !== session) {
            context.stopService(Intent(context, RelayService::class.java))
            session.stop()
            current.value = next
        }
    }
    /** Chooser cancellation happens before SDK auth mutation and local workspace activation. */
    suspend fun signIn(authenticate: suspend () -> String) {
        initialize()
        cloud.transfers.exclusive { cloud.accountGate.withLock {
            session.requireSwitchAllowed()
            val previous = cloud.auth?.currentUser
            withContext(NonCancellable) {
                withContext(Dispatchers.Main) { session.chat.stop() }
                try {
                    val uid = authenticate()
                    activate(uid, adoptGuest = previous == null)
                } catch (e: Exception) {
                    if (previous == null) cloud.signOut() else cloud.auth?.updateCurrentUser(previous)?.await()
                    throw e
                } finally { withContext(Dispatchers.Main) { session.chat.start() } }
            } }
        }
        scheduler.schedule()
        com.sosapppro.push.PushRegistration.schedule(context)
    }
    suspend fun signOut() {
        initialize()
        cloud.transfers.exclusive { cloud.accountGate.withLock {
            session.requireSwitchAllowed()
            withContext(NonCancellable) {
                // Disk failure must leave the current credentials intact.
                val guest = stores.select(null, false)
                SosRepository(stores.database(guest), stores.identity(guest)).initialize()
                cloud.clearCredentialState()
                cloud.signOut()
                activate(null, false)
            } }
        }
    }
    suspend fun deleteAccount(expectedUid: String, credential: com.google.firebase.auth.AuthCredential) {
        initialize()
        cloud.transfers.exclusive { cloud.accountGate.withLock {
            check(session.ownerUid == expectedUid) { "บัญชีเปลี่ยนแล้ว กรุณายืนยันการลบอีกครั้ง" }
            session.requireSwitchAllowed()
            withContext(NonCancellable) {
                // Prepare the guest before the irreversible remote operation; never erase on auth failure.
                val guest = stores.select(null, false)
                SosRepository(stores.database(guest), stores.identity(guest)).initialize()
                cloud.deleteAccount(expectedUid, credential)
                stores.markDeleted(expectedUid)
                activate(null, false)
                stores.finishDeletion()
                // Credential-provider cleanup must not turn a completed deletion into a failed operation.
                try { cloud.clearCredentialState() } catch (_: Exception) { }
            }
        } }
    }
}
