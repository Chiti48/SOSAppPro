# โค้ด Unit Test ของ SOSAppPro

สำเนาจาก app/src/test/java สำหรับการรันทดสอบรอบนี้ อ่านคู่กับผลใน CASE-RESULTS.md

## app\src\test\java\com\sosapppro\ConnectionRecoveryTest.kt  ```kotlin package com.sosapppro

import com.sosapppro.relay.ConnectionRecovery
import org.junit.Assert.*
import org.junit.Test

class ConnectionRecoveryTest {
    @Test fun missingCallbackTimesOutAndRetriesWithBoundedBackoff() {
        var time = 0L
        val recovery = ConnectionRecovery({ time }, { 0 })
        assertTrue(recovery.begin("peer"))
        assertFalse(recovery.begin("peer"))
        time = 29_999; assertTrue(recovery.timedOut().isEmpty())
        time++; assertEquals(listOf("peer"), recovery.timedOut())
        recovery.failed("peer")
        assertFalse(recovery.begin("peer"))
        time += 3_000; assertTrue(recovery.begin("peer"))
        recovery.failed("peer")
        time += 5_999; assertFalse(recovery.begin("peer"))
        time++; assertTrue(recovery.begin("peer"))
        repeat(10) { recovery.failed("peer"); time += 30_000; assertTrue(recovery.begin("peer")) }
    }
    @Test fun successResetsBackoffAndPeersAreIndependent() {
        var time = 100L
        val recovery = ConnectionRecovery({ time }, { 500 })
        recovery.begin("a"); recovery.failed("a")
        assertTrue(recovery.begin("b"))
        recovery.connected("a")
        assertTrue(recovery.begin("a"))
        recovery.failed("a"); time += 3_500
        assertTrue(recovery.begin("a"))
        recovery.clear(); assertTrue(recovery.timedOut().isEmpty())
        assertTrue(recovery.begin("a"))
    }
    @Test fun repeatedIncomingCallbacksDoNotExtendDeadline() {
        var time = 0L
        val recovery = ConnectionRecovery({ time })
        recovery.initiated("a"); time = 29_000; recovery.initiated("a")
        time = 30_000; assertEquals(listOf("a"), recovery.timedOut())
        recovery.forget("a"); assertTrue(recovery.timedOut().isEmpty())
    }
}
 ``` 
## app\src\test\java\com\sosapppro\domain\ChatInvitesTest.kt  ```kotlin package com.sosapppro.domain

import com.sosapppro.chat.parseChatInvite
import org.junit.Assert.*
import org.junit.Test

class ChatInvitesTest {
    private val id = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa"
    @Test fun acceptsCodesAndSharedTextWithoutTruncating() {
        assertEquals(id, parseChatInvite(id.uppercase()))
        assertEquals(id, parseChatInvite("เข้าร่วม SOSAppPro\n$id\nรหัสเชิญสำหรับคุณ"))
        assertEquals(id, parseChatInvite("sosapppro://chat/$id"))
        assertEquals(id, parseChatInvite("\u200B$id\uFEFF"))
    }
    @Test fun refusesAmbiguousOrInvalidInvitations() {
        for (invalid in listOf("", "123456", "x", "$id $id", "a$id", id.dropLast(1)))
            assertTrue(invalid, runCatching { parseChatInvite(invalid) }.isFailure)
    }
}
 ``` 
## app\src\test\java\com\sosapppro\domain\LocationPointTest.kt  ```kotlin package com.sosapppro.domain

import com.sosapppro.location.*
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class LocationPointTest {
    private val base = LocationPoint(UUID.randomUUID().toString(), 52.52, 13.4, 5f, 100_000, live = true)
    @Test fun payloadValidationFreshnessAndLegacyLinks() {
        assertEquals(base, decodeLocation(base.encode()))
        assertFalse(base.stale(150_000)); assertTrue(base.stale(200_001)); assertTrue(base.stale(1))
        assertFalse(base.copy(latitude = 91.0).valid()); assertFalse(base.copy(longitude = Double.NaN).valid())
        assertFalse(base.copy(accuracy = -1f).valid()); assertFalse(base.copy(session = "not-id").valid())
        assertFalse(base.copy(sequence = 0).valid())
        assertNull(decodeLocation(base.encode().replace(base.prefix(), "SOSLOC1|${UUID.randomUUID()}|")))
        val legacy = legacyLocation("📍 https://maps.google.com/?q=52.52,13.4", "old", 100)!!
        assertFalse(legacy.live); assertEquals(52.52, legacy.latitude, 0.0001)
    }
    @Test fun latePacketsCannotReviveStoppedShareAndDifferentSendersStaySeparate() {
        data class Row(val sender: String, val text: String)
        val rows = listOf(Row("alice", base.copy(sequence = 3, active = false).encode()),
            Row("alice", base.copy(sequence = 2).encode()), Row("bob", base.copy(sequence = 1).encode()), Row("alice", "hello"))
        val result = collapseLocations(rows, { it.text }, { it.sender })
        assertEquals(3, result.size)
        assertFalse(decodeLocation(result.first().text)!!.active)
        assertTrue(result.any { it.sender == "bob" })
    }
}
 ``` 
## app\src\test\java\com\sosapppro\domain\ProtocolTest.kt  ```kotlin package com.sosapppro.domain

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
 ``` 
## app\src\test\java\com\sosapppro\ui\RescueModelsTest.kt  ```kotlin package com.sosapppro.ui

