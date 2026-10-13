package com.sosapppro.relay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.sosapppro.MainActivity
import com.sosapppro.domain.SosBody

class SosNotifications(private val context: Context, private val sessionId: String) {
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val prefix = "sos:$sessionId:"

    init {
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "คำขอความช่วยเหลือ SOS", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "แจ้งเมื่อได้รับ SOS ใหม่หรือข้อความขอความช่วยเหลือเปลี่ยน"
            enableVibration(true)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        })
    }

    fun received(previous: SosBody?, current: SosBody) {
        val tag = prefix + current.id
        if (!current.active || current.deleted) {
            manager.cancel(tag, 20)
            return
        }
        // Live coordinates may change often; only new incidents and changed text alert.
        if (previous != null && previous.active && previous.text == current.text) return
        if (!manager.areNotificationsEnabled()) return
        val intent = Intent(context, MainActivity::class.java).setAction(ACTION_OPEN_SOS)
            .setData(Uri.Builder().scheme("sosapp").authority("received").appendPath(sessionId).appendPath(current.id).build())
            .putExtra(EXTRA_SESSION, sessionId).putExtra(EXTRA_SOS, current.id)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val open = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle(if (previous == null) "SOS • ${current.authorName} ขอความช่วยเหลือ" else "SOS • ${current.authorName} อัปเดตคำขอ")
            .setContentText(current.text).setStyle(Notification.BigTextStyle().bigText(current.text))
            .setCategory(Notification.CATEGORY_ALARM).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentIntent(open).setAutoCancel(true)
            .setTimeoutAfter((current.expiresAt - System.currentTimeMillis()).coerceAtLeast(1))
            .build()
        try { manager.notify(tag, 20, notification) }
        catch (_: SecurityException) { /* Permission can be revoked while receiving; keep the SOS and ACK. */ }
    }

    fun clear() {
        manager.activeNotifications.filter { it.tag?.startsWith(prefix) == true }.forEach { manager.cancel(it.tag, it.id) }
    }

    companion object {
        const val CHANNEL = "received_sos"
        const val ACTION_OPEN_SOS = "com.sosapppro.OPEN_RECEIVED_SOS"
        const val EXTRA_SESSION = "sos_session"
        const val EXTRA_SOS = "sos_id"
    }
}
