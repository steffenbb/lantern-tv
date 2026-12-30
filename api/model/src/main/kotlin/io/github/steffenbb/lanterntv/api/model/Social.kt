package io.github.steffenbb.lanterntv.api.model

import kotlinx.serialization.Serializable

// The list editor and the friends hub (docs/lantern/wave-contract.md, "Lists and friends").

/**
 * The list editor. The website's rules decide: the owner and collaborators
 * edit a list; only the owner deletes it or changes who is on it; smart
 * lists cannot be edited.
 *
 * GET /v1/lists/{id}/info → [UserList] (with role and members).
 * POST /v1/lists/{id} [UpdateListRequest] → [UserList]. 403 not_editable.
 * DELETE /v1/lists/{id} → [Ok]. 403 not_owner.
 * POST /v1/lists/{id}/leave → [Ok] (a collaborator). 400 owner_cannot_leave.
 * POST /v1/lists/{id}/move [MoveListItemRequest] → [Ok].
 * POST /v1/lists/{id}/collaborators [CollaboratorRequest] → [UserList]. 403 not_owner.
 */
@Serializable
data class UpdateListRequest(
    /** Null keeps the name; a blank name is refused (400 bad_value). */
    val name: String? = null,
    /** Null keeps it; "" clears it. */
    val description: String? = null,
    /** Null keeps it; true/false toggles visibility on Home and Movie/TV pages. */
    val showOnHome: Boolean? = null,
    /** Null keeps it; for AI lists, re-parses and refreshes the list immediately. */
    val aiPrompt: String? = null,
)

/** Put [contentId] at [position] (0 is first) of the list's own order. */
@Serializable
data class MoveListItemRequest(
    val contentId: String,
    val position: Int,
)

@Serializable
data class CollaboratorRequest(
    val username: String,
    /** True adds, false removes. */
    val add: Boolean = true,
)

/**
 * GET /v1/friends/hub → [FriendsHub]: everything about friends at once.
 * GET /v1/friends/u/{username} → [FriendPage]. 404 unknown_friend.
 * GET /v1/users/search?q= → [PeopleSearch] (two letters or more).
 * POST /v1/friends/requests [FriendRequestCreate] → [FriendState].
 * POST /v1/friends/requests/{id} [FriendAnswer] → [FriendState].
 * POST /v1/friends/u/{username}/remove → [Ok].
 * POST /v1/recommendations/{id} [RecommendationAction] → [Ok].
 */
@Serializable
data class FriendsHub(
    /** Friends by name, each with [FriendRef.match] when known. */
    val friends: List<FriendRef> = emptyList(),
    /** Friend requests waiting for the user to answer. */
    val incoming: List<FriendRequest> = emptyList(),
    /** Requests the user sent that are not answered yet. */
    val outgoing: List<FriendRequest> = emptyList(),
    /** Titles friends recommended to the user, newest first (dismissed ones too). */
    val inbox: List<FriendRecommendation> = emptyList(),
    /** Titles the user recommended, newest first. */
    val sent: List<FriendRecommendation> = emptyList(),
    /** Recommendations in [inbox] not opened and not dismissed. */
    val unseen: Int = 0,
)

@Serializable
data class FriendRequest(
    val id: String,
    val user: FriendRef,
    /** ISO 8601. */
    val at: String? = null,
)

/** A recommendation: [from] on the user's inbox, [to] on what they sent. */
@Serializable
data class FriendRecommendation(
    val id: String,
    val card: Card,
    val from: FriendRef? = null,
    val to: FriendRef? = null,
    val note: String? = null,
    /** ISO 8601. */
    val at: String? = null,
    val seen: Boolean = false,
    val thanked: Boolean = false,
    /** Taken off Home ("dismiss"). */
    val dismissed: Boolean = false,
)

/** A friend's page: what they watch now, finished lately, what you both like, their lists. */
@Serializable
data class FriendPage(
    val friend: FriendRef,
    /** False when the friend keeps their activity to themselves: only [lists] then. */
    val shares: Boolean = true,
    /** "Jeres match", 0–100, from titles both rated; null with fewer than three. */
    val match: Int? = null,
    /** Titles both rated. */
    val common: Int = 0,
    val counts: FriendCounts? = null,
    val watching: List<Card> = emptyList(),
    val recent: List<FriendTitle> = emptyList(),
    /** Titles both scored 7 or more, the best first. */
    val bothLiked: List<Card> = emptyList(),
    /** Titles both have on their watch list: ideas for watching together. */
    val bothPlanned: List<Card> = emptyList(),
    /** The friend's lists the user may see (shared with the user first); read only unless the user is on one. */
    val lists: List<UserList> = emptyList(),
)

@Serializable
data class FriendCounts(
    val films: Int = 0,
    val series: Int = 0,
    val episodes: Int = 0,
    val rated: Int = 0,
    /** The friend's average score, 0–10. */
    val average: Float? = null,
)

/** A title a friend finished lately, with their score and, for a series, the last episode ("S2:E5"). */
@Serializable
data class FriendTitle(
    val card: Card,
    val rating: Float? = null,
    val episode: String? = null,
)

@Serializable
data class PeopleSearch(val items: List<FriendRef> = emptyList())

@Serializable
data class FriendRequestCreate(val username: String)

@Serializable
data class FriendAnswer(val accept: Boolean)

/** How the user stands to someone after a request: "none", "sent" or "friends". */
@Serializable
data class FriendState(val state: String)

/**
 * What the user does with a recommendation: [SEEN], [DISMISS] (off Home),
 * [RESTORE], [THANKS] (the friend is told, once) or, for one the user sent,
 * [WITHDRAW].
 */
@Serializable
data class RecommendationAction(val action: String) {
    companion object {
        const val SEEN = "seen"
        const val DISMISS = "dismiss"
        const val RESTORE = "restore"
        const val THANKS = "thanks"
        const val WITHDRAW = "withdraw"
        val ALL = setOf(SEEN, DISMISS, RESTORE, THANKS, WITHDRAW)
    }
}
