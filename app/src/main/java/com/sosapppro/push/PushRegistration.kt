package com.sosapppro.push

import android.content.Context
import androidx.work.*
import com.google.firebase.firestore.FieldValue
import com.google.firebase.messaging.FirebaseMessaging
import com.sosapppro.BuildConfig
import com.sosapppro.SOSApplication
import com.sosapppro.domain.canonicalBytes
import com.sosapppro.domain.fingerprint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.util.concurrent.TimeUnit

class PushRegistration(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (BuildConfig.CLOUD_MODE != "CLOUD") return Result.success()
        val graph = (applicationContext as SOSApplication).graph
        graph.initialize()
        return try {
            withTimeout(45_000) {
                graph.cloud.accountGate.withLock {
                    val uid = graph.cloud.auth?.currentUser?.uid ?: return@withLock
                    val session = graph.session
                    if (session.ownerUid != uid) return@withLock
                    val messaging = FirebaseMessaging.getInstance()
                    messaging.isAutoInitEnabled = true
                    val token = messaging.token.await()
                    val db = requireNotNull(graph.cloud.firestore)
                    val prefs = applicationContext.getSharedPreferences("push-registration", Context.MODE_PRIVATE)
                    val hash = fingerprint(token.toByteArray())
                    // One active account per installation. Server rules also isolate each account's tokens.
                    val tokens = db.collection("users").document(uid).collection("pushTokens")
                    val oldHash = prefs.getString("token-$uid", null)
                    if (oldHash != null && oldHash != hash) tokens.document(oldHash).delete().await()
                    tokens.document(hash).set(mapOf("token" to token, "updatedAt" to FieldValue.serverTimestamp())).await()
                    prefs.edit().putString("token-$uid", hash).apply()
                    for (message in session.repository.dao.pushSubscriptions(System.currentTimeMillis())) {
                        val subscriptionKey = "subscribed-$uid-${message.id}"
                        if (prefs.getBoolean(subscriptionKey, false)) continue
                        val signed = message.signed()
                        db.collection("sosPushSubscriptions").document(message.id).collection("subscribers").document(uid)
                            .set(mapOf("body" to signed.body.canonicalBytes().toString(Charsets.UTF_8),
                                "publicKey" to signed.publicKey, "signature" to signed.signature,
                                "updatedAt" to FieldValue.serverTimestamp())).await()
                        prefs.edit().putBoolean(subscriptionKey, true).apply()
                    }
                }
            }
            Result.success()
        } catch (_: TimeoutCancellationException) { Result.retry() }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { Result.retry() }
    }

    companion object {
        fun schedule(context: Context) {
            if (BuildConfig.CLOUD_MODE != "CLOUD") return
            val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            val manager = WorkManager.getInstance(context)
            manager.enqueueUniqueWork("push-registration", ExistingWorkPolicy.APPEND_OR_REPLACE,
                OneTimeWorkRequestBuilder<PushRegistration>().setConstraints(constraints)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build())
            manager.enqueueUniquePeriodicWork("push-registration-refresh", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<PushRegistration>(12, TimeUnit.HOURS).setConstraints(constraints).build())
        }
    }
}
