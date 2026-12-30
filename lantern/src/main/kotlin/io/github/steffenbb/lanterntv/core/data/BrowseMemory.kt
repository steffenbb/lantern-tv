package io.github.steffenbb.lanterntv.core.data

import io.github.steffenbb.lanterntv.api.model.Filter
import io.github.steffenbb.lanterntv.api.model.Sort
import java.util.concurrent.ConcurrentHashMap

/** A sort and filters chosen in a grid, remembered for the next grid of the same kind. */
data class RememberedBrowse(val sort: Sort, val filter: Filter)

/**
 * The sort and filters last chosen per row kind (and per catalog type), for
 * the app session only: open "Se alle" on any "Fordi du så …" row and it
 * starts the way the last one was left. Held in memory, emptied on a profile
 * switch; "Nulstil" ([forget]) clears one key.
 *
 * Keys come from [keyForRow] and [keyForCatalog].
 */
class BrowseMemory(profile: ProfileScopeTracker? = null) {
    private val store = ConcurrentHashMap<String, RememberedBrowse>()

    init {
        profile?.onChange { _, _ -> store.clear() }
    }

    operator fun get(key: String): RememberedBrowse? = store[key]

    /** Remembers [sort] and [filter] for [key]; the defaults (nothing chosen) forget it. */
    fun remember(key: String, sort: Sort, filter: Filter, defaultSort: Sort) {
        if (sort == defaultSort && filter.isEmpty) store.remove(key) else store[key] = RememberedBrowse(sort, filter)
    }

    fun forget(key: String) {
        store.remove(key)
    }

    fun clear() = store.clear()

    companion object {
        /**
         * The base kind of a row id or kind: the part after the last '.' and
         * before the first ':'. "movie.theme:2" → "theme", "because:42" →
         * "because", "top10" → "top10".
         */
        fun baseKind(rowIdOrKind: String): String =
            rowIdOrKind.substringBefore(':').substringAfterLast('.').ifBlank { rowIdOrKind }

        fun keyForRow(rowIdOrKind: String): String = "row/${baseKind(rowIdOrKind)}"

        /** The catalog of [type] ("movie" or "tv") has its own memory. */
        fun keyForCatalog(type: String): String = "catalog/$type"
    }
}
