package io.github.steffenbb.lanterntv.api.mapping

import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.Artwork
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.ExternalRating
import io.github.steffenbb.lanterntv.api.model.Friend
import io.github.steffenbb.lanterntv.api.model.FriendRef
import io.github.steffenbb.lanterntv.api.model.RecommendationRef
import io.github.steffenbb.lanterntv.api.model.Ratings
import io.github.steffenbb.lanterntv.api.model.Reason
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.api.silo.SiloItem
import io.github.steffenbb.lanterntv.api.silo.SiloOverlay
import io.github.steffenbb.lanterntv.api.lanterntrack.ThCard
import io.github.steffenbb.lanterntv.api.lanterntrack.ThRatingDetail
import io.github.steffenbb.lanterntv.api.lanterntrack.ThFriendRef
import io.github.steffenbb.lanterntv.api.lanterntrack.ThRow
import kotlin.math.roundToInt

/** Who the cards are drawn for: the device family and the language. */
data class Audience(val family: String, val lang: String)

object Badges {
    const val WATCHED = "watched"
    const val WATCHLIST = "watchlist"
    const val UHD = "4k"
    const val HDR = "hdr"
    const val DOLBY_VISION = "dolby_vision"
    val QUALITY = listOf(UHD, HDR, DOLBY_VISION)
}

object Cards {
    /** Rows drawn wide want a backdrop's thumbhash rather than the poster's. */
    private val wideStyles = setOf(Style.LANDSCAPE, Style.CONTINUE, Style.SPOTLIGHT, Style.HERO, Style.TRAILERS)

    private val stylesByWireName: Map<String, Style> = Style.entries.associateBy { it.wireName() }

    /** Lantern Track's style name as a [Style]; anything unknown is a poster row. */
    fun style(name: String?): Style = stylesByWireName[name?.trim()?.lowercase()] ?: Style.POSTER

    fun isWide(style: Style) = style in wideStyles

    /**
     * A row's style. A collection row is one film series with its seed: a row
     * without one (pages Lantern Track kept from before it stopped sending
     * them: "series", new seasons) is drawn as posters, new seasons as
     * landscape tiles.
     */
    fun rowStyle(th: ThRow): Style {
        val style = style(th.style)
        if (style != Style.COLLECTION || th.seed != null) return style
        return if (th.kind == "season" || th.id.substringBefore(':') == "season") Style.LANDSCAPE else Style.POSTER
    }

    fun kindOf(mediaType: String?, id: String): CardKind = when {
        mediaType == "tv" || mediaType == "series" || id.startsWith("series-") -> CardKind.SERIES
        mediaType == "episode" || id.startsWith("episode-") -> CardKind.EPISODE
        else -> CardKind.MOVIE
    }

    fun friendsAverage(card: ThCard): Float? =
        card.friends.mapNotNull { it.rating }.takeIf { it.isNotEmpty() }?.average()?.let { round1(it) }

    /** TMDB's, IMDb's, Rotten Tomatoes', Trakt's and friends' ratings of a Lantern Track card; null when none. */
    fun ratings(th: ThCard): Ratings? {
        val known = th.ratings
        val found = Ratings(
            tmdb = (known?.tmdb ?: th.rating)?.takeIf { it in 0.1..10.0 }?.let { round1(it) },
            friends = friendsAverage(th),
            imdb = known?.imdb?.takeIf { it in 0.1..10.0 }?.let { round1(it) },
            rtCritics = known?.rtCritics?.takeIf { it in 0..100 },
            rtAudience = known?.rtAudience?.takeIf { it in 0..100 },
            trakt = known?.trakt?.takeIf { it in 0..100 },
        )
        return found.takeIf { it != Ratings() }
    }

    /** [rating] with Silo's own numbers where it has them (a title page's live item). */
    fun withSiloRatings(rating: Ratings?, imdb: Double?, tmdb: Double?, rtCritic: Int?, rtAudience: Int?): Ratings? {
        val base = rating ?: Ratings()
        val found = base.copy(
            imdb = imdb?.takeIf { it in 0.1..10.0 }?.let { round1(it) } ?: base.imdb,
            tmdb = base.tmdb ?: tmdb?.takeIf { it in 0.1..10.0 }?.let { round1(it) },
            rtCritics = rtCritic?.takeIf { it in 0..100 } ?: base.rtCritics,
            rtAudience = rtAudience?.takeIf { it in 0..100 } ?: base.rtAudience,
        )
        return found.takeIf { it != Ratings() }
    }

    /** Display order of a title page's ratings; unknown sources after, by name. */
    val EXTERNAL_ORDER = listOf("rt_critics", "rt_audience", "imdb", "tmdb", "trakt")

