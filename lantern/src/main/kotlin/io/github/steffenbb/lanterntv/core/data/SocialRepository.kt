package io.github.steffenbb.lanterntv.core.data

import io.github.steffenbb.lanterntv.api.model.BrowseQuery
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CollaboratorRequest
import io.github.steffenbb.lanterntv.api.model.CreateListRequest
import io.github.steffenbb.lanterntv.api.model.FriendPage
import io.github.steffenbb.lanterntv.api.model.FriendRef
import io.github.steffenbb.lanterntv.api.model.FriendsHub
import io.github.steffenbb.lanterntv.api.model.ListItemRequest
import io.github.steffenbb.lanterntv.api.model.MoveListItemRequest
import io.github.steffenbb.lanterntv.api.model.RecommendationAction
import io.github.steffenbb.lanterntv.api.model.UpdateListRequest
import io.github.steffenbb.lanterntv.api.model.UserList
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.net.LanternApi
import io.github.steffenbb.lanterntv.core.net.LanternResult
import io.github.steffenbb.lanterntv.core.net.answerFriend
import io.github.steffenbb.lanterntv.core.net.askFriend
import io.github.steffenbb.lanterntv.core.net.collaborator
import io.github.steffenbb.lanterntv.core.net.deleteList
import io.github.steffenbb.lanterntv.core.net.friendPage
import io.github.steffenbb.lanterntv.core.net.friendsHub
import io.github.steffenbb.lanterntv.core.net.leaveList
import io.github.steffenbb.lanterntv.core.net.list
import io.github.steffenbb.lanterntv.core.net.listInfo
import io.github.steffenbb.lanterntv.core.net.map
import io.github.steffenbb.lanterntv.core.net.moveListItem
import io.github.steffenbb.lanterntv.core.net.recommendationAction
import io.github.steffenbb.lanterntv.core.net.searchPeople
import io.github.steffenbb.lanterntv.core.net.unfriend
import io.github.steffenbb.lanterntv.core.net.updateList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The list editor and the friends hub. Lantern Track decides who may do
 * what (the website's rules: owner and collaborators edit, only the owner
 * deletes and chooses collaborators). Every change makes the lists and the
 * pages stale, so "Mine lister", "Min liste" and Hjem show it.
 *
 * The hub is kept in memory for the profile; [unseen] is its count of
 * recommendations not opened yet, for badges.
 */
