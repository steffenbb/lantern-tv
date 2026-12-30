package io.github.steffenbb.lanterntv.core.data

import io.github.steffenbb.lanterntv.core.log.HygLog
import androidx.compose.runtime.Immutable
import io.github.steffenbb.lanterntv.api.model.Page
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.net.ClientInfoProvider
import io.github.steffenbb.lanterntv.core.net.LanternApi
import io.github.steffenbb.lanterntv.core.net.LanternJson
import io.github.steffenbb.lanterntv.core.net.LanternResult
import io.github.steffenbb.lanterntv.core.net.PageFetch
import io.github.steffenbb.lanterntv.core.net.pageVersion
import kotlinx.coroutines.delay
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

/** A server-built screen as the app has it now. */
@Immutable
data class PageState(
    val pageId: String,
    val page: Page? = null,
    /** A request to the server is under way (the page, if any, is still shown). */
    val loading: Boolean = false,
    /** The last request failed; [page] is whatever the app had before. */
    val failure: ApiFailure? = null,
    /** [page] came from disk and has not been confirmed by the server yet. */
    val fromCache: Boolean = false,
    val fetchedAtMs: Long? = null,
)

/**
 * Home, Film, Serier and "Nyt og kommende" ("new") as lantern-tv-api builds them.
 *
 * Starts instantly from the last answer kept on disk (per profile, page and
 * language), then revalidates with `If-None-Match`: a 304 keeps what is shown.
 * Within the page's `ttlSeconds` it does not ask at all unless forced.
 * [invalidate] (after feedback) makes every page stale and revalidates the
 * ones on screen. A profile switch empties every page; signing out also
 * deletes the files.
 */
