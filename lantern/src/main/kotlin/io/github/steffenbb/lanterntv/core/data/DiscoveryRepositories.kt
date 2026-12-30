package io.github.steffenbb.lanterntv.core.data

import android.content.Context
import android.content.SharedPreferences
import io.github.steffenbb.lanterntv.api.model.BrandPage
import io.github.steffenbb.lanterntv.api.model.BrowsePage
import io.github.steffenbb.lanterntv.api.model.BrowseQuery
import io.github.steffenbb.lanterntv.api.model.Calendar
import io.github.steffenbb.lanterntv.core.calendar.CalendarAgenda
import io.github.steffenbb.lanterntv.api.model.Page
import io.github.steffenbb.lanterntv.api.model.SurprisePick
import io.github.steffenbb.lanterntv.api.model.UserLists
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.net.LanternApi
import io.github.steffenbb.lanterntv.core.net.LanternResult
import io.github.steffenbb.lanterntv.core.net.brand
import io.github.steffenbb.lanterntv.core.net.calendar
import io.github.steffenbb.lanterntv.core.net.collection
import io.github.steffenbb.lanterntv.core.net.list
import io.github.steffenbb.lanterntv.core.net.myLists
import io.github.steffenbb.lanterntv.core.net.surprise
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Discovery beyond the server's pages: studio and network pages, film series
 * pages, the person's lists, the calendar and "Overrask mig". Answers are
 * kept in memory per profile (the server keys its caches by profile and
 * language too); a profile switch empties them.
 */
class DiscoveryRepository(
    private val api: LanternApi,
    private val profile: ProfileScopeTracker,
) {
    private val brands = MemoryCache<String, Pair<BrandPage, Long>>(16)
    private val collections = MemoryCache<String, Pair<Page, Long>>(16)
    private val pageTtlMs = 5L * 60L * 1000L
    @Volatile private var listsCache: Pair<UserLists, Long>? = null
    @Volatile private var calendarCache: Triple<Pair<Int, Int>, Calendar, Long>? = null

    init {
        profile.onChange { _, _ -> clear() }
    }

    fun invalidatePages() {
        brands.clear()
        collections.clear()
    }

    fun cachedBrand(id: String): BrandPage? = brands[id]?.first

    suspend fun brand(id: String, force: Boolean = false): LanternResult<BrandPage> = scoped {
        if (!force) {
            brands[id]?.let { (page, savedAt) ->
                if (System.currentTimeMillis() - savedAt < pageTtlMs) return@scoped LanternResult.Ok(page)
            }
        }
        api.brand(id).also { if (it is LanternResult.Ok) brands[id] = it.value to System.currentTimeMillis() }
    }

    suspend fun collection(id: String, force: Boolean = false): LanternResult<Page> = scoped {
        if (!force) {
            collections[id]?.let { (page, savedAt) ->
                if (System.currentTimeMillis() - savedAt < pageTtlMs) return@scoped LanternResult.Ok(page)
            }
        }
        api.collection(id).also { if (it is LanternResult.Ok) collections[id] = it.value to System.currentTimeMillis() }
    }

    fun cachedLists(): UserLists? = listsCache?.first

    suspend fun lists(force: Boolean = false): LanternResult<UserLists> = scoped {
        if (!force) {
            listsCache?.let { (value, savedAt) ->
                if (System.currentTimeMillis() - savedAt < pageTtlMs) return@scoped LanternResult.Ok(value)
            }
        }
        api.myLists().also { if (it is LanternResult.Ok) listsCache = it.value to System.currentTimeMillis() }
    }

    /** A page of list [id] as a grid (the browse grid pages, sorts and filters it). */
    suspend fun list(id: String, query: BrowseQuery): LanternResult<BrowsePage> = scoped { api.list(id, query) }

    fun cachedCalendar(): Calendar? = calendarCache?.second

    /** The calendar from [daysBack] days ago to [days] ahead (the page block and the full screen share it). */
    suspend fun calendar(
        days: Int = CalendarAgenda.DAYS,
        daysBack: Int = CalendarAgenda.DAYS_BACK,
        force: Boolean = false,
    ): LanternResult<Calendar> = scoped {
        val params = days to daysBack
        if (!force) {
            calendarCache?.let { (cachedParams, value, savedAt) ->
                if (cachedParams == params && System.currentTimeMillis() - savedAt < pageTtlMs) {
                    return@scoped LanternResult.Ok(value)
                }
            }
        }
        api.calendar(days, daysBack).also {
            if (it is LanternResult.Ok) calendarCache = Triple(params, it.value, System.currentTimeMillis())
        }
    }

    /** "Overrask mig": never cached, a new pick each time. */
    suspend fun surprise(type: String? = null, maxMinutes: Int? = null): LanternResult<SurprisePick> =
        scoped { api.surprise(type, maxMinutes) }

    private val _listsVersion = MutableStateFlow(0)

    /** Moves on whenever a list changed, so "Mine lister" can ask again. */
    val listsVersion: StateFlow<Int> = _listsVersion.asStateFlow()

    /** A list changed (an item added elsewhere): fetch the lists again next time. */
    fun invalidateLists() {
        listsCache = null
        _listsVersion.value += 1
    }

    fun clear() {
        brands.clear()
        collections.clear()
        listsCache = null
        calendarCache = null
    }

    private suspend inline fun <T> scoped(block: () -> LanternResult<T>): LanternResult<T> {
        profile.current() ?: return LanternResult.Err(ApiFailure.Unauthorized)
        return block()
    }
}

