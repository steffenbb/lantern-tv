package io.github.steffenbb.lanterntv.api

import io.github.steffenbb.lanterntv.api.model.Page
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Card facts as data, row reason keys, short plots and backdrops sized by row style. */
class CardFactsTest {
    private val longPlot = "En lang handling. ".repeat(20).trim()

    private fun series(id: String, extra: String) =
        thCard(id, mediaType = "tv").removeSuffix("}") + ",$extra}"

    private val thPage = """{"page":"home","generated_at":"g","hero":[${thCard("movie-tmdb-1")}],
        "rows":[
          {"id":"theme:3","kind":"theme","title":"Hunde","style":"landscape","reason":{"kind":"theme","text":"Fordi du kan lide hunde","key":"dogs"},
           "items":[${series("series-tvdb-1", "\"seasons\":4,\"unplayed\":3,\"overview\":\"$longPlot\"")}]},
          {"id":"top10","kind":"top10","title":"Top 10","style":"top10","items":[${series("series-tvdb-2", "\"seasons\":2,\"unplayed\":5")}]}
        ]}"""

    private val continueSection = """{"sections":[{"id":"cw","section_type":"continue_watching","has_more":false,"items":[
          {"content_id":"episode-tvdb-77","type":"episode","title":"Pilot","series_title":"Borgen","season_number":2,"episode_number":5,
           "content_rating":"15","added_at":"2025-01-01T00:00:00Z","position_seconds":1800,"duration_seconds":2520}]}]}"""

    private fun upstreams() = Upstreams().apply {
        json("GET", "th", "/api/app/v1/page", thPage)
        json("GET", "silo", "/api/v2/home/sections", continueSection)
        // Silo's live count for series 2: everything watched now.
        json(
            "POST", "silo", "/api/v2/catalog/items/batch",
            """{"items":[{"content_id":"series-tvdb-2","content_rating":"A","user_state":{"played":false,"unplayed_count":0}}],"missing_ids":[]}""",
        )
    }

    private suspend fun io.ktor.server.testing.ApplicationTestBuilder.page(family: String? = null): Page =
        ApiJson.decodeFromString(client.get("/v1/pages/home") { signedIn(family = family) }.bodyAsText())

    @Test
    fun `cards carry age rating, seasons, new episodes and when they came`() {
        apiTest(upstreams()) {
            val page = page()
            val dogs = page.rows.first { it.id == "theme:3" }.items.single()
            assertEquals("15", dogs.ageRating)
            assertEquals(4, dogs.seasons)
            assertEquals(3, dogs.newEpisodes)
            assertEquals("2024-01-01T10:00:00+00:00", dogs.addedAt)
            // Silo's live count wins over Lantern Track's: nothing new any more.
            val top = page.rows.first { it.id == "top10" }.items.single()
            assertNull(top.newEpisodes)
            assertEquals("15", top.ageRating)
            // The older strings stay for older apps.
            assertTrue(dogs.meta.isNotEmpty())
        }
    }

    @Test
    fun `continue cards name the episode on its own`() {
        apiTest(upstreams()) {
            val card = page().rows.first { it.id == "continue" }.items.single()
            assertEquals("Borgen", card.title)
            assertEquals("Pilot", card.episodeTitle)
            assertEquals("15", card.ageRating)
            assertEquals("2025-01-01T00:00:00Z", card.addedAt)
        }
    }

    @Test
    fun `a row's reason key goes on`() {
        apiTest(upstreams()) {
            assertEquals("dogs", page().rows.first { it.id == "theme:3" }.reason?.key)
        }
    }

    @Test
    fun `row plots are short, the hero's whole`() {
        apiTest(upstreams()) {
            val page = page()
            val plot = page.rows.first { it.id == "theme:3" }.items.single().overview!!
            assertTrue(plot.length in 100..150, plot)
            assertEquals("Plot of movie-tmdb-1", page.hero!!.items.single().overview)
        }
    }

    @Test
    fun `landscape tiles get small backdrops on the TV, bigger on phones`() {
        apiTest(upstreams()) {
            val tv = page(family = "tv").rows.first { it.id == "theme:3" }.items.single()
            assertEquals("https://image.tmdb.org/t/p/w300/series-tvdb-1-b.jpg", tv.artwork.backdrop)
            // The TV's full-screen backdrop behind the detail area stays big.
            assertEquals("https://image.tmdb.org/t/p/w1280/series-tvdb-1-b.jpg", tv.artwork.ambient)
            val phone = page(family = "mobile").rows.first { it.id == "theme:3" }.items.single()
            assertEquals("https://image.tmdb.org/t/p/w780/series-tvdb-1-b.jpg", phone.artwork.backdrop)
            val poster = page(family = "tv").rows.first { it.id == "top10" }.items.single()
            assertEquals("https://image.tmdb.org/t/p/w780/series-tvdb-2-b.jpg", poster.artwork.backdrop)
        }
    }
}