class PageRepository(
    private val api: LanternApi,
    private val disk: PageDiskCache,
    private val profile: ProfileScopeTracker,
    private val clientInfo: ClientInfoProvider,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
    /** Where kept pages are decoded: off the caller's (often the main) thread. */
    private val decodeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private class Slot(pageId: String) {
        val flow = MutableStateFlow(PageState(pageId))
        val mutex = Mutex()
        @Volatile var cacheKey: String? = null
        @Volatile var etag: String? = null
        @Volatile var json: String? = null
        @Volatile var fetchedAtMs: Long = 0
        /** The page's `X-Page-Version`, when the server sent one. */
        @Volatile var version: String? = null
        /** What is shown is a 503's `partial` (continue watching alone), not a page to keep. */
        @Volatile var partial: Boolean = false
    }

    private val slots = ConcurrentHashMap<String, Slot>()

    @Volatile private var invalidatedAtMs = Long.MIN_VALUE
    private val pendingDeleteKeys = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    init {
        profile.onChange { _, now ->
            val prevKeys = slots.values.mapNotNull { it.cacheKey }
            slots.values.forEach { slot ->
                slot.cacheKey = null
                slot.etag = null
                slot.json = null
                slot.fetchedAtMs = 0
                slot.version = null
                slot.partial = false
                slot.flow.value = PageState(slot.flow.value.pageId)
            }
            if (now == null && prevKeys.isNotEmpty()) {
                pendingDeleteKeys.addAll(prevKeys)
                scope.launch {
                    val keys = pendingDeleteKeys.toList()
                    pendingDeleteKeys.removeAll(keys.toSet())
                    keys.forEach { disk.delete(it) }
                }
            }
        }
    }

    fun observe(pageId: String): StateFlow<PageState> = slot(pageId).flow.asStateFlow()

    /**
     * Shows the cached page at once and asks the server when it is older
     * than its `ttlSeconds`, was invalidated, or [force] is set.
     */
    suspend fun load(pageId: String, force: Boolean = false) {
        val slot = slot(pageId)
        var retryWaitMs: Long? = null
        var retryAttempt = 0
        var retryCacheKey: String? = null
        var retryShown: PageState? = null
        var retryPartial = false
        var reqEtag: String? = null

        slot.mutex.withLock {
            val key = profile.current()
            if (key == null) {
                val prev = slot.cacheKey
                slot.cacheKey = null
                slot.etag = null
                slot.json = null
                slot.fetchedAtMs = 0
                slot.version = null
                slot.partial = false
                slot.flow.value = PageState(pageId, failure = ApiFailure.Unauthorized)
                val toDelete = pendingDeleteKeys.toList() + listOfNotNull(prev)
                pendingDeleteKeys.removeAll(toDelete.toSet())
                toDelete.forEach { disk.delete(it) }
                return
            }
            val cacheKey = "$key|$pageId|${clientInfo.current().language}"
            if (slot.cacheKey != cacheKey) {
                slot.etag = null
                slot.json = null
                slot.fetchedAtMs = 0
                slot.version = null
                slot.partial = false
                val cached = disk.read(cacheKey)
                val page = cached?.let { decode(it.json) }
                if (cached != null && page != null) {
                    slot.etag = cached.etag
                    slot.json = cached.json
                    slot.fetchedAtMs = cached.fetchedAtMs
                    slot.flow.value = PageState(pageId, page, fromCache = true, fetchedAtMs = cached.fetchedAtMs)
                } else {
                    slot.flow.value = PageState(pageId)
                }
                slot.cacheKey = cacheKey
            }
            val shown = slot.flow.value
            if (!force && shown.page != null && isFresh(slot, shown.page)) return

            slot.flow.value = shown.copy(loading = true, failure = null)
            retryCacheKey = cacheKey
            retryShown = shown
            retryPartial = slot.partial
            reqEtag = slot.etag.takeIf { shown.page != null }
        }

        val cacheKey = retryCacheKey ?: return
        val shown = retryShown ?: return
        val isFirstLoad = shown.page == null || retryPartial
        var result = api.page(pageId, reqEtag)
        // A profile's first page of the day is built upstream and can be slow or
        // fail once; with nothing to show yet, try again before giving up, so the
        // screen keeps loading instead of falling back to the Silo home.
        // Retries and delays happen outside slot.mutex so other callers aren't stalled.
        if (isFirstLoad) {
            while (retryAttempt < FIRST_LOAD_RETRY_DELAYS_MS.size) {
                val failure = failureOf(result) ?: break
                if (!retriesFirstLoad(failure)) break
                retryWaitMs = FIRST_LOAD_RETRY_DELAYS_MS[retryAttempt++]
                delay(retryWaitMs)
                if (slot.cacheKey != cacheKey) return
                result = api.page(pageId, null)
            }
        }

        slot.mutex.withLock {
            // The profile changed while the request was out: drop the answer.
            if (slot.cacheKey != cacheKey) return
            val currentShown = slot.flow.value
            val now = clock()
            when (result) {
                is LanternResult.Ok -> when (val fetch = result.value) {
                    is PageFetch.Modified -> {
                        slot.etag = if (fetch.stale) null else fetch.etag
                        slot.json = if (fetch.stale) null else fetch.json
                        slot.fetchedAtMs = now
                        slot.version = fetch.version
                        slot.partial = false
                        slot.flow.value = PageState(pageId, fetch.page, fetchedAtMs = now)
                        if (!fetch.stale) {
                            disk.write(cacheKey, CachedPage(fetch.etag, now, fetch.json))
                        }
                    }
                    PageFetch.NotModified -> {
                        slot.fetchedAtMs = now
                        slot.flow.value = currentShown.copy(loading = false, failure = null, fromCache = false, fetchedAtMs = now)
                        if (slot.json != null) disk.touch(cacheKey, slot.etag, now)
                    }
                    // Lantern Track is down and the server held no page: a page the app has stays,
                    // on screen and on disk; with none (or only an earlier partial) the partial shows.
                    is PageFetch.Partial -> if (currentShown.page != null && !slot.partial) {
                        HygLog.w(TAG, "Page $pageId: only a partial answer (${fetch.failure}); keeping the page held")
                        slot.flow.value = currentShown.copy(loading = false, failure = fetch.failure)
                    } else {
                        slot.partial = fetch.page != null
                        slot.flow.value = PageState(pageId, fetch.page, failure = fetch.failure)
                    }
                }
                is LanternResult.Err -> if (result.failure == ApiFailure.Unauthorized) {
                    // The session is gone (the refresh failed too): what was
                    // kept for it must not be shown again, now or next start.
                    slot.etag = null
                    slot.json = null
                    slot.fetchedAtMs = 0
                    slot.version = null
                    slot.partial = false
                    slot.flow.value = PageState(pageId, failure = result.failure)
                    disk.delete(cacheKey)
                } else {
                    HygLog.w(TAG, "Page $pageId failed: ${result.failure}")
                    slot.flow.value = currentShown.copy(loading = false, failure = result.failure)
                }
            }
        }
    }

    /**
     * The screen came back (app resumed, back from the player): a stale page
     * loads as [load] does; a fresh one asks the cheap version endpoint and
     * loads again only when the server's version moved on. Without a known
     * version (an older server) the page is revalidated with its ETag.
     */
    suspend fun resume(pageId: String) {
        val slot = slot(pageId)
        val shown = slot.flow.value.page
        if (shown == null || !isFresh(slot, shown) || slot.cacheKey == null) {
            load(pageId)
            return
        }
        val held = slot.version
        if (held == null) {
            if (clock() - slot.fetchedAtMs >= RESUME_REVALIDATE_MS) load(pageId, force = true)
            return
        }
        when (val result = api.pageVersion(pageId)) {
            is LanternResult.Ok -> if (result.value.version != held) load(pageId, force = true)
            // No version route (older server): an ETag revalidation is the cheap fallback.
            is LanternResult.Err -> if (result.failure is ApiFailure.NotFound) load(pageId, force = true)
        }
    }

    /** Every page is stale now (feedback changed them); pages on screen are fetched again. */
    fun invalidate() {
        invalidatedAtMs = clock()
        slots.forEach { (pageId, slot) ->
            if (slot.flow.subscriptionCount.value > 0) scope.launch { load(pageId) }
        }
    }

    private fun isFresh(slot: Slot, page: Page): Boolean {
        val now = clock()
        return slot.fetchedAtMs > invalidatedAtMs && now - slot.fetchedAtMs < page.ttlSeconds * 1000L
    }

    private fun slot(pageId: String): Slot = slots.getOrPut(pageId) { Slot(pageId) }

    private suspend fun decode(json: String): Page? = withContext(decodeDispatcher) {
        runCatching { LanternJson.decode(Page.serializer(), json) }
            .onFailure { HygLog.w(TAG, "A cached page no longer decodes", it) }
            .getOrNull()
    }

    /** Why [result] is no page to keep: its failure, or a partial answer's. */
    private fun failureOf(result: LanternResult<PageFetch>): ApiFailure? = when (result) {
        is LanternResult.Err -> result.failure
        is LanternResult.Ok -> (result.value as? PageFetch.Partial)?.failure
    }

    private companion object {
        const val TAG = "LanternPages"
    }
}

/** Without a page version, a fresh page is revalidated on resume only when at least this old. */
internal const val RESUME_REVALIDATE_MS = 30_000L

/** Waits before the retries of a first page load (no cached page to show yet). */
internal val FIRST_LOAD_RETRY_DELAYS_MS = listOf(2_000L, 5_000L)

/** Failures worth another try on a first load: the network or a busy or failing upstream. */
internal fun retriesFirstLoad(failure: ApiFailure): Boolean = when (failure) {
    is ApiFailure.Network, is ApiFailure.Busy -> true
    is ApiFailure.Server -> failure.status >= 500
    else -> false
}
