package io.github.steffenbb.lanterntv.api.service

import com.github.benmanes.caffeine.cache.Ticker
import io.github.steffenbb.lanterntv.api.auth.ApiProblem
import io.github.steffenbb.lanterntv.api.auth.Identity
import io.github.steffenbb.lanterntv.api.cache.TtlCache
import io.github.steffenbb.lanterntv.api.mapping.Audience
import io.github.steffenbb.lanterntv.api.mapping.Cards
import io.github.steffenbb.lanterntv.api.mapping.Images
import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.Artwork
import io.github.steffenbb.lanterntv.api.model.BrowsePage
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Facets
import io.github.steffenbb.lanterntv.api.model.Filter
import io.github.steffenbb.lanterntv.api.model.FollowState
import io.github.steffenbb.lanterntv.api.model.Genre
import io.github.steffenbb.lanterntv.api.model.Genres
import io.github.steffenbb.lanterntv.api.model.PersonPage
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Sort
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.api.model.Watched
import io.github.steffenbb.lanterntv.api.lanterntrack.ThCard
import io.github.steffenbb.lanterntv.api.lanterntrack.ThCatalog
import io.github.steffenbb.lanterntv.api.lanterntrack.ThCatalogInfo
import io.github.steffenbb.lanterntv.api.lanterntrack.ThFacets
import io.github.steffenbb.lanterntv.api.lanterntrack.ThFollow
import io.github.steffenbb.lanterntv.api.lanterntrack.ThGenres
import io.github.steffenbb.lanterntv.api.lanterntrack.ThPersonPage
import io.github.steffenbb.lanterntv.api.lanterntrack.ThRow
import io.github.steffenbb.lanterntv.api.lanterntrack.TrackClient
import io.github.steffenbb.lanterntv.api.lanterntrack.TrackFailed
import kotlin.time.Duration.Companion.minutes

/**
 * The whole catalog of films or series (GET /v1/catalog/{type}), its genres
 * and people pages, all from Lantern Track's copy of what the profile can see
 * in Silo.
 *
 * Lazy: Lantern Track filters, sorts and pages in its catalog file and sends
 * only the page asked for (30 cards by default, at most 100); this service
 * keeps each answer 2 minutes per user, type, language and query (cursor
 * included), and lays Silo's live state over the cards of that page only
 * (one batch call, kept 30 s by [Overlay]). Facets are asked for with the
 * first page only (Lantern Track keeps them 10 minutes); later pages carry
 * none. There is no quality facet or filter here: that would need Silo's
 * state for the whole catalog.
 */
