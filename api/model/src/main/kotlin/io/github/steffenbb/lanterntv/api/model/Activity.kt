package io.github.steffenbb.lanterntv.api.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** POST /v1/feedback: what the user did with a title. Answered with [Ok]. */
@Serializable
data class FeedbackRequest(
    val action: FeedbackAction,
    /** The title; empty for [FeedbackAction.FEWER_ROW]. */
    val contentId: String = "",
    /** The row, for [FeedbackAction.FEWER_ROW] and [FeedbackAction.UNDO_FEWER_ROW]. */
    val rowId: String? = null,
    /**
     * For [FeedbackAction.FEWER_ROW] / [FeedbackAction.UNDO_FEWER_ROW]: the
     * row's [Reason.key], so only rows about the same thing go (without it
     * the server looks the key up from the pages it sent).
     */
    val rowKey: String? = null,
    /** The score for [FeedbackAction.RATE], 0–10 (0 clears it). */
    val value: Float? = null,
)

@Serializable
enum class FeedbackAction {
    @SerialName("not_for_me") NOT_FOR_ME,
    @SerialName("undo_not_for_me") UNDO_NOT_FOR_ME,
    @SerialName("rate") RATE,
    @SerialName("watchlist_add") WATCHLIST_ADD,
    @SerialName("watchlist_remove") WATCHLIST_REMOVE,
    @SerialName("seen") SEEN,
    /** Leave the title out of the rows for a while. */
    @SerialName("not_now") NOT_NOW,
    /** Show rows of this kind less often (rowId); undone by [UNDO_FEWER_ROW]. */
    @SerialName("fewer_row") FEWER_ROW,
    @SerialName("undo_fewer_row") UNDO_FEWER_ROW,
}

/** POST /v1/events: cards that came into view, and a card opened. Answered 202. */
@Serializable
data class EventsRequest(
    val impressions: List<Impression> = emptyList(),
    val opened: Opened? = null,
    /**
     * Playback the app saw: a title finished or stopped part way. The user's
     * cached pages are dropped at once (and Lantern Track told), so the next
     * page fetch leaves a finished title out and moves the progress on.
     */
    val playback: List<PlaybackEvent> = emptyList(),
)

@Serializable
data class PlaybackEvent(
    /** The content id played (an episode or a film). */
    val id: String,
    /** "progress" (stopped part way) or "finished". */
    val state: String,
    val positionSeconds: Long? = null,
    val durationSeconds: Long? = null,
)

@Serializable
data class Impression(
    val row: String? = null,
    val ids: List<String> = emptyList(),
)

@Serializable
data class Opened(
    val row: String? = null,
    val id: String,
)

@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
@Serializable
data class Ok(@kotlinx.serialization.EncodeDefault val ok: Boolean = true)

/**
 * GET /v1/search and GET /v1/mood.
 *
 * Search also answers [top] and [sections] (rows, best first): "top" (the
 * best match, a title or a person), "people" (style [Style.PEOPLE], cards of
 * kind [CardKind.PERSON] opening [Action.OpenPerson]), "person_titles"
 * ("Film med Mads Mikkelsen", when a person matches strongly), "titles",
 * "collections" (film series, [Action.OpenCollection]) and "genres" (style
 * [Style.MOOD], [Action.OpenCatalog]). [items] stays the titles alone, as before.
 */
/** A parsed constraint chip from mood search (e.g. "90'erne", "Under 100 min", "Ikke gys", "Som Severance"). */
@Serializable
data class MoodChip(
    val key: String,
    val label: String,
    val value: String = "",
)

@Serializable
data class SearchResults(
    val query: String,
    val items: List<Card> = emptyList(),
    /** "Mente du …?" for search, when Lantern Track has one. */
    val suggestion: String? = null,
    val total: Int? = null,
    val top: Card? = null,
    val sections: List<Row> = emptyList(),
    /** Mood search: true when fallback keyword matching ran instead of semantic embeddings. */
    val simple: Boolean? = null,
    /** Mood search: structured filters understood from the user's natural-language query. */
    val understood: List<MoodChip> = emptyList(),
)

/** GET /v1/me: who the app is signed in as. */
@Serializable
data class Me(
    val username: String,
    val profileId: String,
    val profileName: String,
    val primaryProfile: Boolean,
    /** The name Lantern Track knows this profile by: "login" or "login#Profil". */
    val lanterntrackUser: String,
    /** False when Lantern Track has no account for this profile (rows will be empty). */
    val lanterntrackKnown: Boolean,
)

/** Any error: `{"error": "unauthorized"}`. */
@Serializable
data class ApiError(val error: String)

/**
 * Search's suggestions as the person types (`GET /v1/search/suggest?q=`):
 * a few titles and people, best first, to open at once.
 */
@Serializable
data class SearchSuggestions(
    val query: String,
    /** Not "items": the apps' lenient reader treats lists by that name as cards. */
    val suggestions: List<SearchSuggestion> = emptyList(),
)

/** One suggestion: a title ([kind] "title", [id] its content id) or a person ("person", TMDB's id). */
@Serializable
data class SearchSuggestion(
    val kind: String,
    val id: String,
    val text: String,
    val year: Int? = null,
    /** "movie" or "tv" for a title. */
    val mediaType: String? = null,
    /** A small poster or photo. */
    val image: String? = null,
)
