package com.sosapppro

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.testing.TestListenableWorkerBuilder
import com.google.firebase.firestore.Source
import com.sosapppro.cloud.CloudSyncWorker
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/** Requires local Auth + Firestore emulators. No production Firebase project is contacted. */
@RunWith(AndroidJUnit4::class)
class EmulatorCloudTest {
    @Test fun authRoomOutboxWorkerAndServerReceiptsCompleteCrud() = runBlocking {
        assumeTrue(BuildConfig.CLOUD_MODE == "EMULATOR")
        val app = ApplicationProvider.getApplicationContext<SOSApplication>()
        val graph = app.graph
        graph.initialize()
        graph.repository.dao.activeSos()?.let { graph.repository.cancelSos(it.id) }
        graph.signOut()
        val repo = graph.repository
        val before = repo.initialize().localUuid
        val suffix = UUID.randomUUID().toString().take(8)
        graph.signIn { graph.cloud.emailSignIn("android-$suffix@example.test", "test-only-123", true) }
        val uid = graph.cloud.auth!!.currentUser!!.uid
        assertEquals(before, repo.dao.user()!!.localUuid)
        repo.saveProfile("Cloud test", false)
        val id = repo.saveSos("Offline saved SOS", null)
        assertEquals(0L, repo.dao.message(id)!!.cloudAckRevision)
        suspend fun sync() { TestListenableWorkerBuilder<CloudSyncWorker>(app).build().doWork() }
        sync()
        val device = graph.cloud.firestore!!.collection("users").document(uid).collection("devices").document(before)
        assertEquals("Cloud test", device.get(Source.SERVER).await().getString("displayName"))
        val msg = device.collection("messages").document(id)
        assertEquals(1L, msg.get(Source.SERVER).await().getLong("revision"))
        assertEquals(1L, repo.dao.message(id)!!.cloudAckRevision)
        assertNull(repo.dao.outbox("MESSAGE:$id"))
        repo.saveSos("Updated offline", null); sync()
        assertEquals(2L, msg.get(Source.SERVER).await().getLong("revision"))
        repo.cancelSos(id); repo.deleteSos(id); repo.deleteProfile(); sync()
        assertEquals(true, msg.get(Source.SERVER).await().getBoolean("deleted"))
        assertEquals(false, msg.get(Source.SERVER).await().getBoolean("active"))
        assertEquals(true, device.get(Source.SERVER).await().getBoolean("deleted"))
        assertTrue(repo.dao.pending().isEmpty())
        graph.signOut()
    }
}
