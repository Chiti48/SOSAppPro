package com.sosapppro.relay

/** Monotonic deadlines; a missing Nearby callback must never leave an endpoint stuck. */
class ConnectionRecovery(
    private val now: () -> Long,
    private val jitter: () -> Long = { kotlin.random.Random.nextLong(0, 2_000) },
) {
    private val started = mutableMapOf<String, Long>()
    private val failures = mutableMapOf<String, Int>()
    private val retryAt = mutableMapOf<String, Long>()

    @Synchronized fun begin(id: String): Boolean {
        if (id in started || now() < (retryAt[id] ?: 0)) return false
        started[id] = now()
        return true
    }
    @Synchronized fun initiated(id: String) { started.putIfAbsent(id, now()) }
    @Synchronized fun connected(id: String) { started.remove(id); failures.remove(id); retryAt.remove(id) }
    @Synchronized fun failed(id: String) {
        started.remove(id)
        val count = ((failures[id] ?: 0) + 1).coerceAtMost(5)
        failures[id] = count
        retryAt[id] = now() + minOf(30_000L, 3_000L shl (count - 1)) + jitter().coerceIn(0, 2_000)
    }
    @Synchronized fun timedOut(): List<String> = started.filterValues { now() - it >= 30_000 }.keys.toList()
    @Synchronized fun forget(id: String) { started.remove(id); failures.remove(id); retryAt.remove(id) }
    @Synchronized fun clear() { started.clear(); failures.clear(); retryAt.clear() }
}
