package io.github.steffenbb.lanterntv.api.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Tracking as on the website (Lantern Track): status, score, progress, dates,
// notes; watched marks; lists; the calendar; recommending to a friend.

@Serializable
enum class TrackStatus {
    @SerialName("watching") WATCHING,
    @SerialName("completed") COMPLETED,
    @SerialName("paused") PAUSED,
    @SerialName("dropped") DROPPED,
    @SerialName("planning") PLANNING,
}

/**
 * The user's tracking of one title (TitleDetail.tracking, and the answer to
 * the tracking routes). Null fields are unset. [tracked] is false when the
 * title is not tracked at all (every other field then empty).
 */
@Serializable
data class TrackingState(
    val tracked: Boolean = false,
    val status: TrackStatus? = null,
    /** 0–10, one decimal. */
    val score: Float? = null,
    /** Episodes seen (series); 1 for a seen film. */
    val progress: Int? = null,
    /** Episodes there are (series). */
    val progressTotal: Int? = null,
    /** ISO 8601 date-times of starting and finishing. */
    val startDate: String? = null,
    val endDate: String? = null,
    val notes: String? = null,
    /** Times watched again after the first. */
    val rewatches: Int? = null,
    /** Lists (ids) the title is on. */
    val lists: List<String> = emptyList(),
)

/**
 * POST /v1/titles/{id}/tracking → [TrackingState]. Only the fields sent
 * change; [clear] names fields to empty ("score", "startDate", "endDate",
 * "notes"). Sending a status to an untracked title tracks it.
 * DELETE /v1/titles/{id}/tracking stops tracking (website's "Slet") → [TrackingState].
 */
@Serializable
data class TrackingUpdate(
    val status: TrackStatus? = null,
    val score: Float? = null,
    val progress: Int? = null,
    val startDate: String? = null,
    val endDate: String? = null,
    val notes: String? = null,
    val clear: Set<String> = emptySet(),
)

/**
 * POST /v1/titles/{id}/watched → [TrackingState].
 *
 * - a film: [watched] marks it seen (a new viewing) or unseen (removes the
 *   viewings, keeps the title tracked);
 * - a series with [season] and [episode]: that episode;
 * - a series with [season] alone: the whole season;
 * - a series alone: every aired episode ("Markér serien som set").
 *
 * The user's pages are freshened at once (finished titles leave the rows).
 */
@Serializable
data class WatchedRequest(
    val watched: Boolean = true,
    val season: Int? = null,
    val episode: Int? = null,
    /** ISO 8601 date-time of the viewing; now when left out. */
    val date: String? = null,
)

/**
 * POST /v1/continue/{id}/remove: leave the title out of "Fortsæt med at se"
 * (Silo's continue watching is cleared for it, Lantern Track's prompts too).
 */
@Serializable
data class ContinueRemoveRequest(
    /** "not_now" (hide it) or "stop" (also mark the series dropped). */
    val mode: String = "not_now",
)

// Friends and recommending ------------------------------------------------------

/** GET /v1/friends: the user's friends on Lantern Track, for "Anbefal til en ven". */
@Serializable
data class Friends(val items: List<FriendRef> = emptyList())

@Serializable
data class FriendRef(
    /** Lantern Track's username: what [RecommendRequest.friend] takes. */
    val username: String,
    val name: String,
    /** A picture, when there is one; the apps draw initials otherwise. */
    val avatar: String? = null,
    /** How alike the two rate titles, 0–100 (friends hub; null when too few in common). */
    val match: Int? = null,
    /**
     * How the person stands to the user, in people search: "none",
     * "friends", "sent" (the user asked) or "received" (they asked).
     */
    val state: String? = null,
)

/** POST /v1/titles/{id}/recommend → [Ok]. As the website's "Anbefal til en ven". */
@Serializable
data class RecommendRequest(
    val friend: String,
    /** A short note, at most 500 characters. */
    val message: String? = null,
)

// Lists ---------------------------------------------------------------------------

/**
 * GET /v1/lists[?contains=<content id>] → [UserLists]: the user's own lists
 * and the ones shared with them, plus smart lists. With `contains`, each list
 * says whether the title is on it.
 * GET /v1/lists/{id}?cursor=&limit=&sort=… → [BrowsePage] (rowId "list:<id>").
 * POST /v1/lists [CreateListRequest] → [UserList].
 * POST /v1/lists/{id}/items [ListItemRequest] → [Ok] (not for smart lists).
 */
@Serializable
data class UserLists(val items: List<UserList> = emptyList())

