package io.github.steffenbb.lanterntv.api

import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Page
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.delay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Lantern Track's wave 2 contract (docs-app-contract-notes.md on its side). */
class ContractWave2Test {
    private fun ext(card: String, extra: String) = card.removeSuffix("}") + ",$extra}"

    @Test
    fun `taste_known, hero callout and why, row action and reason key pass through`() {
        val up = Upstreams().apply {
            json(
                "GET", "th", "/api/app/v1/page",
                """{"page":"home","taste_known":false,"hero":[${ext(thCard("movie-tmdb-1", match = null), "\"callout\":\"Mørk krimi\",\"why\":[\"Du gav Borgen 9\",\" \"]")}],
                "rows":[{"id":"taste_test","kind":"taste_test","title":"Lær din smag at kende","style":"poster","action":"taste_test",
                "subtitle":"Sig ja eller nej","reason":{"kind":"taste_test","text":"Jo mere vi ved","key":"k1"},"items":[${thCard("movie-tmdb-2", match = null)}]}]}""",
            )
        }
        apiTest(up) {
            val page = ApiJson.decodeFromString<Page>(client.get("/v1/pages/home") { signedIn() }.bodyAsText())
            assertEquals(false, page.tasteKnown)
            val hero = page.hero!!.items.single()
            assertEquals("Mørk krimi", hero.callout)
            assertEquals(listOf("Du gav Borgen 9"), hero.why)
            assertNull(hero.match)
            val row = page.rows.single()
            assertEquals("taste_test", row.action)
            assertEquals("k1", row.reason?.key)
            assertEquals("Sig ja eller nej", row.subtitle)
        }
    }

    @Test
    fun `stopped films already in Fortsaet leave that row`() {
        val up = Upstreams().apply {
            json(
                "GET", "th", "/api/app/v1/page",
                """{"page":"home","rows":[{"id":"stopped_film","kind":"stopped_film","title":"Film du stoppede","style":"continue",
                "items":[${thCard("movie-tmdb-3")},${thCard("movie-tmdb-4")}]},
                {"id":"movie.stopped_film","kind":"stopped_film","title":"Kun den ene","style":"continue","items":[${thCard("movie-tmdb-3")}]}]}""",
            )
            json(
                "GET", "silo", "/api/v2/home/sections",
                """{"sections":[{"id":"cw","section_type":"continue_watching","has_more":false,"items":[
                {"content_id":"movie-tmdb-3","type":"movie","title":"T3","position_seconds":60,"duration_seconds":6000}]}]}""",
            )
        }
        apiTest(up) {
            val page = ApiJson.decodeFromString<Page>(client.get("/v1/pages/home") { signedIn() }.bodyAsText())
            assertEquals(listOf("continue", "stopped_film"), page.rows.map { it.id })
            assertEquals(listOf("movie-tmdb-4"), page.rows[1].items.map { it.id })
        }
    }

    @Test
    fun `the trailer row keeps only cards with a trailer, each with it`() {
        val up = Upstreams().apply {
            json(
                "GET", "th", "/api/app/v1/page",
                """{"page":"new","rows":[{"id":"trailers","kind":"trailers","title":"Trailere","style":"trailers",
                "items":[${thCard("movie-tmdb-5")},${thCard("movie-tmdb-6")}]},
                {"id":"soon","kind":"coming","title":"Snart","style":"landscape","items":[${thCard("movie-tmdb-7")}]}]}""",
            )
            json(
                "GET", "silo", "/api/v2/catalog/items/movie-tmdb-5",
                """{"content_id":"movie-tmdb-5","type":"movie","title":"F","videos":[{"site":"YouTube","site_key":"yt5","kind":"Trailer","is_official":true}]}""",
            )
            json("GET", "silo", "/api/v2/catalog/items/movie-tmdb-6", """{"content_id":"movie-tmdb-6","type":"movie","title":"G"}""")
        }
        apiTest(up) {
            suspend fun page(): Page = ApiJson.decodeFromString(client.get("/v1/pages/new") { signedIn() }.bodyAsText())
            // Nothing known yet: the row waits for its trailers.
            assertEquals(listOf("soon"), page().rows.map { it.id })
            var trailers: List<String>? = null
            repeat(50) {
                if (trailers == null) {
                    delay(40)
                    trailers = page().rows.firstOrNull { it.id == "trailers" }?.items?.map { it.preview?.previewYouTubeKey ?: "-" }
                }
            }
            assertEquals(listOf("yt5"), trailers)
        }
    }

