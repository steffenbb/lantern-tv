package io.github.steffenbb.lanterntv.api.routes

import io.github.steffenbb.lanterntv.api.ResponseJson
import io.github.steffenbb.lanterntv.api.model.PartialPage
import io.github.steffenbb.lanterntv.api.service.PageAnswer
import io.github.steffenbb.lanterntv.api.service.PageUnavailable
import io.github.steffenbb.lanterntv.api.BuildInfo
import io.github.steffenbb.lanterntv.api.auth.ApiProblem
import io.github.steffenbb.lanterntv.api.model.BrowsePage
import io.github.steffenbb.lanterntv.api.model.ContinueRemoveRequest
import io.github.steffenbb.lanterntv.api.model.CollaboratorRequest
import io.github.steffenbb.lanterntv.api.model.CreateListRequest
import io.github.steffenbb.lanterntv.api.model.FriendAnswer
import io.github.steffenbb.lanterntv.api.model.FriendRequestCreate
import io.github.steffenbb.lanterntv.api.model.MoveListItemRequest
import io.github.steffenbb.lanterntv.api.model.RecommendationAction
import io.github.steffenbb.lanterntv.api.model.UpdateListRequest
import io.github.steffenbb.lanterntv.api.model.ListItemRequest
import io.github.steffenbb.lanterntv.api.model.RecommendRequest
import io.github.steffenbb.lanterntv.api.model.TasteAnswers
import io.github.steffenbb.lanterntv.api.model.TrackingUpdate
import io.github.steffenbb.lanterntv.api.model.WatchedRequest
import io.github.steffenbb.lanterntv.api.model.EventsRequest
import io.github.steffenbb.lanterntv.api.model.FeedbackRequest
import io.github.steffenbb.lanterntv.api.model.FollowRequest
import io.github.steffenbb.lanterntv.api.model.Health
import io.github.steffenbb.lanterntv.api.model.Ok
import io.github.steffenbb.lanterntv.api.model.Page
import io.github.steffenbb.lanterntv.api.model.Readiness
import io.github.steffenbb.lanterntv.api.service.BrowseService
import io.github.steffenbb.lanterntv.api.service.CatalogService
import io.github.steffenbb.lanterntv.api.service.PageService
import io.github.steffenbb.lanterntv.api.service.Services
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.receive
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

fun Route.healthRoutes(services: Services) {
    get("/health/live") {
        call.respond(Health(status = "ok", version = BuildInfo.version))
    }
    get("/health/ready") {
        val checks = services.ready()
        val ok = checks.values.all { it == "ok" }
        val publicChecks = checks.mapValues { (name, state) ->
            if (state == "ok") "ok" else {
                call.application.environment.log.warn("Readiness check {} not ok: {}", name, state)
                "unavailable"
            }
        }
        call.response.header(HttpHeaders.CacheControl, "no-store")
        call.respond(
            if (ok) HttpStatusCode.OK else HttpStatusCode.ServiceUnavailable,
            Readiness(status = if (ok) "ok" else "degraded", version = BuildInfo.version, checks = publicChecks),
        )
    }
}