@Serializable
data class UserList(
    val id: String,
    val name: String,
    val description: String? = null,
    /** Smart lists fill themselves from rules; items cannot be added by hand. */
    val smart: Boolean = false,
    /** False for a list someone shared with the user without edit rights. */
    val editable: Boolean = true,
    val owner: String? = null,
    val count: Int = 0,
    /** Up to four posters of the list's first titles. */
    val posters: List<String> = emptyList(),
    /** With ?contains=: whether that title is on the list. */
    val contains: Boolean? = null,
    /** The user's part: [ROLE_OWNER], [ROLE_COLLABORATOR], [ROLE_VIEWER] (a friend's list) or [ROLE_SMART]. */
    val role: String? = null,
    /** The owner first, then the collaborators. */
    val members: List<ListMember> = emptyList(),
    /** Only the owner deletes a list. */
    val canDelete: Boolean = false,
    /** Only the owner adds and removes collaborators. */
    val canManage: Boolean = false,
    /** Shown as a permanent poster row on Home (and Movie/TV pages) without counting against row caps. */
    val showOnHome: Boolean = false,
    /** True when the list is driven by an AI natural-language prompt and rotates every 3 hours. */
    val isAi: Boolean = false,
    val aiPrompt: String? = null,
    val aiChips: List<MoodChip> = emptyList(),
    val aiMediaType: String? = null,
    val aiLastRefreshed: String? = null,
) {
    companion object {
        const val ROLE_OWNER = "owner"
        const val ROLE_COLLABORATOR = "collaborator"
        const val ROLE_VIEWER = "viewer"
        const val ROLE_SMART = "smart"
    }
}

@Serializable
data class ListMember(
    val username: String,
    val name: String,
    val avatar: String? = null,
    val owner: Boolean = false,
)

@Serializable
data class CreateListRequest(
    val name: String,
    val description: String? = null,
)

@Serializable
data class CreateAiListRequest(
    val prompt: String,
    val name: String? = null,
    val showOnHome: Boolean = false,
)

@Serializable
data class ListItemRequest(
    val contentId: String,
    /** True adds, false removes. */
    val add: Boolean = true,
)

// Calendar --------------------------------------------------------------------------

/**
 * GET /v1/calendar?days=30[&daysBack=2] → [Calendar]: upcoming episodes and
 * releases of what the user tracks and follows, by day. Cards have
 * [Card.date] and, for episodes, meta "S2:E5". [CalendarDay.entries] is the
 * schedule itself (one per episode or release); `daysBack` (0–7) adds the
 * days just gone, so what just aired can be played.
 * POST /v1/titles/{id}/follow [FollowRequest] → [FollowState]: follow a
 * title for reminders (notifications when a new episode or the film comes).
 */
@Serializable
data class Calendar(
    val days: List<CalendarDay> = emptyList(),
)

@Serializable
data class CalendarDay(
    /** "2027-01-03". */
    val date: String,
    /** One card per title that day (older apps draw these as a row). */
    val items: List<Card> = emptyList(),
    /** The day's episodes and releases, in air order. Empty from older servers. */
    val entries: List<CalendarEntry> = emptyList(),
)

/** One episode or film release on the calendar. */
@Serializable
data class CalendarEntry(
    /** The series or film; OK opens it. Its [Card.date] is the entry's. */
    val card: Card,
    /** [EPISODE] or [MOVIE]. */
    val kind: String = EPISODE,
    /** When it airs or comes out, ISO 8601. */
    val date: String,
    /** False when only the day is known: draw no clock time. */
    val timeKnown: Boolean = false,
    val season: Int? = null,
    val episode: Int? = null,
    val episodeTitle: String? = null,
    /** TMDB's episode type: "finale", "mid_season", else null. */
    val episodeType: String? = null,
    /** A season's first episode: a new season, or a new series in season 1. */
    val premiere: Boolean = false,
    /** The episode's 16:9 still, when known. */
    val still: String? = null,
    /** Minutes. */
    val runtime: Int? = null,
    /** Already out. */
    val aired: Boolean = false,
    /** The Silo content id to play (the episode's or the film's), when out and on the server. */
    val playId: String? = null,
) {
    companion object {
        const val EPISODE = "episode"
        const val MOVIE = "movie"
    }
}

// Overrask mig ------------------------------------------------------------------

/** GET /v1/surprise[?type=movie|tv][&maxMinutes=] → one pick, with why. */
@Serializable
data class SurprisePick(
    val card: Card,
    /** "Fordi du kunne lide Dune", "Mest gensete i huset" … */
    val reason: String? = null,
)
