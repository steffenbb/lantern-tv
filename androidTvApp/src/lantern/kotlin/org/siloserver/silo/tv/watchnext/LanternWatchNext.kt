package org.siloserver.silo.tv.watchnext

// Lantern glue for the launcher's "Fortsæt med at se" (Watch Next) row,
// following https://developer.android.com/training/tv/discovery/guidelines-app-developers:
// one card per series (what is under way before what is next), the next
// episode of a series opens Lantern's title page, new episodes of series the
// profile is caught up on come as "New" cards, and a finished title leaves
// with the next sync (Silo's own rows drop it). The sync runs when playback
// ends, after five minutes paused ([LanternWatchNextPause]), on profile
// choice and hourly; a profile switch or sign-out clears it (WatchNextSeeder.clear).

import android.content.Context
import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Page
import io.github.steffenbb.lanterntv.core.net.LanternApi
import io.github.steffenbb.lanterntv.core.net.PageFetch
import io.github.steffenbb.lanterntv.core.net.getOrNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.Koin
import org.siloserver.silo.common.i18n.UiText
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId

/** The Watch Next row's Lantern touches; the worker calls [refine] before writing and [afterSync] after. */
class LanternWatchNext(
    private val context: Context,
    private val pages: suspend (String) -> Page?,
) {
    suspend fun refine(fields: List<WatchNextProgramFields>): List<WatchNextProgramFields> {
        val base = WatchNextSelection.onePerSeries(fields).map(WatchNextSelection::withLanternLink)
        val fresh = withTimeoutOrNull(10_000) { pages("new") }?.let(WatchNextSelection::newEpisodeCards).orEmpty()
        return WatchNextSelection.withNew(base, fresh.mapNotNull(WatchNextSelection::newField))
    }

    /** The "Lantern" preview channel with "Til dig" (Android TV's home; Google TV shows no app channels). */
    suspend fun afterSync() {
        val home = withTimeoutOrNull(10_000) { pages("home") } ?: return
        LanternPreviewChannel.publish(context, WatchNextSelection.forYou(home))
    }

    companion object {
        fun from(context: Context, koin: Koin): LanternWatchNext? {
            val api = koin.getOrNull<LanternApi>() ?: return null
            val pageRepo = koin.getOrNull<io.github.steffenbb.lanterntv.core.data.PageRepository>()
            return LanternWatchNext(context.applicationContext) { id ->
                when (val fetch = api.page(id).getOrNull()) {
                    is PageFetch.Modified -> fetch.page
                    is PageFetch.Partial -> fetch.page ?: pageRepo?.observe(id)?.value?.page
                    PageFetch.NotModified -> pageRepo?.observe(id)?.value?.page
                    null -> null
                }
            }
        }
    }
}

/** How Lantern picks the Watch Next cards (pure, for tests). */
object WatchNextSelection {
    const val WATCH_NEXT_TYPE_NEW = 2
    const val MAX_NEW = 5
    const val MAX_FOR_YOU = 12
    private const val TITLE_LINK = "silo://lantern/title/"

    /** One card per series: one under way before the next one up, else the most recently watched. Order kept. */
    fun onePerSeries(fields: List<WatchNextProgramFields>): List<WatchNextProgramFields> {
        val best = LinkedHashMap<String, WatchNextProgramFields>()
        for (f in fields) {
            val key = f.groupKey ?: f.externalId
            val held = best[key]
            if (held == null || better(f, held)) best[key] = f
        }
        val kept = best.values.toSet()
        return fields.filter { it in kept }
    }

    private fun better(a: WatchNextProgramFields, b: WatchNextProgramFields): Boolean {
        val aContinue = a.watchNextType == WatchNextProgramMapper.WATCH_NEXT_TYPE_CONTINUE
        val bContinue = b.watchNextType == WatchNextProgramMapper.WATCH_NEXT_TYPE_CONTINUE
        if (aContinue != bContinue) return aContinue
        return (a.lastEngagementTimeMs ?: 0) > (b.lastEngagementTimeMs ?: 0)
    }

    /** A next-up card opens Lantern's title page of its series (a card under way keeps playing). */
    fun withLanternLink(f: WatchNextProgramFields): WatchNextProgramFields =
        if (f.intentUri.startsWith("silo://item/")) {
            f.copy(intentUri = TITLE_LINK + encode(f.groupKey ?: f.intentUri.removePrefix("silo://item/")))
        } else {
            f
        }

