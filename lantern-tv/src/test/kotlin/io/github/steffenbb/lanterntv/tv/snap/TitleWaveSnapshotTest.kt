package io.github.steffenbb.lanterntv.tv.snap

import io.github.steffenbb.lanterntv.api.model.AudioTrackInfo
import io.github.steffenbb.lanterntv.api.model.BrandRef
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Episode
import io.github.steffenbb.lanterntv.api.model.MediaVersion
import io.github.steffenbb.lanterntv.api.model.Person
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.SeasonEpisodes
import io.github.steffenbb.lanterntv.api.model.SeasonSummary
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.api.model.SubtitleTrackInfo
import io.github.steffenbb.lanterntv.api.model.TitleDetail
import io.github.steffenbb.lanterntv.api.model.TrackStatus
import io.github.steffenbb.lanterntv.api.model.TrackingState
import io.github.steffenbb.lanterntv.api.model.Trailer
import io.github.steffenbb.lanterntv.core.data.PlaybackChoice
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import io.github.steffenbb.lanterntv.core.nav.PlayKind
import io.github.steffenbb.lanterntv.core.ui.TitleUiState
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackHandler
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackPanel
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackTarget
import io.github.steffenbb.lanterntv.tv.title.LanternTvTitleContent
import io.github.steffenbb.lanterntv.tv.title.TitleCallbacks
import io.github.steffenbb.lanterntv.tv.title.TitlePreview
import io.github.steffenbb.lanterntv.tv.title.TitleSheet
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test

/** The TV title page with the wave contract: formats, tracks, brands, film series, tracking, spoilers. */
class TitleWaveSnapshotTest {
    @get:Rule
    val paparazzi = tvPaparazzi(TvTall)

    private val uhd = MediaVersion(
        fileId = "8812", label = "4K · Dolby Vision · Atmos", default = true,
        formats = listOf("4K", "Dolby Vision", "Atmos", "7.1"),
        audio = listOf(AudioTrackInfo(1, "dan", "Dansk · Dolby Atmos 7.1", default = true), AudioTrackInfo(2, "eng", "English · Dolby Digital+ 5.1")),
        subtitles = listOf(
            SubtitleTrackInfo(3, "dan", "Dansk"),
            SubtitleTrackInfo(4, "dan", "Dansk (tvungen)", forced = true),
            SubtitleTrackInfo(5, "eng", "English (SDH)", sdh = true),
            SubtitleTrackInfo(6, "swe", "Svenska"),
        ),
    )
    private val hd = MediaVersion(fileId = "8813", label = "1080p · 5.1", formats = listOf("5.1"), audio = listOf(AudioTrackInfo(1, "dan", "Dansk · 5.1")))

    private val filmSeries = Row(
        id = "collection:vinterberg", kind = "collection", style = Style.COLLECTION,
        title = "Filmserien Vinterberg", subtitle = "2 af 4 set", browsable = false, focusIndex = 3,
        seed = FakeData.druk.copy(id = "collection-1", kind = CardKind.COLLECTION, title = "Filmserien Vinterberg", meta = listOf("2 af 4 set")),
        items = listOf(
            FakeData.jagten.copy(badges = listOf("watched")),
            FakeData.flammen.copy(badges = listOf("watched")),
            FakeData.druk.copy(badges = listOf("current")),
            FakeData.ryttere.copy(id = "request-movie-1234", badges = listOf("next", "request"), callout = "Ikke på serveren – anmod om den"),
        ),
    )

