package io.github.steffenbb.lanterntv.api

import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Page
import io.github.steffenbb.lanterntv.api.model.Style
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PageTest {
    private val friends = """[{"name":"Bo","rating":8},{"name":"Ida","rating":9}]"""

    private val thPage = """{"page":"home","lang":"da","catalog_ready":true,"generated_at":"2026-12-25T08:00:00+00:00",
        "hero":[${thCard("movie-tmdb-1", because = "Fordi du kunne lide Borgen")}],
        "rows":[
          {"id":"because:2","kind":"because","title":"Fordi du så Borgen","reason":{"kind":"because","text":"Fordi du så Borgen"},
           "seed":${thCard("series-tvdb-9")},"style":"because","items":[${thCard("movie-tmdb-2", friends = friends)},${thCard("series-tvdb-3", runtime = 45)}],"lifetime_seconds":3600},
          {"id":"top10","kind":"top10","title":"Top 10","style":"top10","items":[${thCard("movie-tmdb-4")}]},
          {"id":"weird:1","kind":"weird","title":"Noget nyt","style":"hologram","items":[${thCard("movie-tmdb-5")}]},
          {"id":"empty","kind":"foryou","title":"Tom","style":"poster","items":[]}
        ]}"""

    private val continueSection = """{"sections":[{"id":"rec","section_type":"recently_added","items":[]},
        {"id":"cw","section_type":"continue_watching","title":"Continue Watching","has_more":false,"items":[
          {"content_id":"episode-tvdb-77","type":"episode","title":"Pilot","series_title":"Borgen","season_number":2,"episode_number":5,
           "position_seconds":1800,"duration_seconds":2520,"backdrop_url":"https://silo.example.com/img/signed-still","series_poster_url":"https://silo.example.com/img/signed-poster",
           "play_content_id":"episode-tvdb-77","backdrop_thumbhash":"TH77"}]}]}"""

    private fun upstreams() = Upstreams().apply {
        json("GET", "th", "/api/app/v1/page", thPage)
        json("GET", "silo", "/api/v2/home/sections", continueSection)
        json(
            "POST", "silo", "/api/v2/catalog/items/batch",
            """{"items":[
              {"content_id":"movie-tmdb-2","position_seconds":600,"duration_seconds":6000,"logo_url":"https://silo.example.com/img/logo2","poster_thumbhash":"PT2","backdrop_thumbhash":"BT2",
               "overlay_summary":{"resolution":"4K","hdr":"DV HDR10"},"user_state":{"played":false}},
              {"content_id":"movie-tmdb-4","user_state":{"played":true}}],"missing_ids":[]}""",
        )
    }

    private suspend fun io.ktor.server.testing.ApplicationTestBuilder.page(family: String? = null, lang: String? = null): Page {
        val response = client.get("/v1/pages/home") { signedIn(family = family, lang = lang) }
        assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
        return ApiJson.decodeFromString(response.bodyAsText())
    }

    @Test
    fun `rows keep their styles, unknown styles become posters, empty rows go`() {
        apiTest(upstreams()) {
            val page = page()
            assertEquals(listOf("continue", "because:2", "top10", "weird:1"), page.rows.map { it.id })
            assertEquals(listOf(Style.CONTINUE, Style.BECAUSE, Style.TOP10, Style.POSTER), page.rows.map { it.style })
            assertEquals(Style.POSTER, page.rows[3].fallbackStyle)
            val because = page.rows[1]
            assertEquals("Fordi du så Borgen", because.reason?.text)
            assertEquals("series-tvdb-9", because.seed?.id)
            assertTrue(page.rows.all { !it.deferred })
        }
    }

    @Test
    fun `cards carry meta, match, friends and the because callout`() {
        apiTest(upstreams()) {
            val page = page()
            val hero = assertNotNull(page.hero).items.single()
            assertEquals("Fordi du kunne lide Borgen", hero.callout)
            assertEquals("Plot of movie-tmdb-1", hero.overview)
            val movie = page.rows[1].items[0]
            assertEquals(CardKind.MOVIE, movie.kind)
            assertEquals(listOf("2020", "1 t 52 min", "Drama", "Krimi"), movie.meta)
            assertEquals(80, movie.match)
            assertEquals("Plot of ${movie.id}", movie.overview) // row cards carry a short plot too
            assertEquals(8.5f, movie.rating?.friends)
            assertEquals(listOf("Bo", "Ida"), movie.friends.map { it.name })
            assertIs<Action.OpenDetail>(movie.action)
            val series = page.rows[1].items[1]
            assertEquals(CardKind.SERIES, series.kind)
            assertEquals(listOf("2020", "Drama", "Krimi"), series.meta) // no runtime on series
        }
    }

    @Test
    fun `English runtimes`() {
        val up = upstreams()
        apiTest(up) {
            val movie = page(lang = "en").rows[1].items[0]
            assertEquals("1 h 52 min", movie.meta[1])
            assertEquals("en", up.calls("th", "/api/app/v1/page").single().url.parameters["lang"])
            assertEquals("Continue watching", page(lang = "en").rows[0].title)
        }
    }

    @Test
    fun `artwork is sized for the device`() {
        apiTest(upstreams()) {
            val tv = page(family = "tv")
            val card = tv.rows[2].items.single()
            assertEquals("https://image.tmdb.org/t/p/w342/movie-tmdb-4.jpg", card.artwork.poster)
            assertEquals("https://image.tmdb.org/t/p/w780/movie-tmdb-4-b.jpg", card.artwork.backdrop)
            assertEquals("https://image.tmdb.org/t/p/w1280/movie-tmdb-4-b.jpg", card.artwork.ambient)
            assertEquals("https://image.tmdb.org/t/p/w1280/movie-tmdb-1-b.jpg", tv.hero!!.items[0].artwork.backdrop)
        }
        apiTest(upstreams()) {
            val tablet = page(family = "tablet")
            assertEquals("https://image.tmdb.org/t/p/w500/movie-tmdb-4.jpg", tablet.rows[2].items[0].artwork.poster)
            assertNull(tablet.rows[2].items[0].artwork.ambient)
        }
        apiTest(upstreams()) {
            val phone = page(family = "mobile")
            assertEquals("https://image.tmdb.org/t/p/w342/movie-tmdb-4.jpg", phone.rows[2].items[0].artwork.poster)
            assertEquals("https://image.tmdb.org/t/p/w780/movie-tmdb-1-b.jpg", phone.hero!!.items[0].artwork.backdrop)
        }
    }

    @Test
    fun `continue watching comes first and plays where it stopped`() {
        val up = upstreams()
        apiTest(up) {
            val row = page().rows.first()
            assertEquals("continue", row.kind)
            assertEquals("Fortsæt med at se", row.title)
            val card = row.items.single()
            assertEquals(CardKind.EPISODE, card.kind)
            assertEquals("Borgen", card.title)
            assertEquals(listOf("S2:E5", "12 min tilbage"), card.meta)
            assertEquals(1800f / 2520f, card.progress)
            assertEquals("https://silo.example.com/img/signed-still", card.artwork.still)
            assertEquals("TH77", card.artwork.thumbHash)
            val play = assertIs<Action.Play>(card.action)
            assertEquals(1800L, play.resumeSeconds)
            assertEquals("p1", up.calls("silo", "/api/v2/home/sections").single().headers["X-Profile-Id"])
        }
    }

    @Test
    fun `the client family goes on to Silo`() {
        val up = upstreams()
        apiTest(up) {
            page(family = "tv")
            assertEquals("tv", up.calls("silo", "/api/v2/home/sections").single().headers["X-Silo-Client-Family"])
        }
    }

    @Test
    fun `Silo's live state is laid over the cards`() {
        val up = upstreams()
        apiTest(up) {
            val page = page()
            val started = page.rows[1].items[0]
            assertEquals(0.1f, started.progress)
            assertEquals("https://silo.example.com/img/logo2", started.artwork.logo)
            assertEquals("PT2", started.artwork.thumbHash)
            assertTrue(started.badges.containsAll(listOf("4k", "hdr", "dolby_vision")))
            val watched = page.rows[2].items[0]
            assertTrue("watched" in watched.badges)
            // One batch for hero and the first rows, ids once each.
            val batch = up.calls("silo", "/api/v2/catalog/items/batch", "POST").single()
            val ids = Regex("\"([a-z]+-[a-z]+-\\d+)\"").findAll(up.bodyOf(batch)).map { it.groupValues[1] }.toList()
            assertEquals(ids.toSet().size, ids.size)
            assertTrue("movie-tmdb-1" in ids && "movie-tmdb-5" in ids)
        }
    }

    @Test
    fun `the overlay is cached for a while`() {
        val up = upstreams()
        apiTest(up) {
            page()
            page()
            assertEquals(1, up.calls("silo", "/api/v2/catalog/items/batch", "POST").size)
            assertEquals(1, up.calls("th", "/api/app/v1/page").size)
        }
    }

    @Test
    fun `a failing Silo leaves the page as Lantern Track made it`() {
        val up = upstreams().apply {
            json("POST", "silo", "/api/v2/catalog/items/batch", """{"title":"boom"}""", 500)
            json("GET", "silo", "/api/v2/home/sections", """{"title":"boom"}""", 503)
        }
        apiTest(up) {
            val page = page()
            assertEquals(listOf("because:2", "top10", "weird:1"), page.rows.map { it.id })
            assertNull(page.rows[0].items[0].progress)
            assertNull(page.rows[0].items[0].artwork.logo)
        }
    }

    @Test
    fun `Silo throttling skips the overlay instead of failing`() {
        val up = upstreams().apply {
            on("POST", "silo", "/api/v2/catalog/items/batch") {
                respond(
                    """{"title":"slow down"}""", HttpStatusCode.TooManyRequests,
                    io.ktor.http.headersOf(HttpHeaders.RetryAfter, "30"),
                )
            }
        }
        apiTest(up) {
            val page = page()
            assertNull(page.rows[1].items[0].artwork.logo)
            assertEquals(1, up.calls("silo", "/api/v2/catalog/items/batch", "POST").size)
        }
    }

    @Test
    fun `Lantern Track down and nothing to continue is 502`() {
        val up = Upstreams().apply { json("GET", "th", "/api/app/v1/page", "oops", 500) }
        apiTest(up) {
            val response = client.get("/v1/pages/home") { signedIn() }
            assertEquals(HttpStatusCode.BadGateway, response.status)
            assertEquals("""{"error":"upstream_unavailable"}""", response.bodyAsText())
        }
    }

    @Test
    fun `an unknown page is 404`() {
        apiTest(upstreams()) {
            assertEquals(HttpStatusCode.NotFound, client.get("/v1/pages/kids") { signedIn() }.status)
        }
    }

    @Test
    fun `the same page again with its ETag is 304`() {
        apiTest(upstreams()) {
            val first = client.get("/v1/pages/home") { signedIn() }
            val etag = assertNotNull(first.headers[HttpHeaders.ETag])
            assertEquals("private, max-age=30", first.headers[HttpHeaders.CacheControl])
            val again = client.get("/v1/pages/home") {
                signedIn()
                header(HttpHeaders.IfNoneMatch, etag)
            }
            assertEquals(HttpStatusCode.NotModified, again.status)
            assertEquals("", again.bodyAsText())
            val stale = client.get("/v1/pages/home") {
                signedIn()
                header(HttpHeaders.IfNoneMatch, "\"something-else\"")
            }
            assertEquals(HttpStatusCode.OK, stale.status)
            assertEquals(etag, stale.headers[HttpHeaders.ETag])
        }
    }
}