    /** lantern-tv-api's "Nye afsnit" cards (page "new", row kind "new_episodes"). */
    fun newEpisodeCards(page: Page): List<Card> =
        page.rows.filter { it.kind.substringBefore(':') == "new_episodes" }.flatMap { it.items }

    /** "Til dig" for the preview channel: the home page's for-you row, else its hero. */
    fun forYou(page: Page): List<Card> {
        val row = page.rows.firstOrNull { it.kind.substringBefore(':') == "foryou" }?.items
        val cards = row ?: page.hero?.items.orEmpty()
        return cards.filter { it.kind == CardKind.MOVIE || it.kind == CardKind.SERIES }.take(MAX_FOR_YOU)
    }

    /** A "New" card for an episode or movie the profile has not seen. */
    fun newField(card: Card): WatchNextProgramFields? {
        val art = card.artwork.still ?: card.artwork.backdrop ?: card.artwork.poster ?: return null
        val portrait = art == card.artwork.poster
        val play = card.action as? Action.Play
        val playType = if (card.kind == CardKind.MOVIE) "movie" else "episode"
        val link = if (play != null) "silo://play/${play.id}?type=$playType" else TITLE_LINK + encode(card.id)
        return WatchNextProgramFields(
            externalId = "lantern_new:${card.id}",
            title = UiText.Raw(card.title),
            episodeTitle = card.episodeTitle?.let { UiText.Raw(it) },
            watchNextType = WATCH_NEXT_TYPE_NEW,
            programType = if (card.kind == CardKind.MOVIE) WatchNextProgramMapper.PROGRAM_TYPE_MOVIE else WatchNextProgramMapper.PROGRAM_TYPE_TV_EPISODE,
            posterArtUri = art,
            posterArtAspectRatio = if (portrait) WatchNextProgramMapper.ASPECT_RATIO_2_3 else WatchNextProgramMapper.ASPECT_RATIO_16_9,
            lastEngagementTimeMs = card.date?.let(::epochMillis),
            intentUri = link,
            groupKey = "lantern:${card.id}",
            groupTitle = card.title,
        )
    }

    /** [fresh] new-episode cards after [base], deduplicated by ID (not title); at most [MAX_NEW]. */
    fun withNew(base: List<WatchNextProgramFields>, fresh: List<WatchNextProgramFields>): List<WatchNextProgramFields> {
        val knownIds = buildSet {
            base.forEach { f ->
                add(f.externalId)
                add(f.externalId.substringAfter(':'))
                f.groupKey?.let { key ->
                    add(key)
                    add(key.removePrefix("lantern:"))
                }
            }
        }
        val added = fresh
            .filter { f ->
                val rawGroup = f.groupKey?.removePrefix("lantern:")
                val rawId = f.externalId.substringAfter(':')
                f.externalId !in knownIds &&
                    rawId !in knownIds &&
                    (f.groupKey == null || (f.groupKey !in knownIds && rawGroup !in knownIds))
            }
            .distinctBy { it.groupKey ?: it.externalId }
            .take(MAX_NEW)
        return base + added
    }

    /** A path segment, percent-encoded (pure JVM, unlike Uri.encode). */
    fun encode(segment: String): String = java.net.URLEncoder.encode(segment, Charsets.UTF_8.name()).replace("+", "%20")

    /** An ISO 8601 date-time or date as epoch millis. */
    fun epochMillis(iso: String): Long? = runCatching { OffsetDateTime.parse(iso).toInstant().toEpochMilli() }.getOrNull()
        ?: runCatching { Instant.parse(iso).toEpochMilli() }.getOrNull()
        ?: runCatching { LocalDate.parse(iso).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }.getOrNull()
}

/**
 * Five minutes paused counts as leaving for the launcher: the Watch Next row
 * syncs then (the guidelines' "update on pause"). The TV player tells it
 * when playback pauses or plays on, and cancels it in onCleared().
 */
object LanternWatchNextPause {
    const val PAUSE_MILLIS = 5 * 60_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var timer: Job? = null

    @Synchronized
    fun playing(isPlaying: Boolean) {
        timer?.cancel()
        timer = if (isPlaying) {
            null
        } else {
            scope.launch {
                delay(PAUSE_MILLIS)
                runCatching { org.koin.core.context.GlobalContext.getOrNull()?.getOrNull<WatchNextSeeder>()?.seedNow() }
            }
        }
    }

    @Synchronized
    fun cancel() {
        timer?.cancel()
        timer = null
    }
}
