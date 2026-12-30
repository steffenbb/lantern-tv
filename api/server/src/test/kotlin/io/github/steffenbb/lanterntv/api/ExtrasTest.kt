package io.github.steffenbb.lanterntv.api

import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.CastPanel
import io.github.steffenbb.lanterntv.api.model.Person
import io.github.steffenbb.lanterntv.api.model.RecapPoint
import io.github.steffenbb.lanterntv.api.model.ScreensaverPicks
import io.github.steffenbb.lanterntv.api.model.Wrapup
import io.github.steffenbb.lanterntv.api.service.ExtrasService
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

class ExtrasTest {
    private suspend inline fun <reified T> ApplicationTestBuilder.getOk(path: String): T {
        val response = client.get(path) { signedIn(family = "tv") }
        assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
        return ApiJson.decodeFromString(response.bodyAsText())
    }

    private val thTitle = thCard("series-tvdb-9", "Borgen").dropLast(1) + """,
        "cast":[{"tmdb_id":"20","name":"Sidse Babett Knudsen"}],"directors":[{"tmdb_id":"10","name":"Søren Kragh-Jacobsen"}]}"""

    private val siloSeries = """{"content_id":"series-tvdb-9","type":"series","title":"Borgen",
        "cast":[{"name":"Sidse Babett Knudsen","character":"Birgitte Nyborg","tmdb_id":"20","photo_url":"https://silo.example.com/img/p20"}]}"""

    private val siloEpisode = """{"content_id":"episode-tvdb-905","type":"episode","title":"Afsnit 5",
        "cast":[{"name":"Sidse Babett Knudsen","character":"Birgitte Nyborg","tmdb_id":"20"},
                {"name":"Lars Mikkelsen","character":"Gæst","tmdb_id":"30","photo_url":"https://silo.example.com/img/p30"}]}"""

    @Test
    fun `the cast panel with guest stars and where the user saw them`() {
        val up = Upstreams().apply {
            json("GET", "th", "/api/app/v1/titles/series-tvdb-9", thTitle)
            json("GET", "silo", "/api/v2/catalog/items/series-tvdb-9", siloSeries)
            json("GET", "silo", "/api/v2/catalog/series/series-tvdb-9/seasons", """{"items":[]}""")
            json("GET", "silo", "/api/v2/catalog/items/episode-tvdb-905", siloEpisode)
            json(
                "GET", "th", "/api/app/v1/known-from",
                """{"people":{"30":[{"content_id":"series-tvdb-7","media_type":"tv","tmdb_id":"7","title":"Forbrydelsen","year":2007}],
                "20":[{"content_id":"movie-tmdb-3","media_type":"movie","tmdb_id":"3","title":"Efter brylluppet","year":2006}]}}""",
            )
        }
        apiTest(up) {
            val panel: CastPanel = getOk("/v1/titles/series-tvdb-9/cast?episode=episode-tvdb-905")
            assertEquals(listOf("Lars Mikkelsen", "Sidse Babett Knudsen", "Søren Kragh-Jacobsen"), panel.people.map { it.person.name })
            assertTrue(panel.people[0].guest)
            assertFalse(panel.people[1].guest)
            assertEquals("Forbrydelsen", panel.people[0].knownFrom.single().title)
            assertEquals(CardKind.SERIES, panel.people[0].knownFrom.single().kind)
            assertEquals(CardKind.MOVIE, panel.people[1].knownFrom.single().kind)
            assertEquals("Instruktør", panel.people[2].person.character)
            val asked = up.calls("th", "/api/app/v1/known-from").single().url.parameters
            assertEquals("30,20,10", asked["people"])
            assertEquals("series-tvdb-9", asked["exclude"])
            // Cached: no second look-up
            getOk<CastPanel>("/v1/titles/series-tvdb-9/cast?episode=episode-tvdb-905")
            assertEquals(1, up.calls("th", "/api/app/v1/known-from").size)
        }
    }

    @Test
    fun `the cast panel without Lantern Track's known-from`() {
        val up = Upstreams().apply {
            json("GET", "th", "/api/app/v1/titles/series-tvdb-9", thTitle)
            json("GET", "silo", "/api/v2/catalog/items/series-tvdb-9", siloSeries)
            json("GET", "silo", "/api/v2/catalog/series/series-tvdb-9/seasons", """{"items":[]}""")
            json("GET", "th", "/api/app/v1/known-from", "{}", 500)
        }
        apiTest(up) {
            val panel: CastPanel = getOk("/v1/titles/series-tvdb-9/cast")
            assertEquals(2, panel.people.size)
            assertTrue(panel.people.all { it.knownFrom.isEmpty() })
        }
    }

