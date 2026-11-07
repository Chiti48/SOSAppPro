package com.sosapppro.cloud

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class AccountTransfersTest {
    @Test fun transfersOverlapButAccountChangeWaits() = runBlocking {
        val gate = AccountTransfers()
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val first = launch { gate.transfer { entered.complete(Unit); release.await() } }
        entered.await()
        withTimeout(1000) { gate.transfer { } }
        var changed = false
        val switch = launch(start = CoroutineStart.UNDISPATCHED) { gate.exclusive { changed = true } }
        assertFalse(changed)
        release.complete(Unit)
        first.join(); switch.join()
        assertTrue(changed)
    }
    @Test fun cancelledSwitchReturnsEveryPermit() = runBlocking {
        val gate = AccountTransfers()
        val entered = CompletableDeferred<Unit>()
        val held = launch { gate.transfer { entered.complete(Unit); awaitCancellation() } }
        entered.await()
        val switch = launch(start = CoroutineStart.UNDISPATCHED) { gate.exclusive { fail() } }
        switch.cancelAndJoin(); held.cancelAndJoin()
        withTimeout(1000) { gate.exclusive { } }
    }
}