fun Route.v1Routes(services: Services) = route("/v1") {
    suspend fun ApplicationCall.identity() = services.identities.resolve(this)

    get("/pages/{page}") {
        val page = call.parameters["page"].orEmpty()
        if (page !in PageService.PAGES) throw ApiProblem(404, "unknown_page")
        val identity = call.identity()
        // The version the app may poll on resume (GET /v1/pages/{page}/version), asked alongside
        val (answer, version) = try {
            coroutineScope {
                val version = async { services.wave.pageVersionOrNull(identity, page, services.epoch(identity)) }
                services.pages.answer(identity, page, ::encodePage) to version.await()
            }
        } catch (e: PageUnavailable) {
            // Lantern Track is down and no earlier page is held: not a page to keep, but what there is.
            call.response.header(HttpHeaders.RetryAfter, PageService.STALE_TTL_SECONDS.toString())
            call.response.header(HttpHeaders.CacheControl, "no-store")
            call.respond(HttpStatusCode.ServiceUnavailable, PartialPage(error = "upstream_unavailable", partial = e.partial))
            return@get
        }
        version?.let { call.response.header("X-Page-Version", it.version) }
        if (answer.stale) call.response.header(PAGE_STALE_HEADER, "1")
        call.respondWithEtag(
            answer.json,
            etag = answer.etag,
            maxAgeSeconds = if (answer.stale) 0 else 30,
            noStore = answer.stale,
        )
    }

    get("/pages/{page}/version") {
        val page = call.parameters["page"].orEmpty()
        if (page !in PageService.PAGES) throw ApiProblem(404, "unknown_page")
        val identity = call.identity()
        call.respond(services.wave.pageVersion(identity, page, services.epoch(identity)))
    }

    get("/collections/{id}") {
        val id = call.parameters["id"].orEmpty().trim()
        if (id.isEmpty() || !id.all { it.isDigit() }) throw ApiProblem(404, "unknown_collection")
        val current = call.request.queryParameters["current"]?.trim()?.ifEmpty { null }?.take(100)
        val result = services.wave.collection(call.identity(), id, current)
        call.response.header(HttpHeaders.CacheControl, "private, max-age=120, stale-while-revalidate=300")
        call.response.header(HttpHeaders.Vary, USER_VARY)
        call.respond(result)
    }

    get("/brands") {
        val type = call.request.queryParameters["type"]?.trim()?.ifEmpty { null } ?: "movie"
        if (type !in CatalogService.TYPES) throw ApiProblem(404, "unknown_type")
        val result = services.wave.brands(call.identity(), type)
        call.response.header(HttpHeaders.CacheControl, "private, max-age=120, stale-while-revalidate=300")
        call.response.header(HttpHeaders.Vary, USER_VARY)
        call.respond(result)
    }

    get("/brands/{id}") {
        val id = call.parameters["id"].orEmpty().trim()
        if (!BRAND_ID.matches(id)) throw ApiProblem(404, "unknown_brand")
        val result = services.wave.brand(call.identity(), id)
        call.response.header(HttpHeaders.CacheControl, "private, max-age=120, stale-while-revalidate=300")
        call.response.header(HttpHeaders.Vary, USER_VARY)
        call.respond(result)
    }

    post("/titles/{id}/tracking") {
        val id = call.safeId()
        val identity = call.identity()
        val body = call.receive<TrackingUpdate>()
        body.score?.let { if (!it.isFinite() || it < 0f || it > 10f) throw ApiProblem(400, "bad_value") }
        call.respond(services.wave.tracking(identity, id, body))
    }

    delete("/titles/{id}/tracking") {
        val id = call.safeId()
        call.respond(services.wave.tracking(call.identity(), id, null, delete = true))
    }

    post("/titles/{id}/watched") {
        val id = call.safeId()
        val identity = call.identity()
        val body = call.receive<WatchedRequest>()
        if (body.episode != null && body.season == null) throw ApiProblem(400, "bad_value")
        call.respond(services.wave.watched(identity, id, body))
    }

    post("/titles/{id}/follow") {
        val id = call.safeId()
        val identity = call.identity()
        val body = call.receive<FollowRequest>()
        call.respond(services.wave.followTitle(identity, id, body.follow))
    }

    post("/titles/{id}/recommend") {
        val id = call.safeId()
        val identity = call.identity()
        val body = call.receive<RecommendRequest>()
        services.wave.recommend(identity, id, body)
        call.respond(Ok())
    }

    post("/continue/{id}/remove") {
        val id = call.safeId()
        val identity = call.identity()
        val body = try {
            call.receive<ContinueRemoveRequest>()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            ContinueRemoveRequest()
        }
        services.wave.removeFromContinue(identity, id, body)
        call.respond(Ok())
    }

    get("/friends") {
        call.respond(services.wave.friends(call.identity()))
    }

    get("/lists") {
        val contains = call.request.queryParameters["contains"]?.trim()?.ifEmpty { null }?.take(100)
        call.respond(services.wave.lists(call.identity(), contains))
    }

    post("/lists") {
        val identity = call.identity()
        val body = call.receive<CreateListRequest>()
        call.respond(services.wave.createList(identity, body))
    }

    post("/lists/ai") {
        val identity = call.identity()
        val body = call.receive<io.github.steffenbb.lanterntv.api.model.CreateAiListRequest>()
        call.respond(services.social.createAiList(identity, body))
    }

    post("/lists/{id}/refresh") {
        val id = call.listId()
        call.respond(services.social.refreshAiList(call.identity(), id))
    }

    get("/lists/{id}") {
        val id = call.parameters["id"].orEmpty().trim()
        if (!LIST_ID.matches(id)) throw ApiProblem(404, "unknown_list")
        val params = call.request.queryParameters
        val limit = BrowseParams.limit(params, BrowseService.DEFAULT_LIMIT)
        call.respond(services.wave.listItems(call.identity(), id, params["cursor"], limit))
    }

    post("/lists/{id}/items") {
        val id = call.parameters["id"].orEmpty().trim()
        if (!LIST_ID.matches(id)) throw ApiProblem(404, "unknown_list")
        val identity = call.identity()
        val body = call.receive<ListItemRequest>()
        if (body.contentId.isBlank()) throw ApiProblem(400, "missing_content_id")
        services.wave.listItem(identity, id, body)
        call.respond(Ok())
    }

    // The list editor and the friends hub (SocialService) ------------------------------

    get("/lists/{id}/info") {
        val id = call.listId()
        call.respond(services.social.listInfo(call.identity(), id))
    }

    post("/lists/{id}") {
        val id = call.listId()
        val identity = call.identity()
        call.respond(services.social.updateList(identity, id, call.receive<UpdateListRequest>()))
    }

    delete("/lists/{id}") {
        val id = call.listId()
        services.social.deleteList(call.identity(), id)
        call.respond(Ok())
    }

    post("/lists/{id}/leave") {
        val id = call.listId()
        services.social.leaveList(call.identity(), id)
        call.respond(Ok())
    }

    post("/lists/{id}/move") {
        val id = call.listId()
        val identity = call.identity()
        services.social.moveItem(identity, id, call.receive<MoveListItemRequest>())
        call.respond(Ok())
    }

    post("/lists/{id}/collaborators") {
        val id = call.listId()
        val identity = call.identity()
        call.respond(services.social.collaborator(identity, id, call.receive<CollaboratorRequest>()))
    }

    get("/friends/hub") {
        call.respond(services.social.hub(call.identity()))
    }

    get("/friends/u/{username}") {
        val name = call.username()
        call.respond(services.social.friend(call.identity(), name))
    }

    post("/friends/u/{username}/remove") {
        val name = call.username()
        services.social.unfriend(call.identity(), name)
        call.respond(Ok())
    }

    post("/friends/requests") {
        val identity = call.identity()
        val body = call.receive<FriendRequestCreate>()
        val target = validatePathSegment(body.username)
        if (!USERNAME.matches(target)) throw ApiProblem(400, "bad_value")
        call.respond(services.social.askFriend(identity, target))
    }

    post("/friends/requests/{id}") {
        val id = call.parameters["id"].orEmpty()
        if (!NUMBER_ID.matches(id)) throw ApiProblem(404, "unknown_request")
        val identity = call.identity()
        call.respond(services.social.answer(identity, id, call.receive<FriendAnswer>().accept))
    }

    get("/users/search") {
        val q = call.request.queryParameters["q"].orEmpty()
        call.respond(services.social.people(call.identity(), q))
    }

    post("/recommendations/{id}") {
        val id = call.parameters["id"].orEmpty()
        if (!NUMBER_ID.matches(id)) throw ApiProblem(404, "unknown_recommendation")
        val identity = call.identity()
        services.social.recommendation(identity, id, call.receive<RecommendationAction>())
        call.respond(Ok())
    }

    get("/calendar") {
        val days = call.request.queryParameters["days"]?.toIntOrNull() ?: 30
        val daysBack = call.request.queryParameters["daysBack"]?.toIntOrNull() ?: 0
        call.respond(services.wave.calendar(call.identity(), days, daysBack))
    }

    get("/stats") {
        val range = call.request.queryParameters["range"] ?: "year"
        if (range !in setOf("year", "month", "all")) throw ApiProblem(400, "bad_value")
        call.respond(services.wave.stats(call.identity(), range))
    }

    get("/diary") {
        val params = call.request.queryParameters
        call.respond(services.wave.diary(call.identity(), params["cursor"], BrowseParams.limit(params, 30)))
    }

    get("/wrapped") {
        val year = call.request.queryParameters["year"]?.trim()?.ifEmpty { null }?.let {
            it.toIntOrNull()?.takeIf { y -> y in 2000..2100 } ?: throw ApiProblem(400, "bad_value")
        }
        call.respond(services.wave.wrapped(call.identity(), year))
    }

    get("/onboarding/taste") {
        call.respond(services.wave.tasteTest(call.identity()))
    }

    post("/onboarding/taste") {
        val identity = call.identity()
        val body = call.receive<TasteAnswers>()
        call.respond(services.wave.tasteAnswers(identity, body))
    }

    get("/titles/{id}/recap") {
        val id = call.safeId()
        val params = call.request.queryParameters
        val season = params["season"]?.toIntOrNull()?.takeIf { it >= 1 } ?: throw ApiProblem(400, "bad_season")
        val upto = params["upto"]?.toIntOrNull()?.takeIf { it >= 1 } ?: throw ApiProblem(400, "bad_value")
        call.respond(services.wave.recap(call.identity(), id, season, upto))
    }

    get("/surprise") {
        val params = call.request.queryParameters
        val type = params["type"]?.takeIf { it == "movie" || it == "tv" }
        val most = params["maxMinutes"]?.toIntOrNull()?.takeIf { it > 0 }
        call.respond(services.wave.surprise(call.identity(), type, most))
    }

    get("/rows/{rowId}") {
        val rowId = call.safeId("rowId")
        val params = call.request.queryParameters
        val sort = BrowseParams.sort(params)
        val filter = BrowseParams.filter(params)
        val limit = BrowseParams.limit(params, BrowseService.DEFAULT_LIMIT)
        val page = params["page"]?.trim()?.ifEmpty { null }
        if (page != null && page !in PageService.PAGES) throw ApiProblem(404, "unknown_page")
        val identity = call.identity()
        if (rowId.startsWith("list:")) {
            val listId = rowId.removePrefix("list:")
            if (!LIST_ID.matches(listId)) throw ApiProblem(404, "unknown_list")
            call.respond(services.wave.listItems(identity, listId, params["cursor"], limit))
            return@get
        }
        val found: BrowsePage = services.browse.browse(identity, rowId, page, sort, filter, params["cursor"], limit)
        call.respond(found)
    }

    get("/catalog/{type}") {
        val type = call.parameters["type"].orEmpty()
        if (type !in CatalogService.TYPES) throw ApiProblem(404, "unknown_type")
        val params = call.request.queryParameters
        val sort = BrowseParams.sort(params)
        val filter = BrowseParams.filter(params)
        val limit = BrowseParams.limit(params, CatalogService.DEFAULT_LIMIT)
        val identity = call.identity()
        val found = services.catalog.catalog(identity, type, sort, filter, params["cursor"], limit)
        call.respondWithEtag(ResponseJson.encodeToString(BrowsePage.serializer(), found))
    }

    get("/catalog/{type}/genres") {
        val type = call.parameters["type"].orEmpty()
        if (type !in CatalogService.TYPES) throw ApiProblem(404, "unknown_type")
        call.respond(services.catalog.genres(call.identity(), type))
    }

    get("/people/{id}") {
        val id = call.parameters["id"].orEmpty().trim()
        if (id.isEmpty() || !id.all { it.isDigit() }) throw ApiProblem(404, "unknown_person")
        val limit = BrowseParams.limit(call.request.queryParameters, CatalogService.PERSON_ITEMS)
        val result = services.catalog.person(call.identity(), id, limit)
        call.response.header(HttpHeaders.CacheControl, "private, max-age=120, stale-while-revalidate=300")
        call.response.header(HttpHeaders.Vary, USER_VARY)
        call.respond(result)
    }

    post("/people/{id}/follow") {
        val id = call.parameters["id"].orEmpty().trim()
        if (id.isEmpty() || !id.all { it.isDigit() }) throw ApiProblem(404, "unknown_person")
        val identity = call.identity()
        val body = call.receive<FollowRequest>()
        call.respond(services.catalog.follow(identity, id, body.follow))
    }

    get("/titles/{id}") {
        val id = call.safeId()
        val result = services.titles.title(call.identity(), id)
        call.response.header(HttpHeaders.CacheControl, "private, max-age=60, stale-while-revalidate=300")
        call.response.header(HttpHeaders.Vary, USER_VARY)
        call.respond(result)
    }

    get("/titles/{id}/seasons/{n}") {
        val id = call.safeId()
        val number = call.parameters["n"]?.toIntOrNull()?.takeIf { it >= 0 } ?: throw ApiProblem(400, "bad_season")
        call.respond(services.titles.season(call.identity(), id, number))
    }

    get("/titles/{id}/why") {
        val id = call.safeId()
        val ai = call.request.queryParameters["ai"] in setOf("1", "true", "yes")
        call.respond(services.titles.why(call.identity(), id, ai))
    }

    post("/feedback") {
        val identity = call.identity()
        val body = call.receive<FeedbackRequest>()
        services.feedback(identity, body)
        call.respond(Ok())
    }

    post("/events") {
        val identity = call.identity()
        val body = call.receive<EventsRequest>()
        services.events(identity, body)
        call.respond(HttpStatusCode.Accepted, Ok())
    }

    // Suggestions as the person types; fewer than 2 letters suggest nothing.
    get("/search/suggest") {
        val query = call.request.queryParameters["q"]?.trim().orEmpty()
        val result = services.suggest(call.identity(), query.take(100))
        call.response.header(HttpHeaders.CacheControl, "private, max-age=120, stale-while-revalidate=300")
        call.response.header(HttpHeaders.Vary, USER_VARY)
        call.respond(result)
    }

    get("/search/requestable") {
        val query = call.request.queryParameters["q"]?.trim().orEmpty()
        val result = services.searchRequestable(call.identity(), query.take(100))
        call.response.header(HttpHeaders.CacheControl, "private, max-age=300, stale-while-revalidate=600")
        call.response.header(HttpHeaders.Vary, USER_VARY)
        call.respond(result)
    }

    get("/search") {
        val query = call.request.queryParameters["q"]?.trim().orEmpty()
        if (query.isEmpty()) throw ApiProblem(400, "missing_query")
        call.respond(services.search(call.identity(), query.take(200)))
    }

    get("/mood") {
        val query = call.request.queryParameters["q"]?.trim().orEmpty()
        if (query.isEmpty()) throw ApiProblem(400, "missing_query")
        val type = call.request.queryParameters["type"]?.takeIf { it == "movie" || it == "tv" }
        call.respond(services.mood(call.identity(), query.take(300), type))
    }

    get("/me") {
        call.respond(services.me(call.identity()))
    }
}

