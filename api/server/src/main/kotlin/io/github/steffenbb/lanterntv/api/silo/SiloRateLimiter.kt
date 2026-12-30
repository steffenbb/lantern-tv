package io.github.steffenbb.lanterntv.api.silo

import com.github.benmanes.caffeine.cache.Caffeine
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.time.Duration
import kotlin.math.ceil
import kotlin.math.min

/**
 * Keeps one user's calls to Silo polite: a token bucket ([rate] a second,
 * [burst] at once) and at most [maxConcurrent] calls in flight. After Silo
 * answers 429 the user is "cooling down" until the time it asked for, and
 * optional calls (the live overlay) are skipped meanwhile.
 *
 * [clock] gives nanoseconds; tests pass a virtual one.
 */
class SiloRateLimiter(
    private val rate: Double,
    private val burst: Int,
    private val maxConcurrent: Int,
    private val clock: () -> Long = System::nanoTime,
) {
    private val users = Caffeine.newBuilder()
        .expireAfterAccess(Duration.ofMinutes(10))
        .maximumSize(10_000)
        .build<String, UserLimit>()

    private fun of(key: String): UserLimit = users.get(key) { UserLimit(TokenBucket(rate, burst, clock), Semaphore(maxConcurrent)) }

    suspend fun <T> withPermit(key: String, block: suspend () -> T): T {
        val limit = of(key)
        return limit.concurrent.withPermit {
            limit.bucket.acquire()
            block()
        }
    }

    /** Silo said 429: hold [key]'s optional calls back for [seconds]. */
    fun coolDown(key: String, seconds: Long) {
        of(key).coolingUntil = clock() + seconds * 1_000_000_000L
    }

    fun isCoolingDown(key: String): Boolean = users.getIfPresent(key)?.let { clock() < it.coolingUntil } ?: false

    private class UserLimit(val bucket: TokenBucket, val concurrent: Semaphore) {
        @Volatile var coolingUntil: Long = Long.MIN_VALUE
    }
}

/** A token bucket: [rate] tokens a second, holding at most [burst]. */
class TokenBucket(
    private val rate: Double,
    private val burst: Int,
    private val clock: () -> Long,
) {
    private val mutex = Mutex()
    private var tokens = burst.toDouble()
    private var last = clock()

    /** Takes a token, waiting for one when the bucket is empty. */
    suspend fun acquire() {
        while (true) {
            val waitNanos = mutex.withLock {
                val now = clock()
                tokens = min(burst.toDouble(), tokens + (now - last) / 1e9 * rate)
                last = now
                if (tokens >= 1.0) {
                    tokens -= 1.0
                    0L
                } else {
                    ((1.0 - tokens) / rate * 1e9).toLong()
                }
            }
            if (waitNanos == 0L) return
            delay(ceil(waitNanos / 1e6).toLong().coerceAtLeast(1))
        }
    }
}