class SocialRepository(
    private val api: LanternApi,
    private val discovery: DiscoveryRepository,
    private val pages: PageRepository,
    private val profile: ProfileScopeTracker,
) {
    @Volatile private var hubCache: Pair<FriendsHub, Long>? = null
    private val hubTtlMs = 2L * 60L * 1000L
    private val _unseen = MutableStateFlow(0)

    /** Recommendations waiting in the inbox (from the last hub answer). */
    val unseen: StateFlow<Int> = _unseen.asStateFlow()

    init {
        profile.onChange { _, _ ->
            hubCache = null
            _unseen.value = 0
        }
    }

    // Lists ------------------------------------------------------------------------

    suspend fun listInfo(id: String): LanternResult<UserList> = scoped { api.listInfo(id) }

    /** Every title of list [id] in the list's order (pages of 200, at most [most]). */
    suspend fun listItems(id: String, most: Int = 1000): LanternResult<List<Card>> = scoped {
        val all = ArrayList<Card>()
        val seenCursors = HashSet<String>()
        var cursor: String? = null
        do {
            when (val page = api.list(id, BrowseQuery(cursor = cursor, limit = PAGE))) {
                is LanternResult.Ok -> {
                    all += page.value.items
                    val next = page.value.cursor?.takeIf { it.isNotBlank() && seenCursors.add(it) }
                    cursor = next
                }
                is LanternResult.Err -> return@scoped if (all.isEmpty()) page else LanternResult.Ok(all)
            }
        } while (cursor != null && all.size < most)
        LanternResult.Ok(all.distinctBy { it.id })
    }

    suspend fun createList(name: String, description: String? = null): LanternResult<UserList> =
        changing { api.createList(CreateListRequest(name.trim(), description?.trim()?.ifBlank { null })) }

    suspend fun createAiList(prompt: String, name: String? = null, showOnHome: Boolean = false): LanternResult<UserList> =
        changing { api.createAiList(io.github.steffenbb.lanterntv.api.model.CreateAiListRequest(prompt.trim(), name?.trim()?.ifBlank { null }, showOnHome)) }

    suspend fun refreshAiList(id: String): LanternResult<UserList> =
        changing { api.refreshAiList(id) }

    suspend fun updateList(
        id: String,
        name: String? = null,
        description: String? = null,
        showOnHome: Boolean? = null,
        aiPrompt: String? = null,
    ): LanternResult<UserList> =
        changing { api.updateList(id, UpdateListRequest(name?.trim(), description?.trim(), showOnHome, aiPrompt?.trim())) }

    suspend fun deleteList(id: String): LanternResult<Unit> = changing { api.deleteList(id) }.map { }

    suspend fun leaveList(id: String): LanternResult<Unit> = changing { api.leaveList(id) }.map { }

    suspend fun setOnList(id: String, contentId: String, add: Boolean): LanternResult<Unit> =
        changing { api.listItem(id, ListItemRequest(contentId, add)) }.map { }

    suspend fun move(id: String, contentId: String, position: Int): LanternResult<Unit> =
        changing { api.moveListItem(id, MoveListItemRequest(contentId, position.coerceAtLeast(0))) }.map { }

    suspend fun collaborator(id: String, username: String, add: Boolean): LanternResult<UserList> =
        changing { api.collaborator(id, CollaboratorRequest(username, add)) }

    // Friends ----------------------------------------------------------------------

    fun cachedHub(): FriendsHub? = hubCache?.first

    suspend fun hub(force: Boolean = false): LanternResult<FriendsHub> = scoped {
        if (!force) {
            hubCache?.let { (hub, savedAt) ->
                if (System.currentTimeMillis() - savedAt < hubTtlMs) return@scoped LanternResult.Ok(hub)
            }
        }
        api.friendsHub().also {
            if (it is LanternResult.Ok) {
                hubCache = it.value to System.currentTimeMillis()
                _unseen.value = it.value.unseen
            }
        }
    }

    suspend fun friend(username: String): LanternResult<FriendPage> = scoped { api.friendPage(username) }

    suspend fun searchPeople(query: String): LanternResult<List<FriendRef>> = scoped {
        if (query.trim().length < 2) LanternResult.Ok(emptyList()) else api.searchPeople(query.trim()).map { it.items }
    }

    /** Ask [username] to be friends: "sent", or "friends" when they had asked already. */
    suspend fun ask(username: String): LanternResult<String> = friendsChanging { api.askFriend(username) }.map { it.state }

    suspend fun answer(requestId: String, accept: Boolean): LanternResult<String> =
        friendsChanging { api.answerFriend(requestId, accept) }.map { it.state }

    suspend fun unfriend(username: String): LanternResult<Unit> = friendsChanging { api.unfriend(username) }.map { }

    /** [RecommendationAction] on a recommendation; "dismiss" and "restore" change Hjem too. */
    suspend fun recommendation(id: String, action: String): LanternResult<Unit> =
        friendsChanging { api.recommendationAction(id, RecommendationAction(action)) }.map { }

    // ------------------------------------------------------------------------------

    private suspend fun <T> changing(call: suspend () -> LanternResult<T>): LanternResult<T> = scoped {
        call().also {
            if (it is LanternResult.Ok) {
                discovery.invalidateLists()
                pages.invalidate()
            }
        }
    }

    private suspend fun <T> friendsChanging(call: suspend () -> LanternResult<T>): LanternResult<T> = scoped {
        call().also {
            if (it is LanternResult.Ok) {
                hubCache = null
                pages.invalidate()
            }
        }
    }

    private suspend inline fun <T> scoped(block: () -> LanternResult<T>): LanternResult<T> {
        profile.current() ?: return LanternResult.Err(ApiFailure.Unauthorized)
        return block()
    }

    companion object {
        const val PAGE = 200
    }
}
