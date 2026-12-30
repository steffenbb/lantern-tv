package io.github.steffenbb.lanterntv.api

import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.SeasonEpisodes
import io.github.steffenbb.lanterntv.api.model.TitleDetail
import io.github.steffenbb.lanterntv.api.model.Why
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.ApplicationTestBuilder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TitleTest {
    private val thTitle = thCard("series-tvdb-9", "Borgen", runtime = 58).dropLast(1) + """,
        "cast":[{"tmdb_id":"20","name":"Sidse Babett Knudsen"}],"directors":[{"tmdb_id":"10","name":"Søren Kragh-Jacobsen"}],
        "collection":null,"countries":["DK"],"keywords":["politik"],"in_silo":true,"not_for_me":false,
        "friends_activity":[{"name":"Bo","rating":9.0,"status":"Completed"}],"mine":{"score":8.0,"status":"In progress"},
        "more_like_this":[${thCard("series-tvdb-10", "Forbrydelsen")}]}"""

    private val siloDetail = """{"content_id":"series-tvdb-9","type":"series","title":"Borgen","tagline":"Magt","overview":"Silo plot",
        "logo_url":"https://silo.example.com/img/logo9","backdrop_url":"https://silo.example.com/img/b1","backdrop_urls":["https://silo.example.com/img/b1","https://silo.example.com/img/b2"],
        "play_content_id":"episode-tvdb-905","position_seconds":300,"duration_seconds":3000,"rating_imdb":8.5,
        "videos":[{"site":"YouTube","site_key":"teaser1","kind":"Teaser","is_official":true},{"site":"YouTube","site_key":"trailer1","kind":"Trailer","is_official":true,"name":"Official Trailer"}],
        "cast":[{"name":"Sidse Babett Knudsen","character":"Birgitte Nyborg","tmdb_id":"20","photo_url":"https://silo.example.com/img/p20"}],
        "user_state":{"in_watchlist":true},"user_data":{"played":false}}"""

    private val seasons = """{"items":[{"season_number":1,"title":"Sæson 1","episode_count":10,"poster_url":"https://silo.example.com/img/s1","content_id":"season-9-1"},
        {"season_number":2,"title":"Sæson 2","episode_count":10}]}"""

    private fun upstreams() = Upstreams().apply {
        json("GET", "th", "/api/app/v1/titles/series-tvdb-9", thTitle)
        json("GET", "silo", "/api/v2/catalog/items/series-tvdb-9", siloDetail)
        json("GET", "silo", "/api/v2/catalog/series/series-tvdb-9/seasons", seasons)
    }

    private suspend fun ApplicationTestBuilder.title(id: String = "series-tvdb-9"): TitleDetail {
        val response = client.get("/v1/titles/$id") { signedIn(family = "tv") }
        assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
        return ApiJson.decodeFromString(response.bodyAsText())
    }

    @Test
    fun `a Danish title's own Danish logo goes before Silo's`() {
        val up = Upstreams().apply {
            json("GET", "th", "/api/app/v1/titles/series-tvdb-9", thTitle.dropLast(1) + ""","logo":"https://image.tmdb.org/t/p/w500/da.png"}""")
            json("GET", "silo", "/api/v2/catalog/items/series-tvdb-9", siloDetail)
            json("GET", "silo", "/api/v2/catalog/series/series-tvdb-9/seasons", seasons)
        }
        apiTest(up) {
            assertEquals("https://image.tmdb.org/t/p/w500/da.png", title().card.artwork.logo)
        }
    }

    @Test
    fun `both sides together`() = apiTest(upstreams()) {
        val t = title()
        assertEquals(listOf("lanterntrack", "silo"), t.sources)
        assertEquals("Borgen", t.card.title)
        assertEquals("Plot of series-tvdb-9", t.overview) // Lantern Track's Danish text first
        assertEquals("Magt", t.tagline)
        assertEquals("https://silo.example.com/img/logo9", t.card.artwork.logo)
        assertEquals(listOf("https://silo.example.com/img/b1", "https://silo.example.com/img/b2"), t.backdrops)
        assertEquals("trailer1", t.trailer?.key)
        assertEquals("episode-tvdb-905", t.playContentId)
        assertEquals(300L, t.resumeSeconds)
        assertEquals(0.1f, t.card.progress)
        assertEquals("episode-tvdb-905", assertIs<Action.Play>(t.card.action).id)
        assertEquals(listOf(1, 2), t.seasons.map { it.number })
        assertEquals("Birgitte Nyborg", t.cast.single().character)
        assertEquals("Søren Kragh-Jacobsen", t.directors.single().name)
        assertEquals(8.0f, t.mine?.score)
        assertEquals("Bo", t.friendsActivity.single().name)
        assertEquals("Forbrydelsen", t.moreLikeThis.single().title)
        assertTrue(t.inWatchlist)
        assertEquals(8.5f, t.card.rating?.imdb)
    }

    @Test
    fun `Silo failing still serves Lantern Track's title`() {
        val up = upstreams().apply {
            json("GET", "silo", "/api/v2/catalog/items/series-tvdb-9", "{}", 500)
            json("GET", "silo", "/api/v2/catalog/series/series-tvdb-9/seasons", "{}", 500)
        }
        apiTest(up) {
            val t = title()
            assertEquals(listOf("lanterntrack"), t.sources)
            assertEquals("Borgen", t.card.title)
            assertNull(t.card.artwork.logo)
            assertNull(t.trailer)
            assertTrue(t.seasons.isEmpty())
            assertEquals("https://image.tmdb.org/t/p/w1280/series-tvdb-9-b.jpg", t.card.artwork.backdrop)
            assertIs<Action.OpenDetail>(t.card.action)
        }
    }

    @Test
    fun `Lantern Track failing still serves Silo's title`() {
        val up = upstreams().apply { json("GET", "th", "/api/app/v1/titles/series-tvdb-9", "boom", 500) }
        apiTest(up) {
            val t = title()
            assertEquals(listOf("silo"), t.sources)
            assertEquals("Borgen", t.card.title)
            assertEquals("Silo plot", t.overview)
            assertEquals("https://silo.example.com/img/logo9", t.card.artwork.logo)
            assertEquals(2, t.seasons.size)
            assertNull(t.mine)
        }
    }

    @Test
    fun `neither side knowing it is 404, both down is 502`() {
        val missing = Upstreams().apply {
            json("GET", "th", "/api/app/v1/titles/movie-tmdb-404", """{"error":"unknown_title"}""", 404)
            json("GET", "silo", "/api/v2/catalog/items/movie-tmdb-404", """{"title":"Not Found"}""", 404)
        }
        apiTest(missing) {
            val response = client.get("/v1/titles/movie-tmdb-404") { signedIn() }
            assertEquals(HttpStatusCode.NotFound, response.status)
            assertEquals("""{"error":"not_found"}""", response.bodyAsText())
        }
        val down = Upstreams().apply {
            json("GET", "th", "/api/app/v1/titles/movie-tmdb-1", "boom", 500)
            json("GET", "silo", "/api/v2/catalog/items/movie-tmdb-1", "{}", 500)
        }
        apiTest(down) {
            assertEquals(HttpStatusCode.BadGateway, client.get("/v1/titles/movie-tmdb-1") { signedIn() }.status)
        }
    }

    @Test
    fun `a season's episodes with progress, the list kept and the progress fresh`() {
        val up = upstreams().apply {
            json(
                "GET", "silo", "/api/v2/catalog/series/series-tvdb-9/seasons/1/episodes",
                """{"items":[{"content_id":"ep-1","episode_number":1,"title":"Dag 1","runtime":58,"air_date":"2010-09-26","still_url":"https://silo.example.com/img/e1","user_data":{"played":true}},
                {"content_id":"ep-2","episode_number":2,"title":"Dag 2","user_data":{"position_seconds":600,"duration_seconds":3000}}]}""",
            )
            json(
                "POST", "silo", "/api/v2/catalog/items/batch",
                """{"items":[{"content_id":"ep-1","user_state":{"played":true}},{"content_id":"ep-2","position_seconds":1500,"duration_seconds":3000}]}""",
            )
        }
        apiTest(up) {
            suspend fun season(): SeasonEpisodes {
                val response = client.get("/v1/titles/series-tvdb-9/seasons/1") { signedIn() }
                assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
                return ApiJson.decodeFromString(response.bodyAsText())
            }
            val first = season()
            assertTrue(first.episodes[0].watched)
            assertEquals(1f, first.episodes[0].progress)
            assertEquals(0.2f, first.episodes[1].progress)
            assertEquals(600L, first.episodes[1].resumeSeconds)
            assertEquals("2010-09-26", first.episodes[0].airDate)
            val second = season()
            assertEquals(0.5f, second.episodes[1].progress) // from the batch, the list from the cache
            assertEquals(1, up.calls("silo", "/api/v2/catalog/series/series-tvdb-9/seasons/1/episodes").size)
            assertFalse(second.episodes[1].watched)
        }
    }

    @Test
    fun `why is passed through`() {
        val up = Upstreams().apply {
            json(
                "GET", "th", "/api/app/v1/titles/movie-tmdb-1/why",
                """{"id":"movie-tmdb-1","match":87.4,"points":["Nordisk krimi"],"like":{"id":"series-tvdb-9","media_type":"tv","tmdb_id":"9","title":"Borgen","year":2010,"poster":"https://image.tmdb.org/t/p/w500/b.jpg"},
                "also":null,"friends":{"avg":8.5,"names":["Bo"]},"rating":7.1,"votes":1200,"picked":false,"sentence":"Du vil kunne lide den."}""",
            )
        }
        apiTest(up) {
            val response = client.get("/v1/titles/movie-tmdb-1/why?ai=1") { signedIn() }
            val why = ApiJson.decodeFromString<Why>(response.bodyAsText())
            assertEquals(87, why.match)
            assertEquals("Borgen", why.like?.title)
            assertEquals("https://image.tmdb.org/t/p/w342/b.jpg", why.like?.poster)
            assertEquals(8.5f, why.friends?.average)
            assertEquals("Du vil kunne lide den.", why.sentence)
            assertEquals("1", up.calls("th", "/api/app/v1/titles/movie-tmdb-1/why").single().url.parameters["ai"])
        }
    }
}
