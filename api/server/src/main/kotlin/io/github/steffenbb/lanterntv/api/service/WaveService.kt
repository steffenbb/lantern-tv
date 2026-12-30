package io.github.steffenbb.lanterntv.api.service

import com.github.benmanes.caffeine.cache.Ticker
import io.github.steffenbb.lanterntv.api.auth.ApiProblem
import io.github.steffenbb.lanterntv.api.auth.Identity
import io.github.steffenbb.lanterntv.api.cache.TtlCache
import io.github.steffenbb.lanterntv.api.mapping.Audience
import io.github.steffenbb.lanterntv.api.mapping.Cards
import io.github.steffenbb.lanterntv.api.mapping.Collections
import io.github.steffenbb.lanterntv.api.mapping.Images
import io.github.steffenbb.lanterntv.api.mapping.Tracking
import io.github.steffenbb.lanterntv.api.mapping.wire
import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.Diary
import io.github.steffenbb.lanterntv.api.model.DiaryEntry
import io.github.steffenbb.lanterntv.api.model.Recap
import io.github.steffenbb.lanterntv.api.model.Stats
import io.github.steffenbb.lanterntv.api.model.TasteAnswers
import io.github.steffenbb.lanterntv.api.model.TasteResult
import io.github.steffenbb.lanterntv.api.model.TasteTest
import io.github.steffenbb.lanterntv.api.model.Wrapped
import io.github.steffenbb.lanterntv.api.model.WrappedSlide
import io.github.steffenbb.lanterntv.api.lanterntrack.ThDiary
import io.github.steffenbb.lanterntv.api.lanterntrack.ThRecap
import io.github.steffenbb.lanterntv.api.lanterntrack.ThStats
import io.github.steffenbb.lanterntv.api.lanterntrack.ThTaste
import io.github.steffenbb.lanterntv.api.lanterntrack.ThTasteResult
import io.github.steffenbb.lanterntv.api.lanterntrack.ThWrapped
import io.github.steffenbb.lanterntv.api.model.Artwork
import io.github.steffenbb.lanterntv.api.model.Brand
import io.github.steffenbb.lanterntv.api.model.BrandPage
import io.github.steffenbb.lanterntv.api.model.BrandsResponse
import io.github.steffenbb.lanterntv.api.model.BrowsePage
import io.github.steffenbb.lanterntv.api.model.Calendar
import io.github.steffenbb.lanterntv.api.model.CalendarDay
import io.github.steffenbb.lanterntv.api.model.CalendarEntry
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.CollectionRef
import io.github.steffenbb.lanterntv.api.model.ContinueRemoveRequest
import io.github.steffenbb.lanterntv.api.model.CreateListRequest
import io.github.steffenbb.lanterntv.api.model.FollowState
import io.github.steffenbb.lanterntv.api.model.FriendRef
import io.github.steffenbb.lanterntv.api.model.Friends
import io.github.steffenbb.lanterntv.api.model.Hero
import io.github.steffenbb.lanterntv.api.model.ListItemRequest
import io.github.steffenbb.lanterntv.api.model.Page
import io.github.steffenbb.lanterntv.api.model.PageVersion
import io.github.steffenbb.lanterntv.api.model.RecommendRequest
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.SearchResults
import io.github.steffenbb.lanterntv.api.model.Sort
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.api.model.SurprisePick
import io.github.steffenbb.lanterntv.api.model.TrackingState
import io.github.steffenbb.lanterntv.api.model.TrackingUpdate
import io.github.steffenbb.lanterntv.api.model.UserList
import io.github.steffenbb.lanterntv.api.model.UserLists
import io.github.steffenbb.lanterntv.api.model.WatchedRequest
import io.github.steffenbb.lanterntv.api.silo.SiloClient
import io.github.steffenbb.lanterntv.api.silo.SiloForbidden
import io.github.steffenbb.lanterntv.api.silo.SiloNotFound
import io.github.steffenbb.lanterntv.api.silo.SiloUnauthorized
import io.github.steffenbb.lanterntv.api.lanterntrack.ThBrandPage
import io.github.steffenbb.lanterntv.api.lanterntrack.ThBrands
import io.github.steffenbb.lanterntv.api.lanterntrack.ThPageVersion
import kotlin.time.Duration.Companion.seconds
import io.github.steffenbb.lanterntv.api.lanterntrack.ThCalendar
import io.github.steffenbb.lanterntv.api.lanterntrack.ThCalendarEntry
import io.github.steffenbb.lanterntv.api.lanterntrack.ThCard
import io.github.steffenbb.lanterntv.api.lanterntrack.ThFriends
import io.github.steffenbb.lanterntv.api.lanterntrack.ThList
import io.github.steffenbb.lanterntv.api.lanterntrack.ThListRow
import io.github.steffenbb.lanterntv.api.lanterntrack.ThLists
import io.github.steffenbb.lanterntv.api.lanterntrack.ThOk
import io.github.steffenbb.lanterntv.api.lanterntrack.ThSearch
import io.github.steffenbb.lanterntv.api.lanterntrack.ThSearchPerson
import io.github.steffenbb.lanterntv.api.lanterntrack.ThSurprise
import io.github.steffenbb.lanterntv.api.lanterntrack.ThTracking
import io.github.steffenbb.lanterntv.api.lanterntrack.TrackClient
import io.github.steffenbb.lanterntv.api.lanterntrack.TrackFailed
import io.github.steffenbb.lanterntv.api.lanterntrack.TrackNotFound
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.slf4j.LoggerFactory
import java.security.MessageDigest
import kotlin.time.Duration.Companion.minutes

