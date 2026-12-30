package io.github.steffenbb.lanterntv.api.service

import com.github.benmanes.caffeine.cache.Ticker
import io.github.steffenbb.lanterntv.api.auth.ApiProblem
import io.github.steffenbb.lanterntv.api.auth.Identity
import io.github.steffenbb.lanterntv.api.cache.TtlCache
import io.github.steffenbb.lanterntv.api.mapping.Audience
import io.github.steffenbb.lanterntv.api.mapping.Cards
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Hero
import io.github.steffenbb.lanterntv.api.model.Page
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.api.silo.SiloClient
import io.github.steffenbb.lanterntv.api.silo.SiloItem
import io.github.steffenbb.lanterntv.api.lanterntrack.ThPage
import io.github.steffenbb.lanterntv.api.lanterntrack.TrackClient
import io.github.steffenbb.lanterntv.api.lanterntrack.TrackNotFound
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import org.slf4j.LoggerFactory
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Home, Film and Serier: Lantern Track's rows and hero, Silo's continue
 * watching row first, and Silo's live state laid over the cards near the top.
 */
class PageService(
    private val track: TrackClient,
    private val silo: SiloClient,
    private val overlay: Overlay,
    ticker: Ticker = Ticker.systemTicker(),
    /** A title's preview trailer when known already for this profile (TitleService.cachedPreview). */
    private val previewOf: (Identity, String) -> io.github.steffenbb.lanterntv.api.model.Trailer? = { _, _ -> null },
    /** Looks up previews not known yet for the next time (TitleService.warmPreviews); never waits. */
    private val warmPreviews: (Identity, List<String>) -> Unit = { _, _ -> },
) {
    private val log = LoggerFactory.getLogger(PageService::class.java)
    private val writeLock = Any()
    private val nextGen = AtomicLong(1L)
    private val globalPageGen = AtomicLong(0L)
    private val globalContinueGen = AtomicLong(0L)
    private val pageGens = TtlCache<String, Long>(ttl = 24.hours, maxSize = 20_000, ticker = ticker)
    private val continueGens = TtlCache<String, Long>(ttl = 24.hours, maxSize = 20_000, ticker = ticker)

    /** Lantern Track's pages, 5 min per profile, page and language; weighed by their cards. */
    private val trackPages = TtlCache<String, ThPage>(
        ttl = 5.minutes, maxSize = TRACK_PAGES_WEIGHT, ticker = ticker, weigher = { _, p -> weightOf(p) },
    )

    /**
     * The last page Lantern Track gave each profile (12 h, kept through
     * invalidations), served marked stale when it fails rather than a page
     * with nothing but continue watching.
     */
    private val lastGood = TtlCache<String, ThPage>(
        ttl = 12.hours, maxSize = LAST_GOOD_WEIGHT, ticker = ticker, weigher = { _, p -> weightOf(p) },
    )

    /** Silo's continue watching per profile (and limit), 20 s; playback and marks forget it ([invalidate]). */
    private val continueCache = TtlCache<String, List<SiloItem>>(ttl = 20.seconds, maxSize = 5_000, ticker = ticker)

    /**
     * Each profile's page as last sent (30 s, like the overlay's live state),
     * with what it was built from: asked again with the same Lantern Track
     * page, continue watching and overlay epoch, it is sent as it is, ETag
     * and all, without building or encoding it again. Weighed by JSON length.
     */
    private val answers = TtlCache<String, PageAnswer>(
        ttl = 30.seconds, maxSize = ANSWERS_WEIGHT, ticker = ticker, weigher = { _, a -> a.json.length },
    )

    private fun pageKey(identity: Identity, page: String) = "${identity.cacheKey}|$page|${identity.lang}|${identity.clientFamily}"

    private fun trackKey(identity: Identity, page: String) = "${identity.cacheKey}|$page|${identity.lang}"

    private fun pageGenLocked(identity: Identity): Pair<Long, Long> =
        globalPageGen.get() to (pageGens.getIfPresent(identity.cacheKey) ?: 0L)

    private fun continueGenLocked(identity: Identity): Pair<Long, Long> =
        globalContinueGen.get() to (continueGens.getIfPresent(identity.cacheKey) ?: 0L)

    suspend fun trackPage(identity: Identity, page: String): ThPage {
        val key = trackKey(identity, page)
        val startGen = synchronized(writeLock) { pageGenLocked(identity) }
        return trackPages.get(key) {
            track.page(identity.trackUser, page, identity.lang).also { fetched ->
                synchronized(writeLock) {
                    if (pageGenLocked(identity) == startGen) lastGood.put(key, fetched)
                }
            }
        }
    }

    /** Titles the app reported finished, per profile, until Lantern Track's pages know (6 h). */
    private val finishedIds = TtlCache<String, Set<String>>(ttl = 6.hours, maxSize = 20_000, ticker = ticker)

    /** The app played [ids] to the end: they leave this profile's rows at once. */
    fun noteFinished(identity: Identity, ids: Collection<String>) {
        if (ids.isEmpty()) return
        synchronized(writeLock) {
            finishedIds.put(identity.cacheKey, finished(identity) + ids)
        }
    }

    fun finished(identity: Identity): Set<String> = finishedIds.getIfPresent(identity.cacheKey).orEmpty()

    /** Forget a user's pages and continue watching, after they told Lantern Track something or played. */
    fun invalidate(identity: Identity) {
        val prefix = "${identity.cacheKey}|"
        synchronized(writeLock) {
            pageGens.put(identity.cacheKey, nextGen.incrementAndGet())
            continueGens.put(identity.cacheKey, nextGen.incrementAndGet())
            trackPages.invalidateIf { it.startsWith(prefix) }
            continueCache.invalidateIf { it.startsWith(prefix) }
            answers.invalidateIf { it.startsWith(prefix) }
        }
    }

    /** Forget only continue watching and rendered page answers on periodic progress ticks. */
    fun invalidateContinue(identity: Identity) {
        val prefix = "${identity.cacheKey}|"
        synchronized(writeLock) {
            continueGens.put(identity.cacheKey, nextGen.incrementAndGet())
            continueCache.invalidateIf { it.startsWith(prefix) }
            answers.invalidateIf { it.startsWith(prefix) }
        }
    }

    /** Forget all cached pages, continue watching, and rendered answers across all profiles (e.g. after admin rebuild). */
    fun invalidateAll() {
        synchronized(writeLock) {
            globalPageGen.incrementAndGet()
            globalContinueGen.incrementAndGet()
            trackPages.invalidateIf { true }
            continueCache.invalidateIf { true }
            answers.invalidateIf { true }
        }
    }

    /** Silo's continue watching items, or an empty list when it has none (throws on failure). */
    suspend fun continueItems(identity: Identity, limit: Int = 20): List<SiloItem> =
        continueCache.get("${identity.cacheKey}|$limit") {
            val section = silo.homeSections(identity.silo, itemLimit = minOf(limit, 20))
                .firstOrNull { it.sectionType == CONTINUE_SECTION }
                ?: return@get emptyList()
            if (section.hasMore && limit > section.items.size) {
                silo.sectionItems(identity.silo, section.id, itemLimit = minOf(limit, 100)).items
            } else {
                section.items.take(limit)
            }
        }

    fun continueTitle(lang: String) = if (lang == "en") "Continue watching" else "Fortsæt med at se"

    /**
     * The page as it goes to the app. When Lantern Track fails, the last page
     * it gave this profile is used and the answer is [PageAnswer.stale]; with
     * no such page, a continue watching row alone is not passed off as the
     * page: [PageUnavailable] carries it as `partial` (an app that holds a
     * page keeps it).
     */
    suspend fun answer(identity: Identity, page: String, encode: (Page) -> String): PageAnswer = supervisorScope {
        val (startPageGen, startContinueGen) = synchronized(writeLock) {
            pageGenLocked(identity) to continueGenLocked(identity)
        }
        val startOverlayEpoch = overlay.epoch(identity)
        val fromTrack = async { attempt(log, "Lantern Track page") { trackPage(identity, page) } }
        val fromSilo = if (page == "home") async { attempt(log, "Silo continue watching") { continueItems(identity) } } else null
        val th = fromTrack.await()
        val continueItems = fromSilo?.await()?.getOrNull().orEmpty()

        var thPage = th.getOrNull()
        var stale = false
        if (thPage == null) {
            val failure = th.exceptionOrNull()
            if (failure is TrackNotFound && failure.code == "unknown_user") {
                return@supervisorScope PageAnswer.of(encode(Page(id = page, rows = emptyList(), lang = identity.lang)), "", stale = false)
            }
            thPage = lastGood.getIfPresent(trackKey(identity, page))
            stale = thPage != null
            if (thPage == null) {
                if (continueItems.isEmpty()) throw ApiProblem(502, "upstream_unavailable")
                throw PageUnavailable(build(identity, page, null, continueItems, stale = false))
            }
        }

        val fingerprint = listOf(
            thPage.generatedAt.orEmpty(),
            System.identityHashCode(thPage),
            continueItems.hashCode(),
            overlay.epoch(identity),
            finished(identity).hashCode(),
            // Previews looked up since (warmPreviews) belong on the next page.
            (thPage.hero.asSequence() + thPage.rows.asSequence().flatMap { it.items }).count { previewOf(identity, it.id) != null },
            stale,
        ).joinToString("|")
        val key = pageKey(identity, page)
        answers.getIfPresent(key)?.takeIf { it.fingerprint == fingerprint }?.let { return@supervisorScope it }
        val built = build(identity, page, thPage, continueItems, stale)
        PageAnswer.of(encode(built), fingerprint, stale).also { answer ->
            if (!stale) {
                synchronized(writeLock) {
                    if (
                        pageGenLocked(identity) == startPageGen &&
                        continueGenLocked(identity) == startContinueGen &&
                        overlay.epoch(identity) == startOverlayEpoch
                    ) {
                        answers.put(key, answer)
                    }
                }
            }
        }
    }

    /** The page itself (tests and callers that want the model). */
    suspend fun page(identity: Identity, page: String): Page =
        ApiJsonForPages.decodeFromString(Page.serializer(), answer(identity, page) { ApiJsonForPages.encodeToString(Page.serializer(), it) }.json)

    private suspend fun build(identity: Identity, page: String, thPage: ThPage?, continueItems: List<SiloItem>, stale: Boolean): Page {
        val audience = Audience(identity.clientFamily, identity.lang)
        var hero = thPage?.hero.orEmpty().map { Cards.fromTrack(it, audience, hero = true) }
        var rows = thPage?.rows.orEmpty().filter { it.items.isNotEmpty() }.map { row ->
            if (row.kind == GENRES_ROW) {
                CatalogService.genresRow(row, thPage?.catalog, page, identity.lang)
            } else {
                Cards.row(row, audience, itemsCursor = if (row.items.size >= PAGE_ITEMS) Cursor.encode(row.items.size) else null)
            }
        }

        // Live state for what the user sees first (titles only: genre/brand/person tiles are not Silo's).
        val near = (hero + rows.take(OVERLAY_ROWS).flatMap { it.items })
            .filter { it.kind != CardKind.MOOD && it.kind != CardKind.BRAND && it.kind != CardKind.PERSON && !it.id.startsWith("request-") }
        if (near.isNotEmpty()) {
            val live = overlay.items(identity, near.map { it.id })
            if (live.isNotEmpty()) {
                hero = hero.map { Cards.overlay(it, live[it.id], wide = true) }
                rows = rows.mapIndexed { i, row ->
                    if (i >= OVERLAY_ROWS) row
                    else row.copy(items = row.items.map { Cards.overlay(it, live[it.id], Cards.isWide(row.style)) })
                }
            }
        }

        hero = hero.map { card -> previewOf(identity, card.id)?.let { card.copy(preview = it) } ?: card }
        // Row cards preview in the TV detail area too, when their trailer is known already.
        rows = rows.map { row -> row.copy(items = row.items.map { card -> card.preview?.let { card } ?: previewOf(identity, card.id)?.let { card.copy(preview = it) } ?: card }) }
        warmPreviews(identity, (hero + rows.take(OVERLAY_ROWS).flatMap { it.items.take(PREVIEW_WARM_PER_ROW) }).filter { it.preview == null }.map { it.id })

        // "Trailere" on Nyt og kommende: only cards whose trailer is known, each with it; the rest are
        // looked up for the next page (Lantern Track leaves the trailers to us).
        rows = rows.mapNotNull { row ->
            if (baseKind(row.kind) != TRAILERS_ROW && baseKind(row.id) != TRAILERS_ROW) return@mapNotNull row
            warmPreviews(identity, row.items.filter { it.preview == null }.map { it.id })
            row.copy(items = row.items.filter { it.preview != null }).takeIf { it.items.isNotEmpty() }
        }

        // Lantern Track's "stopped films" and "unfinished" rows repeat what Fortsæt med at se shows already.
        val continuing = continueItems.flatMap { listOfNotNull(it.contentId, it.playContentId) }.toSet()
        if (continuing.isNotEmpty()) {
            rows = rows.mapNotNull { row ->
                val kind = baseKind(row.kind)
                val idKind = baseKind(row.id)
                if (kind != STOPPED_FILM_ROW && idKind != STOPPED_FILM_ROW && kind != UNFINISHED_ROW && idKind != UNFINISHED_ROW) return@mapNotNull row
                row.copy(items = row.items.filter { it.id !in continuing }).takeIf { it.items.isNotEmpty() }
            }
        }

        // Titles the app said were finished since: out of every row (rows to watch again keep them)
        val done = finished(identity)
        if (done.isNotEmpty()) {
            hero = hero.filter { it.id !in done }
            rows = rows.map { row ->
                if (baseKind(row.kind) in KEEPS_FINISHED || baseKind(row.id) in KEEPS_FINISHED) row
                else row.copy(items = row.items.filter { it.id !in done })
            }.filter { it.items.isNotEmpty() }
        }

        val continueRow = continueItems.takeIf { it.isNotEmpty() }?.let { items ->
            Row(
                id = CONTINUE_ROW,
                kind = CONTINUE_ROW,
                style = Style.CONTINUE,
                fallbackStyle = Style.LANDSCAPE,
                title = continueTitle(identity.lang),
                items = items.map { Cards.continueCard(it, audience) },
            )
        }

        return Page(
            id = page,
            hero = hero.takeIf { it.isNotEmpty() }?.let(::Hero),
            rows = listOfNotNull(continueRow) + rows,
            // An older copy, or continue watching alone: ask again soon.
            ttlSeconds = if (stale || thPage == null) STALE_TTL_SECONDS else 120,
            impressionId = thPage?.let { impressionId(identity, page, it.generatedAt) },
            tasteKnown = thPage?.tasteKnown,
            catalogReady = thPage?.catalogReady ?: true,
            lang = thPage?.lang?.ifBlank { null } ?: identity.lang,
        )
    }

    private fun impressionId(identity: Identity, page: String, generatedAt: String?): String =
        MessageDigest.getInstance("SHA-256")
            .digest("${identity.cacheKey}|$page|${generatedAt.orEmpty()}".toByteArray())
            .take(8).joinToString("") { "%02x".format(it) }

    companion object {
        const val CONTINUE_ROW = "continue"
        /** Lantern Track's genre row on Film and Serier. */
        const val GENRES_ROW = "genres"
        const val CONTINUE_SECTION = "continue_watching"
        const val OVERLAY_ROWS = 6

        /** Cards per near row whose previews are looked up ahead (the first ones a person sees). */
        const val PREVIEW_WARM_PER_ROW = 4
        /** Rows of titles to watch again: a finished title stays in them. */
        val KEEPS_FINISHED = setOf("rewatch", "comfort", "genres", "brands")
        /** Cards Lantern Track puts in a page's row; a full row may have more. */
        const val PAGE_ITEMS = 30
        /** Home, Film, Serier and "Nyt og kommende". */
        val PAGES = setOf("home", "movie", "tv", "new")

        /** Nyt og kommende's trailer row: cards need a trailer to stay. */
        const val TRAILERS_ROW = "trailers"

        /** Films stopped part way (Lantern Track): Fortsæt med at se shows those already. */
        const val STOPPED_FILM_ROW = "stopped_film"

        /** Unfinished titles (silo_collections): also deduplicated against Fortsæt med at se. */
        const val UNFINISHED_ROW = "unfinished"

        /** A row id's or kind's base: "movie.stopped_film:2" -> "stopped_film". */
        fun baseKind(value: String): String = value.substringBefore(':').substringAfterLast('.')

        /** How long an app keeps a stale or partial page before asking again. */
        const val STALE_TTL_SECONDS = 30

        /** Rough bytes a Lantern Track card holds in memory, for the caches' weights. */
        const val CARD_WEIGHT = 1_500

        // Memory budgets (-Xmx256m): about 24 + 12 MB of pages, 12 M characters of answers.
        const val TRACK_PAGES_WEIGHT = 24_000_000L
        const val LAST_GOOD_WEIGHT = 12_000_000L
        const val ANSWERS_WEIGHT = 12_000_000L

        fun weightOf(page: ThPage): Int =
            (page.hero.size + page.rows.sumOf { it.items.size + 1 } + 1) * CARD_WEIGHT
    }
}

