package com.sosapppro.chat

import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class ChatTimelineTest {
    private val zone = ZoneId.of("Asia/Bangkok")
    private fun time(value: String) = LocalDateTime.parse(value).atZone(zone).toInstant().toEpochMilli()

    @Test fun firstMessageAndThirtyMinuteBoundary() {
        val start = time("2026-11-05T12:00:00")
        assertTrue(needsChatTimeSeparator(null, start, zone))
        assertFalse(needsChatTimeSeparator(start, start, zone))
        assertFalse(needsChatTimeSeparator(start, start + 1_799_999, zone))
        assertTrue(needsChatTimeSeparator(start, start + 1_800_000, zone))
        assertTrue(needsChatTimeSeparator(start, start + 3_600_000, zone))
    }

    @Test fun midnightUsesLocalCalendarEvenWithSmallGapOrClockSkew() {
        assertTrue(needsChatTimeSeparator(time("2026-11-05T23:59:00"), time("2026-11-06T00:01:00"), zone))
        assertTrue(needsChatTimeSeparator(time("2026-12-31T23:59:00"), time("2027-01-01T00:00:00"), zone))
        assertFalse(needsChatTimeSeparator(time("2026-11-05T12:00:00"), time("2026-11-05T11:59:00"), zone))
    }

    @Test fun uploadedIsNotReadAndConfirmedReadWins() {
        assertEquals("ส่งแล้ว", cloudDeliveryLabel("SYNCED", 0, false))
        assertEquals("อ่านแล้ว", cloudDeliveryLabel("SYNCED", 100, false))
        assertEquals("ส่งไม่สำเร็จ", cloudDeliveryLabel("FAILED", 0, false))
        assertEquals("กำลังส่ง…", cloudDeliveryLabel("PENDING", 0, true))
        assertTrue(cloudDeliveryLabel("PENDING", 0, false).startsWith("รอส่ง"))
    }
}
