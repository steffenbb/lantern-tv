package io.github.steffenbb.lanterntv.api.lanterntrack

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Lantern Track's app API answers (yamtrack integrations/app_api.py). Only
// what this service reads; unknown fields are ignored.

@Serializable
data class ThFriend(
    val name: String,
    val rating: Double? = null,
)

/** card_json: a title as the apps show it. */
@Serializable
data class ThCard(
    val id: String,
    @SerialName("media_type") val mediaType: String? = null,
    @SerialName("tmdb_id") val tmdbId: String? = null,
    val title: String? = null,
    @SerialName("original_title") val originalTitle: String? = null,
    val year: Int? = null,
    val overview: String? = null,
    val genres: List<String> = emptyList(),
    /** Minutes. */
    val runtime: Int? = null,
    /** TMDB average, 0–10. */
    val rating: Double? = null,
    @SerialName("content_rating") val contentRating: String? = null,
    val poster: String? = null,
    val backdrop: String? = null,
    @SerialName("added_at") val addedAt: String? = null,
    val match: Double? = null,
    val seen: Boolean? = null,
    val planned: Boolean? = null,
    val because: String? = null,
    val friends: List<ThFriend> = emptyList(),
    /** Original language (ISO 639-1) and production countries (ISO 3166-1). */
    val language: String? = null,
    val countries: List<String> = emptyList(),
    // A genre card of the Film / Serier pages' genre row (media_type "genre").
    val genre: String? = null,
    /** The catalog a genre card opens: "movie" or "tv". */
    val type: String? = null,
    val count: Int? = null,
    val color: String? = null,
    // "Nyt og kommende" (page "new")
    /** ISO 8601. */
    val date: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    @SerialName("episode_title") val episodeTitle: String? = null,
    @SerialName("request_state") val requestState: String? = null,
    @SerialName("request_state_label") val requestStateLabel: String? = null,
    /** A brand card (media_type "brand"): its logo. */
    val logo: String? = null,
    /** Silo's IMDb, TMDB and Rotten Tomatoes ratings (integrations.silo_ratings), null when none is known. */
    val ratings: ThRatings? = null,
    /** On the home row "friend_recs": who recommended it. */
    val recommendation: ThRecommendationRef? = null,
    /** A series' seasons on the server. */
    val seasons: Int? = null,
    /** A series' episodes the user has not watched. */
    val unplayed: Int? = null,
    /** Hero cards: a short line to print on the hero ("Mørk krimi", "Anna gav den 9.5"). */
    val callout: String? = null,
    /** The daily pick on the hero: why it was picked. */
    val why: List<String> = emptyList(),
    /** A mood card (media_type "mood"): query for GET /v1/mood?q=. */
    val query: String? = null,
)

/** card_json's "ratings": Silo's ratings as Lantern Track keeps them, each null when unknown. */
@Serializable
data class ThRatings(
    val imdb: Double? = null,
    @SerialName("rt_critics") val rtCritics: Int? = null,
    @SerialName("rt_audience") val rtAudience: Int? = null,
    val tmdb: Double? = null,
    val trakt: Int? = null,
)

/** A title page's "ratings_detail" entry. */
@Serializable
data class ThRatingDetail(
    val value: Double? = null,
    val votes: Long? = null,
    val state: String? = null,
)

@Serializable
data class ThRecommendationRef(
    val id: String,
    val from: ThFriendRef,
    val note: String? = null,
    val at: String? = null,
)

@Serializable
data class ThReason(val kind: String, val text: String, val key: String? = null)

@Serializable
data class ThRow(
    val id: String,
    val kind: String = "",
    val title: String = "",
    val subtitle: String? = null,
    val reason: ThReason? = null,
    val seed: ThCard? = null,
    val style: String? = null,
    val items: List<ThCard> = emptyList(),
    @SerialName("lifetime_seconds") val lifetimeSeconds: Int? = null,
    val total: Int? = null,
    /** False for rows with no "Se alle" (the friends' recommendations). */
    val browsable: Boolean? = null,
    /** "taste_test" on the taste-test row. */
    val action: String? = null,
)

@Serializable
data class ThPage(
    val page: String,
    val lang: String? = null,
    @SerialName("catalog_ready") val catalogReady: Boolean = true,
    @SerialName("generated_at") val generatedAt: String? = null,
    /** False until Lantern Track knows the user's taste (cards have no match then). */
    @SerialName("taste_known") val tasteKnown: Boolean? = null,
    val hero: List<ThCard> = emptyList(),
    val rows: List<ThRow> = emptyList(),
    /** On Film / Serier: the whole catalog's type and size ("Alle film (N)"). */
    val catalog: ThCatalogInfo? = null,
)

