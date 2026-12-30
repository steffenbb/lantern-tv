package io.github.steffenbb.lanterntv.core.net

import io.github.steffenbb.lanterntv.api.model.CollaboratorRequest
import io.github.steffenbb.lanterntv.api.model.FriendAnswer
import io.github.steffenbb.lanterntv.api.model.FriendPage
import io.github.steffenbb.lanterntv.api.model.FriendRequestCreate
import io.github.steffenbb.lanterntv.api.model.FriendState
import io.github.steffenbb.lanterntv.api.model.FriendsHub
import io.github.steffenbb.lanterntv.api.model.MoveListItemRequest
import io.github.steffenbb.lanterntv.api.model.Ok
import io.github.steffenbb.lanterntv.api.model.PeopleSearch
import io.github.steffenbb.lanterntv.api.model.RecommendationAction
import io.github.steffenbb.lanterntv.api.model.UpdateListRequest
import io.github.steffenbb.lanterntv.api.model.UserList

// The list editor and the friends hub (docs/lantern/wave-contract.md, "Lists and friends").

/** `GET /v1/lists/{id}/info`: one list with the person's role and its members. */
suspend fun LanternApi.listInfo(id: String): LanternResult<UserList> =
    get(UserList.serializer(), url("v1", "lists", id, "info"))

/** `POST /v1/lists/{id}`: rename or describe a list. */
suspend fun LanternApi.updateList(id: String, request: UpdateListRequest): LanternResult<UserList> =
    post(UserList.serializer(), url("v1", "lists", id), json(UpdateListRequest.serializer(), request))

/** `DELETE /v1/lists/{id}`: the owner deletes a list. */
suspend fun LanternApi.deleteList(id: String): LanternResult<Ok> =
    delete(Ok.serializer(), url("v1", "lists", id))

/** `POST /v1/lists/{id}/leave`: a collaborator leaves a shared list. */
suspend fun LanternApi.leaveList(id: String): LanternResult<Ok> =
    post(Ok.serializer(), url("v1", "lists", id, "leave"), "{}")

/** `POST /v1/lists/{id}/move`: a title to a place in the list's own order. */
suspend fun LanternApi.moveListItem(id: String, request: MoveListItemRequest): LanternResult<Ok> =
    post(Ok.serializer(), url("v1", "lists", id, "move"), json(MoveListItemRequest.serializer(), request))

/** `POST /v1/lists/{id}/collaborators`: the owner adds or removes someone. */
suspend fun LanternApi.collaborator(id: String, request: CollaboratorRequest): LanternResult<UserList> =
    post(UserList.serializer(), url("v1", "lists", id, "collaborators"), json(CollaboratorRequest.serializer(), request))

/** `GET /v1/friends/hub`: friends, requests and recommendations in one answer. */
suspend fun LanternApi.friendsHub(): LanternResult<FriendsHub> =
    get(FriendsHub.serializer(), url("v1", "friends", "hub"))

/** `GET /v1/friends/u/{username}`: a friend's page. */
suspend fun LanternApi.friendPage(username: String): LanternResult<FriendPage> =
    get(FriendPage.serializer(), url("v1", "friends", "u", username))

/** `POST /v1/friends/u/{username}/remove`: end a friendship or take back a request. */
suspend fun LanternApi.unfriend(username: String): LanternResult<Ok> =
    post(Ok.serializer(), url("v1", "friends", "u", username, "remove"), "{}")

/** `POST /v1/friends/requests`: ask someone to be friends. */
suspend fun LanternApi.askFriend(username: String): LanternResult<FriendState> =
    post(FriendState.serializer(), url("v1", "friends", "requests"), json(FriendRequestCreate.serializer(), FriendRequestCreate(username)))

/** `POST /v1/friends/requests/{id}`: accept or decline a request. */
suspend fun LanternApi.answerFriend(requestId: String, accept: Boolean): LanternResult<FriendState> =
    post(FriendState.serializer(), url("v1", "friends", "requests", requestId), json(FriendAnswer.serializer(), FriendAnswer(accept)))

/** `GET /v1/users/search?q=`: people by name, with how each stands to the person. */
suspend fun LanternApi.searchPeople(query: String): LanternResult<PeopleSearch> =
    get(PeopleSearch.serializer(), url("v1", "users", "search") { append("q", query) })

/** `POST /v1/recommendations/{id}`: seen, dismiss, restore, thanks or withdraw. */
suspend fun LanternApi.recommendationAction(id: String, action: RecommendationAction): LanternResult<Ok> =
    post(Ok.serializer(), url("v1", "recommendations", id), json(RecommendationAction.serializer(), action))
