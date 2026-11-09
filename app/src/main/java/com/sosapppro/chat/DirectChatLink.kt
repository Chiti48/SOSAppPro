package com.sosapppro.chat

import com.sosapppro.domain.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Authenticates the device behind each transient Nearby endpoint before routing private messages. */
class DirectChatLink(private val chat: DirectChatService,
    private val transmit: suspend (String, String) -> Unit,
    private val now: () -> Long = { System.nanoTime() / 1_000_000 },
    private val meshEnabled: suspend (String) -> Boolean = { false },
    private val trace: com.sosapppro.relay.HopTraceService? = null) {
    private val challenges = ConcurrentHashMap<String, String>()
    private val bindings = ConcurrentHashMap<String, String>()
    private val attempts = ConcurrentHashMap<String, Long>()
    private data class Batch(val end: Long, val sentAt: Long)
    private val batches = ConcurrentHashMap<String, Batch>()
    private val batchLock = Mutex()
    val nodes = MutableStateFlow<Map<String, String>>(emptyMap())

    @Synchronized fun connected(endpoint: String, binding: String) {
        require(binding.matches(Regex("[0-9a-f]{64}")))
        disconnected(endpoint)
        bindings[endpoint] = binding
        challenges[endpoint] = UUID.randomUUID().toString()
    }
    @Synchronized fun disconnected(endpoint: String) {
        challenges.remove(endpoint)
        bindings.remove(endpoint)
        nodes.update { it - endpoint }
        attempts.keys.filter { it.startsWith("$endpoint/") }.forEach(attempts::remove)
        batches.keys.filter { it.startsWith("$endpoint/") }.forEach(batches::remove)
    }
    fun stop() { challenges.keys.toList().forEach(::disconnected) }

    suspend fun receive(endpoint: String, encoded: String): Boolean {
        val kind = wireJson.parseToJsonElement(encoded).jsonObject["kind"]?.jsonPrimitive?.content
        if (kind != "CHAT_HELLO" && kind != "CHAT_V1") return false
        val challenge = challenges[endpoint] ?: return true
        val binding = bindings[endpoint] ?: return true
        if (kind == "CHAT_HELLO") {
            val nonce = requireNotNull(wireJson.decodeFromString<Packet>(encoded).messageId)
            require(nonce.length == 36 && UUID.fromString(nonce).toString() == nonce)
            // Bind proof to this encrypted Nearby link: a relay cannot forward another link's proof.
            val proof = chat.proof(nonce, binding)
            if (challenges[endpoint] == challenge) transmit(endpoint, proof.encode())
            return true
        }
        val packet = wireJson.decodeFromString<DirectPacket>(encoded)
        require(packet.verify())
        if (packet.body.type == "PROOF") {
            require(packet.body.id == challenge && packet.body.text == binding && packet.body.sender != chat.nodeId)
            synchronized(this) {
                if (challenges[endpoint] == challenge) {
                    require(nodes.value[endpoint] == null || nodes.value[endpoint] == packet.body.sender)
                    nodes.update { it + (endpoint to packet.body.sender) }
                }
            }
        } else {
            val peer = nodes.value[endpoint] ?: return true // The durable sender queue retries after handshake.
            if (packet.body.type == "OFFSET") {
                require(packet.body.sender == peer && packet.body.recipient == chat.nodeId)
                val offset = wireJson.decodeFromString<DirectOffset>(packet.body.text).offset
                val key = "$endpoint/${packet.body.id}"
                val chunks = batchLock.withLock {
                    val previous = batches[key]
                    // Intermediate cumulative OFFSETs acknowledge durable bytes, not a new batch.
                    // A repeated offset after the timeout recovers a missing or reordered chunk.
                    if (previous != null && offset < previous.end && now() - previous.sentAt < 2_000) emptyList()
                    else {
                        val first = chat.nextChunk(packet, peer) ?: return@withLock emptyList()
                        val message = requireNotNull(chat.dao.message(packet.body.id))
                        val size = requireNotNull(message.media()).bytes
                        val result = mutableListOf(first)
                        var next = offset + DIRECT_CHUNK_BYTES
                        while (result.size < 4 && next < size) {
                            result += chat.chunk(message, next, DIRECT_CHUNK_BYTES)
                            next += DIRECT_CHUNK_BYTES
                        }
                        batches[key] = Batch(minOf(next, size), now())
                        attempts[key] = now()
                        result
                    }
                }
                for (chunk in chunks) {
                    if (challenges[endpoint] != challenge) break
                    transmit(endpoint, chunk.encode())
                }
                return true
            }
            val ack = chat.receive(packet, peer)
            if (packet.body.type == "MEDIA" || packet.body.type == "CHUNK")
                attempts["$endpoint/receive/${packet.body.id}"] = now()
            if (packet.body.type == "ACK" && chat.dao.message(packet.body.id)?.delivered == true) {
                attempts.remove("$endpoint/${packet.body.id}")
                batches.remove("$endpoint/${packet.body.id}")
            }
            if (ack != null && challenges[endpoint] == challenge) transmit(endpoint, ack.encode())
            if (packet.body.type == "MESSAGE" && ack?.body?.type == "ACK") trace?.safely {
                observed(packet.body.id, fingerprint(packet.encode().toByteArray()), packet.body.sender, packet.body.recipient, peer,
                    System.currentTimeMillis() + com.sosapppro.relay.TRACE_LIFETIME)
            }
        }
        return true
    }

    suspend fun flush() { challenges.keys.toList().forEach { flush(it) } }

    suspend fun flush(endpoint: String) {
        val challenge = challenges[endpoint] ?: return
        try {
            val peer = nodes.value[endpoint]
            if (peer == null) {
                val key = "$endpoint/hello"
                if (due(key, 5_000)) transmit(endpoint, wireJson.encodeToString(Packet("CHAT_HELLO", messageId = challenge)))
                return
            }
            val useMesh = meshEnabled(peer)
            for (message in chat.dao.pendingReads().filter { it.peerNodeId == peer }) {
                if (challenges[endpoint] != challenge || nodes.value[endpoint] != peer) return
                if (due("$endpoint/read/${message.id}", 10_000)) transmit(endpoint, chat.readReceipt(message).encode())
            }
            for (message in chat.dao.pending(peer)) {
                if (challenges[endpoint] != challenge || nodes.value[endpoint] != peer) return
                // A connected recipient can resume media at its durable offset.
                val media = message.media()
                if (useMesh && media == null) continue
                if (due("$endpoint/${message.id}", if (media != null) 3_000 else 10_000)) {
                    transmit(endpoint, message.payload)
                    if (media == null) trace?.safely {
                        val packet = wireJson.decodeFromString<DirectPacket>(message.payload)
                        if (packet.body.type == "MESSAGE" && com.sosapppro.location.decodeLocation(packet.body.text) == null) originate("TEXT", message.id, fingerprint(packet.encode().toByteArray()), peer,
                            System.currentTimeMillis() + com.sosapppro.relay.TRACE_LIFETIME)
                    }
                }
            }
            // Older Mesh-capable senders may need the receiver to request the next bytes.
            for (message in chat.dao.incompleteFiles(peer)) {
                if (challenges[endpoint] != challenge || nodes.value[endpoint] != peer) return
                if (due("$endpoint/receive/${message.id}", 3_000)) {
                    val reply = chat.receive(wireJson.decodeFromString<DirectPacket>(message.payload), peer)
                    if (reply != null && challenges[endpoint] == challenge) transmit(endpoint, reply.encode())
                }
            }
        } catch (_: TimeoutCancellationException) { /* Keep the durable queue for retry. */ }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { /* Keep the durable queue for retry. */ }
    }
    private fun due(key: String, interval: Long): Boolean {
        val time = now()
        val previous = attempts[key]
        if (previous != null && time - previous < interval) return false
        attempts[key] = time
        return true
    }
}
