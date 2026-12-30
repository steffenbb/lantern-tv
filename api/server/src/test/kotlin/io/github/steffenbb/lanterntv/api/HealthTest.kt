package io.github.steffenbb.lanterntv.api

import io.github.steffenbb.lanterntv.api.model.Health
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals

class HealthTest {
    @Test
    fun `live health check answers ok`() = testApplication {
        application { lanternApi() }
        val response = client.get("/health/live")
        assertEquals(HttpStatusCode.OK, response.status)
        val health = ApiJson.decodeFromString<Health>(response.bodyAsText())
        assertEquals("ok", health.status)
    }
}

class ReadyTest {
    @Test
    fun `ready reports each upstream`() {
        val up = Upstreams().apply {
            json("GET", "silo", "/api/v2/system/info", """{"version":"1"}""")
            json("GET", "th", "/api/app/v1/catalog/visible", """{"error":"unknown_user"}""", 404)
        }
        apiTest(up) {
            val response = client.get("/health/ready")
            assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
            val ready = ApiJson.decodeFromString<io.github.steffenbb.lanterntv.api.model.Readiness>(response.bodyAsText())
            assertEquals(mapOf("lanterntrack" to "ok", "silo" to "ok"), ready.checks)
            client.get("/health/ready")
            assertEquals(1, up.calls("silo", "/api/v2/system/info").size) // kept 60 s
        }
    }

    @Test
    fun `ready is 503 when Silo is down`() {
        val up = Upstreams().apply { json("GET", "silo", "/api/v2/system/info", "{}", 502) }
        apiTest(up) {
            assertEquals(HttpStatusCode.ServiceUnavailable, client.get("/health/ready").status)
        }
    }
}
