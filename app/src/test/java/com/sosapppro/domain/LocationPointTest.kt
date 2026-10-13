package com.sosapppro.domain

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
