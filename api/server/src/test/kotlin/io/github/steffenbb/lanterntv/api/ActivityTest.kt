package io.github.steffenbb.lanterntv.api

import io.github.steffenbb.lanterntv.api.model.SearchResults
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ActivityTest {
    private fun upstreams() = Upstreams().apply {
        json("GET", "th", "/api/app/v1/page", """{"page":"home","hero":[],"rows":[{"id":"top10","kind":"top10","title":"Top","style":"top10","items":[${thCard("movie-tmdb-1")}]}]}""")
        json("GET", "th", "/api/app/v1/rows/top10", """{"id":"top10","kind":"top10","title":"Top","style":"top10","items":[${thCard("movie-tmdb-1")}]}""")
        json("POST", "th", "/api/app/v1/feedback", """{"ok":true}""")
        json("POST", "th", "/api/app/v1/events", """{"ok":true}""")
    }

    @Test
    fun `feedback goes to Lantern Track as the profile and forgets the user's pages and rows`() {
        val up = upstreams()
        apiTest(up) {
            client.get("/v1/pages/home") { signedIn("p2") }
            client.get("/v1/rows/top10") { signedIn("p2") }
            client.get("/v1/pages/home") { signedIn("p2") }
            assertEquals(1, up.calls("th", "/api/app/v1/page").size)

            val response = client.post("/v1/feedback") {
                signedIn("p2")
                contentType(ContentType.Application.Json)
                setBody("""{"action":"not_for_me","contentId":"movie-tmdb-1"}""")
            }
            assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
            assertEquals("""{"ok":true}""", response.bodyAsText())
            val sent = up.bodyOf(up.calls("th", "/api/app/v1/feedback", "POST").single())
            assertEquals("""{"silo_username":"anna#Børn","action":"not_for_me","content_id":"movie-tmdb-1","profile_id":"p2"}""", sent)

            client.get("/v1/pages/home") { signedIn("p2") }
            client.get("/v1/rows/top10") { signedIn("p2") }
            assertEquals(2, up.calls("th", "/api/app/v1/page").size)
            assertEquals(2, up.calls("th", "/api/app/v1/rows/top10").size)
        }
    }

    @Test
    fun `a rating carries its value, an unknown action is 400`() {
        val up = upstreams()
        apiTest(up) {
            client.post("/v1/feedback") {
                signedIn()
                contentType(ContentType.Application.Json)
                setBody("""{"action":"rate","contentId":"movie-tmdb-1","value":8}""")
            }
            assertTrue("\"value\":8.0" in up.bodyOf(up.calls("th", "/api/app/v1/feedback", "POST").single()))
            val bad = client.post("/v1/feedback") {
                signedIn()
                contentType(ContentType.Application.Json)
                setBody("""{"action":"shout","contentId":"movie-tmdb-1"}""")
            }
            assertEquals(HttpStatusCode.BadRequest, bad.status)
        }
    }

    @Test
    fun `events are accepted at once and sent on`() {
        val up = upstreams()
        apiTest(up) {
            val response = client.post("/v1/events") {
                signedIn()
                contentType(ContentType.Application.Json)
                setBody("""{"impressions":[{"row":"top10","ids":["movie-tmdb-1","movie-tmdb-2"]}],"opened":{"row":"top10","id":"movie-tmdb-1"}}""")
            }
            assertEquals(HttpStatusCode.Accepted, response.status)
            withTimeout(5_000) {
                while (up.calls("th", "/api/app/v1/events", "POST").isEmpty()) delay(10)
            }
            val sent = up.bodyOf(up.calls("th", "/api/app/v1/events", "POST").single())
            assertEquals(
                """{"silo_username":"anna","impressions":[{"row":"top10","ids":["movie-tmdb-1","movie-tmdb-2"]}],"opened":{"row":"top10","id":"movie-tmdb-1"},"profile_id":"p1"}""",
                sent,
            )
        }
    }

    @Test
    fun `search and mood give cards`() {
        val up = upstreams().apply {
            json("GET", "th", "/api/app/v1/search", """{"query":"borg","results":[${thCard("series-tvdb-9", "Borgen")}],"suggestion":null}""")
            json("GET", "th", "/api/app/v1/mood", """{"query":"hyggeligt","simple":true,"total":1,"results":[${thCard("movie-tmdb-2")}]}""")
        }
        apiTest(up) {
            val search = ApiJson.decodeFromString<SearchResults>(client.get("/v1/search?q=borg") { signedIn() }.bodyAsText())
            assertEquals(listOf("Borgen"), search.items.map { it.title })
            val mood = ApiJson.decodeFromString<SearchResults>(client.get("/v1/mood?q=hyggeligt") { signedIn() }.bodyAsText())
            assertEquals(1, mood.total)
            assertEquals(HttpStatusCode.BadRequest, client.get("/v1/search?q=") { signedIn() }.status)
        }
    }

    @Test
    fun `suggestions come light, small and kept a while`() {
        val up = upstreams().apply {
            json(
                "GET", "th", "/api/app/v1/search/suggest",
                """{"query":"game th","suggestions":[""" +
                    """{"kind":"title","id":"series-tvdb-1","text":"Game of Thrones","year":2011,"media_type":"tv","image":"https://image.tmdb.org/t/p/w500/a.jpg"},""" +
                    """{"kind":"person","id":"22970","text":"Peter Dinklage","image":null},""" +
                    """{"kind":"collection","id":"x","text":"Unknown kind"}]}""",
            )
        }
        apiTest(up) {
            val first = ApiJson.decodeFromString<io.github.steffenbb.lanterntv.api.model.SearchSuggestions>(client.get("/v1/search/suggest?q=game%20th") { signedIn() }.bodyAsText())
            assertEquals(listOf("title", "person"), first.suggestions.map { it.kind })
            assertEquals("https://image.tmdb.org/t/p/w154/a.jpg", first.suggestions[0].image)
            assertEquals("tv", first.suggestions[0].mediaType)
            client.get("/v1/search/suggest?q=Game%20th") { signedIn() }
            assertEquals(1, up.calls("th", "/api/app/v1/search/suggest").size)
            val short = ApiJson.decodeFromString<io.github.steffenbb.lanterntv.api.model.SearchSuggestions>(client.get("/v1/search/suggest?q=g") { signedIn() }.bodyAsText())
            assertEquals(emptyList(), short.suggestions)
            assertEquals(1, up.calls("th", "/api/app/v1/search/suggest").size)
        }
    }
}