import com.sosapppro.data.*
import org.junit.Assert.*
import org.junit.Test

class RescueModelsTest {
    private val request = MessageEntity("id", "sender", 1, "", false, true, false, 1, 1, 100, 7)
    @Test fun waitingExcludesExpiredClosedOwnedAndDeletedRequests() {
        assertTrue(rescueMatches(request, RescueStage.NEW, RescueFilter.NEW, 99))
        for (item in listOf(request.copy(active = false), request.copy(mine = true), request.copy(deleted = true))) {
            assertFalse(rescueMatches(item, RescueStage.NEW, RescueFilter.NEW, 99))
        }
        assertFalse(rescueMatches(request, RescueStage.NEW, RescueFilter.NEW, 100))
        assertTrue(rescueMatches(request, RescueStage.NEW, RescueFilter.STALE, 100))
        assertFalse(rescueMatches(request, RescueStage.ACCEPTED, RescueFilter.NEW, 99))
    }
    @Test fun assignedWorkStaysFindableAfterRequestExpires() {
        assertTrue(rescueMatches(request, RescueStage.HELPING, RescueFilter.HELPING, 101))
        assertTrue(rescueMatches(request, RescueStage.HELPING, RescueFilter.STALE, 101))
        assertTrue(rescueMatches(request, RescueStage.DONE, RescueFilter.DONE, 101))
        assertFalse(rescueMatches(request, RescueStage.DONE, RescueFilter.NEW, 99))
    }
    @Test fun distanceRequiresRecentOwnFixAndCoordinates() {
        val fix = Fix(0.0, 0.0, 5f, 100)
        assertEquals(0.0, rescueDistanceKm(fix, 0.0, 0.0, 100)!!, 0.001)
        assertEquals(111.195, rescueDistanceKm(fix, 1.0, 0.0, 100)!!, 0.01)
        assertNull(rescueDistanceKm(fix, 1.0, 0.0, 300101))
        assertNull(rescueDistanceKm(fix, 1.0, 0.0, 99))
        assertNull(rescueDistanceKm(fix, null, 0.0, 100))
        assertNull(rescueDistanceKm(null, 1.0, 0.0, 100))
    }
}
 ``` 
## app\src\test\java\com\sosapppro\ui\SosStatusTest.kt  ```kotlin package com.sosapppro.ui

import com.sosapppro.data.MessageEntity
import org.junit.Assert.*
import org.junit.Test

class SosStatusTest {
    private val request = MessageEntity("sos", "sender", 1, "", false, true, false, 1, 1, 100, 7)

    @Test fun disconnectKeepsRequestButDoesNotClaimCurrentStatus() {
        assertEquals(SosStatus.ACTIVE, request.displayStatus(50, setOf("sender", "other")))
        assertEquals(SosStatus.UNCONFIRMED, request.displayStatus(50, setOf("other")))
        assertEquals(SosStatus.UNCONFIRMED, request.displayStatus(50, emptySet()))
        assertTrue(request.active)
        assertTrue(request.isCurrentRequest(50))
        assertEquals(SosStatus.ACTIVE, request.displayStatus(50, setOf("sender")))
    }

    @Test fun expiryOverridesConnectionAndActiveFlagAtExactBoundary() {
        for (connected in listOf(emptySet(), setOf("sender"))) {
            assertEquals(SosStatus.EXPIRED, request.displayStatus(100, connected))
            assertEquals(SosStatus.EXPIRED, request.displayStatus(101, connected))
        }
        assertTrue(request.isCurrentRequest(99))
        assertFalse(request.isCurrentRequest(100))
        assertFalse(request.isCurrentRequest(101))
    }

    @Test fun closedAndDeletedRequestsNeverAppearCurrentEvenAfterExpiry() {
        for (message in listOf(request.copy(active = false), request.copy(deleted = true))) {
            for (now in listOf(50L, 100L)) {
                assertEquals(SosStatus.CLOSED, message.displayStatus(now, setOf("sender")))
                assertFalse(message.isCurrentRequest(now))
            }
        }
    }

    @Test fun ownedRequestStaysOpenOfflineAndCanBeRenewedAfterExpiry() {
        val owned = request.copy(mine = true)
        assertEquals(SosStatus.ACTIVE, owned.displayStatus(50, emptySet()))
        assertEquals(SosStatus.EXPIRED, owned.displayStatus(100, emptySet()))
        assertTrue(owned.active)
        assertEquals(SosStatus.ACTIVE, owned.copy(expiresAt = 200).displayStatus(100, emptySet()))
    }

    @Test fun freshRevisionCanReplaceExpiredStatusWithoutDeletingHistory() {
        assertEquals(SosStatus.EXPIRED, request.displayStatus(100, emptySet()))
        val updated = request.copy(revision = 2, updatedAt = 100, expiresAt = 200)
        assertTrue(updated.isCurrentRequest(100))
        assertEquals(SosStatus.UNCONFIRMED, updated.displayStatus(100, emptySet()))
        assertEquals(SosStatus.ACTIVE, updated.displayStatus(100, setOf("sender")))
    }
}
 ``` 