    @Test
    fun `fewer rows goes with the row's key, and a row that cannot be adjusted is a clean 400`() {
        val up = Upstreams().apply {
            on("POST", "th", "/api/app/v1/feedback") { request ->
                if ("\"row_id\":\"foryou\"" in String(request.body.toByteArray())) respondJson("""{"error":"row_not_adjustable"}""", 400)
                else respondJson("""{"ok":true}""")
            }
        }
        apiTest(up) {
            val ok = client.post("/v1/feedback") {
                signedIn(); contentType(ContentType.Application.Json)
                setBody("""{"action":"fewer_row","rowId":"theme:3","rowKey":"dogs"}""")
            }
            assertEquals(HttpStatusCode.OK, ok.status)
            assertTrue(""""row_key":"dogs"""" in up.bodyOf(up.calls("th", "/api/app/v1/feedback", "POST").first()))
            val refused = client.post("/v1/feedback") {
                signedIn(); contentType(ContentType.Application.Json)
                setBody("""{"action":"fewer_row","rowId":"foryou"}""")
            }
            assertEquals(HttpStatusCode.BadRequest, refused.status)
            assertEquals("""{"error":"row_not_adjustable"}""", refused.bodyAsText())
        }
    }

    @Test
    fun `home moods row maps media_type mood to CardKind MOOD and Action OpenMood without hitting Silo overlay`() {
        val up = Upstreams().apply {
            json(
                "GET", "th", "/api/app/v1/page",
                """{"page":"home","taste_known":true,"hero":[],
                "rows":[{"id":"moods","kind":"moods","title":"Hvad har du lyst til?","style":"mood",
                "items":[{"id":"mood:cozy","media_type":"mood","tmdb_id":null,"title":"Hyggeligt","query":"hyggelig aften"}]}]}""",
            )
        }
        apiTest(up) {
            val page = ApiJson.decodeFromString<Page>(client.get("/v1/pages/home") { signedIn() }.bodyAsText())
            val row = page.rows.single { it.id == "moods" }
            val card = row.items.single()
            assertEquals(CardKind.MOOD, card.kind)
            assertEquals("Hyggeligt", card.title)
            val action = assertIs<Action.OpenMood>(card.action)
            assertEquals("hyggelig aften", action.query)
            assertTrue(up.calls("silo", "/api/v2/catalog/items/batch", "POST").isEmpty())
        }
    }

    @Test
    fun `cached season episodes fail closed when Silo overlay fails`() {
        var batchFails = false
        var episodes404 = false
        val up = Upstreams().apply {
            on("GET", "silo", "/api/v2/catalog/series/series-tmdb-10/seasons/1/episodes") {
                if (episodes404) {
                    respondJson("""{"error":"not_found"}""", 404)
                } else {
                    respondJson("""{"items":[{"content_id":"episode-tmdb-101","episode_number":1,"title":"Pilot"}]}""")
                }
            }
            on("POST", "silo", "/api/v2/catalog/items/batch") {
                if (batchFails) respondJson("""{"error":"boom"}""", 500)
                else respondJson("""{"items":[{"content_id":"episode-tmdb-101"}]}""")
            }
        }
        apiTest(up) {
            // Prime shared episode cache with primary profile
            val first = client.get("/v1/titles/series-tmdb-10/seasons/1") { signedIn() }
            assertEquals(HttpStatusCode.OK, first.status)

            // Restricted profile hits cache while overlay batch fails -> must fall back to Silo and fail closed with 404
            batchFails = true
            episodes404 = true
            val restricted = client.get("/v1/titles/series-tmdb-10/seasons/1") {
                header(HttpHeaders.Authorization, "Bearer $GOOD_TOKEN")
                header("X-Profile-Id", "p2")
            }
            assertEquals(HttpStatusCode.NotFound, restricted.status)
        }
    }
}


