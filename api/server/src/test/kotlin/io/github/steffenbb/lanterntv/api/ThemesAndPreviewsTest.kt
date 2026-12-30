package io.github.steffenbb.lanterntv.api

import io.github.steffenbb.lanterntv.api.model.Page
import io.github.steffenbb.lanterntv.api.service.Services
import io.github.steffenbb.lanterntv.api.model.TitleDetail
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.server.testing.ApplicationTestBuilder
import kotlinx.coroutines.delay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Theme songs on title pages and trailer previews on cards. */
class ThemesAndPreviewsTest {
    private fun siloSeries(id: String, extra: String = "") = """{"content_id":"$id","type":"series","title":"S","tvdb_id":"81189"$extra}"""

    private fun Upstreams.series(id: String, extra: String = "") {
        json("GET", "silo", "/api/v2/catalog/items/$id", siloSeries(id, extra))
        json("GET", "silo", "/api/v2/catalog/series/$id/seasons", """{"items":[]}""")
    }

    private fun Upstreams.plex(status: Int, type: String = "audio/mpeg") =
        on("HEAD", "th", "/81189.mp3") { respond("", HttpStatusCode.fromValue(status), headersOf(HttpHeaders.ContentType, type)) }

    private fun Upstreams.plexCalls() = requests.filter { it.url.host == "tvthemes.plexapp.com" }

    private suspend fun ApplicationTestBuilder.title(id: String): TitleDetail {
        val response = client.get("/v1/titles/$id") { signedIn(family = "tv") }
        assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
        return ApiJson.decodeFromString(response.bodyAsText())
    }

    @Test
    fun `Silo's own theme comes first and Plex is not asked`() {
        val up = Upstreams().apply {
            series("series-tvdb-1", ""","themes":{"owner_id":"series-tvdb-1","items":[{"id":"t1","container":"mp3"},{"id":"t2"}]}""")
            plex(200)
        }
        apiTest(up) {
            val theme = assertNotNull(title("series-tvdb-1").theme)
            assertEquals("silo", theme.site)
            assertEquals("series-tvdb-1", theme.ownerId)
            assertEquals("t1", theme.themeId)
            assertNull(theme.url)
            assertTrue(up.plexCalls().isEmpty())
        }
    }

    @Test
    fun `ThemerrDB's YouTube theme by TMDB id, films too, before Plex, and its answer is kept`() {
        val up = Upstreams().apply {
            series("series-tvdb-5")
            plex(200)
            json("GET", "th", "/api/app/v1/titles/series-tvdb-5", """{"id":"series-tvdb-5","media_type":"tv","tmdb_id":1399,"title":"S"}""")
            json("GET", "th", "/LizardByte/ThemerrDB/database/tv_shows/themoviedb/1399.json",
                """{"id":1399,"youtube_theme_url":"https://www.youtube.com/watch?v=uXZd_W5B7N0","youtube_theme_edit_url":"x"}""")
        }
        val services = Services(testConfig.copy(themerrUrl = io.github.steffenbb.lanterntv.api.config.Config.DEFAULT_THEMERR_URL), up.engine)
        apiTest(up, services) {
            val theme = assertNotNull(title("series-tvdb-5").theme)
            assertEquals("youtube", theme.site)
            assertEquals("uXZd_W5B7N0", theme.themeId)
            title("series-tvdb-5")
            assertEquals(1, up.requests.count { it.url.encodedPath.endsWith("/1399.json") })
            assertTrue(up.plexCalls().isEmpty())
        }
        assertEquals("SLBACEP6LsI", io.github.steffenbb.lanterntv.api.service.ThemeSongs.youtubeKey("""{"youtube_theme_url": "https://www.youtube.com/watch?v=SLBACEP6LsI"}"""))
        assertNull(io.github.steffenbb.lanterntv.api.service.ThemeSongs.youtubeKey("""{"youtube_theme_url": "https://example.com/x'</script>"}"""))
        assertNull(io.github.steffenbb.lanterntv.api.service.ThemeSongs.youtubeKey("""{"id": 1}"""))
    }

