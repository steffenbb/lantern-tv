package io.github.steffenbb.lanterntv.api.silo

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import org.slf4j.LoggerFactory

/**
 * The app's own Silo credentials, forwarded from its request. [limiterKey] is
 * whose rate limit the calls count against: the token's hash until the user is
 * known, then the Silo login. Never logged; [toString] hides the token.
 */
data class SiloAuth(
    val token: String,
    val profileId: String?,
    val profileToken: String? = null,
    val clientFamily: String? = null,
    val limiterKey: String,
) {
    override fun toString() = "SiloAuth(profileId=$profileId, clientFamily=$clientFamily)"
}

sealed class SiloException(message: String) : RuntimeException(message)
class SiloUnauthorized(status: Int) : SiloException("Silo refused the token ($status)")
class SiloForbidden(val code: String? = null) : SiloException("Silo refused access (403${code?.let { ": $it" }.orEmpty()})")
class SiloNotFound(path: String) : SiloException("Silo has no $path")
class SiloThrottled(val retryAfterSeconds: Long?) : SiloException("Silo is throttling this user")
class SiloFailed(message: String) : SiloException(message)

@Serializable
private data class SiloErrorBody(val error: String? = null)

/**
 * Silo's /api/v2, as the signed-in app user (never an admin path). Every call
 * goes through the user's [SiloRateLimiter]. A 429 is waited out once when
 * Silo asks for at most [shortRetrySeconds]; otherwise the user cools down
 * and [SiloThrottled] is thrown so the caller can leave the live parts out.
 */
