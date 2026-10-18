package com.sosapppro.ui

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