/** A page ready to send: its JSON, a strong ETag of it, and whether Lantern Track's part is an older copy. */
class PageAnswer private constructor(val json: String, val etag: String, val fingerprint: String, val stale: Boolean) {
    companion object {
        fun of(json: String, fingerprint: String, stale: Boolean) = PageAnswer(json, etagOf(json), fingerprint, stale)

        fun etagOf(json: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(json.toByteArray())
            return "\"" + digest.take(16).joinToString("") { "%02x".format(it) } + "\""
        }
    }
}

/** Lantern Track failed and no earlier page is held: [partial] is what there is (continue watching). */
class PageUnavailable(val partial: Page) : RuntimeException("upstream_unavailable")

/** For [PageService.page] only. */
private val ApiJsonForPages = io.github.steffenbb.lanterntv.api.ResponseJson

/** A row's opaque paging cursor: an offset, base64. */
object Cursor {
    fun encode(offset: Int): String =
        java.util.Base64.getUrlEncoder().withoutPadding().encodeToString("o:$offset".toByteArray())

    fun decode(cursor: String?): Int {
        if (cursor.isNullOrBlank()) return 0
        val text = runCatching { String(java.util.Base64.getUrlDecoder().decode(cursor.trim())) }.getOrNull()
        return text?.takeIf { it.startsWith("o:") }?.removePrefix("o:")?.toIntOrNull()?.takeIf { it >= 0 }
            ?: throw ApiProblem(400, "bad_cursor")
    }
}
