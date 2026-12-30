package io.github.steffenbb.lanterntv.core.net

import io.github.steffenbb.lanterntv.api.model.ApiError
import io.github.steffenbb.lanterntv.api.model.AppFlags
import io.github.steffenbb.lanterntv.api.model.PartialPage
import io.github.steffenbb.lanterntv.api.model.AppRelease
import io.github.steffenbb.lanterntv.api.model.AppStartedRequest
import io.github.steffenbb.lanterntv.api.model.AppStartedResponse
import io.github.steffenbb.lanterntv.api.model.BrowsePage
import io.github.steffenbb.lanterntv.api.model.BrowseQuery
import io.github.steffenbb.lanterntv.api.model.EventsRequest
import io.github.steffenbb.lanterntv.api.model.FeedbackRequest
import io.github.steffenbb.lanterntv.api.model.Filter
import io.github.steffenbb.lanterntv.api.model.FollowRequest
import io.github.steffenbb.lanterntv.api.model.FollowState
import io.github.steffenbb.lanterntv.api.model.Genres
import io.github.steffenbb.lanterntv.api.model.Me
import io.github.steffenbb.lanterntv.api.model.Ok
import io.github.steffenbb.lanterntv.api.model.Page
import io.github.steffenbb.lanterntv.api.model.PersonPage
import io.github.steffenbb.lanterntv.api.model.SearchResults
import io.github.steffenbb.lanterntv.api.model.SeasonEpisodes
import io.github.steffenbb.lanterntv.api.model.Sort
import io.github.steffenbb.lanterntv.api.model.TitleDetail
import io.github.steffenbb.lanterntv.api.model.ContinueRemoveRequest
import io.github.steffenbb.lanterntv.api.model.CreateListRequest
import io.github.steffenbb.lanterntv.api.model.Friends
import io.github.steffenbb.lanterntv.api.model.ListItemRequest
import io.github.steffenbb.lanterntv.api.model.RecommendRequest
import io.github.steffenbb.lanterntv.api.model.TrackingState
import io.github.steffenbb.lanterntv.api.model.TrackingUpdate
import io.github.steffenbb.lanterntv.api.model.UserList
import io.github.steffenbb.lanterntv.api.model.UserLists
import io.github.steffenbb.lanterntv.api.model.Watched
import io.github.steffenbb.lanterntv.api.model.WatchedRequest
import io.github.steffenbb.lanterntv.api.model.Why
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import io.ktor.utils.io.readAvailable
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.ParametersBuilder
import io.ktor.http.URLBuilder
import io.ktor.http.appendPathSegments
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationException
import java.io.File
import java.io.IOException

/** A page as fetched: new content with its ETag, or the copy the app holds is still current. */
sealed interface PageFetch {
    /**
     * [json] is the answer as sent, kept on disk for the next start. [stale]:
     * lantern-tv-api built it from an older Lantern Track page (`X-Page-Stale`)
     * because Lantern Track failed; it is short-lived ([Page.ttlSeconds]).
     */
    data class Modified(
        val page: Page,
        val etag: String?,
        val json: String,
        val version: String? = null,
        val stale: Boolean = false,
    ) : PageFetch
    data object NotModified : PageFetch

    /**
     * 503 with `partial`: Lantern Track failed and lantern-tv-api had no
     * earlier page. [page] is what it had (continue watching), to show only
     * when the app has nothing; never kept as the page.
     */
    data class Partial(val page: Page?, val failure: ApiFailure) : PageFetch
}

/**
 * Typed calls for every lantern-tv-api route (see api/README.md). [client] must
 * carry [LanternAuthPlugin]; nothing here touches credentials.
 */