    @Test
    fun `merge keeps each person once, guests first`() {
        val merged = ExtrasService.merge(
            listOf(Person("1", "A"), Person(null, "B")),
            listOf(Person("1", "A"), Person(null, "b "), Person("3", "C")),
        )
        assertEquals(listOf("A" to true, "B" to true, "C" to false), merged.map { it.first.name to it.second })
    }

    @Test
    fun `the recap point`() {
        val up = Upstreams().apply {
            json("GET", "th", "/api/app/v1/recap-point", """{"season":2,"episode":4,"at":"2026-11-01T20:00:00+00:00"}""")
        }
        apiTest(up) {
            val point: RecapPoint = getOk("/v1/titles/series-tvdb-9/recap/point")
            assertEquals(2, point.season)
            assertEquals(4, point.episode)
            assertEquals("2026-11-01T20:00:00+00:00", point.lastWatched)
            assertEquals("series-tvdb-9", up.calls("th", "/api/app/v1/recap-point").single().url.parameters["content_id"])
        }
        val missing = Upstreams().apply {
            json("GET", "th", "/api/app/v1/recap-point", """{"error":"unknown_title"}""", 404)
        }
        apiTest(missing) {
            assertEquals(HttpStatusCode.NotFound, client.get("/v1/titles/movie-tmdb-1/recap/point") { signedIn() }.status)
        }
    }

    @Test
    fun `the screensaver's picks`() {
        val up = Upstreams().apply {
            json("GET", "th", "/api/app/v1/screensaver", """{"items":[${thCard("movie-tmdb-1")},${thCard("movie-tmdb-2")}]}""")
        }
        apiTest(up) {
            val picks: ScreensaverPicks = getOk("/v1/screensaver?family=1")
            assertEquals(listOf("movie-tmdb-1", "movie-tmdb-2"), picks.items.map { it.id })
            assertTrue(picks.items.all { it.artwork.backdrop != null })
            assertEquals("1", up.calls("th", "/api/app/v1/screensaver").single().url.parameters["family"])
            getOk<ScreensaverPicks>("/v1/screensaver")
            assertNull(up.calls("th", "/api/app/v1/screensaver").last().url.parameters["family"])
        }
    }

    @Test
    fun `Wrapped and the month's recap`() {
        val up = Upstreams().apply {
            json(
                "GET", "th", "/api/app/v1/wrapup",
                """{"year":2026,"month":11,"slides":[
                {"kind":"total","title":"Din måned på Lantern","text":"3 film og 12 afsnit","value":"14","cards":[]},
                {"kind":"top_titles","title":"Det så du mest","cards":[${thCard("series-tvdb-9")}]},
                {"kind":"person","title":"Du så mest til","text":"Sidse Babett Knudsen","value":"3",
                 "cards":[{"id":"person-20","media_type":"person","tmdb_id":"20","title":"Sidse Babett Knudsen","count":3}]},
                {"kind":"friend","title":"Du og Mette","text":"I var enige 87 % af tiden","value":"87","cards":[]}]}""",
            )
        }
        apiTest(up) {
            val month: Wrapup = getOk("/v1/wrapup?year=2026&month=11")
            assertEquals(11, month.month)
            assertEquals(listOf("total", "top_titles", "person", "friend"), month.slides.map { it.kind })
            val person = month.slides[2].cards.single()
            assertEquals(CardKind.PERSON, person.kind)
            assertEquals("20", assertIs<Action.OpenPerson>(person.action).personId)
            assertEquals(listOf("3 titler"), person.meta)
            assertEquals("series-tvdb-9", month.slides[1].cards.single().id)
            assertEquals("11", up.calls("th", "/api/app/v1/wrapup").single().url.parameters["month"])
            assertEquals(HttpStatusCode.BadRequest, client.get("/v1/wrapup?year=2026&month=13") { signedIn() }.status)
            assertEquals(HttpStatusCode.BadRequest, client.get("/v1/wrapup?year=x") { signedIn() }.status)
        }
    }
}