class CatalogService(
    private val track: TrackClient,
    private val overlay: Overlay,
    ticker: Ticker = Ticker.systemTicker(),
) {
    /** Catalog pages, weighed by their cards: about 8 MB at most. */
    private val pages = TtlCache<String, ThCatalog>(
        ttl = 2.minutes, maxSize = 8_000_000L, ticker = ticker,
        weigher = { _, page -> (page.items.size + 1) * PageService.CARD_WEIGHT },
    )
    private val genreLists = TtlCache<String, ThGenres>(ttl = 5.minutes, maxSize = 300, ticker = ticker)
    private val people = TtlCache<String, ThPersonPage>(ttl = 5.minutes, maxSize = 300, ticker = ticker)
    private val personPages = TtlCache<String, PersonPage>(ttl = kotlin.time.Duration.parse("90s"), maxSize = 300, ticker = ticker)

    fun invalidate(identity: Identity) {
        val prefix = "${identity.cacheKey}|"
        pages.invalidateIf { it.startsWith(prefix) }
        genreLists.invalidateIf { it.startsWith(prefix) }
        people.invalidateIf { it.startsWith(prefix) }
        personPages.invalidateIf { it.startsWith(prefix) }
    }

    fun invalidateAll() {
        pages.invalidateIf { true }
        genreLists.invalidateIf { true }
        people.invalidateIf { true }
        personPages.invalidateIf { true }
    }

    suspend fun catalog(identity: Identity, type: String, sort: Sort, filter: Filter, cursor: String?, limit: Int): BrowsePage {
        val offset = Cursor.decode(cursor)
        val size = limit.coerceIn(1, MAX_LIMIT)
        val query = query(sort, filter, offset, size)
        val key = "${identity.cacheKey}|$type|${identity.lang}|${identity.clientFamily}|" + query.joinToString("&") { "${it.first}=${it.second}" }
        val found = pages.get(key) {
            upstream { track.catalog(identity.trackUser, type, identity.lang, query) }
        }
        val audience = Audience(identity.clientFamily, identity.lang)
        val live = overlay.items(identity, found.items.map { it.id })
        val items = found.items.map { Cards.overlay(Cards.fromTrack(it, audience), live[it.id]) }
        val next = found.cursor?.toIntOrNull()
        return BrowsePage(
            rowId = "catalog:$type",
            title = filter.genres.singleOrNull() ?: allTitle(type, identity.lang),
            items = items,
            total = found.total,
            cursor = next?.takeIf { it > offset }?.let(Cursor::encode),
            sorts = if (filter.onMyList == true) MY_LIST_SORTS else SORTS,
            facets = found.facets?.let(::facets) ?: Facets(),
        )
    }

    suspend fun genres(identity: Identity, type: String): Genres {
        val found = genreLists.get("${identity.cacheKey}|$type|${identity.lang}") {
            upstream { track.genres(identity.trackUser, type, identity.lang) }
        }
        return Genres(
            type = type,
            genres = found.genres.map {
                Genre(name = it.name, count = it.count, backdrop = Images.resize(it.backdrop, Images.CARD_BACKDROP), color = it.color)
            },
        )
    }

    suspend fun person(identity: Identity, personId: String, limit: Int): PersonPage {
        val size = limit.coerceIn(1, MAX_LIMIT)
        val pageKey = "${identity.cacheKey}|$personId|${identity.lang}|${identity.clientFamily}|$size"
        return personPages.get(pageKey) { buildPerson(identity, personId, size) }
    }

    private suspend fun buildPerson(identity: Identity, personId: String, size: Int): PersonPage {
        val found = people.get("${identity.cacheKey}|$personId|${identity.lang}|$size") {
            upstream { track.person(identity.trackUser, personId, identity.lang, size) }
        }
        val audience = Audience(identity.clientFamily, identity.lang)
        val allIds = buildList {
            found.rows.forEach { row -> row.items.forEach { add(it.id) } }
            found.collections.forEach { col -> col.items.forEach { add(it.id) } }
        }.distinct()
        val live = overlay.items(identity, allIds)
        return PersonPage(
            id = found.id,
            name = found.name,
            photo = Images.resize(found.photo, PERSON_PHOTO),
            biography = found.biography?.ifBlank { null },
            knownFor = found.knownFor?.ifBlank { null },
            birthYear = found.birthYear,
            deathYear = found.deathYear,
            placeOfBirth = found.placeOfBirth?.ifBlank { null },
            seenCount = found.seenCount,
            totalInSilo = found.totalInSilo,
            following = found.following,
            awards = found.awards.filter { it.award.isNotBlank() }.map {
                io.github.steffenbb.lanterntv.api.model.PersonAward(
                    award = it.award,
                    work = it.work?.ifBlank { null },
                    year = it.year,
                    contentId = it.contentId?.ifBlank { null },
                    mediaType = it.mediaType?.ifBlank { null },
                )
            },
            awardsCount = found.awardsCount ?: found.awards.count { it.award.isNotBlank() },
            majorAwardsCount = found.majorAwardsCount ?: found.awards.count { a ->
                val lower = a.award.lowercase()
                listOf("oscar", "academy", "emmy", "golden globe", "bafta", "bodil", "robert", "palme").any { it in lower }
            },
            collections = found.collections.filter { it.items.isNotEmpty() || it.total >= 2 }.map { col ->
                val mappedRow = Cards.row(
                    io.github.steffenbb.lanterntv.api.lanterntrack.ThRow(
                        id = "person:${found.id}:collection:${col.id}",
                        kind = "collection",
                        style = "poster",
                        title = col.name,
                        items = col.items,
                    ),
                    audience,
                )
                val items = mappedRow.items.map { Cards.overlay(it, live[it.id]) }
                val backdrop = Images.resize(col.backdrop, Images.heroBackdropSize(identity.clientFamily))
                    ?: items.firstNotNullOfOrNull { it.artwork.backdrop }
                val poster = Images.resize(col.poster, Images.posterSize(identity.clientFamily))
                    ?: items.firstNotNullOfOrNull { it.artwork.poster }
                io.github.steffenbb.lanterntv.api.model.PersonCollection(
                    id = col.id,
                    name = col.name,
                    total = col.total.coerceAtLeast(items.size),
                    seen = col.seen,
                    poster = poster,
                    backdrop = backdrop,
                    items = items,
                )
            },
            collaborators = found.collaborators.filter { it.id.isNotBlank() && it.name.isNotBlank() }.map { c ->
                io.github.steffenbb.lanterntv.api.model.Person(
                    id = c.id,
                    name = c.name,
                    character = c.character?.ifBlank { null },
                    photo = Images.resize(c.photo, PERSON_PHOTO),
                )
            },
            requestable = found.requestable.takeIf { it.isNotEmpty() }?.let { reqs ->
                Cards.row(
                    io.github.steffenbb.lanterntv.api.lanterntrack.ThRow(
                        id = "person:${found.id}:requestable",
                        kind = "requestable",
                        style = "poster",
                        title = if (identity.lang.startsWith("en")) "More to request" else "Mere at ønske",
                        items = reqs,
                    ),
                    audience,
                ).items
            }.orEmpty(),
            rows = found.rows.filter { it.items.isNotEmpty() }.map { row ->
                Cards.row(row.copy(style = row.style ?: "poster"), audience).let { mapped ->
                    mapped.copy(
                        items = mapped.items.map { Cards.overlay(it, live[it.id]) },
                        // "Se alle": /v1/rows/person:<id>:<role> (Lantern Track gives the whole row)
                        browsable = true,
                    )
                }
            },
        )
    }

    /** Follow a person or stop; their page is asked for anew. */
    suspend fun follow(identity: Identity, personId: String, follow: Boolean): FollowState {
        val found = upstream { track.follow(personId, ThFollow(identity.trackUser, follow)) }
        val prefix = "${identity.cacheKey}|$personId|"
        people.invalidateIf { it.startsWith(prefix) }
        personPages.invalidateIf { it.startsWith(prefix) }
        return FollowState(ok = true, following = found.following)
    }

    private suspend fun <T> upstream(block: suspend () -> T): T = try {
        block()
    } catch (e: TrackFailed) {
        if (e.status == 400) throw ApiProblem(400, e.code ?: "bad_request")
        if (e.status == 403) throw ApiProblem(403, e.code ?: "forbidden")
        throw e
    }

    companion object {
        const val DEFAULT_LIMIT = 30
        const val MAX_LIMIT = 100
        const val PERSON_ITEMS = 20
        const val PERSON_PHOTO = "w342"
        val TYPES = setOf("movie", "tv")
        val SORTS = listOf(
            Sort.RECOMMENDED, Sort.POPULAR, Sort.ADDED, Sort.RELEASED, Sort.RATING,
            Sort.MATCH, Sort.ROTTEN_TOMATOES, Sort.IMDB, Sort.FRIENDS, Sort.SHORTEST, Sort.LONGEST, Sort.TITLE,
        )

        /** Min liste: newest on the list first, then the catalog's sorts. */
        val MY_LIST_SORTS = listOf(Sort.LIST_ADDED) + SORTS

        fun allTitle(type: String, lang: String) = when {
            type == "tv" && lang == "en" -> "All series"
            type == "tv" -> "Alle serier"
            lang == "en" -> "All films"
            else -> "Alle film"
        }

        private fun Enum<*>.wire(): String = when (this) {
            is Sort -> Sort.serializer().descriptor.getElementName(ordinal)
            is Watched -> Watched.serializer().descriptor.getElementName(ordinal)
            else -> name.lowercase()
        }

        /** The browse query as Lantern Track's catalog takes it; [offset] is its cursor. */
        fun query(sort: Sort, filter: Filter, offset: Int, limit: Int): List<Pair<String, String>> = buildList {
            add("sort" to sort.wire())
            add("limit" to limit.toString())
            if (offset > 0) add("cursor" to offset.toString())
            // Facets come with the first page; later pages leave them out.
            if (offset > 0) add("facets" to "0")
            if (filter.genres.isNotEmpty()) add("genres" to filter.genres.sorted().joinToString(","))
            filter.yearFrom?.let { add("yearFrom" to it.toString()) }
            filter.yearTo?.let { add("yearTo" to it.toString()) }
            filter.runtimeMinMinutes?.let { add("runtimeMin" to it.toString()) }
            filter.runtimeMaxMinutes?.let { add("runtimeMax" to it.toString()) }
            if (filter.languages.isNotEmpty()) add("languages" to filter.languages.sorted().joinToString(","))
            if (filter.countries.isNotEmpty()) add("countries" to filter.countries.sorted().joinToString(","))
            filter.maxAgeRating?.let { add("maxAgeRating" to it) }
            filter.minRating?.let { add("minRating" to it.toString()) }
            if (filter.watched != Watched.ANY) add("watched" to filter.watched.wire())
            filter.onMyList?.let { add("onMyList" to it.toString()) }
            filter.friendsSeen?.let { add("friendsSeen" to it.toString()) }
        }

        fun facets(th: ThFacets) = Facets(
            genres = th.genres,
            decades = th.decades.mapNotNull { (k, v) -> k.toIntOrNull()?.let { it to v } }.toMap(),
            languages = th.languages,
            countries = th.countries,
            ageRatings = th.ageRatings,
        )

        /**
         * Lantern Track's genre row of a Film / Serier page: "Alle film (N)"
         * first, then a tile a genre, each opening the catalog.
         */
        fun genresRow(th: ThRow, catalog: ThCatalogInfo?, pageType: String, lang: String): Row {
            val type = catalog?.type ?: pageType
            val all = Card(
                id = "catalog:$type",
                kind = CardKind.MOOD,
                title = allTitle(type, lang),
                artwork = Artwork(backdrop = Images.resize(th.items.firstOrNull()?.backdrop, Images.CARD_BACKDROP)),
                meta = listOfNotNull(catalog?.total?.let { titlesText(it, type, lang) }),
                action = Action.OpenCatalog(type),
            )
            return Row(
                id = th.id,
                kind = "genres",
                style = Style.MOOD,
                fallbackStyle = Style.LANDSCAPE,
                title = th.title,
                items = listOf(all) + th.items.map { genreCard(it, type, lang) },
                browsable = false,
            )
        }

        fun genreCard(th: ThCard, pageType: String, lang: String): Card {
            val type = th.type ?: pageType
            val name = th.genre ?: th.title ?: th.id.removePrefix("genre:")
            return Card(
                id = th.id,
                kind = CardKind.MOOD,
                title = name,
                artwork = Artwork(backdrop = Images.resize(th.backdrop, Images.CARD_BACKDROP), color = th.color),
                meta = listOfNotNull(th.count?.let { titlesText(it, type, lang) }),
                action = Action.OpenCatalog(type, name),
            )
        }

        fun titlesText(count: Int, type: String, lang: String): String = when {
            lang == "en" && type == "tv" -> if (count == 1) "1 series" else "$count series"
            lang == "en" -> if (count == 1) "1 film" else "$count films"
            type == "tv" -> if (count == 1) "1 serie" else "$count serier"
            else -> "$count film"
        }
    }
}
