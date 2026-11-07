package com.sosapppro

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.android.gms.common.api.Status
import com.google.android.gms.nearby.connection.*
import com.google.android.gms.tasks.Tasks
import com.sosapppro.chat.DirectChatService
import com.sosapppro.chat.DirectBody
import com.sosapppro.chat.DirectRoom
import com.sosapppro.chat.encode
import com.sosapppro.chat.signDirect
import com.sosapppro.data.*
import com.sosapppro.domain.*
import com.sosapppro.relay.NearbyRelay
import com.sosapppro.relay.ConnectionSearch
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
        val sentTo = CopyOnWriteArrayList<String>()
        val disconnected = CopyOnWriteArrayList<String>()
        var badEndpoint: String? = null
        var blockedEndpoint: String? = null
        val blockedCalls = java.util.concurrent.atomic.AtomicInteger()
        val discoveryStarts = java.util.concurrent.atomic.AtomicInteger()
        val advertisingStarts = java.util.concurrent.atomic.AtomicInteger()
        var advertisingTask: com.google.android.gms.tasks.Task<Void>? = null
        var failRequest = false
        var failAccept = false
        val client = Proxy.newProxyInstance(ConnectionsClient::class.java.classLoader, arrayOf(ConnectionsClient::class.java)) { _, method, args ->
            when (method.name) {
                "startAdvertising" -> {
                    lifecycle = args!![2] as ConnectionLifecycleCallback
                    advertisingStarts.incrementAndGet()
                    advertisingTask?.let { return@newProxyInstance it }
                }
                "startDiscovery" -> { discovery = args!![1] as EndpointDiscoveryCallback; discoveryStarts.incrementAndGet() }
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
                "disconnectFromEndpoint" -> disconnected += args!![0] as String
                "sendPayload" -> {
                    val endpoint = args!![0] as String
                    if (endpoint == blockedEndpoint) {
                        blockedCalls.incrementAndGet()
                        return@newProxyInstance com.google.android.gms.tasks.TaskCompletionSource<Void>().task
                    }
                    if (endpoint == badEndpoint) return@newProxyInstance Tasks.forException<Void>(IllegalStateException("broken peer"))
                    sentTo += endpoint
                    sent += (args[1] as Payload).asBytes()!!.toString(Charsets.UTF_8)
                }
            }
            if (method.returnType == Void.TYPE) null else Tasks.forResult<Void>(null)
        } as ConnectionsClient
    }

    private suspend fun prove(radio: Radio, info: ConnectionInfo, endpoint: String, remote: DirectTestSigner) {
        val encoded = withTimeout(3_000) {
            while (radio.sent.none { "CHAT_HELLO" in it }) delay(25)
            radio.sent.last { "CHAT_HELLO" in it }
        }
        val nonce = requireNotNull(wireJson.decodeFromString<Packet>(encoded).messageId)
        val proof = remote.signDirect(DirectBody("PROOF", nonce, remote.nodeId, "", "Phone",
            fingerprint(requireNotNull(info.rawAuthenticationToken)), System.currentTimeMillis()))
        radio.payloads.onPayloadReceived(endpoint, Payload.fromBytes(proof.encode().toByteArray()))
    }

    @Test fun repeatedTransferFailuresUpdateStatusWithoutPopupAndExpireAfterRecovery() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        val signer = DirectTestSigner(); val repo = SosRepository(db, signer)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO); val radio = Radio()
        val clock = java.util.concurrent.atomic.AtomicLong(100_000)
        val relay = NearbyRelay(context, repo, scope, DirectChatService(db, signer), radio.client,
            elapsed = { clock.get() })
        val notices = CopyOnWriteArrayList<com.sosapppro.relay.RelayNotice>()
        val collector = launch(start = CoroutineStart.UNDISPATCHED) { relay.notices.collect { notices += it } }
        try {
            repo.initialize(); relay.start()
            radio.lifecycle.onConnectionInitiated("peer", ConnectionInfo("Test", "1234", true))
            radio.lifecycle.onConnectionResult("peer", ConnectionResolution(Status.RESULT_SUCCESS))
            repeat(30) {
                radio.payloads.onPayloadTransferUpdate("peer", PayloadTransferUpdate.Builder()
                    .setPayloadId(it.toLong()).setStatus(PayloadTransferUpdate.Status.FAILURE).build())
            }
            yield()
            assertTrue(notices.isEmpty())
            assertEquals("ส่งข้อมูลสะดุด • เก็บคิวไว้และจะลองส่งใหม่", relay.status.value)
            clock.addAndGet(15_000)
            withTimeout(3_000) { while (relay.status.value.contains("ส่งข้อมูลสะดุด")) delay(25) }
            assertTrue(relay.running.value)
            relay.stop()
            assertEquals("ปิดเครือข่ายใกล้ตัว", relay.status.value)
            radio.payloads.onPayloadTransferUpdate("peer", PayloadTransferUpdate.Builder()
                .setPayloadId(100).setStatus(PayloadTransferUpdate.Status.FAILURE).build())
            assertEquals("ปิดเครือข่ายใกล้ตัว", relay.status.value)
        } finally { collector.cancelAndJoin(); relay.stop(); scope.coroutineContext[Job]?.cancelAndJoin(); db.close() }
    }

    @Test fun stalledPayloadDoesNotBlockDiscoverySosOrChatToAnotherPeer() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        val signer = DirectTestSigner(); val repo = SosRepository(db, signer)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO); val radio = Radio()
        val chat = DirectChatService(db, signer)
        val relay = NearbyRelay(context, repo, scope, chat, radio.client)
        try {
            repo.initialize(); relay.start()
            radio.blockedEndpoint = "slow"
            radio.lifecycle.onConnectionInitiated("slow", ConnectionInfo("Slow", "1234", true))
            radio.lifecycle.onConnectionResult("slow", ConnectionResolution(Status.RESULT_SUCCESS))
            // The chat handshake is already stuck when the user presses SOS.
            withTimeout(4_000) { while (radio.blockedCalls.get() == 0) delay(25) }
            val starts = radio.discoveryStarts.get()
            relay.requestDiscovery()
            withTimeout(3_000) { while (radio.discoveryStarts.get() == starts) delay(25) }
            radio.discovery.onEndpointFound("new", DiscoveredEndpointInfo(NearbyRelay.SERVICE, "New peer"))
            assertTrue(radio.requests.contains("new"))
            assertTrue(relay.peers.value.any { it.id == "slow" && it.connected })
            val info = ConnectionInfo("New peer", "5678", true)
            radio.lifecycle.onConnectionInitiated("new", info)
            radio.lifecycle.onConnectionResult("new", ConnectionResolution(Status.RESULT_SUCCESS))
            val sos = repo.saveSos("blocked-send-test", null)
            relay.requestSosFlush()
            withTimeout(3_000) { while (radio.sent.none { "blocked-send-test" in it }) delay(25) }
            assertEquals(0L, repo.dao.message(sos)!!.peerAckRevision)
            val remote = DirectTestSigner()
            chat.dao.saveRoom(DirectRoom(remote.nodeId, "Phone", 1))
            chat.send(remote.nodeId, "reply-while-peer-stalled")
            prove(radio, info, "new", remote)
            withTimeout(3_000) { while (radio.sent.none { "reply-while-peer-stalled" in it }) delay(25) }
        } finally { relay.stop(); scope.coroutineContext[Job]?.cancelAndJoin(); db.close() }
    }

    @Test fun reusedEndpointStillReceivesSosAndIgnoresPayloadsFromItsPreviousLink() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        val signer = DirectTestSigner(); val repo = SosRepository(db, signer)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO); val radio = Radio()
        val relay = NearbyRelay(context, repo, scope, DirectChatService(db, signer), radio.client)
        fun connect(token: String): ConnectionInfo {
            val info = ConnectionInfo("Phone", token, true)
            radio.lifecycle.onConnectionInitiated("peer", info)
            radio.lifecycle.onConnectionResult("peer", ConnectionResolution(Status.RESULT_SUCCESS))
            return info
        }
        try {
            repo.initialize()
            val id = repo.saveSos("reused-endpoint", null)
            val signed = repo.dao.message(id)!!.signed()
            relay.start(); connect("1234")
            val previous = radio.payloads
            withTimeout(4_000) { while (radio.sent.none { "reused-endpoint" in it }) delay(25) }
            val ack = Packet("ACK", messageId = id, revision = 1, digest = signed.digest())
            previous.onPayloadReceived("peer", Payload.fromBytes(wireJson.encodeToString(ack).toByteArray()))
            withTimeout(4_000) { while (repo.dao.message(id)!!.peerAckRevision != 1L) delay(25) }
            assertEquals(0, repo.dao.hasReceipt(id, 1, "peer"))

            radio.lifecycle.onDisconnected("peer")
            radio.sent.clear()
            val info = connect("5678")
            withTimeout(4_000) { while (radio.sent.none { "reused-endpoint" in it }) delay(25) }
            repo.saveSos("updated-incident", null)
            val update = repo.dao.message(id)!!.signed()
            relay.requestSosFlush()
            withTimeout(4_000) { while (radio.sent.none { "updated-incident" in it }) delay(25) }
            val bytes = wireJson.encodeToString(ack.copy(revision = 2, digest = update.digest())).toByteArray()
            previous.onPayloadReceived("peer", Payload.fromBytes(bytes))
            assertNull("A late ACK from the previous link must be ignored", withTimeoutOrNull(600) {
                while (repo.dao.message(id)!!.peerAckRevision != 2L) delay(25)
                true
            })
            radio.payloads.onPayloadReceived("peer", Payload.fromBytes(bytes))
            withTimeout(4_000) { while (repo.dao.message(id)!!.peerAckRevision != 2L) delay(25) }
            val remote = DirectTestSigner()
            prove(radio, info, "peer", remote)
            withTimeout(3_000) { while (relay.chatNodes.value["peer"] != remote.nodeId) delay(25) }
            relay.requestSosFlush()
            withTimeout(3_000) { while (repo.dao.hasReceipt(id, 2, remote.nodeId) == 0) delay(25) }
        } finally { relay.stop(); scope.coroutineContext[Job]?.cancelAndJoin(); db.close() }
    }

    @Test fun stoppingDuringStartupCannotStartDiscoveryAfterStop() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        val signer = DirectTestSigner(); val repo = SosRepository(db, signer)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO); val radio = Radio()
        val relay = NearbyRelay(context, repo, scope, DirectChatService(db, signer), radio.client)
        try {
            repo.initialize()
            val pending = com.google.android.gms.tasks.TaskCompletionSource<Void>()
            radio.advertisingTask = pending.task
            val starting = async { runCatching { relay.start() } }
            withTimeout(3_000) { while (radio.advertisingStarts.get() == 0) delay(25) }
            relay.stop()
            pending.setResult(null)
            starting.await()
            assertEquals(0, radio.discoveryStarts.get())
            assertFalse(relay.running.value)
            radio.advertisingTask = null
            relay.start()
            assertEquals(1, radio.discoveryStarts.get())
        } finally { relay.stop(); scope.coroutineContext[Job]?.cancelAndJoin(); db.close() }
    }

    @Test fun watchdogRecoversMissingCallbacksAndIgnoresPreviousSession() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        val signer = DirectTestSigner(); val repo = SosRepository(db, signer)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val radio = Radio(); val clock = java.util.concurrent.atomic.AtomicLong(100_000)
        val relay = NearbyRelay(context, repo, scope, DirectChatService(db, signer), radio.client,
            elapsed = { clock.get() + android.os.SystemClock.elapsedRealtime() })
        try {
            repo.initialize(); relay.start()
            radio.discovery.onEndpointFound("stuck", DiscoveredEndpointInfo(NearbyRelay.SERVICE, "Stuck"))
            clock.addAndGet(31_000)
            withTimeout(5_000) { while ("stuck" !in radio.disconnected) delay(50) }
            clock.addAndGet(10_000)
            // A new discovery window invalidates the old endpoint cache. Model rediscovery
            // only after that window starts, just as the Nearby SDK delivers it.
            withTimeout(5_000) { while (radio.discoveryStarts.get() < 2) delay(50) }
            radio.discovery.onEndpointFound("stuck", DiscoveredEndpointInfo(NearbyRelay.SERVICE, "Stuck"))
            withTimeout(10_000) { while (radio.requests.count { it == "stuck" } < 2) delay(50) }
            val oldLifecycle = radio.lifecycle; val oldDiscovery = radio.discovery
            relay.stop(); relay.start()
            radio.lifecycle.onConnectionInitiated("current", ConnectionInfo("Current", "1234", true))
            radio.lifecycle.onConnectionResult("current", ConnectionResolution(Status.RESULT_SUCCESS))
            oldLifecycle.onDisconnected("current")
            oldDiscovery.onEndpointFound("stale", DiscoveredEndpointInfo(NearbyRelay.SERVICE, "Old"))
            assertTrue(relay.peers.value.single().connected)
            radio.lifecycle.onConnectionResult("current", ConnectionResolution(Status.RESULT_SUCCESS))
            assertFalse("Duplicate success must preserve the active link", radio.disconnected.contains("current"))
            assertFalse(radio.requests.contains("stale"))
        } finally { relay.stop(); scope.coroutineContext[Job]?.cancelAndJoin(); db.close() }
    }

    @Test fun failedConnectionResultRetainsReasonAndRetries() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        val signer = DirectTestSigner(); val repo = SosRepository(db, signer)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val radio = Radio(); val clock = java.util.concurrent.atomic.AtomicLong(100_000)
        val relay = NearbyRelay(context, repo, scope, DirectChatService(db, signer), radio.client,
            elapsed = { clock.get() })
        try {
            repo.initialize(); relay.start()
            radio.discovery.onEndpointFound("peer", DiscoveredEndpointInfo(NearbyRelay.SERVICE, "Test"))
            radio.lifecycle.onConnectionInitiated("peer", ConnectionInfo("Test", "1234", true))
            radio.lifecycle.onConnectionResult("peer", ConnectionResolution(Status.RESULT_INTERNAL_ERROR))
            val peer = relay.peers.value.single()
            assertFalse(peer.connected)
            assertEquals(com.sosapppro.relay.PeerStage.RETRYING, peer.stage)
            assertTrue(peer.detail.contains("เชื่อมต่อไม่สำเร็จ"))
            clock.addAndGet(6_000)
            withTimeout(3_000) { while (radio.requests.size < 2) delay(25) }
            assertTrue(relay.running.value)
        } finally { relay.stop(); scope.coroutineContext[Job]?.cancelAndJoin(); db.close() }
    }

    @Test fun brokenPeerDoesNotPreventSosReachingHealthyPeer() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        val signer = DirectTestSigner(); val repo = SosRepository(db, signer)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO); val radio = Radio()
        val relay = NearbyRelay(context, repo, scope, DirectChatService(db, signer), radio.client)
        try {
            repo.initialize(); repo.saveSos("isolated-peer-test", null); relay.start()
            radio.badEndpoint = "bad"
            for (id in listOf("bad", "good")) {
                radio.lifecycle.onConnectionInitiated(id, ConnectionInfo(id, "1234", true))
                radio.lifecycle.onConnectionResult(id, ConnectionResolution(Status.RESULT_SUCCESS))
            }
            relay.requestSosFlush()
            withTimeout(6_000) { while ("good" !in radio.sentTo || radio.sent.none { it.contains("isolated-peer-test") }) delay(50) }
            assertTrue(radio.sent.any { it.contains("isolated-peer-test") })
            assertTrue(relay.running.value)
        } finally { relay.stop(); scope.coroutineContext[Job]?.cancelAndJoin(); db.close() }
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
            val discoveries = radio.discoveryStarts.get()
            relay.requestDiscovery()
            withTimeout(5_000) { while (radio.discoveryStarts.get() == discoveries) delay(50) }
            assertTrue("Manual discovery must not disconnect the current peer", relay.peers.value.single().connected)
            radio.payloads.onPayloadReceived("peer", Payload.fromBytes(encoded.toByteArray()))
            withTimeout(5_000) { while (repo.dao.message(body.id) == null || radio.sent.none { it.contains("ACK") }) delay(50) }
            assertEquals("Test request", repo.dao.message(body.id)!!.signed().body.text)
            val updated = remote.sign(body.copy(text = "Update before disconnect", revision = 2))
            val lastBytes = wireJson.encodeToString(Packet("SOS", updated, 7)).toByteArray()
            radio.payloads.onPayloadReceived("peer", Payload.fromBytes(lastBytes))
            radio.lifecycle.onDisconnected("peer")
            withTimeout(4_000) { while (repo.dao.message(body.id)!!.revision != 2L) delay(25) }
            relay.stop()
            radio.lifecycle.onConnectionInitiated("late", ConnectionInfo("Late peer", "1234", true))
            assertTrue(radio.rejected.contains("late"))
            assertTrue(relay.peers.value.isEmpty())
        } finally { relay.stop(); scope.coroutineContext[Job]?.cancelAndJoin(); db.close() }
    }

    @Test fun manualSearchWaitsForNewVerifiedLinkAndDoesNotSucceedOnAnExistingOne() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        val signer = DirectTestSigner()
        val repo = SosRepository(db, signer)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val radio = Radio()
        val clock = java.util.concurrent.atomic.AtomicLong(100_000)
        val relay = NearbyRelay(context, repo, scope, DirectChatService(db, signer), radio.client, elapsed = clock::get)
        suspend fun awaitPhase(phase: ConnectionSearch) = withTimeout(5_000) {
            while (relay.connectionSearch.value != phase) delay(25)
        }
        try {
            repo.initialize()
            assertTrue(relay.requestDiscovery())
            relay.cancelPendingDiscovery()
            assertTrue(relay.requestDiscovery())
            relay.start()
            awaitPhase(ConnectionSearch.SEARCHING)
            assertFalse(relay.requestDiscovery())
            radio.discovery.onEndpointFound("other", DiscoveredEndpointInfo("other.service", "Other"))
            assertTrue(radio.requests.isEmpty())
            val info = ConnectionInfo("Phone", "0655", true)
            radio.discovery.onEndpointFound("peer", DiscoveredEndpointInfo(NearbyRelay.SERVICE, "Phone"))
            radio.lifecycle.onConnectionInitiated("peer", info)
            radio.lifecycle.onConnectionResult("peer", ConnectionResolution(Status.RESULT_SUCCESS))
            withTimeout(5_000) { while (radio.sent.none { "CHAT_HELLO" in it }) delay(25) }
            assertEquals(ConnectionSearch.SEARCHING, relay.connectionSearch.value)
            val hello = wireJson.decodeFromString<Packet>(radio.sent.first { "CHAT_HELLO" in it })
            val remote = DirectTestSigner()
            val proof = remote.signDirect(DirectBody("PROOF", hello.messageId!!, remote.nodeId, "", "Phone",
                fingerprint(requireNotNull(info.rawAuthenticationToken)), System.currentTimeMillis()))
            radio.payloads.onPayloadReceived("peer", Payload.fromBytes(proof.encode().toByteArray()))
            awaitPhase(ConnectionSearch.CONNECTED)
            clock.addAndGet(2_000)
            awaitPhase(ConnectionSearch.IDLE)
            val previousScan = radio.discovery
            assertTrue(relay.requestDiscovery())
            awaitPhase(ConnectionSearch.SEARCHING)
            previousScan.onEndpointFound("stale", DiscoveredEndpointInfo(NearbyRelay.SERVICE, "Old scan"))
            assertFalse(radio.requests.contains("stale"))
            clock.addAndGet(30_000)
            awaitPhase(ConnectionSearch.NO_NEW_CONNECTION)
            assertEquals(remote.nodeId, relay.chatNodes.value["peer"])
            relay.stop()
            assertEquals(ConnectionSearch.IDLE, relay.connectionSearch.value)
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
