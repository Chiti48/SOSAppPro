package com.sosapppro

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteFullException
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.net.Uri
import android.provider.Settings
import com.sosapppro.ui.DeviceStatus
import com.sosapppro.ui.SettingsActions
import com.sosapppro.ui.SystemSetting
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.sosapppro.ui.NoticeController
import com.sosapppro.data.*
import com.sosapppro.relay.RelayService
import com.sosapppro.relay.requiredNearbyPermissions
import com.sosapppro.relay.SosNotifications
import com.sosapppro.ui.SosTheme
import com.sosapppro.ui.SosAppScreen
import com.sosapppro.ui.SosActions
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flowOf
import com.sosapppro.chat.ChatScreen
import com.sosapppro.chat.ChatNotifications

class MainActivity : ComponentActivity() {
    private val graph get() = (application as SOSApplication).graph
    private val snackbar = SnackbarHostState()
    private val notices by lazy { NoticeController(snackbar, lifecycleScope, android.os.SystemClock::elapsedRealtime) }
    private var noticeSessionId: String? = null
    private var ready by mutableStateOf(false)
    private var startupError by mutableStateOf<String?>(null)
    private var initializationJob: Job? = null
    private var fix by mutableStateOf<Fix?>(null)
    private var busy by mutableStateOf(false)
    private var locating by mutableStateOf(false)
    private var signedIn by mutableStateOf(false)
    private var accountScreen = false
    private var locationJob: Job? = null
    private var pendingSosLocation: Pair<LocalSession, String>? = null
    private var deviceStatus by mutableStateOf(DeviceStatus())
    private var sosOpenSignal by mutableIntStateOf(0)
    private var notifiedSosId by mutableStateOf<String?>(null)
    private var notifiedSessionId by mutableStateOf<String?>(null)
    private var chatNotificationSignal by mutableIntStateOf(0)
    private var chatNotificationSession by mutableStateOf<String?>(null)
    private var chatNotificationKind by mutableStateOf<String?>(null)
    private var chatNotificationConversation by mutableStateOf<String?>(null)
    private fun readChatIntent(intent: Intent?) {
        if (intent?.action != ChatNotifications.ACTION_OPEN_CHAT) return
        val kind = intent.getStringExtra(ChatNotifications.EXTRA_KIND)
        val conversation = intent.getStringExtra(ChatNotifications.EXTRA_CONVERSATION)
        if (kind !in listOf("cloud", "nearby") || conversation.isNullOrBlank()) return
        chatNotificationSession = intent.getStringExtra(ChatNotifications.EXTRA_SESSION)
        chatNotificationKind = kind
        chatNotificationConversation = conversation
        chatNotificationSignal++
    }
    private fun readSosIntent(intent: Intent?) {
        if (intent?.action != SosNotifications.ACTION_OPEN_SOS) return
        notifiedSosId = intent.getStringExtra(SosNotifications.EXTRA_SOS)
        notifiedSessionId = intent.getStringExtra(SosNotifications.EXTRA_SESSION)
        sosOpenSignal++
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readSosIntent(intent)
        readChatIntent(intent)
    }
    override fun onResume() { super.onResume(); refreshDeviceStatus() }
    private fun refreshDeviceStatus() { deviceStatus = DeviceStatus.read(this) }
    private fun openSystemSetting(setting: SystemSetting) {
        val intent = when (setting) {
            SystemSetting.BLUETOOTH -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            SystemSetting.WIFI -> Intent(Settings.ACTION_WIFI_SETTINGS)
            SystemSetting.LOCATION -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            SystemSetting.NOTIFICATIONS -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            SystemSetting.BATTERY -> Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            SystemSetting.PERMISSIONS -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
        }
        try { startActivity(intent) } catch (_: android.content.ActivityNotFoundException) {
            try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
            catch (_: android.content.ActivityNotFoundException) { notice("เปิดการตั้งค่าไม่ได้ กรุณาเปิดจากการตั้งค่าของเครื่อง") }
        }
    }
    private val nearbyPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        if (requiredNearbyPermissions().all { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }) startRelay()
        else {
            graph.relay.cancelPendingDiscovery()
            notice("ยังไม่ได้รับสิทธิ์เครือข่าย ข้อมูลยังบันทึกในเครื่องได้")
        }
        refreshDeviceStatus()
        if (results[Manifest.permission.POST_NOTIFICATIONS] == false)
            notice("ปิดการแจ้งเตือนอยู่ รับ SOS ในแอปได้ แต่จะไม่มีการเตือนนอกแอป เปิดได้ในการตั้งค่า")
        if (pendingSosLocation != null) {
            // On Android 13+ the radio can start while the user decides whether to share a fix.
            if (hasLocationPermission() || Build.VERSION.SDK_INT >= 33) readLocation()
            else { pendingSosLocation = null; notice("SOS บันทึกแล้ว แต่ยังไม่มีสิทธิ์อ่านพิกัด") }
        }
    }
    private fun hasLocationPermission() = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        .any { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }
    private val locationPermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ ->
        if (hasLocationPermission()) readLocation() else {
            pendingSosLocation = null
            notice("ยังส่ง SOS ได้โดยไม่แนบตำแหน่ง")
        }
    }
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        refreshDeviceStatus()
        if (!granted) notice("รับ SOS และแชตในแอปได้ เปิดการแจ้งเตือนเพิ่มเติมได้ในการตั้งค่า")
    }
    override fun onStart() { super.onStart(); if (ready) graph.chat.retain("main") }
    override fun onStop() { notices.dismiss(); graph.chat.release("main"); super.onStop() }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        readSosIntent(intent)
        readChatIntent(intent)
        initialize()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                graph.sessions.collectLatest { session ->
                    if (noticeSessionId != session.id) {
                        notices.reset()
                        noticeSessionId = session.id
                    }
                    session.relay.notices.collect { notices.show(it.message, background = !it.requiresAction) }
                }
            }
        }
        setContent {
            val themeMode by graph.preferences.themeMode.collectAsState()
            SosTheme(mode = themeMode, onThemeChange = { mode ->
                lifecycleScope.launch {
                    try { withContext(Dispatchers.IO) { graph.preferences.setThemeMode(mode) } }
                    catch (_: Exception) { notice("บันทึกธีมไม่ได้ กรุณาลองอีกครั้ง") }
                }
            }) {
                var startupFinished by rememberSaveable { mutableStateOf(false) }
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Crossfade(targetState = ready && startupFinished, animationSpec = tween(220), label = "app-startup") { showApp ->
                        if (!showApp) {
                            com.sosapppro.ui.AppStartupScreen(ready, startupError,
                                onRetry = { initialize() }, onFinished = { startupFinished = true })
                        } else {
                            val session by graph.sessions.collectAsState()
                            key(session.id) { App(session) }
                        }
                    }
                }
            }
        }
    }
    private fun initialize() {
        if (initializationJob?.isActive == true) return
        startupError = null
        initializationJob = lifecycleScope.launch {
        try {
            withContext(Dispatchers.IO) { graph.initialize() }
            signedIn = graph.cloud.auth?.currentUser != null
            ready = true; startupError = null; graph.scheduler.schedule(); graph.chat.retain("main")
            com.sosapppro.push.PushRegistration.schedule(this@MainActivity)
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this@MainActivity,
                    Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                val preferences = getSharedPreferences("notification-permission", MODE_PRIVATE)
                if (!preferences.getBoolean("requested", false)) {
                    preferences.edit().putBoolean("requested", true).apply()
                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { ready = false; startupError = "เปิดข้อมูลในเครื่องไม่ได้ กรุณาตรวจสอบพื้นที่เก็บข้อมูล แล้วลองอีกครั้ง" }
    } }
    private fun notice(message: String) {
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) notices.show(message)
    }
    private fun action(success: String, block: suspend () -> Unit) {
        if (busy) return
        busy = true
        lifecycleScope.launch {
            try { withContext(Dispatchers.IO) { block() }; graph.scheduler.schedule(); notice(success) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                notice(when (e) {
                    is SQLiteFullException -> "ยังไม่สามารถบันทึกได้"
                    is IllegalArgumentException, is IllegalStateException -> e.message ?: "ข้อมูลไม่ถูกต้อง"
                    else -> "ทำรายการไม่สำเร็จ ตรวจสอบข้อมูล การเชื่อมต่อ หรือพื้นที่เก็บข้อมูล แล้วลองใหม่"
                })
            } finally { busy = false }
        }
    }
    private fun startRelay() {
        try { ContextCompat.startForegroundService(this, Intent(this, RelayService::class.java)) }
        catch (_: Exception) {
            graph.relay.cancelPendingDiscovery()
            notice("เปิดเครือข่ายไม่ได้ ตรวจสอบสิทธิ์ Bluetooth และ Wi-Fi")
        }
    }
    private fun requestRelay() {
        val permissions = requiredNearbyPermissions().toMutableList()
        if (pendingSosLocation != null && Build.VERSION.SDK_INT < 29) permissions += Manifest.permission.ACCESS_FINE_LOCATION
        if (Build.VERSION.SDK_INT >= 33) permissions += Manifest.permission.POST_NOTIFICATIONS
        nearbyPermissions.launch(permissions.toTypedArray())
    }
    private fun readLocation() {
        if (locating) return
        if (!hasLocationPermission()) {
            locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)); return
        }
        locating = true
        val sosTarget = pendingSosLocation
        pendingSosLocation = null
        locationJob = lifecycleScope.launch {
            try {
                val manager = getSystemService(LocationManager::class.java)
                if (!androidx.core.location.LocationManagerCompat.isLocationEnabled(manager)) {
                    notice("ตำแหน่งของเครื่องปิดอยู่ กรุณาเปิดตำแหน่งแล้วลองอีกครั้ง")
                    return@launch
                }
                val requestedAt = if (sosTarget != null) System.currentTimeMillis() else 0L
                val captured = withTimeoutOrNull(45_000) { manager.freshLocation(notBefore = requestedAt) }
                if (captured != null) {
                    fix = captured
                    // The SOS form shows the fix without interrupting automatic location refreshes.
                } else {
                    notice("ยังหาตำแหน่งไม่พบ ส่ง SOS ก่อนได้ หรือลองอีกครั้งในที่โล่ง")
                }
                if (sosTarget != null && graph.session === sosTarget.first) captured?.let { latest ->
                    val updated = withContext(Dispatchers.IO) { sosTarget.first.repository.updateSosLocation(sosTarget.second, latest) }
                    if (updated) {
                        sosTarget.first.relay.requestSosFlush()
                        graph.scheduler.schedule()
                        notice("อัปเดตพิกัด SOS แล้ว")
                    }
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { notice("อ่านตำแหน่งไม่ได้ ยังส่ง SOS โดยไม่แนบตำแหน่งได้") }
            finally { locating = false }
        }
    }

    @Composable private fun App(session: LocalSession) {
        var directPeer by rememberSaveable { mutableStateOf<String?>(null) }
        var chatConversationOpen by remember { mutableStateOf(false) }
        var chatOpenSignal by rememberSaveable { mutableIntStateOf(0) }
        var requestedCloudRoom by rememberSaveable { mutableStateOf<String?>(null) }
        var consumedChatNotification by rememberSaveable { mutableIntStateOf(0) }
        LaunchedEffect(chatNotificationSignal, session.id) {
            if (chatNotificationSession == session.id && chatNotificationSignal != consumedChatNotification) {
                consumedChatNotification = chatNotificationSignal
                directPeer = chatNotificationConversation.takeIf { chatNotificationKind == "nearby" }
                requestedCloudRoom = chatNotificationConversation.takeIf { chatNotificationKind == "cloud" }
                chatOpenSignal++
            }
        }
        val defaultActiveOnly by graph.preferences.receivedActiveOnly.collectAsState()
        val chatNodes by session.relay.chatNodes.collectAsState()
        val deviceReports by session.relay.deviceReports.collectAsState()
        val hopTraces by remember(session) { session.hopTrace.dao.watch() }.collectAsState(emptyList())
        val directUnread by session.directChat.dao.unread().collectAsState(0)
        val pendingBackups by session.directChat.dao.backupCount().collectAsState(0)
        val syncWork by remember {
            androidx.work.WorkManager.getInstance(this@MainActivity)
                .getWorkInfosForUniqueWorkFlow("cloud-outbox")
        }.collectAsState(initial = emptyList())
        val user by session.repository.user.collectAsState(initial = null)
        val messages by session.repository.messages.collectAsState(initial = emptyList())
        val outbox by session.repository.outbox.collectAsState(initial = emptyList())
        val peers by session.relay.peers.collectAsState()
        val running by session.relay.running.collectAsState()
        val relayStatus by session.relay.status.collectAsState()
        val connectionSearch by session.relay.connectionSearch.collectAsState()
        val nearbyNodes by session.presence.nodes.collectAsState(emptyList())
        val rescuerExpiries by session.presence.rescuerExpiries.collectAsState(emptyList())
        val rescueCases by session.rescue.cases.collectAsState(emptyList())
        val chatUid = if (signedIn) graph.cloud.auth?.currentUser?.uid else null
        val chatMessages by remember(chatUid) { chatUid?.let(session.database.chatDao()::messages) ?: flowOf(emptyList()) }.collectAsState(emptyList())
        SosAppScreen(user, messages, outbox, peers, running, signedIn, busy, fix, locating, snackbar,
            SosActions(
                relay = { if (it) requestRelay() else stopService(Intent(this@MainActivity, RelayService::class.java)) },
                location = { readLocation() },
                saveSos = { text -> action("บันทึก SOS ในเครื่องแล้ว กำลังหาตำแหน่งและส่งไปยังเครื่องใกล้เคียง") {
                    val id = session.repository.saveSos(text, fix?.takeIf { System.currentTimeMillis() - it.capturedAt in 0..30_000 })
                    session.relay.requestSosFlush()
                    withContext(Dispatchers.Main) {
                        locationJob?.cancelAndJoin(); locating = false
                        pendingSosLocation = session to id
                        requestRelay()
                    }
                } },
                cancelSos = { id -> action("บันทึกการปิด SOS แล้ว") {
                    session.repository.cancelSos(id)
                    session.relay.requestSosFlush()
                    withContext(Dispatchers.Main) {
                        if (graph.session === session) {
                            locationJob?.cancelAndJoin(); locating = false
                            pendingSosLocation = null
                        }
                    }
                    if (session.liveLocation.target.value?.let { it.kind == "sos" && it.id == id } == true) session.liveLocation.stop()
                } },
                hideSos = { id -> action("ซ่อนประวัติแล้ว") { session.repository.deleteSos(id) } },
                saveProfile = { name, rescuer -> action("บันทึกโปรไฟล์ในเครื่องแล้ว") { session.repository.saveProfile(name, rescuer) } },
                deleteProfile = { action("ลบโปรไฟล์แล้ว") { session.repository.deleteProfile() } },
                googleSignIn = { action("ผูกบัญชี Google แล้ว") {
                    session.requireSwitchAllowed()
                    val token = withContext(Dispatchers.Main) { graph.cloud.googleToken(this@MainActivity) }
                    graph.signIn { graph.cloud.signInGoogleToken(token) }
                    withContext(Dispatchers.Main) { signedIn = true; fix = null }
                } },
                emailSignIn = { email, password, register -> action("ผูกบัญชีทดสอบแล้ว") {
                    graph.signIn { graph.cloud.emailSignIn(email, password, register) }
                    withContext(Dispatchers.Main) { signedIn = true; fix = null }
                } },
                signOut = { action("ออกจากบัญชีแล้ว • เก็บประวัติไว้ในบัญชีเดิม") {
                    withContext(Dispatchers.Main) { accountScreen = true; locationJob?.cancel() }
                    graph.signOut()
                    withContext(Dispatchers.Main) { signedIn = false; fix = null }
                } },
                deleteAccount = { password -> action("ลบบัญชีแล้ว สามารถสมัครใหม่ด้วยบัญชีเดิมได้") {
                    session.requireSwitchAllowed()
                    val uid = requireNotNull(graph.cloud.auth?.currentUser?.uid) { "กรุณาเข้าสู่ระบบก่อนลบบัญชี" }
                    val credential = if (BuildConfig.CLOUD_MODE == "CLOUD") {
                        val token = withContext(Dispatchers.Main) { graph.cloud.googleToken(this@MainActivity) }
                        com.google.firebase.auth.GoogleAuthProvider.getCredential(token, null)
                    } else graph.cloud.emailDeletionCredential(password)
                    withContext(Dispatchers.Main) { accountScreen = true; locationJob?.cancel() }
                    try { graph.deleteAccount(uid, credential) }
                    finally { withContext(Dispatchers.Main) {
                        signedIn = graph.cloud.auth?.currentUser != null
                        if (!signedIn) { fix = null; pendingSosLocation = null; locating = false }
                    } }
                } },
                retry = { action("เข้าคิวซิงก์ใหม่แล้ว • ส่งเมื่อเชื่อมต่อ Cloud ได้") { session.repository.dao.retryBlocked(); session.directChat.dao.retryBackup() } },
                openDirectChat = { sos -> lifecycleScope.launch {
                    try {
                        directPeer = withContext(Dispatchers.IO) { session.directChat.open(sos) }
                        chatOpenSignal++
                    } catch (_: Exception) { notice("เปิดแชตไม่ได้ กรุณาลองอีกครั้ง") }
                } },
                deleteReceivedSos = { id -> action("ลบเคสจากรายการของคุณแล้ว") { session.repository.hideReceivedSos(id) } },
                sendSosHelp = { sos -> action("เก็บข้อความ “กำลังไปช่วยเหลือ” ไว้แล้ว") {
                    val peer = session.directChat.sendSosHelp(sos)
                    withContext(Dispatchers.Main) {
                        directPeer = peer
                        chatOpenSignal++
                        if (!running) requestRelay()
                    }
                } },
                openRescuer = { node -> lifecycleScope.launch {
                    try { directPeer = withContext(Dispatchers.IO) { session.directChat.openRescuer(node) }; chatOpenSignal++ }
                    catch (_: Exception) { notice("เปิดแชตผู้ช่วยเหลือไม่ได้ กรุณาลองอีกครั้ง") }
                } },
                setRescuer = { value -> action(if (value) "เปิดสถานะพร้อมช่วยเหลือแล้ว" else "ปิดสถานะพร้อมช่วยเหลือแล้ว") {
                    session.repository.saveProfile(requireNotNull(session.repository.dao.user()).displayName, value)
                    session.presence.refresh()
                    if (value) withContext(Dispatchers.Main) { requestRelay() }
                } },
                setRescueStage = { id, stage ->
                    val accepting = stage == RescueStage.ACCEPTED
                    val releasing = stage == RescueStage.NEW && rescueCases.any {
                        it.messageId == id && it.stage in setOf(RescueStage.ACCEPTED, RescueStage.HELPING)
                    }
                    action(when {
                        accepting -> "รับเคสแล้ว • เข้าคิวส่งข้อความถึงผู้แจ้ง SOS"
                        releasing -> "คืนเคสแล้ว • เข้าคิวแจ้งยกเลิกถึงผู้แจ้ง SOS รอการส่งถึงผู้รับ"
                        else -> "บันทึกสถานะเคสบนเครื่องแล้ว"
                    }) {
                        session.rescue.setStage(id, stage)
                        if ((accepting || releasing) && !session.relay.running.value) withContext(Dispatchers.Main) { requestRelay() }
                    }
                },
                saveRescueNote = { id, note -> action("บันทึกภารกิจบนเครื่องแล้ว") { session.rescue.saveNote(id, note) } },
                refreshRescue = { action("ขออัปเดตเคสแล้ว • รอข้อมูลจากเครื่องใกล้ตัว") {
                    session.presence.refresh()
                    session.relay.requestSosFlush()
                } },
            ),
            unreadChats = chatMessages.count { !it.seen } + directUnread,
            chatContent = { ChatScreen(session.chat, chatUid, session.directChat, directPeer, { directPeer = it }, running,
                chatNodes.values, { requestRelay() }, onConversationOpenChanged = { chatConversationOpen = it },
                requestedRoom = requestedCloudRoom, roomOpenSignal = consumedChatNotification) },
            chatConversationOpen = chatConversationOpen,
            chatOpenSignal = chatOpenSignal,
            sosOpenSignal = if (notifiedSessionId == session.id) sosOpenSignal else 0,
            notifiedSosId = notifiedSosId,
            nearbyNodes = nearbyNodes,
            rescuerExpiries = rescuerExpiries,
            rescueCases = rescueCases,
            connectedNodeIds = peers.filter { it.connected }.mapNotNull { chatNodes[it.id] }.toSet(),
            pendingBackups = pendingBackups,
            syncing = syncWork.any { it.state == androidx.work.WorkInfo.State.RUNNING },
            relayStatus = relayStatus,
            networkLinks = chatNodes,
            deviceReports = deviceReports,
            hopTraces = hopTraces,
            connectionSearch = connectionSearch,
            scanNetwork = { if (session.relay.requestDiscovery() && !session.relay.running.value) requestRelay() },
            accountLabel = graph.cloud.auth?.currentUser?.let { it.email ?: it.displayName }.orEmpty(),
            initialTab = if (accountScreen) 3 else 0,
            initialProfilePage = if (accountScreen) com.sosapppro.ui.ProfilePage.ACCOUNT else com.sosapppro.ui.ProfilePage.OVERVIEW,
            deviceStatus = deviceStatus,
            defaultActiveOnly = defaultActiveOnly,
            settingsActions = SettingsActions(::openSystemSetting, ::refreshDeviceStatus) { value ->
                action("บันทึกการตั้งค่าแล้ว") { graph.preferences.setReceivedActiveOnly(value) }
            },
        )
    }
}
