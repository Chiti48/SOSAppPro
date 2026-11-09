package com.sosapppro.relay

import android.content.Context
import android.os.SystemClock
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.*
import com.sosapppro.data.SosRepository
import com.sosapppro.domain.*
import com.sosapppro.chat.DirectChatService
import com.sosapppro.chat.DirectChatLink
import com.sosapppro.chat.MeshChatService
import com.sosapppro.chat.MeshPacket
import com.sosapppro.chat.MeshReceipt
import com.sosapppro.chat.digest
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import java.util.concurrent.ConcurrentHashMap

enum class PeerStage { FOUND, CONNECTING, VERIFYING, RETRYING }
enum class ConnectionSearch { IDLE, STARTING, SEARCHING, CONNECTED, NO_NEW_CONNECTION, FAILED }
data class RelayNotice(val message: String, val requiresAction: Boolean = false)
data class Peer(val id: String, val name: String, val connected: Boolean = false,
    val stage: PeerStage = PeerStage.CONNECTING, val detail: String = "")
class NearbyRelay(context: Context, private val repo: SosRepository, private val scope: CoroutineScope,
    directChat: DirectChatService, private val client: ConnectionsClient = Nearby.getConnectionsClient(context),
    private val presence: NearbyPresence? = null, private val mesh: MeshChatService? = null,
    private val elapsed: () -> Long = SystemClock::elapsedRealtime,
    private val serviceId: String = SERVICE, private val telemetry: NearbyTelemetry? = null,
    private val trace: HopTraceService? = null) {
    val running = MutableStateFlow(false)
    val peers = MutableStateFlow<List<Peer>>(emptyList())
    val notices = MutableSharedFlow<RelayNotice>(extraBufferCapacity = 16)
    val status = MutableStateFlow("ปิดเครือข่ายใกล้ตัว")
    @Volatile private var retryStatus: Pair<String, Long>? = null
    private fun reportRetry(message: String = "เครือข่ายใกล้ตัวสะดุด • กำลังลองใหม่อัตโนมัติ") {
        if (!running.value) return
        retryStatus = message to elapsed()
        status.value = message
    }
    private val direct = DirectChatLink(directChat, { endpoint, encoded ->
        transmit(endpoint, encoded)
    }, meshEnabled = { peer -> presence?.hasEncryptionKey(peer) == true }, trace = trace)
    val chatNodes = direct.nodes
    val deviceReports: StateFlow<Map<String, DeviceReport>> = telemetry?.reports ?: MutableStateFlow(emptyMap())
    private val search = MutableStateFlow(ConnectionSearch.IDLE)
    val connectionSearch = search.asStateFlow()
    private var previousNodes = emptySet<String>()
    private var searchChangedAt = 0L

    @Synchronized fun requestDiscovery(): Boolean {
        if (search.value != ConnectionSearch.IDLE) return false
        previousNodes = chatNodes.value.values.toSet()
        search.value = ConnectionSearch.STARTING
        return true
    }
    fun cancelPendingDiscovery() { search.compareAndSet(ConnectionSearch.STARTING, ConnectionSearch.IDLE) }

    private fun transitionSearch(from: ConnectionSearch, to: ConnectionSearch) {
        val changedAt = elapsed()
        if (search.compareAndSet(from, to)) searchChangedAt = changedAt
    }
    private fun updateSearchResult() {
        val phase = search.value
        val age = elapsed() - searchChangedAt
        when (phase) {
            ConnectionSearch.SEARCHING -> when {
                chatNodes.value.values.any { it !in previousNodes } -> transitionSearch(phase, ConnectionSearch.CONNECTED)
                age >= 30_000 -> transitionSearch(phase, ConnectionSearch.NO_NEW_CONNECTION)
            }
            ConnectionSearch.CONNECTED, ConnectionSearch.NO_NEW_CONNECTION, ConnectionSearch.FAILED ->
                if (age >= 1_500) transitionSearch(phase, ConnectionSearch.IDLE)
            else -> Unit
        }
    }
    @Volatile private var sessionScope: CoroutineScope? = null
    private val sosChanges = MutableStateFlow(0L)
    fun requestSosFlush() { sosChanges.update { it + 1 } }
    private val lock = Mutex()
    @Volatile private var announcements = emptyList<PresencePacket>()
    private val connecting = ConcurrentHashMap.newKeySet<String>()
    private val discovered = ConcurrentHashMap.newKeySet<String>()
    private val recovery = ConnectionRecovery(elapsed)
    private val connectedAt = ConcurrentHashMap<String, Long>()
    private data class SosVersion(val id: String, val revision: Long, val digest: String)
    private data class SosAttempt(val payloadId: Long, val sentAt: Long, val hops: Int)
    private class Link(val binding: String?, parent: CoroutineScope) {
        val scope = CoroutineScope(parent.coroutineContext + SupervisorJob(parent.coroutineContext[Job]))
        @Volatile var traceCapable = false
        val pending = ConcurrentHashMap<SosVersion, SosAttempt>()
        val receiptsBeforeProof = ConcurrentHashMap<SosVersion, Int>()
    }
    private val links = ConcurrentHashMap<String, Link>()
    @Volatile private var generation = 0L
    private lateinit var activeLifecycle: ConnectionLifecycleCallback
    @Volatile private var activeDiscovery: EndpointDiscoveryCallback? = null
    private var discovering = false
    private var discoveryChangedAt = 0L
    private var advertisedAt = 0L
    private var localName = "SOSAppPro"
    private fun payloads(id: String, link: Link, session: CoroutineScope) = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            val peer = chatNodes.value[endpointId]
            if (endpointId != id || links[id] !== link || !connectedAt.containsKey(id)) return
            val bytes = payload.asBytes() ?: return
            if (bytes.size > 32_000) return
            // A complete signed SOS or mesh frame can still be stored if its carrier leaves.
            session.launch(Dispatchers.IO) {
                try {
                    val encoded = bytes.toString(Charsets.UTF_8)
                    val kind = wireJson.parseToJsonElement(encoded).jsonObject["kind"]?.jsonPrimitive?.content
                    if (kind == "TRACE_HELLO") {
                        if (peer != null && links[id] === link && wireJson.decodeFromString<Packet>(encoded).messageId == "1") link.traceCapable = true
                        return@launch
                    }
                    if (kind == "HOP_TRACE_V1") {
                        if (peer != null && link.traceCapable) trace?.safely { receive(wireJson.decodeFromString<TracePacket>(encoded), peer) }
                        return@launch
                    }
                    if (kind == "DEVICE_STATUS_V1") {
                        if (peer == null || links[id] !== link) return@launch
                        telemetry?.receive(wireJson.decodeFromString<DeviceStatusPacket>(encoded), peer)
                        return@launch
                    }
                    if (kind == "PRESENCE_V1") {
                        presence?.receive(wireJson.decodeFromString(encoded))
                        return@launch
                    }
                    if (kind == "MESH_V1" || kind == "MESH_RECEIPT_V1") {
                        val service = mesh ?: return@launch
                        if (peer == null) return@launch
                        if (kind == "MESH_V1") {
                            val frame = wireJson.decodeFromString<MeshPacket>(encoded)
                            val receipt = service.receive(frame, peer)
                            if (links[id] === link) transmit(endpointId, wireJson.encodeToString(receipt))
                            if (frame.body.header.priority == 1 && frame.body.header.sequence == 0L) trace?.safely {
                                val h = frame.body.header
                                observed(h.messageId, frame.digest(), h.sender, h.recipient, peer, h.expiresAt)
                            }
                        } else service.receiveReceipt(wireJson.decodeFromString<MeshReceipt>(encoded), peer)
                        return@launch
                    }
                    if (kind == "CHAT_HELLO" || kind == "CHAT_V1") {
                        link.scope.async { direct.receive(endpointId, encoded) }.await()
                        return@launch
                    }
                    val packet = wireJson.decodeFromString<Packet>(encoded)
                    when (packet.kind) {
                        "SOS" -> {
                            val signed = requireNotNull(packet.sos)
                            if (repo.receive(signed, packet.hops)) {
                                // ACK follows the Room transaction, not the radio transfer callback.
                                val version = SosVersion(signed.body.id, signed.body.revision, signed.digest())
                                recordReceipt(peer, link, version, packet.hops)
                                requestSosFlush()
                                if (links[id] === link) transmit(endpointId, wireJson.encodeToString(Packet("ACK", messageId = version.id,
                                    revision = version.revision, digest = version.digest)))
                                if (peer != null) trace?.safely {
                                    observed(version.id, version.digest, signed.body.originNodeId, "", peer, signed.body.expiresAt)
                                }
                            }
                        }
                        "ACK" -> {
                            val id = requireNotNull(packet.messageId)
                            val revision = requireNotNull(packet.revision)
                            val digest = requireNotNull(packet.digest)
                            val version = SosVersion(id, revision, digest)
                            val attempt = link.pending[version] ?: return@launch
                            recordReceipt(peer, link, version, attempt.hops)
                            link.pending.remove(version, attempt)
                        }
                    }
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { notices.tryEmit(RelayNotice("รับข้อมูลจากเครื่องใกล้เคียงไม่ได้")) }
            }
        }
        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            if (endpointId != id || links[id] !== link) return
            if (update.status == PayloadTransferUpdate.Status.FAILURE || update.status == PayloadTransferUpdate.Status.CANCELED) {
                link.pending.forEach { (version, attempt) ->
                    if (attempt.payloadId == update.payloadId) link.pending.remove(version, attempt)
                }
                reportRetry("ส่งข้อมูลสะดุด • เก็บคิวไว้และจะลองส่งใหม่")
            }
        }
    }
    private fun lifecycle(epoch: Long) = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(id: String, info: ConnectionInfo) {
            if (epoch != generation) return
            if (!running.value || !scope.isActive) { client.rejectConnection(id); return }
            val parent = sessionScope ?: return
            if (connectedAt.containsKey(id)) return
            connecting.add(id)
            recovery.initiated(id)
            val link = Link(info.rawAuthenticationToken?.takeIf { it.isNotEmpty() }?.let(::fingerprint), parent)
            links.put(id, link)?.scope?.cancel()
            peers.update { list -> list.filterNot { it.id == id } + Peer(id, info.endpointName.take(48)) }
            // Opening Nearby opts into automatic connections; retain the link-bound chat proof.
            client.acceptConnection(id, payloads(id, link, parent)).addOnFailureListener {
                if (links[id] === link && running.value && id in connecting) {
                    client.disconnectFromEndpoint(id)
                    clearPeer(id, "รับการเชื่อมต่อไม่สำเร็จ • กำลังลองใหม่")
                    reportRetry("เชื่อมต่อไม่สำเร็จ • กำลังลองใหม่อัตโนมัติ")
                }
            }
        }
        override fun onConnectionResult(id: String, result: ConnectionResolution) {
            if (epoch != generation) return
            if (!running.value || !scope.isActive) { client.disconnectFromEndpoint(id); return }
            // A duplicate success callback must not tear down an already healthy link.
            if (id !in connecting && connectedAt.containsKey(id)) return
            if (id !in connecting) { client.disconnectFromEndpoint(id); return }
            if (result.status.isSuccess) {
                val link = links[id]
                if (link == null) { client.disconnectFromEndpoint(id); clearPeer(id); return }
                connecting.remove(id)
                recovery.connected(id)
                connectedAt[id] = elapsed()
                link.binding?.let { direct.connected(id, it) }
                    ?: reportRetry("ยังยืนยันเครื่องคู่สนทนาไม่ได้ • กำลังเชื่อมต่อใหม่")
                peers.update { list -> list.map { if (it.id == id) it.copy(connected = true, stage = PeerStage.VERIFYING, detail = "") else it } }
                link.scope.launch { runSosQueue(id, link) }
                link.scope.launch { runPeerQueue(id) }
                if (trace != null) link.scope.launch { runTraceQueue(id, link) }
            } else {
                clearPeer(id, "เชื่อมต่อไม่สำเร็จ (${result.status.statusCode}) • กำลังลองใหม่")
            }
        }
        override fun onDisconnected(id: String) {
            if (epoch != generation || !running.value) return
            clearPeer(id)
        }
    }
    private fun discovery(epoch: Long) = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(id: String, info: DiscoveredEndpointInfo) {
            if (this !== activeDiscovery || epoch != generation || !running.value || info.serviceId != serviceId) return
            discovered.add(id)
            peers.update { list -> if (list.any { it.id == id }) list else list + Peer(id, info.endpointName.take(48), stage = PeerStage.FOUND) }
            requestPeer(id)
        }
        override fun onEndpointLost(id: String) {
            if (this === activeDiscovery && epoch == generation) {
                discovered.remove(id)
                if (id !in connecting && peers.value.none { it.id == id && it.connected }) {
                    peers.update { list -> list.map { if (it.id == id) it.copy(stage = PeerStage.RETRYING,
                        detail = "ไม่พบเครื่องในขณะนี้ • รอพบอีกครั้ง") else it } }
                    recovery.forget(id)
                }
            }
        }
    }
    private fun clearPeer(id: String, reason: String = "การเชื่อมต่อหลุด • กำลังรอพบเครื่องอีกครั้ง") {
        if (id !in connecting && !connectedAt.containsKey(id)) return
        direct.disconnected(id)
        links.remove(id)?.scope?.cancel()
        connecting.remove(id)
        connectedAt.remove(id)
        peers.update { list -> list.map { if (it.id == id) it.copy(connected = false, stage = PeerStage.RETRYING, detail = reason) else it } }
        recovery.failed(id)
    }
    private fun requestPeer(id: String) {
        if (!running.value || !scope.isActive || id in connecting || peers.value.any { it.id == id && it.connected } ||
            !recovery.begin(id)) return
        connecting.add(id)
        peers.update { list -> list.map { if (it.id == id) it.copy(stage = PeerStage.CONNECTING, detail = "") else it } }
        val epoch = generation
        client.requestConnection(localName, id, activeLifecycle).addOnFailureListener {
            // A simultaneous incoming request may already be in progress.
            if (epoch == generation && running.value && !links.containsKey(id) && peers.value.none { it.id == id && it.connected })
                clearPeer(id, "ส่งคำขอเชื่อมต่อไม่สำเร็จ • กำลังลองใหม่")
        }
    }
    suspend fun start(): Unit = lock.withLock {
        check(scope.isActive) { "บัญชีนี้ไม่ได้ใช้งานแล้ว กรุณาเปิดเครือข่ายจากบัญชีปัจจุบัน" }
        val epoch: Long
        val session: CoroutineScope
        synchronized(this@NearbyRelay) {
            if (running.value) return@withLock
            epoch = ++generation
            session = CoroutineScope(scope.coroutineContext + SupervisorJob(scope.coroutineContext[Job]))
            sessionScope = session
            activeLifecycle = lifecycle(epoch)
            running.value = true
            status.value = "กำลังเปิด Bluetooth / Wi-Fi สำหรับเชื่อมต่อใกล้ตัว"
        }
        try {
            session.async {
                localName = repo.dao.user()?.displayName?.takeIf { it.isNotBlank() } ?: "SOSAppPro"
                withTimeout(15_000) {
                    client.startAdvertising(localName, serviceId, activeLifecycle, AdvertisingOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build()).await()
                    advertisedAt = elapsed()
                    startDiscovery(epoch)
                }
            }.await()
            session.launch {
                while (isActive) {
                    isolated { maintainConnections(epoch) }
                    isolated { discovered.forEach(::requestPeer) }
                    updateSearchResult()
                    val ready = direct.nodes.value.values.toSet().size
                    status.value = retryStatus?.takeIf { elapsed() - it.second < 15_000 }?.first ?: when {
                        ready > 0 -> "พร้อมรับและส่งต่อ $ready เครื่อง • ${if (discovering) "กำลังค้นหาเครื่องเพิ่ม" else "ดูแลการเชื่อมต่ออยู่"}"
                        peers.value.any { it.connected } -> "เชื่อมต่อแล้ว • กำลังยืนยันอุปกรณ์"
                        connecting.isNotEmpty() -> "กำลังเชื่อมต่อ • หากไม่สำเร็จจะลองใหม่อัตโนมัติ"
                        else -> "กำลังค้นหา • เปิดเครือข่ายใกล้ตัวบนอีกเครื่องด้วย"
                    }
                    delay(1_000)
                }
            }
            session.launch {
                while (isActive) {
                    try {
                        withContext(Dispatchers.IO) {
                            presence?.refresh()
                            announcements = presence?.outgoing().orEmpty()
                            telemetry?.refresh(repo.dao.user()?.displayName.orEmpty(), direct.nodes.value.values)
                        }
                        try { withContext(Dispatchers.IO) { mesh?.processIncoming() } }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { notices.tryEmit(RelayNotice("เปิดแชตที่รับมายังไม่ได้ • เก็บข้อมูลไว้ลองใหม่แล้ว")) }
                        try { withContext(Dispatchers.IO) { mesh?.prepare(direct.nodes.value.values.toSet()) } }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { notices.tryEmit(RelayNotice("เตรียมไฟล์แชตไม่ได้ • ตรวจสอบพื้นที่เก็บข้อมูล")) }
                    } catch (_: TimeoutCancellationException) { reportRetry("เครื่องใกล้ตัวยังไม่ตอบ • กำลังลองใหม่อัตโนมัติ") }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { reportRetry() }
                    delay(1_000)
                }
            }
        } catch (e: Exception) { if (sessionScope === session) stop(); throw e }
    }
    @Synchronized fun stop() {
        search.value = ConnectionSearch.IDLE
        if (sessionScope == null) return
        running.value = false
        sessionScope?.cancel(); sessionScope = null
        direct.stop(); telemetry?.clear()
        activeDiscovery = null
        client.stopAdvertising(); client.stopDiscovery(); client.stopAllEndpoints()
        peers.value = emptyList(); announcements = emptyList(); connecting.clear(); links.clear()
        discovered.clear(); recovery.clear(); connectedAt.clear(); discovering = false
        retryStatus = null
        status.value = "ปิดเครือข่ายใกล้ตัว"
    }
    private suspend fun recordReceipt(node: String?, link: Link, version: SosVersion, hops: Int) {
        repo.peerAck(version.id, version.revision, version.digest, node, hops)
        if (node == null) link.receiptsBeforeProof.merge(version, hops, ::maxOf)
    }
    private suspend fun runSosQueue(endpoint: String, link: Link) {
        while (currentCoroutineContext().isActive) {
            val observed = sosChanges.value
            isolated { flushSos(endpoint, link) }
            withTimeoutOrNull(5_000) { sosChanges.first { it != observed } }
        }
    }
    private suspend fun flushSos(endpoint: String, link: Link) {
        val node = chatNodes.value[endpoint]
        link.pending.entries.removeIf { elapsed() - it.value.sentAt > 60_000 }
        for (message in repo.dao.relayCandidates(System.currentTimeMillis(), node)) {
            currentCoroutineContext().ensureActive()
            val signed = message.signed()
            val version = SosVersion(message.id, message.revision, signed.digest())
            // SOS may precede chat authentication. Only a proven node identifies a peer across reconnects.
            val acceptedHops = link.receiptsBeforeProof[version]
            if (acceptedHops != null && acceptedHops >= message.hops) {
                if (node != null) {
                    repo.peerAck(version.id, version.revision, version.digest, node, acceptedHops)
                    link.receiptsBeforeProof.remove(version, acceptedHops)
                }
                continue
            }
            val now = elapsed()
            if (link.pending[version]?.let { now - it.sentAt < 30_000 } == true) continue
            if (message.mine) trace?.safely { originate("SOS", message.id, version.digest, "", message.expiresAt) }
            val payload = Payload.fromBytes(wireJson.encodeToString(Packet("SOS", signed, message.hops - 1)).toByteArray(Charsets.UTF_8))
            val attempt = SosAttempt(payload.id, now, message.hops)
            link.pending[version] = attempt
            try { withTimeout(8_000) { client.sendPayload(endpoint, payload).await() } }
            catch (e: Exception) { link.pending.remove(version, attempt); throw e }
        }
    }
    private suspend fun runPeerQueue(endpoint: String) {
        val lastSent = mutableMapOf<String, Long>()
        suspend fun sendIfDue(key: String, interval: Long, encode: () -> String) {
            if (lastSent[key]?.let { elapsed() - it < interval } == true) return
            transmit(endpoint, encode())
            lastSent[key] = elapsed()
        }
        while (currentCoroutineContext().isActive) {
            direct.flush(endpoint)
            val node = chatNodes.value[endpoint]
            if (node != null) isolated {
                for (packet in telemetry?.outgoing(node).orEmpty())
                    sendIfDue("device/${packet.body.nodeId}/${packet.body.issuedAt}", 15_000) { wireJson.encodeToString(packet) }
            }
            isolated {
                for (packet in announcements)
                    sendIfDue("presence/${packet.body.nodeId}/${packet.body.revision}", 15_000) { wireJson.encodeToString(packet) }
            }
            if (node != null && mesh != null) isolated {
                for (packet in mesh.outgoing(node, chatNodes.value.values.toSet()))
                    sendIfDue("mesh/${packet.body.header.id}", 10_000) { wireJson.encodeToString(packet) }
            }
            lastSent.entries.removeIf { elapsed() - it.value > 60_000 }
            delay(1_000)
        }
    }
    // A timed-out diagnostic transfer must not stall direct chat or the SOS queue.
    private suspend fun runTraceQueue(endpoint: String, link: Link) {
        val service = trace ?: return
        val sent = mutableMapOf<String, Long>()
        var helloAt = -30_000L
        while (currentCoroutineContext().isActive && links[endpoint] === link) {
            delay(5_000)
            val node = chatNodes.value[endpoint] ?: continue
            withTimeoutOrNull(2_000) {
                service.safely {
                    if (elapsed() - helloAt >= 30_000) {
                        transmit(endpoint, wireJson.encodeToString(Packet("TRACE_HELLO", messageId = "1")))
                        helloAt = elapsed()
                    }
                    if (link.traceCapable) {
                        val candidates = outgoing(node)
                        sent.keys.retainAll(candidates.map { it.trace.id() + it.offer }.toSet())
                        val packet = candidates.filter { elapsed() - (sent[it.trace.id() + it.offer] ?: -60_000L) >= 30_000 }
                            .minByOrNull { sent[it.trace.id() + it.offer] ?: Long.MIN_VALUE }
                        if (packet != null) {
                            transmit(endpoint, wireJson.encodeToString(packet))
                            sent[packet.trace.id() + packet.offer] = elapsed()
                        }
                    }
                }
            }
        }
    }
    private suspend fun transmit(endpoint: String, encoded: String) = withTimeout(8_000) {
        client.sendPayload(endpoint, Payload.fromBytes(encoded.toByteArray(Charsets.UTF_8))).await()
    }
    private suspend fun isolated(block: suspend () -> Unit) {
        try { block() }
        catch (_: TimeoutCancellationException) { reportRetry("เครื่องใกล้ตัวยังไม่ตอบ • กำลังลองใหม่อัตโนมัติ") }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { reportRetry() }
    }
    private suspend fun startDiscovery(epoch: Long) {
        discoveryChangedAt = elapsed()
        val callback = discovery(epoch)
        activeDiscovery = callback
        try {
            withTimeout(8_000) {
                client.startDiscovery(serviceId, callback, DiscoveryOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build()).await()
            }
        } catch (e: Exception) {
            if (activeDiscovery === callback) activeDiscovery = null
            throw e
        }
        if (activeDiscovery !== callback) return
        discovering = true
        discoveryChangedAt = elapsed()
        transitionSearch(ConnectionSearch.STARTING, ConnectionSearch.SEARCHING)
    }
    private suspend fun maintainConnections(epoch: Long) {
        val stalled = recovery.timedOut() + connectedAt.filter { (id, at) ->
            id !in direct.nodes.value && elapsed() - at >= 20_000
        }.keys
        for (id in stalled.distinct()) {
            client.disconnectFromEndpoint(id)
            clearPeer(id, "รอการเชื่อมต่อหรือยืนยันอุปกรณ์นานเกินไป • กำลังลองใหม่")
        }
        // Give connected links quiet radio time, but keep looking for new carriers periodically.
        val connected = peers.value.any { it.connected }
        if (!connected && connecting.isEmpty() && elapsed() - advertisedAt >= 60_000) {
            advertisedAt = elapsed()
            client.stopAdvertising()
            withTimeout(8_000) {
                client.startAdvertising(localName, serviceId, activeLifecycle, AdvertisingOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build()).await()
            }
        }
        if (discovering && elapsed() - discoveryChangedAt >= 30_000 && connecting.isEmpty()) {
            activeDiscovery = null
            client.stopDiscovery(); discovering = false; discoveryChangedAt = elapsed()
            // A fresh discovery callback will replace stale endpoint IDs after a radio restart.
            discovered.clear()
        }
        if (search.value == ConnectionSearch.STARTING) {
            try {
                activeDiscovery = null
                if (discovering) client.stopDiscovery()
                discovering = false
                discovered.clear()
                startDiscovery(epoch)
            } catch (e: Exception) {
                transitionSearch(ConnectionSearch.STARTING, ConnectionSearch.FAILED)
                throw e
            }
        }
        if (!discovering && elapsed() - discoveryChangedAt >= if (connected) 5_000 else 2_000) {
            startDiscovery(epoch)
        }
    }
    companion object { const val SERVICE = "com.sosapppro.mesh.v1" }
}