    /** Rotten Tomatoes' state from the score: 60 % and up is fresh (critics) or upright (audience). */
    fun rtState(source: String, value: Int): String = when (source) {
        "rt_critics" -> if (value >= 60) "fresh" else "rotten"
        else -> if (value >= 60) "upright" else "spilled"
    }

    /**
     * A title page's ratings: Lantern Track's "ratings_detail", with what
     * [card] has (Silo's live item) for sources it lacks, in display order.
     */
    fun externalRatings(detail: Map<String, ThRatingDetail>, card: Ratings? = null): List<ExternalRating> {
        val found = linkedMapOf<String, ExternalRating>()
        // Silo's live numbers first: they are newer than Lantern Track's last catalog read
        card?.rtCritics?.let { found["rt_critics"] = ExternalRating("rt_critics", it.toFloat(), state = rtState("rt_critics", it)) }
        card?.rtAudience?.let { found["rt_audience"] = ExternalRating("rt_audience", it.toFloat(), state = rtState("rt_audience", it)) }
        card?.imdb?.let { found["imdb"] = ExternalRating("imdb", it) }
        card?.tmdb?.let { found["tmdb"] = ExternalRating("tmdb", it) }
        for ((source, d) in detail) {
            val value = d.value?.takeIf { it > 0 || (source.startsWith("rt_") && it == 0.0) } ?: continue
            val votes = d.votes?.takeIf { it > 0 }?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt()
            val known = found[source]
            found[source] = known?.copy(votes = known.votes ?: votes)
                ?: ExternalRating(
                    source = source,
                    value = round1(value),
                    votes = votes,
                    state = d.state?.ifBlank { null }
                        ?: if (source.startsWith("rt_")) rtState(source, value.roundToInt()) else null,
                )
        }
        return found.values.sortedWith(
            compareBy({ EXTERNAL_ORDER.indexOf(it.source).let { i -> if (i < 0) Int.MAX_VALUE else i } }, { it.source }),
        )
    }

    private fun round1(value: Double): Float = ((value * 10).roundToInt() / 10.0).toFloat()

    /** Year, runtime (movies), the first two genres. */
    fun meta(kind: CardKind, year: Int?, runtime: Int?, genres: List<String>, lang: String): List<String> = buildList {
        year?.let { add(it.toString()) }
        if (kind == CardKind.MOVIE && runtime != null && runtime > 0) add(Texts.duration(runtime, lang))
        addAll(genres.take(2))
    }

    /** A studio or network (Lantern Track's brand card): a logo tile that opens the brand's page. */
    fun brand(th: ThCard, lang: String): Card = Card(
        id = th.id,
        kind = CardKind.BRAND,
        title = th.title ?: th.id,
        logo = th.logo?.ifBlank { null },
        artwork = Artwork(poster = th.logo?.ifBlank { null }),
        meta = listOfNotNull(th.count?.let { if (lang == "en") "$it titles" else "$it titler" }),
        action = Action.OpenBrand(th.id),
    )

    /** A mood chip (Lantern Track's mood card): opens GET /v1/mood?q=. */
    fun mood(th: ThCard): Card {
        val title = th.title?.ifBlank { null } ?: th.id
        val query = th.query?.ifBlank { null } ?: title
        return Card(
            id = th.id,
            kind = CardKind.MOOD,
            title = title,
            action = Action.OpenMood(query),
        )
    }

    /** A person card (circular portrait): opens GET /v1/people/{id}. */
    fun person(th: ThCard): Card {
        val tmdbId = th.tmdbId?.ifBlank { null } ?: th.id.removePrefix("person-")
        return Card(
            id = th.id,
            kind = CardKind.PERSON,
            title = th.title?.ifBlank { null } ?: th.id,
            artwork = Artwork(poster = Images.resize(th.poster, io.github.steffenbb.lanterntv.api.service.CatalogService.PERSON_PHOTO)),
            meta = listOfNotNull(th.callout?.ifBlank { null }),
            action = Action.OpenPerson(tmdbId),
        )
    }

