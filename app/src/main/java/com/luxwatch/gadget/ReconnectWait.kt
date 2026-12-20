package com.luxwatch.gadget

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/** Only used on the main dispatcher. Waking a delay never cancels an active connection. */
internal class ReconnectWait {
    private var sleeping: CompletableDeferred<Unit>? = null

    fun wake(): Boolean = sleeping?.complete(Unit) ?: false

    suspend fun await(delayMs: Long): Boolean {
        val signal = CompletableDeferred<Unit>()
        sleeping = signal
        return try {
            withTimeoutOrNull(delayMs) { signal.await(); true } ?: false
        } finally {
            if (sleeping === signal) sleeping = null
        }
    }
}
