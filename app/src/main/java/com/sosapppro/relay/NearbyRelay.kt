package com.sosapppro.relay

import android.content.Context
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.*
import com.sosapppro.data.SosRepository
import com.sosapppro.domain.*
import com.sosapppro.chat.DirectChatService
import com.sosapppro.chat.DirectChatLink
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.encodeToString
import java.util.concurrent.ConcurrentHashMap

data class Peer(val id: String, val name: String, val token: String = "", val connected: Boolean = false)
class NearbyRelay(context: Context, private val repo: SosRepository, private val scope: CoroutineScope,
    directChat: DirectChatService) {
    private val client = Nearby.getConnectionsClient(context)
    val running = MutableStateFlow(false)
    val peers = MutableStateFlow<List<Peer>>(emptyList())
    val notices = MutableSharedFlow<String>(extraBufferCapacity = 16)
    private val direct = DirectChatLink(directChat, { endpoint, encoded ->
        client.sendPayload(endpoint, Payload.fromBytes(encoded.toByteArray(Charsets.UTF_8))).await()
    })
    val chatNodes = direct.nodes
    private var pump: Job? = null
    private val lock = Mutex()
    private val attempts = ConcurrentHashMap<String, Long>()
    private val transfers = ConcurrentHashMap<Long, String>()
    private val connecting = ConcurrentHashMap.newKeySet<String>()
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
            if (!running.value) { client.rejectConnection(id); return }
            sessionBindings.remove(id)
            info.rawAuthenticationToken?.takeIf { it.isNotEmpty() }?.let { sessionBindings[id] = fingerprint(it) }
            peers.update { list -> list.filterNot { it.id == id } + Peer(id, info.endpointName.take(48), info.authenticationDigits) }
        }
        override fun onConnectionResult(id: String, result: ConnectionResolution) {
            if (!running.value || !scope.isActive) return
            connecting.remove(id)
            if (result.status.isSuccess) {
                sessionBindings[id]?.let { direct.connected(id, it) }
                    ?: notices.tryEmit("ยืนยันอุปกรณ์สำหรับแชตไม่ได้ ลองเชื่อมต่อใหม่")
                peers.update { list -> list.map { if (it.id == id) it.copy(connected = true) else it } }
            } else {
                direct.disconnected(id)
                sessionBindings.remove(id)
                peers.update { list -> list.filterNot { it.id == id } }
            }
        }
        override fun onDisconnected(id: String) {
            direct.disconnected(id)
            sessionBindings.remove(id)
            connecting.remove(id)
            peers.update { list -> list.filterNot { it.id == id } }
            attempts.keys.filter { it.startsWith("$id/") }.forEach(attempts::remove)
        }
    }
    private val discovery = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(id: String, info: DiscoveredEndpointInfo) {
            if (!running.value || !connecting.add(id)) return
            client.requestConnection(localName, id, lifecycle).addOnFailureListener {
                connecting.remove(id)
                notices.tryEmit("เชื่อมต่ออุปกรณ์ไม่ได้ ลองปิดแล้วเปิดเครือข่ายใกล้ตัวอีกครั้ง")
            }
        }
        override fun onEndpointLost(id: String) { connecting.remove(id) }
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
                    try { if (round++ % 5 == 0) flush() } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { notices.tryEmit("ส่งต่อยังไม่สำเร็จ ระบบจะลองใหม่") }
                    direct.flush()
                    delay(1_000)
                }
            }
        } catch (e: Exception) { stop(); throw e }
    }
    fun approve(id: String, accept: Boolean) {
        if (accept) client.acceptConnection(id, payloads).addOnFailureListener { notices.tryEmit("ยืนยันการเชื่อมต่อไม่สำเร็จ") }
        else { client.rejectConnection(id); sessionBindings.remove(id); peers.update { it.filterNot { peer -> peer.id == id } } }
    }
    fun stop() {
        if (!running.value && pump == null) return
        direct.stop()
        running.value = false; pump?.cancel(); pump = null
        client.stopAdvertising(); client.stopDiscovery(); client.stopAllEndpoints()
        peers.value = emptyList(); attempts.clear(); transfers.clear(); connecting.clear(); sessionBindings.clear()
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
