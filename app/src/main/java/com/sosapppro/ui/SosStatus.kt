package com.sosapppro.ui

import com.sosapppro.data.MessageEntity

internal enum class SosStatus { ACTIVE, UNCONFIRMED, EXPIRED, CLOSED }

internal fun MessageEntity.isCurrentRequest(now: Long): Boolean = active && !deleted && expiresAt > now

// Connection loss and TTL expiry cannot close another device's signed request.
internal fun MessageEntity.displayStatus(now: Long, connectedNodeIds: Set<String>): SosStatus = when {
    !active || deleted -> SosStatus.CLOSED
    expiresAt <= now -> SosStatus.EXPIRED
    !mine && originNodeId !in connectedNodeIds -> SosStatus.UNCONFIRMED
    else -> SosStatus.ACTIVE
}
