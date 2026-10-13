package com.sosapppro

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.android.gms.common.api.Status
import com.google.android.gms.nearby.connection.*
import com.google.android.gms.tasks.Tasks
import com.sosapppro.chat.DirectChatService
import com.sosapppro.data.*
import com.sosapppro.domain.*
import com.sosapppro.relay.NearbyRelay
import kotlinx.coroutines.*
import kotlinx.serialization.encodeToString
import org.junit.Assert.*
import org.junit.Test
import java.lang.reflect.Proxy
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

class NearbyAutoConnectTest {
    private class Radio {
        lateinit var lifecycle: ConnectionLifecycleCallback
        lateinit var discovery: EndpointDiscoveryCallback
        lateinit var payloads: PayloadCallback
        val requests = CopyOnWriteArrayList<String>()
        val accepted = CopyOnWriteArrayList<String>()
        val rejected = CopyOnWriteArrayList<String>()
        val sent = CopyOnWriteArrayList<String>()
        var failRequest = false
        var failAccept = false
        val client = Proxy.newProxyInstance(ConnectionsClient::class.java.classLoader, arrayOf(ConnectionsClient::class.java)) { _, method, args ->
            when (method.name) {
                "startAdvertising" -> lifecycle = args!![2] as ConnectionLifecycleCallback
                "startDiscovery" -> discovery = args!![1] as EndpointDiscoveryCallback
                "requestConnection" -> {
                    requests += args!![1] as String
                    if (failRequest) { failRequest = false; return@newProxyInstance Tasks.forException<Void>(IllegalStateException("radio unavailable")) }
                }
                "acceptConnection" -> {
                    accepted += args!![0] as String
                    payloads = args[1] as PayloadCallback
                    if (failAccept) { failAccept = false; return@newProxyInstance Tasks.forException<Void>(IllegalStateException("link lost")) }
                }
                "rejectConnection" -> rejected += args!![0] as String
                "sendPayload" -> sent += (args!![1] as Payload).asBytes()!!.toString(Charsets.UTF_8)
            }
            if (method.returnType == Void.TYPE) null else Tasks.forResult<Void>(null)
        } as ConnectionsClient
    }

    @Test fun connectsWithoutConfirmationReceivesSosAndRejectsAfterStop() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        val signer = DirectTestSigner()
        val repo = SosRepository(db, signer)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val radio = Radio()
        val relay = NearbyRelay(context, repo, scope, DirectChatService(db, signer), radio.client)
        try {
            repo.initialize(); relay.start()
            radio.discovery.onEndpointFound("peer", DiscoveredEndpointInfo(NearbyRelay.SERVICE, "Nearby test"))
            assertEquals(listOf("peer"), radio.requests.toList())
            radio.lifecycle.onConnectionInitiated("peer", ConnectionInfo("Nearby test", "0655", true))
            assertEquals(listOf("peer"), radio.accepted.toList())
            assertFalse(relay.peers.value.single().connected)
            val remote = DirectTestSigner()
            val time = System.currentTimeMillis()
            val body = SosBody(id = UUID.randomUUID().toString(), originNodeId = remote.nodeId,
                localUuid = UUID.randomUUID().toString(), authorName = "Synthetic sender", text = "Test request",
                revision = 1, createdAt = time, updatedAt = time, expiresAt = time + DAY_MS, active = true)
            val encoded = wireJson.encodeToString(Packet("SOS", remote.sign(body), 7))
            radio.payloads.onPayloadReceived("peer", Payload.fromBytes(encoded.toByteArray()))
            assertNull(repo.dao.message(body.id))
            radio.lifecycle.onConnectionResult("peer", ConnectionResolution(Status.RESULT_SUCCESS))
            assertTrue(relay.peers.value.single().connected)
            radio.payloads.onPayloadReceived("peer", Payload.fromBytes(encoded.toByteArray()))
            withTimeout(5_000) { while (repo.dao.message(body.id) == null || radio.sent.none { it.contains("ACK") }) delay(50) }
            assertEquals("Test request", repo.dao.message(body.id)!!.signed().body.text)
            relay.stop()
            radio.lifecycle.onConnectionInitiated("late", ConnectionInfo("Late peer", "1234", true))
            assertTrue(radio.rejected.contains("late"))
            assertTrue(relay.peers.value.isEmpty())
        } finally { relay.stop(); scope.coroutineContext[Job]?.cancelAndJoin(); db.close() }
    }

    @Test fun failedRequestAcceptAndDisconnectRetryWithoutTogglingNetwork() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        val signer = DirectTestSigner()
        val repo = SosRepository(db, signer)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val radio = Radio()
        val relay = NearbyRelay(context, repo, scope, DirectChatService(db, signer), radio.client)
        try {
            repo.initialize(); relay.start()
            radio.failRequest = true
            radio.discovery.onEndpointFound("peer", DiscoveredEndpointInfo(NearbyRelay.SERVICE, "Test"))
            withTimeout(10_000) { while (radio.requests.size < 2) delay(50) }
            radio.failAccept = true
            radio.lifecycle.onConnectionInitiated("peer", ConnectionInfo("Test", "0655", true))
            withTimeout(10_000) { while (radio.requests.size < 3) delay(50) }
            radio.lifecycle.onConnectionInitiated("peer", ConnectionInfo("Test", "0655", true))
            radio.lifecycle.onConnectionResult("peer", ConnectionResolution(Status.RESULT_SUCCESS))
            radio.lifecycle.onDisconnected("peer")
            withTimeout(10_000) { while (radio.requests.size < 4) delay(50) }
            assertTrue(relay.running.value)
            relay.stop()
            val count = radio.requests.size
            radio.discovery.onEndpointFound("peer", DiscoveredEndpointInfo(NearbyRelay.SERVICE, "Test"))
            delay(1_200)
            assertEquals(count, radio.requests.size)
        } finally { relay.stop(); scope.coroutineContext[Job]?.cancelAndJoin(); db.close() }
    }
}
