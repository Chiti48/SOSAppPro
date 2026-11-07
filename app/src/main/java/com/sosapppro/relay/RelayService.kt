package com.sosapppro.relay

import android.app.*
import android.content.Intent
import android.os.IBinder
import com.sosapppro.SOSApplication
import com.sosapppro.MainActivity
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.withLock

class RelayService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var activeRelay: NearbyRelay? = null
    private val relay get() = activeRelay ?: (application as SOSApplication).graph.relay
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") { stopSelf(); return START_NOT_STICKY }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("relay", "เครือข่ายใกล้ตัว", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, RelayService::class.java).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE)
        try {
            startForeground(10, Notification.Builder(this, "relay").setContentTitle("SOSAppPro • เปิดเครือข่ายใกล้ตัว")
                .setContentText("กำลังค้นหาเครื่องใกล้ตัว • ตรวจการเชื่อมต่อในแอป")
                .setSmallIcon(com.sosapppro.R.drawable.ph_broadcast).setContentIntent(open).setOngoing(true)
                .addAction(Notification.Action.Builder(null, "หยุดเชื่อมต่อ", stop).build()).build())
            scope.launch {
                try {
                    val graph = (application as SOSApplication).graph
                    withContext(Dispatchers.IO) { graph.initialize() }
                    graph.cloud.accountGate.withLock {
                        activeRelay = graph.session.relay
                        relay.start()
                    }
                } catch (_: Exception) {
                    currentCoroutineContext().ensureActive()
                    relay.cancelPendingDiscovery()
                    relay.notices.emit(RelayNotice("เปิดเครือข่ายไม่ได้ • ตรวจสอบ Bluetooth, Wi-Fi และสิทธิ์แอป", requiresAction = true))
                    stopSelf()
                }
            }
        } catch (_: Exception) {
            relay.cancelPendingDiscovery()
            relay.notices.tryEmit(RelayNotice("เปิดบริการส่งต่อไม่ได้ • ตรวจสอบสิทธิ์แอป", requiresAction = true))
            stopSelf()
        }
        return START_STICKY
    }
    override fun onDestroy() { activeRelay?.stop(); scope.cancel(); super.onDestroy() }
}
