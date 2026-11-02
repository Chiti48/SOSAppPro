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
    private val serviceId: String = SERVICE, private val telemetry: NearbyTelemetry? = null) {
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
    }, meshEnabled = { peer -> presence?.hasEncryptionKey(peer) == true })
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
    private var pump: Job? = null
    private var maintenance: Job? = null
    private var sessionScope: CoroutineScope? = null
    @Volatile private var urgent = false
    fun requestSosFlush() { urgent = true }
    private val lock = Mutex()
    private val attempts = ConcurrentHashMap<String, Long>()
    private val transfers = ConcurrentHashMap<Long, String>()
    private val connecting = ConcurrentHashMap.newKeySet<String>()
    private val discovered = ConcurrentHashMap.newKeySet<String>()
    private val recovery = ConnectionRecovery(elapsed)
    private val connectedAt = ConcurrentHashMap<String, Long>()
    private val sessionBindings = ConcurrentHashMap<String, String>()
    @Volatile private var generation = 0L
    private lateinit var activeLifecycle: ConnectionLifecycleCallback
    private var discovering = false
    private var discoveryChangedAt = 0L
    private var advertisedAt = 0L
    private var localName = "SOSAppPro"
    private fun key(peer: String, id: String, rev: Long, digest: String) = "$peer/$id/$rev/$digest"

    private fun payloads(epoch: Long) = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            if (epoch != generation || !running.value || peers.value.none { it.id == endpointId && it.connected }) return
            val bytes = payload.asBytes() ?: return
            if (bytes.size > 32_000) return
            sessionScope?.launch(Dispatchers.IO) {
                if (epoch != generation || !running.value) return@launch
                try {
                    val encoded = bytes.toString(Charsets.UTF_8)
                    val kind = wireJson.parseToJsonElement(encoded).jsonObject["kind"]?.jsonPrimitive?.content
                    if (kind == "DEVICE_STATUS_V1") {
                        val peer = direct.nodes.value[endpointId] ?: return@launch
                        telemetry?.receive(wireJson.decodeFromString<DeviceStatusPacket>(encoded), peer)
                        return@launch
                    }
                    if (kind == "PRESENCE_V1") {
                        presence?.receive(wireJson.decodeFromString(bytes.toString(Charsets.UTF_8)))
                        return@launch
                    }
                    if (kind == "MESH_V1" || kind == "MESH_RECEIPT_V1") {
                        val service = mesh ?: return@launch
                        val peer = direct.nodes.value[endpointId] ?: return@launch
                        if (kind == "MESH_V1") {
                            val receipt = service.receive(wireJson.decodeFromString<MeshPacket>(encoded), peer)
                            transmit(endpointId, wireJson.encodeToString(receipt))
                        } else service.receiveReceipt(wireJson.decodeFromString<MeshReceipt>(encoded), peer)
                        return@launch
                    }
                    if (direct.receive(endpointId, bytes.toString(Charsets.UTF_8))) return@launch
                    val packet = wireJson.decodeFromString<Packet>(bytes.toString(Charsets.UTF_8))
                    when (packet.kind) {
                        "SOS" -> {
                            val signed = requireNotNull(packet.sos)
                            if (repo.receive(signed, packet.hops)) {
                                // ACK follows the Room transaction, not the radio transfer callback.
                                repo.peerAck(signed.body.id, signed.body.revision, signed.digest(), endpointId)
                                send(endpointId, Packet("ACK", messageId = signed.body.id,
                                    revision = signed.body.revision, digest = signed.digest()))
                                requestSosFlush()
                            }
                        }
                        "ACK" -> {
                            val id = requireNotNull(packet.messageId)
                            val revision = requireNotNull(packet.revision)
                            val digest = requireNotNull(packet.digest)
                            if (attempts.remove(key(endpointId, id, revision, digest)) != null)
                                repo.peerAck(id, revision, digest, endpointId)
                        }
                    }
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { notices.tryEmit(RelayNotice("รับข้อมูลใกล้ตัวไม่ได้ • ตรวจสอบข้อมูลและพื้นที่เก็บข้อมูล")) }
            }
        }
        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            if (epoch != generation || !running.value) return
            if (update.status == PayloadTransferUpdate.Status.FAILURE || update.status == PayloadTransferUpdate.Status.CANCELED) {
                transfers.remove(update.payloadId)?.let(attempts::remove)
                reportRetry("ส่งข้อมูลสะดุด • เก็บคิวไว้และจะลองส่งใหม่")
            } else if (update.status == PayloadTransferUpdate.Status.SUCCESS) transfers.remove(update.payloadId)
        }
    }
    private fun lifecycle(epoch: Long, payloads: PayloadCallback) = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(id: String, info: ConnectionInfo) {
            if (epoch != generation) return
            if (!running.value || !scope.isActive) { client.rejectConnection(id); return }
            connecting.add(id)
            recovery.initiated(id)
            sessionBindings.remove(id)
            info.rawAuthenticationToken?.takeIf { it.isNotEmpty() }?.let { sessionBindings[id] = fingerprint(it) }
            peers.update { list -> list.filterNot { it.id == id } + Peer(id, info.endpointName.take(48)) }
            // Opening Nearby opts into automatic connections; retain the link-bound chat proof.
            client.acceptConnection(id, payloads).addOnFailureListener {
                if (epoch == generation && running.value) {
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
                connecting.remove(id)
                recovery.connected(id)
                connectedAt[id] = elapsed()
                sessionBindings[id]?.let { direct.connected(id, it) }
                    ?: reportRetry("ยังยืนยันเครื่องคู่สนทนาไม่ได้ • กำลังเชื่อมต่อใหม่")
                peers.update { list -> list.map { if (it.id == id) it.copy(connected = true, stage = PeerStage.VERIFYING, detail = "") else it } }
                requestSosFlush()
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
            if (epoch != generation || !running.value || info.serviceId != serviceId) return
            discovered.add(id)
            peers.update { list -> if (list.any { it.id == id }) list else list + Peer(id, info.endpointName.take(48), stage = PeerStage.FOUND) }
            requestPeer(id)
        }
        override fun onEndpointLost(id: String) {
            if (epoch == generation) {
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
        sessionBindings.remove(id)
        connecting.remove(id)
        connectedAt.remove(id)
        peers.update { list -> list.map { if (it.id == id) it.copy(connected = false, stage = PeerStage.RETRYING, detail = reason) else it } }
        attempts.keys.filter { it.startsWith("$id/") || it.startsWith("mesh/$id/") || it.startsWith("presence/$id/") || it.startsWith("device/$id/") }.forEach(attempts::remove)
        transfers.entries.removeIf { it.value.startsWith("$id/") }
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
            if (epoch == generation && running.value && !sessionBindings.containsKey(id) && peers.value.none { it.id == id && it.connected })
                clearPeer(id, "ส่งคำขอเชื่อมต่อไม่สำเร็จ • กำลังลองใหม่")
        }
    }
    suspend fun start() = lock.withLock {
        check(scope.isActive) { "บัญชีนี้ไม่ได้ใช้งานแล้ว กรุณาเปิดเครือข่ายจากบัญชีปัจจุบัน" }
        if (running.value) return@withLock
        localName = repo.dao.user()?.displayName?.takeIf { it.isNotBlank() } ?: "SOSAppPro"
        running.value = true
        status.value = "กำลังเปิด Bluetooth / Wi-Fi สำหรับเชื่อมต่อใกล้ตัว"
        val epoch = ++generation
        sessionScope = CoroutineScope(scope.coroutineContext + SupervisorJob(scope.coroutineContext[Job]))
        activeLifecycle = lifecycle(epoch, payloads(epoch))
        try {
            withTimeout(15_000) {
                client.startAdvertising(localName, serviceId, activeLifecycle, AdvertisingOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build()).await()
                advertisedAt = elapsed()
                startDiscovery(epoch)
            }
            maintenance = requireNotNull(sessionScope).launch {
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
            pump = requireNotNull(sessionScope).launch {
                var round = 0
                while (isActive) {
                    try {
                        if (urgent || round++ % 5 == 0) { urgent = false; flush() }
                        withContext(Dispatchers.IO) { direct.flush(); presence?.refresh() }
                        withContext(Dispatchers.IO) { telemetry?.refresh(repo.dao.user()?.displayName.orEmpty(), direct.nodes.value.values) }
                        for ((endpoint, node) in direct.nodes.value) isolated {
                            for (packet in telemetry?.outgoing(node).orEmpty()) {
                                val attempt = "device/$endpoint/${packet.body.nodeId}/${packet.body.issuedAt}"
                                if (attempts[attempt]?.let { elapsed() - it < 15_000 } == true) continue
                                transmit(endpoint, wireJson.encodeToString(packet)); attempts[attempt] = elapsed()
                            }
                        }
                        attempts.entries.removeIf { elapsed() - it.value > 60_000 }
                        val announcements = withContext(Dispatchers.IO) { presence?.outgoing().orEmpty() }
                        for (peer in peers.value.filter { it.connected }) isolated {
                          for (packet in announcements) {
                            val key = "presence/${peer.id}/${packet.body.nodeId}/${packet.body.revision}"
                            val now = elapsed()
                            if (attempts[key]?.let { now - it >= 15_000 } != false) {
                                transmit(peer.id, wireJson.encodeToString(packet))
                                attempts[key] = now
                            }
                          }
                        }
                        try { withContext(Dispatchers.IO) { mesh?.processIncoming() } }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { notices.tryEmit(RelayNotice("เปิดแชตที่รับมายังไม่ได้ • เก็บข้อมูลไว้ลองใหม่แล้ว")) }
                        try { withContext(Dispatchers.IO) { mesh?.prepare(direct.nodes.value.values.toSet()) } }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { notices.tryEmit(RelayNotice("เตรียมไฟล์แชตไม่ได้ • ตรวจสอบพื้นที่เก็บข้อมูล")) }
                        if (mesh != null) for ((endpoint, node) in direct.nodes.value) isolated {
                            for (packet in withContext(Dispatchers.IO) { mesh.outgoing(node, direct.nodes.value.values.toSet()) }) {
                                if (urgent) { urgent = false; flush() }
                                val key = "mesh/$endpoint/${packet.body.header.id}"
                                val now = elapsed()
                                if (attempts[key]?.let { now - it < 10_000 } == true) continue
                                transmit(endpoint, wireJson.encodeToString(packet))
                                attempts[key] = now
                            }
                        }
                    } catch (_: TimeoutCancellationException) { reportRetry("เครื่องใกล้ตัวยังไม่ตอบ • กำลังลองใหม่อัตโนมัติ") }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { reportRetry() }
                    delay(1_000)
                }
            }
        } catch (e: Exception) { stop(); throw e }
    }
    fun stop() {
        search.value = ConnectionSearch.IDLE
        if (!running.value && pump == null) return
        direct.stop()
        running.value = false; pump?.cancel(); pump = null
        maintenance?.cancel(); maintenance = null; telemetry?.clear()
        sessionScope?.cancel(); sessionScope = null
        client.stopAdvertising(); client.stopDiscovery(); client.stopAllEndpoints()
        peers.value = emptyList(); attempts.clear(); transfers.clear(); connecting.clear(); sessionBindings.clear()
        discovered.clear(); recovery.clear(); connectedAt.clear(); discovering = false
        retryStatus = null
        status.value = "ปิดเครือข่ายใกล้ตัว"
    }
    private suspend fun send(peer: String, packet: Packet, attempt: String? = null) {
        val payload = Payload.fromBytes(wireJson.encodeToString(packet).toByteArray(Charsets.UTF_8))
        if (attempt != null) transfers[payload.id] = attempt
        try { withTimeout(8_000) { client.sendPayload(peer, payload).await() } }
        catch (e: Exception) { transfers.remove(payload.id); attempt?.let(attempts::remove); throw e }
    }
    private suspend fun flush() {
        val now = elapsed()
        for (peer in peers.value.filter { it.connected }) isolated {
          for (message in repo.dao.relayCandidates(System.currentTimeMillis(), peer.id)) {
            val signed = message.signed()
            val attempt = key(peer.id, message.id, message.revision, signed.digest())
            if (attempts[attempt]?.let { now - it < 30_000 } == true) continue
            attempts[attempt] = now
            send(peer.id, Packet("SOS", signed, message.hops - 1), attempt)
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
        withTimeout(8_000) {
            client.startDiscovery(serviceId, discovery(epoch), DiscoveryOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build()).await()
        }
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
            client.stopDiscovery(); discovering = false; discoveryChangedAt = elapsed()
            // A fresh discovery callback will replace stale endpoint IDs after a radio restart.
            discovered.clear()
        }
        if (search.value == ConnectionSearch.STARTING) {
            try {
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
