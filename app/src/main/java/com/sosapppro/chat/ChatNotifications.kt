package com.sosapppro.chat

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.sosapppro.MainActivity
import com.sosapppro.domain.wireJson
import com.sosapppro.location.locationPreview

class ChatNotifications(private val context: Context, private val sessionId: String) {
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val prefix = "chat:$sessionId:"
    private val ledger = com.sosapppro.push.NotificationLedger(context, sessionId)

    init {
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "ข้อความแชต", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "ข้อความใหม่จากแชตออนไลน์และเครือข่ายใกล้ตัว"
            enableVibration(true)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        })
    }

    fun received(message: ChatMessageEntity) {
        if (message.senderUid == message.accountUid) return
        ledger.once("cloud:${message.id}") {
            show("cloud", message.roomId, message.senderName, message.text, message.fileName)
        }
    }

    fun received(message: DirectMessage) {
        if (message.mine || !message.delivered) return
        val sender = wireJson.decodeFromString<DirectPacket>(message.payload).body.name
        show("nearby", message.peerNodeId, sender, message.text, message.media()?.fileName.orEmpty())
    }

    private fun show(kind: String, conversation: String, sender: String, text: String, fileName: String): Boolean {
        if (!manager.areNotificationsEnabled() || manager.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) return false
        val preview = listOf(locationPreview(text), fileName.takeIf { it.isNotBlank() }?.let { "ไฟล์แนบ: $it" }.orEmpty())
            .filter { it.isNotBlank() }.joinToString("\n").ifBlank { "ข้อความใหม่" }
        val intent = Intent(context, MainActivity::class.java).setAction(ACTION_OPEN_CHAT)
            .setData(Uri.Builder().scheme("sosapp").authority("chat").appendPath(sessionId).appendPath(kind).appendPath(conversation).build())
            .putExtra(EXTRA_SESSION, sessionId).putExtra(EXTRA_KIND, kind).putExtra(EXTRA_CONVERSATION, conversation)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val open = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(context, CHANNEL)
            .setSmallIcon(com.sosapppro.R.drawable.ph_chat_circle)
            .setContentTitle("${sender.ifBlank { "ผู้ใช้" }} • ${if (kind == "nearby") "แชตใกล้ตัว" else "แชตออนไลน์"}")
            .setContentText(preview).setStyle(Notification.BigTextStyle().bigText(preview))
            .setCategory(Notification.CATEGORY_MESSAGE).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentIntent(open).setAutoCancel(true).setOnlyAlertOnce(false).build()
        return try { manager.notify("$prefix$kind:$conversation", 21, notification); true }
        catch (_: SecurityException) { false /* Receiving and ACK must still work after permission is revoked. */ }
    }

    fun clear() {
        manager.activeNotifications.filter { it.tag?.startsWith(prefix) == true }.forEach { manager.cancel(it.tag, it.id) }
    }

    companion object {
        const val CHANNEL = "received_chat"
        const val ACTION_OPEN_CHAT = "com.sosapppro.OPEN_CHAT"
        const val EXTRA_SESSION = "chat_session"
        const val EXTRA_KIND = "chat_kind"
        const val EXTRA_CONVERSATION = "chat_conversation"
    }
}
