package io.github.steffenbb.lanterntv.api.service

import com.github.benmanes.caffeine.cache.Ticker
import io.github.steffenbb.lanterntv.api.auth.ApiProblem
import io.github.steffenbb.lanterntv.api.auth.Identity
import io.github.steffenbb.lanterntv.api.cache.TtlCache
import io.github.steffenbb.lanterntv.api.mapping.Audience
import io.github.steffenbb.lanterntv.api.mapping.Badges
import io.github.steffenbb.lanterntv.api.mapping.Cards
import io.github.steffenbb.lanterntv.api.model.BrowsePage
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.Facets
import io.github.steffenbb.lanterntv.api.model.Filter
import io.github.steffenbb.lanterntv.api.model.Sort
import io.github.steffenbb.lanterntv.api.model.Watched
import io.github.steffenbb.lanterntv.api.silo.SiloItem
import io.github.steffenbb.lanterntv.api.lanterntrack.ThCard
import io.github.steffenbb.lanterntv.api.lanterntrack.ThRow
import io.github.steffenbb.lanterntv.api.lanterntrack.TrackClient
import java.text.Collator
import java.time.Instant
import java.time.OffsetDateTime
import java.util.Locale
import kotlin.time.Duration.Companion.minutes

/**
 * "Se alle": a whole row (up to 200 cards from Lantern Track, or Silo's
 * continue watching), sorted, filtered and paged here.
 *
 * Silo's state for the whole row (≤ 200 ids, two batch calls, kept 30 s) is
 * looked up on every browse request, so the watched, watchlist, quality and
 * language filters and facets see every card, not only the page shown. When
 * Silo cannot answer they fall back to what Lantern Track knows: watched is
 * Lantern Track's "seen", the watchlist its "planned", and the quality filter
 * matches nothing.
 */
