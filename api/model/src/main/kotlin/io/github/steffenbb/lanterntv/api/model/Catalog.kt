package io.github.steffenbb.lanterntv.api.model

import kotlinx.serialization.Serializable

/**
 * The whole catalog of one type, as the signed-in profile may see it in Silo,
 * from Lantern Track's copy:
 *
 * - GET /v1/catalog/{type}?sort=&cursor=&limit=&<filters> → [BrowsePage]
 *   (rowId "catalog:movie" / "catalog:tv"; the same filter params as rows;
 *   sorts include [Sort.POPULAR]; facets over the whole catalog).
 * - GET /v1/catalog/{type}/genres → [Genres], for genre tiles and chips.
 *
 * The Film and Serier pages (GET /v1/pages/movie and /v1/pages/tv) carry a
 * genres row (kind "genres", style [Style.MOOD]) whose cards open the catalog
 * with [Action.OpenCatalog], and an "Alle film" / "Alle serier" entry.
 */
@Serializable
data class Genres(
    val type: String,
    val genres: List<Genre>,
)

@Serializable
data class Genre(
    /** The genre as filters use it (Danish name on Danish answers). */
    val name: String,
    val count: Int,
    /** A backdrop of a popular title in the genre, for genre tiles. */
    val backdrop: String? = null,
    val color: String? = null,
)

/** POST /v1/people/{personId}/follow: follow the person (true) or stop (false). */
@Serializable
data class FollowRequest(val follow: Boolean)

/** The answer to [FollowRequest]. */
@Serializable
data class FollowState(val ok: Boolean = true, val following: Boolean)

/** An award received by a person (e.g. Oscar, Emmy, Bodil) from Wikidata. */
@Serializable
data class PersonAward(
    val award: String,
    val work: String? = null,
    val year: Int? = null,
    val contentId: String? = null,
    /** "movie" or "tv" so clicking TV/Emmy awards opens a series instead of hardcoding movie. */
    val mediaType: String? = null,
)

/** A movie franchise/collection featuring titles by this person that the profile can see. */
@Serializable
data class PersonCollection(
    val id: String,
    val name: String,
    val total: Int = 0,
    val seen: Int = 0,
    val poster: String? = null,
    val backdrop: String? = null,
    val items: List<Card> = emptyList(),
)

/**
 * GET /v1/people/{personId}: an actor or director and their titles that the
 * profile can watch. [personId] is TMDB's person id, as [Person.id] and
 * [Action.OpenPerson] carry it.
 */
@Serializable
data class PersonPage(
    val id: String,
    val name: String,
    val photo: String? = null,
    val biography: String? = null,
    val knownFor: String? = null,
    val birthYear: Int? = null,
    val deathYear: Int? = null,
    val placeOfBirth: String? = null,
    val seenCount: Int = 0,
    val totalInSilo: Int = 0,
    /** Whether the user follows this person in Lantern Track. */
    val following: Boolean = false,
    /** Notable awards (Oscar, Emmy, Golden Globe, BAFTA, Bodil, Robert, ...). */
    val awards: List<PersonAward> = emptyList(),
    /** Total notable awards count for badge summaries. */
    val awardsCount: Int = 0,
    /** Major awards count (Oscar/Emmy/Golden Globe/BAFTA/Bodil/Robert). */
    val majorAwardsCount: Int = 0,
    /** Movie franchises/collections this person has starred in or directed. */
    val collections: List<PersonCollection> = emptyList(),
    /** Frequent collaborators ("Often works with") derived from shared Silo credits. */
    val collaborators: List<Person> = emptyList(),
    /** Upcoming or not-in-Silo credits the user can request. */
    val requestable: List<Card> = emptyList(),
    /** Rows such as "Som skuespiller", "Som instruktør", newest first. */
    val rows: List<Row> = emptyList(),
)
