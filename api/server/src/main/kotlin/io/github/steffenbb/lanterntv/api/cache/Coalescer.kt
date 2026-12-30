package io.github.steffenbb.lanterntv.api.cache

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import java.util.concurrent.ConcurrentHashMap

/**
 * Joins identical upstream calls that are in flight at the same time: the
 * first caller runs [run]'s block, later callers with the same key wait for
 * its answer (or its error) instead of calling again. Nothing is kept once the
 * call is done; caching is [TtlCache]'s job.
 */
class Coalescer<K : Any, V> {
    private val inFlight = ConcurrentHashMap<K, CompletableDeferred<V>>()

    val inFlightCount: Int get() = inFlight.size

    suspend fun run(key: K, block: suspend () -> V): V {
        while (true) {
            val mine = CompletableDeferred<V>()
            val existing = inFlight.putIfAbsent(key, mine)
            if (existing == null) {
                try {
                    val value = block()
                    mine.complete(value)
                    return value
                } catch (e: Throwable) {
                    mine.completeExceptionally(e)
                    throw e
                } finally {
                    inFlight.remove(key, mine)
                }
            }
            try {
                return existing.await()
            } catch (e: CancellationException) {
                // The caller that ran the call was cancelled, not us: try again.
                if (!currentCoroutineContext().isActive) throw e
            }
        }
    }
}
