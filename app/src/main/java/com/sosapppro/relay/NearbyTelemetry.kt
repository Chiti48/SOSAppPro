package com.sosapppro.relay

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.sosapppro.data.IdentitySigner
import com.sosapppro.domain.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

const val DEVICE_STATUS_LIFETIME = 90_000L
data class BatterySnapshot(val percent: Int = -1, val charging: Boolean = false)
fun readBattery(context: Context): BatterySnapshot {
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return BatterySnapshot()
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    return BatterySnapshot(if (level >= 0 && scale > 0) (100L * level / scale).toInt().coerceIn(0, 100) else -1,
        status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL)
}

@Serializable data class DeviceStatusBody(val nodeId: String, val name: String, val battery: Int,
    val charging: Boolean, val issuedAt: Long, val neighbors: List<String>)
@Serializable data class DeviceStatusPacket(val kind: String = "DEVICE_STATUS_V1", val body: DeviceStatusBody,
    val publicKey: String, val signature: String, val hops: Int = MAX_HOPS)
fun DeviceStatusBody.bytes() = ("SOSAppPro/device-status/v1\n" + wireJson.encodeToString(this)).toByteArray(Charsets.UTF_8)
fun DeviceStatusPacket.valid(now: Long): Boolean = runCatching {
    require(kind == "DEVICE_STATUS_V1" && hops in 0..MAX_HOPS)
    require(body.name.isNotBlank() && body.name.length <= 40 && body.battery in -1..100)
    require(body.issuedAt > 0 && body.issuedAt <= now + 5_000 && body.issuedAt > now - DEVICE_STATUS_LIFETIME)
    require(body.neighbors.size <= 16 && body.neighbors.distinct().size == body.neighbors.size)
    require(body.neighbors.all { it != body.nodeId && it.matches(Regex("[0-9a-f]{64}")) })
    require(verifyNodeSignature(body.nodeId, publicKey, signature, body.bytes()))
}.isSuccess

data class DeviceReport(val packet: DeviceStatusPacket, val viaNode: String?, val receivedAt: Long) {
    fun fresh(now: Long) = packet.body.issuedAt > now - DEVICE_STATUS_LIFETIME
}

/** Session-only diagnostics: forwarding never refreshes the owner's observation time. */
class NearbyTelemetry(private val signer: IdentitySigner, private val battery: () -> BatterySnapshot,
    private val now: () -> Long = System::currentTimeMillis) {
    val reports = MutableStateFlow<Map<String, DeviceReport>>(emptyMap())
    fun clear() { reports.value = emptyMap() }
    fun refresh(name: String, neighbors: Collection<String>) {
        val previous = reports.value[signer.nodeId]?.packet
        val peers = neighbors.distinct().filter { it != signer.nodeId }.sorted().take(16)
        val time = now()
        if (previous != null && previous.body.neighbors == peers && previous.body.name == name && time - previous.body.issuedAt in 0 until 15_000) return
        val power = battery()
        val body = DeviceStatusBody(signer.nodeId, name.take(40).ifBlank { "ผู้ใช้ชั่วคราว" }, power.percent, power.charging, time, peers)
        val packet = DeviceStatusPacket(body = body, publicKey = signer.encodedPublicKey, signature = signer.signBytes(body.bytes()))
        reports.update { it + (signer.nodeId to DeviceReport(packet, null, time)) }
    }
    fun receive(packet: DeviceStatusPacket, authenticatedPeer: String) {
        require(packet.valid(now()))
        if (packet.body.nodeId == signer.nodeId) return
        reports.update { old ->
            val previous = old[packet.body.nodeId]
            if (previous != null && (previous.packet.body.issuedAt > packet.body.issuedAt ||
                (previous.packet.body.issuedAt == packet.body.issuedAt &&
                    (previous.packet.body != packet.body || (previous.viaNode == packet.body.nodeId && authenticatedPeer != packet.body.nodeId))))) old
            else (old + (packet.body.nodeId to DeviceReport(packet, authenticatedPeer, now())))
                .entries.sortedByDescending { it.value.packet.body.issuedAt }.take(100).associate { it.toPair() }
        }
    }
    fun outgoing(peer: String) = reports.value.values.filter {
        it.packet.body.nodeId != peer && it.fresh(now()) && it.packet.hops > 0
    }.take(32).map { it.packet.copy(hops = it.packet.hops - 1) }
}