class SiloClient(
    private val http: HttpClient,
    baseUrl: String,
    private val limiter: SiloRateLimiter,
    private val shortRetrySeconds: Long = 2,
    /** Invoked on 401 (or 403 `profile_verification_required`) so cached identities are dropped immediately. */
    @Volatile var onUnauthorized: (SiloAuth) -> Unit = {},
) {
    private val api = "${baseUrl.trimEnd('/')}/api/v2"
    private val log = LoggerFactory.getLogger(SiloClient::class.java)

    suspend fun me(auth: SiloAuth): SiloAccount = call(auth, "account/me", essential = true).body()

    suspend fun profiles(auth: SiloAuth): List<SiloProfile> =
        call(auth, "profiles", essential = true).body<SiloProfiles>().items

    /**
     * A profile-scoped call that checks the profile token: Silo answers 403
     * `profile_verification_required` (thrown as [SiloForbidden]) when a
     * PIN profile's token is missing, wrong or stale.
     */
    suspend fun checkProfile(auth: SiloAuth) {
        call(auth, "progress", essential = true) { parameter("limit", 1) }
    }

    /** Cards for up to 100 content ids; ids Silo does not know are left out. */
    suspend fun batch(auth: SiloAuth, ids: List<String>): List<SiloItem> {
        require(ids.size <= BATCH_MAX) { "At most $BATCH_MAX ids a batch" }
        if (ids.isEmpty()) return emptyList()
        return call(auth, "catalog/items/batch", method = HttpMethod.Post) {
            contentType(ContentType.Application.Json)
            setBody(SiloBatchRequest(ids))
        }.body<SiloBatch>().items
    }

    suspend fun homeSections(auth: SiloAuth, itemLimit: Int = 20): List<SiloSection> =
        call(auth, "home/sections") { parameter("item_limit", itemLimit) }.body<SiloSections>().sections

    suspend fun sectionItems(auth: SiloAuth, sectionId: String, itemLimit: Int = 100): SiloSection =
        call(auth, "home/sections/${sectionId.encodeURLPathPart()}/items") { parameter("item_limit", itemLimit) }.body()

    suspend fun item(auth: SiloAuth, contentId: String): SiloItemDetail =
        call(auth, "catalog/items/${contentId.encodeURLPathPart()}").body()

    /** The box set (TMDB collection) a movie is in, as the profile sees it, or null. */
    suspend fun itemBoxSet(auth: SiloAuth, contentId: String): SiloBoxSet? =
        call(auth, "catalog/items/${contentId.encodeURLPathPart()}/box-set").body<SiloItemBoxSet>().boxSet

    /**
     * Leave an item out of the profile's continue watching, until its progress
     * moves past [progressUpdatedAt] (PUT /home/dismissals/continue_watching/{id}).
     */
    suspend fun dismissContinue(auth: SiloAuth, contentId: String, progressUpdatedAt: String) {
        call(auth, "home/dismissals/continue_watching/${contentId.encodeURLPathPart()}", method = HttpMethod.Put) {
            contentType(ContentType.Application.Json)
            setBody(kotlinx.serialization.json.buildJsonObject { put("progress_updated_at", kotlinx.serialization.json.JsonPrimitive(progressUpdatedAt)) })
        }
    }

    suspend fun seasons(auth: SiloAuth, seriesId: String): List<SiloSeason> =
        call(auth, "catalog/series/${seriesId.encodeURLPathPart()}/seasons").body<SiloSeasons>().items

    suspend fun episodes(auth: SiloAuth, seriesId: String, season: Int): List<SiloEpisode> =
        call(auth, "catalog/series/${seriesId.encodeURLPathPart()}/seasons/$season/episodes")
            .body<SiloEpisodes>().items

    /** Unauthenticated: is Silo up? For /health/ready only. */
    suspend fun systemInfoOk(): Boolean = try {
        http.get("$api/system/info").status == HttpStatusCode.OK
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log.info("Silo system/info failed: {}", e.javaClass.simpleName)
        false
    }

    private fun HttpRequestBuilder.authorise(auth: SiloAuth) {
        header(HttpHeaders.Authorization, "Bearer ${auth.token}")
        auth.profileId?.let { header("X-Profile-Id", it) }
        auth.profileToken?.let { header("X-Profile-Token", it) }
        auth.clientFamily?.let { header("X-Silo-Client-Family", it) }
    }

    private suspend fun call(
        auth: SiloAuth,
        path: String,
        essential: Boolean = false,
        method: HttpMethod = HttpMethod.Get,
        configure: HttpRequestBuilder.() -> Unit = {},
    ): HttpResponse {
        if (!essential && limiter.isCoolingDown(auth.limiterKey)) throw SiloThrottled(null)
        var retried = false
        while (true) {
            val response = limiter.withPermit(auth.limiterKey) {
                http.request("$api/$path") {
                    this.method = method
                    authorise(auth)
                    configure(this)
                }
            }
            when (response.status.value) {
                in 200..299 -> return response
                401 -> {
                    onUnauthorized(auth)
                    throw SiloUnauthorized(response.status.value)
                }
                403 -> {
                    val code = try {
                        response.bodyAsText().takeIf { it.isNotBlank() }?.let {
                            io.github.steffenbb.lanterntv.api.ApiJson.decodeFromString<SiloErrorBody>(it).error?.ifBlank { null }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                    if (code == "profile_verification_required") onUnauthorized(auth)
                    throw SiloForbidden(code)
                }
                404 -> throw SiloNotFound(path)
                429, 503 -> {
                    val after = response.headers[HttpHeaders.RetryAfter]?.trim()?.toLongOrNull()
                    if (!retried && after != null && after in 0..shortRetrySeconds) {
                        retried = true
                        delay(after * 1000)
                        continue
                    }
                    limiter.coolDown(auth.limiterKey, (after ?: 5).coerceIn(1, 60))
                    log.warn("Silo throttled/busy ({}) {} (Retry-After {})", response.status.value, path.substringBefore('/'), after)
                    throw SiloThrottled(after)
                }
                else -> throw SiloFailed("Silo answered ${response.status.value} for ${path.substringBefore('/')}")
            }
        }
    }

    companion object {
        const val BATCH_MAX = 100
    }
}
