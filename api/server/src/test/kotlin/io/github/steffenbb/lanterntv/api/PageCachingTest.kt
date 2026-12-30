package io.github.steffenbb.lanterntv.api

import io.github.steffenbb.lanterntv.api.model.Page
import io.github.steffenbb.lanterntv.api.model.PartialPage
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.headersOf
import io.ktor.server.testing.ApplicationTestBuilder
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Lantern Track failing, the page caches, gzip from upstream and lean answers. */
class PageCachingTest {
    private val thPage = """{"page":"home","generated_at":"2026-12-25T08:00:00+00:00","hero":[${thCard("movie-tmdb-1")}],
        "rows":[{"id":"top10","kind":"top10","title":"Top 10","style":"top10","items":[${thCard("movie-tmdb-4")}]}]}"""

    private val continueSection = """{"sections":[{"id":"cw","section_type":"continue_watching","has_more":false,"items":[
          {"content_id":"episode-tvdb-77","type":"episode","title":"Pilot","series_title":"Borgen","season_number":2,"episode_number":5,
           "position_seconds":1800,"duration_seconds":2520,"play_content_id":"episode-tvdb-77"}]}]}"""

    @Volatile private var thUp = true

    private fun upstreams() = Upstreams().apply {
        on("GET", "th", "/api/app/v1/page") { if (thUp) respondJson(thPage) else respondJson("""{"error":"boom"}""", 500) }
        json("GET", "silo", "/api/v2/home/sections", continueSection)
        json("GET", "th", "/api/app/v1/page/version", """{"page":"home","version":"v1","generated_at":"g"}""")
        json("POST", "th", "/api/app/v1/events", """{"ok":true}""")
    }

    private suspend fun ApplicationTestBuilder.played() = client.post("/v1/events") {
        signedIn()
        contentType(ContentType.Application.Json)
        setBody("""{"playback":[{"id":"episode-tvdb-77","state":"finished","positionSeconds":1900,"durationSeconds":2520}]}""")
    }

    @Test
    fun `Lantern Track failing later serves the last page, marked stale and short-lived`() {
        val up = upstreams()
        apiTest(up) {
            val first = client.get("/v1/pages/home") { signedIn() }
            assertEquals(HttpStatusCode.OK, first.status)
            assertNull(first.headers["X-Page-Stale"])
            // Playback drops the cached Lantern Track page; then Lantern Track fails.
            thUp = false
            played()
            val second = client.get("/v1/pages/home") { signedIn() }
            assertEquals(HttpStatusCode.OK, second.status)
            assertEquals("1", second.headers["X-Page-Stale"])
            val page = ApiJson.decodeFromString<Page>(second.bodyAsText())
            assertEquals(listOf("continue", "top10"), page.rows.map { it.id })
            assertEquals(30, page.ttlSeconds)
            assertEquals(2, up.calls("th", "/api/app/v1/page").size)
        }
    }

    @Test
    fun `Lantern Track failing with no earlier page is 503 with continue watching as partial`() {
        thUp = false
        val up = upstreams()
        apiTest(up) {
            val response = client.get("/v1/pages/home") { signedIn() }
            assertEquals(HttpStatusCode.ServiceUnavailable, response.status)
            assertEquals("no-store", response.headers[HttpHeaders.CacheControl])
            assertNull(response.headers[HttpHeaders.ETag])
            val body = ApiJson.decodeFromString<PartialPage>(response.bodyAsText())
            assertEquals("upstream_unavailable", body.error)
            assertEquals(listOf("continue"), assertNotNull(body.partial).rows.map { it.id })
            assertEquals(30, body.partial!!.ttlSeconds)
        }
    }

    @Test
    fun `continue watching is kept 20 s and asked again after playback`() {
        val up = upstreams()
        apiTest(up) {
            client.get("/v1/pages/home") { signedIn() }
            client.get("/v1/pages/home") { signedIn() }
            assertEquals(1, up.calls("silo", "/api/v2/home/sections").size)
            played()
            client.get("/v1/pages/home") { signedIn() }
            assertEquals(2, up.calls("silo", "/api/v2/home/sections").size)
        }
    }

    @Test
    fun `the same page is sent as built before, with the same ETag, until something changes`() {
        val up = upstreams()
        apiTest(up) {
            val first = client.get("/v1/pages/home") { signedIn() }
            val etag = assertNotNull(first.headers[HttpHeaders.ETag])
            val again = client.get("/v1/pages/home") { signedIn(); header(HttpHeaders.IfNoneMatch, etag) }
            assertEquals(HttpStatusCode.NotModified, again.status)
            // Another device family gets its own page (image sizes differ).
            val tv = client.get("/v1/pages/home") { signedIn(family = "tv") }
            assertFalse(etag == tv.headers[HttpHeaders.ETag])
        }
    }

    @Test
    fun `Lantern Track's page version is asked at most every 15 s`() {
        val up = upstreams()
        apiTest(up) {
            repeat(3) { assertEquals(HttpStatusCode.OK, client.get("/v1/pages/home/version") { signedIn() }.status) }
            assertEquals(1, up.calls("th", "/api/app/v1/page/version").size)
        }
    }

    @Test
    fun `gzip answers from upstream are unpacked, and gzip is asked for`() {
        val up = upstreams().apply {
            on("GET", "th", "/api/app/v1/page") {
                respond(
                    gzip(thPage),
                    HttpStatusCode.OK,
                    headersOf(HttpHeaders.ContentType to listOf("application/json"), HttpHeaders.ContentEncoding to listOf("gzip")),
                )
            }
        }
        apiTest(up) {
            val response = client.get("/v1/pages/home") { signedIn() }
            assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
            assertEquals("top10", ApiJson.decodeFromString<Page>(response.bodyAsText()).rows.last().id)
            assertEquals("gzip", up.calls("th", "/api/app/v1/page").single().headers[HttpHeaders.AcceptEncoding])
            assertEquals("gzip", up.calls("silo", "/api/v2/home/sections").single().headers[HttpHeaders.AcceptEncoding])
        }
    }

    @Test
    fun `answers leave out fields at their defaults, and decode to the same page`() {
        val up = upstreams()
        apiTest(up) {
            val text = client.get("/v1/pages/home") { signedIn() }.bodyAsText()
            assertFalse("\"schemaVersion\"" in text)
            assertFalse("\"browsable\"" in text)
            assertFalse("\"logoIsDark\"" in text)
            val page = ApiJson.decodeFromString<Page>(text)
            assertEquals(Page.SCHEMA_VERSION, page.schemaVersion)
            assertTrue(page.rows.all { it.browsable })
            // Requests to Lantern Track still name every field.
            assertEquals("""{"ok":true}""", client.post("/v1/events") { signedIn(); contentType(ContentType.Application.Json); setBody("{}") }.bodyAsText())
        }
    }

    private fun gzip(text: String): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(text.toByteArray()) }
        return out.toByteArray()
    }
}