@Serializable
data class ThCatalogInfo(val type: String, val total: Int = 0)

@Serializable
data class ThFacets(
    val genres: Map<String, Int> = emptyMap(),
    val decades: Map<String, Int> = emptyMap(),
    val languages: Map<String, Int> = emptyMap(),
    val countries: Map<String, Int> = emptyMap(),
    val ageRatings: Map<String, Int> = emptyMap(),
)

/** catalog/<type>: one page of the user's whole catalog of a type. */
@Serializable
data class ThCatalog(
    val type: String,
    val sort: String? = null,
    val total: Int = 0,
    val items: List<ThCard> = emptyList(),
    /** The next page's offset, or null on the last page. */
    val cursor: String? = null,
    /** Null when asked with facets=0. */
    val facets: ThFacets? = null,
)

@Serializable
data class ThGenre(
    val name: String,
    val count: Int = 0,
    val backdrop: String? = null,
    val color: String? = null,
)

@Serializable
data class ThGenres(val type: String, val genres: List<ThGenre> = emptyList())

@Serializable
data class ThPersonAward(
    val award: String = "",
    val work: String? = null,
    val year: Int? = null,
    @SerialName("content_id") val contentId: String? = null,
    @SerialName("media_type") val mediaType: String? = null,
)

@Serializable
data class ThPersonCollection(
    val id: String,
    val name: String = "",
    val total: Int = 0,
    val seen: Int = 0,
    val poster: String? = null,
    val backdrop: String? = null,
    val items: List<ThCard> = emptyList(),
)

@Serializable
data class ThCollaborator(
    val id: String = "",
    val name: String = "",
    val photo: String? = null,
    val character: String? = null,
)

/** people/<tmdb id>: a person and their titles in the user's Silo. */
@Serializable
data class ThPersonPage(
    val id: String,
    val name: String = "",
    val photo: String? = null,
    val biography: String? = null,
    @SerialName("known_for") val knownFor: String? = null,
    @SerialName("birth_year") val birthYear: Int? = null,
    @SerialName("death_year") val deathYear: Int? = null,
    @SerialName("place_of_birth") val placeOfBirth: String? = null,
    @SerialName("seen_count") val seenCount: Int = 0,
    @SerialName("total_in_silo") val totalInSilo: Int = 0,
    val following: Boolean = false,
    val awards: List<ThPersonAward> = emptyList(),
    @SerialName("awards_count") val awardsCount: Int? = null,
    @SerialName("major_awards_count") val majorAwardsCount: Int? = null,
    val collections: List<ThPersonCollection> = emptyList(),
    val collaborators: List<ThCollaborator> = emptyList(),
    val requestable: List<ThCard> = emptyList(),
    val rows: List<ThRow> = emptyList(),
)

@Serializable
data class ThPerson(
    @SerialName("tmdb_id") val tmdbId: String? = null,
    val name: String,
)

@Serializable
data class ThCollection(val id: String, val name: String)

/** A studio or network: id "company-<tmdb>" / "network-<tmdb>". */
@Serializable
data class ThBrandRef(val id: String? = null, val name: String, val logo: String? = null)

/** A film of a series: a card (or a bare request card) with its place in the series. */
@Serializable
data class ThCollectionPart(
    val card: ThCard,
    val number: Int = 0,
    val seen: Boolean = false,
    val current: Boolean = false,
    @SerialName("in_silo") val inSilo: Boolean = true,
)

/** discover.collection_box for the apps. */
@Serializable
data class ThCollectionBox(
    val id: String,
    val name: String,
    val poster: String? = null,
    val backdrop: String? = null,
    val seen: Int = 0,
    val total: Int = 0,
    @SerialName("next_id") val nextId: String? = null,
    val parts: List<ThCollectionPart> = emptyList(),
)

@Serializable
data class ThTracking(
    val tracked: Boolean = false,
    /** watching, completed, paused, dropped, planning. */
    val status: String? = null,
    val score: Double? = null,
    val progress: Int? = null,
    @SerialName("progress_total") val progressTotal: Int? = null,
    @SerialName("start_date") val startDate: String? = null,
    @SerialName("end_date") val endDate: String? = null,
    val notes: String? = null,
    val rewatches: Int? = null,
    val lists: List<String> = emptyList(),
)

@Serializable
data class ThBook(
    val title: String,
    val author: String? = null,
    val year: Int? = null,
    val cover: String? = null,
    @SerialName("work_id") val workId: String? = null,
)

@Serializable
data class ThFriendActivity(
    val name: String,
    val rating: Double? = null,
    val status: String? = null,
)

