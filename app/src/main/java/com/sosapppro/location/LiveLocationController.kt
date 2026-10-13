package com.sosapppro.location

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.sosapppro.LocalSession
import com.sosapppro.data.Fix
import com.sosapppro.domain.wireJson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.util.UUID

@Serializable data class ShareTarget(val kind: String, val id: String, val token: String = UUID.randomUUID().toString())

class LiveLocationController(private val context: Context, private val session: LocalSession) {
    private val prefs = context.getSharedPreferences("live-location-${session.id}", Context.MODE_PRIVATE)
    val target = MutableStateFlow(runCatching { wireJson.decodeFromString<ShareTarget>(prefs.getString("target", "")!!) }.getOrNull())
    val running = MutableStateFlow(false)
    val status = MutableStateFlow("")
    private val lock = Mutex()
    @Volatile private var stopping = false
    private var sequence = prefs.getLong("sequence", 0)
    private var last = runCatching { decodeLocation(prefs.getString("last", "")!!) }.getOrNull()

    fun start(kind: String, id: String) {
        check(!stopping) { "กำลังบันทึกการหยุดแชร์ กรุณารอสักครู่" }
        require(kind in setOf("sos", "cloud", "nearby") && id.isNotBlank())
        check(target.value == null || target.value?.let { it.kind == kind && it.id == id } == true) { "กรุณาหยุดแชร์ตำแหน่งเดิมก่อนเริ่มที่ห้องอื่น" }
        val next = target.value ?: ShareTarget(kind, id)
        if (target.value == null) { sequence = 0; last = null }
        val editor = prefs.edit().putString("target", wireJson.encodeToString(next)).putLong("sequence", sequence)
        if (last == null) editor.remove("last")
        check(editor.commit())
        target.value = next
        try { ContextCompat.startForegroundService(context, Intent(context, LiveLocationService::class.java).putExtra("workspace", session.id)) }
        catch (e: Exception) { status.value = "เริ่มแชร์ไม่ได้ ตรวจสิทธิ์และเปิดแอปไว้ขณะเริ่ม"; throw e }
    }
    suspend fun publish(fix: Fix) = lock.withLock {
        val share = target.value ?: return@withLock
        val now = System.currentTimeMillis()
        if (fix.capturedAt > now || now - fix.capturedAt > 60_000 || fix.capturedAt <= (last?.capturedAt ?: 0)) return@withLock
        if (last != null && now - last!!.capturedAt < 15_000) return@withLock
        val point = LocationPoint(share.token, fix.latitude, fix.longitude, fix.accuracy, fix.capturedAt, ++sequence, live = true)
        require(point.valid())
        check(prefs.edit().putLong("sequence", sequence).commit())
        // Finish the local enqueue and its checkpoint together even when stopping destroys the service.
        withContext(NonCancellable) {
            if (share.kind == "sos") {
                if (!session.repository.updateSosLocation(share.id, fix)) { stopLocked(); return@withContext }
            } else send(share, point)
            last = point
            check(prefs.edit().putLong("sequence", sequence).putString("last", point.encode()).commit())
            if (target.value == share) status.value = "บันทึกพิกัดล่าสุดแล้ว • การส่งขึ้นกับช่องทางของห้อง"
        }
    }
    private suspend fun send(share: ShareTarget, point: LocationPoint) {
        if (share.kind == "cloud") session.chat.send(share.id, point.encode(), null)
        else session.directChat.send(share.id, point.encode())
    }
    suspend fun stop() {
        stopping = true
        try {
            val share = clearTracking()
            withContext(NonCancellable) { lock.withLock { sendStopped(share) } }
        } finally { stopping = false }
    }
    private fun clearTracking(): ShareTarget? {
        val share = target.value
        // Clear durable consent before attempting delivery: a network failure must never keep tracking alive.
        try { check(prefs.edit().remove("target").commit()) }
        finally {
            target.value = null; running.value = false
            context.stopService(Intent(context, LiveLocationService::class.java))
        }
        status.value = "หยุดแชร์ตำแหน่งแล้ว"
        return share
    }
    private suspend fun stopLocked() { sendStopped(clearTracking()) }
    private suspend fun sendStopped(share: ShareTarget?) {
        if (share != null && share.kind != "sos") last?.let { send(share, it.copy(sequence = ++sequence, active = false)) }
    }
}
