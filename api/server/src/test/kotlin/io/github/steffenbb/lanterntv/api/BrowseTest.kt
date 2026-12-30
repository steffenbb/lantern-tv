package io.github.steffenbb.lanterntv.api

import io.github.steffenbb.lanterntv.api.model.BrowsePage
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.ApplicationTestBuilder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BrowseTest {
    // Row order: Zorro, Ørnen, Alfa, Æblet, Åen, Bamse.
    private val row = """{"id":"because:2","kind":"because","title":"Fordi du så Borgen","style":"because","total":6,"items":[
        ${thCard("movie-tmdb-1", "Zorro", year = 1998, runtime = 136, rating = 6.8, match = 70.0, addedAt = "2024-03-01T00:00:00+00:00", genres = listOf("Action", "Eventyr"), contentRating = "11")},
        ${thCard("series-tvdb-2", "Ørnen", year = 2004, runtime = 58, rating = 8.1, match = 91.0, addedAt = "2023-01-01T00:00:00+00:00", genres = listOf("Krimi", "Drama"), friends = """[{"name":"Bo","rating":9}]""", contentRating = "15")},
        ${thCard("movie-tmdb-3", "Alfa", year = 2018, runtime = 96, rating = 5.9, match = 55.0, addedAt = "2025-06-01T00:00:00+00:00", genres = listOf("Drama"), contentRating = "A", planned = true)},
        ${thCard("movie-tmdb-4", "Æblet", year = 1991, runtime = 120, rating = 7.2, match = 88.0, addedAt = null, genres = listOf("Drama", "Komedie"), friends = """[{"name":"Ida","rating":6}]""", contentRating = "7")},
        ${thCard("series-tvdb-5", "Åen", year = 2021, runtime = 30, rating = null, match = null, addedAt = "2022-01-01T00:00:00+00:00", genres = listOf("Komedie"), contentRating = null, seen = true)},
        ${thCard("movie-tmdb-6", "Bamse", year = 2010, runtime = null, rating = 6.0, match = 60.0, addedAt = "2024-12-01T00:00:00+00:00", genres = listOf("Familie"), contentRating = "A")}
    ]}"""

    private val batch = """{"items":[
        {"content_id":"movie-tmdb-1","original_language":"en","overlay_summary":{"resolution":"4K","hdr":"HDR10"},"user_state":{"played":true}},
        {"content_id":"series-tvdb-2","original_language":"da","position_seconds":100,"duration_seconds":1000},
        {"content_id":"movie-tmdb-3","original_language":"da","overlay_summary":{"resolution":"1080p"}},
        {"content_id":"movie-tmdb-4","original_language":"da","user_state":{"in_watchlist":true}},
        {"content_id":"movie-tmdb-6","original_language":"sv","overlay_summary":{"resolution":"2160p"}}
    ],"missing_ids":["series-tvdb-5"]}"""

    private fun upstreams() = Upstreams().apply {
        json("GET", "th", "/api/app/v1/rows/because:2", row)
        json("POST", "silo", "/api/v2/catalog/items/batch", batch)
    }

    private suspend fun ApplicationTestBuilder.browse(query: String = ""): BrowsePage {
        val response = client.get("/v1/rows/because:2?page=home$query") { signedIn() }
        assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
        return ApiJson.decodeFromString(response.bodyAsText())
    }

    private fun BrowsePage.titles() = items.map { it.title }

    @Test
    fun `the row's own order by default`() = apiTest(upstreams()) {
        val page = browse()
        assertEquals(listOf("Zorro", "Ørnen", "Alfa", "Æblet", "Åen", "Bamse"), page.titles())
        assertEquals(6, page.total)
        assertEquals("Fordi du så Borgen", page.title)
        assertNull(page.cursor)
    }

    @Test
    fun `title sorts the Danish way`() = apiTest(upstreams()) {
        assertEquals(listOf("Alfa", "Bamse", "Zorro", "Æblet", "Ørnen", "Åen"), browse("&sort=title").titles())
    }

    @Test
    fun `the other sorts`() = apiTest(upstreams()) {
        assertEquals(listOf("Ørnen", "Æblet", "Zorro", "Bamse", "Alfa", "Åen"), browse("&sort=match").titles())
        assertEquals(listOf("Alfa", "Bamse", "Zorro", "Ørnen", "Åen", "Æblet"), browse("&sort=added").titles())
        assertEquals(listOf("Åen", "Alfa", "Bamse", "Ørnen", "Zorro", "Æblet"), browse("&sort=released").titles())
        assertEquals(listOf("Ørnen", "Æblet", "Zorro", "Bamse", "Alfa", "Åen"), browse("&sort=rating").titles())
        assertEquals(listOf("Ørnen", "Æblet", "Zorro", "Alfa", "Åen", "Bamse"), browse("&sort=friends").titles())
        assertEquals(listOf("Åen", "Ørnen", "Alfa", "Æblet", "Zorro", "Bamse"), browse("&sort=shortest").titles())
        assertEquals(listOf("Zorro", "Æblet", "Alfa", "Ørnen", "Åen", "Bamse"), browse("&sort=longest").titles())
    }

    @Test
    fun `filters from Lantern Track's cards`() = apiTest(upstreams()) {
        assertEquals(listOf("Ørnen", "Åen"), browse("&kinds=series").titles())
        assertEquals(listOf("Ørnen", "Alfa", "Æblet"), browse("&genres=drama").titles())
        assertEquals(listOf("Ørnen", "Æblet", "Åen"), browse("&genres=Krimi,Komedie").titles())
        assertEquals(listOf("Zorro", "Æblet"), browse("&yearFrom=1990&yearTo=1999").titles())
        assertEquals(listOf("Ørnen", "Alfa"), browse("&runtimeMin=50&runtimeMax=100").titles())
        assertEquals(listOf("Zorro", "Alfa", "Æblet", "Bamse"), browse("&maxAgeRating=11").titles())
        assertEquals(listOf("Ørnen", "Æblet"), browse("&minRating=7").titles())
        assertEquals(listOf("Ørnen", "Æblet"), browse("&friendsSeen=true").titles())
        assertEquals(listOf("Ørnen"), browse("&kinds=series&genres=Drama").titles())
    }

    @Test
    fun `filters from Silo's state`() = apiTest(upstreams()) {
        // Zorro played in Silo, Åen seen in Lantern Track (Silo does not have it).
        assertEquals(listOf("Zorro", "Åen"), browse("&watched=watched").titles())
        assertEquals(listOf("Ørnen"), browse("&watched=started").titles())
        assertEquals(listOf("Alfa", "Æblet", "Bamse"), browse("&watched=unwatched").titles())
        assertEquals(listOf("Zorro", "Bamse"), browse("&quality=4k").titles())
        assertEquals(listOf("Zorro"), browse("&quality=hdr").titles())
        assertEquals(listOf("Ørnen", "Alfa", "Æblet"), browse("&languages=da").titles())
        // Alfa planned in Lantern Track, Æblet on Silo's watchlist.
        assertEquals(listOf("Alfa", "Æblet"), browse("&onMyList=true").titles())
    }

    @Test
    fun `facets count the whole row`() = apiTest(upstreams()) {
        val facets = browse("&kinds=series").facets
        assertEquals(3, facets.genres["Drama"])
        assertEquals(2, facets.genres["Komedie"])
        assertEquals(mapOf(2020 to 1, 2010 to 2, 2000 to 1, 1990 to 2), facets.decades)
        assertEquals(listOf(2020, 2010, 2000, 1990), facets.decades.keys.toList())
        assertEquals(mapOf("da" to 3, "en" to 1, "sv" to 1), facets.languages)
        assertEquals(2, facets.quality["4k"])
        assertEquals(1, facets.quality["hdr"])
    }

    @Test
    fun `a cursor pages through the sorted, filtered row`() = apiTest(upstreams()) {
        val first = browse("&sort=title&limit=2")
        assertEquals(listOf("Alfa", "Bamse"), first.titles())
        assertEquals(6, first.total)
        val cursor = assertNotNull(first.cursor)
        val second = browse("&sort=title&limit=2&cursor=$cursor")
        assertEquals(listOf("Zorro", "Æblet"), second.titles())
        val third = browse("&sort=title&limit=2&cursor=${second.cursor}")
        assertEquals(listOf("Ørnen", "Åen"), third.titles())
        assertNull(third.cursor)
    }

    @Test
    fun `the row is fetched once and kept`() {
        val up = upstreams()
        apiTest(up) {
            browse()
            browse("&sort=title")
            browse("&kinds=movie")
            assertEquals(1, up.calls("th", "/api/app/v1/rows/because:2").size)
            assertEquals("anna", up.calls("th", "/api/app/v1/rows/because:2").single().url.parameters["user"])
            assertEquals(1, up.calls("silo", "/api/v2/catalog/items/batch", "POST").size)
        }
    }

    @Test
    fun `browsed cards get Silo's state`() = apiTest(upstreams()) {
        val cards = browse().items
        assertTrue("watched" in cards[0].badges)
        assertEquals(0.1f, cards[1].progress)
    }

    @Test
    fun `nonsense parameters are 400`() = apiTest(upstreams()) {
        assertEquals(HttpStatusCode.BadRequest, client.get("/v1/rows/because:2?sort=loudest") { signedIn() }.status)
        assertEquals(HttpStatusCode.BadRequest, client.get("/v1/rows/because:2?cursor=!!") { signedIn() }.status)
        assertEquals(HttpStatusCode.BadRequest, client.get("/v1/rows/because:2?yearFrom=old") { signedIn() }.status)
        assertEquals(HttpStatusCode.BadRequest, client.get("/v1/rows/because:2?watched=maybe") { signedIn() }.status)
    }

    @Test
    fun `an unknown row is 404 with Lantern Track's code`() {
        val up = Upstreams().apply { json("GET", "th", "/api/app/v1/rows/nope", """{"error":"unknown_row"}""", 404) }
        apiTest(up) {
            val response = client.get("/v1/rows/nope") { signedIn() }
            assertEquals(HttpStatusCode.NotFound, response.status)
            assertEquals("""{"error":"unknown_row"}""", response.bodyAsText())
        }
    }

    @Test
    fun `continue watching can be browsed too`() {
        val up = Upstreams().apply {
            json(
                "GET", "silo", "/api/v2/home/sections",
                """{"sections":[{"id":"cw","section_type":"continue_watching","has_more":true,"items":[{"content_id":"movie-tmdb-1","type":"movie","title":"Zorro"}]}]}""",
            )
            json(
                "GET", "silo", "/api/v2/home/sections/cw/items",
                """{"id":"cw","section_type":"continue_watching","items":[{"content_id":"movie-tmdb-1","type":"movie","title":"Zorro","year":1998},{"content_id":"movie-tmdb-2","type":"movie","title":"Ålen","year":2001}]}""",
            )
        }
        apiTest(up) {
            val response = client.get("/v1/rows/continue?sort=title") { signedIn() }
            assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
            val page = ApiJson.decodeFromString<BrowsePage>(response.bodyAsText())
            assertEquals(listOf("Zorro", "Ålen"), page.titles())
            assertEquals("Fortsæt med at se", page.title)
            assertEquals(mapOf(2000 to 1, 1990 to 1), page.facets.decades)
        }
    }
}
