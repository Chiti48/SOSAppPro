package com.sosapppro.ui

import com.sosapppro.data.*
import kotlin.math.*

internal enum class RescueFilter(val label: String) {
    ALL("ทั้งหมด"), NEW("รอรับเคส"), ACCEPTED("รับเคสแล้ว"), HELPING("กำลังช่วย"), DONE("เสร็จสิ้น"), STALE("ปิด / หมดอายุ")
}

internal fun rescueMatches(message: MessageEntity, stage: RescueStage, filter: RescueFilter, now: Long): Boolean {
    if (message.mine || message.deleted) return false
    return when (filter) {
        RescueFilter.ALL -> true
        RescueFilter.NEW -> stage == RescueStage.NEW && message.isCurrentRequest(now)
        RescueFilter.ACCEPTED -> stage == RescueStage.ACCEPTED
        RescueFilter.HELPING -> stage == RescueStage.HELPING
        RescueFilter.DONE -> stage == RescueStage.DONE
        RescueFilter.STALE -> !message.isCurrentRequest(now)
    }
}

internal fun rescueDistanceKm(fix: Fix?, latitude: Double?, longitude: Double?, now: Long): Double? {
    if (fix == null || latitude == null || longitude == null || now - fix.capturedAt !in 0..300_000) return null
    val latDelta = Math.toRadians(latitude - fix.latitude)
    val lonDelta = Math.toRadians(longitude - fix.longitude)
    val a = sin(latDelta / 2).pow(2) + cos(Math.toRadians(fix.latitude)) * cos(Math.toRadians(latitude)) * sin(lonDelta / 2).pow(2)
    return 6371 * 2 * asin(sqrt(a.coerceIn(0.0, 1.0)))
}

internal val RescueStage.label: String get() = when (this) {
    RescueStage.NEW -> "รอรับเคส"
    RescueStage.ACCEPTED -> "รับเคสแล้ว"
    RescueStage.HELPING -> "กำลังช่วย"
    RescueStage.DONE -> "เสร็จสิ้น"
}