/** Set ("1") on a page built from an older Lantern Track page, because Lantern Track failed. */
const val PAGE_STALE_HEADER = "X-Page-Stale"

private const val USER_VARY = "Authorization, X-Profile-Id, X-Profile-Token, X-Client-Family, Accept-Language"

private fun encodePage(page: Page): String = ResponseJson.encodeToString(Page.serializer(), page)

private val BRAND_ID = Regex("(company|network)-[0-9]{1,12}")
private val NUMBER_ID = Regex("[0-9]{1,12}")
/** Django's usernames: letters, digits and @ . + - _. */
private val USERNAME = Regex("[\\p{L}\\p{N}_.@+-]{1,150}")

internal fun validatePathSegment(raw: String): String {
    val value = raw.trim()
    if (value.isEmpty() || value == "." || value == ".." || ".." in value || '/' in value || '\\' in value || '\u0000' in value) {
        throw ApiProblem(400, "bad_value")
    }
    return value
}

internal fun ApplicationCall.safeId(name: String = "id"): String =
    validatePathSegment(parameters[name].orEmpty())

private fun ApplicationCall.listId(): String {
    val id = parameters["id"].orEmpty().trim()
    if (!LIST_ID.matches(id)) throw ApiProblem(404, "unknown_list")
    return id
}

