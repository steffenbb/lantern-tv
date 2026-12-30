package io.github.steffenbb.lanterntv.api

import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** profile_id on every Lantern Track call, and PIN profiles' tokens checked with Silo. */
class ProfileIdentityTest {
    private fun upstreams() = Upstreams().apply {
        json(
            "GET", "silo", "/api/v2/profiles",
            """{"items":[{"id":"p1","name":"Anna","is_primary":true},{"id":"p2","name":"Børn","is_primary":false},
               {"id":"p3","name":"Låst","is_primary":false,"has_pin":true}]}""",
        )
        on("GET", "silo", "/api/v2/progress") { request ->
            if (request.headers["X-Profile-Id"] == "p3" && request.headers["X-Profile-Token"] == "pin-ok") {
                respondJson("""{"items":[]}""")
            } else {
                respondJson("""{"error":"profile_verification_required"}""", 403)
            }
        }
        json("GET", "th", "/api/app/v1/catalog/visible", """{"version":"v1","ids":[]}""")
        json("POST", "th", "/api/app/v1/events", """{"ok":true}""")
        json("GET", "th", "/api/app/v1/page", """{"page":"home","generated_at":"g1","hero":[],"rows":[]}""")
    }

    @Test
    fun `every Lantern Track call names the Silo profile id, next to the user`() {
        val up = upstreams()
        apiTest(up) {
            client.get("/v1/me") { signedIn("p2") }
            val visible = up.calls("th", "/api/app/v1/catalog/visible").single()
            assertEquals("p2", visible.url.parameters["profile_id"])
            assertEquals("anna#Børn", visible.url.parameters["user"])

            client.get("/v1/pages/home") { signedIn("p1") }
            assertTrue(up.calls("th", "/api/app/v1/page").all { it.url.parameters["profile_id"] == "p1" })

            // Fire-and-forget work that outlives the request names it too.
            client.post("/v1/events") {
                signedIn("p2")
                contentType(ContentType.Application.Json)
                setBody("""{"impressions":[{"row":"top10","ids":["movie-tmdb-1"]}]}""")
            }
            withTimeout(5_000) { while (up.calls("th", "/api/app/v1/events", "POST").isEmpty()) delay(10) }
            val events = up.calls("th", "/api/app/v1/events", "POST").single()
            assertEquals("p2", events.url.parameters["profile_id"])
            // Lantern Track reads a POST's user from its body: the profile goes there too.
            assertTrue(""""silo_username":"anna#Børn"""" in up.bodyOf(events), up.bodyOf(events))
            assertTrue(""""profile_id":"p2"""" in up.bodyOf(events), up.bodyOf(events))
        }
    }

    @Test
    fun `a PIN profile without its token is refused, without asking Lantern Track`() {
        val up = upstreams()
        apiTest(up) {
            val response = client.get("/v1/me") { signedIn("p3") }
            assertEquals(HttpStatusCode.Forbidden, response.status)
            assertEquals("""{"error":"profile_verification_required"}""", response.bodyAsText())
            assertTrue(up.calls("th", "/api/app/v1/catalog/visible").isEmpty())
            // Nothing to check with Silo when there is no token.
            assertTrue(up.calls("silo", "/api/v2/progress").isEmpty())
        }
    }

    @Test
    fun `a PIN profile's token is checked with a profile-scoped Silo call, and a wrong one is refused`() {
        val up = upstreams()
        apiTest(up) {
            val wrong = client.get("/v1/me") { signedIn("p3"); header("X-Profile-Token", "guess") }
            assertEquals(HttpStatusCode.Forbidden, wrong.status)
            assertEquals("""{"error":"profile_verification_required"}""", wrong.bodyAsText())

            val right = client.get("/v1/me") { signedIn("p3"); header("X-Profile-Token", "pin-ok") }
            assertEquals(HttpStatusCode.OK, right.status)
            assertEquals(2, up.calls("silo", "/api/v2/progress").size)
            // The right token is known for a while now: not checked again …
            client.get("/v1/me") { signedIn("p3"); header("X-Profile-Token", "pin-ok") }
            assertEquals(2, up.calls("silo", "/api/v2/progress").size)
            // … but another token is not let in on the strength of it.
            val other = client.get("/v1/me") { signedIn("p3"); header("X-Profile-Token", "guess-2") }
            assertEquals(HttpStatusCode.Forbidden, other.status)
            assertEquals(3, up.calls("silo", "/api/v2/progress").size)
            assertEquals("pin-ok", up.calls("silo", "/api/v2/progress")[1].headers["X-Profile-Token"])
        }
    }

    @Test
    fun `profiles without a PIN are not checked`() {
        val up = upstreams()
        apiTest(up) {
            assertEquals(HttpStatusCode.OK, client.get("/v1/me") { signedIn("p2") }.status)
            assertTrue(up.calls("silo", "/api/v2/progress").isEmpty())
        }
    }
}
