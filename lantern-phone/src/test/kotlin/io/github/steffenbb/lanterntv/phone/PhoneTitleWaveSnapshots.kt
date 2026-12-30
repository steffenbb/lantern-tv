package io.github.steffenbb.lanterntv.phone

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.rememberLazyListState
import app.cash.paparazzi.Paparazzi
import io.github.steffenbb.lanterntv.api.model.FriendRef
import io.github.steffenbb.lanterntv.api.model.UserList
import io.github.steffenbb.lanterntv.core.data.PlaybackChoice
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import io.github.steffenbb.lanterntv.core.nav.PlayKind
import io.github.steffenbb.lanterntv.core.ui.TitleUiState
import io.github.steffenbb.lanterntv.phone.rows.RowActions
import io.github.steffenbb.lanterntv.phone.title.AudioSheetContent
import io.github.steffenbb.lanterntv.phone.title.ListsSheetContent
import io.github.steffenbb.lanterntv.phone.title.PhoneTitleContent
import io.github.steffenbb.lanterntv.phone.title.PlatformAction
import io.github.steffenbb.lanterntv.phone.title.RecommendSheetContent
import io.github.steffenbb.lanterntv.phone.title.TitleActions
import io.github.steffenbb.lanterntv.phone.title.TitleMoreActions
import io.github.steffenbb.lanterntv.phone.title.TitleMoreSheetContent
import io.github.steffenbb.lanterntv.phone.ui.HygSheet

private val waveFilm = TitleUiState(
    contentId = FakeData.waveFilmDetail.card.id,
    detail = FakeData.waveFilmDetail,
    loading = false,
    inWatchlist = true,
    myRating = 8f,
    play = NavIntent.Play("movie-druk", PlayKind.MOVIE, null),
    tracking = FakeData.waveFilmDetail.tracking,
)

private val waveSeries = TitleUiState(
    contentId = FakeData.waveSeriesDetail.card.id,
    detail = FakeData.waveSeriesDetail,
    loading = false,
    selectedSeason = 4,
    episodes = FakeData.waveSeason4,
    play = NavIntent.Play("episode-405", PlayKind.EPISODE, 1980),
    tracking = FakeData.waveSeriesDetail.tracking,
)

/** Title pages with the wave contract: formats, tracks, brands, film series, tracking, spoilers. */
class PhoneTitleWaveTest {
    @get:org.junit.Rule
    val paparazzi = Paparazzi(deviceConfig = Phone, maxPercentDifference = 0.1)

    @org.junit.Test
    fun title_wave_film() = paparazzi.snapshot {
        Frame { PhoneTitleContent(waveFilm, TitleActions.None, RowActions.None, listState = rememberLazyListState(1, 0)) }
    }

    /** Silo's ratings as chips under the meta line. */
    @org.junit.Test
    fun title_ratings() = paparazzi.snapshot {
        val detail = FakeData.waveFilmDetail.copy(
            card = FakeData.waveFilmDetail.card.copy(rating = io.github.steffenbb.lanterntv.api.model.Ratings(imdb = 7.7f, rtCritics = 58, rtAudience = 88, trakt = 81)),
            externalRatings = listOf(
                io.github.steffenbb.lanterntv.api.model.ExternalRating("rt_critics", 58f, state = "rotten"),
                io.github.steffenbb.lanterntv.api.model.ExternalRating("rt_audience", 88f, state = "upright"),
                io.github.steffenbb.lanterntv.api.model.ExternalRating("imdb", 7.7f),
                io.github.steffenbb.lanterntv.api.model.ExternalRating("trakt", 81f),
            ),
        )
        Frame { PhoneTitleContent(waveFilm.copy(detail = detail), TitleActions.None, RowActions.None, listState = rememberLazyListState(0, 420)) }
    }

    @org.junit.Test
    fun title_wave_film_top() = paparazzi.snapshot {
        Frame { PhoneTitleContent(waveFilm, TitleActions.None, RowActions.None, listState = rememberLazyListState(0, 420)) }
    }

    @org.junit.Test
    fun title_wave_film_chosen_tracks() = paparazzi.snapshot {
        Frame {
            PhoneTitleContent(
                waveFilm.copy(choice = PlaybackChoice(fileId = "8812", audioIndex = 2, subtitleIndex = PlaybackChoice.SUBTITLES_OFF)),
                TitleActions.None,
                RowActions.None,
                listState = rememberLazyListState(0, 420),
            )
        }
    }

