package com.sosapppro.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.sosapppro.BuildConfig
import com.sosapppro.data.*
import com.sosapppro.relay.Peer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.sosapppro.location.*
import androidx.compose.ui.platform.LocalContext

data class SosActions(
    val relay: (Boolean) -> Unit,
    val location: () -> Unit,
    val saveSos: (String) -> Unit,
    val cancelSos: (String) -> Unit,
    val hideSos: (String) -> Unit,
    val saveProfile: (String, Boolean) -> Unit,
    val deleteProfile: () -> Unit,
    val googleSignIn: () -> Unit,
    val emailSignIn: (String, String, Boolean) -> Unit,
    val signOut: () -> Unit,
    val retry: () -> Unit,
    val deleteAccount: (String) -> Unit = {},
    val openDirectChat: (MessageEntity) -> Unit = {},
    val openRescuer: (String) -> Unit = {},
    val setRescuer: (Boolean) -> Unit = {},
    val setRescueStage: (String, RescueStage) -> Unit = { _, _ -> },
    val saveRescueNote: (String, String) -> Unit = { _, _ -> },
    val refreshRescue: () -> Unit = {},
)

@OptIn(ExperimentalLayoutApi::class)
@Composable fun SosAppScreen(
    user: UserEntity?, messages: List<MessageEntity>, outbox: List<OutboxEntity>,
    peers: List<Peer>, running: Boolean, signedIn: Boolean, busy: Boolean,
    fix: Fix?, locating: Boolean, snackbar: SnackbarHostState, actions: SosActions,
    unreadChats: Int = 0, chatContent: @Composable () -> Unit = {},
    chatOpenSignal: Int = 0,
    accountLabel: String = "",
    initialTab: Int = 0,
    deviceStatus: DeviceStatus = DeviceStatus(),
    defaultActiveOnly: Boolean = false,
    settingsActions: SettingsActions = SettingsActions(),
    chatConversationOpen: Boolean = false,
    sosOpenSignal: Int = 0,
    notifiedSosId: String? = null,
    nearbyNodes: List<com.sosapppro.relay.NearbyNode> = emptyList(),
    pendingBackups: Int = 0,
    connectedNodeIds: Set<String> = emptySet(),
    rescueCases: List<RescueCase> = emptyList(),
) {
    val pendingSync = outbox.size + pendingBackups
    val currentTime by produceState(System.currentTimeMillis()) {
        while (true) { value = System.currentTimeMillis(); kotlinx.coroutines.delay(5_000) }
    }
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var rescueOpen by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable(user?.localUuid, user?.revision) { mutableStateOf(user?.displayName.orEmpty()) }
    var rescuer by rememberSaveable(user?.localUuid, user?.revision) { mutableStateOf(user?.rescuer ?: false) }
    var activeOnly by rememberSaveable { mutableStateOf(defaultActiveOnly) }
    var sosSearch by rememberSaveable { mutableStateOf("") }
    var consumedSosSignal by rememberSaveable { mutableIntStateOf(0) }
    var scrolledSosSignal by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(defaultActiveOnly) { activeOnly = defaultActiveOnly }
    BackHandler(settingsOpen) { settingsOpen = false }
    BackHandler(rescueOpen) { rescueOpen = false }
    var consumedChatSignal by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(chatOpenSignal) {
        if (chatOpenSignal != consumedChatSignal) { consumedChatSignal = chatOpenSignal; settingsOpen = false; rescueOpen = false; tab = 4 }
    }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(sosOpenSignal) {
        if (sosOpenSignal != 0 && sosOpenSignal != consumedSosSignal) {
            consumedSosSignal = sosOpenSignal
            settingsOpen = false; rescueOpen = false; tab = 0; activeOnly = false; sosSearch = ""
            focusManager.clearFocus()
        }
    }
    val scrolls = remember { List(5) { ScrollState(0) } }
    val savedTabs = rememberSaveableStateHolder()
    var confirmation by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    var deletingAccount by remember { mutableStateOf(false) }
    var deletionPassword by remember { mutableStateOf("") }
    val active = messages.firstOrNull { it.mine && it.active && !it.deleted }
    var draft by rememberSaveable(active?.id) { mutableStateOf(active?.signed()?.body?.text.orEmpty()) }
    val tabs = listOf("ภาพรวม" to Icons.Outlined.Home, "SOS" to Icons.Outlined.WarningAmber,
        "คิวซิงก์" to Icons.Outlined.CloudUpload, "โปรไฟล์" to Icons.Outlined.PersonOutline,
        "แชต" to Icons.Outlined.ChatBubbleOutline)
    // Stable destinations are also used by notifications and saved state.
    val tabOrder = listOf(0, 4, 1, 2, 3)
    val context = LocalContext.current
    LaunchedEffect(tab) {
        val locationGranted = androidx.core.content.ContextCompat.checkSelfPermission(context,
            android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (tab == 1 && locationGranted && !locating && !busy &&
            (fix == null || System.currentTimeMillis() - fix.capturedAt > 120_000)) actions.location()
    }
    // Some keyboards retain the visibility flag after hiding; use the actual occupied inset.
    val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    fun selectTab(index: Int) {
        settingsOpen = false
        focusManager.clearFocus()
        snackbar.currentSnackbarData?.dismiss()
        tab = index
    }
    Scaffold(
        containerColor = Canvas,
        bottomBar = {
            Column {
                // Reserve space for feedback so it cannot cover SOS actions.
                SnackbarHost(snackbar)
            AnimatedVisibility(visible = !rescueOpen && (tab != 4 || settingsOpen || !chatConversationOpen),
                enter = expandVertically(tween(180)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(160)) + fadeOut(tween(120))) {
            Surface(color = Color.White, shadowElevation = 10.dp) {
                NavigationBar(containerColor = Color.White, tonalElevation = 0.dp) {
                    tabOrder.forEach { index ->
                        val (label, icon) = tabs[index]
                        val iconScale by animateFloatAsState(if (!settingsOpen && tab == index) 1.1f else 1f,
                            tween(220), label = "tab-icon-$index")
                        NavigationBarItem(
                            modifier = Modifier.testTag("nav-$index"), selected = !settingsOpen && tab == index,
                            onClick = { selectTab(index) },
                            icon = { BadgedBox(badge = {
                                val count = if (index == 4) unreadChats else if (index == 2) pendingSync else 0
                                if (count > 0) Badge(containerColor = if (index == 2) WarningOrange else SosRed,
                                    contentColor = if (index == 2) Ink else Color.White) { Text(if (count > 99) "99+" else "$count") }
                            }) {
                                if (index == 1) Surface(shape = CircleShape, color = SosRed, shadowElevation = 6.dp) {
                                    Icon(icon, null, Modifier.padding(13.dp).size(28.dp), tint = Color.White)
                                } else Icon(icon, null, Modifier.size(25.dp).graphicsLayer { scaleX = iconScale; scaleY = iconScale })
                            } }, label = { Text(label, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = if (index == 1) SosRed else Teal,
                                selectedTextColor = if (index == 1) SosRed else Teal,
                                indicatorColor = if (index == 1) RedSoft else TealSoft,
                                unselectedIconColor = Muted, unselectedTextColor = Muted,
                            ),
                        )
                    }
                }
            }
            }
            }
        },
    ) { insets ->
        Box(Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets).imePadding(), contentAlignment = Alignment.TopCenter) {
            TabMotion(if (rescueOpen) 6 else if (settingsOpen) 5 else tabOrder.indexOf(tab),
                swipeEnabled = !rescueOpen && !settingsOpen && !(tab == 4 && chatConversationOpen) && confirmation == null && !keyboardVisible,
                selectTab = { selectTab(tabOrder[it]) }) { position ->
            val page = if (position >= 5) position else tabOrder[position]
            if (page == 6) {
                RescueScreen(user, messages, rescueCases, running, peers.count { it.connected }, busy,
                    currentTime, if (running) connectedNodeIds else emptySet(), fix, locating, actions,
                    back = { rescueOpen = false })
            } else if (page == 5) {
                SettingsScreen(deviceStatus, defaultActiveOnly, running, peers.count { it.connected }, pendingSync,
                    signedIn, busy, settingsActions, actions.relay, actions.retry,
                    openQueue = { settingsOpen = false; tab = 2 }, back = { settingsOpen = false })
            } else if (page == 4) {
                savedTabs.SaveableStateProvider("chat") { chatContent() }
            } else {
            Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().verticalScroll(scrolls[page])
                .padding(horizontal = 20.dp).padding(top = 20.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AppLogo(42.dp)
                    Column(Modifier.weight(1f)) {
                        Text("SOSAppPro", style = MaterialTheme.typography.titleLarge)
                        Text("อยู่ใกล้กัน ช่วยกันได้", style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                    IconButton(onClick = { focusManager.clearFocus(); settingsActions.refresh(); settingsOpen = true }, modifier = Modifier.testTag("open-settings")) {
                        Icon(Icons.Outlined.Settings, "ตั้งค่าแอป")
                    }
                    if (BuildConfig.CLOUD_MODE == "EMULATOR") StatusPill("ทดสอบ", Icons.Outlined.Science, Amber, AmberSoft)
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Teal)
                when (page) {
                    0 -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("สวัสดี, ${user?.displayName?.takeIf { it.isNotBlank() } ?: "คุณ"}", style = MaterialTheme.typography.headlineMedium)
                            Text("ขอความช่วยเหลือ และส่งต่อถึงคนใกล้ตัว", color = Muted)
                        }
                        StatusControls(running, user?.rescuer == true, peers.count { it.connected },
                            actions.relay,
                            openRescue = { focusManager.clearFocus(); rescueOpen = true })
                        SosHero(active != null, enabled = !busy) {
                            if (active == null) actions.saveSos("ขอความช่วยเหลือด่วน")
                            else actions.cancelSos(active.id)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Metric(Modifier.weight(1f), "อุปกรณ์ใกล้ตัว", "${peers.count { it.connected }}", Icons.Outlined.PhonelinkRing)
                            Metric(Modifier.weight(1f), "รายการรอซิงก์", "$pendingSync", Icons.Outlined.CloudUpload, if (pendingSync > 0) Amber else SafeGreen)
                        }
                        OutlinedTextField(sosSearch, { sosSearch = it }, label = { Text("ค้นหา SOS / ชื่อผู้ส่ง") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        FilterChip(activeOnly, { activeOnly = !activeOnly }, modifier = Modifier.testTag("received-active-filter"), label = { Text("เฉพาะคำขอที่เปิดอยู่") })
                        val received = messages.filter { !it.mine && !it.deleted && (!activeOnly || it.isCurrentRequest(currentTime)) &&
                            (sosSearch.isBlank() || it.signed().body.let { body -> body.text.contains(sosSearch, true) || body.authorName.contains(sosSearch, true) }) }
                        SectionTitle("SOS ที่ได้รับ", "${received.size} รายการ")
                        if (received.isEmpty()) EmptyCard(Icons.Outlined.Inbox, "ยังไม่มีคำขอจากคนใกล้ตัว", "คำขอที่ได้รับผ่านเครือข่ายจะแสดงที่นี่")
                        received.forEach { message ->
                            val requester = remember(message.id) { BringIntoViewRequester() }
                            Box(Modifier.bringIntoViewRequester(requester).testTag("received-sos-${message.id}")) {
                                SosCard(message, currentTime, if (running) connectedNodeIds else emptySet(),
                                    onChat = { actions.openDirectChat(message) })
                            }
                            LaunchedEffect(sosOpenSignal, message.id) {
                                if (message.id == notifiedSosId && sosOpenSignal != 0 && sosOpenSignal != scrolledSosSignal) {
                                    withFrameNanos { }
                                    requester.bringIntoView()
                                    scrolledSosSignal = sosOpenSignal
                                }
                            }
                        }
                        SectionTitle("อุปกรณ์ใกล้ตัว", "${peers.count { it.connected }} เชื่อมต่อ")
                        if (peers.isEmpty()) EmptyCard(Icons.Outlined.Devices, "ยังไม่มีอุปกรณ์เชื่อมต่อ",
                            if (running) "เปิดเครือข่ายใกล้ตัวบนอีกเครื่อง ระบบจะค้นหาและเชื่อมต่อให้อัตโนมัติ" else "เปิดเครือข่ายใกล้ตัวบนทั้งสองเครื่องเพื่อเริ่มเชื่อมต่อ")
                        peers.forEach { peer -> Panel {
                            Text(peer.name, style = MaterialTheme.typography.titleMedium)
                            if (peer.connected) StatusPill("เชื่อมต่อแล้ว", Icons.Outlined.CheckCircle, BlueInk, BlueSoft)
                            else StatusPill("กำลังเชื่อมต่ออัตโนมัติ", Icons.Outlined.Sync, Amber, AmberSoft)
                        } }
                        val rescuers = nearbyNodes.filter { node -> node.available && messages.none { it.originNodeId == node.nodeId && it.active && !it.deleted && it.expiresAt > currentTime } }
                        SectionTitle("ผู้ช่วยเหลือใกล้ตัว", "${rescuers.count { it.expiresAt > currentTime }} สถานะล่าสุด")
                        rescuers.forEach { node -> Panel {
                            Text(node.name, style = MaterialTheme.typography.titleMedium)
                            val fresh = node.expiresAt > currentTime
                            StatusPill(if (fresh) "พร้อมช่วยเหลือ • ประกาศตนเอง" else "สถานะเก่า • ยังไม่ทราบว่าพร้อมช่วยเหลือหรือไม่",
                                Icons.Outlined.HealthAndSafety, if (fresh) SafeGreen else Muted,
                                if (fresh) GreenSoft else Canvas)
                            Text("อัปเดต ${SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(node.issuedAt))}", color = Muted)
                            TextButton(onClick = { actions.openRescuer(node.nodeId) }, modifier = Modifier.testTag("rescuer-chat-${node.nodeId}")) { Text("แชตกับผู้ช่วยเหลือ") }
                        } }
                    }
                    1 -> {
                        PageTitle("ขอความช่วยเหลือ", "บอกสิ่งที่ต้องการ เพื่อให้คนใกล้ตัวช่วยได้ตรงจุด")
                        if (active != null) StatusPill("คุณมี SOS ที่เปิดอยู่", Icons.Outlined.WarningAmber, SosRed, RedSoft)
                        Panel {
                            Text("คุณต้องการความช่วยเหลือเรื่องใด?", style = MaterialTheme.typography.titleMedium)
                            // Suggestions fill the draft; they never send a request by themselves.
                            SosCategories(draft, !busy) { draft = it }
                            OutlinedTextField(value = draft, onValueChange = { draft = it.take(240) },
                                label = { Text("ต้องการความช่วยเหลือเรื่องใด") }, placeholder = { Text("เช่น ติดอยู่ชั้น 2 ต้องการน้ำดื่ม") },
                                minLines = 3, modifier = Modifier.fillMaxWidth().testTag("sos-message"), shape = RoundedCornerShape(16.dp),
                                supportingText = { Text("${draft.length}/240 ตัวอักษร • ไม่ต้องมีเน็ตก็บันทึกได้") })
                            HorizontalDivider(color = Line)
                            val body = active?.signed()?.body
                            val latestFix = fix?.takeIf { it.capturedAt >= (body?.capturedAt ?: 0L) }
                            val lat = latestFix?.latitude ?: body?.latitude
                            val lon = latestFix?.longitude ?: body?.longitude
                            val accuracy = latestFix?.accuracy ?: body?.accuracy
                            val capturedAt = latestFix?.capturedAt ?: body?.capturedAt
                            val freshFix = capturedAt != null && currentTime - capturedAt in 0..300_000
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                                IconTile(Icons.Outlined.LocationOn, if (freshFix) SafeGreen else Amber, if (freshFix) GreenSoft else AmberSoft)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(if (locating) "กำลังหาพิกัด…" else if (freshFix) "แนบพิกัดล่าสุดแล้ว" else if (lat != null) "พิกัดเก่า • กดเพื่ออัปเดต" else "ยังไม่มีพิกัด", style = MaterialTheme.typography.titleMedium)
                                    if (lat != null && lon != null) {
                                        Text(coordinates(lat, lon), style = MaterialTheme.typography.bodyMedium, color = Muted)
                                        Text("คลาดเคลื่อน ±${accuracy?.toInt() ?: 0} ม. • ${capturedAt?.let(::timeLabel).orEmpty()}", style = MaterialTheme.typography.bodySmall, color = Muted)
                                    } else Text("ส่ง SOS ได้โดยไม่ต้องรอพิกัด", style = MaterialTheme.typography.bodyMedium, color = Muted)
                                }
                            }
                            OutlinedButton(onClick = actions.location, enabled = !locating && !busy,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), shape = RoundedCornerShape(14.dp)) {
                                if (locating) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                else Icon(Icons.Outlined.MyLocation, null, Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp)); Text(if (locating) "กำลังหาพิกัด…" else "ใช้พิกัดล่าสุด")
                            }
                            if (draft.isBlank()) Text("เลือกประเภทหรือพิมพ์รายละเอียดเพื่อส่ง SOS", color = Muted, style = MaterialTheme.typography.bodySmall)
                            PrimaryAction(if (active == null) "กระจายสัญญาณ SOS" else "บันทึกการแก้ไข", Icons.Outlined.WarningAmber,
                                enabled = !busy && draft.isNotBlank(), danger = true, modifier = Modifier.testTag("save-sos")) {
                                focusManager.clearFocus()
                                actions.saveSos(draft)
                            }
                            if (active != null) OutlinedButton(
                                onClick = { confirmation = "ปิด SOS นี้หรือไม่? ระบบจะส่งต่อสถานะยกเลิกเมื่อเชื่อมต่อได้อีกครั้ง" to { actions.cancelSos(active.id) } },
                                enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("close-sos"), shape = RoundedCornerShape(14.dp),
                            ) { Text("ปิดคำขอ SOS นี้") }
                        }
                        InfoNote("บันทึก SOS คือการสร้างคำขอในแอป ยังไม่ได้หมายความว่ามีเจ้าหน้าที่รับเรื่องแล้ว")
                        var showClosed by rememberSaveable { mutableStateOf(false) }
                        val owned = messages.filter { it.mine && !it.deleted }
                        val mine = owned.filter { it.active != showClosed }
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            listOf("ที่เปิดอยู่ (${owned.count { it.active }})", "ประวัติ (${owned.count { !it.active }})").forEachIndexed { index, label ->
                                SegmentedButton(selected = showClosed == (index == 1), onClick = { showClosed = index == 1 },
                                    shape = SegmentedButtonDefaults.itemShape(index, 2), modifier = Modifier.testTag("sos-history-$index")) { Text(label) }
                            }
                        }
                        SectionTitle("คำขอของคุณ", "${mine.size} รายการ")
                        if (mine.isEmpty()) EmptyCard(Icons.Outlined.History, if (showClosed) "ยังไม่มีประวัติที่ปิดแล้ว" else "ยังไม่มีคำขอ SOS", "คำขอและสถานะการส่งของคุณจะแสดงที่นี่")
                        if (active != null && !showClosed) Panel { LiveShareControl("sos", active.id) }
                        mine.forEach { message -> SosCard(message, currentTime, onHide = if (message.active) null else ({
                            confirmation = "ซ่อนประวัตินี้? ระบบยังเก็บข้อมูลยกเลิกเพื่อป้องกัน SOS เก่ากลับมาอีกครั้ง" to { actions.hideSos(message.id) }
                        })) }
                    }
                    2 -> {
                        PageTitle("การส่งและซิงก์ข้อมูล", "ข้อมูลอยู่ในเครื่อง และรอส่งต่อเมื่อเชื่อมต่อได้")
                        Panel {
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconTile(if (pendingSync == 0) Icons.Outlined.CloudDone else Icons.Outlined.CloudUpload,
                                    if (pendingSync == 0) SafeGreen else Amber, if (pendingSync == 0) GreenSoft else AmberSoft, 52)
                                Column(Modifier.weight(1f)) {
                                    Text(if (pendingSync == 0) "ไม่มีข้อมูลค้างส่ง" else "รอซิงก์ $pendingSync รายการ", style = MaterialTheme.typography.headlineSmall)
                                    Text(if (signedIn) "ผูกบัญชีแล้ว • ส่งเมื่อเข้าถึง Cloud ได้" else "ยังไม่ได้ผูกบัญชี Cloud", color = Muted, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            if (!signedIn) PrimaryAction("ไปผูกบัญชี Cloud", Icons.Outlined.PersonOutline) { tab = 3 }
                            else PrimaryAction("ลองซิงก์อีกครั้ง", Icons.Outlined.Refresh, enabled = !busy && pendingSync > 0, onClick = actions.retry)
                        }
                        SectionTitle("ข้อมูลส่งได้สองช่องทาง")
                        SyncRoutes()
                        InfoNote("สถานะการส่งข้อมูล ไม่ได้ยืนยันว่ามีเจ้าหน้าที่อ่านหรือกำลังเดินทางมาช่วย")
                        SectionTitle("รายการรอส่ง", "$pendingSync รายการ")
                        if (pendingBackups > 0) Panel {
                            Text("แชต Nearby รอสำรอง $pendingBackups รายการ", style = MaterialTheme.typography.titleMedium)
                            Text("ข้อความและไฟล์ที่รับครบจะสำรองในบัญชีของคุณเมื่อออนไลน์ ดูรายละเอียดได้ในห้องแชต", color = Muted)
                        }
                        outbox.forEach { item -> Panel {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconTile(if (item.type == "USER") Icons.Outlined.PersonOutline else Icons.Outlined.WarningAmber,
                                    if (item.state == "BLOCKED") SosRed else Amber, if (item.state == "BLOCKED") RedSoft else AmberSoft)
                                Column(Modifier.weight(1f)) {
                                    val queued = messages.firstOrNull { it.id == item.entityId }
                                    Text(if (item.type == "USER") "โปรไฟล์ของคุณ" else "คำขอ SOS: ${queued?.signed()?.body?.text ?: item.entityId.take(8)}", style = MaterialTheme.typography.titleMedium)
                                    queued?.let { Text("อัปเดต ${timeLabel(it.updatedAt)} • รุ่น ${item.revision}", style = MaterialTheme.typography.bodySmall, color = Muted) }
                                    Text(when {
                                        item.state == "BLOCKED" -> "ต้องแก้ไขก่อนส่ง"
                                        BuildConfig.CLOUD_MODE == "OFFLINE" -> "รุ่น Offline • ไม่มีการเชื่อมต่อ Cloud"
                                        !signedIn -> "รอผูกบัญชี Cloud"
                                        else -> "รอส่งขึ้น Cloud"
                                    }, style = MaterialTheme.typography.bodySmall, color = if (item.state == "BLOCKED") SosRed else Amber)
                                    if (queued != null && queued.peerAckRevision == queued.revision) Text("อุปกรณ์ใกล้ตัวบันทึกแล้ว", color = NearbyBlue, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            item.errorCode?.let { Text(errorLabel(it), color = SosRed, style = MaterialTheme.typography.bodyMedium) }
                        } }
                        if (pendingSync == 0) EmptyCard(Icons.Outlined.TaskAlt, "จัดการข้อมูลครบแล้ว", "รายการใหม่จะเข้าคิวให้อัตโนมัติเมื่อคุณบันทึก")
                    }
                    3 -> user?.let { profile ->
                        var showDeviceId by rememberSaveable { mutableStateOf(false) }
                        var email by rememberSaveable { mutableStateOf("") }
                        var password by remember { mutableStateOf("") }
                        PageTitle("โปรไฟล์ของคุณ", "ให้คนที่ได้รับ SOS รู้ว่ากำลังช่วยใคร")
                        RescueId(profile)
                        Panel {
                            OutlinedTextField(name, { name = it.take(40) }, label = { Text("ชื่อที่แสดง") }, singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("profile-name"), shape = RoundedCornerShape(14.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text("พร้อมช่วยเหลือผู้อื่น", style = MaterialTheme.typography.titleMedium)
                                    Text("ระบุด้วยตนเอง ไม่ใช่การยืนยันเจ้าหน้าที่", style = MaterialTheme.typography.bodySmall, color = Muted)
                                }
                                Switch(rescuer, { rescuer = it }, modifier = Modifier.testTag("rescuer-toggle"),
                                    colors = SwitchDefaults.colors(checkedTrackColor = SafeGreen))
                            }
                            val dirty = profile.deleted || name != profile.displayName || rescuer != profile.rescuer
                            PrimaryAction(when { profile.deleted -> "สร้างโปรไฟล์อีกครั้ง"; dirty -> "บันทึกโปรไฟล์"; else -> "บันทึกโปรไฟล์แล้ว" }, Icons.Outlined.Check,
                                enabled = !busy && name.isNotBlank() && dirty, modifier = Modifier.testTag("save-profile")) {
                                focusManager.clearFocus()
                                actions.saveProfile(name, rescuer)
                            }
                        }
                        SectionTitle("บัญชีและการซิงก์ข้อมูล")
                        Panel {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconTile(Icons.Outlined.Cloud, Teal, TealSoft)
                                Column(Modifier.weight(1f)) {
                                    Text("บัญชี Cloud", style = MaterialTheme.typography.titleMedium)
                                    Text(if (signedIn) accountLabel.ifBlank { "ลงชื่อเข้าใช้แล้ว" } else "ยังไม่ได้ผูกบัญชี", style = MaterialTheme.typography.bodySmall, color = Muted)
                                }
                            }
                            Text("ใช้งานออฟไลน์ได้ บัญชีใหม่จะรับข้อมูลผู้ใช้ชั่วคราวบนเครื่องนี้ ส่วนบัญชีที่เคยใช้จะเปิดประวัติเดิมของบัญชีนั้น", color = Muted)
                            if (active != null) Text("กรุณาปิด SOS ที่ยังเปิดอยู่ก่อนเปลี่ยนหรือลบบัญชี", color = SosRed)
                            if (signedIn) Text("ออกจากบัญชีก่อน แล้วเข้าสู่ระบบด้วยบัญชีที่ต้องการ เครือข่ายใกล้ตัวจะหยุดเมื่อออกจากบัญชี", color = Muted)
                            if (BuildConfig.CLOUD_MODE == "EMULATOR" && !signedIn) {
                                StatusPill("บัญชีทดสอบเท่านั้น", Icons.Outlined.Science, Amber, AmberSoft)
                                OutlinedTextField(email, { email = it }, label = { Text("อีเมลทดสอบ") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("auth-email"))
                                OutlinedTextField(password, { password = it }, label = { Text("รหัสผ่านทดสอบ (6 ตัวขึ้นไป)") }, singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth().testTag("auth-password"))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(true to "สร้างบัญชี", false to "เข้าสู่ระบบ").forEach { (register, label) ->
                                        OutlinedButton(enabled = !busy, onClick = { actions.emailSignIn(email.trim(), password, register); password = "" }) { Text(label) }
                                    }
                                }
                            } else if (BuildConfig.CLOUD_MODE == "CLOUD" && !signedIn) {
                                PrimaryAction("ผูกบัญชี Google", Icons.Outlined.AccountCircle, enabled = !busy, onClick = actions.googleSignIn)
                            } else if (BuildConfig.CLOUD_MODE == "OFFLINE") Text("รุ่น Offline • ไม่มีการเชื่อมต่อ Cloud", style = MaterialTheme.typography.bodySmall)
                            if (signedIn) OutlinedButton(onClick = actions.signOut, enabled = !busy && active == null, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("ออกจากบัญชี / เปลี่ยนบัญชี") }
                            if (signedIn) OutlinedButton(onClick = { deletionPassword = ""; deletingAccount = true },
                                enabled = !busy && active == null,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = SosRed),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("delete-account")) {
                                Icon(Icons.Outlined.DeleteForever, null)
                                Spacer(Modifier.width(8.dp)); Text("ลบบัญชีถาวร")
                            }
                        }
                        Panel {
                            Text("ข้อมูลอุปกรณ์", style = MaterialTheme.typography.titleMedium)
                            Text("โปรไฟล์ SOS และแชตแยกตามบัญชี กลับเข้าบัญชีเดิมแล้วจะเห็นประวัติเดิมบนเครื่องนี้", color = Muted)
                            TextButton(onClick = { showDeviceId = !showDeviceId }) { Text(if (showDeviceId) "ซ่อนรหัสอุปกรณ์" else "ดูรหัสอุปกรณ์") }
                            if (showDeviceId) SelectionContainer { Text(profile.localUuid, style = MaterialTheme.typography.bodySmall) }
                        }
                        if (!profile.deleted) TextButton(enabled = !busy, onClick = {
                            confirmation = "ลบชื่อและสถานะโปรไฟล์? ต้องปิด SOS ก่อน ข้อมูลประวัติและรหัสอุปกรณ์ยังอยู่ การลบนี้ไม่ใช่การลบบัญชี Cloud" to actions.deleteProfile
                        }) { Icon(Icons.Outlined.DeleteOutline, null, tint = SosRed); Spacer(Modifier.width(8.dp)); Text("ลบโปรไฟล์", color = SosRed) }
                    }
                }
            }
            }
            }
        }
    }
    confirmation?.let { (message, confirm) ->
        AlertDialog(onDismissRequest = { confirmation = null }, icon = { Icon(Icons.Outlined.Info, null) },
            title = { Text("ยืนยันรายการ") }, text = { Text(message) },
            confirmButton = { TextButton(enabled = !busy, onClick = { confirmation = null; confirm() }, modifier = Modifier.testTag("confirm-action")) { Text("ยืนยัน") } },
            dismissButton = { TextButton(onClick = { confirmation = null }) { Text("กลับ") } })
    }
    if (deletingAccount && signedIn) {
        fun dismissDeletion() { deletingAccount = false; deletionPassword = "" }
        AlertDialog(onDismissRequest = { dismissDeletion() },
            icon = { Icon(Icons.Outlined.DeleteForever, null, tint = SosRed) },
            title = { Text("ลบบัญชีถาวร?") },
            text = { Column(Modifier.verticalScroll(remember { ScrollState(0) }), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(accountLabel.ifBlank { "บัญชีที่ลงชื่อเข้าใช้อยู่" })
                Text("บัญชี โปรไฟล์ และประวัติของบัญชีนี้บนเครื่องจะถูกลบและกู้คืนไม่ได้ คุณสามารถสมัครใหม่ด้วยบัญชีเดิมได้ โดยเริ่มเป็นบัญชีใหม่")
                Text("ข้อมูลสำรองส่วนตัวบน Cloud จะถูกลบตามหลัง ส่วนข้อความที่ส่งให้ผู้อื่นแล้วอาจยังอยู่กับผู้รับ")
                if (BuildConfig.CLOUD_MODE == "EMULATOR") OutlinedTextField(deletionPassword, { deletionPassword = it },
                    label = { Text("ยืนยันรหัสผ่าน") }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("delete-account-password"))
                else Text("ขั้นตอนถัดไป: ยืนยันด้วยบัญชี Google เดิม เป็นการลบบัญชี SOSAppPro เท่านั้น บัญชี Google ของคุณยังใช้ได้ตามเดิม")
            } },
            confirmButton = { TextButton(enabled = !busy && active == null &&
                (BuildConfig.CLOUD_MODE != "EMULATOR" || deletionPassword.isNotBlank()), onClick = {
                    val password = deletionPassword
                    dismissDeletion()
                    actions.deleteAccount(password)
                }, modifier = Modifier.testTag("confirm-delete-account")) { Text("ยืนยันลบบัญชี", color = SosRed) } },
            dismissButton = { TextButton(onClick = { dismissDeletion() }, modifier = Modifier.testTag("cancel-delete-account")) { Text("ยกเลิก") } })
    }
}

