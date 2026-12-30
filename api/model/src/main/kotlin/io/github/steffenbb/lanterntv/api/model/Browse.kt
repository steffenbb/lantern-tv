package io.github.steffenbb.lanterntv.api.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A row opened full screen ("Se alle"), sorted and filtered on the server.
 * The same grid serves Film, Serier, Min liste, a person's titles and search.
 */
@Serializable
data class BrowseQuery(
    val sort: Sort = Sort.RECOMMENDED,
    val filter: Filter = Filter(),
    val cursor: String? = null,
    val limit: Int = 60,
)

@Serializable
enum class Sort {
    /** The row's own order. */
    @SerialName("recommended") RECOMMENDED,
    @SerialName("match") MATCH,
    @SerialName("added") ADDED,
    @SerialName("released") RELEASED,
    @SerialName("rating") RATING,
    @SerialName("friends") FRIENDS,
    @SerialName("shortest") SHORTEST,
    @SerialName("longest") LONGEST,
    @SerialName("title") TITLE,
    /** Most watched now (Lantern Track, Trakt and TMDB popularity). For the catalog. */
    @SerialName("popular") POPULAR,
    /** Rotten Tomatoes' critics, then audience; titles without one last. */
    @SerialName("rt") ROTTEN_TOMATOES,
    /** IMDb's rating; titles without one last. */
    @SerialName("imdb") IMDB,
    /** Min liste: newest on the list first. Offered only with `onMyList=true`. */
    @SerialName("list_added") LIST_ADDED,
}

@Serializable
data class Filter(
    val kinds: Set<CardKind> = emptySet(),
    val genres: Set<String> = emptySet(),
    val yearFrom: Int? = null,
    val yearTo: Int? = null,
    val runtimeMinMinutes: Int? = null,
    val runtimeMaxMinutes: Int? = null,
    /** ISO 639-1 codes of the original language. */
    val languages: Set<String> = emptySet(),
    /** ISO 3166-1 codes. */
    val countries: Set<String> = emptySet(),
    /** Highest Danish age rating allowed: "A", "7", "11", "15". */
    val maxAgeRating: String? = null,
    val minRating: Float? = null,
    val watched: Watched = Watched.ANY,
    val onMyList: Boolean? = null,
    /** "4k", "hdr", "dolby_vision". */
    val quality: Set<String> = emptySet(),
    val friendsSeen: Boolean? = null,
) {
    val isEmpty: Boolean get() = this == Filter()
}

@Serializable
enum class Watched {
    @SerialName("any") ANY,
    @SerialName("unwatched") UNWATCHED,
    @SerialName("watched") WATCHED,
    @SerialName("started") STARTED,
}

/** A page of a browsed row, with the choices that make sense for it. */
@Serializable
data class BrowsePage(
    val rowId: String,
    val title: String,
    val items: List<Card>,
    val total: Int,
    val cursor: String? = null,
    val sorts: List<Sort> = Sort.entries,
    /** Filter values present in the row, with counts, for the filter sheet. */
    val facets: Facets = Facets(),
)

@Serializable
data class Facets(
    val genres: Map<String, Int> = emptyMap(),
    val decades: Map<Int, Int> = emptyMap(),
    val languages: Map<String, Int> = emptyMap(),
    val quality: Map<String, Int> = emptyMap(),
    /** ISO 3166-1 country codes. */
    val countries: Map<String, Int> = emptyMap(),
    /** Danish age ratings: "A", "7", "11", "15". */
    val ageRatings: Map<String, Int> = emptyMap(),
)
