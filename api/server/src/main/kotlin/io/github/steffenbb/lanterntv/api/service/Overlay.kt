package io.github.steffenbb.lanterntv.api.service

import com.github.benmanes.caffeine.cache.Ticker
import io.github.steffenbb.lanterntv.api.auth.Identity
import io.github.steffenbb.lanterntv.api.cache.Coalescer
import io.github.steffenbb.lanterntv.api.cache.TtlCache
import io.github.steffenbb.lanterntv.api.silo.SiloAuth
import io.github.steffenbb.lanterntv.api.silo.SiloClient
import io.github.steffenbb.lanterntv.api.silo.SiloForbidden
import io.github.steffenbb.lanterntv.api.silo.SiloItem
import io.github.steffenbb.lanterntv.api.silo.SiloUnauthorized
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.slf4j.LoggerFactory
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

/**
 * Silo's live state (progress, watched, watchlist, logo, quality) for content
 * ids, by POST /catalog/items/batch in chunks of 100. Each id's answer is kept
 * 30 s per user, and a missing id is remembered as missing. Transient failures
 * give what is known so far, while auth failures (401/403) propagate.
 */
class Overlay(
    private val silo: SiloClient,
    ticker: Ticker = Ticker.systemTicker(),
    private val onUnauthorized: (SiloAuth) -> Unit = {},
) {
    private sealed interface Entry
    private data class Found(val item: SiloItem) : Entry
    private data object Missing : Entry

    private val cache = TtlCache<String, Entry>(ttl = 30.seconds, maxSize = 20_000, ticker = ticker)
    private val chunks = Coalescer<String, Map<String, SiloItem>>()
    private val log = LoggerFactory.getLogger(Overlay::class.java)
    private val writeLock = Any()
    private val globalGeneration = AtomicLong(0L)
    private val nextEpoch = AtomicLong(1L)

    private fun key(identity: Identity, id: String) = "${identity.cacheKey}|$id"

    /** What Silo says about [ids] (those it knows), best effort. */
    suspend fun items(identity: Identity, ids: Collection<String>): Map<String, SiloItem> =
        lookup(identity, ids).found

    /** [found] holds what Silo knows of the ids; [complete] is false when a batch call failed. */
    data class Lookup(val found: Map<String, SiloItem>, val complete: Boolean)

    suspend fun lookup(identity: Identity, ids: Collection<String>): Lookup {
        val wanted = ids.filter { it.isNotBlank() }.distinct()
        if (wanted.isEmpty()) return Lookup(emptyMap(), true)
        val found = mutableMapOf<String, SiloItem>()
        val missing = mutableListOf<String>()
        for (id in wanted) {
            when (val entry = cache.getIfPresent(key(identity, id))) {
                is Found -> found[id] = entry.item
                Missing -> {}
                null -> missing += id
            }
        }
        if (missing.isEmpty()) return Lookup(found, true)
        val fetched = coroutineScope {
            missing.chunked(SiloClient.BATCH_MAX).map { chunk ->
                async { fetchChunk(identity, chunk) }
            }.awaitAll()
        }
        fetched.forEach { it?.let(found::putAll) }
        return Lookup(found, fetched.none { it == null })
    }

    private suspend fun fetchChunk(identity: Identity, chunk: List<String>): Map<String, SiloItem>? =
        try {
            val (startedLocal, startedGlobal) = synchronized(writeLock) {
                (epochs.getIfPresent(identity.cacheKey) ?: 0L) to globalGeneration.get()
            }
            chunks.run("${identity.cacheKey}|$startedLocal|$startedGlobal|${chunk.sorted().joinToString(",")}") {
                val items = silo.batch(identity.silo, chunk).associateBy { it.contentId }
                synchronized(writeLock) {
                    val currentLocal = epochs.getIfPresent(identity.cacheKey) ?: 0L
                    if (currentLocal == startedLocal && globalGeneration.get() == startedGlobal) {
                        for (id in chunk) cache.put(key(identity, id), items[id]?.let(::Found) ?: Missing)
                    }
                }
                items
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: SiloUnauthorized) {
            onUnauthorized(identity.silo)
            throw e
        } catch (e: SiloForbidden) {
            throw e
        } catch (e: Exception) {
            log.warn("Silo overlay failed ({}): {}", e::class.simpleName, e.message?.take(200))
            null
        }

    /** Moves on whenever something known for a profile is forgotten: pages built before are out of date. */
    private val epochs = TtlCache<String, Long>(ttl = 1.hours, maxSize = 20_000, ticker = ticker)

    fun epoch(identity: Identity): Long = (epochs.getIfPresent(identity.cacheKey) ?: 0L) + globalGeneration.get()

    private fun moveOnLocked(identity: Identity) {
        epochs.put(identity.cacheKey, nextEpoch.incrementAndGet())
    }

    /** Forget a title's state for a user (after feedback changes it). */
    fun forget(identity: Identity, id: String) {
        synchronized(writeLock) {
            moveOnLocked(identity)
            cache.invalidate(key(identity, id))
        }
    }

    /** Forget everything known for a user (after playback: episodes and series move together). */
    fun forgetAll(identity: Identity) {
        synchronized(writeLock) {
            moveOnLocked(identity)
            cache.invalidateIf { it.startsWith("${identity.cacheKey}|") }
        }
    }

    /** Forget all cached overlay state across profiles. */
    fun invalidateAll() {
        synchronized(writeLock) {
            globalGeneration.incrementAndGet()
            cache.invalidateIf { true }
        }
    }
}

