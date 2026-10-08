package com.sosapppro.cloud

import android.content.Context
import androidx.work.*
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.firestore.FirebaseFirestoreException
import com.sosapppro.SOSApplication
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import java.util.concurrent.TimeUnit

data class SyncFailure(val retry: Boolean, val code: String)
fun classifySyncError(error: Throwable): SyncFailure = when (error) {
    is CloudNotConfigured -> SyncFailure(false, "NOT_CONFIGURED")
    is AccountRequired, is FirebaseAuthException -> SyncFailure(false, "AUTH_REQUIRED")
    is RevisionConflict -> SyncFailure(false, "REVISION_CONFLICT")
    is TimeoutCancellationException, is FirebaseNetworkException -> SyncFailure(true, "NETWORK")
    is FirebaseFirestoreException -> when (error.code) {
        FirebaseFirestoreException.Code.UNAVAILABLE, FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
        FirebaseFirestoreException.Code.ABORTED, FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED -> SyncFailure(true, "NETWORK")
        FirebaseFirestoreException.Code.UNAUTHENTICATED -> SyncFailure(false, "AUTH_REQUIRED")
        FirebaseFirestoreException.Code.PERMISSION_DENIED -> SyncFailure(false, "PERMISSION_DENIED")
        else -> SyncFailure(false, "CLOUD_REJECTED")
    }
    else -> SyncFailure(false, "LOCAL_OR_UNKNOWN")
}

class CloudSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val graph = (applicationContext as SOSApplication).graph
        val repo = graph.initialize().repository
        val user = repo.dao.user() ?: return Result.success()
        // Absence of credentials is a waiting state, not a spinning network retry.
        if (!graph.cloud.configured || user.cloudUid == null) return Result.success()
        var processed = 0
        while (processed < 500) {
        val batch = repo.dao.pending()
        if (batch.isEmpty()) return Result.success()
        for (entry in batch) {
            processed++
            val latestUser = repo.dao.user() ?: return Result.failure()
            val message = if (entry.type == "MESSAGE") repo.dao.message(entry.entityId) else null
            val revision = if (entry.type == "USER") latestUser.revision else message?.revision
            if (revision != entry.revision) continue
            try {
                withTimeout(30_000) { graph.cloud.upload(entry, latestUser, message) }
                repo.cloudAck(entry)
            } catch (error: Throwable) {
                if (error is CancellationException && error !is TimeoutCancellationException) throw error
                val failure = classifySyncError(error)
                repo.dao.failure(entry.key, entry.revision, if (failure.retry) "PENDING" else "BLOCKED", failure.code)
                if (failure.retry) return Result.retry()
                // Stop after profile rejection: child message writes require that device registration.
                if (entry.type == "USER") return Result.failure()
            }
        }
        }
        return if (repo.dao.pending().isEmpty()) Result.success() else Result.retry()
    }
}

class SyncScheduler(private val context: Context) {
    fun schedule() {
        val work = OneTimeWorkRequestBuilder<CloudSyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES).build()
        // APPEND_OR_REPLACE closes the enqueue-vs-running-worker race without cancelling in-flight ACKs.
        WorkManager.getInstance(context).enqueueUniqueWork("cloud-outbox", ExistingWorkPolicy.APPEND_OR_REPLACE, work)
    }
}
