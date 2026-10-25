package com.sosapppro.domain

import org.junit.Assert.*
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import java.util.UUID

class ProtocolTest {
    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
    private fun body() = SosBody(id = UUID.randomUUID().toString(), localUuid = UUID.randomUUID().toString(),
        originNodeId = fingerprint(keys.public.encoded), authorName = "ผู้ใช้", text = "ขอความช่วยเหลือ", revision = 1,
        createdAt = 1000, updatedAt = 1000, expiresAt = 1000 + DAY_MS, active = true)
    private fun sign(body: SosBody): SignedSos = SignedSos(body, Base64.getEncoder().encodeToString(keys.public.encoded),
        Base64.getEncoder().encodeToString(Signature.getInstance("SHA256withECDSA").run { initSign(keys.private); update(body.canonicalBytes()); sign() }))
    @Test fun signedPayloadSurvivesWireRoundTripAndRejectsTampering() {
        val signed = sign(body())
        val packet = Packet("SOS", signed, 2)
        val decoded = wireJson.decodeFromString<Packet>(wireJson.encodeToString(Packet.serializer(), packet))
        assertTrue(decoded.sos!!.verify())
        assertFalse(signed.copy(body = signed.body.copy(text = "forged")).verify())
        assertFalse(signed.copy(body = signed.body.copy(originNodeId = "a".repeat(64))).verify())
    }
    @Test fun duplicateOldRevisionAndOriginTakeoverAreRejected() {
        val old = body()
        assertFalse(acceptsUpdate(old, old))
        assertTrue(acceptsUpdate(old, old.copy(revision = 2)))
        assertFalse(acceptsUpdate(old.copy(revision = 3), old.copy(revision = 2)))
        assertFalse(acceptsUpdate(old, old.copy(revision = 2, originNodeId = "a".repeat(64))))
    }
    @Test fun cancellationAndDeletionAreMonotonic() {
        val canceled = body().copy(active = false, revision = 2)
        assertFalse(acceptsUpdate(canceled, canceled.copy(active = true, revision = 3)))
        val deleted = canceled.copy(deleted = true, revision = 3)
        assertTrue(acceptsUpdate(canceled, deleted))
        assertFalse(acceptsUpdate(deleted, deleted.copy(deleted = false, revision = 4)))
    }
    @Test fun rejectInvalidCoordinatesAndUnboundedTtl() {
        assertFalse(sign(body().copy(latitude = 91.0, longitude = 100.0, accuracy = 2f, capturedAt = 1000)).verify())
        assertFalse(sign(body().copy(latitude = 10.0)).verify())
        assertFalse(sign(body().copy(expiresAt = Long.MAX_VALUE)).verify())
        assertFalse(sign(body().copy(text = "x".repeat(241))).verify())
    }
    @Test fun retentionNeverDeletesActiveOrUnsyncedRecords() {
        val later = 10 * DAY_MS
        assertFalse(isCleanupEligible(true, false, 1, 1, 1000, later))
        assertFalse(isCleanupEligible(false, true, 1, 1, 1000, later))
        assertFalse(isCleanupEligible(false, false, 0, 1, 1000, later))
        assertTrue(isCleanupEligible(false, false, 1, 1, 1000, later))
    }
}
