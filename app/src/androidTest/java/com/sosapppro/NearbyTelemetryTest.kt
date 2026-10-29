package com.sosapppro

import com.sosapppro.relay.*
import org.junit.Assert.*
import org.junit.Test

class NearbyTelemetryTest {
    @Test fun batteryAndTopologyTravelAcrossCarrierWithoutPretendingToBeDirect() {
        var now = System.currentTimeMillis()
        val a = DirectTestSigner(); val b = DirectTestSigner(); val c = DirectTestSigner()
        val ta = NearbyTelemetry(a, { BatterySnapshot(80, false) }, { now })
        val tb = NearbyTelemetry(b, { BatterySnapshot(42, true) }, { now })
        val tc = NearbyTelemetry(c, { BatterySnapshot(17, false) }, { now })
        ta.refresh("A", listOf(b.nodeId)); tb.refresh("B", listOf(a.nodeId, c.nodeId)); tc.refresh("C", listOf(b.nodeId))
        tb.receive(tc.outgoing(b.nodeId).single(), c.nodeId)
        tb.outgoing(a.nodeId).forEach { ta.receive(it, b.nodeId) }
        assertEquals(42, ta.reports.value[b.nodeId]!!.packet.body.battery)
        assertTrue(ta.reports.value[b.nodeId]!!.packet.body.charging)
        assertEquals(listOf(a.nodeId, c.nodeId).sorted(), ta.reports.value[b.nodeId]!!.packet.body.neighbors)
        assertEquals(b.nodeId, ta.reports.value[c.nodeId]!!.viaNode)
        assertEquals(17, ta.reports.value[c.nodeId]!!.packet.body.battery)
        assertTrue(ta.reports.value[c.nodeId]!!.fresh(now))
        now += DEVICE_STATUS_LIFETIME
        assertFalse(ta.reports.value[c.nodeId]!!.fresh(now))
        assertTrue(tb.outgoing(a.nodeId).isEmpty())
        ta.clear(); assertTrue(ta.reports.value.isEmpty())
    }

    @Test fun rejectsTamperingReplayExpiryAndInvalidBatteryWhileUpdatingNeighborsPromptly() {
        var now = System.currentTimeMillis()
        var power = BatterySnapshot(55, false)
        val a = DirectTestSigner(); val b = DirectTestSigner()
        val source = NearbyTelemetry(a, { power }, { now })
        val target = NearbyTelemetry(b, { BatterySnapshot() }, { now })
        source.refresh("A", emptyList())
        val old = source.outgoing(b.nodeId).single()
        assertTrue(old.valid(now))
        assertFalse(old.copy(body = old.body.copy(battery = 100)).valid(now))
        val invalid = old.body.copy(battery = 101)
        assertFalse(old.copy(body = invalid, signature = a.signBytes(invalid.bytes())).valid(now))
        now += 1_000
        source.refresh("A", listOf(b.nodeId))
        target.receive(source.outgoing(b.nodeId).single(), a.nodeId)
        assertEquals(listOf(b.nodeId), target.reports.value[a.nodeId]!!.packet.body.neighbors)
        target.receive(old, a.nodeId)
        assertEquals(listOf(b.nodeId), target.reports.value[a.nodeId]!!.packet.body.neighbors)
        now += 15_000; power = BatterySnapshot(54, true); source.refresh("A", listOf(b.nodeId))
        target.receive(source.outgoing(b.nodeId).single(), a.nodeId)
        assertEquals(54, target.reports.value[a.nodeId]!!.packet.body.battery)
        assertTrue(target.reports.value[a.nodeId]!!.packet.body.charging)
        now += DEVICE_STATUS_LIFETIME
        assertTrue(runCatching { target.receive(old, a.nodeId) }.isFailure)
    }
}
