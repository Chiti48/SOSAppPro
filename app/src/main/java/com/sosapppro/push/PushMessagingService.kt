package com.sosapppro.push

import android.content.Context
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.sosapppro.BuildConfig
import com.sosapppro.SOSApplication
import com.sosapppro.chat.ChatMessageEntity
import com.sosapppro.chat.ChatNotifications
import com.sosapppro.domain.SignedSos
import com.sosapppro.domain.wireJson
import androidx.work.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

/** Auth remains on the existing named Firebase app; FCM requires the default app. */
fun initializePush(context: Context) {
    if (BuildConfig.CLOUD_MODE != "CLOUD") return
    if (FirebaseApp.getApps(context).none { it.name == FirebaseApp.DEFAULT_APP_NAME }) {
        FirebaseApp.initializeApp(context, FirebaseOptions.Builder()
            .setProjectId(BuildConfig.FIREBASE_PROJECT_ID).setApplicationId(BuildConfig.FIREBASE_APP_ID)
            .setApiKey(BuildConfig.FIREBASE_API_KEY)
            .setGcmSenderId(BuildConfig.FIREBASE_APP_ID.split(':')[1]).build())
    }
}

class PushMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) { PushRegistration.schedule(this) }

    override fun onMessageReceived(message: RemoteMessage) {
        if (BuildConfig.CLOUD_MODE != "CLOUD") return
        // A durable expedited job survives FCM's short callback window and account locks.
        val input = Data.Builder()
        message.data.forEach { (key, value) -> input.putString(key, value) }
        WorkManager.getInstance(this).enqueue(OneTimeWorkRequestBuilder<PushReceiveWorker>()
            .setInputData(input.build()).setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST).build())
    }
}

class PushReceiveWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    // WorkManager uses a short foreground service for expedited work on Android 8–11.
    override suspend fun getForegroundInfo(): ForegroundInfo {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("push_processing", "รับข้อมูลแจ้งเตือน", NotificationManager.IMPORTANCE_LOW))
        return ForegroundInfo(31, Notification.Builder(applicationContext, "push_processing")
            .setSmallIcon(com.sosapppro.R.drawable.ph_broadcast).setContentTitle("กำลังรับข้อมูลแจ้งเตือน")
            .setOnlyAlertOnce(true).build())
    }

    override suspend fun doWork(): Result = try {
        val data = inputData.keyValueMap.mapNotNull { (key, value) -> (value as? String)?.let { key to it } }.toMap()
        withTimeout(30_000) { applyPush(applicationContext, data) }
        Result.success()
    } catch (_: TimeoutCancellationException) { Result.retry() }
    catch (e: CancellationException) { throw e }
    catch (e: IllegalArgumentException) { Result.failure() }
    catch (_: Exception) { Result.retry() }
}

/** Kept independent of the FCM transport so account isolation and replay can be tested. */
suspend fun applyPush(context: Context, data: Map<String, String>) {
    val graph = (context.applicationContext as SOSApplication).graph
    graph.initialize()
    graph.cloud.accountGate.withLock {
        val session = graph.session
        val uid = graph.cloud.auth?.currentUser?.uid ?: return@withLock
        if (session.ownerUid != uid || data["accountUid"] != uid) return@withLock
        when (data["kind"]) {
            "chat" -> {
                val id = data["messageId"] ?: return@withLock
                val room = data["roomId"] ?: return@withLock
                val sender = data["senderUid"] ?: return@withLock
                val at = data["serverAt"]?.toLongOrNull() ?: return@withLock
                if (id.isBlank() || room.isBlank() || sender == uid ||
                    at < System.currentTimeMillis() - 86_400_000L) return@withLock
                ChatNotifications(context, session.id).received(ChatMessageEntity(
                    accountUid = uid, id = id, roomId = room, senderUid = sender,
                    senderName = data["senderName"].orEmpty(), text = data["text"].orEmpty(),
                    createdAt = at, serverAt = at, fileName = data["fileName"].orEmpty(), state = "SYNCED"))
            }
            "sos" -> {
                val signed = wireJson.decodeFromString<SignedSos>(data["payload"] ?: return@withLock)
                // Push only updates a request this workspace already received via Nearby.
                val previous = session.repository.dao.message(signed.body.id) ?: return@withLock
                if (!previous.mine) session.repository.receive(signed, previous.hops)
            }
        }
    }
}
