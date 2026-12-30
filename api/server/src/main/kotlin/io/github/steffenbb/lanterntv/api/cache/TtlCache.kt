package io.github.steffenbb.lanterntv.api.cache

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import com.github.benmanes.caffeine.cache.Ticker
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration
import kotlin.time.toJavaDuration

/**
 * An in-memory cache with a time to live and a bound (Caffeine), whose
 * misses are coalesced: callers asking for the same missing key at once share
 * one load. Failed loads are not cached.
 *
 * The bound is [maxSize] entries, or, when [weigher] is given, a total weight
 * of [maxSize] (e.g. the characters of the JSON a value holds).
 *
 * A load that is still out when its key is invalidated ([invalidate],
 * [invalidateIf]) or [put] gives its answer to the callers that waited for it
 * but does not keep it: a value read before the change must not come back
 * after it. Each key with a load in flight has a generation the changes move
 * on; only keys being loaded are tracked, so this costs nothing at rest.
 */
class TtlCache<K : Any, V : Any>(
    ttl: Duration,
    maxSize: Long,
    ticker: Ticker = Ticker.systemTicker(),
    weigher: ((K, V) -> Int)? = null,
) {
    private val cache: Cache<K, V> = Caffeine.newBuilder()
        .expireAfterWrite(ttl.toJavaDuration())
        .apply {
            if (weigher != null) {
                maximumWeight(maxSize)
                weigher<K, V> { k, v -> weigher(k, v).coerceAtLeast(1) }
            } else {
                maximumSize(maxSize)
            }
        }
        .ticker(ticker)
        .build()
    private val coalescer = Coalescer<K, V>()

    /** The generation of each key whose load is in flight. */
    private val loading = ConcurrentHashMap<K, AtomicLong>()
    private val writeLock = Any()

    suspend fun get(key: K, load: suspend () -> V): V =
        cache.getIfPresent(key) ?: coalescer.run(key) {
            cache.getIfPresent(key) ?: run {
                // The coalescer lets one load per key run at a time.
                val generation = AtomicLong()
                loading[key] = generation
                try {
                    load().also {
                        synchronized(writeLock) {
                            if (generation.get() == 0L) cache.put(key, it)
                        }
                    }
                } finally {
                    loading.remove(key, generation)
                }
            }
        }

    fun getIfPresent(key: K): V? = cache.getIfPresent(key)

    /** Atomically returns the existing value for [key] or computes and inserts one via [create]. */
    fun getOrCreate(key: K, create: () -> V): V = cache.get(key) { create() }

    fun put(key: K, value: V) {
        synchronized(writeLock) {
            loading[key]?.incrementAndGet()
            cache.put(key, value)
        }
    }

    fun invalidate(key: K) {
        synchronized(writeLock) {
            loading[key]?.incrementAndGet()
            cache.invalidate(key)
        }
    }

    fun invalidateIf(predicate: (K) -> Boolean) {
        synchronized(writeLock) {
            loading.forEach { (key, generation) -> if (predicate(key)) generation.incrementAndGet() }
            cache.asMap().keys.removeIf(predicate)
        }
    }

    fun size(): Long = cache.estimatedSize()

    /** Runs Caffeine's pending evictions now (tests). */
    fun cleanUpForTests() = cache.cleanUp()

    /** Loads in flight now (for tests and diagnostics). */
    val loadsInFlight: Int get() = loading.size
}
