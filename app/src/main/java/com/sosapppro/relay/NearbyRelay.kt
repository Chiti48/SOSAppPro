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

data class Peer(val id: String, val name: String, val connected: Boolean = false)
class NearbyRelay(context: Context, private val repo: SosRepository, private val scope: CoroutineScope,
    directChat: DirectChatService, private val client: ConnectionsClient = Nearby.getConnectionsClient(context),
    private val presence: NearbyPresence? = null, private val mesh: MeshChatService? = null) {
    val running = MutableStateFlow(false)
    val peers = MutableStateFlow<List<Peer>>(emptyList())
    val notices = MutableSharedFlow<String>(extraBufferCapacity = 16)
    private val direct = DirectChatLink(directChat, { endpoint, encoded ->
        client.sendPayload(endpoint, Payload.fromBytes(encoded.toByteArray(Charsets.UTF_8))).await()
    }, meshEnabled = { peer -> presence?.hasEncryptionKey(peer) == true })
    val chatNodes = direct.nodes
    private var pump: Job? = null
    @Volatile private var urgent = false
    fun requestSosFlush() { urgent = true }
    private val lock = Mutex()
    private val attempts = ConcurrentHashMap<String, Long>()
    private val transfers = ConcurrentHashMap<Long, String>()
    private val connecting = ConcurrentHashMap.newKeySet<String>()
    private val discovered = ConcurrentHashMap.newKeySet<String>()
    private val retryAt = ConcurrentHashMap<String, Long>()
    private val sessionBindings = ConcurrentHashMap<String, String>()
    private var localName = "SOSAppPro"
    private fun key(peer: String, id: String, rev: Long, digest: String) = "$peer/$id/$rev/$digest"

    private val payloads = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            if (peers.value.none { it.id == endpointId && it.connected }) return
            val bytes = payload.asBytes() ?: return
            if (bytes.size > 32_000) return
            scope.launch {
                try {
                    val encoded = bytes.toString(Charsets.UTF_8)
                    val kind = wireJson.parseToJsonElement(encoded).jsonObject["kind"]?.jsonPrimitive?.content
                    if (kind == "PRESENCE_V1") {
                        presence?.receive(wireJson.decodeFromString(bytes.toString(Charsets.UTF_8)))
                        return@launch
                    }
                    if (kind == "MESH_V1" || kind == "MESH_RECEIPT_V1") {
                        val service = mesh ?: return@launch
                        val peer = direct.nodes.value[endpointId] ?: return@launch
                        if (kind == "MESH_V1") {
                            val receipt = service.receive(wireJson.decodeFromString<MeshPacket>(encoded), peer)
                            client.sendPayload(endpointId, Payload.fromBytes(wireJson.encodeToString(receipt).toByteArray(Charsets.UTF_8))).await()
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
                catch (_: Exception) { notices.tryEmit("รับข้อมูลไม่ได้ ข้อความไม่ถูกต้องหรือพื้นที่จัดเก็บไม่พอ") }
            }
        }
        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            if (update.status == PayloadTransferUpdate.Status.FAILURE || update.status == PayloadTransferUpdate.Status.CANCELED) {
                transfers.remove(update.payloadId)?.let(attempts::remove)
                notices.tryEmit("การเชื่อมต่อขาด ข้อมูลยังอยู่ในคิวและจะลองใหม่")
            } else if (update.status == PayloadTransferUpdate.Status.SUCCESS) transfers.remove(update.payloadId)
        }
    }
    private val lifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(id: String, info: ConnectionInfo) {
            if (!running.value || !scope.isActive) { client.rejectConnection(id); return }
            connecting.add(id)
            sessionBindings.remove(id)
            info.rawAuthenticationToken?.takeIf { it.isNotEmpty() }?.let { sessionBindings[id] = fingerprint(it) }
            peers.update { list -> list.filterNot { it.id == id } + Peer(id, info.endpointName.take(48)) }
            // Opening Nearby opts into automatic connections; retain the link-bound chat proof.
            client.acceptConnection(id, payloads).addOnFailureListener {
                if (running.value) {
                    client.disconnectFromEndpoint(id)
                    clearPeer(id)
                    notices.tryEmit("เชื่อมต่อยังไม่สำเร็จ ระบบจะลองใหม่อัตโนมัติ")
                }
            }
        }
        override fun onConnectionResult(id: String, result: ConnectionResolution) {
            if (!running.value || !scope.isActive) { client.disconnectFromEndpoint(id); return }
            connecting.remove(id)
            if (result.status.isSuccess) {
                sessionBindings[id]?.let { direct.connected(id, it) }
                    ?: notices.tryEmit("ยืนยันอุปกรณ์สำหรับแชตไม่ได้ ลองเชื่อมต่อใหม่")
                peers.update { list -> list.map { if (it.id == id) it.copy(connected = true) else it } }
            } else {
                clearPeer(id)
            }
        }
        override fun onDisconnected(id: String) {
            clearPeer(id)
        }
    }
    private val discovery = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(id: String, info: DiscoveredEndpointInfo) {
            if (!running.value || info.serviceId != SERVICE) return
            discovered.add(id)
            requestPeer(id)
        }
        override fun onEndpointLost(id: String) { discovered.remove(id); retryAt.remove(id) }
    }
    private fun clearPeer(id: String) {
        direct.disconnected(id)
        sessionBindings.remove(id)
        connecting.remove(id)
        peers.update { list -> list.filterNot { it.id == id } }
        attempts.keys.filter { it.startsWith("$id/") }.forEach(attempts::remove)
        retryAt[id] = SystemClock.elapsedRealtime() + kotlin.random.Random.nextLong(3_000, 7_000)
    }
    private fun requestPeer(id: String) {
        if (!running.value || !scope.isActive || peers.value.any { it.id == id } ||
            SystemClock.elapsedRealtime() < (retryAt[id] ?: 0) || !connecting.add(id)) return
        client.requestConnection(localName, id, lifecycle).addOnFailureListener {
            // A simultaneous incoming request may already be in progress.
            if (running.value && peers.value.none { it.id == id }) clearPeer(id)
        }
    }
    suspend fun start() = lock.withLock {
        check(scope.isActive) { "บัญชีนี้ไม่ได้ใช้งานแล้ว กรุณาเปิดเครือข่ายจากบัญชีปัจจุบัน" }
        if (running.value) return@withLock
        localName = repo.dao.user()?.displayName?.takeIf { it.isNotBlank() } ?: "SOSAppPro"
        running.value = true
        try {
            client.startAdvertising(localName, SERVICE, lifecycle, AdvertisingOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build()).await()
            client.startDiscovery(SERVICE, discovery, DiscoveryOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build()).await()
            pump = scope.launch {
                var round = 0
                while (isActive) {
                    discovered.forEach(::requestPeer)
                    direct.flush()
                    try {
                        if (urgent || round++ % 5 == 0) { urgent = false; flush() }
                        presence?.refresh()
                        attempts.entries.removeIf { System.currentTimeMillis() - it.value > 60_000 }
                        for (packet in presence?.outgoing().orEmpty()) for (peer in peers.value.filter { it.connected }) {
                            val key = "presence/${peer.id}/${packet.body.nodeId}/${packet.body.revision}"
                            val now = System.currentTimeMillis()
                            if (now - (attempts[key] ?: 0) >= 15_000) {
                                client.sendPayload(peer.id, Payload.fromBytes(wireJson.encodeToString(packet).toByteArray(Charsets.UTF_8))).await()
                                attempts[key] = now
                            }
                        }
                        try { mesh?.processIncoming() }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { notices.tryEmit("แชตที่รับไว้ยังประมวลผลไม่สำเร็จ ข้อมูลยังอยู่ในคิว") }
                        try { mesh?.prepare(direct.nodes.value.values.toSet()) }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { notices.tryEmit("ยังเตรียมไฟล์แชตไม่สำเร็จ ตรวจสอบพื้นที่เก็บข้อมูล") }
                        if (mesh != null) for ((endpoint, node) in direct.nodes.value) {
                            for (packet in mesh.outgoing(node)) {
                                if (urgent) { urgent = false; flush() }
                                val key = "mesh/$endpoint/${packet.body.header.id}"
                                val now = System.currentTimeMillis()
                                if (now - (attempts[key] ?: 0) < 10_000) continue
                                client.sendPayload(endpoint, Payload.fromBytes(wireJson.encodeToString(packet).toByteArray(Charsets.UTF_8))).await()
                                attempts[key] = now
                            }
                        }
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { notices.tryEmit("ส่งต่อยังไม่สำเร็จ ระบบจะลองใหม่") }
                    delay(1_000)
                }
            }
        } catch (e: Exception) { stop(); throw e }
    }
    fun stop() {
        if (!running.value && pump == null) return
        direct.stop()
        running.value = false; pump?.cancel(); pump = null
        client.stopAdvertising(); client.stopDiscovery(); client.stopAllEndpoints()
        peers.value = emptyList(); attempts.clear(); transfers.clear(); connecting.clear(); sessionBindings.clear()
        discovered.clear(); retryAt.clear()
    }
    private suspend fun send(peer: String, packet: Packet, attempt: String? = null) {
        val payload = Payload.fromBytes(wireJson.encodeToString(packet).toByteArray(Charsets.UTF_8))
        if (attempt != null) transfers[payload.id] = attempt
        try { client.sendPayload(peer, payload).await() }
        catch (e: Exception) { transfers.remove(payload.id); attempt?.let(attempts::remove); throw e }
    }
    private suspend fun flush() {
        val now = System.currentTimeMillis()
        for (peer in peers.value.filter { it.connected }) for (message in repo.dao.relayCandidates(now, peer.id)) {
            val signed = message.signed()
            val attempt = key(peer.id, message.id, message.revision, signed.digest())
            if (now - (attempts[attempt] ?: 0) < 30_000) continue
            attempts[attempt] = now
            send(peer.id, Packet("SOS", signed, message.hops - 1), attempt)
        }
    }
    companion object { const val SERVICE = "com.sosapppro.mesh.v1" }
}
