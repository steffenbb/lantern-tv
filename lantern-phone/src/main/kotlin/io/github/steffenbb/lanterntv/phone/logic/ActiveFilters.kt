package io.github.steffenbb.lanterntv.phone.logic

import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Facets
import io.github.steffenbb.lanterntv.api.model.Filter
import io.github.steffenbb.lanterntv.api.model.Watched

/** The filter groups of "Se alle", in the order the bar shows them. */
enum class FilterGroup {
    TYPE, GENRE, DECADE, RUNTIME, LANGUAGE, COUNTRY, AGE, MIN_RATING, WATCHED, MY_LIST, QUALITY, FRIENDS;
}

/** Runtime choices: under 90 min, 90–120 min, over 2 hours. */
enum class RuntimeBand(val min: Int?, val max: Int?) {
    SHORT(null, 89),
    MEDIUM(90, 120),
    LONG(121, null);

    companion object {
        fun of(filter: Filter): RuntimeBand? =
            entries.firstOrNull { it.min == filter.runtimeMinMinutes && it.max == filter.runtimeMaxMinutes }
    }
}

/** One removable chip under the filter bar: what it says and what removing it leaves. */
sealed interface ActiveFilter {
    val group: FilterGroup

    /** The filter without this chip. */
    fun remove(filter: Filter): Filter

    data class Kind(val kind: CardKind) : ActiveFilter {
        override val group = FilterGroup.TYPE
        override fun remove(filter: Filter) = filter.copy(kinds = filter.kinds - kind)
    }

    data class Genre(val genre: String) : ActiveFilter {
        override val group = FilterGroup.GENRE
        override fun remove(filter: Filter) = filter.copy(genres = filter.genres - genre)
    }

    data class Decade(val from: Int?, val to: Int?) : ActiveFilter {
        override val group = FilterGroup.DECADE
        override fun remove(filter: Filter) = filter.copy(yearFrom = null, yearTo = null)
    }

    data class Runtime(val band: RuntimeBand?, val min: Int?, val max: Int?) : ActiveFilter {
        override val group = FilterGroup.RUNTIME
        override fun remove(filter: Filter) = filter.copy(runtimeMinMinutes = null, runtimeMaxMinutes = null)
    }

    data class Language(val code: String) : ActiveFilter {
        override val group = FilterGroup.LANGUAGE
        override fun remove(filter: Filter) = filter.copy(languages = filter.languages - code)
    }

    data class Age(val rating: String) : ActiveFilter {
        override val group = FilterGroup.AGE
        override fun remove(filter: Filter) = filter.copy(maxAgeRating = null)
    }

    data class MinRating(val rating: Float) : ActiveFilter {
        override val group = FilterGroup.MIN_RATING
        override fun remove(filter: Filter) = filter.copy(minRating = null)
    }

    data class Seen(val watched: Watched) : ActiveFilter {
        override val group = FilterGroup.WATCHED
        override fun remove(filter: Filter) = filter.copy(watched = Watched.ANY)
    }

    data class MyList(val on: Boolean) : ActiveFilter {
        override val group = FilterGroup.MY_LIST
        override fun remove(filter: Filter) = filter.copy(onMyList = null)
    }

    data class Quality(val value: String) : ActiveFilter {
        override val group = FilterGroup.QUALITY
        override fun remove(filter: Filter) = filter.copy(quality = filter.quality - value)
    }

    data class Friends(val seen: Boolean) : ActiveFilter {
        override val group = FilterGroup.FRIENDS
        override fun remove(filter: Filter) = filter.copy(friendsSeen = null)
    }

    data class Country(val code: String) : ActiveFilter {
        override val group = FilterGroup.COUNTRY
        override fun remove(filter: Filter) = filter.copy(countries = filter.countries - code)
    }

