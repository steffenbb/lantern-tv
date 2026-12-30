package io.github.steffenbb.lanterntv.api

import io.github.steffenbb.lanterntv.api.auth.IdentityResolver
import io.github.steffenbb.lanterntv.api.model.Me
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class IdentityTest {
    private fun Upstreams.knowsTrackUsers(vararg users: String) =
        on("GET", "th", "/api/app/v1/catalog/visible") { request ->
            if (request.url.parameters["user"] in users) respondJson("""{"version":"v1","ids":["movie-tmdb-1"]}""")
            else respondJson("""{"error":"unknown_user"}""", 404)
        }

    @Test
    fun `the primary profile is the login`() {
        val up = Upstreams().apply { knowsTrackUsers("anna") }
        apiTest(up) {
            val response = client.get("/v1/me") { signedIn("p1") }
            assertEquals(HttpStatusCode.OK, response.status)
            val me = ApiJson.decodeFromString<Me>(response.bodyAsText())
            assertEquals("anna", me.username)
            assertEquals("anna", me.lanterntrackUser)
            assertTrue(me.primaryProfile)
            assertTrue(me.lanterntrackKnown)
            assertEquals("Bearer th-secret", up.calls("th", "/api/app/v1/catalog/visible").single().headers["Authorization"])
        }
    }

    @Test
    fun `another profile is login#profile, and unknown to Lantern Track is false`() {
        val up = Upstreams().apply { knowsTrackUsers("anna") }
        apiTest(up) {
            val me = ApiJson.decodeFromString<Me>(client.get("/v1/me") { signedIn("p2") }.bodyAsText())
            assertEquals("anna#Børn", me.lanterntrackUser)
            assertEquals("Børn", me.profileName)
            assertFalse(me.primaryProfile)
            assertFalse(me.lanterntrackKnown)
            assertEquals("anna#Børn", up.calls("th", "/api/app/v1/catalog/visible").single().url.parameters["user"])
        }
    }

    @Test
    fun `identity is asked of Silo once per token and profile`() {
        val up = Upstreams().apply { knowsTrackUsers("anna") }
        apiTest(up) {
            repeat(3) { client.get("/v1/me") { signedIn("p1") } }
            assertEquals(1, up.calls("silo", "/api/v2/account/me").size)
            assertEquals(1, up.calls("silo", "/api/v2/profiles").size)
            client.get("/v1/me") { signedIn("p2") }
            assertEquals(2, up.calls("silo", "/api/v2/account/me").size)
            // The app's own token and profile go to Silo as they came.
            val sent = up.calls("silo", "/api/v2/profiles").last()
            assertEquals("Bearer $GOOD_TOKEN", sent.headers["Authorization"])
            assertEquals("p2", sent.headers["X-Profile-Id"])
        }
    }

    @Test
    fun `a token Silo refuses is 401`() {
        val up = Upstreams()
        apiTest(up) {
            val response = client.get("/v1/me") { signedIn(token = "stolen") }
            assertEquals(HttpStatusCode.Unauthorized, response.status)
            assertEquals("""{"error":"unauthorized"}""", response.bodyAsText())
        }
    }

    @Test
    fun `no token is 401 without asking Silo, no profile is 400`() {
        val up = Upstreams()
        apiTest(up) {
            val bare = client.get("/v1/me")
            assertEquals(HttpStatusCode.Unauthorized, bare.status)
            assertEquals("""{"error":"unauthorized"}""", bare.bodyAsText())
            val noProfile = client.get("/v1/me") { header("Authorization", "Bearer $GOOD_TOKEN") }
            assertEquals(HttpStatusCode.BadRequest, noProfile.status)
            assertTrue(up.requests.isEmpty())
        }
    }

    @Test
    fun `a profile not on the account is 403`() {
        val up = Upstreams()
        apiTest(up) {
            val response = client.get("/v1/me") { signedIn("someone-else") }
            assertEquals(HttpStatusCode.Forbidden, response.status)
            assertEquals("""{"error":"unknown_profile"}""", response.bodyAsText())
        }
    }

    @Test
    fun `languages and client families`() {
        assertEquals("da", IdentityResolver.language(null))
        assertEquals("en", IdentityResolver.language("en-GB,en;q=0.9"))
        assertEquals("da", IdentityResolver.language("da-DK,en;q=0.5"))
        assertEquals("en", IdentityResolver.language("da;q=0.2,en;q=0.8"))
        assertEquals("da", IdentityResolver.language("fr"))
        assertEquals("tv", IdentityResolver.clientFamily("TV"))
        assertEquals("tablet", IdentityResolver.clientFamily("tablet"))
        assertEquals("mobile", IdentityResolver.clientFamily(null))
    }
}
