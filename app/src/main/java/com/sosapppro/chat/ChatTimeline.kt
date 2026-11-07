package com.sosapppro.chat

import java.time.Instant
import java.time.ZoneId

internal fun needsChatTimeSeparator(previous: Long?, current: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean =
    previous == null || current - previous >= 30 * 60 * 1000L ||
        Instant.ofEpochMilli(previous).atZone(zone).toLocalDate() != Instant.ofEpochMilli(current).atZone(zone).toLocalDate()

internal fun cloudDeliveryLabel(state: String, readAt: Long, sending: Boolean): String = when {
    readAt > 0 -> "อ่านแล้ว"
    state == "SYNCED" -> "ส่งแล้ว"
    state == "FAILED" -> "ส่งไม่สำเร็จ"
    sending -> "กำลังส่ง…"
    else -> "รอส่ง • จะส่งเมื่อเชื่อมต่อ"
}