    companion object {
        /** Every chip [filter] sets, in bar order; one per value for multi-choice groups. */
        fun of(filter: Filter): List<ActiveFilter> = buildList {
            filter.kinds.sortedBy { it.ordinal }.forEach { add(Kind(it)) }
            filter.genres.sorted().forEach { add(Genre(it)) }
            if (filter.yearFrom != null || filter.yearTo != null) add(Decade(filter.yearFrom, filter.yearTo))
            if (filter.runtimeMinMinutes != null || filter.runtimeMaxMinutes != null) {
                add(Runtime(RuntimeBand.of(filter), filter.runtimeMinMinutes, filter.runtimeMaxMinutes))
            }
            filter.languages.sorted().forEach { add(Language(it)) }
            filter.countries.sorted().forEach { add(Country(it)) }
            filter.maxAgeRating?.let { add(Age(it)) }
            filter.minRating?.let { add(MinRating(it)) }
            if (filter.watched != Watched.ANY) add(Seen(filter.watched))
            filter.onMyList?.let { add(MyList(it)) }
            filter.quality.sorted().forEach { add(Quality(it)) }
            filter.friendsSeen?.let { add(Friends(it)) }
        }
    }
}

object FilterBar {
    /**
     * The groups the bar offers for a row: the facet groups only when the row
     * has values for them (zero counts are already gone), the rest always.
     */
    fun groups(facets: Facets, includeType: Boolean = true): List<FilterGroup> = FilterGroup.entries.filter { group ->
        when (group) {
            FilterGroup.TYPE -> includeType
            FilterGroup.COUNTRY -> facets.countries.isNotEmpty()
            FilterGroup.GENRE -> facets.genres.isNotEmpty()
            FilterGroup.DECADE -> facets.decades.isNotEmpty()
            FilterGroup.LANGUAGE -> facets.languages.isNotEmpty()
            FilterGroup.QUALITY -> facets.quality.isNotEmpty()
            else -> true
        }
    }

    /** Whether [group] has a value in [filter] (its chip is drawn as selected). */
    fun isActive(group: FilterGroup, filter: Filter): Boolean = ActiveFilter.of(filter).any { it.group == group }

    /** Facet values best first: by count, then name. */
    fun <K : Comparable<K>> ordered(values: Map<K, Int>): List<Pair<K, Int>> =
        values.entries.sortedWith(compareByDescending<Map.Entry<K, Int>> { it.value }.thenBy { it.key }).map { it.key to it.value }

    /** Decades newest first. */
    fun decades(facets: Facets): List<Pair<Int, Int>> = facets.decades.entries.sortedByDescending { it.key }.map { it.key to it.value }

    /** The age ratings the sheet offers ("Op til …"). */
    val ageRatings = listOf("A", "7", "11", "15")

    /** Minimum rating steps. */
    val minRatings = listOf(6f, 7f, 8f)

    /** Country name for an ISO 3166-1 code, in [lang]; the code when unknown. */
    fun countryName(code: String, lang: String = "da"): String =
        io.github.steffenbb.lanterntv.core.ui.LanternLabels.country(code, java.util.Locale.forLanguageTag(lang))

    /**
     * The "Op til …" choices with how many titles each lets through: the
     * facet counts summed up to that rating. Null counts when the grid has
     * no age facet.
     */
    fun ageOptions(facets: Facets): List<Pair<String, Int?>> {
        if (facets.ageRatings.isEmpty()) return ageRatings.map { it to null }
        var sum = 0
        return ageRatings.map { rating ->
            sum += facets.ageRatings[rating] ?: 0
            rating to sum
        }
    }

    /** Language name for an ISO 639-1 code, in [lang]; the code when unknown. */
    fun languageName(code: String, lang: String = "da"): String {
        val name = java.util.Locale.forLanguageTag(code).getDisplayLanguage(java.util.Locale.forLanguageTag(lang))
        return if (name.isNullOrBlank() || name == code) code.uppercase() else name.replaceFirstChar { it.titlecase() }
    }
}
