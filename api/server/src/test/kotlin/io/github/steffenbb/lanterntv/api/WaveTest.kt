package io.github.steffenbb.lanterntv.api

import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.BrandPage
import io.github.steffenbb.lanterntv.api.model.BrowsePage
import io.github.steffenbb.lanterntv.api.model.Calendar
import io.github.steffenbb.lanterntv.api.model.CalendarEntry
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.FollowState
import io.github.steffenbb.lanterntv.api.model.Page
import io.github.steffenbb.lanterntv.api.model.PageVersion
import io.github.steffenbb.lanterntv.api.model.SearchResults
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.api.model.SurprisePick
import io.github.steffenbb.lanterntv.api.model.TrackStatus
import io.github.steffenbb.lanterntv.api.model.TrackingState
import io.github.steffenbb.lanterntv.api.model.UserLists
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
import kotlinx.coroutines.delay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WaveTest {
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

    @Test
    fun `search answers sections, a person on top and the titles as before`() {
        val up = Upstreams().apply {
            json(
                "GET", "th", "/api/app/v1/search",
                """{"query":"mads","results":[${thCard("movie-tmdb-1", "Jagten")}],
                "top":{"kind":"person","person":{"tmdb_id":"1019","name":"Mads Mikkelsen","count":9,"photo":"https://image.tmdb.org/t/p/w185/m.jpg"}},
                "people":[{"tmdb_id":"1019","name":"Mads Mikkelsen","count":9,"photo":"https://image.tmdb.org/t/p/w185/m.jpg"}],
                "person_titles":{"tmdb_id":"1019","name":"Mads Mikkelsen","title":"Film med Mads Mikkelsen","items":[${thCard("movie-tmdb-2")}]},
                "collections":[{"id":"9","name":"Pusher","count":3}],
                "genres":[{"name":"Drama","type":"movie","count":120}]}""",
            )
        }
        apiTest(up) {
            val found: SearchResults = getOk("/v1/search?q=mads")
            assertEquals(listOf("movie-tmdb-1"), found.items.map { it.id })
            assertEquals(CardKind.PERSON, found.top?.kind)
            assertEquals("1019", assertIs<Action.OpenPerson>(found.top?.action).personId)
            assertEquals("https://image.tmdb.org/t/p/w342/m.jpg", found.top?.artwork?.poster)
            assertEquals(
                listOf("people", "person_titles", "titles", "collections", "genres"),
                found.sections.map { it.kind },
            )
            assertEquals(Style.PEOPLE, found.sections[0].style)
            assertEquals("Film med Mads Mikkelsen", found.sections[1].title)
            assertEquals("9", assertIs<Action.OpenCollection>(found.sections[3].items.single().action).collectionId)
            assertEquals("Drama", assertIs<Action.OpenCatalog>(found.sections[4].items.single().action).genre)
            // Asked again: from the cache (per profile and language)
            getOk<SearchResults>("/v1/search?q=mads")
            assertEquals(1, up.calls("th", "/api/app/v1/search").size)
            client.get("/v1/search?q=mads") { signedIn(lang = "en") }
            client.get("/v1/search?q=mads") { signedIn(profile = "p2") }
            assertEquals(3, up.calls("th", "/api/app/v1/search").size)
        }
    }

    @Test
    fun `a film series page`() {
        val up = Upstreams().apply {
            json(
                "GET", "th", "/api/app/v1/collections/77",
                """{"id":"77","name":"Dune","backdrop":"https://image.tmdb.org/t/p/w1280/b.jpg","seen":1,"total":2,"next_id":"movie-tmdb-2",
                "parts":[{"card":${thCard("movie-tmdb-1", seen = true)},"number":1,"seen":true},{"card":${thCard("movie-tmdb-2")},"number":2}]}""",
            )
        }
        apiTest(up) {
            val page: Page = getOk("/v1/collections/77?current=movie-tmdb-1")
            assertEquals("collection:77", page.id)
            assertEquals("Dune", page.hero?.items?.single()?.title)
            val row = page.rows.single()
            assertEquals(Style.COLLECTION, row.style)
            assertEquals(1, row.focusIndex)
            assertEquals("movie-tmdb-1", up.calls("th", "/api/app/v1/collections/77").single().url.parameters["current"])
            assertEquals(HttpStatusCode.NotFound, client.get("/v1/collections/abc") { signedIn() }.status)
        }
    }

    @Test
    fun `a brand page, and brand tiles on a page`() {
        val up = Upstreams().apply {
            json(
                "GET", "th", "/api/app/v1/brands/network-213",
                """{"brand":{"id":"network-213","kind":"network","name":"Netflix","logo":"https://image.tmdb.org/t/p/w300/n.png","count":2},
                "rows":[{"id":"brand:network-213:popular","kind":"brand_popular","title":"Populært","style":"poster","items":[${thCard("series-tvdb-1")}]}]}""",
            )
            json(
                "GET", "th", "/api/app/v1/page",
                """{"page":"tv","hero":[],"rows":[{"id":"brands","kind":"brands","title":"Netværk og studier","style":"logo",
                "items":[{"id":"network-213","media_type":"brand","title":"Netflix","logo":"https://image.tmdb.org/t/p/w300/n.png","count":124,"type":"tv"}]}]}""",
            )
        }
        apiTest(up) {
            val page: BrandPage = getOk("/v1/brands/network-213")
            assertEquals("Netflix", page.brand.name)
            assertEquals("network", page.brand.kind)
            assertEquals("brand:network-213:popular", page.rows.single().id)
            assertEquals(HttpStatusCode.NotFound, client.get("/v1/brands/studio-1") { signedIn() }.status)

            val batches = up.calls("silo", "/api/v2/catalog/items/batch", "POST").size
            val tv: Page = getOk("/v1/pages/tv")
            val row = tv.rows.single()
            assertEquals(Style.LOGO, row.style)
            assertEquals(Style.MOOD, row.fallbackStyle)
            val card = row.items.single()
            assertEquals(CardKind.BRAND, card.kind)
            assertEquals("https://image.tmdb.org/t/p/w300/n.png", card.logo)
            assertEquals("network-213", assertIs<Action.OpenBrand>(card.action).brandId)
            assertEquals(listOf("124 titler"), card.meta)
            // Brand tiles are not Silo titles: no overlay asked for them
            assertEquals(batches, up.calls("silo", "/api/v2/catalog/items/batch", "POST").size)
        }
    }

    @Test
    fun `tracking goes to Lantern Track and freshens the pages`() {
        val up = Upstreams().apply {
            json("GET", "th", "/api/app/v1/page", """{"page":"home","hero":[],"rows":[{"id":"top10","kind":"top10","title":"Top","style":"top10","items":[${thCard("movie-tmdb-1")}]}]}""")
            json("POST", "th", "/api/app/v1/tracking", """{"tracked":true,"status":"paused","score":8.5,"notes":"Hm","lists":["3"]}""")
            json("POST", "th", "/api/app/v1/watched", """{"tracked":true,"status":"watching","progress":5}""")
        }
        apiTest(up) {
            client.get("/v1/pages/home") { signedIn() }
            val response = postJson("/v1/titles/series-tvdb-9/tracking", """{"status":"paused","score":8.5,"notes":"Hm","clear":["endDate"]}""")
            assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
            val state: TrackingState = ApiJson.decodeFromString(response.bodyAsText())
            assertEquals(TrackStatus.PAUSED, state.status)
            assertEquals(listOf("3"), state.lists)
            val sent = up.bodyOf(up.calls("th", "/api/app/v1/tracking", "POST").single())
            assertEquals(
                """{"silo_username":"anna","content_id":"series-tvdb-9","status":"paused","score":8.5,"notes":"Hm","clear":["end_date"],"profile_id":"p1"}""",
                sent,
            )
            client.get("/v1/pages/home") { signedIn() }
            assertEquals(2, up.calls("th", "/api/app/v1/page").size)

            val watched = postJson("/v1/titles/series-tvdb-9/watched", """{"season":2,"episode":5}""")
            assertEquals(HttpStatusCode.OK, watched.status)
            assertTrue("\"season\":2,\"episode\":5" in up.bodyOf(up.calls("th", "/api/app/v1/watched", "POST").single()))
            assertEquals(HttpStatusCode.BadRequest, postJson("/v1/titles/x/watched", """{"episode":5}""").status)
            assertEquals(HttpStatusCode.BadRequest, postJson("/v1/titles/x/tracking", """{"score":11}""").status)

            client.delete("/v1/titles/series-tvdb-9/tracking") { signedIn() }
            assertTrue("\"delete\":true" in up.bodyOf(up.calls("th", "/api/app/v1/tracking", "POST").last()))
        }
    }

    @Test
    fun `a Lantern Track 400 stays a 400`() {
        val up = Upstreams().apply {
            json("POST", "th", "/api/app/v1/tracking", """{"error":"bad_value"}""", 400)
        }
        apiTest(up) {
            val response = postJson("/v1/titles/movie-tmdb-1/tracking", """{"startDate":"i går"}""")
            assertEquals(HttpStatusCode.BadRequest, response.status)
            assertEquals("""{"error":"bad_value"}""", response.bodyAsText())
        }
    }

    @Test
    fun `out of continue watching in Silo and Lantern Track`() {
        val up = Upstreams().apply {
            json(
                "GET", "silo", "/api/v2/home/sections",
                """{"sections":[{"id":"cw","section_type":"continue_watching","items":[
                {"content_id":"episode-1","type":"episode","series_id":"series-tvdb-9","progress_updated_at":"2026-12-24T20:00:00Z","position_seconds":100,"duration_seconds":2000}]}]}""",
            )
            json("PUT", "silo", "/api/v2/home/dismissals/continue_watching/episode-1", "{}", 204)
            json("POST", "th", "/api/app/v1/continue/remove", """{"ok":true}""")
        }
        apiTest(up) {
            val response = postJson("/v1/continue/episode-1/remove", """{"mode":"not_now"}""")
            assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
            val put = up.calls("silo", "/api/v2/home/dismissals/continue_watching/episode-1", "PUT").single()
            assertEquals("""{"progress_updated_at":"2026-12-24T20:00:00Z"}""", up.bodyOf(put))
            assertTrue("\"content_id\":\"series-tvdb-9\"" in up.bodyOf(up.calls("th", "/api/app/v1/continue/remove", "POST").single()))
        }
    }

    @Test
    fun `lists, a list's titles and adding to one`() {
        val up = Upstreams().apply {
            json(
                "GET", "th", "/api/app/v1/lists",
                """{"items":[{"id":"3","name":"Jul","count":1,"posters":["https://image.tmdb.org/t/p/w500/p.jpg"],"contains":true},
                {"id":"smart-planning","name":"Min liste","smart":true,"editable":false,"count":0}]}""",
            )
            json(
                "GET", "th", "/api/app/v1/lists/3",
                """{"id":"list:3","title":"Jul","items":[${thCard("movie-tmdb-1")},{"id":"request-movie-5","media_type":"movie","title":"Gone"}],"total":2,"cursor":null}""",
            )
            json("POST", "th", "/api/app/v1/lists/3/items", """{"ok":true}""")
            json("POST", "th", "/api/app/v1/lists", """{"id":"4","name":"Ny"}""")
        }
        apiTest(up) {
            val lists: UserLists = getOk("/v1/lists?contains=movie-tmdb-1")
            assertEquals(listOf("3", "smart-planning"), lists.items.map { it.id })
            assertEquals(true, lists.items[0].contains)
            assertEquals("https://image.tmdb.org/t/p/w342/p.jpg", lists.items[0].posters.single())
            assertTrue(lists.items[1].smart)
            assertEquals("movie-tmdb-1", up.calls("th", "/api/app/v1/lists").single().url.parameters["contains"])

            val page: BrowsePage = getOk("/v1/lists/3")
            assertEquals("list:3", page.rowId)
            assertEquals(listOf("movie-tmdb-1", "request-movie-5"), page.items.map { it.id })
            val viaRow: BrowsePage = getOk("/v1/rows/list:3")
            assertEquals(2, viaRow.total)

            assertEquals(HttpStatusCode.OK, postJson("/v1/lists/3/items", """{"contentId":"movie-tmdb-1","add":true}""").status)
            assertEquals(HttpStatusCode.OK, postJson("/v1/lists", """{"name":"Ny"}""").status)
            assertEquals(HttpStatusCode.NotFound, client.get("/v1/lists/../x") { signedIn() }.status)
        }
    }

    @Test
    fun `calendar, follow a title, friends, recommend and surprise`() {
        val up = Upstreams().apply {
            json(
                "GET", "th", "/api/app/v1/calendar",
                """{"days":[{"date":"2027-01-03","items":[${thCard("series-tvdb-9").dropLast(1)},"date":"2027-01-03T20:00:00+00:00","season":2,"episode":5}],""" +
                    """"entries":[{"kind":"episode","card":${thCard("series-tvdb-9")},"date":"2027-01-03T20:00:00+00:00","time_known":true,""" +
                    """"season":2,"episode":5,"episode_title":"Fem","episode_type":"finale","premiere":false,"still":"https://image.tmdb.org/t/p/w300/s.jpg",""" +
                    """"runtime":44,"aired":true,"play_id":"episode-55"},""" +
                    """{"kind":"movie","card":${thCard("movie-tmdb-4")},"date":"2027-01-03","episode_title":"","play_id":null}]}]}""",
            )
            json("POST", "th", "/api/app/v1/follow-title", """{"ok":true,"following":true}""")
            json("GET", "th", "/api/app/v1/friends", """{"items":[{"username":"bo","name":"Bo"}]}""")
            json("POST", "th", "/api/app/v1/recommend", """{"ok":true}""")
            json("GET", "th", "/api/app/v1/surprise", """{"card":${thCard("movie-tmdb-4")},"reason":"Fordi du kunne lide Dune"}""")
        }
        apiTest(up) {
            val calendar: Calendar = getOk("/v1/calendar?days=10")
            val card = calendar.days.single().items.single()
            assertEquals("S2:E5", card.meta.first())
            assertEquals("2027-01-03T20:00:00+00:00", card.date)
            assertEquals("10", up.calls("th", "/api/app/v1/calendar").single().url.parameters["days"])
            // An older Lantern Track is not asked for days back unless the app wants them
            assertEquals(null, up.calls("th", "/api/app/v1/calendar").single().url.parameters["days_back"])
            val (episode, film) = calendar.days.single().entries
            assertEquals("series-tvdb-9", episode.card.id)
            assertEquals("2027-01-03T20:00:00+00:00", episode.card.date)
            assertEquals(CalendarEntry.EPISODE, episode.kind)
            assertTrue(episode.timeKnown)
            assertEquals(2 to 5, episode.season to episode.episode)
            assertEquals("Fem", episode.episodeTitle)
            assertEquals("finale", episode.episodeType)
            assertEquals("https://image.tmdb.org/t/p/w300/s.jpg", episode.still)
            assertEquals(44, episode.runtime)
            assertTrue(episode.aired)
            assertEquals("episode-55", episode.playId)
            assertEquals(CalendarEntry.MOVIE, film.kind)
            assertEquals(null, film.episodeTitle)
            assertEquals(null, film.playId)
            getOk<Calendar>("/v1/calendar?days=30&daysBack=2")
            assertEquals("2", up.calls("th", "/api/app/v1/calendar").last().url.parameters["days_back"])

            val follow = postJson("/v1/titles/series-tvdb-9/follow", """{"follow":true}""")
            assertTrue(ApiJson.decodeFromString<FollowState>(follow.bodyAsText()).following)

            assertEquals("bo", getOk<io.github.steffenbb.lanterntv.api.model.Friends>("/v1/friends").items.single().username)
            assertEquals(HttpStatusCode.OK, postJson("/v1/titles/movie-tmdb-1/recommend", """{"friend":"bo","message":"Se den"}""").status)
            assertEquals(HttpStatusCode.BadRequest, postJson("/v1/titles/movie-tmdb-1/recommend", """{"friend":" "}""").status)

            val pick: SurprisePick = getOk("/v1/surprise?type=movie&maxMinutes=100")
            assertEquals("movie-tmdb-4", pick.card.id)
            assertEquals("Fordi du kunne lide Dune", pick.reason)
            assertEquals("100", up.calls("th", "/api/app/v1/surprise").single().url.parameters["max_minutes"])
        }
    }

    @Test
    fun `page versions move on with playback, and pages are asked anew`() {
        val up = Upstreams().apply {
            json("GET", "th", "/api/app/v1/page", """{"page":"home","hero":[],"rows":[{"id":"top10","kind":"top10","title":"Top","style":"top10","items":[${thCard("movie-tmdb-1")}]}]}""")
            json("GET", "th", "/api/app/v1/page/version", """{"page":"home","version":"abc","generated_at":"2026-12-26T09:00:00+00:00"}""")
            json("POST", "th", "/api/app/v1/events", """{"ok":true}""")
        }
        apiTest(up) {
            val first = client.get("/v1/pages/home") { signedIn() }
            val header = assertNotNull(first.headers["X-Page-Version"])
            val version: PageVersion = getOk("/v1/pages/home/version")
            assertEquals(header, version.version)
            assertEquals("2026-12-26T09:00:00+00:00", version.generatedAt)

            val events = postJson("/v1/events", """{"playback":[{"id":"movie-tmdb-1","state":"finished"}]}""")
            assertEquals(HttpStatusCode.Accepted, events.status)
            val later: PageVersion = getOk("/v1/pages/home/version")
            assertNotEquals(version.version, later.version)
            client.get("/v1/pages/home") { signedIn() }
            assertEquals(2, up.calls("th", "/api/app/v1/page").size)
            // Lantern Track hears of it too (in the background)
            repeat(50) { if (up.calls("th", "/api/app/v1/events", "POST").isEmpty()) delay(20) }
            assertTrue("\"state\":\"finished\"" in up.bodyOf(up.calls("th", "/api/app/v1/events", "POST").single()))
            // An unknown state is ignored
            postJson("/v1/events", """{"playback":[{"id":"movie-tmdb-1","state":"paused"}]}""")
            assertEquals(later.version, getOk<PageVersion>("/v1/pages/home/version").version)
        }
    }

    @Test
    fun `a page version returns 502 when Lantern Track cannot answer so clients do not reload unnecessarily`() {
        apiTest(Upstreams()) {
            assertEquals(HttpStatusCode.BadGateway, client.get("/v1/pages/home/version") { signedIn() }.status)
            assertEquals(HttpStatusCode.NotFound, client.get("/v1/pages/nope/version") { signedIn() }.status)
        }
    }

    @Test
    fun `a title the app finished leaves the rows at once, rewatch rows keep it`() {
        val up = Upstreams().apply {
            json(
                "GET", "th", "/api/app/v1/page",
                """{"page":"home","hero":[${thCard("movie-tmdb-1")}],"rows":[
                {"id":"top10","kind":"top10","title":"Top","style":"top10","items":[${thCard("movie-tmdb-1")},${thCard("movie-tmdb-2")}]},
                {"id":"rewatch","kind":"rewatch","title":"Se dem igen","style":"poster","items":[${thCard("movie-tmdb-1")}]}]}""",
            )
            json("GET", "th", "/api/app/v1/rows/top10", """{"id":"top10","kind":"top10","title":"Top","items":[${thCard("movie-tmdb-1")},${thCard("movie-tmdb-2")}]}""")
            json("POST", "th", "/api/app/v1/events", """{"ok":true}""")
        }
        apiTest(up) {
            postJson("/v1/events", """{"playback":[{"id":"movie-tmdb-1","state":"finished","positionSeconds":6000,"durationSeconds":6000}]}""")
            val page: Page = getOk("/v1/pages/home")
            assertTrue(page.hero == null || page.hero!!.items.none { it.id == "movie-tmdb-1" })
            assertEquals(listOf("movie-tmdb-2"), page.rows.single { it.id == "top10" }.items.map { it.id })
            assertEquals(listOf("movie-tmdb-1"), page.rows.single { it.id == "rewatch" }.items.map { it.id })
            val row: BrowsePage = getOk("/v1/rows/top10")
            assertEquals(listOf("movie-tmdb-2"), row.items.map { it.id })
            // Another profile is not affected
            val other = client.get("/v1/pages/home") { signedIn(profile = "p2") }
            assertTrue("movie-tmdb-1" in other.bodyAsText())
        }
    }
}