    /**
     * A Lantern Track card for [audience]; [hero] cards get full-screen
     * backdrops and their plot, row cards a backdrop sized for the row's [style].
     */
    fun fromTrack(th: ThCard, audience: Audience, hero: Boolean = false, style: Style? = null): Card {
        if (th.mediaType == "brand") return brand(th, audience.lang)
        if (th.mediaType == "mood" || th.id.startsWith("mood:")) return mood(th)
        if (th.mediaType == "person" || th.id.startsWith("person-")) return person(th)
        val kind = kindOf(th.mediaType, th.id)
        val family = audience.family
        val backdropSize = if (hero) Images.heroBackdropSize(family) else Images.rowBackdropSize(style, family)
        val title = th.title?.ifBlank { null } ?: th.originalTitle ?: th.id
        return Card(
            id = th.id,
            kind = kind,
            title = title,
            originalTitle = th.originalTitle?.takeIf { it.isNotBlank() && it != title },
            year = th.year,
            artwork = Artwork(
                poster = Images.resize(th.poster, Images.posterSize(family)),
                backdrop = Images.resize(th.backdrop, backdropSize),
                ambient = if (family == "tv") Images.resize(th.backdrop, Images.AMBIENT) else null,
                logo = th.logo?.ifBlank { null },
            ),
            meta = listOfNotNull(Texts.episode(th.season, th.episode)) + meta(kind, th.year, th.runtime, th.genres, audience.lang),
            badges = buildList {
                if (th.seen == true) add(Badges.WATCHED)
                if (th.planned == true) add(Badges.WATCHLIST)
            },
            callout = th.requestStateLabel?.ifBlank { null } ?: th.callout?.ifBlank { null } ?: th.because?.ifBlank { null },
            match = th.match?.roundToInt(),
            rating = ratings(th),
            friends = th.friends.map { Friend(name = it.name, rating = it.rating?.roundToInt()) },
            action = Action.OpenDetail(th.id),
            // Row cards carry a short plot for the TV's detail area; the hero its whole.
            overview = if (hero) th.overview?.ifBlank { null } else Texts.short(th.overview),
            date = th.date?.ifBlank { null },
            recommendation = th.recommendation?.let {
                RecommendationRef(it.id, friend(it.from), it.note?.ifBlank { null }, it.at)
            },
            ageRating = th.contentRating?.trim()?.ifBlank { null },
            seasons = th.seasons?.takeIf { kind == CardKind.SERIES && it > 0 },
            newEpisodes = th.unplayed?.takeIf { kind == CardKind.SERIES && it > 0 },
            addedAt = th.addedAt?.ifBlank { null },
            episodeTitle = th.episodeTitle?.ifBlank { null },
            why = th.why.map { it.trim() }.filter { it.isNotEmpty() }.take(5),
            because = th.because?.ifBlank { null },
            requestState = th.requestState?.ifBlank { null },
            language = th.language?.ifBlank { null },
            countries = th.countries.filter { it.isNotBlank() },
        )
    }

    fun friend(th: ThFriendRef) = FriendRef(th.username, th.name, th.avatar, th.match, th.state)

    fun row(th: ThRow, audience: Audience, itemsCursor: String? = null): Row {
        val style = rowStyle(th)
        return Row(
            id = th.id,
            kind = th.kind.ifBlank { th.id.substringBefore(':') },
            style = style,
            fallbackStyle = if (style == Style.LOGO) Style.MOOD else Style.POSTER,
            title = th.title,
            subtitle = th.subtitle?.ifBlank { null },
            reason = th.reason?.let { Reason(it.kind, it.text, it.key?.ifBlank { null }) },
            seed = th.seed?.let { fromTrack(it, audience) },
            items = th.items.map { fromTrack(it, audience, style = style) },
            itemsCursor = itemsCursor.takeIf { th.browsable != false },
            deferred = false,
            browsable = th.browsable != false,
            action = th.action?.trim()?.ifBlank { null },
            total = th.total,
            lifetimeSeconds = th.lifetimeSeconds,
        )
    }

    /** Silo's quality marks as filter values: "4k", "hdr", "dolby_vision". */
    fun qualities(overlay: SiloOverlay?): Set<String> {
        if (overlay == null) return emptySet()
        val found = mutableSetOf<String>()
        val resolution = overlay.resolution?.lowercase()?.trim().orEmpty()
        if (resolution == "4k" || resolution == "uhd" || resolution.startsWith("2160")) found += Badges.UHD
        val hdr = overlay.hdr?.lowercase()?.trim().orEmpty()
        if (hdr.isNotEmpty()) {
            found += Badges.HDR
            if (hdr.startsWith("dv") || "dolby" in hdr) found += Badges.DOLBY_VISION
        }
        return found
    }

    fun progressOf(position: Double?, duration: Double?): Float? {
        if (position == null || duration == null || position <= 0 || duration <= 0) return null
        return (position / duration).coerceIn(0.0, 1.0).toFloat()
    }

    fun isWatched(item: SiloItem) = item.userState?.played == true