@Serializable
data class ThMine(
    val score: Double? = null,
    val status: String? = null,
)

/** titles/<id>: card_json plus the title page's extras. */
@Serializable
data class ThTitle(
    val id: String,
    @SerialName("media_type") val mediaType: String? = null,
    /** TMDB's id of the title (for ThemerrDB's theme songs). */
    @SerialName("tmdb_id") val tmdbIdRaw: kotlinx.serialization.json.JsonPrimitive? = null,
    /** A Danish title's Danish logo (TMDB). */
    val logo: String? = null,
    val title: String? = null,
    @SerialName("original_title") val originalTitle: String? = null,
    val year: Int? = null,
    val overview: String? = null,
    val genres: List<String> = emptyList(),
    val runtime: Int? = null,
    val rating: Double? = null,
    @SerialName("content_rating") val contentRating: String? = null,
    val poster: String? = null,
    val backdrop: String? = null,
    @SerialName("added_at") val addedAt: String? = null,
    val match: Double? = null,
    val seen: Boolean? = null,
    val planned: Boolean? = null,
    val because: String? = null,
    val friends: List<ThFriend> = emptyList(),
    val cast: List<ThPerson> = emptyList(),
    val directors: List<ThPerson> = emptyList(),
    val collection: ThCollection? = null,
    val countries: List<String> = emptyList(),
    val keywords: List<String> = emptyList(),
    val language: String? = null,
    @SerialName("in_silo") val inSilo: Boolean? = null,
    @SerialName("not_for_me") val notForMe: Boolean = false,
    @SerialName("friends_activity") val friendsActivity: List<ThFriendActivity> = emptyList(),
    val mine: ThMine? = null,
    @SerialName("more_like_this") val moreLikeThis: List<ThCard> = emptyList(),
    val studios: List<ThBrandRef> = emptyList(),
    val networks: List<ThBrandRef> = emptyList(),
    @SerialName("collection_box") val collectionBox: ThCollectionBox? = null,
    val tracking: ThTracking? = null,
    val following: Boolean = false,
    val book: ThBook? = null,
    val ratings: ThRatings? = null,
    @SerialName("ratings_detail") val ratingsDetail: Map<String, ThRatingDetail> = emptyMap(),
) {
    val tmdbId: String? get() = tmdbIdRaw?.content?.trim()?.takeIf { it.isNotEmpty() && it != "null" && it.all(Char::isDigit) }

    fun asCard() = ThCard(
        id = id, mediaType = mediaType, title = title, originalTitle = originalTitle, year = year,
        overview = overview, genres = genres, runtime = runtime, rating = rating, contentRating = contentRating,
        poster = poster, backdrop = backdrop, addedAt = addedAt, match = match, seen = seen, planned = planned,
        because = because, friends = friends, language = language, countries = countries, ratings = ratings, logo = logo,
    )
}

@Serializable
data class ThSmall(
    val id: String,
    val title: String? = null,
    val year: Int? = null,
    val poster: String? = null,
)

@Serializable
data class ThWhyFriends(
    val avg: Double? = null,
    val names: List<String> = emptyList(),
)

@Serializable
data class ThWhy(
    val id: String,
    val match: Double? = null,
    val points: List<String> = emptyList(),
    val like: ThSmall? = null,
    val also: ThSmall? = null,
    val friends: ThWhyFriends? = null,
    val rating: Double? = null,
    val votes: Int? = null,
    val picked: Boolean = false,
    val sentence: String? = null,
)

@Serializable
data class ThMoodChip(
    val key: String,
    val label: String,
    val value: String = "",
)

@Serializable
data class ThSearch(
    val query: String = "",
    val results: List<ThCard> = emptyList(),
    val suggestion: String? = null,
    val total: Int? = null,
    val top: ThSearchTop? = null,
    val people: List<ThSearchPerson> = emptyList(),
    @SerialName("person_titles") val personTitles: ThPersonTitles? = null,
    val collections: List<ThSearchCollection> = emptyList(),
    val genres: List<ThSearchGenre> = emptyList(),
    val simple: Boolean? = null,
    val understood: List<ThMoodChip> = emptyList(),
)

/** The best match: a title ("card") or a person. */
@Serializable
data class ThSearchTop(val kind: String, val person: ThSearchPerson? = null, val card: ThCard? = null)

@Serializable
data class ThSearchPerson(
    @SerialName("tmdb_id") val tmdbId: String,
    val name: String,
    val count: Int = 0,
    val score: Double? = null,
    val photo: String? = null,
)

