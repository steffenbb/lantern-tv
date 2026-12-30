package io.github.steffenbb.lanterntv.core.data

import io.github.steffenbb.lanterntv.api.model.BrowsePage
import io.github.steffenbb.lanterntv.api.model.BrowseQuery
import io.github.steffenbb.lanterntv.api.model.FollowState
import io.github.steffenbb.lanterntv.api.model.Genres
import io.github.steffenbb.lanterntv.api.model.PersonPage
import io.github.steffenbb.lanterntv.api.model.SeasonEpisodes
import io.github.steffenbb.lanterntv.api.model.TitleDetail
import io.github.steffenbb.lanterntv.api.model.Why
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.net.ClientInfo
import io.github.steffenbb.lanterntv.core.net.ClientInfoProvider
import io.github.steffenbb.lanterntv.core.net.LanternApi
import io.github.steffenbb.lanterntv.core.net.LanternResult
import io.github.steffenbb.lanterntv.core.net.list
import io.github.steffenbb.lanterntv.core.net.map
import io.github.steffenbb.lanterntv.core.ui.distinctCards

/** A small in-memory LRU cache, emptied on a profile switch. */
internal class MemoryCache<K, V>(private val capacity: Int) {
    private val map = object : LinkedHashMap<K, V>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?) = size > capacity
    }

    @Synchronized operator fun get(key: K): V? = map[key]
    @Synchronized operator fun set(key: K, value: V) { map[key] = value }
    @Synchronized fun removeIf(predicate: (K) -> Boolean) { map.keys.removeAll(predicate) }
    @Synchronized fun clear() = map.clear()
}

/**
 * Who an answer belongs to: the profile key and the language it was asked
 * in. Caches key their entries on it, so a profile switch or a language
 * change never serves the other one's answer, and an answer that comes back
 * after a switch (the request was out while it happened) is not kept.
 */
internal class AnswerScope(
    private val profile: ProfileScopeTracker,
    private val clientInfo: ClientInfoProvider,
) {
    /** The scope of the last [current]; null before the first or when signed out. */
    @Volatile var last: String? = null
        private set

    suspend fun current(): String? {
        val key = profile.current()
        val scope = key?.let { "$it|${clientInfo.current().language}" }
        last = scope
        return scope
    }

    /**
     * Runs [fetch] for [scope]'s caller and keeps the answer with [store]
     * only when the scope is unchanged afterwards. The answer is returned
     * either way; a screen of the old profile is closed by then.
     */
    suspend fun <T> fetch(scope: String, fetch: suspend () -> LanternResult<T>, store: (T) -> Unit): LanternResult<T> {
        val result = fetch()
        if (result is LanternResult.Ok && current() == scope) store(result.value)
        return result
    }
}

/** The language default for tests and callers without device info. */
internal val DanishClient = ClientInfoProvider { ClientInfo("mobile", "da") }

/**
 * A row opened full screen: one call per page of results. The paging, sort
 * and filter state lives in [io.github.steffenbb.lanterntv.core.ui.LanternBrowseViewModel].
 */
class BrowseRepository(
    private val api: LanternApi,
    private val profile: ProfileScopeTracker,
) {
    /**
     * The first page for [query] (no cursor), or the next one after
     * [BrowseQuery.cursor]. [page] is the page the row came from ("home",
     * "movie", "tv"), so the server finds the row.
     */
    suspend fun load(rowId: String, page: String?, query: BrowseQuery): LanternResult<BrowsePage> {
        profile.current() ?: return LanternResult.Err(ApiFailure.Unauthorized)
        return api.browse(rowId, page, query).map { it.copy(items = it.items.distinctCards()) }
    }

    /** A page of the whole catalog of [type] ("movie" or "tv"), like [load]. */
    suspend fun catalog(type: String, query: BrowseQuery): LanternResult<BrowsePage> {
        profile.current() ?: return LanternResult.Err(ApiFailure.Unauthorized)
        return api.catalog(type, query).map { it.copy(items = it.items.distinctCards()) }
    }

    /** A page of the person's list [listId] (`GET /v1/lists/{id}`), like [load]. */
    suspend fun list(listId: String, query: BrowseQuery): LanternResult<BrowsePage> {
        profile.current() ?: return LanternResult.Err(ApiFailure.Unauthorized)
        return api.list(listId, query).map { it.copy(items = it.items.distinctCards()) }
    }
}

/** The genres of the catalog per type, for genre tiles and chips; kept while the profile stays. */
class GenresRepository(
    private val api: LanternApi,
    profile: ProfileScopeTracker,
    clientInfo: ClientInfoProvider = DanishClient,
) {
    private val scope = AnswerScope(profile, clientInfo)
    private val cache = MemoryCache<Pair<String, String>, Genres>(8)

    init {
        profile.onChange { _, _ -> cache.clear() }
    }

    fun cached(type: String): Genres? = scope.last?.let { cache[it to type] }

    suspend fun genres(type: String, force: Boolean = false): LanternResult<Genres> {
        val owner = scope.current() ?: return LanternResult.Err(ApiFailure.Unauthorized)
        if (!force) cache[owner to type]?.let { return LanternResult.Ok(it) }
        return scope.fetch(owner, { api.genres(type) }) { cache[owner to type] = it }
    }
}

