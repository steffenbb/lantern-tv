package io.github.steffenbb.lanterntv.api

import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.BrowsePage
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.FollowState
import io.github.steffenbb.lanterntv.api.model.Genres
import io.github.steffenbb.lanterntv.api.model.Page
import io.github.steffenbb.lanterntv.api.model.PersonPage
import io.github.steffenbb.lanterntv.api.model.Sort
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.api.model.TitleDetail
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CatalogTest {
    private val firstPage = """{"type":"movie","sort":"recommended","total":45,"cursor":"30","items":[
        ${thCard("movie-tmdb-1", "Alfa")},
        ${thCard("movie-tmdb-2", "Bamse")}
    ],"facets":{"genres":{"Drama":30,"Komedie":12},"decades":{"2020":20,"1990":5},"languages":{"da":10,"en":35},
        "countries":{"DK":10},"ageRatings":{"A":3,"15":20}}}"""
    private val lastPage = """{"type":"movie","sort":"recommended","total":45,"cursor":null,"items":[${thCard("movie-tmdb-3", "Cirkus")}],"facets":null}"""

    private val batch = """{"items":[
        {"content_id":"movie-tmdb-1","overlay_summary":{"resolution":"4K","hdr":"DV"},"position_seconds":600,"duration_seconds":6000},
        {"content_id":"movie-tmdb-2","user_state":{"played":true}}
    ],"missing_ids":[]}"""

    private fun upstreams() = Upstreams().apply {
        on("GET", "th", "/api/app/v1/catalog/movie") { request ->
            respondJson(if (request.url.parameters["cursor"] == "30") lastPage else firstPage)
        }
        json("POST", "silo", "/api/v2/catalog/items/batch", batch)
        json(
            "GET", "th", "/api/app/v1/catalog/tv/genres",
            """{"type":"tv","genres":[{"name":"Krimi","count":40,"backdrop":"https://image.tmdb.org/t/p/w1280/k.jpg","color":"#334155"},
            {"name":"Komedie","count":12,"backdrop":null}]}""",
        )
        json("POST", "th", "/api/app/v1/feedback", """{"ok":true}""")
    }

    private suspend fun ApplicationTestBuilder.catalog(query: String = ""): BrowsePage {
        val response = client.get("/v1/catalog/movie$query") { signedIn() }
        assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
        return ApiJson.decodeFromString(response.bodyAsText())
    }

    @Test
    fun `a page of the catalog with Silo's state on its cards`() {
        val up = upstreams()
        apiTest(up) {
            val page = catalog()
            assertEquals("catalog:movie", page.rowId)
            assertEquals("Alle film", page.title)
            assertEquals(45, page.total)
            assertEquals(listOf("Alfa", "Bamse"), page.items.map { it.title })
            assertEquals(0.1f, page.items[0].progress)
            assertTrue("4k" in page.items[0].badges && "dolby_vision" in page.items[0].badges)
            assertTrue("watched" in page.items[1].badges)
            assertEquals(mapOf("Drama" to 30, "Komedie" to 12), page.facets.genres)
            assertEquals(mapOf(2020 to 20, 1990 to 5), page.facets.decades)
            assertEquals(mapOf("DK" to 10), page.facets.countries)
            assertEquals(mapOf("A" to 3, "15" to 20), page.facets.ageRatings)
            assertTrue(page.facets.quality.isEmpty())
            assertTrue(Sort.POPULAR in page.sorts)
            // Lantern Track's first page, 30 cards, with facets; only the page's cards asked of Silo
            val asked = up.calls("th", "/api/app/v1/catalog/movie").single().url.parameters
            assertEquals("30", asked["limit"])
            assertEquals("recommended", asked["sort"])
            assertNull(asked["cursor"])
            assertNull(asked["facets"])
            assertEquals("anna", asked["user"])
            assertTrue("movie-tmdb-1" in up.bodyOf(up.calls("silo", "/api/v2/catalog/items/batch", "POST").single()))

            val next = catalog("?cursor=${page.cursor}")
            assertEquals(listOf("Cirkus"), next.items.map { it.title })
            assertNull(next.cursor)
            val later = up.calls("th", "/api/app/v1/catalog/movie").last().url.parameters
            assertEquals("30", later["cursor"])
            assertEquals("0", later["facets"])
        }
    }

    @Test
    fun `filters and sorts go to Lantern Track by its names and answers are kept`() {
        val up = upstreams()
        apiTest(up) {
            val query = "?sort=popular&limit=50&genres=Komedie,Drama&yearFrom=1990&yearTo=1999&runtimeMax=100" +
                "&languages=da&countries=dk&maxAgeRating=11&minRating=7&watched=unwatched&onMyList=false&friendsSeen=true"
            catalog(query)
            catalog(query)
            val calls = up.calls("th", "/api/app/v1/catalog/movie")
            assertEquals(1, calls.size)
            val p = calls.single().url.parameters
            assertEquals("popular", p["sort"])
            assertEquals("50", p["limit"])
            assertEquals("Drama,Komedie", p["genres"])
            assertEquals("1990", p["yearFrom"])
            assertEquals("1999", p["yearTo"])
            assertEquals("100", p["runtimeMax"])
            assertEquals("da", p["languages"])
            assertEquals("DK", p["countries"])
            assertEquals("11", p["maxAgeRating"])
            assertEquals("7.0", p["minRating"])
            assertEquals("unwatched", p["watched"])
            assertEquals("false", p["onMyList"])
            assertEquals("true", p["friendsSeen"])
            assertEquals("Komedie", catalog("?genres=Komedie").title)
            // At most 100 a page
            catalog("?limit=500")
            assertEquals("100", up.calls("th", "/api/app/v1/catalog/movie").last().url.parameters["limit"])
        }
    }

    @Test
    fun `an ETag, bad queries and unknown types`() {
        val up = upstreams().apply {
            json("GET", "th", "/api/app/v1/catalog/tv", """{"error":"bad_filter"}""", status = 400)
        }
        apiTest(up) {
            val first = client.get("/v1/catalog/movie") { signedIn() }
            val etag = assertNotNull(first.headers[HttpHeaders.ETag])
            val again = client.get("/v1/catalog/movie") {
                signedIn()
                header(HttpHeaders.IfNoneMatch, etag)
            }
            assertEquals(HttpStatusCode.NotModified, again.status)
            assertEquals(HttpStatusCode.BadRequest, client.get("/v1/catalog/movie?sort=loud") { signedIn() }.status)
            assertEquals(HttpStatusCode.BadRequest, client.get("/v1/catalog/movie?cursor=nope") { signedIn() }.status)
            val upstreamBad = client.get("/v1/catalog/tv") { signedIn() }
            assertEquals(HttpStatusCode.BadRequest, upstreamBad.status)
            assertEquals("""{"error":"bad_filter"}""", upstreamBad.bodyAsText())
            assertEquals(HttpStatusCode.NotFound, client.get("/v1/catalog/books") { signedIn() }.status)
        }
    }

    @Test
    fun `genres with tile-sized backdrops`() = apiTest(upstreams()) {
        val response = client.get("/v1/catalog/tv/genres") { signedIn() }
        assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
        val genres: Genres = ApiJson.decodeFromString(response.bodyAsText())
        assertEquals("tv", genres.type)
        assertEquals(listOf("Krimi", "Komedie"), genres.genres.map { it.name })
        assertEquals("https://image.tmdb.org/t/p/w780/k.jpg", genres.genres[0].backdrop)
        assertEquals("#334155", genres.genres[0].color)
        assertEquals(40, genres.genres[0].count)
        assertNull(genres.genres[1].backdrop)
    }

    @Test
    fun `the Film page's genre row opens the catalog`() {
        val genreCard = { name: String, count: Int ->
            """{"id":"genre:$name","media_type":"genre","title":"$name","genre":"$name","type":"movie","count":$count,
            "color":"#9F1239","backdrop":"https://image.tmdb.org/t/p/w1280/$name.jpg"}"""
        }
        val up = upstreams().apply {
            json(
                "GET", "th", "/api/app/v1/page",
                """{"page":"movie","catalog":{"type":"movie","total":1234},"hero":[],"rows":[
                {"id":"foryou-movie","kind":"foryou","title":"Film til dig","style":"poster","items":[${thCard("movie-tmdb-1")}]},
                {"id":"genres","kind":"genres","title":"Genrer","style":"mood","items":[${genreCard("Drama", 300)},${genreCard("Komedie", 120)}]}
                ]}""",
            )
        }
        apiTest(up) {
            val response = client.get("/v1/pages/movie") { signedIn() }
            assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
            val page: Page = ApiJson.decodeFromString(response.bodyAsText())
            // On the wire the catalog's type is "catalogType" ("type" names the action)
            assertTrue("""{"type":"open_catalog","catalogType":"movie","genre":"Drama"}""" in response.bodyAsText())
            val row = page.rows.single { it.id == "genres" }
            assertEquals("genres", row.kind)
            assertEquals(Style.MOOD, row.style)
            assertEquals("Genrer", row.title)
            assertFalse(row.browsable)
            assertNull(row.itemsCursor)
            val all = row.items.first()
            assertEquals(CardKind.MOOD, all.kind)
            assertEquals("Alle film", all.title)
            assertEquals(listOf("1234 film"), all.meta)
            assertEquals(Action.OpenCatalog("movie"), all.action)
            val drama = row.items[1]
            assertEquals("Drama", drama.title)
            assertEquals(CardKind.MOOD, drama.kind)
            assertEquals(Action.OpenCatalog("movie", "Drama"), drama.action)
            assertEquals("https://image.tmdb.org/t/p/w780/Drama.jpg", drama.artwork.backdrop)
            assertEquals("#9F1239", drama.artwork.color)
            assertEquals(listOf("300 film"), drama.meta)
            // Genre tiles are not asked of Silo
            val asked = up.calls("silo", "/api/v2/catalog/items/batch", "POST").joinToString { up.bodyOf(it) }
            assertFalse("genre:" in asked)
            assertTrue("movie-tmdb-1" in asked)
        }
    }

    @Test
    fun `a person's page`() {
        val up = upstreams().apply {
            on("GET", "th", "/api/app/v1/people/500") { request ->
                assertEquals("20", request.url.parameters["limit"])
                respondJson(
                    """{"id":"500","name":"Mads Mikkelsen","photo":"https://image.tmdb.org/t/p/w500/m.jpg","biography":"Dansk skuespiller.",
                    "known_for":"Skuespiller","birth_year":1965,"following":true,"rows":[
                    {"id":"person:500:actor","kind":"person","title":"Som skuespiller","total":3,"items":[${thCard("movie-tmdb-1")},${thCard("movie-tmdb-2")}]},
                    {"id":"person:500:director","kind":"person","title":"Som instruktør","total":0,"items":[]}]}""",
                )
            }
            json("GET", "th", "/api/app/v1/people/9", """{"error":"unknown_person"}""", status = 404)
        }
        apiTest(up) {
            val response = client.get("/v1/people/500") { signedIn() }
            assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
            val person: PersonPage = ApiJson.decodeFromString(response.bodyAsText())
            assertEquals("Mads Mikkelsen", person.name)
            assertEquals("https://image.tmdb.org/t/p/w342/m.jpg", person.photo)
            assertEquals("Skuespiller", person.knownFor)
            assertEquals(1965, person.birthYear)
            assertTrue(person.following)
            val row = person.rows.single()
            assertEquals("person:500:actor", row.id)
            assertEquals("Som skuespiller", row.title)
            assertEquals(Style.POSTER, row.style)
            assertTrue(row.browsable)
            assertEquals(listOf("movie-tmdb-1", "movie-tmdb-2"), row.items.map { it.id })
            assertTrue("watched" in row.items[1].badges)

            val unknown = client.get("/v1/people/9") { signedIn() }
            assertEquals(HttpStatusCode.NotFound, unknown.status)
            assertEquals("""{"error":"unknown_person"}""", unknown.bodyAsText())
            assertEquals(HttpStatusCode.NotFound, client.get("/v1/people/abc") { signedIn() }.status)
        }
    }

    @Test
    fun `fewer rows like this goes to Lantern Track with the row and forgets the catalog`() {
        val up = upstreams()
        apiTest(up) {
            catalog()
            val response = client.post("/v1/feedback") {
                signedIn()
                contentType(ContentType.Application.Json)
                setBody("""{"action":"fewer_row","rowId":"theme:3"}""")
            }
            assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
            val sent = up.bodyOf(up.calls("th", "/api/app/v1/feedback", "POST").single())
            assertEquals("""{"silo_username":"anna","action":"fewer_row","content_id":"","row_id":"theme:3","profile_id":"p1"}""", sent)
            catalog()
            assertEquals(2, up.calls("th", "/api/app/v1/catalog/movie").size)

            client.post("/v1/feedback") {
                signedIn()
                contentType(ContentType.Application.Json)
                setBody("""{"action":"undo_fewer_row","rowId":"theme:3"}""")
            }
            assertTrue("\"action\":\"undo_fewer_row\"" in up.bodyOf(up.calls("th", "/api/app/v1/feedback", "POST").last()))
            val missing = client.post("/v1/feedback") {
                signedIn()
                contentType(ContentType.Application.Json)
                setBody("""{"action":"fewer_row"}""")
            }
            assertEquals(HttpStatusCode.BadRequest, missing.status)
            assertEquals("""{"error":"missing_row_id"}""", missing.bodyAsText())
        }
    }

    @Test
    fun `cast ids are TMDB's - Lantern Track's by name, else Silo's TMDB id, never Silo's own`() {
        val up = Upstreams().apply {
            json(
                "GET", "th", "/api/app/v1/titles/movie-tmdb-7",
                """{"id":"movie-tmdb-7","media_type":"movie","title":"Jagten","cast":[{"tmdb_id":"1019","name":"Mads Mikkelsen"}],
                "directors":[{"tmdb_id":"1012","name":"Thomas Vinterberg"}]}""",
            )
            json(
                "GET", "silo", "/api/v2/catalog/items/movie-tmdb-7",
                """{"content_id":"movie-tmdb-7","type":"movie","title":"Jagten",
                "cast":[{"name":"Mads Mikkelsen","person_id":"silo-1"},{"name":"Thomas Bo Larsen","tmdb_id":"5555","person_id":"silo-2"},
                        {"name":"Susse Wold","person_id":"silo-3"}],
                "crew":[{"name":"Thomas Vinterberg","job":"Director","person_id":"silo-4"}]}""",
            )
        }
        apiTest(up) {
            val response = client.get("/v1/titles/movie-tmdb-7") { signedIn() }
            assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
            val title: TitleDetail = ApiJson.decodeFromString(response.bodyAsText())
            assertEquals(listOf("1019", "5555", null), title.cast.map { it.id })
            assertEquals(listOf("1012"), title.directors.map { it.id })
        }
    }

    @Test
    fun `following a person`() {
        val up = upstreams().apply {
            json("POST", "th", "/api/app/v1/people/500/follow", """{"ok":true,"following":true}""")
            json(
                "GET", "th", "/api/app/v1/people/500",
                """{"id":"500","name":"Mads","following":false,"rows":[]}""",
            )
            json("POST", "th", "/api/app/v1/people/9/follow", """{"error":"unknown_person"}""", status = 404)
        }
        apiTest(up) {
            client.get("/v1/people/500") { signedIn() }
            val response = client.post("/v1/people/500/follow") {
                signedIn()
                contentType(ContentType.Application.Json)
                setBody("""{"follow":true}""")
            }
            assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
            val state: FollowState = ApiJson.decodeFromString(response.bodyAsText())
            assertEquals(FollowState(ok = true, following = true), state)
            assertEquals(
                """{"silo_username":"anna","follow":true,"profile_id":"p1"}""",
                up.bodyOf(up.calls("th", "/api/app/v1/people/500/follow", "POST").single()),
            )
            // The person's page is asked for anew
            client.get("/v1/people/500") { signedIn() }
            assertEquals(2, up.calls("th", "/api/app/v1/people/500").size)
            val unknown = client.post("/v1/people/9/follow") {
                signedIn()
                contentType(ContentType.Application.Json)
                setBody("""{"follow":true}""")
            }
            assertEquals(HttpStatusCode.NotFound, unknown.status)
            assertEquals("""{"error":"unknown_person"}""", unknown.bodyAsText())
            val bad = client.post("/v1/people/500/follow") {
                signedIn()
                contentType(ContentType.Application.Json)
                setBody("""{"follow":"maybe"}""")
            }
            assertEquals(HttpStatusCode.BadRequest, bad.status)
        }
    }

    @Test
    fun `a person's row whole through rows`() {
        val up = upstreams().apply {
            json(
                "GET", "th", "/api/app/v1/rows/person:500:actor",
                """{"id":"person:500:actor","kind":"person","title":"Som skuespiller","style":"poster","total":3,"items":[
                ${thCard("movie-tmdb-1", "Zorro", year = 1999)},${thCard("movie-tmdb-2", "Alfa", year = 2010)},${thCard("movie-tmdb-3", "Bamse", year = 2005)}]}""",
            )
        }
        apiTest(up) {
            val response = client.get("/v1/rows/person:500:actor?sort=title") { signedIn() }
            assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
            val page: BrowsePage = ApiJson.decodeFromString(response.bodyAsText())
            assertEquals(listOf("Alfa", "Bamse", "Zorro"), page.items.map { it.title })
            assertEquals(3, page.total)
        }
    }

    @Test
    fun `the new page with dates, episodes, requests and a coming row`() {
        val up = upstreams().apply {
            json(
                "GET", "th", "/api/app/v1/page",
                """{"page":"new","hero":[],"rows":[
                {"id":"upcoming","kind":"upcoming","title":"Kommer snart","style":"coming","items":[
                  {"id":"series-tvdb-3","media_type":"tv","title":"Borgen","season":4,"episode":2,"date":"2026-12-27T20:00:00+00:00"}]},
                {"id":"requests","kind":"requests","title":"Dine ønsker","style":"poster","items":[
                  {"id":"request-movie-777","media_type":"movie","title":"Ønsket","request_state":"pending","request_state_label":"Venter",
                   "date":"2026-12-01T10:00:00Z","poster":"https://image.tmdb.org/t/p/w500/p.jpg"}]}
                ]}""",
            )
        }
        apiTest(up) {
            val response = client.get("/v1/pages/new") { signedIn() }
            assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
            val page: Page = ApiJson.decodeFromString(response.bodyAsText())
            assertEquals("new", page.id)
            assertEquals("new", up.calls("th", "/api/app/v1/page").single().url.parameters["page"])
            val coming = page.rows.single { it.id == "upcoming" }
            assertEquals(Style.COMING, coming.style)
            val episode = coming.items.single()
            assertEquals("2026-12-27T20:00:00+00:00", episode.date)
            assertEquals("S4:E2", episode.meta.first())
            val request = page.rows.single { it.id == "requests" }.items.single()
            assertEquals("Venter", request.callout)
            assertEquals("2026-12-01T10:00:00Z", request.date)
            // No continue row here: that is the start screen's
            assertFalse(page.rows.any { it.id == "continue" })
        }
    }
}