@Serializable
data class ThPersonTitles(
    @SerialName("tmdb_id") val tmdbId: String,
    val name: String,
    val title: String,
    val items: List<ThCard> = emptyList(),
)

@Serializable
data class ThSearchCollection(
    val id: String,
    val name: String,
    val count: Int = 0,
    val poster: String? = null,
    val backdrop: String? = null,
)

@Serializable
data class ThSearchGenre(
    val name: String,
    val type: String,
    val count: Int = 0,
    val backdrop: String? = null,
    val color: String? = null,
)

@Serializable
data class ThPageVersion(
    val page: String = "",
    val version: String = "",
    @SerialName("generated_at") val generatedAt: String? = null,
)

@Serializable
data class ThBrand(
    val id: String,
    val kind: String = "",
    val name: String = "",
    val logo: String? = null,
    val country: String? = null,
    val count: Int = 0,
    val backdrop: String? = null,
)

@Serializable
data class ThBrands(
    val type: String = "movie",
    val brands: List<ThBrand> = emptyList(),
)

@Serializable
data class ThBrandCollection(
    val id: String,
    val name: String = "",
    val total: Int = 0,
    val seen: Int = 0,
    val poster: String? = null,
    val backdrop: String? = null,
)

@Serializable
data class ThBrandPage(
    val brand: ThBrand,
    @SerialName("seen_count") val seenCount: Int = 0,
    @SerialName("avg_rating") val avgRating: Float? = null,
    val collections: List<ThBrandCollection> = emptyList(),
    val rows: List<ThRow> = emptyList(),
)

@Serializable
data class ThLists(val items: List<ThList> = emptyList())

@Serializable
data class ThList(
    val id: String,
    val name: String,
    val description: String? = null,
    val smart: Boolean = false,
    val editable: Boolean = true,
    val owner: String? = null,
    val count: Int = 0,
    val posters: List<String> = emptyList(),
    val contains: Boolean? = null,
    val role: String? = null,
    val members: List<ThListMember> = emptyList(),
    @SerialName("can_delete") val canDelete: Boolean = false,
    @SerialName("can_manage") val canManage: Boolean = false,
    @SerialName("show_on_home") val showOnHome: Boolean = false,
    @SerialName("is_ai") val isAi: Boolean = false,
    @SerialName("ai_prompt") val aiPrompt: String? = null,
    @SerialName("ai_chips") val aiChips: List<ThMoodChip> = emptyList(),
    @SerialName("ai_media_type") val aiMediaType: String? = null,
    @SerialName("ai_last_refreshed") val aiLastRefreshed: String? = null,
)

@Serializable
data class ThListMember(
    val username: String,
    val name: String,
    val avatar: String? = null,
    val owner: Boolean = false,
)

@Serializable
data class ThListRow(
    val id: String,
    val title: String = "",
    val items: List<ThCard> = emptyList(),
    val total: Int = 0,
    val cursor: String? = null,
)

@Serializable
data class ThFriendRef(
    val username: String,
    val name: String,
    val avatar: String? = null,
    val match: Int? = null,
    val state: String? = null,
)

/** friends/hub. */
@Serializable
data class ThFriendsHub(
    val friends: List<ThFriendRef> = emptyList(),
    val incoming: List<ThFriendRequest> = emptyList(),
    val outgoing: List<ThFriendRequest> = emptyList(),
    val inbox: List<ThRecommendation> = emptyList(),
    val sent: List<ThRecommendation> = emptyList(),
    val unseen: Int = 0,
)

@Serializable
data class ThFriendRequest(val id: String, val user: ThFriendRef, val at: String? = null)

@Serializable
data class ThRecommendation(
    val id: String,
    val card: ThCard,
    val from: ThFriendRef? = null,
    val to: ThFriendRef? = null,
    val note: String? = null,
    val at: String? = null,
    val seen: Boolean = false,
    val thanked: Boolean = false,
    val dismissed: Boolean = false,
)

/** friends/user/<username>. */
@Serializable
data class ThFriendPage(
    val friend: ThFriendRef,
    val shares: Boolean = true,
    val match: Int? = null,
    val common: Int = 0,
    val counts: ThFriendCounts? = null,
    val watching: List<ThCard> = emptyList(),
    val recent: List<ThFriendTitle> = emptyList(),
    @SerialName("both_liked") val bothLiked: List<ThCard> = emptyList(),
    @SerialName("both_planned") val bothPlanned: List<ThCard> = emptyList(),
    val lists: List<ThList> = emptyList(),
)

@Serializable
data class ThFriendCounts(
    val films: Int = 0,
    val series: Int = 0,
    val episodes: Int = 0,
    val rated: Int = 0,
    val average: Double? = null,
)