@Composable private fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
    }
}

@Composable private fun PrimaryAction(label: String, icon: ImageVector, enabled: Boolean = true, danger: Boolean = false,
    modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = modifier.fillMaxWidth().heightIn(min = 54.dp), shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = if (danger) SosRed else Teal), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
        Icon(icon, null, Modifier.size(21.dp)); Spacer(Modifier.width(10.dp)); Text(label)
    }
}

@Composable private fun IconTile(icon: ImageVector, tint: Color, background: Color, size: Int = 40) {
    Box(Modifier.size(size.dp).background(background, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size((size * 0.52f).dp), tint = tint)
    }
}

@Composable private fun StatusPill(label: String, icon: ImageVector, tint: Color, background: Color) {
    Surface(color = background, shape = RoundedCornerShape(10.dp)) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(16.dp), tint = tint)
            Text(label, style = MaterialTheme.typography.labelMedium, color = tint)
        }
    }
}

@Composable private fun Metric(modifier: Modifier, label: String, value: String, icon: ImageVector, tint: Color = NearbyBlue) {
    Surface(modifier, color = Color.White, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, Line)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, null, Modifier.size(23.dp), tint = tint)
            Text(value, style = MaterialTheme.typography.headlineMedium)
            Text(label, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
    }
}

@Composable private fun PageTitle(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Text(subtitle, color = Muted)
    }
}

