package io.github.steffenbb.lanterntv.api

import io.github.steffenbb.lanterntv.api.config.Config
import io.github.steffenbb.lanterntv.api.service.Services
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

const val SILO = "http://silo.test"
const val TH = "http://th.test"
const val GOOD_TOKEN = "good-token"

typealias Handler = suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData

/**
 * Both upstreams behind one MockEngine. Handlers are keyed "GET silo /api/v2/profiles"
 * or "GET th /api/app/v1/page"; everything asked is kept in [requests].
 */
class Upstreams {
    val requests = CopyOnWriteArrayList<HttpRequestData>()
    private val bodies = ConcurrentHashMap<HttpRequestData, String>()

    fun bodyOf(request: HttpRequestData): String = bodies[request].orEmpty()
    private val handlers = ConcurrentHashMap<String, Handler>()

    fun on(method: String, upstream: String, path: String, handler: Handler) {
        handlers["$method $upstream $path"] = handler
    }

    fun json(method: String, upstream: String, path: String, body: String, status: Int = 200) =
        on(method, upstream, path) { respondJson(body, status) }

    fun calls(upstream: String, path: String, method: String = "GET"): List<HttpRequestData> {
        val host = if (upstream == "silo") "silo.test" else "th.test"
        return requests.filter { it.url.host == host && it.url.encodedPath == path && it.method.value == method }
    }

    val engine = MockEngine { request ->
        bodies[request] = request.body.toByteArray().decodeToString()
        requests += request
        val upstream = if (request.url.host == "silo.test") "silo" else "th"
        if (upstream == "silo" && request.url.encodedPath != "/api/v2/system/info" &&
            request.headers[HttpHeaders.Authorization] != "Bearer $GOOD_TOKEN"
        ) {
            return@MockEngine respondJson("""{"title":"Unauthorized"}""", 401)
        }
        val handler = handlers["${request.method.value} $upstream ${request.url.encodedPath}"]
            ?: return@MockEngine respondJson("""{"error":"not_mocked"}""", 404)
        handler(request)
    }

    init {
        json("GET", "silo", "/api/v2/account/me", """{"id":"u1","username":"anna","email":"a@x","role":"user"}""")
        json(
            "GET", "silo", "/api/v2/profiles",
            """{"items":[{"id":"p1","name":"Anna","is_primary":true},{"id":"p2","name":"Børn","is_primary":false}]}""",
        )
        json("GET", "silo", "/api/v2/home/sections", """{"sections":[]}""")
        json("POST", "silo", "/api/v2/catalog/items/batch", """{"items":[],"missing_ids":[]}""")
    }
}

fun MockRequestHandleScope.respondJson(body: String, status: Int = 200): HttpResponseData =
    respond(body, HttpStatusCode.fromValue(status), headersOf(HttpHeaders.ContentType, "application/json"))



// Plex themes on (the tests of that path) and ThemerrDB off, unless a test turns it on.
val testConfig = Config(
    siloUrl = SILO, lanterntrackUrl = TH, appApiSecret = "th-secret", siloRps = 1000.0, siloBurst = 1000,
    themesUrl = "https://tvthemes.plexapp.com", themerrUrl = "",
)

fun HttpRequestBuilder.signedIn(profile: String = "p1", family: String? = null, lang: String? = null, token: String = GOOD_TOKEN) {
    header(HttpHeaders.Authorization, "Bearer $token")
    header("X-Profile-Id", profile)
    family?.let { header("X-Client-Family", it) }
    lang?.let { header(HttpHeaders.AcceptLanguage, it) }
}

/** A test application over [upstreams]. */
fun apiTest(upstreams: Upstreams, services: Services = Services(testConfig, upstreams.engine), block: suspend ApplicationTestBuilder.() -> Unit) =
    testApplication {
        application { lanternApi(services) }
        block()
    }

/** A Lantern Track card (card_json). */
fun thCard(
    id: String,
    title: String = "Title $id",
    mediaType: String = if (id.startsWith("series")) "tv" else "movie",
    year: Int? = 2020,
    runtime: Int? = 112,
    genres: List<String> = listOf("Drama", "Krimi", "Thriller"),
    rating: Double? = 7.5,
    match: Double? = 80.0,
    addedAt: String? = "2024-01-01T10:00:00+00:00",
    friends: String = "[]",
    because: String? = null,
    seen: Boolean = false,
    planned: Boolean = false,
    contentRating: String? = "15",
) = """{"id":"$id","media_type":"$mediaType","tmdb_id":"1","title":"$title","original_title":"$title","year":${year ?: "null"},
"overview":"Plot of $id","genres":[${genres.joinToString(",") { "\"$it\"" }}],"runtime":${runtime ?: "null"},"rating":${rating ?: "null"},
"content_rating":${contentRating?.let { "\"$it\"" } ?: "null"},"poster":"https://image.tmdb.org/t/p/w500/$id.jpg",
"backdrop":"https://image.tmdb.org/t/p/w1280/$id-b.jpg","added_at":${addedAt?.let { "\"$it\"" } ?: "null"},
"match":${match ?: "null"},"seen":$seen,"planned":$planned,"because":${because?.let { "\"$it\"" } ?: "null"},"friends":$friends}"""
