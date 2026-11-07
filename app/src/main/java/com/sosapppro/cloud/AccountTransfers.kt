package com.sosapppro.cloud

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

/** Concurrent transfers retain the current credentials; account changes drain them first. */
class AccountTransfers {
    @PublishedApi internal val permits = Semaphore(64)
    @PublishedApi internal val transitions = Mutex()
    suspend inline fun <T> transfer(block: () -> T): T = permits.withPermit { block() }
    suspend inline fun <T> exclusive(block: () -> T): T = transitions.withLock {
        var acquired = 0
        try {
            repeat(64) { permits.acquire(); acquired++ }
            block()
        } finally { repeat(acquired) { permits.release() } }
    }
}
