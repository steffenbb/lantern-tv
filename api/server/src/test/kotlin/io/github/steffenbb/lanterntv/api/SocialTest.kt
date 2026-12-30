package io.github.steffenbb.lanterntv.api

import io.github.steffenbb.lanterntv.api.model.FriendPage
import io.github.steffenbb.lanterntv.api.model.FriendState
import io.github.steffenbb.lanterntv.api.model.FriendsHub
import io.github.steffenbb.lanterntv.api.model.Page
import io.github.steffenbb.lanterntv.api.model.PeopleSearch
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.api.model.UserList
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SocialTest {
    private suspend inline fun <reified T> ApplicationTestBuilder.getOk(path: String): T {
        val response = client.get(path) { signedIn() }
        assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
        return ApiJson.decodeFromString(response.bodyAsText())
    }

    private suspend fun ApplicationTestBuilder.postJson(path: String, body: String): HttpResponse =
        client.post(path) {
            signedIn()
            contentType(ContentType.Application.Json)
            setBody(body)
        }

    private val list =
        """{"id":"3","name":"Jul","count":2,"role":"collaborator","editable":true,"owner":"bo",
        "members":[{"username":"bo","name":"Bo","owner":true},{"username":"sb","name":"Steffen"}],
        "can_delete":false,"can_manage":false}"""

    @Test
    fun `the list editor goes to Lantern Track and keeps its refusals`() {
        val up = Upstreams().apply {
            json("GET", "th", "/api/app/v1/lists/3/info", list)
            json("POST", "th", "/api/app/v1/lists/3/edit", list.replace("\"Jul\"", "\"Juleaften\""))
            json("POST", "th", "/api/app/v1/lists/3/delete", """{"error":"not_owner"}""", status = 403)
            json("POST", "th", "/api/app/v1/lists/3/leave", """{"ok":true}""")
            json("POST", "th", "/api/app/v1/lists/3/move", """{"ok":true}""")
            json("POST", "th", "/api/app/v1/lists/3/collaborators", """{"error":"not_owner"}""", status = 403)
            json("GET", "th", "/api/app/v1/lists/9/info", """{"error":"unknown_list"}""", status = 404)
        }
        apiTest(up) {
            val info: UserList = getOk("/v1/lists/3/info")
            assertEquals(UserList.ROLE_COLLABORATOR, info.role)
            assertEquals(listOf("bo", "sb"), info.members.map { it.username })
            assertTrue(info.members.first().owner)
            assertFalse(info.canDelete)

            val renamed = postJson("/v1/lists/3", """{"name":" Juleaften ","description":"Hygge"}""")
            assertEquals("Juleaften", ApiJson.decodeFromString<UserList>(renamed.bodyAsText()).name)
            val sent = up.bodyOf(up.calls("th", "/api/app/v1/lists/3/edit", "POST").single())
            assertTrue("\"name\":\"Juleaften\"" in sent, sent)
            assertTrue("\"description\":\"Hygge\"" in sent, sent)
            assertEquals(HttpStatusCode.BadRequest, postJson("/v1/lists/3", """{"name":"  "}""").status)

            val deleted = client.delete("/v1/lists/3") { signedIn() }
            assertEquals(HttpStatusCode.Forbidden, deleted.status)
            assertTrue("not_owner" in deleted.bodyAsText())
            assertEquals(HttpStatusCode.Forbidden, postJson("/v1/lists/3/collaborators", """{"username":"kid"}""").status)
            assertEquals(HttpStatusCode.OK, postJson("/v1/lists/3/leave", "{}").status)

            assertEquals(HttpStatusCode.OK, postJson("/v1/lists/3/move", """{"contentId":"movie-tmdb-1","position":2}""").status)
            val move = up.bodyOf(up.calls("th", "/api/app/v1/lists/3/move", "POST").single())
            assertTrue("\"content_id\":\"movie-tmdb-1\"" in move && "\"position\":2" in move, move)
            assertEquals(HttpStatusCode.BadRequest, postJson("/v1/lists/3/move", """{"contentId":"x","position":-1}""").status)

            assertEquals(HttpStatusCode.NotFound, client.get("/v1/lists/9/info") { signedIn() }.status)
            assertEquals(HttpStatusCode.NotFound, client.get("/v1/lists/a.b/info") { signedIn() }.status)
        }
    }

    @Test
    fun `friends hub, a friend's page, people, requests and recommendations`() {
        val up = Upstreams().apply {
            json(
                "GET", "th", "/api/app/v1/friends/hub",
                """{"friends":[{"username":"bo","name":"Bo","match":87}],
                "incoming":[{"id":"7","user":{"username":"kid","name":"Kid"},"at":"2026-12-24T10:00:00+00:00"}],
                "outgoing":[],
                "inbox":[{"id":"11","card":${thCard("movie-tmdb-1")},"from":{"username":"bo","name":"Bo"},"note":"Se den!","seen":false}],
                "sent":[{"id":"12","card":${thCard("request-movie-5")},"to":{"username":"bo","name":"Bo"},"thanked":true}],
                "unseen":1}""",
            )
            json(
                "GET", "th", "/api/app/v1/friends/user/bo",
                """{"friend":{"username":"bo","name":"Bo"},"shares":true,"match":87,"common":12,
                "counts":{"films":40,"series":9,"episodes":300,"rated":30,"average":7.4},
                "watching":[${thCard("series-tvdb-9")}],
                "recent":[{"card":${thCard("movie-tmdb-1")},"score":9.0,"episode":null}],
                "both_liked":[${thCard("movie-tmdb-2")}],"both_planned":[],
                "lists":[$list]}""",
            )
            json("GET", "th", "/api/app/v1/users/search", """{"items":[{"username":"kid","name":"Kid","state":"none"}]}""")
            json("POST", "th", "/api/app/v1/friends/request", """{"state":"sent"}""")
            json("POST", "th", "/api/app/v1/friends/answer", """{"ok":true,"state":"friends"}""")
            json("POST", "th", "/api/app/v1/friends/remove", """{"ok":true}""")
            json("POST", "th", "/api/app/v1/recommendations/11", """{"ok":true}""")
        }
        apiTest(up) {
            val hub: FriendsHub = getOk("/v1/friends/hub")
            assertEquals(87, hub.friends.single().match)
            assertEquals("kid", hub.incoming.single().user.username)
            assertEquals("Se den!", hub.inbox.single().note)
            assertEquals("movie-tmdb-1", hub.inbox.single().card.id)
            assertEquals("bo", hub.sent.single().to?.username)
            assertTrue(hub.sent.single().thanked)
            assertEquals(1, hub.unseen)

            val page: FriendPage = getOk("/v1/friends/u/bo")
            assertEquals(87, page.match)
            assertEquals(40, page.counts?.films)
            assertEquals(9f, page.recent.single().rating)
            assertEquals(listOf("movie-tmdb-2"), page.bothLiked.map { it.id })
            assertEquals("3", page.lists.single().id)
            assertEquals(HttpStatusCode.NotFound, client.get("/v1/friends/u/b%20o") { signedIn() }.status)

            assertEquals(emptyList(), getOk<PeopleSearch>("/v1/users/search?q=k").items)
            assertEquals("none", getOk<PeopleSearch>("/v1/users/search?q=ki").items.single().state)
            assertEquals(1, up.calls("th", "/api/app/v1/users/search").size)

            val asked = postJson("/v1/friends/requests", """{"username":"kid"}""")
            assertEquals("sent", ApiJson.decodeFromString<FriendState>(asked.bodyAsText()).state)
            val answered = postJson("/v1/friends/requests/7", """{"accept":true}""")
            assertEquals("friends", ApiJson.decodeFromString<FriendState>(answered.bodyAsText()).state)
            val answer = up.bodyOf(up.calls("th", "/api/app/v1/friends/answer", "POST").single())
            assertTrue("\"id\":\"7\"" in answer && "\"accept\":true" in answer, answer)
            assertEquals(HttpStatusCode.OK, postJson("/v1/friends/u/bo/remove", "{}").status)

            assertEquals(HttpStatusCode.OK, postJson("/v1/recommendations/11", """{"action":"thanks"}""").status)
            assertTrue("\"action\":\"thanks\"" in up.bodyOf(up.calls("th", "/api/app/v1/recommendations/11", "POST").single()))
            assertEquals(HttpStatusCode.BadRequest, postJson("/v1/recommendations/11", """{"action":"boom"}""").status)
            assertEquals(HttpStatusCode.NotFound, postJson("/v1/recommendations/x", """{"action":"seen"}""").status)
        }
    }

    @Test
    fun `the friends' row on Hjem carries who and their note, without Se alle`() {
        val recCard = thCard("movie-tmdb-1").dropLast(1) +
            ""","recommendation":{"id":"11","from":{"username":"bo","name":"Bo"},"note":"Se den!","at":"2026-12-24T10:00:00+00:00"},"friends":[{"name":"Bo","rating":9}]}"""
        val up = Upstreams().apply {
            json(
                "GET", "th", "/api/app/v1/page",
                """{"page":"home","rows":[{"id":"friend_recs","kind":"friend_recs","style":"friends","title":"Bo anbefaler","browsable":false,"items":[$recCard]}]}""",
            )
            json("GET", "silo", "/api/v2/home/sections", """{"sections":[]}""")
        }
        apiTest(up) {
            val page: Page = getOk("/v1/pages/home")
            val row = page.rows.single { it.id == "friend_recs" }
            assertEquals(Style.FRIENDS, row.style)
            assertFalse(row.browsable)
            val card = row.items.single()
            assertEquals("11", card.recommendation?.id)
            assertEquals("Bo", card.recommendation?.from?.name)
            assertEquals("Se den!", card.recommendation?.note)
            assertEquals("Bo", card.friends.single().name)
        }
    }
}
