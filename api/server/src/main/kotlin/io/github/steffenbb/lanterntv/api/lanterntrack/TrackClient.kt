package io.github.steffenbb.lanterntv.api.lanterntrack

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

sealed class TrackException(message: String) : RuntimeException(message)

/** A 404 with Lantern Track's error code: unknown_user, unknown_title, unknown_row, empty_row. */
class TrackNotFound(val code: String) : TrackException("Lantern Track: $code")
class TrackFailed(val status: Int, val code: String?, val retryAfterSeconds: Long? = null) :
    TrackException("Lantern Track answered $status ${code.orEmpty()}")

/** Raw HTTP response from an admin endpoint whose non-2xx status (e.g. 429 cooldown) is passed through. */
data class TrackRawAnswer(val status: Int, val body: String, val retryAfter: String? = null)

/**
 * Lantern Track's app API (/api/app/v1/), with the shared APP_API_SECRET.
 * Every call made for an app request also names the Silo profile as
 * `profile_id` ([TrackCaller]).
 */
class TrackClient(
    private val http: HttpClient,
    baseUrl: String,
    private val secret: String,
    private val json: Json,
) {
    private val api = "${baseUrl.trimEnd('/')}/api/app/v1"

    /** A page; the first build of the day can take up to a minute, hence the long timeout. */
    suspend fun page(user: String, page: String, lang: String): ThPage =
        call("page", timeout = PAGE_TIMEOUT) {
            parameter("user", user)
            parameter("page", page)
            parameter("lang", lang)
        }.body()

    /** One row with up to 200 cards. It builds the page first when that is not cached, so it gets the page's timeout. */
    suspend fun row(user: String, rowId: String, page: String?, lang: String): ThRow =
        call("rows/${rowId.encodeURLPathPart()}", timeout = PAGE_TIMEOUT) {
            parameter("user", user)
            page?.let { parameter("page", it) }
            parameter("lang", lang)
        }.body()

    suspend fun title(user: String, contentId: String, lang: String): ThTitle =
        call("titles/${contentId.encodeURLPathPart()}") {
            parameter("user", user)
            parameter("lang", lang)
        }.body()

    suspend fun why(user: String, contentId: String, lang: String, ai: Boolean): ThWhy =
        call("titles/${contentId.encodeURLPathPart()}/why", timeout = if (ai) PAGE_TIMEOUT else null) {
            parameter("user", user)
            parameter("lang", lang)
            if (ai) parameter("ai", "1")
        }.body()

    suspend fun feedback(body: ThFeedback) {
        val profileId = currentCoroutineContext()[TrackCaller]?.profileId
        call("feedback", HttpMethod.Post) {
            contentType(ContentType.Application.Json)
            setBody(if (body.profileId == null && profileId != null) body.copy(profileId = profileId) else body)
        }
    }

    suspend fun events(body: ThEvents) {
        val profileId = currentCoroutineContext()[TrackCaller]?.profileId
        call("events", HttpMethod.Post) {
            contentType(ContentType.Application.Json)
            setBody(if (body.profileId == null && profileId != null) body.copy(profileId = profileId) else body)
        }
    }

    suspend fun search(user: String, query: String, lang: String): ThSearch =
        call("search", timeout = SEARCH_TIMEOUT) {
            parameter("user", user)
            parameter("q", query)
            parameter("lang", lang)
        }.body()

    suspend fun suggest(user: String, query: String, lang: String): ThSuggestions =
        call("search/suggest", timeout = SUGGEST_TIMEOUT) {
            parameter("user", user)
            parameter("q", query)
            parameter("lang", lang)
        }.body()

    suspend fun searchRequestable(user: String, query: String, lang: String): ThSearch =
        call("search/requestable", timeout = SEARCH_TIMEOUT) {
            parameter("user", user)
            parameter("q", query)
            parameter("lang", lang)
        }.body()

    suspend fun mood(user: String, query: String, lang: String, type: String?): ThSearch =
        call("mood", timeout = PAGE_TIMEOUT) {
            parameter("user", user)
            parameter("q", query)
            parameter("lang", lang)
            type?.let { parameter("type", it) }
        }.body()

    /**
     * One page of the user's whole catalog of [type]. [query] holds the filters
     * and paging as Lantern Track names them (sort, cursor, limit, genres, …).
     */
    suspend fun catalog(user: String, type: String, lang: String, query: List<Pair<String, String>>): ThCatalog =
        call("catalog/${type.encodeURLPathPart()}") {
            parameter("user", user)
            parameter("lang", lang)
            query.forEach { (name, value) -> parameter(name, value) }
        }.body()

    suspend fun genres(user: String, type: String, lang: String): ThGenres =
        call("catalog/${type.encodeURLPathPart()}/genres") {
            parameter("user", user)
            parameter("lang", lang)
        }.body()

    suspend fun person(user: String, personId: String, lang: String, limit: Int): ThPersonPage =
        call("people/${personId.encodeURLPathPart()}") {
            parameter("user", user)
            parameter("lang", lang)
            parameter("limit", limit)
        }.body()

    suspend fun follow(personId: String, body: ThFollow): ThFollowState {
        val profileId = currentCoroutineContext()[TrackCaller]?.profileId
        return call("people/${personId.encodeURLPathPart()}/follow", HttpMethod.Post) {
            contentType(ContentType.Application.Json)
            setBody(if (body.profileId == null && profileId != null) body.copy(profileId = profileId) else body)
        }.body()
    }

    suspend fun pageVersion(user: String, page: String, lang: String): ThPageVersion =
        call("page/version") {
            parameter("user", user)
            parameter("page", page)
            parameter("lang", lang)
        }.body()

    suspend fun collection(user: String, collectionId: String, lang: String, current: String?): ThCollectionBox =
        call("collections/${collectionId.encodeURLPathPart()}") {
            parameter("user", user)
            parameter("lang", lang)
            current?.let { parameter("current", it) }
        }.body()

    suspend fun brand(user: String, brandId: String, lang: String): ThBrandPage =
        call("brands/${brandId.encodeURLPathPart()}") {
            parameter("user", user)
            parameter("lang", lang)
        }.body()

    suspend fun brands(user: String, type: String, lang: String): ThBrands =
        call("brands") {
            parameter("user", user)
            parameter("type", type)
            parameter("lang", lang)
        }.body()

    /** A POST of a JSON body that names the user (silo_username), answered with [T]. */
    suspend inline fun <reified B, reified T> post(path: String, body: B, timeout: Duration? = null): T =
        postCall(path, timeout) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    suspend fun postCall(path: String, timeout: Duration? = null, configure: HttpRequestBuilder.() -> Unit): HttpResponse =
        call(path, HttpMethod.Post, timeout = timeout, configure = configure)

    /** A GET of [path] for [user] with [params], answered with [T]. */
    suspend inline fun <reified T> get(
        path: String,
        user: String,
        lang: String,
        params: Map<String, String?> = emptyMap(),
        timeout: Duration? = null,
    ): T =
        getCall(path, timeout) {
            parameter("user", user)
            parameter("lang", lang)
            params.forEach { (k, v) -> v?.let { parameter(k, it) } }
        }.body()

    suspend fun getCall(path: String, timeout: Duration? = null, configure: HttpRequestBuilder.() -> Unit): HttpResponse =
        call(path, timeout = timeout, configure = configure)

    suspend fun visible(user: String): ThVisible =
        call("catalog/visible") { parameter("user", user) }.body()

    suspend fun adminRebuild(
        pages: Boolean = true,
        collections: Boolean = true,
        plots: Boolean = false,
        catalog: Boolean = false,
    ): TrackRawAnswer {
        val response = http.request("$api/admin/rebuild") {
            method = HttpMethod.Post
            header(HttpHeaders.Authorization, "Bearer $secret")
            timeout {
                requestTimeoutMillis = ADMIN_TIMEOUT.inWholeMilliseconds
                socketTimeoutMillis = ADMIN_TIMEOUT.inWholeMilliseconds
            }
            contentType(ContentType.Application.Json)
            setBody(
                JsonObject(
                    mapOf(
                        "pages" to JsonPrimitive(pages),
                        "collections" to JsonPrimitive(collections),
                        "plots" to JsonPrimitive(plots),
                        "catalog" to JsonPrimitive(catalog),
                    ),
                ),
            )
        }
        val status = response.status.value
        val body = response.bodyAsText()
        if (status in 200..299 || status == 429) {
            return TrackRawAnswer(status, body, response.headers[HttpHeaders.RetryAfter])
        }
        val code = parseErrorCode(body)
        if (status == 404 && code != null) throw TrackNotFound(code)
        throw TrackFailed(status, code, response.headers[HttpHeaders.RetryAfter]?.trim()?.toLongOrNull())
    }

    suspend fun adminStatus(): String =
        call("admin/status", method = HttpMethod.Get, timeout = ADMIN_TIMEOUT) {}.bodyAsText()

    /**
     * For /health/ready: "ok" when Lantern Track accepts our secret, else why not.
     * Note: Yamtrack's `catalog/visible` without `?user=` answers HTTP 404 with
     * JSON `{"error":"unknown_user"}` once APP_API_SECRET is accepted; any other
     * 404, 400, 429, 3xx or 5xx is not healthy.
     */
    suspend fun readiness(): String = try {
        if (secret.isBlank()) {
            "no_secret_here"
        } else {
            val response = http.request("$api/catalog/visible") {
                header(HttpHeaders.Authorization, "Bearer $secret")
                timeout { requestTimeoutMillis = 5_000 }
            }
            val status = response.status.value
            val isJson = response.headers[HttpHeaders.ContentType].orEmpty().startsWith("application/json")
            val code = if (isJson) parseErrorCode(response.bodyAsText()) else null
            when {
                status in 200..299 -> "ok"
                status == 404 && code == "unknown_user" -> "ok"
                status == 401 || status == 403 -> "secret_mismatch"
                status == 404 && !isJson -> "secret_unset_on_lanterntrack"
                status == 429 -> "throttled"
                status >= 500 -> "error"
                else -> "error"
            }
        }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        "unreachable"
    }

    private fun parseErrorCode(body: String): String? = try {
        json.decodeFromString<ThError>(body).error
    } catch (_: Exception) {
        null
    }

    private suspend fun call(
        path: String,
        method: HttpMethod = HttpMethod.Get,
        timeout: Duration? = null,
        configure: HttpRequestBuilder.() -> Unit,
    ): HttpResponse {
        val profileId = currentCoroutineContext()[TrackCaller]?.profileId
        val response = http.request("$api/$path") {
            this.method = method
            header(HttpHeaders.Authorization, "Bearer $secret")
            // The stable Silo profile id: Lantern Track matches on it, `user` stays for older ones.
            profileId?.let { parameter(PROFILE_ID_PARAM, it) }
            timeout?.let { t -> timeout { requestTimeoutMillis = t.inWholeMilliseconds; socketTimeoutMillis = t.inWholeMilliseconds } }
            configure(this)
            // POST bodies name the user themselves (silo_username): the profile goes beside it.
            profileId?.let { withProfileInBody(it) }
        }
        val status = response.status.value
        if (status in 200..299) return response
        val code = try {
            parseErrorCode(response.bodyAsText())
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        val retryAfter = response.headers[HttpHeaders.RetryAfter]?.trim()?.toLongOrNull()
        if (status == 404 && code != null) throw TrackNotFound(code)
        throw TrackFailed(status, code, retryAfter)
    }

    /** A JsonObject body with `silo_username` gets `profile_id` injected directly without re-serializing typed DTOs. */
    private fun HttpRequestBuilder.withProfileInBody(profileId: String) {
        val current = body as? JsonObject ?: return
        if ("silo_username" !in current || PROFILE_ID_PARAM in current) return
        setBody(JsonObject(current + (PROFILE_ID_PARAM to JsonPrimitive(profileId))))
    }

    companion object {
        val PAGE_TIMEOUT = 75.seconds
        val SEARCH_TIMEOUT = 20.seconds
        val SUGGEST_TIMEOUT = 10.seconds
        val AI_LIST_TIMEOUT = 90.seconds
        val ADMIN_TIMEOUT = 120.seconds

        /** The query parameter every app-API call names the Silo profile in. */
        const val PROFILE_ID_PARAM = "profile_id"
    }
}