    /** Silo's live state on a card: progress, watched, quality, logo and thumbhash. */
    fun overlay(card: Card, item: SiloItem?, wide: Boolean = false): Card {
        if (item == null) return card
        val liveState = item.userState
        val watched = liveState?.played == true
        val progress = if (watched) null else progressOf(item.positionSeconds, item.durationSeconds)
        val badges = buildList {
            val liveWatchlist = liveState?.takeIf { it.watchlistKnown }?.inWatchlist
            addAll(card.badges.filter { it != Badges.WATCHED && it !in Badges.QUALITY && (liveWatchlist == null || it != Badges.WATCHLIST) })
            // Authoritative user_state.played=false clears stale WATCHED from Lantern Track.
            if (watched || (liveState == null && Badges.WATCHED in card.badges && progress == null)) add(Badges.WATCHED)
            if (liveWatchlist == true && Badges.WATCHLIST !in this) add(Badges.WATCHLIST)
            addAll(Badges.QUALITY.filter { it in qualities(item.overlay) })
        }
        val thumb = if (wide) item.backdropThumbhash ?: item.posterThumbhash else item.posterThumbhash ?: item.backdropThumbhash
        return card.copy(
            progress = if (watched) null else (progress ?: card.progress),
            badges = badges,
            ageRating = card.ageRating ?: item.contentRating?.trim()?.ifBlank { null },
            // Silo's count is live; Lantern Track's is from its last read.
            newEpisodes = newEpisodesOf(card, item),
            addedAt = card.addedAt ?: item.addedAt?.ifBlank { null },
            artwork = card.artwork.copy(
                // Lantern Track's logo is a Danish title's Danish one: it goes before Silo's
                logo = card.artwork.logo ?: item.logoUrl?.ifBlank { null },
                thumbHash = thumb ?: card.artwork.thumbHash,
                poster = card.artwork.poster ?: item.posterUrl,
                backdrop = card.artwork.backdrop ?: item.backdropUrl,
            ),
        )
    }

    /** A series' unwatched episodes: Silo's live count when it gives one (none is null), else what the card had. */
    private fun newEpisodesOf(card: Card, item: SiloItem): Int? {
        if (card.kind != CardKind.SERIES) return card.newEpisodes
        val live = item.userState?.unplayedCount ?: return card.newEpisodes
        return live.takeIf { it > 0 }
    }

    /** A card from Silo's continue watching section: plays where it stopped. */
    fun continueCard(item: SiloItem, audience: Audience): Card {
        val isEpisode = item.type == "episode" || item.episodeNumber != null
        val kind = if (isEpisode) CardKind.EPISODE else kindOf(item.type, item.contentId)
        val position = item.positionSeconds ?: 0.0
        val left = item.durationSeconds?.let { d -> ((d - position) / 60.0).let { kotlin.math.ceil(it).toInt() } }
        val meta = buildList {
            if (isEpisode) Texts.episode(item.seasonNumber, item.episodeNumber)?.let { add(it) }
            if (left != null && left > 0) add(Texts.left(left, audience.lang))
        }
        val title = if (isEpisode) item.seriesTitle ?: item.title.orEmpty() else item.title.orEmpty()
        return Card(
            id = item.contentId,
            kind = kind,
            title = title,
            originalTitle = if (isEpisode) item.title?.takeIf { it != title } else null,
            year = item.year,
            artwork = Artwork(
                poster = item.seriesPosterUrl ?: item.posterUrl,
                backdrop = item.seriesBackdropUrl ?: item.backdropUrl,
                still = item.backdropUrl ?: item.seriesBackdropUrl,
                logo = item.logoUrl?.ifBlank { null },
                thumbHash = item.backdropThumbhash ?: item.seriesBackdropThumbhash ?: item.posterThumbhash,
            ),
            progress = progressOf(item.positionSeconds, item.durationSeconds) ?: 0f,
            meta = meta,
            badges = Badges.QUALITY.filter { it in qualities(item.overlay) },
            ageRating = item.contentRating?.trim()?.ifBlank { null },
            addedAt = item.addedAt?.ifBlank { null },
            episodeTitle = if (isEpisode) item.title?.ifBlank { null } else null,
            action = Action.Play(
                id = item.playContentId?.ifBlank { null } ?: item.contentId,
                resumeSeconds = item.positionSeconds?.toLong()?.takeIf { it > 0 },
            ),
        )
    }

    /** A card from Silo alone (search fallback, title pages Lantern Track does not know). */
    fun fromSilo(item: SiloItem, audience: Audience): Card {
        val kind = kindOf(item.type, item.contentId)
        val title = item.title ?: item.contentId
        val card = Card(
            id = item.contentId,
            kind = kind,
            title = title,
            originalTitle = item.originalTitle?.takeIf { it.isNotBlank() && it != title },
            year = item.year,
            artwork = Artwork(poster = item.posterUrl, backdrop = item.backdropUrl),
            meta = meta(kind, item.year, item.runtime, item.genres, audience.lang),
            rating = withSiloRatings(null, item.ratingImdb, item.ratingTmdb, item.ratingRtCritic, item.ratingRtAudience),
            ageRating = item.contentRating?.trim()?.ifBlank { null },
            addedAt = item.addedAt?.ifBlank { null },
            language = item.originalLanguage?.ifBlank { null },
        )
        return overlay(card, item)
    }
}

/** A [Style]'s name on the wire ("top10"). */
fun Style.wireName(): String = Style.serializer().descriptor.getElementName(ordinal)