private fun ApplicationCall.username(): String {
    val name = validatePathSegment(parameters["username"].orEmpty())
    if (!USERNAME.matches(name)) throw ApiProblem(404, "unknown_friend")
    return name
}
private val LIST_ID = Regex("[0-9]{1,12}|smart-[a-z]{1,20}")

/**
 * Answers [json] with a strong ETag (its hash) and a short private cache
 * life (or `no-store` when [noStore] is true, e.g. stale fallback pages);
 * an If-None-Match that names the ETag gets 304 and no body.
 */
suspend fun ApplicationCall.respondWithEtag(
    json: String,
    etag: String = PageAnswer.etagOf(json),
    maxAgeSeconds: Int = 30,
    noStore: Boolean = false,
) {
    response.header(HttpHeaders.ETag, etag)
    response.header(HttpHeaders.CacheControl, if (noStore) "no-store" else "private, max-age=$maxAgeSeconds")
    response.header(HttpHeaders.Vary, USER_VARY)
    val asked = request.headers.getAll(HttpHeaders.IfNoneMatch).orEmpty()
        .flatMap { it.split(',') }
        .map { it.trim().removePrefix("W/") }
    if (etag in asked || "*" in asked) {
        respond(HttpStatusCode.NotModified)
    } else {
        respondText(json, ContentType.Application.Json)
    }
}

