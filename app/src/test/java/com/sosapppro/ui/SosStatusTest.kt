package com.sosapppro.ui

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
