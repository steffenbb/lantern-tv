package io.github.steffenbb.lanterntv.api

import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.api.model.TitleDetail
import io.github.steffenbb.lanterntv.api.model.TrackStatus
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.ApplicationTestBuilder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TitleWaveTest {
    private val siloMovie = """{"content_id":"movie-tmdb-1","type":"movie","title":"Dune",
        "intro":null,"credits":{"start":9010,"end":9300},"preview":{"start":5,"end":2},
        "studios":["Legendary Pictures"],"networks":[],
        "user_data":{"played":false,"last_file_id":"12"},
        "versions":[
          {"file_id":"11","resolution":"1080p","codec_video":"h264","container":"mkv","file_size":9000000000,"duration":9300,"bitrate":12000,
           "video_tracks":[{"index":0,"width":1920,"height":800}],
           "audio_tracks":[{"index":1,"codec":"ac3","channels":6,"language":"dan","default":true}],
           "subtitle_tracks":[]},
          {"file_id":"12","resolution":"4K","codec_video":"hevc","container":"mkv","file_size":61000000000,"duration":9300,"bitrate":52000000,
           "video_tracks":[{"index":0,"width":3840,"height":1608,"dolby_vision":"dvhe.08","video_range_type":"DOVIWithHDR10","hdr":true}],
           "audio_tracks":[{"index":1,"codec":"truehd","channels":8,"language":"eng","title":"TrueHD Atmos 7.1","default":true},
                           {"index":2,"codec":"eac3","channels":6,"language":"dan"},
                           {"index":3,"codec":"aac","channels":2,"language":"eng","title":"Director's commentary"}],
           "effective_audio_track_index":2,
           "subtitle_tracks":[{"index":4,"codec":"subrip","language":"dan"},
                              {"index":5,"codec":"pgs","language":"dan","forced":true},
                              {"index":6,"codec":"subrip","language":"eng","hearing_impaired":true},
                              {"index":7,"codec":"subrip","language":"eng","external":true}]}],
        "playback_variants":[{"variant_id":"v1","default_file_id":"12","parts":[]}],
        "extras":[{"content_id":"extra-2","kind":"featurette","title":"Making of"},
                  {"content_id":"extra-1","kind":"trailer","title":"Trailer","duration_seconds":151,"file_id":"99","still_url":"https://silo.example.com/s.jpg"}],
        "videos":[{"site":"YouTube","site_key":"yt1","kind":"Trailer","is_official":true}]}"""

    private val thMovie = thMovie(withBox = true)

    private fun thMovie(withBox: Boolean) = thCard("movie-tmdb-1", "Dune").dropLast(1) + """,
        "cast":[],"directors":[],"collection":{"id":"77","name":"Dune-samlingen"},"countries":[],"keywords":[],"in_silo":true,
        "friends_activity":[],"mine":{"score":null,"status":null},"more_like_this":[],
        "studios":[{"id":"company-923","name":"Legendary Pictures","logo":"https://image.tmdb.org/t/p/w300/l.png"}],
        "${if (withBox) "collection_box" else "unused_box"}":{"id":"77","name":"Dune-samlingen","seen":1,"total":3,"next_id":"request-movie-3",
          "parts":[{"card":${thCard("movie-tmdb-1", "Dune", seen = true)},"number":1,"seen":true,"current":true},
                   {"card":${thCard("movie-tmdb-2", "Dune: Part Two")},"number":2,"seen":false},
                   {"card":{"id":"request-movie-3","media_type":"movie","tmdb_id":"3","title":"Dune Messiah","year":2027},"number":3,"in_silo":false}]},
        "tracking":{"tracked":true,"status":"watching","score":8.0,"progress":1,"notes":"Godt"},
        "following":true,
        "book":{"title":"Dune","author":"Frank Herbert","year":1965}}"""

    private suspend fun ApplicationTestBuilder.title(id: String): TitleDetail {
        val response = client.get("/v1/titles/$id") { signedIn(family = "tv") }
        assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
        return ApiJson.decodeFromString(response.bodyAsText())
    }

    @Test
    fun `formats, versions, tracks, markers, extras and the local trailer`() {
        val up = Upstreams().apply {
            json("GET", "th", "/api/app/v1/titles/movie-tmdb-1", thMovie)
            json("GET", "silo", "/api/v2/catalog/items/movie-tmdb-1", siloMovie)
        }
        apiTest(up) {
            val t = title("movie-tmdb-1")
            assertEquals(listOf("4K", "Dolby Vision", "HDR10", "Atmos", "7.1"), t.formats)
            assertEquals(listOf("12", "11"), t.versions.map { it.fileId })
            val best = t.versions.first()
            assertTrue(best.default)
            assertEquals("v1", best.variantId)
            assertEquals("4K", best.resolution)
            assertEquals("Dolby Vision", best.hdr)
            assertEquals("HEVC", best.videoCodec)
            assertEquals(52000, best.bitrate)
            assertEquals("English · Dolby Atmos 7.1".lowercase(), best.audio[0].label.lowercase().replace("engelsk", "english"))
            assertTrue(best.audio[0].atmos)
            assertTrue(best.audio[1].default) // Silo's effective track for the profile
            assertTrue(best.audio[2].commentary)
            assertEquals(listOf(false, true, false, false), best.subtitles.map { it.forced })
            assertTrue(best.subtitles[2].sdh)
            assertTrue(best.subtitles[3].external)
            assertTrue(best.subtitles[1].label.contains("tvungen"))
            assertEquals("1080p", t.versions[1].resolution)
            assertEquals(listOf("5.1"), t.versions[1].formats)
            assertEquals(9010.0, t.markers?.credits?.startSeconds)
            assertNull(t.markers?.preview) // end before start: dropped
            assertEquals(listOf("extra-2", "extra-1"), t.extras.map { it.contentId })
            assertEquals("extra-1", t.trailer?.contentId)
            assertEquals("silo", t.trailer?.site)
            assertEquals("99", t.trailer?.fileId)
            assertEquals("extra-1", t.card.preview?.contentId)
            assertEquals("company-923", t.studios.single().id)
            assertEquals("https://image.tmdb.org/t/p/w300/l.png", t.studios.single().logo)
            // Wave 2 tracking and wave 3 book
            assertEquals(TrackStatus.WATCHING, t.tracking?.status)
            assertEquals("Godt", t.tracking?.notes)
            assertTrue(t.following)
            assertEquals("Frank Herbert", t.book?.author)
        }
    }

    @Test
    fun `the film series row`() {
        val up = Upstreams().apply {
            json("GET", "th", "/api/app/v1/titles/movie-tmdb-1", thMovie)
            json("GET", "silo", "/api/v2/catalog/items/movie-tmdb-1", siloMovie)
        }
        apiTest(up) {
            val t = title("movie-tmdb-1")
            assertEquals(1, t.collection?.seen)
            assertEquals(3, t.collection?.total)
            assertEquals("request-movie-3", t.collection?.nextId)
            val row = assertNotNull(t.collectionRow)
            assertEquals(Style.COLLECTION, row.style)
            assertEquals("3 af 3 set".replace("3 af", "1 af"), row.subtitle)
            assertEquals("collection-77", row.seed?.id)
            assertEquals("77", assertIs<Action.OpenCollection>(row.seed?.action).collectionId)
            assertEquals(listOf("movie-tmdb-1", "movie-tmdb-2", "request-movie-3"), row.items.map { it.id })
            assertTrue("current" in row.items[0].badges)
            assertTrue("watched" in row.items[0].badges)
            assertTrue("request" in row.items[2].badges && "next" in row.items[2].badges)
            assertEquals(2, row.focusIndex)
            assertFalse(row.browsable)
            // Lantern Track knew the series: Silo's box set was not asked
            assertTrue(up.calls("silo", "/api/v2/catalog/items/movie-tmdb-1/box-set").isEmpty())
        }
    }

    @Test
    fun `Silo's box set when Lantern Track has no series box`() {
        val th = thMovie(withBox = false)
        val up = Upstreams().apply {
            json("GET", "th", "/api/app/v1/titles/movie-tmdb-1", th)
            json("GET", "silo", "/api/v2/catalog/items/movie-tmdb-1", siloMovie)
            json(
                "GET", "silo", "/api/v2/catalog/items/movie-tmdb-1/box-set",
                """{"box_set":{"id":"77","title":"Dune","movie_count":2,"played_count":1,"items":[
                   {"content_id":"movie-tmdb-1","type":"movie","title":"Dune","user_state":{"played":true}},
                   {"content_id":"movie-tmdb-2","type":"movie","title":"Dune: Part Two"}]}}""",
            )
        }
        apiTest(up) {
            val t = title("movie-tmdb-1")
            val row = assertNotNull(t.collectionRow)
            assertEquals("1 af 2 set", row.subtitle)
            assertEquals("movie-tmdb-2", t.collection?.nextId)
            assertEquals(1, row.focusIndex)
            assertEquals(listOf("lanterntrack", "silo"), t.sources)
        }
    }

    @Test
    fun `series get no versions and a YouTube trailer stays when there is no local one`() {
        val up = Upstreams().apply {
            json("GET", "silo", "/api/v2/catalog/items/series-tvdb-5", """{"content_id":"series-tvdb-5","type":"series","title":"S",
                "networks":["DR1"],"videos":[{"site":"YouTube","site_key":"yt5","kind":"Trailer","is_official":true}],
                "versions":[{"file_id":"1","resolution":"1080p"}]}""")
            json("GET", "silo", "/api/v2/catalog/series/series-tvdb-5/seasons", """{"items":[]}""")
        }
        apiTest(up) {
            val t = title("series-tvdb-5")
            assertTrue(t.versions.isEmpty())
            assertTrue(t.formats.isEmpty())
            assertEquals("yt5", t.trailer?.key)
            // No local trailer: the card previews the YouTube one (muted, embedded).
            assertEquals("yt5", t.card.preview?.previewYouTubeKey)
            assertNull(t.card.preview?.contentId)
            assertEquals("DR1", t.networks.single().name)
            assertNull(t.networks.single().id)
        }
    }

    @Test
    fun `a hero card previews the local trailer once its title page was seen`() {
        val up = Upstreams().apply {
            json("GET", "th", "/api/app/v1/titles/movie-tmdb-1", thMovie)
            json("GET", "silo", "/api/v2/catalog/items/movie-tmdb-1", siloMovie)
            json("GET", "th", "/api/app/v1/page", """{"page":"home","hero":[${thCard("movie-tmdb-1")}],"rows":[]}""")
        }
        apiTest(up) {
            val before: io.github.steffenbb.lanterntv.api.model.Page = ApiJson.decodeFromString(client.get("/v1/pages/home") { signedIn() }.bodyAsText())
            assertNull(before.hero?.items?.single()?.preview)
            title("movie-tmdb-1")
            val after: io.github.steffenbb.lanterntv.api.model.Page = ApiJson.decodeFromString(
                client.get("/v1/pages/home") { signedIn(lang = "en") }.bodyAsText(),
            )
            assertEquals("extra-1", after.hero?.items?.single()?.preview?.contentId)
        }
    }
}
