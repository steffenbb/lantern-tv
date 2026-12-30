package io.github.steffenbb.lanterntv.api

import io.github.steffenbb.lanterntv.api.model.Diary
import io.github.steffenbb.lanterntv.api.model.Recap
import io.github.steffenbb.lanterntv.api.model.SeasonEpisodes
import io.github.steffenbb.lanterntv.api.model.Stats
import io.github.steffenbb.lanterntv.api.model.TasteResult
import io.github.steffenbb.lanterntv.api.model.TasteTest
import io.github.steffenbb.lanterntv.api.model.Wrapped
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class Wave3Test {
    private suspend inline fun <reified T> ApplicationTestBuilder.getOk(path: String): T {
        val response = client.get(path) { signedIn() }
        assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
        return ApiJson.decodeFromString(response.bodyAsText())
    }

    @Test
    fun `stats, diary, wrapped, the taste test and a recap`() {
        val up = Upstreams().apply {
            json("GET", "th", "/api/app/v1/stats", """{"range":"month","movies":3,"episodes":12,"minutes":900,"top_genres":{"Drama":4},"average_score":7.5}""")
            json("GET", "th", "/api/app/v1/diary", """{"items":[{"card":${thCard("movie-tmdb-1")},"date":"2026-12-24T20:00:00+00:00","score":8.0,"rewatch":true}],"cursor":"1"}""")
            json("GET", "th", "/api/app/v1/wrapped", """{"year":2026,"slides":[{"kind":"total","title":"Dit år","value":"12"},{"kind":"top_movies","title":"Årets film","cards":[${thCard("movie-tmdb-1")}]}]}""")
            json("GET", "th", "/api/app/v1/taste", """{"items":[${thCard("movie-tmdb-2")}]}""")
            json("POST", "th", "/api/app/v1/taste", """{"ok":true,"taken":1}""")
            json("GET", "th", "/api/app/v1/recap", """{"text":"De fandt skatten."}""")
        }
        apiTest(up) {
            val stats: Stats = getOk("/v1/stats?range=month")
            assertEquals(3, stats.moviesWatched)
            assertEquals(900, stats.minutesWatched)
            assertEquals(HttpStatusCode.BadRequest, client.get("/v1/stats?range=week") { signedIn() }.status)

            val diary: Diary = getOk("/v1/diary")
            assertTrue(diary.items.single().rewatch)
            val next = assertNotNullCursor(diary.cursor)
            getOk<Diary>("/v1/diary?cursor=$next")
            assertEquals("1", up.calls("th", "/api/app/v1/diary").last().url.parameters["offset"])

            val wrapped: Wrapped = getOk("/v1/wrapped?year=2026")
            assertEquals("movie-tmdb-1", wrapped.slides[1].cards.single().id)

            assertEquals("movie-tmdb-2", getOk<TasteTest>("/v1/onboarding/taste").items.single().id)
            val answered = client.post("/v1/onboarding/taste") {
                signedIn()
                contentType(ContentType.Application.Json)
                setBody("""{"answers":[{"contentId":"movie-tmdb-2","verdict":"love"}]}""")
            }
            assertEquals(1, ApiJson.decodeFromString<TasteResult>(answered.bodyAsText()).taken)
            assertTrue("\"verdict\":\"love\"" in up.bodyOf(up.calls("th", "/api/app/v1/taste", "POST").single()))

            assertEquals("De fandt skatten.", getOk<Recap>("/v1/titles/series-tvdb-9/recap?season=2&upto=4").text)
            assertEquals(HttpStatusCode.BadRequest, client.get("/v1/titles/series-tvdb-9/recap?season=0&upto=4") { signedIn() }.status)
        }
    }

    private fun assertNotNullCursor(cursor: String?): String = kotlin.test.assertNotNull(cursor)

    @Test
    fun `unseen episodes after the next one up are spoilers`() {
        val up = Upstreams().apply {
            json(
                "GET", "silo", "/api/v2/catalog/series/series-tvdb-9/seasons/1/episodes",
                """{"items":[
                {"content_id":"e1","episode_number":1,"user_data":{"played":true}},
                {"content_id":"e2","episode_number":2,"user_data":{"played":false,"position_seconds":60,"duration_seconds":600}},
                {"content_id":"e3","episode_number":3},
                {"content_id":"e4","episode_number":4}]}""",
            )
        }
        apiTest(up) {
            val season: SeasonEpisodes = getOk("/v1/titles/series-tvdb-9/seasons/1")
            assertEquals(listOf(false, false, true, true), season.episodes.map { it.spoiler })
            assertEquals(1, season.watchedCount)
            assertFalse(season.episodes[1].spoiler)
        }
    }
}