    @org.junit.Test
    fun title_wave_film_series_row() = paparazzi.snapshot {
        Frame { PhoneTitleContent(waveFilm, TitleActions.None, RowActions.None, listState = rememberLazyListState(1, 560)) }
    }

    @org.junit.Test
    fun title_wave_series_spoilers() = paparazzi.snapshot {
        Frame { PhoneTitleContent(waveSeries, TitleActions.None, RowActions.None, listState = rememberLazyListState(2, 260)) }
    }

    @org.junit.Test
    fun title_wave_audio_sheet() = paparazzi.snapshot {
        Frame {
            Box {
                PhoneTitleContent(waveFilm, TitleActions.None, RowActions.None)
                HygSheet(onDismiss = {}) {
                    AudioSheetContent(FakeData.waveFilmDetail, PlaybackChoice(audioIndex = 2, subtitleIndex = 3), onChoose = {})
                }
            }
        }
    }

    @org.junit.Test
    fun title_wave_more_sheet() = paparazzi.snapshot {
        Frame {
            Box {
                PhoneTitleContent(waveFilm, TitleActions.None, RowActions.None)
                HygSheet(onDismiss = {}) {
                    TitleMoreSheetContent(
                        card = FakeData.waveFilmDetail.card,
                        detail = FakeData.waveFilmDetail,
                        watched = false,
                        statusLabel = "Vil se",
                        following = false,
                        canResume = true,
                        spoilerProtection = true,
                        download = PlatformAction("Hent", onClick = {}),
                        watchParty = PlatformAction("Watch Party", onClick = {}),
                        actions = object : TitleMoreActions {},
                    )
                }
            }
        }
    }

    @org.junit.Test
    fun title_wave_series_more_sheet() = paparazzi.snapshot {
        Frame {
            Box {
                PhoneTitleContent(waveSeries, TitleActions.None, RowActions.None)
                HygSheet(onDismiss = {}) {
                    TitleMoreSheetContent(
                        card = FakeData.waveSeriesDetail.card,
                        detail = FakeData.waveSeriesDetail,
                        watched = false,
                        statusLabel = "Ser nu",
                        following = true,
                        canResume = true,
                        spoilerProtection = true,
                        download = null,
                        watchParty = PlatformAction("Watch Party", onClick = {}),
                        actions = object : TitleMoreActions {},
                    )
                }
            }
        }
    }

    @org.junit.Test
    fun title_wave_lists_sheet() = paparazzi.snapshot {
        Frame {
            Box {
                PhoneTitleContent(waveFilm, TitleActions.None, RowActions.None)
                HygSheet(onDismiss = {}) {
                    ListsSheetContent(
                        FakeData.waveFilmDetail.card,
                        listOf(
                            UserList("1", "Fredagsfilm", count = 12, contains = true),
                            UserList("2", "Danske klassikere", count = 31, contains = false),
                            UserList("3", "Bedst bedømte", smart = true, count = 50),
                        ),
                        onToggle = { _, _ -> },
                        onCreate = {},
                    )
                }
            }
        }
    }

    @org.junit.Test
    fun title_wave_recommend_sheet() = paparazzi.snapshot {
        Frame {
            Box {
                PhoneTitleContent(waveFilm, TitleActions.None, RowActions.None)
                HygSheet(onDismiss = {}) {
                    RecommendSheetContent(
                        FakeData.waveFilmDetail.card,
                        listOf(FriendRef("mette", "Mette"), FriendRef("jonas", "Jonas Holm"), FriendRef("sofie", "Sofie")),
                        onSend = { _, _ -> },
                    )
                }
            }
        }
    }
}

class PhoneRequestTest {
    @get:org.junit.Rule
    val paparazzi = Paparazzi(deviceConfig = Phone, maxPercentDifference = 0.1)

    @org.junit.Test
    fun request_requestable() = paparazzi.snapshot {
        Frame {
            io.github.steffenbb.lanterntv.phone.request.PhoneRequestContent(
                io.github.steffenbb.lanterntv.core.ui.RequestUiState(
                    loading = false,
                    title = "Kollektivet",
                    year = 2016,
                    overview = "Erik og Anna flytter ind i et kollektiv i 70'ernes København. Fællesskabet bliver sat på prøve, da kærligheden går sine egne veje.",
                    poster = "fake://poster/kollektivet",
                    backdrop = "fake://backdrop/kollektivet",
                    stage = io.github.steffenbb.lanterntv.core.ui.RequestStage.REQUESTABLE,
                ),
                onBack = {}, onRequest = {}, onOpen = {}, onRetry = {},
            )
        }
    }
}
