package com.sosapppro.location

import com.sosapppro.domain.wireJson
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.util.UUID

private const val PREFIX = "SOSLOC1|"
@Serializable data class LocationPoint(val session: String, val latitude: Double, val longitude: Double,
    val accuracy: Float, val capturedAt: Long, val sequence: Long = 1, val live: Boolean = false, val active: Boolean = true,
    val caption: String = "") {
    fun valid() = runCatching {
        require(UUID.fromString(session).toString() == session)
        require(latitude.isFinite() && latitude in -90.0..90.0 && longitude.isFinite() && longitude in -180.0..180.0)
        require(accuracy.isFinite() && accuracy in 0f..100_000f && capturedAt > 0 && sequence > 0)
        require(caption.length <= 1200)
    }.isSuccess
    fun prefix() = "$PREFIX$session|"
    fun encode(): String { require(valid()); return prefix() + wireJson.encodeToString(this) }
    fun stale(now: Long) = capturedAt > now + 30_000 || now - capturedAt > 90_000
}

fun decodeLocation(text: String): LocationPoint? = runCatching {
    if (!text.startsWith(PREFIX) || text.length > 2000) return null
    val point = wireJson.decodeFromString<LocationPoint>(text.substringAfter('|').substringAfter('|'))
    point.takeIf { it.valid() && text.startsWith(it.prefix()) }
}.getOrNull()

/** Legacy shared coordinates can be opened as a static map, never advertised as a live share. */
fun legacyLocation(text: String, id: String, time: Long): LocationPoint? = runCatching {
    val match = Regex("https://maps\\.google\\.com/\\?q=(-?\\d+(?:\\.\\d+)?),(-?\\d+(?:\\.\\d+)?)").find(text) ?: return null
    LocationPoint(UUID.nameUUIDFromBytes(id.toByteArray()).toString(), match.groupValues[1].toDouble(),
        match.groupValues[2].toDouble(), 0f, time).takeIf { it.valid() }
}.getOrNull()

/** Group by authenticated sender and room as well as the share ID; arrival order is not trusted. */
fun <T> collapseLocations(items: List<T>, text: (T) -> String, owner: (T) -> String): List<T> {
    val newest = mutableMapOf<Pair<String, String>, Pair<Long, T>>()
    items.forEach { item -> decodeLocation(text(item))?.takeIf { it.live }?.let {
        val key = owner(item) to it.session
        if (it.sequence > (newest[key]?.first ?: 0)) newest[key] = it.sequence to item
    } }
    return items.filter { item ->
        val point = decodeLocation(text(item))
        point == null || !point.live || newest[owner(item) to point.session]?.second == item
    }
}