/** Where recent searches are kept: per profile, newest first. */
interface RecentSearchStore {
    fun read(key: String): List<String>
    fun write(key: String, values: List<String>)

    /** In memory only: tests and previews. */
    class InMemory : RecentSearchStore {
        private val map = HashMap<String, List<String>>()
        override fun read(key: String) = map[key].orEmpty()
        override fun write(key: String, values: List<String>) {
            map[key] = values
        }
    }
}

/** [RecentSearchStore] in the app's shared preferences, one line per search. */
class PrefsRecentSearchStore(context: Context) : RecentSearchStore {
    private val prefs: SharedPreferences = context.getSharedPreferences("lantern_recent_searches", Context.MODE_PRIVATE)
    override fun read(key: String): List<String> =
        prefs.getString(key, null)?.split('\n')?.filter { it.isNotBlank() }.orEmpty()

    override fun write(key: String, values: List<String>) {
        prefs.edit().putString(key, values.joinToString("\n")).apply()
    }
}

/**
 * The searches the person ran (the text they opened a result from or
 * submitted), newest first, at most [max], per profile. Kept on the device
 * only; signing out of a profile does not mix them with another's.
 */
class RecentSearches(
    private val store: RecentSearchStore,
    private val profile: ProfileScopeTracker,
    private val max: Int = 8,
) {
    private val _items = MutableStateFlow<List<String>>(emptyList())
    val items: StateFlow<List<String>> = _items.asStateFlow()

    init {
        profile.onChange { _, now -> _items.value = now?.let { store.read(storeKey(it)) }.orEmpty() }
        profile.key.value?.let { _items.value = store.read(storeKey(it)) }
    }

    /** Reads the current profile's list (call when search opens). */
    suspend fun refresh() {
        val key = profile.current() ?: return
        _items.value = store.read(storeKey(key))
    }

    fun add(text: String) {
        val key = profile.key.value ?: return
        val next = remember(_items.value, text, max)
        if (next == _items.value) return
        _items.value = next
        store.write(storeKey(key), next)
    }

    fun remove(text: String) {
        val key = profile.key.value ?: return
        val next = _items.value.filterNot { it.equals(text.trim(), ignoreCase = true) }
        _items.value = next
        store.write(storeKey(key), next)
    }

    fun clear() {
        val key = profile.key.value ?: return
        _items.value = emptyList()
        store.write(storeKey(key), emptyList())
    }

    companion object {
        /** [text] first, an earlier copy (any case) dropped, at most [max]; blank or one-letter text is not kept. */
        fun remember(current: List<String>, text: String, max: Int): List<String> {
            val clean = text.trim().replace(Regex("\\s+"), " ")
            if (clean.length < 2) return current
            return (listOf(clean) + current.filterNot { it.equals(clean, ignoreCase = true) }).take(max)
        }

        private fun storeKey(profileKey: String) = "recent:" + PageDiskCache.sha256(profileKey).take(16)
    }
}
