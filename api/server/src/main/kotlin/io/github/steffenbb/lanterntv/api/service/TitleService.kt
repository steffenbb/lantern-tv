package io.github.steffenbb.lanterntv.api.service

import com.github.benmanes.caffeine.cache.Ticker
import io.github.steffenbb.lanterntv.api.auth.ApiProblem
import io.github.steffenbb.lanterntv.api.auth.Identity
import io.github.steffenbb.lanterntv.api.cache.TtlCache
import io.github.steffenbb.lanterntv.api.mapping.Audience
import io.github.steffenbb.lanterntv.api.mapping.Cards
import io.github.steffenbb.lanterntv.api.mapping.Collections
import io.github.steffenbb.lanterntv.api.mapping.Formats
import io.github.steffenbb.lanterntv.api.mapping.Tracking
import io.github.steffenbb.lanterntv.api.model.BookAdaptation
import io.github.steffenbb.lanterntv.api.model.BrandRef
import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.CollectionRef
import io.github.steffenbb.lanterntv.api.model.Episode
import io.github.steffenbb.lanterntv.api.model.FriendActivity
import io.github.steffenbb.lanterntv.api.model.MyState
import io.github.steffenbb.lanterntv.api.model.Person
import io.github.steffenbb.lanterntv.api.model.mergedById
import io.github.steffenbb.lanterntv.api.model.SeasonEpisodes
import io.github.steffenbb.lanterntv.api.model.SeasonSummary
import io.github.steffenbb.lanterntv.api.model.TitleDetail
import io.github.steffenbb.lanterntv.api.model.Trailer
import io.github.steffenbb.lanterntv.api.model.Why
import io.github.steffenbb.lanterntv.api.model.WhyFriends
import io.github.steffenbb.lanterntv.api.model.WhyTitle
import io.github.steffenbb.lanterntv.api.silo.SiloClient
import io.github.steffenbb.lanterntv.api.silo.SiloEpisode
import io.github.steffenbb.lanterntv.api.silo.SiloItem
import io.github.steffenbb.lanterntv.api.silo.SiloItemDetail
import io.github.steffenbb.lanterntv.api.silo.SiloNotFound
import io.github.steffenbb.lanterntv.api.silo.SiloSeason
import io.github.steffenbb.lanterntv.api.lanterntrack.ThSmall
import io.github.steffenbb.lanterntv.api.lanterntrack.TrackClient
import io.github.steffenbb.lanterntv.api.lanterntrack.TrackNotFound
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import org.slf4j.LoggerFactory
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.hours

