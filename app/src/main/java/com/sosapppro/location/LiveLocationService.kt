package com.sosapppro.location

import android.annotation.SuppressLint
import android.app.*
import android.content.Intent
import android.location.*
import android.os.*
import com.sosapppro.SOSApplication
import com.sosapppro.MainActivity
import com.sosapppro.LocalSession
import com.sosapppro.data.Fix
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel

class LiveLocationService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val fixes = Channel<Fix>(Channel.CONFLATED)
    private var session: LocalSession? = null
    private var started = false
    private val gps by lazy { getSystemService(LocationManager::class.java) }
    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            if (location.hasAccuracy()) fixes.trySend(Fix(location.latitude, location.longitude, location.accuracy, location.time))
        }
        override fun onProviderDisabled(provider: String) { session?.liveLocation?.status?.value = "GPS ปิดอยู่ • พิกัดปลายทางอาจล้าสมัย" }
        override fun onProviderEnabled(provider: String) {}
        @Deprecated("Legacy") override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    }
    override fun onBind(intent: Intent?): IBinder? = null
    @SuppressLint("MissingPermission")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") {
            val current = session ?: (application as SOSApplication).graph.session
            current.scope.launch { runCatching { current.liveLocation.stop() } }
            return START_NOT_STICKY
        }
        try {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel("live_location", "แชร์ตำแหน่งสด", NotificationManager.IMPORTANCE_LOW))
            val stop = PendingIntent.getService(this, 30, Intent(this, LiveLocationService::class.java).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE)
            val open = PendingIntent.getActivity(this, 31, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            val notification = Notification.Builder(this, "live_location").setSmallIcon(com.sosapppro.R.drawable.ph_map_pin)
                .setContentTitle("SOSAppPro • กำลังแชร์ตำแหน่งสด")
                .setContentText("ยังแชร์ตำแหน่งเมื่อปิดหน้าจอ แตะ “หยุดแชร์” เพื่อจบการแชร์")
                .setContentIntent(open).setOngoing(true).addAction(Notification.Action.Builder(null, "หยุดแชร์", stop).build()).build()
            if (Build.VERSION.SDK_INT >= 29) startForeground(30, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            else startForeground(30, notification)
            if (started) return START_REDELIVER_INTENT
            started = true
            scope.launch {
                try {
                    val graph = (application as SOSApplication).graph
                    val selected = withContext(Dispatchers.IO) { graph.initialize() }
                    check(selected.id == intent?.getStringExtra("workspace") && selected.liveLocation.target.value != null)
                    session = selected
                    selected.liveLocation.running.value = true
                    selected.liveLocation.status.value = "กำลังรอพิกัด GPS • แชร์ต่อเมื่อดับจอ"
                    gps.requestLocationUpdates(LocationManager.GPS_PROVIDER, 15_000L, 0f, listener, Looper.getMainLooper())
                    for (fix in fixes) {
                        if (graph.session !== selected) { stopSelf(); break }
                        try { withContext(Dispatchers.IO) { selected.liveLocation.publish(fix) }; graph.scheduler.schedule() }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { selected.liveLocation.status.value = "ยังส่งตำแหน่งไม่ได้ • ตรวจเครือข่าย สิทธิ์ และพื้นที่ในเครื่อง" }
                    }
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { session?.liveLocation?.status?.value = "เริ่ม GPS ไม่สำเร็จ • ตรวจสิทธิ์ตำแหน่งและเปิด GPS"; stopSelf() }
            }
        } catch (_: Exception) { stopSelf() }
        return START_REDELIVER_INTENT
    }
    override fun onDestroy() {
        runCatching { gps.removeUpdates(listener) }
        session?.liveLocation?.running?.value = false
        fixes.close(); scope.cancel(); super.onDestroy()
    }
}
