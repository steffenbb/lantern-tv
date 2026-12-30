package io.github.steffenbb.lanterntv.core.net

import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.BrowseQuery
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.FeedbackAction
import io.github.steffenbb.lanterntv.api.model.FeedbackRequest
import io.github.steffenbb.lanterntv.api.model.Filter
import io.github.steffenbb.lanterntv.api.model.Sort
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.api.model.Watched
import io.github.steffenbb.lanterntv.core.MockApi
import io.github.steffenbb.lanterntv.core.json
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LanternApiTest {
    private val browseJson = """{"rowId":"r1","title":"Krimi","items":[],"total":0}"""

    @Test
    fun browseSendsEveryFilterTheWayTheServerReadsIt() = runTest {
        val mock = MockApi { json(browseJson) }
        val query = BrowseQuery(
            sort = Sort.TITLE,
            filter = Filter(
                kinds = setOf(CardKind.SERIES, CardKind.MOVIE),
                genres = setOf("Krimi", "Drama"),
                yearFrom = 1990,
                yearTo = 1999,
                runtimeMinMinutes = 60,
                runtimeMaxMinutes = 120,
                languages = setOf("da", "en"),
                countries = setOf("DK"),
                maxAgeRating = "11",
                minRating = 7f,
                watched = Watched.UNWATCHED,
                onMyList = true,
                quality = setOf("dolby_vision", "4k"),
                friendsSeen = true,
            ),
            cursor = "abc==",
            limit = 30,
        )
        mock.api.browse("because:42", "home", query)

        val url = mock.requests.single().url
        assertEquals("/v1/rows/because:42", url.encodedPath.replace("%3A", ":"))
        val p = url.parameters
        assertEquals("home", p["page"])
        assertEquals("title", p["sort"])
        assertEquals("movie,series", p["kinds"])
        assertEquals("Drama,Krimi", p["genres"])
        assertEquals("1990", p["yearFrom"])
        assertEquals("1999", p["yearTo"])
        assertEquals("60", p["runtimeMin"])
        assertEquals("120", p["runtimeMax"])
        assertEquals("da,en", p["languages"])
        assertEquals("DK", p["countries"])
        assertEquals("11", p["maxAgeRating"])
        assertEquals("7", p["minRating"])
        assertEquals("unwatched", p["watched"])
        assertEquals("true", p["onMyList"])
        assertEquals("4k,dolby_vision", p["quality"])
        assertEquals("true", p["friendsSeen"])
        assertEquals("abc==", p["cursor"])
        assertEquals("30", p["limit"])
    }

    @Test
    fun browseLeavesDefaultsOut() = runTest {
        val mock = MockApi { json(browseJson) }
        mock.api.browse("r1", null, BrowseQuery(filter = Filter(minRating = 7.5f)))

        val p = mock.requests.single().url.parameters
        assertEquals(setOf("minRating", "limit"), p.names())
        assertEquals("7.5", p["minRating"])
        assertEquals("60", p["limit"])
    }

    @Test
    fun errorsBecomeApiFailures() = runTest {
        suspend fun failureFor(status: HttpStatusCode, body: String, vararg headers: Pair<String, String>): ApiFailure? {
            val mock = MockApi { json(body, status, *headers) }
            return mock.api.title("x").failureOrNull()
        }
        assertEquals(ApiFailure.Unauthorized, failureFor(HttpStatusCode.Unauthorized, """{"error":"unauthorized"}"""))
        assertEquals(ApiFailure.NotFound("unknown_title"), failureFor(HttpStatusCode.NotFound, """{"error":"unknown_title"}"""))
        assertEquals(
            ApiFailure.Busy(7),
            failureFor(HttpStatusCode.ServiceUnavailable, """{"error":"silo_busy"}""", HttpHeaders.RetryAfter to "7"),
        )
        assertEquals(ApiFailure.Busy(null), failureFor(HttpStatusCode.TooManyRequests, ""))
        assertEquals(ApiFailure.Server(502, "upstream_unavailable"), failureFor(HttpStatusCode.BadGateway, """{"error":"upstream_unavailable"}"""))
        assertEquals(ApiFailure.Server(400, "bad_sort"), failureFor(HttpStatusCode.BadRequest, """{"error":"bad_sort"}"""))
        assertEquals(ApiFailure.Server(500, null), failureFor(HttpStatusCode.InternalServerError, "<html>"))
    }

    @Test
    fun noAnswerIsANetworkFailure() = runTest {
        val mock = MockApi { throw IOException("offline") }
        assertIs<ApiFailure.Network>(mock.api.me().failureOrNull())
    }

    @Test
    fun pageRevalidatesWithEtag() = runTest {
        val mock = MockApi { request ->
            if (request.headers[HttpHeaders.IfNoneMatch] == "\"v1\"") {
                respond("", HttpStatusCode.NotModified)
            } else {
                json("""{"id":"home","rows":[]}""", HttpStatusCode.OK, HttpHeaders.ETag to "\"v1\"")
            }
        }
        val first = assertIs<PageFetch.Modified>(mock.api.page("home").getOrNull())
        assertEquals("\"v1\"", first.etag)
        assertEquals("home", first.page.id)
        assertEquals(PageFetch.NotModified, mock.api.page("home", first.etag).getOrNull())
        assertEquals("/v1/pages/home", mock.requests.last().url.encodedPath)
    }

    @Test
    fun unknownStylesKindsActionsAndSortsDoNotBreakAPage() = runTest {
        val page = """
            {"id":"home","futureField":1,"rows":[
              {"id":"a","kind":"x","style":"carousel3d","fallbackStyle":"landscape","title":"A","items":[
                {"id":"m1","kind":"movie","title":"M","action":{"type":"open_trailer","id":"m1"}},
                {"id":"b1","kind":"audiobook","title":"B"}
              ]},
              {"id":"b","kind":"y","style":"wall","fallbackStyle":"hologram","title":"B","items":[]}
            ]}
        """.trimIndent()
        val mock = MockApi { json(page) }
        val fetched = assertIs<PageFetch.Modified>(mock.api.page("home").getOrNull()).page
        assertEquals(Style.LANDSCAPE, fetched.rows[0].style)
        assertEquals(listOf("m1"), fetched.rows[0].items.map { it.id })
        assertEquals(Action.OpenDetail("m1"), fetched.rows[0].items[0].action)
        assertEquals(Style.POSTER, fetched.rows[1].style)
        assertEquals(Style.POSTER, fetched.rows[1].fallbackStyle)

        val browse = MockApi { json("""{"rowId":"r","title":"R","items":[],"total":0,"sorts":["title","by_mood"]}""") }
        assertEquals(listOf(Sort.TITLE), browse.api.browse("r").getOrNull()?.sorts)
    }

    @Test
    fun feedbackAndEventsPostJson() = runTest {
        val mock = MockApi { request ->
            if (request.url.encodedPath == "/v1/events") json("""{"ok":true}""", HttpStatusCode.Accepted) else json("""{"ok":true}""")
        }
        assertTrue(mock.api.feedback(FeedbackRequest(FeedbackAction.NOT_FOR_ME, "movie-1")).getOrNull()?.ok == true)
        val sent = mock.requests.single()
        assertEquals(HttpMethod.Post, sent.method)
        assertEquals("""{"action":"not_for_me","contentId":"movie-1"}""", String(sent.body.toByteArray()))

        assertTrue(mock.api.events(io.github.steffenbb.lanterntv.api.model.EventsRequest()).getOrNull()?.ok == true)
    }

    @Test
    fun searchMoodWhyAndSeasonUrls() = runTest {
        val mock = MockApi { request ->
            when {
                request.url.encodedPath.startsWith("/v1/titles/series-1/seasons") -> json("""{"seriesId":"series-1","number":2,"episodes":[]}""")
                request.url.encodedPath.endsWith("/why") -> json("""{"id":"series-1"}""")
                else -> json("""{"query":"q","items":[]}""")
            }
        }
        mock.api.search("æblegrød & co")
        mock.api.mood("noget varmt", "tv")
        mock.api.why("series-1", ai = true)
        mock.api.season("series-1", 2)
        val (search, mood, why, season) = mock.requests.map { it.url }
        assertEquals("æblegrød & co", search.parameters["q"])
        assertEquals("/v1/mood", mood.encodedPath)
        assertEquals("tv", mood.parameters["type"])
        assertEquals("1", why.parameters["ai"])
        assertEquals("/v1/titles/series-1/seasons/2", season.encodedPath)
        assertNull(search.parameters["type"])
    }

    @Test
    fun languageOfAcceptLanguage() {
        assertEquals("en", SiloClientInfoProvider.languageOf("en-GB,da;q=0.8"))
        assertEquals("da", SiloClientInfoProvider.languageOf("da-DK"))
        assertEquals("da", SiloClientInfoProvider.languageOf("de"))
        assertEquals("da", SiloClientInfoProvider.languageOf(null))
    }

    @Test
    fun catalogGenresAndPeople() = runTest {
        val mock = MockApi { request ->
            val path = request.url.encodedPath
            when {
                path.endsWith("/genres") -> json("""{"type":"movie","genres":[{"name":"Krimi","count":42,"backdrop":"https://img/b.jpg"}]}""")
                path.startsWith("/v1/people") -> json("""{"id":"287","name":"Brad Pitt","birthYear":1963,"following":true,
                    "rows":[{"id":"person:287:actor","kind":"person_actor","style":"poster","title":"Som skuespiller","items":[]}]}""")
                else -> json("""{"rowId":"catalog:movie","title":"Alle film","items":[],"total":1200,"sorts":["popular","title"],
                    "facets":{"countries":{"DK":12},"ageRatings":{"A":3,"15":9}}}""")
            }
        }
        val page = mock.api.catalog("movie", BrowseQuery(sort = Sort.POPULAR, filter = Filter(genres = setOf("Krimi"), countries = setOf("DK"), maxAgeRating = "11"), limit = 30)).getOrNull()!!
        assertEquals(1200, page.total)
        assertEquals(mapOf("DK" to 12), page.facets.countries)
        assertEquals(mapOf("A" to 3, "15" to 9), page.facets.ageRatings)
        val catalogUrl = mock.requests.last().url
        assertEquals("/v1/catalog/movie", catalogUrl.encodedPath)
        assertEquals("popular", catalogUrl.parameters["sort"])
        assertEquals("Krimi", catalogUrl.parameters["genres"])
        assertEquals("DK", catalogUrl.parameters["countries"])
        assertEquals("11", catalogUrl.parameters["maxAgeRating"])
        assertEquals("30", catalogUrl.parameters["limit"])
        assertNull(catalogUrl.parameters["page"])

        val genres = mock.api.genres("tv").getOrNull()!!
        assertEquals("/v1/catalog/tv/genres", mock.requests.last().url.encodedPath)
        assertEquals(42, genres.genres.single().count)

        val person = mock.api.person("287").getOrNull()!!
        assertEquals("/v1/people/287", mock.requests.last().url.encodedPath)
        assertEquals(1963, person.birthYear)
        assertTrue(person.following)
        assertEquals("Som skuespiller", person.rows.single().title)
    }

    @Test
    fun followPostsToThePerson() = runTest {
        val mock = MockApi { json("""{"ok":true,"following":true}""") }
        val state = mock.api.follow("287", true).getOrNull()!!
        assertTrue(state.following)
        val sent = mock.requests.single()
        assertEquals(HttpMethod.Post, sent.method)
        assertEquals("/v1/people/287/follow", sent.url.encodedPath)
        assertEquals("""{"follow":true}""", String(sent.body.toByteArray()))

        val missing = MockApi { json("""{"error":"unknown_person"}""", HttpStatusCode.NotFound) }
        assertEquals(io.github.steffenbb.lanterntv.core.net.ApiFailure.NotFound("unknown_person"), missing.api.follow("1", false).failureOrNull())
    }

    @Test
    fun theNewPageReadsDatesAndRequestStates() = runTest {
        val mock = MockApi {
            json(
                """{"id":"new","rows":[
                  {"id":"new.upcoming","kind":"upcoming","style":"coming","title":"Kommer snart",
                   "items":[{"id":"series-tvdb-1","kind":"episode","title":"Slow Horses","meta":["S4:E2","Apple TV+"],"date":"2027-01-03T20:00:00Z"}]},
                  {"id":"new.requests","kind":"requests","style":"landscape","title":"Dine ønsker",
                   "items":[{"id":"request-tv-1399","kind":"series","title":"Game of Thrones","callout":"Venter","date":"2026-12-20"}]}]}""",
            )
        }
        val fetch = mock.api.page("new").getOrNull() as PageFetch.Modified
        assertEquals("/v1/pages/new", mock.requests.single().url.encodedPath)
        assertNull(fetch.page.hero)
        val (upcoming, requests) = fetch.page.rows
        assertEquals(Style.COMING, upcoming.style)
        assertEquals("2027-01-03T20:00:00Z", upcoming.items.single().date)
        assertEquals("S4:E2", upcoming.items.single().meta.first())
        assertEquals("Venter", requests.items.single().callout)
    }

    @Test
    fun rowFeedbackCarriesTheRowId() = runTest {
        val mock = MockApi { json("""{"ok":true}""") }
        mock.api.feedback(FeedbackRequest(FeedbackAction.FEWER_ROW, rowId = "movie.theme:2"))
        assertEquals(
            """{"action":"fewer_row","contentId":"","rowId":"movie.theme:2"}""",
            String(mock.requests.single().body.toByteArray()),
        )
    }
}