/** A title's page, its seasons' episodes, and why it is suggested. */
class TitleService(
    private val track: TrackClient,
    private val silo: SiloClient,
    private val overlay: Overlay,
    ticker: Ticker = Ticker.systemTicker(),
    /** Theme songs for title pages (null: none). */
    private val themes: ThemeSongs? = null,
) {
    private val log = LoggerFactory.getLogger(TitleService::class.java)

    /** A season's episodes without anyone's progress, shared by every user for 6 h. */
    private val episodes = TtlCache<String, List<SiloEpisode>>(ttl = 6.hours, maxSize = 1_000, ticker = ticker)

    /**
     * The trailer a card may preview by profile and content id: the local one
     * (with the YouTube key beside it), else the YouTube trailer. Scoped per
     * profile so local trailer metadata never leaks across visibility boundaries.
     */
    private val previews = TtlCache<String, Trailer>(ttl = 6.hours, maxSize = 20_000, ticker = ticker)

    /** Short per-profile cache of assembled title pages (reused by ExtrasService.buildCast and rapid reopens). */
    private val titleDetails = TtlCache<String, TitleDetail>(ttl = kotlin.time.Duration.parse("60s"), maxSize = 500, ticker = ticker)

    fun invalidate(identity: Identity) {
        val prefix = "${identity.cacheKey}|"
        titleDetails.invalidateIf { it.startsWith(prefix) }
    }

    fun invalidateAll() {
        titleDetails.invalidateIf { true }
        episodes.invalidateIf { true }
        previews.invalidateIf { true }
    }

    suspend fun title(identity: Identity, id: String): TitleDetail {
        val cacheKey = "${identity.cacheKey}|${identity.lang}|${identity.clientFamily}|$id"
        return titleDetails.get(cacheKey) { buildTitle(identity, id) }
    }

    private suspend fun buildTitle(identity: Identity, id: String): TitleDetail = supervisorScope {
        val audience = Audience(identity.clientFamily, identity.lang)
        val fromTrack = async { attempt(log, "Lantern Track title") { track.title(identity.trackUser, id, identity.lang) } }
        val fromSilo = async { attempt(log, "Silo title") { silo.item(identity.silo, id) } }
        val earlySeasons = if (id.startsWith("series-")) async { attempt(log, "Silo seasons") { silo.seasons(identity.silo, id) } } else null

        val th = fromTrack.await().getOrNull()
        val siloResult = fromSilo.await()
        val detail = siloResult.getOrNull()
        if (th == null && detail == null) {
            val thMissing = fromTrack.await().exceptionOrNull() is TrackNotFound
            val siloMissing = siloResult.exceptionOrNull() is SiloNotFound
            if (thMissing && siloMissing) throw ApiProblem(404, "not_found")
            throw ApiProblem(502, "upstream_unavailable")
        }
        val isSeries = detail?.type == "series" || th?.mediaType == "tv" || id.startsWith("series-")
        val seasons: List<SiloSeason> = when {
            detail == null || !isSeries -> emptyList()
            earlySeasons != null -> earlySeasons.await().getOrNull().orEmpty()
            else -> attempt(log, "Silo seasons") { silo.seasons(identity.silo, id) }.getOrNull().orEmpty()
        }

        val siloItem = detail?.asItem()
        var card = when {
            th != null -> Cards.overlay(Cards.fromTrack(th.asCard(), audience, hero = true), siloItem, wide = true)
            else -> Cards.fromSilo(siloItem!!, audience).copy(overview = detail.overview)
        }
        val played = detail?.userData?.played == true || detail?.userState?.played == true
        val position = (detail?.positionSeconds ?: detail?.userData?.positionSeconds)?.takeIf { it > 0 && !played }
        val duration = detail?.durationSeconds ?: detail?.userData?.durationSeconds
        val playId = detail?.playContentId?.ifBlank { null } ?: detail?.contentId
        if (detail != null) {
            card = card.copy(
                originalTitle = card.originalTitle ?: detail.originalTitle?.takeIf { it.isNotBlank() && it != card.title },
                progress = Cards.progressOf(position, duration) ?: card.progress,
                action = Action.Play(playId ?: id, position?.toLong()),
                // Silo's own item answers now; Lantern Track's copy is from its last catalog read
                rating = Cards.withSiloRatings(card.rating, detail.ratingImdb, detail.ratingTmdb, detail.ratingRtCritic, detail.ratingRtAudience),
            )
        }

        val external = Cards.externalRatings(th?.ratingsDetail.orEmpty(), card.rating)
        external.firstOrNull { it.source == "rt_critics" }?.state?.let { state ->
            card = card.copy(rating = card.rating?.copy(rtState = state))
        }

        val youtubeTrailer = detail?.let { trailerOf(it) }
        val localTrailer = detail?.let { Formats.localTrailer(it) }?.copy(youtubeKey = youtubeTrailer?.key)
        val preview = previewOf(localTrailer, youtubeTrailer)
        if (preview != null) card = card.copy(preview = preview)
        detail?.let { previews.put(previewKey(identity, id), preview ?: NO_PREVIEW) }
        // A film series: Lantern Track's (every film, requestable ones too), else Silo's box set
        // (Silo is only asked when Lantern Track could not say: it knows when a film is in no series.)
        val (theme, series) = coroutineScope {
            val themeJob = async {
                themes?.let { attempt(log, "Theme song") { it.of(detail, isSeries, th?.tmdbId) }.getOrNull() }
            }
            val seriesJob = async {
                th?.collectionBox?.takeIf { it.parts.size >= 2 }?.let { Collections.fromTrack(it, audience) }
                    ?: if (detail != null && !isSeries && (th == null || th.collection != null)) {
                        attempt(log, "Silo box set") { silo.itemBoxSet(identity.silo, id) }.getOrNull()
                            ?.let { Collections.fromSilo(it, id, audience) }
                    } else {
                        null
                    }
            }
            themeJob.await() to seriesJob.await()
        }

        val backdropSize = io.github.steffenbb.lanterntv.api.mapping.Images.heroBackdropSize(identity.clientFamily)
        TitleDetail(
            card = card,
            overview = th?.overview?.ifBlank { null } ?: detail?.overview?.ifBlank { null },
            tagline = detail?.tagline?.ifBlank { null },
            genres = th?.genres?.takeIf { it.isNotEmpty() } ?: detail?.genres.orEmpty(),
            runtimeMinutes = th?.runtime ?: detail?.runtime,
            ageRating = th?.contentRating ?: detail?.contentRating?.ifBlank { null },
            countries = th?.countries?.takeIf { it.isNotEmpty() } ?: detail?.countries.orEmpty(),
            // Person ids are TMDB's (what /v1/people/{id} takes): Lantern Track's by name,
            // else Silo's TMDB id; a Silo-only person id is no use there, so none.
            cast = detail?.cast?.takeIf { it.isNotEmpty() }?.take(30)?.map {
                Person(id = tmdbPersonId(it.name, it.tmdbId, th), name = it.name, character = it.character?.ifBlank { null }, photo = it.photoUrl)
            }?.mergedById() ?: th?.cast.orEmpty().map { Person(id = it.tmdbId?.ifBlank { null }, name = it.name) }.mergedById(),
            directors = detail?.crew?.filter { it.job.equals("Director", ignoreCase = true) }?.takeIf { it.isNotEmpty() }?.map {
                Person(id = tmdbPersonId(it.name, it.tmdbId, th), name = it.name, photo = it.photoUrl)
            }?.mergedById() ?: th?.directors.orEmpty().map { Person(id = it.tmdbId?.ifBlank { null }, name = it.name) }.mergedById(),
            creators = detail?.crew?.filter {
                it.job?.lowercase() in setOf("creator", "writer", "screenplay", "story", "showrunner")
            }?.map {
                Person(id = tmdbPersonId(it.name, it.tmdbId, th), name = it.name, character = it.job?.ifBlank { null }, photo = it.photoUrl)
            }?.mergedById()?.take(10).orEmpty(),
            collection = series?.first ?: th?.collection?.let { CollectionRef(it.id, it.name) },
            friendsActivity = th?.friendsActivity.orEmpty().map { FriendActivity(it.name, it.rating?.toFloat(), it.status) },
            mine = th?.mine?.let { MyState(it.score?.toFloat(), it.status) },
            moreLikeThis = th?.moreLikeThis.orEmpty().map { Cards.fromTrack(it, audience) },
            backdrops = (detail?.backdropUrls?.takeIf { it.isNotEmpty() } ?: listOfNotNull(detail?.backdropUrl?.ifBlank { null }))
                .mapNotNull { io.github.steffenbb.lanterntv.api.mapping.Images.resize(it, backdropSize) }
                .ifEmpty { listOfNotNull(io.github.steffenbb.lanterntv.api.mapping.Images.resize(th?.backdrop, backdropSize)) },
            trailer = localTrailer ?: youtubeTrailer,
            playContentId = playId,
            resumeSeconds = position?.toLong(),
            seasons = seasons.map {
                SeasonSummary(
                    number = it.seasonNumber,
                    name = it.title?.ifBlank { null },
                    episodeCount = it.episodeCount,
                    poster = it.posterUrl,
                    thumbHash = it.posterThumbhash,
                    contentId = it.contentId,
                )
            },
            inSilo = detail != null || th?.inSilo == true,
            notForMe = th?.notForMe == true || detail?.userState?.notInterested == true,
            inWatchlist = detail?.userState?.inWatchlist == true || th?.planned == true,
            sources = listOfNotNull(th?.let { "lanterntrack" }, detail?.let { "silo" }),
            formats = if (isSeries || detail == null) emptyList() else Formats.of(detail),
            versions = if (isSeries || detail == null) emptyList() else Formats.versions(detail, identity.lang),
            markers = if (isSeries) null else detail?.let { Formats.markers(it) },
            studios = brands(th?.studios.orEmpty(), detail?.studios.orEmpty()),
            networks = brands(th?.networks.orEmpty(), detail?.networks.orEmpty()),
            extras = detail?.extras.orEmpty().map { Formats.extra(it) },
            collectionRow = series?.second,
            tracking = th?.tracking?.let { Tracking.state(it) },
            following = th?.following == true,
            book = th?.book?.let { BookAdaptation(it.title, it.author?.ifBlank { null }, it.year, it.cover, it.workId) },
            externalRatings = external,
            theme = theme,
            keywords = th?.keywords.orEmpty(),
            language = th?.language?.ifBlank { null } ?: detail?.originalLanguage?.ifBlank { null },
        )
    }

    private fun previewKey(identity: Identity, id: String) = "${identity.cacheKey}|$id"

    /** The trailer a card may preview for [identity]: known once its title page was read (or warmed), else null. */
    fun cachedPreview(identity: Identity, id: String): Trailer? =
        previews.getIfPresent(previewKey(identity, id))?.takeIf { it !== NO_PREVIEW }

    /** Titles whose preview is being looked up now (per profile), so a page asked twice warms them once. */
    private val warming = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /**
     * Looks up the previews of [ids] not known yet (Silo's title pages, at
     * most [WARM_MAX] at a time, in [scope]), so the next page has them.
     */
    fun warmPreviews(identity: Identity, ids: List<String>, scope: kotlinx.coroutines.CoroutineScope) {
        val missing = ids.asSequence()
            .filter { it.startsWith("movie-") || it.startsWith("series-") }
            .map { it to previewKey(identity, it) }
            .filter { (_, key) -> previews.getIfPresent(key) == null && warming.add(key) }
            .take(WARM_MAX)
            .toList()
        if (missing.isEmpty()) return
        scope.launch {
            try {
                for ((id, key) in missing) {
                    val read = attempt(log, "Silo preview") { silo.item(identity.silo, id) }
                    // Not on the server: nothing to preview (asked again in 6 h); other failures: next page.
                    if (read.exceptionOrNull() is SiloNotFound) previews.put(key, NO_PREVIEW)
                    val detail = read.getOrNull() ?: continue
                    val youtube = trailerOf(detail)
                    val local = Formats.localTrailer(detail)?.copy(youtubeKey = youtube?.key)
                    previews.put(key, previewOf(local, youtube) ?: NO_PREVIEW)
                }
            } finally {
                warming.removeAll(missing.map { it.second }.toSet())
            }
        }
    }

    suspend fun season(identity: Identity, seriesId: String, number: Int): SeasonEpisodes {
        val key = "$seriesId|$number|${identity.lang}"
        val cached = episodes.getIfPresent(key)
        val list: List<SiloEpisode>
        val progress: Map<String, Triple<Double?, Double?, Boolean>>
        if (cached == null) {
            val fresh = try {
                silo.episodes(identity.silo, seriesId, number)
            } catch (e: SiloNotFound) {
                throw ApiProblem(404, "not_found")
            }
            episodes.put(key, fresh.map { it.copy(userData = null) })
            list = fresh
            progress = fresh.associate { e ->
                e.contentId to Triple(e.userData?.positionSeconds, e.userData?.durationSeconds, e.userData?.played == true)
            }
        } else {
            val lookup = overlay.lookup(identity, cached.map { it.contentId })
            // Shared episode lists are only shown to profiles Silo shows them to; fail closed when overlay is incomplete.
            if (cached.isNotEmpty() && !lookup.complete) {
                val fresh = try {
                    silo.episodes(identity.silo, seriesId, number)
                } catch (e: SiloNotFound) {
                    throw ApiProblem(404, "not_found")
                }
                list = fresh
                progress = fresh.associate { e ->
                    e.contentId to Triple(e.userData?.positionSeconds, e.userData?.durationSeconds, e.userData?.played == true)
                }
            } else {
                if (cached.isNotEmpty() && lookup.found.isEmpty()) throw ApiProblem(404, "not_found")
                // Filter strictly to episodes Silo confirmed visible to this profile (prevents partial-visibility leak).
                list = if (cached.isEmpty()) cached else cached.filter { it.contentId in lookup.found }
                progress = lookup.found.mapValues { (_, i) ->
                    Triple(i.positionSeconds, i.durationSeconds, i.userState?.played == true)
                }
            }
        }
        // The next one up: the first episode not played; unseen episodes after it are spoilers
        val nextUp = list.indexOfFirst { progress[it.contentId]?.third != true }.takeIf { it >= 0 } ?: list.size
        return SeasonEpisodes(
            seriesId = seriesId,
            number = number,
            watchedCount = list.count { progress[it.contentId]?.third == true },
            episodes = list.mapIndexed { index, e ->
                val (position, duration, played) = progress[e.contentId] ?: Triple(null, null, false)
                Episode(
                    id = e.contentId,
                    number = e.episodeNumber,
                    title = e.title?.ifBlank { null },
                    overview = e.overview?.ifBlank { null },
                    still = e.stillUrl,
                    thumbHash = e.stillThumbhash,
                    runtimeMinutes = e.runtime,
                    airDate = e.airDate,
                    progress = if (played) 1f else Cards.progressOf(position, duration),
                    watched = played,
                    resumeSeconds = if (played) null else position?.toLong()?.takeIf { it > 0 },
                    spoiler = !played && index > nextUp,
                    fileId = e.fileId?.ifBlank { null },
                )
            },
        )
    }

    suspend fun why(identity: Identity, id: String, ai: Boolean): Why {
        val found = track.why(identity.trackUser, id, identity.lang, ai)
        fun small(s: ThSmall?) = s?.let { WhyTitle(it.id, it.title ?: it.id, it.year, it.poster?.let { p -> io.github.steffenbb.lanterntv.api.mapping.Images.resize(p, io.github.steffenbb.lanterntv.api.mapping.Images.posterSize(identity.clientFamily)) }) }
        return Why(
            id = found.id,
            match = found.match?.roundToInt(),
            points = found.points,
            like = small(found.like),
            also = small(found.also),
            friends = found.friends?.avg?.let { WhyFriends(it.toFloat(), found.friends.names) },
            rating = found.rating?.toFloat(),
            votes = found.votes,
            picked = found.picked,
            sentence = found.sentence?.ifBlank { null },
        )
    }

    companion object {
        private val NO_PREVIEW = Trailer(site = "none")

        /** Silo title pages looked up per page for previews. */
        const val WARM_MAX = 6

        /** What a card previews: the local trailer (carrying the YouTube key), else the YouTube trailer. */
        fun previewOf(local: Trailer?, youtube: Trailer?): Trailer? = local ?: youtube

        /** Lantern Track's brands (ids, logos) when it has them, else Silo's names. */
        fun brands(fromTrack: List<io.github.steffenbb.lanterntv.api.lanterntrack.ThBrandRef>, fromSilo: List<String>): List<BrandRef> =
            fromTrack.takeIf { it.isNotEmpty() }?.map { BrandRef(it.id?.ifBlank { null }, it.name, it.logo?.ifBlank { null }) }
                ?: fromSilo.filter { it.isNotBlank() }.distinct().map { BrandRef(name = it) }

        /** A person's TMDB id: Lantern Track's for the same name, else Silo's TMDB id, else null. */
        fun tmdbPersonId(name: String, siloTmdbId: String?, th: io.github.steffenbb.lanterntv.api.lanterntrack.ThTitle?): String? {
            val key = name.trim().lowercase()
            val known = th?.let { (it.cast + it.directors).firstOrNull { p -> p.name.trim().lowercase() == key }?.tmdbId }
            return known?.ifBlank { null } ?: siloTmdbId?.trim()?.ifBlank { null }
        }

        /** The first official YouTube trailer, else any YouTube trailer, else any YouTube video. */
        fun trailerOf(detail: SiloItemDetail): Trailer? {
            val youtube = detail.videos.filter { it.site.equals("YouTube", ignoreCase = true) && !it.siteKey.isNullOrBlank() }
            val pick = youtube.firstOrNull { it.isOfficial && it.kind.equals("Trailer", ignoreCase = true) }
                ?: youtube.firstOrNull { it.kind.equals("Trailer", ignoreCase = true) }
                ?: youtube.firstOrNull { it.isOfficial }
                ?: return null
            return Trailer(site = "YouTube", key = pick.siteKey!!, name = pick.name)
        }
    }
}

/** The card-level part of a Silo title page, for the overlay and Silo-only cards. */
fun SiloItemDetail.asItem() = SiloItem(
    contentId = contentId,
    type = type,
    title = title,
    originalTitle = originalTitle,
    year = year,
    overview = overview,
    genres = genres,
    runtime = runtime,
    originalLanguage = originalLanguage,
    contentRating = contentRating,
    posterUrl = posterUrl,
    posterThumbhash = posterThumbhash,
    backdropUrl = backdropUrl,
    backdropThumbhash = backdropThumbhash,
    logoUrl = logoUrl,
    positionSeconds = positionSeconds ?: userData?.positionSeconds,
    durationSeconds = durationSeconds ?: userData?.durationSeconds,
    playContentId = playContentId,
    ratingImdb = ratingImdb,
    ratingTmdb = ratingTmdb,
    ratingRtCritic = ratingRtCritic,
    ratingRtAudience = ratingRtAudience,
    overlay = overlay,
    userState = userState ?: userData?.let { io.github.steffenbb.lanterntv.api.silo.SiloUserState(played = it.played, watchlistKnown = false) },
)