@Serializable
data class ThFriendTitle(val card: ThCard, val score: Double? = null, val episode: String? = null)

@Serializable
data class ThPeople(val items: List<ThFriendRef> = emptyList())

@Serializable
data class ThFriendState(val state: String = "none", val ok: Boolean = true)

@Serializable
data class ThFriends(val items: List<ThFriendRef> = emptyList())

@Serializable
data class ThCalendarDay(
    val date: String,
    val items: List<ThCard> = emptyList(),
    val entries: List<ThCalendarEntry> = emptyList(),
)

@Serializable
data class ThCalendarEntry(
    val kind: String = "episode",
    val card: ThCard,
    val date: String,
    @SerialName("time_known") val timeKnown: Boolean = false,
    val season: Int? = null,
    val episode: Int? = null,
    @SerialName("episode_title") val episodeTitle: String? = null,
    @SerialName("episode_type") val episodeType: String? = null,
    val premiere: Boolean = false,
    val still: String? = null,
    val runtime: Int? = null,
    val aired: Boolean = false,
    @SerialName("play_id") val playId: String? = null,
)

@Serializable
data class ThCalendar(val days: List<ThCalendarDay> = emptyList())

@Serializable
data class ThSurprise(val card: ThCard, val reason: String? = null)

@Serializable
data class ThOk(val ok: Boolean = true, val following: Boolean? = null)

@Serializable
data class ThVisible(
    val version: String = "",
    val ids: List<String> = emptyList(),
)

@Serializable
data class ThFeedback(
    @SerialName("silo_username") val siloUsername: String,
    val action: String,
    @SerialName("content_id") val contentId: String = "",
    val value: Double? = null,
    /** For fewer_row / undo_fewer_row. */
    @SerialName("row_id") val rowId: String? = null,
    /** The row's reason.key, for fewer_row / undo_fewer_row. */
    @SerialName("row_key") val rowKey: String? = null,
    @SerialName("profile_id") val profileId: String? = null,
)

@Serializable
data class ThFollow(
    @SerialName("silo_username") val siloUsername: String,
    val follow: Boolean,
    @SerialName("profile_id") val profileId: String? = null,
)

@Serializable
data class ThFollowState(val ok: Boolean = true, val following: Boolean = false)

@Serializable
data class ThImpression(val row: String? = null, val ids: List<String>)

@Serializable
data class ThOpened(val row: String? = null, val id: String)

@Serializable
data class ThPlayback(
    val id: String,
    val state: String,
    @SerialName("position_seconds") val positionSeconds: Long? = null,
    @SerialName("duration_seconds") val durationSeconds: Long? = null,
)

@Serializable
data class ThEvents(
    @SerialName("silo_username") val siloUsername: String,
    val impressions: List<ThImpression>,
    val opened: ThOpened? = null,
    /** Null (left out) when there was none. */
    val playback: List<ThPlayback>? = null,
    @SerialName("profile_id") val profileId: String? = null,
)

@Serializable
data class ThError(val error: String? = null)

// Wave 3 -----------------------------------------------------------------------

@Serializable
data class ThStats(
    val range: String = "year",
    val movies: Int = 0,
    val episodes: Int = 0,
    val minutes: Long = 0,
    @SerialName("top_genres") val topGenres: Map<String, Int> = emptyMap(),
    @SerialName("average_score") val averageScore: Double? = null,
)

@Serializable
data class ThDiaryEntry(
    val card: ThCard,
    val date: String,
    val score: Double? = null,
    val episode: String? = null,
    val rewatch: Boolean = false,
)

@Serializable
data class ThDiary(val items: List<ThDiaryEntry> = emptyList(), val cursor: String? = null)

@Serializable
data class ThWrappedSlide(
    val kind: String,
    val title: String = "",
    val text: String? = null,
    val value: String? = null,
    val cards: List<ThCard> = emptyList(),
)

@Serializable
data class ThWrapped(val year: Int, val slides: List<ThWrappedSlide> = emptyList())

@Serializable
data class ThTaste(val items: List<ThCard> = emptyList())

@Serializable
data class ThTasteResult(val ok: Boolean = true, val taken: Int = 0)

@Serializable
data class ThRecap(val text: String? = null)

/** search/suggest: titles and people as the person types. */
@Serializable
data class ThSuggestions(
    val query: String = "",
    val suggestions: List<ThSuggestion> = emptyList(),
)

@Serializable
data class ThSuggestion(
    val kind: String,
    val id: String,
    val text: String,
    val year: Int? = null,
    @SerialName("media_type") val mediaType: String? = null,
    val image: String? = null,
)
