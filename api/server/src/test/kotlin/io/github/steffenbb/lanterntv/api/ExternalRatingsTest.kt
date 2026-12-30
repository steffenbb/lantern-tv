package io.github.steffenbb.lanterntv.api

import io.github.steffenbb.lanterntv.api.mapping.Audience
import io.github.steffenbb.lanterntv.api.mapping.Cards
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Filter
import io.github.steffenbb.lanterntv.api.model.Ratings
import io.github.steffenbb.lanterntv.api.model.Sort
import io.github.steffenbb.lanterntv.api.model.TitleDetail
import io.github.steffenbb.lanterntv.api.service.BrowseService
import io.github.steffenbb.lanterntv.api.service.CatalogService
import io.github.steffenbb.lanterntv.api.lanterntrack.ThCard
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Silo's IMDb, TMDB and Rotten Tomatoes ratings, through Lantern Track and straight from Silo. */
class ExternalRatingsTest {
    private val ratings = """"ratings":{"imdb":7.84,"rt_critics":92,"rt_audience":55,"tmdb":7.6,"trakt":null}"""

    private fun withRatings(card: String) = card.dropLast(1) + ",$ratings}"

    private val thTitle = withRatings(thCard("movie-tmdb-7", "Dune")).dropLast(1) + """,
        "ratings_detail":{
          "imdb":{"value":7.8,"votes":null},
          "trakt":{"value":81,"votes":40},
          "rt_audience":{"value":55,"votes":null,"state":"spilled"},
          "rt_critics":{"value":92,"votes":null,"state":"fresh"},
          "somethingnew":{"value":4}
        }}"""

    private val siloDetail = """{"content_id":"movie-tmdb-7","type":"movie","title":"Dune","rating_imdb":8.0,
        "rating_rt_critic":94,"rating_rt_audience":null}"""

    @Test
    fun `cards carry the compact numbers`() {
        val th = ApiJson.decodeFromString<ThCard>(withRatings(thCard("movie-tmdb-7")))
        val card = Cards.fromTrack(th, Audience("tv", "da"))
        assertEquals(Ratings(imdb = 7.8f, tmdb = 7.6f, rtCritics = 92, rtAudience = 55), card.rating)
    }

    @Test
    fun `an older Lantern Track answer decodes as before`() {
        val old = ApiJson.decodeFromString<ThCard>(thCard("movie-tmdb-9"))
        assertEquals(Ratings(tmdb = 7.5f), Cards.fromTrack(old, Audience("phone", "da")).rating)
        val none = ApiJson.decodeFromString<ThCard>(thCard("movie-tmdb-8", rating = null))
        assertNull(Cards.fromTrack(none, Audience("phone", "da")).rating)
    }

    @Test
    fun `out of range numbers are dropped`() {
        val th = ApiJson.decodeFromString<ThCard>(
            thCard("movie-tmdb-7", rating = null).dropLast(1) +
                ""","ratings":{"imdb":11.0,"rt_critics":140,"rt_audience":0,"trakt":81}}""",
        )
        assertEquals(Ratings(rtAudience = 0, trakt = 81), Cards.ratings(th))
    }

    @Test
    fun `the title page takes Silo's live numbers over Lantern Track's, in display order`() {
        val up = Upstreams().apply {
            json("GET", "th", "/api/app/v1/titles/movie-tmdb-7", thTitle)
            json("GET", "silo", "/api/v2/catalog/items/movie-tmdb-7", siloDetail)
        }
        apiTest(up) {
            val response = client.get("/v1/titles/movie-tmdb-7") { signedIn(family = "tv") }
            assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
            val t = ApiJson.decodeFromString<TitleDetail>(response.bodyAsText())
            assertEquals(
                listOf("rt_critics", "rt_audience", "imdb", "tmdb", "trakt", "somethingnew"),
                t.externalRatings.map { it.source },
            )
            val critics = t.externalRatings.first()
            assertEquals(94f, critics.value) // Silo's own item, newer than Lantern Track's copy
            assertEquals("fresh", critics.state)
            assertEquals(8.0f, t.externalRatings[2].value)
            assertEquals(40, t.externalRatings[4].votes)
            assertEquals(Ratings(imdb = 8.0f, tmdb = 7.6f, rtCritics = 94, rtAudience = 55, rtState = "fresh"), t.card.rating)
        }
    }

    @Test
    fun `a title only Silo knows gets Silo's ratings with Rotten Tomatoes' state`() {
        val up = Upstreams().apply {
            json("GET", "th", "/api/app/v1/titles/movie-tmdb-7", """{"error":"unknown_title"}""", 404)
            json("GET", "silo", "/api/v2/catalog/items/movie-tmdb-7", siloDetail.replace("94", "41"))
        }
        apiTest(up) {
            val response = client.get("/v1/titles/movie-tmdb-7") { signedIn(family = "phone") }
            assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
            val t = ApiJson.decodeFromString<TitleDetail>(response.bodyAsText())
            assertEquals(listOf("rt_critics", "imdb"), t.externalRatings.map { it.source })
            assertEquals("rotten", t.externalRatings.first().state)
            assertEquals(41, t.card.rating?.rtCritics)
        }
    }

    @Test
    fun `rows sort by Rotten Tomatoes and IMDb, titles without last`() {
        fun entry(i: Int, rating: Ratings?) =
            BrowseService.Entry(i, Card(id = "m$i", kind = CardKind.MOVIE, title = "T$i", rating = rating), null, null)
        val entries = listOf(
            entry(0, null),
            entry(1, Ratings(rtCritics = 80, rtAudience = 60, imdb = 8.8f)),
            entry(2, Ratings(rtCritics = 95, imdb = 6.0f)),
            entry(3, Ratings(rtCritics = 80, rtAudience = 90)),
        )
        assertEquals(listOf(2, 3, 1, 0), BrowseService.sorted(entries, Sort.ROTTEN_TOMATOES, "da").map { it.index })
        assertEquals(listOf(1, 2, 0, 3), BrowseService.sorted(entries, Sort.IMDB, "da").map { it.index })
        assertTrue(Sort.ROTTEN_TOMATOES in BrowseService.ROW_SORTS)
    }

    @Test
    fun `the catalog offers the new sorts by Lantern Track's names`() {
        assertTrue(Sort.ROTTEN_TOMATOES in CatalogService.SORTS && Sort.IMDB in CatalogService.SORTS)
        assertEquals("rt", CatalogService.query(Sort.ROTTEN_TOMATOES, Filter(), 0, 30).toMap()["sort"])
        assertEquals("imdb", CatalogService.query(Sort.IMDB, Filter(), 0, 30).toMap()["sort"])
    }

    @Test
    fun `Min liste offers newest on the list first, only there`() {
        assertEquals(Sort.LIST_ADDED, CatalogService.MY_LIST_SORTS.first())
        assertTrue(Sort.LIST_ADDED !in CatalogService.SORTS)
        assertTrue(Sort.LIST_ADDED !in BrowseService.ROW_SORTS)
        val query = CatalogService.query(Sort.LIST_ADDED, Filter(onMyList = true), 0, 30).toMap()
        assertEquals("list_added", query["sort"])
        assertEquals("true", query["onMyList"])
    }
}
