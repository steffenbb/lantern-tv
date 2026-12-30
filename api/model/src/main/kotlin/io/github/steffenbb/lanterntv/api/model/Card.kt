package io.github.steffenbb.lanterntv.api.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A title (or episode, person …) ready to draw: no further lookups needed. */
@Serializable
data class Card(
    /** Silo content id, e.g. "series-tvdb-433637". */
    val id: String,
    val kind: CardKind,
    val title: String,
    val originalTitle: String? = null,
    val year: Int? = null,
    val artwork: Artwork = Artwork(),
    /** 0.0–1.0 watched, for progress bars. */
    val progress: Float? = null,
    /** Small facts under the title: "S2:E5", "12 min tilbage", "1 t 52 min". */
    val meta: List<String> = emptyList(),
    val badges: List<String> = emptyList(),
    /** One line shown on focus: "Ny sæson", "Mest gensete i huset". */
    val callout: String? = null,
    /** Taste match 0–100, when known. */
    val match: Int? = null,
    val rating: Ratings? = null,
    val friends: List<Friend> = emptyList(),
    val action: Action = Action.OpenDetail(id),
    val impressionToken: String? = null,
    /**
     * The plot: whole on hero cards and title pages; on row cards cut to
     * about 150 characters (at a sentence or a word, with "…"), enough for
     * the TV's detail area and small enough to keep pages light.
     */
    val overview: String? = null,
    /**
     * When the card's news happened or happens, ISO 8601: an episode's air
     * date (upcoming), when a season or title came, a request was made.
     * On "Nyt og kommende" (page "new").
     */
    val date: String? = null,
    /**
     * A local trailer the card may play muted when focused (hero cards and
     * the title page's card; null elsewhere). Play [Trailer.contentId] with
     * the Silo player: Silo streams need a playback session, so there is no
     * plain URL.
     */
    val preview: Trailer? = null,
    /** A studio or network logo, on [CardKind.BRAND] cards. */
    val logo: String? = null,
    /**
     * A friend recommended this title to the user (the home row
     * "friend_recs", "Anbefalet af venner"): who, their note, and the id
     * POST /v1/recommendations/{id} takes ("dismiss" takes it off Home).
     */
    val recommendation: RecommendationRef? = null,
    // Facts as data, so the apps can lay them out themselves (meta keeps the
    // ready-made strings for older apps). Each is null when not known.
    /** The age rating as the source gives it ("15", "PG-13", "A"). */
    val ageRating: String? = null,
    /** Seasons a series has (on the server). */
    val seasons: Int? = null,
    /** Episodes of a series the profile has not watched yet. */
    val newEpisodes: Int? = null,
    /** When the title came on the server, ISO 8601. */
    val addedAt: String? = null,
    /** On an episode card (continue watching, "Nyt og kommende"): the episode's own title; [title] is the series'. */
    val episodeTitle: String? = null,
    /** Hero cards: the reasons behind today's pick ("Du gav Borgen 9", …), each a short sentence. */
    val why: List<String> = emptyList(),
    /** Raw recommendation reason from Lantern Track, preserved even when callout holds a request label or callout. */
    val because: String? = null,
    /** Request state key from Lantern Track when present (e.g. "pending", "available"). */
    val requestState: String? = null,
    /** Original language (ISO 639-1), when known. */
    val language: String? = null,
    /** Production countries (ISO 3166-1), when known. */
    val countries: List<String> = emptyList(),
)

/** Who recommended a card's title to the user, and what they wrote. */
@Serializable
data class RecommendationRef(
    val id: String,
    val from: FriendRef,
    val note: String? = null,
    /** ISO 8601. */
    val at: String? = null,
)

@Serializable
enum class CardKind {
    @SerialName("movie") MOVIE,
    @SerialName("series") SERIES,
    @SerialName("season") SEASON,
    @SerialName("episode") EPISODE,
    @SerialName("person") PERSON,
    @SerialName("collection") COLLECTION,
    @SerialName("mood") MOOD,
    /** A studio or TV network: draw [Card.logo] on a tile. Opens with [Action.OpenBrand]. */
    @SerialName("brand") BRAND,
    /** One of the user's lists. Opens with [Action.OpenList]. */
    @SerialName("list") LIST,
}

/**
 * Image links sized for the device that asked. [thumbHash] is drawn while
 * the image loads; [color] tints backdrops and gradients ("#1a2b3c").
 */
@Serializable
data class Artwork(
    val poster: String? = null,
    val backdrop: String? = null,
    /** A blurred, dimmed backdrop for the TV's ambient background. */
    val ambient: String? = null,
    /** Title logo with a transparent background. */
    val logo: String? = null,
    val logoIsDark: Boolean = false,
    val still: String? = null,
    val thumbHash: String? = null,
    val color: String? = null,
)

@Serializable
data class Ratings(
    /** IMDb, 0–10. */
    val imdb: Float? = null,
    val tmdb: Float? = null,
    /** The user's own rating, 1–10. */
    val mine: Int? = null,
    /** Friends' average, 1–10. */
    val friends: Float? = null,
    // Silo's Rotten Tomatoes ratings (docs/lantern/ratings.md) -----------
    /** Rotten Tomatoes' Tomatometer (critics), percent. */
    val rtCritics: Int? = null,
    /** Rotten Tomatoes' Popcornmeter (audience), percent. */
    val rtAudience: Int? = null,
    /** Trakt, percent (Lantern Track's Trakt read). */
    val trakt: Int? = null,
    /**
     * Title pages: the Tomatometer's state from the score, "fresh" (60 %
     * and up) or "rotten". Never "Certified Fresh": Silo does not say.
     */
    val rtState: String? = null,
)

@Serializable
data class Friend(
    val name: String,
    val avatar: String? = null,
    val rating: Int? = null,
)

/** What pressing a card does. Unknown actions open the title page. */
@Serializable
sealed interface Action {
    @Serializable
    @SerialName("open_detail")
    data class OpenDetail(val id: String) : Action

    @Serializable
    @SerialName("play")
    data class Play(val id: String, val resumeSeconds: Long? = null) : Action

    @Serializable
    @SerialName("open_row")
    data class OpenRow(val rowId: String) : Action

    @Serializable
    @SerialName("open_person")
    data class OpenPerson(val personId: String) : Action

    /**
     * Open the whole catalog of one type ("movie" or "tv") as a sortable,
     * filterable grid, optionally starting with a genre chosen.
     *
     * [type] is "catalogType" on the wire: "type" is the actions' class
     * discriminator, and a property of that name cannot be serialized.
     */
    @Serializable
    @SerialName("open_catalog")
    data class OpenCatalog(@SerialName("catalogType") val type: String, val genre: String? = null) : Action

    /** A studio's or network's page: GET /v1/brands/{brandId}. */
    @Serializable
    @SerialName("open_brand")
    data class OpenBrand(val brandId: String) : Action

    /** A film series' page: GET /v1/collections/{collectionId}. */
    @Serializable
    @SerialName("open_collection")
    data class OpenCollection(val collectionId: String) : Action

    /** One of the user's lists: GET /v1/lists/{listId}. */
    @Serializable
    @SerialName("open_list")
    data class OpenList(val listId: String) : Action

    /** Mood search: GET /v1/mood?q={query}. */
    @Serializable
    @SerialName("open_mood")
    data class OpenMood(val query: String) : Action
}
