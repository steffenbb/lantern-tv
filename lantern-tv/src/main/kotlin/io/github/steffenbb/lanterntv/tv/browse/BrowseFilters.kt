package io.github.steffenbb.lanterntv.tv.browse

import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Filter
import io.github.steffenbb.lanterntv.api.model.Sort
import io.github.steffenbb.lanterntv.api.model.Watched

/** One applied filter, shown as a removable chip above the grid. */
sealed interface ActiveFilter {
    data class Kind(val kind: CardKind) : ActiveFilter
    data class Genre(val genre: String) : ActiveFilter
    data class Decade(val from: Int?, val to: Int?) : ActiveFilter
    data class Runtime(val min: Int?, val max: Int?) : ActiveFilter
    data class Language(val code: String) : ActiveFilter
    data class Country(val code: String) : ActiveFilter
    data class Age(val rating: String) : ActiveFilter
    data class MinRating(val rating: Float) : ActiveFilter
    data class WatchedState(val watched: Watched) : ActiveFilter
    data class OnMyList(val value: Boolean) : ActiveFilter
    data class Quality(val value: String) : ActiveFilter
    data class FriendsSeen(val value: Boolean) : ActiveFilter
}

/** The length presets of the filter sheet. */
enum class RuntimePreset(val min: Int?, val max: Int?) {
    SHORT(null, 89),
    MEDIUM(90, 120),
    LONG(121, null),
    ;

    companion object {
        fun of(min: Int?, max: Int?): RuntimePreset? = entries.firstOrNull { it.min == min && it.max == max }
    }
}

object BrowseFilters {
    /** The chips for [filter], in the sheet's order. */
    fun active(filter: Filter): List<ActiveFilter> = buildList {
        filter.kinds.sortedBy { it.ordinal }.forEach { add(ActiveFilter.Kind(it)) }
        filter.genres.sorted().forEach { add(ActiveFilter.Genre(it)) }
        if (filter.yearFrom != null || filter.yearTo != null) add(ActiveFilter.Decade(filter.yearFrom, filter.yearTo))
        if (filter.runtimeMinMinutes != null || filter.runtimeMaxMinutes != null) {
            add(ActiveFilter.Runtime(filter.runtimeMinMinutes, filter.runtimeMaxMinutes))
        }
        filter.languages.sorted().forEach { add(ActiveFilter.Language(it)) }
        filter.countries.sorted().forEach { add(ActiveFilter.Country(it)) }
        filter.maxAgeRating?.let { add(ActiveFilter.Age(it)) }
        filter.minRating?.let { add(ActiveFilter.MinRating(it)) }
        if (filter.watched != Watched.ANY) add(ActiveFilter.WatchedState(filter.watched))
        filter.onMyList?.let { add(ActiveFilter.OnMyList(it)) }
        filter.quality.sorted().forEach { add(ActiveFilter.Quality(it)) }
        filter.friendsSeen?.let { add(ActiveFilter.FriendsSeen(it)) }
    }

    /** [filter] without [chip]. */
    fun remove(filter: Filter, chip: ActiveFilter): Filter = when (chip) {
        is ActiveFilter.Kind -> filter.copy(kinds = filter.kinds - chip.kind)
        is ActiveFilter.Genre -> filter.copy(genres = filter.genres - chip.genre)
        is ActiveFilter.Decade -> filter.copy(yearFrom = null, yearTo = null)
        is ActiveFilter.Runtime -> filter.copy(runtimeMinMinutes = null, runtimeMaxMinutes = null)
        is ActiveFilter.Language -> filter.copy(languages = filter.languages - chip.code)
        is ActiveFilter.Country -> filter.copy(countries = filter.countries - chip.code)
        is ActiveFilter.Age -> filter.copy(maxAgeRating = null)
        is ActiveFilter.MinRating -> filter.copy(minRating = null)
        is ActiveFilter.WatchedState -> filter.copy(watched = Watched.ANY)
        is ActiveFilter.OnMyList -> filter.copy(onMyList = null)
        is ActiveFilter.Quality -> filter.copy(quality = filter.quality - chip.value)
        is ActiveFilter.FriendsSeen -> filter.copy(friendsSeen = null)
    }

    fun <T> Set<T>.toggled(value: T): Set<T> = if (value in this) this - value else this + value

    /** Facet values worth showing: count above zero, most first, then by name. */
    fun <K : Comparable<K>> visible(facet: Map<K, Int>): List<Pair<K, Int>> =
        facet.filterValues { it > 0 }.entries.sortedWith(compareByDescending<Map.Entry<K, Int>> { it.value }.thenBy { it.key }).map { it.key to it.value }
}