    @Test
    fun `a series without its own theme gets Plex's by TheTVDB id, checked once`() {
        val up = Upstreams().apply {
            series("series-tvdb-2")
            plex(200)
        }
        apiTest(up) {
            val theme = assertNotNull(title("series-tvdb-2").theme)
            assertEquals("plex", theme.site)
            assertEquals("https://tvthemes.plexapp.com/81189.mp3", theme.url)
            title("series-tvdb-2")
            assertEquals(1, up.plexCalls().size)
            assertEquals("HEAD", up.plexCalls().single().method.value)
        }
    }

    @Test
    fun `Plex's 404 means no theme, and is remembered`() {
        val up = Upstreams().apply {
            series("series-tvdb-3")
            plex(404, "text/html")
        }
        apiTest(up) {
            assertNull(title("series-tvdb-3").theme)
            assertNull(title("series-tvdb-3").theme)
            assertEquals(1, up.plexCalls().size)
        }
    }

    @Test
    fun `a blocked check (Cloudflare's 403) still offers the theme for the app to try`() {
        val up = Upstreams().apply {
            series("series-tvdb-4")
            plex(403, "text/html; charset=UTF-8")
        }
        apiTest(up) {
            assertEquals("https://tvthemes.plexapp.com/81189.mp3", title("series-tvdb-4").theme?.url)
        }
    }

    @Test
    fun `films get only Silo's own theme, never Plex's TV themes`() {
        val up = Upstreams().apply {
            json("GET", "silo", "/api/v2/catalog/items/movie-tmdb-9", """{"content_id":"movie-tmdb-9","type":"movie","title":"F","tvdb_id":"81189"}""")
            plex(200)
        }
        apiTest(up) {
            assertNull(title("movie-tmdb-9").theme)
            assertTrue(up.plexCalls().isEmpty())
        }
    }

    @Test
    fun `Plex themes can be turned off`() {
        val up = Upstreams().apply {
            series("series-tvdb-5")
            plex(200)
        }
        apiTest(up, Services(testConfig.copy(themesUrl = ""), up.engine)) {
            assertNull(title("series-tvdb-5").theme)
            assertTrue(up.plexCalls().isEmpty())
        }
    }

    @Test
    fun `a local trailer carries the YouTube key beside it`() {
        val up = Upstreams().apply {
            json(
                "GET", "silo", "/api/v2/catalog/items/movie-tmdb-7",
                """{"content_id":"movie-tmdb-7","type":"movie","title":"F",
                "extras":[{"content_id":"extra-7","kind":"trailer","title":"Trailer"}],
                "videos":[{"site":"YouTube","site_key":"yt7","kind":"Trailer","is_official":true}]}""",
            )
        }
        apiTest(up) {
            val preview = assertNotNull(title("movie-tmdb-7").card.preview)
            assertEquals("extra-7", preview.contentId)
            assertEquals("yt7", preview.youtubeKey)
            assertEquals("yt7", preview.previewYouTubeKey)
        }
    }

    @Test
    fun `a page looks up its hero's previews ahead, so the next page carries them`() {
        val up = Upstreams().apply {
            json("GET", "th", "/api/app/v1/page", """{"page":"home","hero":[${thCard("movie-tmdb-8")}],"rows":[]}""")
            json(
                "GET", "silo", "/api/v2/catalog/items/movie-tmdb-8",
                """{"content_id":"movie-tmdb-8","type":"movie","title":"F","videos":[{"site":"YouTube","site_key":"yt8","kind":"Trailer","is_official":true}]}""",
            )
        }
        apiTest(up) {
            suspend fun page(): Page = ApiJson.decodeFromString(client.get("/v1/pages/home") { signedIn() }.bodyAsText())
            assertNull(page().hero?.items?.single()?.preview)
            var key: String? = null
            repeat(50) {
                if (key == null) {
                    delay(40)
                    key = page().hero?.items?.single()?.preview?.previewYouTubeKey
                }
            }
            assertEquals("yt8", key)
            // Looked up once, however often the page was asked for since.
            assertEquals(1, up.calls("silo", "/api/v2/catalog/items/movie-tmdb-8").size)
        }
    }
}