/** People pages (actors, directors) by TMDB person id, kept in memory. */
class PersonRepository(
    private val api: LanternApi,
    profile: ProfileScopeTracker,
    clientInfo: ClientInfoProvider = DanishClient,
) {
    private val scope = AnswerScope(profile, clientInfo)
    private val cache = MemoryCache<Pair<String, String>, Pair<PersonPage, Long>>(20)
    private val ttlMs = 5L * 60L * 1000L

    init {
        profile.onChange { _, _ -> cache.clear() }
    }

    suspend fun person(id: String, force: Boolean = false): LanternResult<PersonPage> {
        val owner = scope.current() ?: return LanternResult.Err(ApiFailure.Unauthorized)
        if (!force) {
            cache[owner to id]?.let { (page, savedAt) ->
                if (System.currentTimeMillis() - savedAt < ttlMs) return LanternResult.Ok(page)
            }
        }
        return scope.fetch(owner, { api.person(id) }) { cache[owner to id] = it to System.currentTimeMillis() }
    }

    /**
     * Follows ([follow] true) or stops following person [id] in
     * Lantern Track; the cached page takes the server's answer.
     */
    suspend fun follow(id: String, follow: Boolean): LanternResult<FollowState> {
        val owner = scope.current() ?: return LanternResult.Err(ApiFailure.Unauthorized)
        return scope.fetch(owner, { api.follow(id, follow) }) { answer ->
            cache[owner to id]?.let { (page, savedAt) -> cache[owner to id] = page.copy(following = answer.following) to savedAt }
        }
    }
}

/** Title pages and their seasons, kept in memory while the profile stays. */
class TitleRepository(
    private val api: LanternApi,
    profile: ProfileScopeTracker,
    clientInfo: ClientInfoProvider = DanishClient,
) {
    private val scope = AnswerScope(profile, clientInfo)

    /** Keyed by (scope, title id). */
    private val titles = MemoryCache<Pair<String, String>, TitleDetail>(40)

    /** Keyed by (scope, title id, season number). */
    private val seasons = MemoryCache<Triple<String, String, Int>, SeasonEpisodes>(40)

    init {
        profile.onChange { _, _ -> clear() }
    }

    /** The title as last loaded for the current profile and language, without asking. */
    fun cached(id: String): TitleDetail? = scope.last?.let { titles[it to id] }

    suspend fun title(id: String, force: Boolean = false): LanternResult<TitleDetail> {
        val owner = scope.current() ?: return LanternResult.Err(ApiFailure.Unauthorized)
        if (!force) titles[owner to id]?.let { return LanternResult.Ok(it) }
        return scope.fetch(owner, { api.title(id) }) { titles[owner to id] = it }
    }

    suspend fun season(id: String, number: Int, force: Boolean = false): LanternResult<SeasonEpisodes> {
        val owner = scope.current() ?: return LanternResult.Err(ApiFailure.Unauthorized)
        val key = Triple(owner, id, number)
        if (!force) seasons[key]?.let { return LanternResult.Ok(it) }
        return scope.fetch(owner, { api.season(id, number) }) { seasons[key] = it }
    }

    /** Forget [id] and its seasons (its state changed: rated, listed, seen, played). */
    fun invalidate(id: String) {
        titles.removeIf { it.second == id }
        seasons.removeIf { it.second == id }
    }

    /** Forget [id]'s seasons only: episodes were played or marked. */
    fun invalidateSeasons(id: String) {
        seasons.removeIf { it.second == id }
    }

    fun clear() {
        titles.clear()
        seasons.clear()
    }
}

/** "Hvorfor?": why a title is suggested, kept in memory. */
class WhyRepository(
    private val api: LanternApi,
    profile: ProfileScopeTracker,
    clientInfo: ClientInfoProvider = DanishClient,
) {
    private val scope = AnswerScope(profile, clientInfo)

    /** Keyed by (scope, title id, with the AI sentence). */
    private val cache = MemoryCache<Triple<String, String, Boolean>, Why>(40)

    init {
        profile.onChange { _, _ -> cache.clear() }
    }

    /** [ai] adds the one written sentence; slower, so ask for it after the plain answer. */
    suspend fun why(id: String, ai: Boolean = false): LanternResult<Why> {
        val owner = scope.current() ?: return LanternResult.Err(ApiFailure.Unauthorized)
        val key = Triple(owner, id, ai)
        cache[key]?.let { return LanternResult.Ok(it) }
        return scope.fetch(owner, { api.why(id, ai) }) { cache[key] = it }
    }

    fun invalidate(id: String) = cache.removeIf { it.second == id }
}