    private val movie = TitleDetail(
        card = FakeData.druk,
        overview = FakeData.druk.overview,
        genres = listOf("Drama", "Komedie"),
        runtimeMinutes = 117,
        ageRating = "15",
        cast = FakeData.people.take(6).map { Person(it.id, it.title, it.meta.firstOrNull(), it.artwork.poster) },
        moreLikeThis = FakeData.posters.drop(2),
        trailer = Trailer(site = "silo", name = "Trailer", contentId = "extra-77", fileId = "9912"),
        playContentId = "movie-druk",
        formats = listOf("4K", "Dolby Vision", "Atmos", "7.1"),
        versions = listOf(uhd, hd),
        studios = listOf(BrandRef("company-1", "Zentropa", "fake://logo/dark/ZENTROPA"), BrandRef(null, "Film i Väst")),
        collectionRow = filmSeries,
        extras = listOf(
            io.github.steffenbb.lanterntv.api.model.Extra("extra-1", "trailer", "Trailer", 151, "9912", "fake://still/trailer"),
            io.github.steffenbb.lanterntv.api.model.Extra("extra-2", "behind_the_scenes", "Bag om Druk", 734, "9913", "fake://still/bagom"),
        ),
        tracking = TrackingState(tracked = true, status = TrackStatus.PLANNING),
    )

    private val movieState = TitleUiState(
        contentId = "movie-druk",
        detail = movie,
        loading = false,
        play = NavIntent.Play("movie-druk", PlayKind.MOVIE, null),
        tracking = movie.tracking,
    )

    private val series = TitleDetail(
        card = FakeData.borgen,
        overview = "Birgitte Nyborg bliver Danmarks første kvindelige statsminister og må vælge mellem idealer, familie og magtens hårde spil.",
        genres = listOf("Drama", "Politik"),
        ageRating = "11",
        playContentId = "ep-borgen-2-5",
        resumeSeconds = 1400,
        seasons = (1..4).map { SeasonSummary(it, episodeCount = 10) },
        networks = listOf(BrandRef("network-1", "DR1", "fake://logo/dark/DR1")),
        tracking = TrackingState(tracked = true, status = TrackStatus.WATCHING, progress = 14, progressTotal = 40),
    )

    private val episodes = SeasonEpisodes(
        seriesId = "series-borgen",
        number = 2,
        episodes = (1..8).map { n ->
            Episode(
                id = "ep-borgen-2-$n",
                number = n,
                title = listOf("Den sidste sang", "Ærlighed varer længst", "Væltet", "Plads til alle", "Over stregen", "I nattens mørke", "Østen for solen", "Åbent hav")[n - 1],
                overview = "Birgitte må træffe et svært valg, da en gammel allieret truer med at vælte regeringen.",
                still = "fake://still/ep$n",
                runtimeMinutes = 58,
                airDate = "2011-10-%02d".format(n + 1),
                progress = when { n < 4 -> 1f; n == 4 -> 0.4f; else -> null },
                watched = n < 4,
                resumeSeconds = if (n == 4) 1400 else null,
                spoiler = n > 5,
            )
        },
    )

    private val seriesState = TitleUiState(
        contentId = "series-borgen",
        detail = series,
        loading = false,
        selectedSeason = 2,
        episodes = episodes,
        play = NavIntent.Play("ep-borgen-2-4", PlayKind.EPISODE, 1400),
        tracking = series.tracking,
    )

    private fun shot(state: TitleUiState, focus: String?, sheet: TitleSheet? = null) = paparazzi.snapshot {
        TvSnapshot(focusKey = focus) {
            LanternTvTitleContent(state, FeedbackHandler.None, TitleCallbacks(), TitlePreview(sheet))
        }
    }

    @Test fun titleWaveMovie() = shot(movieState, "title:tracks")

    @Test fun titleWaveMovieChosenTracks() = shot(
        movieState.copy(choice = PlaybackChoice(fileId = "8812", audioIndex = 2, subtitleIndex = PlaybackChoice.SUBTITLES_OFF)),
        "title:play",
    )

    @Test fun titleWaveMorePanel() = shot(movieState, "more:watched", TitleSheet.More)

    @Test fun titleWaveMorePanelResumable() = shot(movieState.copy(play = NavIntent.Play("movie-druk", PlayKind.MOVIE, 1800)), "more:start", TitleSheet.More)

