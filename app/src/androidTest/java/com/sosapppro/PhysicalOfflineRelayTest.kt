package com.sosapppro

import android.content.Context
import android.Manifest
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.sosapppro.chat.*
import com.sosapppro.data.*
import com.sosapppro.relay.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.UUID

/** Opt-in radio tests. A unique service ID isolates each run from the normal app network. */
class PhysicalOfflineRelayTest {
    @Test fun startStopAndDiscoverWithoutLocationPermission() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("offlineRole") == "single")
        val context = ApplicationProvider.getApplicationContext<Context>()
        require(android.os.Build.VERSION.SDK_INT >= 33)
        for (permission in listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            assertEquals(PackageManager.PERMISSION_DENIED, context.checkSelfPermission(permission))
        assertEquals("สิทธิ์เชื่อมต่อครบแล้ว", com.sosapppro.ui.DeviceStatus.read(context).permissions)
        val cm = context.getSystemService(ConnectivityManager::class.java)
        fun offline() = cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) != true
        assertTrue("An offline device is required", offline())
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        val db = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        val signer = DirectTestSigner()
        val repo = SosRepository(db, signer)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val relay = NearbyRelay(context, repo, scope, DirectChatService(db, signer),
            serviceId = "com.sosapppro.offline-test.${UUID.randomUUID()}")
        try {
            repo.initialize()
            repeat(2) {
                relay.start()
                assertTrue(relay.running.value)
                assertTrue(relay.requestDiscovery())
                withTimeout(10_000) { relay.connectionSearch.first { it == ConnectionSearch.SEARCHING } }
                relay.stop()
                assertFalse(relay.running.value)
            }
            assertTrue("Device went online during radio test", offline())
        } finally { relay.stop(); scope.coroutineContext[Job]?.cancelAndJoin(); db.close(); scenario.close() }
    }

    @Test fun offlineDiscoveryDeliveryAndReconnect() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        val role = args.getString("offlineRole")
        assumeTrue("Requires two prepared devices", role in listOf("sender", "receiver"))
        val run = requireNotNull(args.getString("offlineRun"))
        require(run.matches(Regex("[a-zA-Z0-9-]{1,40}")))
        val context = ApplicationProvider.getApplicationContext<Context>()
        fun assertOffline() {
            val cm = context.getSystemService(ConnectivityManager::class.java)
            assertFalse("Disconnect Internet but keep Wi-Fi/Bluetooth enabled",
                cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true)
        }
        assertOffline()
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        val db = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        val root = File(context.cacheDir, "physical-offline-${UUID.randomUUID()}").apply { mkdirs() }
        val signer = DirectTestSigner()
        val repo = SosRepository(db, signer)
        val chat = DirectChatService(db, signer, root)
        val identity = MeshIdentity.android("physical-offline-$run-$role")
        val presence = NearbyPresence(db, signer, { identity.publicKey })
        val mesh = MeshChatService(db, signer, identity, chat)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val relay = NearbyRelay(context, repo, scope, chat, presence = presence, mesh = mesh,
            serviceId = "com.sosapppro.offline-test.$run")
        val started = android.os.SystemClock.elapsedRealtime()
        suspend fun waitFor(label: String, condition: suspend () -> Boolean) {
            withTimeout(120_000) { while (!condition()) delay(100) }
            println("OFFLINE_EVIDENCE role=$role step=$label elapsedMs=${android.os.SystemClock.elapsedRealtime() - started}")
        }
        val bytes = ByteArray(262_157) { (it % 251).toByte() }
        try {
            repo.initialize(); repo.saveProfile("Offline test $role", true)
            relay.start()
            waitFor("authenticated-link") { relay.chatNodes.value.isNotEmpty() }
            if (role == "sender") {
                val peer = relay.chatNodes.value.values.single()
                val sos = repo.saveSos("TEST ONLY $run", null); relay.requestSosFlush()
                chat.dao.saveRoom(DirectRoom(peer, "Test receiver", System.currentTimeMillis()))
                chat.send(peer, "offline text $run")
                val file = File(root, "input.jpg").apply { writeBytes(bytes) }
                chat.send(peer, "offline file $run", ChatAttachment(file.path, "test.jpg", "image/jpeg", file.length()))
                waitFor("recipient-ack-text-and-file") { chat.dao.pending(peer).isEmpty() }
                waitFor("sos-durable-ack") { repo.dao.message(sos)!!.peerAckRevision == 1L }
                relay.stop(); delay(2_000); relay.start()
                waitFor("reconnected-authenticated-link") { peer in relay.chatNodes.value.values }
                chat.send(peer, "after reconnect $run")
                waitFor("recipient-ack-after-reconnect") { chat.dao.pending(peer).isEmpty() }
            } else {
                waitFor("received-sos-text-and-file") {
                    repo.dao.messageCount() == 1 && chat.dao.allMessages().first().count { it.delivered } == 2
                }
                val message = chat.dao.allMessages().first().single { it.media() != null }
                assertArrayEquals(bytes, chat.attachmentFile(message).readBytes())
                waitFor("received-after-reconnect") { chat.dao.allMessages().first().any { it.text == "after reconnect $run" } }
                assertEquals(3, chat.dao.count())
                delay(3_000) // Let the durable recipient ACK leave before shutting down the test network.
            }
            assertOffline()
        } finally {
            relay.stop(); scope.coroutineContext[Job]?.cancelAndJoin(); db.close(); root.deleteRecursively()
            java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry("physical-offline-$run-$role") }
            scenario.close()
        }
    }
}
