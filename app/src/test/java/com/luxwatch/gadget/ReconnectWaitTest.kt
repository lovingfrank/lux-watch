package com.luxwatch.gadget

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReconnectWaitTest {
    @Test
    fun wakeInterruptsAnActiveDelayButIsNotQueued() = runBlocking {
        val wait = ReconnectWait()
        assertFalse(wait.wake())
        val sleeping = async(start = CoroutineStart.UNDISPATCHED) { wait.await(300_000) }
        assertTrue(wait.wake())
        assertTrue(withTimeout(1_000) { sleeping.await() })
        assertFalse(wait.wake())
        assertFalse(wait.await(5))
    }

    @Test
    fun cancellingWorkerClearsItsDelay() = runBlocking {
        val wait = ReconnectWait()
        val sleeping = async(start = CoroutineStart.UNDISPATCHED) { wait.await(300_000) }
        sleeping.cancelAndJoin()
        assertFalse(wait.wake())
    }
}