    @Test fun titleWaveAudioPanel() = shot(movieState.copy(choice = PlaybackChoice(audioIndex = 2)), "a:2", TitleSheet.Audio)

    @Test fun titleWaveStatusPanel() = shot(seriesState, "st:WATCHING", TitleSheet.Status)

    @Test fun titleWaveSeries() = shot(seriesState, "title:more")

    /** Silo's ratings as chips: Rotten Tomatoes fresh and spilled audience, IMDb, Trakt. */
    @Test fun titleRatings() = shot(
        movieState.copy(
            detail = movie.copy(
                card = movie.card.copy(rating = io.github.steffenbb.lanterntv.api.model.Ratings(imdb = 7.7f, tmdb = 7.4f, rtCritics = 92, rtAudience = 55, trakt = 81, rtState = "fresh")),
                externalRatings = listOf(
                    io.github.steffenbb.lanterntv.api.model.ExternalRating("rt_critics", 92f, state = "fresh"),
                    io.github.steffenbb.lanterntv.api.model.ExternalRating("rt_audience", 55f, state = "spilled"),
                    io.github.steffenbb.lanterntv.api.model.ExternalRating("imdb", 7.7f),
                    io.github.steffenbb.lanterntv.api.model.ExternalRating("tmdb", 7.4f),
                    io.github.steffenbb.lanterntv.api.model.ExternalRating("trakt", 81f, votes = 40),
                ),
            ),
        ),
        "title:play",
    )

    @Test fun titleWaveEpisodesSpoilers() = paparazzi.snapshot {
        TvSnapshot(focusKey = "ep:ep-borgen-2-6") {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(top = 40.dp)) {
                io.github.steffenbb.lanterntv.tv.title.Episodes(seriesState.copy(episodes = episodes.copy(episodes = episodes.episodes.drop(3))), series, TitleCallbacks(), onEpisodeMenu = {})
            }
        }
    }

    @Test fun continueFeedbackPanel() = paparazzi.snapshot {
        TvSnapshot(focusKey = "fb:continue") {
            FeedbackPanel(FeedbackTarget(FakeData.continueCards.first(), "continue"), FeedbackHandler.None, onDismiss = {}, onNotForMe = {}, onFewerLikeRow = {}, inline = true)
        }
    }
}

class RequestSnapshotTest {
    @get:Rule
    val paparazzi = tvPaparazzi()

    @Test fun requestPending() = paparazzi.snapshot {
        TvSnapshot(focusKey = null) {
            io.github.steffenbb.lanterntv.tv.request.LanternTvRequestContent(
                io.github.steffenbb.lanterntv.core.ui.RequestUiState(
                    loading = false,
                    title = "Kollektivet",
                    year = 2016,
                    overview = "Erik og Anna flytter ind i et kollektiv i 70'ernes København.",
                    poster = "fake://poster/kollektivet/Kollektivet",
                    backdrop = "fake://backdrop/kollektivet",
                    stage = io.github.steffenbb.lanterntv.core.ui.RequestStage.PENDING,
                ),
                onRequest = {}, onOpen = {}, onRetry = {},
            )
        }
    }

    @Test fun requestRequestable() = paparazzi.snapshot {
        TvSnapshot(focusKey = "request:it") {
            io.github.steffenbb.lanterntv.tv.request.LanternTvRequestContent(
                io.github.steffenbb.lanterntv.core.ui.RequestUiState(
                    loading = false,
                    title = "Kollektivet",
                    year = 2016,
                    overview = "Erik og Anna flytter ind i et kollektiv i 70'ernes København.",
                    poster = "fake://poster/kollektivet/Kollektivet",
                    backdrop = "fake://backdrop/kollektivet",
                    stage = io.github.steffenbb.lanterntv.core.ui.RequestStage.REQUESTABLE,
                ),
                onRequest = {}, onOpen = {}, onRetry = {},
            )
        }
    }
}
