package com.sosapppro

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sosapppro.chat.*
import com.sosapppro.cloud.CloudBackend
import com.sosapppro.data.*
import com.sosapppro.domain.wireJson
import com.sosapppro.location.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class LocationFlowTest {
    @Test fun sosFixRevisionsReachReceiverAndNeverReopenClosedSos() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<SOSApplication>()
        val aDb = Room.inMemoryDatabaseBuilder(app, SosDatabase::class.java).build()
        val bDb = Room.inMemoryDatabaseBuilder(app, SosDatabase::class.java).build()
        try {
            val a = SosRepository(aDb, DirectTestSigner()); val b = SosRepository(bDb, DirectTestSigner())
            a.initialize(); b.initialize()
            val now = System.currentTimeMillis()
            val id = a.saveSos("test moving SOS", Fix(52.52, 13.4, 5f, now - 30_000))
            b.receive(a.dao.message(id)!!.signed(), 7)
            assertTrue(a.updateSosLocation(id, Fix(52.521, 13.401, 4f, now - 1000)))
            b.receive(a.dao.message(id)!!.signed(), 7)
            assertEquals(52.521, b.dao.message(id)!!.signed().body.latitude!!, .00001)
            assertEquals(2, a.dao.message(id)!!.revision.toInt())
            a.saveSos("edited while sharing", Fix(52.52, 13.4, 5f, now - 30_000))
            assertEquals(52.521, a.dao.message(id)!!.signed().body.latitude!!, .00001)
            a.cancelSos(id)
            assertFalse(a.updateSosLocation(id, Fix(52.522, 13.402, 4f, now)))
            assertFalse(a.dao.message(id)!!.active)
        } finally { aDb.close(); bDb.close() }
    }
    @Test fun nearbyCoalescesOfflineUpdatesAndStopWinsAfterOutOfOrderDelivery() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<SOSApplication>()
        val aDb = Room.inMemoryDatabaseBuilder(app, SosDatabase::class.java).build()
        val bDb = Room.inMemoryDatabaseBuilder(app, SosDatabase::class.java).build()
        try {
            val ak = DirectTestSigner(); val bk = DirectTestSigner()
            SosRepository(aDb, ak).initialize(); SosRepository(bDb, bk).initialize()
            val a = DirectChatService(aDb, ak); val b = DirectChatService(bDb, bk)
            a.dao.saveRoom(DirectRoom(b.nodeId, "B", 1))
            val point = LocationPoint(UUID.randomUUID().toString(), 52.52, 13.4, 5f, System.currentTimeMillis(), live = true)
            a.send(b.nodeId, "normal text")
            a.send(b.nodeId, point.encode())
            val early = a.dao.pending(b.nodeId).first { decodeLocation(it.text) != null }
            a.send(b.nodeId, point.copy(sequence = 2, latitude = 52.521).encode())
            a.send(b.nodeId, point.copy(sequence = 3, active = false).encode())
            val pending = a.dao.pending(b.nodeId)
            assertEquals(2, pending.size)
            val stopped = pending.first { decodeLocation(it.text) != null }
            b.receive(wireJson.decodeFromString<DirectPacket>(stopped.payload), a.nodeId)
            b.receive(wireJson.decodeFromString<DirectPacket>(early.payload), a.nodeId)
            val shown = collapseLocations(b.dao.messages(a.nodeId).first(), { it.text }, { it.peerNodeId })
            assertEquals(1, shown.size); assertFalse(decodeLocation(shown.single().text)!!.active)
        } finally { aDb.close(); bDb.close() }
    }
    @Test fun controllerRestoresSequenceAndStopQueuesFinalPointWithoutNeedingGpsOrNetwork() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<SOSApplication>()
        val namespace = "live-test-${UUID.randomUUID()}"
        val stores = AccountWorkspaces(app, namespace)
        val local = LocalSession(app, stores.legacyId, stores, CloudBackend(app, namespace))
        val target = ShareTarget("nearby", "b".repeat(64))
        val prefs = app.getSharedPreferences("live-location-${local.id}", android.content.Context.MODE_PRIVATE)
        try {
            local.repository.initialize(); local.directChat.dao.saveRoom(DirectRoom(target.id, "B", 1))
            prefs.edit().putString("target", wireJson.encodeToString(target)).commit()
            val controller = LiveLocationController(app, local)
            val now = System.currentTimeMillis()
            controller.publish(Fix(52.52, 13.4, 5f, now - 20_000))
            val resumed = LiveLocationController(app, local)
            resumed.publish(Fix(52.521, 13.401, 5f, now))
            assertEquals(2, decodeLocation(local.directChat.dao.pending(target.id).single().text)!!.sequence.toInt())
            resumed.stop()
            assertNull(resumed.target.value); assertNull(LiveLocationController(app, local).target.value)
            val final = decodeLocation(local.directChat.dao.pending(target.id).single().text)!!
            assertFalse(final.active); assertEquals(3, final.sequence.toInt())
        } finally { local.stop(); stores.close(); prefs.edit().clear().commit() }
    }
}