@Composable private fun SectionTitle(title: String, detail: String? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Muted) }
    }
}

@Composable private fun EmptyCard(icon: ImageVector, title: String, detail: String) {
    Panel {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            IconTile(icon, Muted, Canvas)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
        }
    }
}

@Composable private fun InfoNote(text: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
        Icon(Icons.Outlined.Info, null, Modifier.padding(top = 2.dp).size(18.dp), tint = Muted)
        Text(text, style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.weight(1f))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun SosCard(message: MessageEntity, now: Long, connectedNodeIds: Set<String> = emptySet(),
    onHide: (() -> Unit)? = null, onChat: (() -> Unit)? = null) {
    val body = message.signed().body
    val mapContext = LocalContext.current
    val status = message.displayStatus(now, connectedNodeIds)
    val accent = when (status) {
        SosStatus.ACTIVE -> SosRed
        SosStatus.UNCONFIRMED -> Amber
        else -> Muted
    }
    val cardModifier = Modifier.drawWithContent {
        drawContent()
        drawLine(accent, Offset(2.dp.toPx(), 22.dp.toPx()), Offset(2.dp.toPx(), size.height - 22.dp.toPx()),
            strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
    }
    Panel(cardModifier.then(if (onChat != null) Modifier.testTag("sos-chat-${message.id}").clickable(onClickLabel = "แชตส่วนตัวกับผู้ส่ง SOS", onClick = onChat) else Modifier)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(when (status) {
                SosStatus.ACTIVE -> Icons.Outlined.WarningAmber
                SosStatus.UNCONFIRMED -> Icons.Outlined.WifiOff
                SosStatus.EXPIRED -> Icons.Outlined.Schedule
                SosStatus.CLOSED -> Icons.Outlined.Cancel
            }, accent, if (status == SosStatus.ACTIVE) RedSoft else Canvas)
            Column(Modifier.weight(1f)) {
                Text(body.authorName, style = MaterialTheme.typography.titleMedium)
                Text(when (status) {
                    SosStatus.ACTIVE -> "กำลังขอความช่วยเหลือ"
                    SosStatus.UNCONFIRMED -> "รอยืนยันสถานะล่าสุด"
                    SosStatus.EXPIRED -> if (message.mine) "คำขอยังเปิดอยู่ • หมดเวลาส่งต่อ" else "ข้อมูล SOS หมดอายุ • รออัปเดตจากผู้ส่ง"
                    SosStatus.CLOSED -> "ปิดคำขอแล้ว"
                }, style = MaterialTheme.typography.bodySmall, color = accent)
            }
        }
        Text(body.text, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
        if (!message.mine) {
            Text("ข้อมูลล่าสุด ${timeLabel(message.updatedAt)}", style = MaterialTheme.typography.bodySmall, color = Muted)
            if (status == SosStatus.UNCONFIRMED) Text("ไม่ได้เชื่อมต่อกับผู้ส่งโดยตรง • คำขอยังไม่ถูกปิด",
                style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Outlined.LocationOn, null, Modifier.size(18.dp), tint = Muted)
            Column(Modifier.weight(1f)) {
                Text(if (body.latitude != null && body.longitude != null) coordinates(body.latitude, body.longitude) else "ไม่มีพิกัดแนบ", style = MaterialTheme.typography.bodySmall, color = Muted)
                body.capturedAt?.let { Text("±${body.accuracy?.toInt()} เมตร • ${timeLabel(it)}", style = MaterialTheme.typography.bodySmall, color = Muted) }
            }
        }
        HorizontalDivider(color = Line)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        onChat?.let { Button(onClick = it) { Icon(Icons.Outlined.ChatBubbleOutline, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("แชตใกล้ตัว") } }
        if (body.latitude != null && body.longitude != null && body.capturedAt != null) {
            OutlinedButton(onClick = {
                val point = LocationPoint(body.id, body.latitude, body.longitude, body.accuracy ?: 0f, body.capturedAt,
                    body.revision, active = body.active)
                openLocationMap(mapContext, "sos", body.id, body.originNodeId, point, body.authorName)
            }, modifier = Modifier.testTag("sos-map-${message.id}")) { Text("ดูพิกัด / นำทาง") }
        }
        }
        if (!message.mine) StatusPill("รับข้อมูลแล้ว • ยังไม่ยืนยันตัวตนผู้ส่ง", Icons.Outlined.Devices, Muted, Canvas)
        else {
            StatusPill(if (message.peerAckRevision == message.revision) "Nearby • อุปกรณ์ใกล้ตัวบันทึกแล้ว" else "Nearby • รอส่งต่อ",
                Icons.Outlined.Devices, if (message.peerAckRevision == message.revision) BlueInk else Amber,
                if (message.peerAckRevision == message.revision) BlueSoft else AmberSoft)
            StatusPill(if (message.cloudAckRevision == message.revision) "Cloud • สำรองแล้ว" else "Cloud • ยังไม่ได้สำรอง",
                Icons.Outlined.CloudDone, if (message.cloudAckRevision == message.revision) SafeGreen else Muted,
                if (message.cloudAckRevision == message.revision) GreenSoft else Canvas)
        }
        if (status == SosStatus.EXPIRED) Text(if (message.mine) "หมดเวลาส่งต่อ • อัปเดต SOS เพื่อส่งอีกครั้ง"
            else "เก็บไว้เป็นข้อมูลเดิม • ยังไม่ทราบว่าผู้ส่งได้รับความช่วยเหลือแล้วหรือไม่",
            style = MaterialTheme.typography.bodySmall, color = Muted)
        onHide?.let { TextButton(onClick = it) { Text("ซ่อนประวัติ") } }
    }
}

private fun coordinates(lat: Double, lon: Double) = String.format(Locale.US, "%.5f, %.5f", lat, lon)
private fun timeLabel(time: Long) = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(time))
private fun errorLabel(code: String) = when (code) {
    "NETWORK" -> "ยังเชื่อมต่อเซิร์ฟเวอร์ไม่ได้ จะลองใหม่อัตโนมัติ"
    "AUTH_REQUIRED" -> "กรุณาลงชื่อเข้าใช้บัญชีเดิมที่หน้าโปรไฟล์"
    "PERMISSION_DENIED" -> "เซิร์ฟเวอร์ปฏิเสธสิทธิ์ กรุณาตรวจสอบการตั้งค่า"
    "REVISION_CONFLICT" -> "ข้อมูล Cloud ขัดแย้ง ข้อมูลในเครื่องยังอยู่"
    "NOT_CONFIGURED" -> "รุ่นนี้ยังไม่ได้ตั้งค่า Cloud"
    else -> "ซิงก์ไม่สำเร็จ • ข้อมูลยังอยู่ในเครื่อง ($code)"
}