class LanternApi(
    private val client: HttpClient,
    baseUrl: String,
    /** Where answers are decoded: off the caller's thread (pages are big). */
    private val decodeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val base = baseUrl.trimEnd('/')

    /** `GET /v1/pages/{home|movie|tv|new}`, revalidated with [etag] when the app holds a copy. */
    suspend fun page(pageId: String, etag: String? = null): LanternResult<PageFetch> = call {
        val response = client.get(url("v1", "pages", pageId)) {
            etag?.let { header(HttpHeaders.IfNoneMatch, it) }
        }
        if (response.status == HttpStatusCode.NotModified) {
            LanternResult.Ok(PageFetch.NotModified)
        } else if (response.status == HttpStatusCode.ServiceUnavailable) {
            val text = response.bodyAsText()
            val failure = failureOf(response.status.value, text, response.headers[HttpHeaders.RetryAfter])
            val partial = runCatching { decodeOff(PartialPage.serializer(), text) }.getOrNull()
            if (partial != null && failure !is ApiFailure.Busy) {
                LanternResult.Ok(PageFetch.Partial(partial.partial, failure))
            } else {
                LanternResult.Err(failure)
            }
        } else {
            response.decode(Page.serializer()).map { (page, text) ->
                PageFetch.Modified(
                    page, response.headers[HttpHeaders.ETag], text, response.headers[PAGE_VERSION_HEADER],
                    stale = response.headers[PAGE_STALE_HEADER] == "1",
                )
            }
        }
    }

    /** `GET /v1/rows/{rowId}`: a row opened full screen, sorted, filtered and paged by the server. */
    suspend fun browse(rowId: String, page: String? = null, query: BrowseQuery = BrowseQuery()): LanternResult<BrowsePage> =
        get(BrowsePage.serializer(), url("v1", "rows", rowId) { browseParameters(page, query) })

    /**
     * `GET /v1/catalog/{type}`: the whole catalog of [type] ("movie" or "tv"),
     * with the same sort, filter and paging parameters as [browse].
     */
    suspend fun catalog(type: String, query: BrowseQuery = BrowseQuery()): LanternResult<BrowsePage> =
        get(BrowsePage.serializer(), url("v1", "catalog", type) { browseParameters(null, query) })

    /** `GET /v1/catalog/{type}/genres`: genre tiles and chips. */
    suspend fun genres(type: String): LanternResult<Genres> =
        get(Genres.serializer(), url("v1", "catalog", type, "genres"))

    /** `GET /v1/people/{id}`; [id] is TMDB's person id. */
    suspend fun person(id: String): LanternResult<PersonPage> =
        get(PersonPage.serializer(), url("v1", "people", id))

    /** `POST /v1/people/{id}/follow`: follow ([follow] true) or stop following a person in Lantern Track. */
    suspend fun follow(personId: String, follow: Boolean): LanternResult<FollowState> =
        post(
            FollowState.serializer(),
            url("v1", "people", personId, "follow"),
            LanternJson.json.encodeToString(FollowRequest.serializer(), FollowRequest(follow)),
        )

    suspend fun title(id: String): LanternResult<TitleDetail> =
        get(TitleDetail.serializer(), url("v1", "titles", id))

    suspend fun season(id: String, number: Int): LanternResult<SeasonEpisodes> =
        get(SeasonEpisodes.serializer(), url("v1", "titles", id, "seasons", number.toString()))

    /** `GET /v1/titles/{id}/why`; [ai] asks for the one written sentence too (slower). */
    suspend fun why(id: String, ai: Boolean = false): LanternResult<Why> =
        get(Why.serializer(), url("v1", "titles", id, "why") { if (ai) append("ai", "1") })

    suspend fun feedback(request: FeedbackRequest): LanternResult<Ok> =
        post(Ok.serializer(), url("v1", "feedback"), LanternJson.json.encodeToString(FeedbackRequest.serializer(), request))

    suspend fun events(request: EventsRequest): LanternResult<Ok> =
        post(Ok.serializer(), url("v1", "events"), LanternJson.json.encodeToString(EventsRequest.serializer(), request))

    suspend fun search(query: String): LanternResult<SearchResults> =
        get(SearchResults.serializer(), url("v1", "search") { append("q", query) })

    /** `GET /v1/search/suggest`: a few titles and people for what is typed so far. */
    suspend fun suggest(query: String): LanternResult<io.github.steffenbb.lanterntv.api.model.SearchSuggestions> =
        get(io.github.steffenbb.lanterntv.api.model.SearchSuggestions.serializer(), url("v1", "search", "suggest") { append("q", query) })

    /** `GET /v1/search/requestable`: unreleased & not-in-Silo TMDB titles as request cards. */
    suspend fun searchRequestable(query: String): LanternResult<SearchResults> =
        get(SearchResults.serializer(), url("v1", "search", "requestable") { append("q", query) })

    /** `GET /v1/mood`; [type] is "movie" or "tv", or null for both. */
    suspend fun mood(query: String, type: String? = null): LanternResult<SearchResults> =
        get(SearchResults.serializer(), url("v1", "mood") {
            append("q", query)
            type?.let { append("type", it) }
        })

    suspend fun me(): LanternResult<Me> = get(Me.serializer(), url("v1", "me"))

    // --- tracking (wave contract §7) ---

    /** `POST /v1/titles/{id}/tracking`: status, score, dates, notes; only what is sent changes. */
    suspend fun tracking(id: String, update: TrackingUpdate): LanternResult<TrackingState> =
        post(TrackingState.serializer(), url("v1", "titles", id, "tracking"), encode(TrackingUpdate.serializer(), update))

    /** `DELETE /v1/titles/{id}/tracking`: stop tracking the title. */
    suspend fun stopTracking(id: String): LanternResult<TrackingState> = call {
        client.delete(url("v1", "titles", id, "tracking")).decode(TrackingState.serializer()).map { it.first }
    }

    /** `POST /v1/titles/{id}/watched`: a film, an episode, a season or the whole series seen or unseen. */
    suspend fun watched(id: String, request: WatchedRequest): LanternResult<TrackingState> =
        post(TrackingState.serializer(), url("v1", "titles", id, "watched"), encode(WatchedRequest.serializer(), request))

    /** `POST /v1/continue/{id}/remove`: out of "Fortsæt med at se". */
    suspend fun removeFromContinue(id: String, request: ContinueRemoveRequest): LanternResult<Ok> =
        post(Ok.serializer(), url("v1", "continue", id, "remove"), encode(ContinueRemoveRequest.serializer(), request))

    /** `POST /v1/titles/{id}/recommend`: "Anbefal til en ven". */
    suspend fun recommend(id: String, request: RecommendRequest): LanternResult<Ok> =
        post(Ok.serializer(), url("v1", "titles", id, "recommend"), encode(RecommendRequest.serializer(), request))

    /** `GET /v1/friends`. */
    suspend fun friends(): LanternResult<Friends> = get(Friends.serializer(), url("v1", "friends"))

    /** `GET /v1/lists[?contains=<id>]`: the person's lists, each saying whether [contains] is on it. */
    suspend fun lists(contains: String? = null): LanternResult<UserLists> =
        get(UserLists.serializer(), url("v1", "lists") { contains?.let { append("contains", it) } })

    /** `POST /v1/lists`: a new list. */
    suspend fun createList(request: CreateListRequest): LanternResult<UserList> =
        post(UserList.serializer(), url("v1", "lists"), encode(CreateListRequest.serializer(), request))

    /** `POST /v1/lists/ai`: a new AI prompt-driven list. */
    suspend fun createAiList(request: io.github.steffenbb.lanterntv.api.model.CreateAiListRequest): LanternResult<UserList> =
        post(UserList.serializer(), url("v1", "lists", "ai"), encode(io.github.steffenbb.lanterntv.api.model.CreateAiListRequest.serializer(), request))

    /** `POST /v1/lists/{id}/refresh`: manually refresh an AI list. */
    suspend fun refreshAiList(listId: String): LanternResult<UserList> =
        post(UserList.serializer(), url("v1", "lists", listId, "refresh"), "{}")

    /** `POST /v1/lists/{id}/items`: add a title to a list or take it off. */
    suspend fun listItem(listId: String, request: ListItemRequest): LanternResult<Ok> =
        post(Ok.serializer(), url("v1", "lists", listId, "items"), encode(ListItemRequest.serializer(), request))

    /** `POST /v1/titles/{id}/follow`: reminders for a title that is coming. */
    suspend fun followTitle(id: String, follow: Boolean): LanternResult<FollowState> =
        post(FollowState.serializer(), url("v1", "titles", id, "follow"), encode(FollowRequest.serializer(), FollowRequest(follow)))

    /** `GET /v1/onboarding/taste`: well-known titles to rate quickly. */
    suspend fun tasteTest(): LanternResult<io.github.steffenbb.lanterntv.api.model.TasteTest> =
        get(io.github.steffenbb.lanterntv.api.model.TasteTest.serializer(), url("v1", "onboarding", "taste"))

    /** `POST /v1/onboarding/taste`: submit quick taste-test verdicts. */
    suspend fun tasteAnswers(answers: io.github.steffenbb.lanterntv.api.model.TasteAnswers): LanternResult<io.github.steffenbb.lanterntv.api.model.TasteResult> =
        post(
            io.github.steffenbb.lanterntv.api.model.TasteResult.serializer(),
            url("v1", "onboarding", "taste"),
            encode(io.github.steffenbb.lanterntv.api.model.TasteAnswers.serializer(), answers),
        )

    // --- app updates (docs/lantern/releases.md) ---

    /**
     * `GET /v1/app/{platform}/latest?abi=&current=`: the newest build for this
     * device, or null (204) when [current] is already that new.
     */
    suspend fun latestRelease(platform: String, abi: String, current: Long): LanternResult<AppRelease?> = call {
        val response = client.get(url("v1", "app", platform, "latest") {
            append("abi", abi)
            append("current", current.toString())
        })
        if (response.status == HttpStatusCode.NoContent) {
            LanternResult.Ok(null)
        } else {
            response.decode(AppRelease.serializer()).map { it.first }
        }
    }

    /** `GET /v1/app/flags`: the server's switches for this app (an older server: all off). */
    suspend fun flags(): LanternResult<AppFlags> = get(AppFlags.serializer(), url("v1", "app", "flags"))

    /** `POST /v1/app/diag`: a batch of diagnostic lines (see HygDiag). */
    suspend fun sendDiag(lines: String): Boolean = runCatching {
        client.post(url("v1", "app", "diag")) {
            header(io.ktor.http.HttpHeaders.ContentType, "text/plain; charset=utf-8")
            setBody(lines)
        }.status.value in 200..299
    }.getOrDefault(false)

    /** `POST /v1/app/crash`: one crash report; the HTTP status (0 when it did not get through). */
    suspend fun sendCrash(report: io.github.steffenbb.lanterntv.api.model.CrashReport): Int = runCatching {
        client.post(url("v1", "app", "crash")) {
            header(io.ktor.http.HttpHeaders.ContentType, "application/json")
            setBody(encode(io.github.steffenbb.lanterntv.api.model.CrashReport.serializer(), report))
        }.status.value
    }.getOrDefault(0)

    /**
     * `POST /v1/app/started`: this build started and drew Hjem, so
     * lantern-tv-api counts it as good (docs/lantern/releases.md).
     */
    suspend fun reportStarted(platform: String, abi: String, versionCode: Int): LanternResult<AppStartedResponse> =
        post(
            AppStartedResponse.serializer(),
            url("v1", "app", "started"),
            encode(AppStartedRequest.serializer(), AppStartedRequest(platform, abi, versionCode)),
        )

    /**
     * Downloads the APK at [path] (an [AppRelease.url] on this server) to
     * [target], telling [onProgress] the bytes so far and the total (-1 when
     * unknown). No overall timeout: a TV on slow Wi-Fi may need minutes;
     * a stalled connection still ends after a minute.
     */
    suspend fun downloadRelease(path: String, target: File, onProgress: (Long, Long) -> Unit): LanternResult<Long> = call {
        val address = releaseUrl(path) ?: return@call LanternResult.Err(ApiFailure.Server(400, "bad_url"))
        client.prepareGet(address) {
            timeout {
                requestTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS
                socketTimeoutMillis = 60_000
            }
        }.execute { response ->
            if (!response.status.isSuccess()) {
                return@execute LanternResult.Err(failureOf(response.status.value, response.bodyAsText(), null))
            }
            val total = response.contentLength() ?: -1L
            val channel = response.bodyAsChannel()
            var done = 0L
            target.parentFile?.mkdirs()
            target.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = channel.readAvailable(buffer, 0, buffer.size)
                    if (read < 0) break
                    if (read == 0) continue
                    out.write(buffer, 0, read)
                    done += read
                    onProgress(done, total)
                }
            }
            if (total > 0 && done < total) {
                target.delete()
                return@execute LanternResult.Err(ApiFailure.Network(IOException("Truncated download: $done < $total")))
            }
            LanternResult.Ok(done)
        }
    }

    /** [path] on this server; an absolute address only when it is this server's too (the request carries the sign-in). */
    internal fun releaseUrl(path: String): String? = when {
        path.startsWith("/") && !path.startsWith("//") -> base + path
        path == base || path.startsWith("$base/") -> path
        else -> null
    }

    private fun <T> encode(serializer: kotlinx.serialization.SerializationStrategy<T>, value: T): String =
        LanternJson.json.encodeToString(serializer, value)

    // --- plumbing ---

    internal fun url(vararg segments: String, query: ParametersBuilder.() -> Unit = {}): String =
        URLBuilder(base).apply {
            appendPathSegments(*segments)
            parameters.query()
        }.buildString()

    internal suspend fun <T> get(deserializer: DeserializationStrategy<T>, url: String): LanternResult<T> = call {
        client.get(url).decode(deserializer).map { it.first }
    }

    internal suspend fun <T> post(deserializer: DeserializationStrategy<T>, url: String, body: String): LanternResult<T> = call {
        client.post(url) { jsonBody(body) }.decode(deserializer).map { it.first }
    }

    internal suspend fun <T> delete(deserializer: DeserializationStrategy<T>, url: String): LanternResult<T> = call {
        client.delete(url).decode(deserializer).map { it.first }
    }

    internal fun <T> json(serializer: kotlinx.serialization.SerializationStrategy<T>, value: T): String = encode(serializer, value)

    private fun HttpRequestBuilder.jsonBody(body: String) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }

    private suspend inline fun <T> call(block: () -> LanternResult<T>): LanternResult<T> = try {
        block()
    } catch (e: CancellationException) {
        // Ours: pass it on. A timeout inside the engine can look the same.
        currentCoroutineContext().ensureActive()
        LanternResult.Err(ApiFailure.Network(e))
    } catch (e: LanternApiException) {
        LanternResult.Err(e.failure)
    } catch (e: IOException) {
        LanternResult.Err(ApiFailure.Network(e))
    } catch (e: SerializationException) {
        LanternResult.Err(ApiFailure.Server(200, "bad_response"))
    } catch (e: IllegalArgumentException) {
        LanternResult.Err(ApiFailure.Server(200, "bad_response"))
    }

    private suspend fun <T> HttpResponse.decode(deserializer: DeserializationStrategy<T>): LanternResult<Pair<T, String>> {
        val text = bodyAsText()
        if (!status.isSuccess()) return LanternResult.Err(failureOf(status.value, text, headers[HttpHeaders.RetryAfter]))
        return LanternResult.Ok(decodeOff(deserializer, text) to text)
    }

    /** Decodes [text] on [decodeDispatcher], not on the caller's (often the main) thread. */
    private suspend fun <T> decodeOff(deserializer: DeserializationStrategy<T>, text: String): T =
        withContext(decodeDispatcher) { LanternJson.decode(deserializer, text) }

    companion object {
        /** The page's version (wave contract §4), the same value `GET /v1/pages/{id}/version` answers. */
        const val PAGE_VERSION_HEADER = "X-Page-Version"

        /** "1" on a page built from an older Lantern Track page. */
        const val PAGE_STALE_HEADER = "X-Page-Stale"

        /** An error answer (`{"error": "<code>"}`) as an [ApiFailure]. */
        fun failureOf(status: Int, body: String?, retryAfter: String?): ApiFailure {
            val code = body?.let { runCatching { LanternJson.json.decodeFromString(ApiError.serializer(), it).error }.getOrNull() }
            return when {
                status == 401 -> ApiFailure.Unauthorized
                status == 404 -> ApiFailure.NotFound(code ?: "not_found")
                status == 429 || (status == 503 && (code == null || code == "silo_busy")) ->
                    ApiFailure.Busy(retryAfter?.trim()?.toLongOrNull())
                else -> ApiFailure.Server(status, code)
            }
        }

        /** The browse query string exactly as lantern-tv-api reads it (BrowseParams on the server). */
        fun ParametersBuilder.browseParameters(page: String?, query: BrowseQuery) {
            page?.let { append("page", it) }
            if (query.sort != Sort.RECOMMENDED) append("sort", query.sort.wireName())
            filterParameters(query.filter)
            query.cursor?.let { append("cursor", it) }
            append("limit", query.limit.toString())
        }

        fun ParametersBuilder.filterParameters(filter: Filter) {
            fun list(name: String, values: Collection<String>) {
                if (values.isNotEmpty()) append(name, values.sorted().joinToString(","))
            }
            list("kinds", filter.kinds.map { it.wireName() })
            list("genres", filter.genres)
            filter.yearFrom?.let { append("yearFrom", it.toString()) }
            filter.yearTo?.let { append("yearTo", it.toString()) }
            filter.runtimeMinMinutes?.let { append("runtimeMin", it.toString()) }
            filter.runtimeMaxMinutes?.let { append("runtimeMax", it.toString()) }
            list("languages", filter.languages)
            list("countries", filter.countries)
            filter.maxAgeRating?.let { append("maxAgeRating", it) }
            filter.minRating?.let { append("minRating", plainNumber(it)) }
            if (filter.watched != Watched.ANY) append("watched", filter.watched.wireName())
            filter.onMyList?.let { append("onMyList", it.toString()) }
            list("quality", filter.quality)
            filter.friendsSeen?.let { append("friendsSeen", it.toString()) }
        }

        private fun plainNumber(value: Float): String =
            if (value % 1f == 0f) value.toInt().toString() else value.toString()
    }
}
