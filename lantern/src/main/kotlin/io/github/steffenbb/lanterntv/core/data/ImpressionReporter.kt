package io.github.steffenbb.lanterntv.core.data

import io.github.steffenbb.lanterntv.api.model.EventsRequest
import io.github.steffenbb.lanterntv.api.model.Impression
import io.github.steffenbb.lanterntv.api.model.Opened
import io.github.steffenbb.lanterntv.core.net.LanternApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Tells Lantern Track which cards were seen (`POST /v1/events`), so rows
 * learn from what is skipped.
 *
 * Screens report the cards in view per row ([visible]); ids are collected
 * and sent together [intervalMs] after the first one, or at once on [flush]
 * (call it when the screen pauses). Opening a card ([opened]) sends the
 * pending impressions with it. At most [maxIdsPerRequest] ids go in one
 * request (the server's limit). Best effort: a failed send is dropped.
 */
class ImpressionReporter(
    private val api: LanternApi,
    private val scope: CoroutineScope,
    private val intervalMs: Long = 10_000,
    private val maxIdsPerRequest: Int = 200,
    private val profile: ProfileScopeTracker? = null,
) {
    private val lock = Any()
    private val pending = LinkedHashMap<String?, LinkedHashSet<String>>()
    private var timer: Job? = null
    private val sendLock = Mutex()

    init {
        profile?.onChange { _, _ -> clear() }
    }

    /** Drops queued impressions and cancels any pending flush timer (e.g. profile switch). */
    fun clear() = synchronized(lock) {
        timer?.cancel()
        timer = null
        pending.clear()
    }

    /** Cards [ids] of row [rowId] (null outside rows: hero, search) came into view. */
    fun visible(rowId: String?, ids: Collection<String>) {
        if (ids.isEmpty()) return
        synchronized(lock) {
            pending.getOrPut(rowId) { LinkedHashSet() }.addAll(ids)
            if (timer?.isActive != true) {
                timer = scope.launch {
                    delay(intervalMs)
                    flush()
                }
            }
        }
    }

    /** Card [id] of row [rowId] was opened: sent now, with what is pending. */
    fun opened(rowId: String?, id: String) {
        val owner = profile?.key?.value
        val impressions = take()
        scope.launch { send(impressions, Opened(rowId, id), owner) }
    }

    /** Sends what is pending now (the screen paused or closed). */
    fun flush() {
        val owner = profile?.key?.value
        val impressions = take()
        if (impressions.isEmpty()) return
        scope.launch { send(impressions, null, owner) }
    }

    private fun take(): List<Impression> = synchronized(lock) {
        timer?.cancel()
        timer = null
        val taken = pending.map { (row, ids) -> Impression(row, ids.toList()) }
        pending.clear()
        taken
    }

    private suspend fun send(impressions: List<Impression>, opened: Opened?, owner: String?) = sendLock.withLock {
        if (profile != null && profile.key.value != owner) return@withLock
        val batches = batches(impressions)
        if (batches.isEmpty()) {
            if (opened != null) api.events(EventsRequest(opened = opened))
            return@withLock
        }
        batches.forEachIndexed { index, batch ->
            if (profile != null && profile.key.value != owner) return@withLock
            api.events(EventsRequest(batch, if (index == 0) opened else null))
        }
    }

    /** Splits [impressions] so no request carries more than [maxIdsPerRequest] ids. */
    private fun batches(impressions: List<Impression>): List<List<Impression>> {
        val out = mutableListOf<List<Impression>>()
        var current = mutableListOf<Impression>()
        var count = 0
        for (impression in impressions) {
            var ids = impression.ids
            while (ids.isNotEmpty()) {
                val room = maxIdsPerRequest - count
                val part = ids.take(room)
                current += Impression(impression.row, part)
                count += part.size
                ids = ids.drop(part.size)
                if (count == maxIdsPerRequest) {
                    out += current
                    current = mutableListOf()
                    count = 0
                }
            }
        }
        if (current.isNotEmpty()) out += current
        return out
    }
}
