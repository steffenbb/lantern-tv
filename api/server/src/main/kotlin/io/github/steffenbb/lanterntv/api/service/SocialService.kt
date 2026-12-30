package io.github.steffenbb.lanterntv.api.service

import io.ktor.http.encodeURLPathPart

import io.github.steffenbb.lanterntv.api.auth.ApiProblem
import io.github.steffenbb.lanterntv.api.auth.Identity
import io.github.steffenbb.lanterntv.api.mapping.Audience
import io.github.steffenbb.lanterntv.api.mapping.Cards
import io.github.steffenbb.lanterntv.api.mapping.Social
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CollaboratorRequest
import io.github.steffenbb.lanterntv.api.model.FriendPage
import io.github.steffenbb.lanterntv.api.model.FriendState
import io.github.steffenbb.lanterntv.api.model.FriendsHub
import io.github.steffenbb.lanterntv.api.model.MoveListItemRequest
import io.github.steffenbb.lanterntv.api.model.PeopleSearch
import io.github.steffenbb.lanterntv.api.model.RecommendationAction
import io.github.steffenbb.lanterntv.api.model.UpdateListRequest
import io.github.steffenbb.lanterntv.api.model.UserList
import io.github.steffenbb.lanterntv.api.lanterntrack.ThFriendPage
import io.github.steffenbb.lanterntv.api.lanterntrack.ThFriendState
import io.github.steffenbb.lanterntv.api.lanterntrack.ThFriendsHub
import io.github.steffenbb.lanterntv.api.lanterntrack.ThList
import io.github.steffenbb.lanterntv.api.lanterntrack.ThOk
import io.github.steffenbb.lanterntv.api.lanterntrack.ThPeople
import io.github.steffenbb.lanterntv.api.lanterntrack.TrackClient
import io.github.steffenbb.lanterntv.api.lanterntrack.TrackFailed
import io.github.steffenbb.lanterntv.api.lanterntrack.TrackNotFound
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * The list editor and the friends hub: Lantern Track decides who may do
 * what (the website's rules); a 403 or 404 there stays a 403 or 404 here.
 * Changes freshen the profile's pages ([fresh]), so lists, "Min liste" and
 * the friends' row on Hjem show them at once.
 */
class SocialService(
    private val track: TrackClient,
    private val overlay: Overlay,
    private val fresh: (Identity, String?) -> Unit,
) {
    private fun audience(identity: Identity) = Audience(identity.clientFamily, identity.lang)

    private suspend fun <T> upstream(block: suspend () -> T): T = try {
        block()
    } catch (e: TrackNotFound) {
        throw ApiProblem(404, e.code)
    } catch (e: TrackFailed) {
        when (e.status) {
            400 -> throw ApiProblem(400, e.code ?: "bad_request")
            403 -> throw ApiProblem(403, e.code ?: "forbidden")
            else -> throw e
        }
    }

    private suspend inline fun <reified T> post(
        identity: Identity,
        path: String,
        timeout: kotlin.time.Duration? = null,
        crossinline extra: JsonObjectBuilder.() -> Unit = {},
    ): T {
        val body = buildJsonObject {
            put("silo_username", identity.trackUser)
            extra()
        }
        val result = upstream { track.post<JsonObject, T>(path, body, timeout) }
        fresh(identity, null)
        return result
    }

    /** Silo's live state (watched, progress) on cards of titles on the server. */
    private suspend fun live(identity: Identity, cards: List<Card>): (Card) -> Card {
        val ids = cards.map { it.id }.filter { !it.startsWith("request-") }.distinct()
        if (ids.isEmpty()) return { it }
        val found = try {
            overlay.items(identity, ids)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: io.github.steffenbb.lanterntv.api.silo.SiloUnauthorized) {
            throw e
        } catch (e: io.github.steffenbb.lanterntv.api.silo.SiloForbidden) {
            throw e
        } catch (_: Exception) {
            emptyMap()
        }
        return { card -> Cards.overlay(card, found[card.id]) }
    }

    // Lists ------------------------------------------------------------------------

    suspend fun listInfo(identity: Identity, listId: String): UserList =
        Social.userList(upstream { track.get<ThList>("lists/$listId/info", identity.trackUser, identity.lang) }, identity.clientFamily)

    suspend fun updateList(identity: Identity, listId: String, request: UpdateListRequest): UserList {
        if (request.name?.isBlank() == true) throw ApiProblem(400, "bad_value")
        if (request.aiPrompt?.isBlank() == true) throw ApiProblem(400, "bad_value")
        val found: ThList = post(identity, "lists/$listId/edit") {
            request.name?.let { put("name", it.trim().take(255)) }
            request.description?.let { put("description", it.take(2000)) }
            request.showOnHome?.let { put("show_on_home", it) }
            request.aiPrompt?.let { put("ai_prompt", it.trim().take(400)) }
        }
        return Social.userList(found, identity.clientFamily)
    }

    suspend fun createAiList(identity: Identity, request: io.github.steffenbb.lanterntv.api.model.CreateAiListRequest): UserList {
        if (request.prompt.isBlank()) throw ApiProblem(400, "bad_value")
        val found: ThList = post(identity, "lists/ai", timeout = TrackClient.AI_LIST_TIMEOUT) {
            put("prompt", request.prompt.trim().take(400))
            request.name?.trim()?.takeIf { it.isNotEmpty() }?.let { put("name", it.take(255)) }
            put("show_on_home", request.showOnHome)
        }
        return Social.userList(found, identity.clientFamily)
    }

    suspend fun refreshAiList(identity: Identity, listId: String): UserList {
        val found: ThList = post(identity, "lists/$listId/refresh", timeout = TrackClient.AI_LIST_TIMEOUT)
        return Social.userList(found, identity.clientFamily)
    }

    suspend fun deleteList(identity: Identity, listId: String) {
        post<ThOk>(identity, "lists/$listId/delete")
    }

    suspend fun leaveList(identity: Identity, listId: String) {
        post<ThOk>(identity, "lists/$listId/leave")
    }

    suspend fun moveItem(identity: Identity, listId: String, request: MoveListItemRequest) {
        if (request.contentId.isBlank()) throw ApiProblem(400, "missing_content_id")
        if (request.position < 0) throw ApiProblem(400, "bad_value")
        post<ThOk>(identity, "lists/$listId/move") {
            put("content_id", request.contentId)
            put("position", request.position)
        }
    }

    suspend fun collaborator(identity: Identity, listId: String, request: CollaboratorRequest): UserList {
        if (request.username.isBlank()) throw ApiProblem(400, "bad_value")
        val found: ThList = post(identity, "lists/$listId/collaborators") {
            put("username", request.username.trim())
            put("add", request.add)
        }
        return Social.userList(found, identity.clientFamily)
    }

    // Friends ----------------------------------------------------------------------

    suspend fun hub(identity: Identity): FriendsHub {
        val found = Social.hub(upstream { track.get<ThFriendsHub>("friends/hub", identity.trackUser, identity.lang) }, audience(identity))
        val shown = live(identity, (found.inbox + found.sent).map { it.card })
        return found.copy(
            inbox = found.inbox.map { it.copy(card = shown(it.card)) },
            sent = found.sent.map { it.copy(card = shown(it.card)) },
        )
    }

    suspend fun friend(identity: Identity, username: String): FriendPage {
        val th = upstream { track.get<ThFriendPage>("friends/user/${username.encodeURLPathPart()}", identity.trackUser, identity.lang) }
        val found = Social.friendPage(th, audience(identity))
        val shown = live(identity, found.watching + found.recent.map { it.card } + found.bothLiked + found.bothPlanned)
        return found.copy(
            watching = found.watching.map(shown),
            recent = found.recent.map { it.copy(card = shown(it.card)) },
            bothLiked = found.bothLiked.map(shown),
            bothPlanned = found.bothPlanned.map(shown),
        )
    }

    suspend fun people(identity: Identity, query: String): PeopleSearch {
        if (query.trim().length < 2) return PeopleSearch()
        val found = upstream { track.get<ThPeople>("users/search", identity.trackUser, identity.lang, mapOf("q" to query.trim().take(60))) }
        return PeopleSearch(found.items.map(Cards::friend))
    }

    suspend fun askFriend(identity: Identity, username: String): FriendState {
        if (username.isBlank()) throw ApiProblem(400, "bad_value")
        return FriendState(post<ThFriendState>(identity, "friends/request") { put("username", username.trim()) }.state)
    }

    suspend fun answer(identity: Identity, requestId: String, accept: Boolean): FriendState =
        FriendState(
            post<ThFriendState>(identity, "friends/answer") {
                put("id", requestId)
                put("accept", accept)
            }.state,
        )

    suspend fun unfriend(identity: Identity, username: String) {
        post<ThOk>(identity, "friends/remove") { put("username", username) }
    }

    suspend fun recommendation(identity: Identity, id: String, request: RecommendationAction) {
        if (request.action !in RecommendationAction.ALL) throw ApiProblem(400, "bad_value")
        post<ThOk>(identity, "recommendations/$id") { put("action", request.action) }
    }
}
