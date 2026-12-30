package io.github.steffenbb.lanterntv.api

import io.github.steffenbb.lanterntv.api.auth.ApiProblem
import io.github.steffenbb.lanterntv.api.config.Config
import io.github.steffenbb.lanterntv.api.model.ApiError
import io.github.steffenbb.lanterntv.api.routes.ApkContentType
import io.github.steffenbb.lanterntv.api.routes.appReleaseRoutes
import io.github.steffenbb.lanterntv.api.routes.healthRoutes
import io.github.steffenbb.lanterntv.api.routes.extrasRoutes
import io.github.steffenbb.lanterntv.api.routes.v1Routes
import io.github.steffenbb.lanterntv.api.service.Services
import io.github.steffenbb.lanterntv.api.silo.SiloException
import io.github.steffenbb.lanterntv.api.silo.SiloForbidden
import io.github.steffenbb.lanterntv.api.silo.SiloNotFound
import io.github.steffenbb.lanterntv.api.silo.SiloThrottled
import io.github.steffenbb.lanterntv.api.silo.SiloUnauthorized
import io.github.steffenbb.lanterntv.api.lanterntrack.TrackException
import io.github.steffenbb.lanterntv.api.lanterntrack.TrackNotFound
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.ApplicationCallPipeline
import io.github.steffenbb.lanterntv.api.lanterntrack.TrackCaller
import kotlinx.coroutines.withContext
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.callid.CallId
import io.ktor.server.plugins.callid.callIdMdc
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.compression.Compression
import io.ktor.server.plugins.compression.excludeContentType
import io.ktor.server.plugins.compression.gzip
import io.ktor.server.plugins.compression.minimumSize
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.path
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.routing
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.slf4j.event.Level
import java.util.UUID

/** lantern-tv-api: one app-shaped API over Silo and Lantern Track for the Lantern apps. */
fun main() {
    val config = Config.fromEnv()
    embeddedServer(CIO, port = config.port, host = "0.0.0.0") {
        lanternApi(Services(config))
    }.start(wait = true)
}

val ApiJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
    coerceInputValues = true
}

/**
 * What the apps are answered with: [ApiJson], but fields at their default
 * values are left out (smaller pages). The apps decode with the same model
 * classes, so a missing field is its default there too. Requests to Silo and
 * Lantern Track keep [ApiJson], which writes every field.
 */
val ResponseJson = Json(ApiJson) {
    encodeDefaults = false
}

private suspend fun ApplicationCall.fail(status: HttpStatusCode, code: String) {
    response.header(HttpHeaders.CacheControl, "no-store")
    respond(status, ApiError(code))
}

private val DOWNLOAD_TOKEN_RE = Regex("""(/v1/app/download/)[^/]+""")

fun Application.lanternApi(services: Services = Services(Config.fromEnv())) {
    monitor.subscribe(ApplicationStopped) { services.close() }
    install(ContentNegotiation) { json(ResponseJson) }
    install(Compression) {
        gzip { minimumSize(512) }
        // APKs are zips already; compressing them would only drop Content-Length (download progress).
        excludeContentType(ApkContentType)
    }
    install(CallId) {
        retrieveFromHeader("X-Request-Id")
        generate { UUID.randomUUID().toString().replace("-", "").take(16) }
        verify { it.length in 1..64 && it.all { c -> c.isLetterOrDigit() || c == '-' || c == '_' } }
        replyToHeader("X-Request-Id")
    }
    install(CallLogging) {
        level = Level.INFO
        callIdMdc("requestId")
        // Health checks come every minute; keep them out of the log.
        filter { !it.request.path().startsWith("/health") }
        format { call ->
            val path = call.request.path().replace(DOWNLOAD_TOKEN_RE, "$1…")
            "${call.response.status()}: ${call.request.local.method.value} - $path"
        }
    }
    install(StatusPages) {
        exception<ApiProblem> { call, e -> call.fail(HttpStatusCode.fromValue(e.status), e.code) }
        exception<SiloUnauthorized> { call, _ -> call.fail(HttpStatusCode.Unauthorized, "unauthorized") }
        exception<SiloForbidden> { call, e -> call.fail(HttpStatusCode.Forbidden, e.code ?: "forbidden") }
        exception<SiloThrottled> { call, e ->
            call.response.header(HttpHeaders.RetryAfter, (e.retryAfterSeconds ?: 5).toString())
            call.fail(HttpStatusCode.ServiceUnavailable, "silo_busy")
        }
        exception<SiloNotFound> { call, _ -> call.fail(HttpStatusCode.NotFound, "not_found") }
        exception<TrackNotFound> { call, e -> call.fail(HttpStatusCode.NotFound, e.code) }
        exception<SiloException> { call, e ->
            call.application.environment.log.warn("Silo upstream error on {}: {}", call.request.path(), e.message)
            call.fail(HttpStatusCode.BadGateway, "upstream_unavailable")
        }
        exception<TrackException> { call, e ->
            call.application.environment.log.warn("Lantern Track upstream error on {}: {}", call.request.path(), e.message)
            call.fail(HttpStatusCode.BadGateway, "upstream_unavailable")
        }
        exception<HttpRequestTimeoutException> { call, _ -> call.fail(HttpStatusCode.GatewayTimeout, "upstream_timeout") }
        exception<BadRequestException> { call, _ -> call.fail(HttpStatusCode.BadRequest, "bad_request") }
        exception<SerializationException> { call, e ->
            call.application.environment.log.warn("Upstream schema/JSON error on {}: {}", call.request.path(), e.message?.take(200))
            call.fail(HttpStatusCode.BadGateway, "upstream_unavailable")
        }
        exception<java.io.IOException> { call, e ->
            call.application.environment.log.warn("Upstream I/O: {}", e.javaClass.simpleName)
            call.fail(HttpStatusCode.BadGateway, "upstream_unavailable")
        }
        exception<kotlinx.coroutines.CancellationException> { _, e -> throw e }
        exception<Throwable> { call, cause ->
            call.application.environment.log.error("Unhandled error", cause)
            call.fail(HttpStatusCode.InternalServerError, "internal")
        }
    }
    // Each call gets its own TrackCaller: the identity fills it in, TrackClient sends it as profile_id.
    intercept(ApplicationCallPipeline.Plugins) {
        withContext(TrackCaller()) { proceed() }
    }
    routing {
        healthRoutes(services)
        v1Routes(services)
        extrasRoutes(services)
        appReleaseRoutes(services)
    }
}

object BuildInfo {
    val version: String = System.getenv("APP_COMMIT")?.take(12)
        ?: System.getenv("LANTERN_API_VERSION")
        ?: "dev"
}
