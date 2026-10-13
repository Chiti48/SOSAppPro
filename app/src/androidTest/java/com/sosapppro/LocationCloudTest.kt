package com.sosapppro

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sosapppro.chat.*
import com.sosapppro.cloud.CloudBackend
import com.sosapppro.data.*
import com.sosapppro.location.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.UUID

class LocationCloudTest {
    @Test fun liveCoordinatesAndStopReachSecondCloudAccountAndOfflineQueueKeepsLatest() = runBlocking {
        assumeTrue(BuildConfig.CLOUD_MODE == "EMULATOR")
        val app = ApplicationProvider.getApplicationContext<SOSApplication>()
        val suffix = UUID.randomUUID().toString()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val aDb = Room.inMemoryDatabaseBuilder(app, SosDatabase::class.java).build()
        val bDb = Room.inMemoryDatabaseBuilder(app, SosDatabase::class.java).build()
        val ac = CloudBackend(app, "loc-a-$suffix"); val bc = CloudBackend(app, "loc-b-$suffix")
        val a = ChatService(app, aDb, ac, scope, false); val b = ChatService(app, bDb, bc, scope, false)
        try {
            val alice = ac.emailSignIn("loc-a-$suffix@test.invalid", "test-only-123", true)
            val bob = bc.emailSignIn("loc-b-$suffix@test.invalid", "test-only-123", true)
            SosRepository(aDb, DirectTestSigner()).apply { initialize(); bindCloud(alice) }
            SosRepository(bDb, DirectTestSigner()).apply { initialize(); bindCloud(bob) }
            val room = a.createRoom("Live location test"); b.joinRoom(room)
            val point = LocationPoint(UUID.randomUUID().toString(), 52.52, 13.4, 5f, System.currentTimeMillis(), live = true)
            a.send(room, point.encode(), null)
            a.send(room, point.copy(sequence = 2, latitude = 52.521).encode(), null)
            assertEquals(1, a.dao.pending(alice).size)
            assertTrue(a.flush())
            withContext(Dispatchers.Main) { b.retain("test") }
            withTimeout(10_000) { b.dao.messages(bob).first { list -> list.any { decodeLocation(it.text)?.sequence == 2L } } }
            a.send(room, point.copy(sequence = 3, active = false).encode(), null); assertTrue(a.flush())
            val received = withTimeout(10_000) { b.dao.messages(bob).first { list -> list.any { decodeLocation(it.text)?.sequence == 3L } } }
            val cards = collapseLocations(received, { it.text }, { it.senderUid })
            assertEquals(1, cards.size); assertFalse(decodeLocation(cards.single().text)!!.active)
        } finally {
            withContext(Dispatchers.Main) { b.release("test"); a.stop() }
            scope.cancel(); aDb.close(); bDb.close(); ac.signOut(); bc.signOut()
        }
    }
}
