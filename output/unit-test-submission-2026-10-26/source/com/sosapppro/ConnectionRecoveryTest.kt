package com.sosapppro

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