/**
 * Waves 1–3 beyond pages and titles: universal search, film series, brands,
 * tracking, lists, the calendar, "Overrask mig" and page versions. Anything
 * the user changes drops their cached pages, rows, catalog and overlay
 * ([fresh]), so the next fetch shows it.
 */
class WaveService(
    private val track: TrackClient,
    private val silo: SiloClient,
    private val pages: PageService,
    private val overlay: Overlay,
    private val fresh: (Identity, String?) -> Unit,
    ticker: Ticker = Ticker.systemTicker(),
) {
    private val log = LoggerFactory.getLogger(WaveService::class.java)
    private val searches = TtlCache<String, ThSearch>(ttl = 5.minutes, maxSize = 500, ticker = ticker)
    private val requestableSearches = TtlCache<String, ThSearch>(ttl = 15.minutes, maxSize = 500, ticker = ticker)
    private val suggestions = TtlCache<String, io.github.steffenbb.lanterntv.api.model.SearchSuggestions>(ttl = 10.minutes, maxSize = 2_000, ticker = ticker)
    private val brands = TtlCache<String, ThBrandPage>(ttl = 10.minutes, maxSize = 300, ticker = ticker)
    private val brandLists = TtlCache<String, ThBrands>(ttl = 10.minutes, maxSize = 200, ticker = ticker)

    /** Lantern Track's page versions, 15 s per profile and page: apps poll them on every resume. */
    private val versions = TtlCache<String, ThPageVersion>(ttl = 15.seconds, maxSize = 5_000, ticker = ticker)
    /** Lantern Track's collection boxes, 2 min per profile and collection. */
    private val collections = TtlCache<String, io.github.steffenbb.lanterntv.api.lanterntrack.ThCollectionBox>(ttl = 120.seconds, maxSize = 500, ticker = ticker)

    /** Forget this profile's cached answers (search results show watched state). */
    fun invalidate(identity: Identity) {
        val prefix = "${identity.cacheKey}|"
        searches.invalidateIf { it.startsWith(prefix) }
        requestableSearches.invalidateIf { it.startsWith(prefix) }
        suggestions.invalidateIf { it.startsWith(prefix) }
        brands.invalidateIf { it.startsWith(prefix) }
        brandLists.invalidateIf { it.startsWith(prefix) }
        collections.invalidateIf { it.startsWith(prefix) }
        versions.invalidateIf { it.startsWith(prefix) }
    }

    fun invalidateAll() {
        searches.invalidateIf { true }
        requestableSearches.invalidateIf { true }
        suggestions.invalidateIf { true }
        brands.invalidateIf { true }
        brandLists.invalidateIf { true }
        collections.invalidateIf { true }
        versions.invalidateIf { true }
    }

    private fun audience(identity: Identity) = Audience(identity.clientFamily, identity.lang)

    private fun normalizeQueryKey(query: String): String =
        query.trim().lowercase().replace(WHITESPACE_RE, " ")

    private suspend fun <T> upstream(block: suspend () -> T): T = try {
        block()
    } catch (e: TrackFailed) {
        when (e.status) {
            400 -> throw ApiProblem(400, e.code ?: "bad_request")
            403 -> throw ApiProblem(403, e.code ?: "forbidden")
            else -> throw e
        }
    }

    // Search -----------------------------------------------------------------------

    /** Search's suggestions as the person types: titles and people, small images, kept 10 minutes. */
    suspend fun suggest(identity: Identity, query: String): io.github.steffenbb.lanterntv.api.model.SearchSuggestions {
        val folded = normalizeQueryKey(query)
        if (folded.length < 2) return io.github.steffenbb.lanterntv.api.model.SearchSuggestions(query)
        return suggestions.get("${identity.cacheKey}|${identity.lang}|$folded") {
            val found = track.suggest(identity.trackUser, query, identity.lang)
            io.github.steffenbb.lanterntv.api.model.SearchSuggestions(
                query = query,
                suggestions = found.suggestions.filter { it.kind == "title" || it.kind == "person" }.map {
                    io.github.steffenbb.lanterntv.api.model.SearchSuggestion(
                        kind = it.kind,
                        id = it.id,
                        text = it.text,
                        year = it.year,
                        mediaType = it.mediaType,
                        image = Images.resize(it.image, SUGGEST_IMAGE),
                    )
                },
            )
        }
    }

    /** Unreleased & not-in-Silo TMDB titles as request cards, kept 15 minutes. */
    suspend fun searchRequestable(identity: Identity, query: String): SearchResults {
        val folded = normalizeQueryKey(query)
        if (folded.length < 2) return SearchResults(query = query)
        val found = requestableSearches.get("${identity.cacheKey}|${identity.lang}|$folded") {
            track.searchRequestable(identity.trackUser, query, identity.lang)
        }
        val audience = audience(identity)
        val items = found.results.map { Cards.fromTrack(it, audience) }
        return SearchResults(query = found.query.ifBlank { query }, items = items, total = items.size)
    }

    suspend fun search(identity: Identity, query: String): SearchResults {
        val folded = normalizeQueryKey(query)
        // Keyed by profile and language: the cards carry the profile's state and the language's texts
        val found = searches.get("${identity.cacheKey}|${identity.lang}|$folded") {
            track.search(identity.trackUser, query, identity.lang)
        }
        val audience = audience(identity)
        val titles = found.results.map { Cards.fromTrack(it, audience) }
        val personTitleCards = found.personTitles?.items.orEmpty().map { Cards.fromTrack(it, audience) }
        val overlayIds = (titles.asSequence() + personTitleCards.asSequence())
            .filter { it.kind != CardKind.MOOD && it.kind != CardKind.BRAND && it.kind != CardKind.PERSON && !it.id.startsWith("request-") }
            .map { it.id }
            .distinct()
            .toList()
        val live = if (overlayIds.isEmpty()) emptyMap() else overlay.items(identity, overlayIds)
        val items = if (live.isEmpty()) titles else titles.map { Cards.overlay(it, live[it.id]) }
        val en = identity.lang == "en"
        val people = found.people.map { personCard(it, identity) }
        val sections = buildList {
            if (people.isNotEmpty()) {
                add(Row("search:people", "people", Style.PEOPLE, Style.POSTER, if (en) "People" else "Personer", items = people, browsable = false))
            }
            found.personTitles?.takeIf { it.items.isNotEmpty() }?.let { pt ->
                val overlaid = if (live.isEmpty()) personTitleCards else personTitleCards.map { Cards.overlay(it, live[it.id]) }
                add(
                    Row(
                        "search:person_titles:${pt.tmdbId}", "person_titles", Style.POSTER, Style.POSTER, pt.title,
                        items = overlaid,
                        browsable = false,
                    ),
                )
            }
            if (items.isNotEmpty()) add(Row("search:titles", "titles", Style.POSTER, Style.POSTER, if (en) "Titles" else "Titler", items = items))
            if (found.collections.isNotEmpty()) {
                add(
                    Row(
                        "search:collections", "collections", Style.POSTER, Style.POSTER, if (en) "Film series" else "Filmserier",
                        items = found.collections.map { c ->
                            Card(
                                id = "collection-${c.id}",
                                kind = CardKind.COLLECTION,
                                title = c.name,
                                artwork = Artwork(
                                    poster = Images.resize(c.poster, Images.posterSize(identity.clientFamily)),
                                    backdrop = Images.resize(c.backdrop, Images.CARD_BACKDROP),
                                ),
                                meta = listOf(if (en) "${c.count} films" else "${c.count} film"),
                                action = Action.OpenCollection(c.id),
                            )
                        },
                        browsable = false,
                    ),
                )
            }
            if (found.genres.isNotEmpty()) {
                add(
                    Row(
                        "search:genres", "genres", Style.MOOD, Style.LANDSCAPE, if (en) "Genres" else "Genrer",
                        items = found.genres.map { g ->
                            Card(
                                id = "genre:${g.type}:${g.name}",
                                kind = CardKind.MOOD,
                                title = g.name,
                                artwork = Artwork(backdrop = Images.resize(g.backdrop, Images.CARD_BACKDROP), color = g.color),
                                meta = listOf(CatalogService.titlesText(g.count, g.type, identity.lang)),
                                action = Action.OpenCatalog(g.type, g.name),
                            )
                        },
                        browsable = false,
                    ),
                )
            }
        }
        val top = when (found.top?.kind) {
            "person" -> found.top.person?.let { personCard(it, identity) }
            "title" -> found.top.card?.let { c -> items.firstOrNull { it.id == c.id } ?: Cards.overlay(Cards.fromTrack(c, audience), live[c.id]) }
            else -> null
        }
        return SearchResults(
            query = found.query.ifBlank { query },
            items = items,
            suggestion = found.suggestion?.ifBlank { null },
            top = top,
            sections = sections,
        )
    }

    private fun personCard(p: ThSearchPerson, identity: Identity): Card {
        val en = identity.lang == "en"
        return Card(
            id = "person-${p.tmdbId}",
            kind = CardKind.PERSON,
            title = p.name,
            artwork = Artwork(poster = Images.resize(p.photo, CatalogService.PERSON_PHOTO)),
            meta = listOf(if (en) "${p.count} titles" else "${p.count} titler"),
            action = Action.OpenPerson(p.tmdbId),
        )
    }

    // Film series ------------------------------------------------------------------

    suspend fun collection(identity: Identity, collectionId: String, current: String?): Page {
        val box = try {
            collections.get("${identity.cacheKey}|${identity.lang}|$collectionId|${current.orEmpty()}") {
                track.collection(identity.trackUser, collectionId, identity.lang, current)
            }
        } catch (e: TrackNotFound) {
            throw ApiProblem(404, if (e.code == "unknown_user") "unknown_user" else "unknown_collection")
        }
        val audience = audience(identity)
        val (_, row) = Collections.fromTrack(box, audience)
        val live = overlay.items(identity, row.items.filter { !it.id.startsWith("request-") }.map { it.id })
        val seed = row.seed!!
        val hero = seed.copy(
            artwork = seed.artwork.copy(backdrop = Images.resize(box.backdrop, Images.heroBackdropSize(identity.clientFamily))),
        )
        return Page(
            id = "collection:$collectionId",
            hero = Hero(listOf(hero)),
            rows = listOf(row.copy(items = row.items.map { Cards.overlay(it, live[it.id]) })),
            ttlSeconds = 60,
        )
    }

    // Brands -----------------------------------------------------------------------

    suspend fun brands(identity: Identity, type: String): BrandsResponse {
        val found = brandLists.get("${identity.cacheKey}|${identity.lang}|$type") {
            upstream { track.brands(identity.trackUser, type, identity.lang) }
        }
        return BrandsResponse(
            type = found.type.ifBlank { type },
            brands = found.brands.map { b ->
                Brand(
                    id = b.id,
                    kind = b.kind.ifBlank { b.id.substringBefore('-') },
                    name = b.name,
                    logo = b.logo?.ifBlank { null },
                    country = b.country?.ifBlank { null },
                    count = b.count,
                    backdrop = Images.resize(b.backdrop, Images.CARD_BACKDROP),
                )
            },
        )
    }

    suspend fun brand(identity: Identity, brandId: String): BrandPage {
        val found = try {
            brands.get("${identity.cacheKey}|${identity.lang}|$brandId") { track.brand(identity.trackUser, brandId, identity.lang) }
        } catch (e: TrackNotFound) {
            throw ApiProblem(404, if (e.code == "unknown_user") "unknown_user" else "unknown_brand")
        }
        val audience = audience(identity)
        val live = overlay.items(identity, found.rows.flatMap { r -> r.items.map { it.id } }.distinct())
        val b = found.brand
        return BrandPage(
            brand = Brand(
                id = b.id,
                kind = b.kind.ifBlank { b.id.substringBefore('-') },
                name = b.name,
                logo = b.logo?.ifBlank { null },
                country = b.country?.ifBlank { null },
                count = b.count,
                backdrop = Images.resize(b.backdrop, Images.heroBackdropSize(identity.clientFamily)),
            ),
            seenCount = found.seenCount,
            avgRating = found.avgRating,
            collections = found.collections.map { col ->
                CollectionRef(
                    id = col.id,
                    name = col.name,
                    seen = col.seen,
                    total = col.total,
                    poster = Images.resize(col.poster, Images.posterSize(identity.clientFamily)),
                    backdrop = Images.resize(col.backdrop, Images.heroBackdropSize(identity.clientFamily)),
                )
            },
            rows = found.rows.filter { it.items.isNotEmpty() }.map { r ->
                val row = Cards.row(r, audience, itemsCursor = null)
                row.copy(items = row.items.map { Cards.overlay(it, live[it.id], Cards.isWide(row.style)) })
            },
        )
    }

    // Tracking ---------------------------------------------------------------------

    private fun state(th: ThTracking) = Tracking.state(th)

    suspend fun tracking(identity: Identity, contentId: String, update: TrackingUpdate?, delete: Boolean = false): TrackingState {
        val body = buildJsonObject {
            put("silo_username", identity.trackUser)
            put("content_id", contentId)
            if (delete) put("delete", true)
            update?.status?.let { put("status", it.wire()) }
            update?.score?.let { put("score", it) }
            update?.progress?.let { put("progress", it) }
            update?.startDate?.let { put("start_date", it) }
            update?.endDate?.let { put("end_date", it) }
            update?.notes?.let { put("notes", it.take(5000)) }
            if (update != null && update.clear.isNotEmpty()) {
                putJsonArray("clear") {
                    update.clear.mapNotNull { CLEARABLE[it] }.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) }
                }
            }
        }
        return changing(identity, contentId) { state(track.post<JsonObject, ThTracking>("tracking", body)) }
    }

    suspend fun watched(identity: Identity, contentId: String, request: WatchedRequest): TrackingState {
        val body = buildJsonObject {
            put("silo_username", identity.trackUser)
            put("content_id", contentId)
            put("watched", request.watched)
            request.season?.let { put("season", it) }
            request.episode?.let { put("episode", it) }
            request.date?.let { put("date", it) }
        }
        return changing(identity, contentId) { state(track.post<JsonObject, ThTracking>("watched", body)) }
    }

    suspend fun followTitle(identity: Identity, contentId: String, follow: Boolean): FollowState {
        val body = buildJsonObject {
            put("silo_username", identity.trackUser)
            put("content_id", contentId)
            put("follow", follow)
        }
        val found = changing(identity, contentId) { track.post<JsonObject, ThOk>("follow-title", body) }
        return FollowState(ok = found.ok, following = found.following ?: follow)
    }

    /**
     * Out of "Fortsæt": Silo's continue watching dismissal (with the item's
     * own progress time, as Silo's apps send it) and Lantern Track's.
     */
    suspend fun removeFromContinue(identity: Identity, contentId: String, request: ContinueRemoveRequest) {
        val items = try {
            pages.continueItems(identity, limit = 100)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: SiloUnauthorized) {
            throw e
        } catch (e: SiloForbidden) {
            throw e
        } catch (e: Exception) {
            log.warn("Silo continue watching lookup failed ({}): {}", e.javaClass.simpleName, e.message?.take(200))
            throw e
        }
        val item = items.firstOrNull { it.contentId == contentId || it.playContentId == contentId || it.seriesId == contentId }
        val anchor = item?.progressUpdatedAt
        if (item != null && anchor != null) {
            try {
                silo.dismissContinue(identity.silo, item.contentId, anchor)
            } catch (_: SiloNotFound) {
                // Already removed/dismissed in Silo.
            }
        }
        val titleId = item?.seriesId?.ifBlank { null } ?: contentId
        val body = buildJsonObject {
            put("silo_username", identity.trackUser)
            put("content_id", titleId)
            put("mode", if (request.mode == "stop") "stop" else "not_now")
        }
        try {
            changing(identity, titleId) { track.post<JsonObject, ThOk>("continue/remove", body) }
        } catch (e: TrackNotFound) {
            // A title Lantern Track does not know: Silo's dismissal is all there is
            if (anchor == null) throw ApiProblem(404, e.code)
            fresh(identity, contentId)
        }
    }

    private suspend fun <T> changing(identity: Identity, contentId: String?, block: suspend () -> T): T {
        val result = try {
            upstream { block() }
        } catch (e: TrackNotFound) {
            throw ApiProblem(404, e.code)
        }
        fresh(identity, contentId)
        return result
    }

    // Friends ----------------------------------------------------------------------

    suspend fun friends(identity: Identity): Friends {
        val found = track.get<ThFriends>("friends", identity.trackUser, identity.lang)
        return Friends(found.items.map { FriendRef(it.username, it.name, it.avatar) })
    }

    suspend fun recommend(identity: Identity, contentId: String, request: RecommendRequest) {
        if (request.friend.isBlank()) throw ApiProblem(400, "bad_value")
        val message = request.message?.trim()
        if (message != null && message.length > RECOMMEND_MESSAGE_MAX) throw ApiProblem(400, "bad_value")
        val body = buildJsonObject {
            put("silo_username", identity.trackUser)
            put("content_id", contentId)
            put("friend", request.friend.trim())
            message?.ifEmpty { null }?.let { put("message", it) }
        }
        try {
            upstream { track.post<JsonObject, ThOk>("recommend", body) }
        } catch (e: TrackNotFound) {
            throw ApiProblem(404, e.code)
        }
    }

    // Lists ------------------------------------------------------------------------

    private fun list(th: ThList, identity: Identity) = io.github.steffenbb.lanterntv.api.mapping.Social.userList(th, identity.clientFamily)

    suspend fun lists(identity: Identity, contains: String?): UserLists {
        val found = track.get<ThLists>("lists", identity.trackUser, identity.lang, mapOf("contains" to contains))
        return UserLists(found.items.map { list(it, identity) })
    }

    suspend fun createList(identity: Identity, request: CreateListRequest): UserList {
        if (request.name.isBlank()) throw ApiProblem(400, "bad_value")
        val body = buildJsonObject {
            put("silo_username", identity.trackUser)
            put("name", request.name.trim().take(255))
            request.description?.let { put("description", it.take(2000)) }
        }
        return list(changing(identity, null) { track.post<JsonObject, ThList>("lists", body) }, identity)
    }

    suspend fun listItems(identity: Identity, listId: String, cursor: String?, limit: Int): BrowsePage {
        val offset = Cursor.decode(cursor)
        val found = try {
            track.get<ThListRow>(
                "lists/$listId", identity.trackUser, identity.lang,
                mapOf("offset" to offset.toString(), "limit" to limit.coerceIn(1, 200).toString()),
            )
        } catch (e: TrackNotFound) {
            throw ApiProblem(404, e.code)
        }
        val audience = audience(identity)
        val cards = found.items.map { Cards.fromTrack(it, audience) }
        val live = overlay.items(identity, cards.filter { !it.id.startsWith("request-") }.map { it.id })
        return BrowsePage(
            rowId = "list:$listId",
            title = found.title,
            items = cards.map { Cards.overlay(it, live[it.id]) },
            total = found.total,
            cursor = found.cursor?.toIntOrNull()?.let { Cursor.encode(it) },
            sorts = listOf(Sort.RECOMMENDED),
        )
    }

    suspend fun listItem(identity: Identity, listId: String, request: ListItemRequest) {
        val body = buildJsonObject {
            put("silo_username", identity.trackUser)
            put("content_id", request.contentId)
            put("add", request.add)
        }
        changing(identity, request.contentId) { track.post<JsonObject, ThOk>("lists/$listId/items", body) }
    }

    // Calendar ---------------------------------------------------------------------

    suspend fun calendar(identity: Identity, days: Int, daysBack: Int = 0): Calendar {
        val params = buildMap {
            put("days", days.coerceIn(1, 90).toString())
            // Only asked for when wanted: an older Lantern Track need not know it
            if (daysBack > 0) put("days_back", daysBack.coerceIn(0, 7).toString())
        }
        val found = track.get<ThCalendar>("calendar", identity.trackUser, identity.lang, params)
        val audience = audience(identity)
        val overlayIds = found.days.asSequence()
            .flatMap { d -> d.items.asSequence().map { it.id } + d.entries.asSequence().map { it.card.id } }
            .filter { it.isNotBlank() && !it.startsWith("request-") }
            .distinct()
            .toList()
        val live = if (overlayIds.isEmpty()) emptyMap() else overlay.items(identity, overlayIds)
        return Calendar(
            found.days.map { d ->
                CalendarDay(
                    d.date,
                    d.items.map { Cards.overlay(Cards.fromTrack(it, audience), live[it.id]) },
                    d.entries.map { entry ->
                        calendarEntry(entry, audience).let { mapped ->
                            mapped.copy(card = Cards.overlay(mapped.card, live[mapped.card.id]))
                        }
                    },
                )
            },
        )
    }

    private fun calendarEntry(th: ThCalendarEntry, audience: Audience): CalendarEntry = CalendarEntry(
        card = Cards.fromTrack(th.card, audience).copy(date = th.date),
        kind = if (th.kind == CalendarEntry.MOVIE) CalendarEntry.MOVIE else CalendarEntry.EPISODE,
        date = th.date,
        timeKnown = th.timeKnown,
        season = th.season,
        episode = th.episode,
        episodeTitle = th.episodeTitle?.ifBlank { null },
        episodeType = th.episodeType?.ifBlank { null },
        premiere = th.premiere,
        still = th.still?.ifBlank { null },
        runtime = th.runtime?.takeIf { it > 0 },
        aired = th.aired,
        playId = th.playId?.ifBlank { null },
    )

    // Overrask mig -----------------------------------------------------------------

    suspend fun surprise(identity: Identity, type: String?, maxMinutes: Int?): SurprisePick {
        val found = try {
            track.get<ThSurprise>(
                "surprise", identity.trackUser, identity.lang,
                mapOf("type" to type, "max_minutes" to maxMinutes?.toString()),
            )
        } catch (e: TrackNotFound) {
            throw ApiProblem(404, e.code)
        }
        val audience = audience(identity)
        val card = Cards.fromTrack(found.card, audience, hero = true)
        val live = overlay.items(identity, listOf(card.id))
        return SurprisePick(Cards.overlay(card, live[card.id], wide = true), found.reason?.ifBlank { null })
    }

    // Wave 3 -----------------------------------------------------------------------

    suspend fun stats(identity: Identity, range: String): Stats {
        val found = upstream { track.get<ThStats>("stats", identity.trackUser, identity.lang, mapOf("range" to range)) }
        return Stats(
            range = found.range,
            moviesWatched = found.movies,
            episodesWatched = found.episodes,
            minutesWatched = found.minutes,
            topGenres = found.topGenres,
            averageScore = found.averageScore?.toFloat(),
        )
    }

    suspend fun diary(identity: Identity, cursor: String?, limit: Int): Diary {
        val offset = Cursor.decode(cursor)
        val found = track.get<ThDiary>(
            "diary", identity.trackUser, identity.lang,
            mapOf("offset" to offset.toString(), "limit" to limit.coerceIn(1, 100).toString()),
        )
        val audience = audience(identity)
        val overlayIds = found.items.asSequence()
            .map { it.card.id }
            .filter { it.isNotBlank() && !it.startsWith("request-") }
            .distinct()
            .toList()
        val live = if (overlayIds.isEmpty()) emptyMap() else overlay.items(identity, overlayIds)
        return Diary(
            items = found.items.map {
                val card = Cards.overlay(Cards.fromTrack(it.card, audience), live[it.card.id])
                DiaryEntry(card, it.date, it.score?.toFloat(), it.episode, it.rewatch)
            },
            cursor = found.cursor?.toIntOrNull()?.let { Cursor.encode(it) },
        )
    }

    suspend fun wrapped(identity: Identity, year: Int?): Wrapped {
        if (year != null && year !in 2000..2100) throw ApiProblem(400, "bad_value")
        val found = upstream {
            track.get<ThWrapped>("wrapped", identity.trackUser, identity.lang, mapOf("year" to year?.toString()), TrackClient.PAGE_TIMEOUT)
        }
        val audience = audience(identity)
        return Wrapped(
            year = found.year,
            slides = found.slides.map {
                WrappedSlide(
                    it.kind,
                    it.title,
                    it.text,
                    it.value,
                    it.cards.map { c ->
                        if (c.mediaType == "person") ExtrasService.personCard(c, audience.lang) else Cards.fromTrack(c, audience)
                    },
                )
            },
        )
    }

    suspend fun tasteTest(identity: Identity): TasteTest {
        val found = track.get<ThTaste>("taste", identity.trackUser, identity.lang)
        val audience = audience(identity)
        return TasteTest(found.items.map { Cards.fromTrack(it, audience) })
    }

    suspend fun tasteAnswers(identity: Identity, answers: TasteAnswers): TasteResult {
        val body = buildJsonObject {
            put("silo_username", identity.trackUser)
            putJsonArray("answers") {
                answers.answers.take(100).forEach { a ->
                    add(buildJsonObject { put("content_id", a.contentId); put("verdict", a.verdict) })
                }
            }
        }
        val found = changing(identity, null) { track.post<JsonObject, ThTasteResult>("taste", body) }
        return TasteResult(found.ok, found.taken)
    }

    suspend fun recap(identity: Identity, contentId: String, season: Int, upto: Int): Recap {
        val found = try {
            upstream {
                track.get<ThRecap>(
                    "recap", identity.trackUser, identity.lang,
                    mapOf("content_id" to contentId, "season" to season.toString(), "upto" to upto.toString()),
                    timeout = TrackClient.PAGE_TIMEOUT,
                )
            }
        } catch (e: TrackNotFound) {
            throw ApiProblem(404, e.code)
        }
        return Recap(found.text?.ifBlank { null })
    }

    // Page versions ----------------------------------------------------------------

    /**
     * A cheap version of a page: Lantern Track's (its kept page, the user's
     * marks) with this profile's local changes ([epoch]) and language.
     */
    suspend fun pageVersionOrNull(identity: Identity, page: String, epoch: Long): PageVersion? {
        val th = if (page == "home" || page in PageService.PAGES) {
            attempt(log, "Lantern Track page version") {
                versions.get("${identity.cacheKey}|$page|${identity.lang}") { track.pageVersion(identity.trackUser, page, identity.lang) }
            }.getOrNull() ?: return null
        } else {
            null
        }
        val text = "${th?.version.orEmpty()}|$epoch|${identity.lang}|${identity.clientFamily}"
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
        return PageVersion(page, digest.take(8).joinToString("") { "%02x".format(it) }, th?.generatedAt)
    }

    suspend fun pageVersion(identity: Identity, page: String, epoch: Long): PageVersion =
        pageVersionOrNull(identity, page, epoch) ?: throw ApiProblem(502, "upstream_unavailable")

    companion object {
        /** Suggestions' posters and photos: small. */
        const val SUGGEST_IMAGE = "w154"
        const val RECOMMEND_MESSAGE_MAX = 200
        private val WHITESPACE_RE = Regex("\\s+")
        /** Wire names of [TrackingUpdate.clear] fields on Lantern Track's side. */
        val CLEARABLE = mapOf("score" to "score", "startDate" to "start_date", "endDate" to "end_date", "notes" to "notes")
    }
}

/** Whether a card is a stand-in for a title the server does not have (a request). */
val ThCard.isRequest: Boolean get() = id.startsWith("request-")