class BrowseService(
    private val track: TrackClient,
    private val pages: PageService,
    private val overlay: Overlay,
    ticker: Ticker = Ticker.systemTicker(),
) {
    /** Whole rows (up to 200 cards), weighed by their cards: about 12 MB at most. */
    private val rows = TtlCache<String, ThRow>(
        ttl = 10.minutes, maxSize = 12_000_000L, ticker = ticker,
        weigher = { _, row -> (row.items.size + 1) * PageService.CARD_WEIGHT },
    )

    fun invalidate(identity: Identity) = rows.invalidateIf { it.startsWith("${identity.cacheKey}|") }

    fun invalidateAll() = rows.invalidateIf { true }

    /** One card of a row with what sorting and filtering need. */
    data class Entry(val index: Int, val card: Card, val th: ThCard?, val silo: SiloItem?) {
        val genres: List<String> get() = th?.genres?.takeIf { it.isNotEmpty() } ?: silo?.genres.orEmpty()
        val year: Int? get() = th?.year ?: silo?.year
        val runtime: Int? get() = th?.runtime ?: silo?.runtime
        val language: String? get() = (th?.language ?: silo?.originalLanguage)?.lowercase()?.ifBlank { null }
        val countries: List<String> get() = th?.countries.orEmpty().map { it.uppercase() }
        val ageRating: String? get() = th?.contentRating ?: silo?.contentRating
        val rating: Double? get() = th?.rating ?: silo?.ratingTmdb
        val match: Int? get() = card.match
        val friendsAverage: Float? get() = card.rating?.friends
        val friendsSeen: Boolean get() = th?.friends?.isNotEmpty() == true
        val addedAt: Instant? get() = parseInstant(th?.addedAt ?: silo?.addedAt)
        val watched: Boolean get() = silo?.userState?.played ?: (th?.seen == true)
        val progress: Float? get() = silo?.let { Cards.progressOf(it.positionSeconds, it.durationSeconds) }
        val started: Boolean get() = !watched && (progress ?: 0f) > 0f
        val onMyList: Boolean get() = silo?.userState?.inWatchlist == true || th?.planned == true
        val quality: Set<String> get() = Cards.qualities(silo?.overlay)
    }

    suspend fun browse(
        identity: Identity,
        rowId: String,
        page: String?,
        sort: Sort,
        filter: Filter,
        cursor: String?,
        limit: Int,
    ): BrowsePage {
        val audience = Audience(identity.clientFamily, identity.lang)
        val offset = Cursor.decode(cursor)
        val size = limit.coerceIn(1, MAX_LIMIT)
        val (title, entries) = if (rowId == PageService.CONTINUE_ROW) {
            val items = pages.continueItems(identity, limit = 100)
            pages.continueTitle(identity.lang) to items.mapIndexed { i, item ->
                Entry(i, Cards.continueCard(item, audience), null, item)
            }
        } else {
            val row = rows.get("${identity.cacheKey}|$rowId|${page.orEmpty()}|${identity.lang}") {
                track.row(identity.trackUser, rowId, page, identity.lang)
            }
            val live = overlay.items(identity, row.items.map { it.id })
            // Titles the app said were finished since leave the row (rows to watch again keep them)
            val done = if (PageService.baseKind(row.kind) in PageService.KEEPS_FINISHED || PageService.baseKind(row.id) in PageService.KEEPS_FINISHED) {
                emptySet()
            } else {
                pages.finished(identity)
            }
            row.title to row.items.filter { it.id !in done }.mapIndexed { i, th ->
                val silo = live[th.id]
                Entry(i, Cards.overlay(Cards.fromTrack(th, audience), silo), th, silo)
            }
        }
        val facets = facets(entries)
        // "Min liste" needs to know the list; with no word on it from either side, it is left out.
        val known = entries.any { it.silo != null || it.th?.planned != null }
        val effective = if (filter.onMyList != null && !known) filter.copy(onMyList = null) else filter
        val shown = sorted(entries.filter { matches(it, effective) }, sort, identity.lang)
        val slice = shown.drop(offset).take(size)
        val next = offset + slice.size
        return BrowsePage(
            rowId = rowId,
            title = title,
            items = slice.map { it.card },
            total = shown.size,
            cursor = if (next < shown.size) Cursor.encode(next) else null,
            sorts = ROW_SORTS,
            facets = facets,
        )
    }

    companion object {
        const val MAX_LIMIT = 200
        const val DEFAULT_LIMIT = 60

        /** What a row can be sorted by: popularity is the catalog's alone. */
        val ROW_SORTS = Sort.entries - Sort.POPULAR - Sort.LIST_ADDED

        fun parseInstant(text: String?): Instant? {
            if (text.isNullOrBlank()) return null
            return runCatching { OffsetDateTime.parse(text).toInstant() }.getOrNull()
                ?: runCatching { Instant.parse(text) }.getOrNull()
        }

        private val ALL_AGES_RATINGS = setOf("A", "T", "U", "G", "TP", "ALLE", "0", "L", "AL")
        private val AGE_DIGITS = Regex("""\d+""")

        /** Danish age ratings as years: "A" (alle) is 0, "7", "11", "15"; others by their number. */
        fun ageOf(rating: String?): Int? {
            val text = rating?.trim()?.uppercase().orEmpty()
            if (text.isEmpty()) return null
            if (text in ALL_AGES_RATINGS) return 0
            return AGE_DIGITS.find(text)?.value?.toIntOrNull()
        }

        fun matches(e: Entry, f: Filter): Boolean {
            if (f.kinds.isNotEmpty() && e.card.kind !in f.kinds) return false
            if (f.genres.isNotEmpty() && e.genres.none { g -> f.genres.any { it.equals(g, ignoreCase = true) } }) return false
            f.yearFrom?.let { from -> if ((e.year ?: return false) < from) return false }
            f.yearTo?.let { to -> if ((e.year ?: return false) > to) return false }
            f.runtimeMinMinutes?.let { min -> if ((e.runtime ?: return false) < min) return false }
            f.runtimeMaxMinutes?.let { max -> if ((e.runtime ?: return false) > max) return false }
            if (f.languages.isNotEmpty() && f.languages.none { it.equals(e.language, ignoreCase = true) }) return false
            if (f.countries.isNotEmpty() && e.countries.none { c -> f.countries.any { it.equals(c, ignoreCase = true) } }) return false
            f.maxAgeRating?.let { max ->
                val limit = ageOf(max) ?: return@let
                val age = ageOf(e.ageRating) ?: return false
                if (age > limit) return false
            }
            f.minRating?.let { min -> if ((e.rating ?: return false) < min) return false }
            when (f.watched) {
                Watched.ANY -> {}
                Watched.WATCHED -> if (!e.watched) return false
                Watched.UNWATCHED -> if (e.watched || e.started) return false
                Watched.STARTED -> if (!e.started) return false
            }
            f.onMyList?.let { wanted -> if (e.onMyList != wanted) return false }
            if (f.quality.isNotEmpty() && f.quality.none { it.lowercase() in e.quality }) return false
            f.friendsSeen?.let { wanted -> if (e.friendsSeen != wanted) return false }
            return true
        }

        fun sorted(entries: List<Entry>, sort: Sort, lang: String): List<Entry> {
            // Kotlin's sorts are stable: ties keep the row's own order.
            fun <T : Comparable<T>> descending(key: (Entry) -> T?) =
                compareBy<Entry, T?>(nullsLast(reverseOrder())) { key(it) }
            fun <T : Comparable<T>> ascending(key: (Entry) -> T?) =
                compareBy<Entry, T?>(nullsLast(naturalOrder())) { key(it) }
            val comparator: Comparator<Entry> = when (sort) {
                // A row knows no popularity: its own order (rows do not offer it)
                Sort.RECOMMENDED, Sort.POPULAR, Sort.LIST_ADDED -> compareBy { it.index }
                Sort.MATCH -> descending { it.match }
                Sort.ADDED -> descending { it.addedAt }
                Sort.RELEASED -> descending { it.year }
                Sort.RATING -> descending { it.rating }
                Sort.ROTTEN_TOMATOES -> compareBy<Entry, Int?>(nullsLast(reverseOrder())) { it.card.rating?.rtCritics }
                    .thenBy(nullsLast(reverseOrder())) { it.card.rating?.rtAudience }
                Sort.IMDB -> descending { it.card.rating?.imdb }
                Sort.FRIENDS -> descending { it.friendsAverage }
                Sort.SHORTEST -> ascending { it.runtime?.takeIf { r -> r > 0 } }
                Sort.LONGEST -> descending { it.runtime?.takeIf { r -> r > 0 } }
                Sort.TITLE -> {
                    val collator = Collator.getInstance(if (lang == "en") Locale.ENGLISH else Locale.forLanguageTag("da"))
                    Comparator { a, b -> collator.compare(a.card.title, b.card.title) }
                }
            }
            return entries.sortedWith(comparator)
        }

        /** What the filter sheet can offer, counted over the whole row before filtering. */
        fun facets(entries: List<Entry>): Facets {
            fun <K> counts(keys: (Entry) -> Iterable<K>): Map<K, Int> =
                entries.flatMap { keys(it).distinct() }.groupingBy { it }.eachCount()
                    .entries.sortedByDescending { it.value }.associate { it.key to it.value }
            return Facets(
                genres = counts { it.genres },
                decades = entries.mapNotNull { it.year?.let { y -> y / 10 * 10 } }.groupingBy { it }.eachCount()
                    .toSortedMap(reverseOrder()),
                languages = counts { listOfNotNull(it.language) },
                quality = counts { e -> Badges.QUALITY.filter { it in e.quality } },
            )
        }
    }
}
