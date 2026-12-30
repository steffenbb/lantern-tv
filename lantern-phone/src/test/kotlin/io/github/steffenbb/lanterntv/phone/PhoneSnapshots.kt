package io.github.steffenbb.lanterntv.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import coil3.compose.LocalAsyncImagePreviewHandler
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.core.data.SearchMode
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import io.github.steffenbb.lanterntv.core.nav.PlayKind
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.ui.BrowseUiState
import io.github.steffenbb.lanterntv.core.ui.PageUiState
import io.github.steffenbb.lanterntv.core.ui.SearchUiState
import io.github.steffenbb.lanterntv.core.ui.TitleUiState
import io.github.steffenbb.lanterntv.core.ui.WhyUiState
import io.github.steffenbb.lanterntv.phone.browse.BrowseActions
import io.github.steffenbb.lanterntv.phone.browse.BrowseSheet
import io.github.steffenbb.lanterntv.phone.browse.PhoneBrowseContent
import io.github.steffenbb.lanterntv.phone.feedback.FeedbackController
import io.github.steffenbb.lanterntv.phone.feedback.FeedbackSheets
import io.github.steffenbb.lanterntv.phone.feedback.FeedbackTarget
import io.github.steffenbb.lanterntv.phone.feedback.WhySheetContent
import io.github.steffenbb.lanterntv.phone.home.HomeCallbacks
import io.github.steffenbb.lanterntv.phone.home.HomeHeader
import io.github.steffenbb.lanterntv.phone.home.PhoneHomeContent
import io.github.steffenbb.lanterntv.phone.logic.FilterGroup
import io.github.steffenbb.lanterntv.phone.rows.LanternRow
import io.github.steffenbb.lanterntv.phone.rows.MoodSelection
import io.github.steffenbb.lanterntv.phone.rows.RowActions
import io.github.steffenbb.lanterntv.phone.search.PhoneSearchContent
import io.github.steffenbb.lanterntv.phone.search.SearchActions
import io.github.steffenbb.lanterntv.phone.title.PhoneTitleContent
import io.github.steffenbb.lanterntv.phone.title.TitleActions
import io.github.steffenbb.lanterntv.phone.ui.LanternPhoneTheme
import io.github.steffenbb.lanterntv.phone.ui.LocalToday
import java.time.LocalDate

/** Pixel 6 in Danish. */
internal val Phone = DeviceConfig.PIXEL_6.copy(locale = "da")

/** A 600 dp tablet (Nexus 7) in Danish. */
internal val Tablet = DeviceConfig.NEXUS_7.copy(locale = "da")

/** A short Pixel 6 window for one row (about 460 dp). */
internal val RowStrip = DeviceConfig.PIXEL_6.copy(locale = "da", screenHeight = 1210)

private val Today = LocalDate.of(2026, 12, 25)

/** Fake artwork, a fixed date and the phone theme. */
@Composable
internal fun Frame(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        // Paparazzi 2 does not set it: Coil's preview handler and the in-place sheets need it.
        androidx.compose.ui.platform.LocalInspectionMode provides true,
        LocalAsyncImagePreviewHandler provides FakeImages.handler,
        LocalToday provides { Today },
    ) {
        LanternPhoneTheme { content() }
    }
}

internal val homeState = PageUiState(
    pageId = "home",
    hero = FakeData.hero,
    rows = FakeData.homeRows,
    loading = false,
)

internal val header = HomeHeader(profileName = "Mette")

@Composable
internal fun Home(
    state: PageUiState = homeState,
    firstIndex: Int = 0,
    offset: Int = 0,
    moods: Map<String, MoodSelection> = emptyMap(),
    calm: Boolean = false,
) {
    PhoneHomeContent(
        state = state,
        actions = RowActions.None,
        callbacks = HomeCallbacks.None,
        header = header,
        moodSelections = moods,
        calmPreference = calm,
        listState = rememberLazyListState(firstIndex, offset),
    )
}

@Composable
internal fun rememberController(setup: FeedbackController.() -> Unit): FeedbackController {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    return remember { FeedbackController(null, scope, context, SnackbarHostState()).apply(setup) }
}

internal val browseState = BrowseUiState(
    rowId = "nordic-crime",
    title = FakeData.browsePage.title,
    items = FakeData.browsePage.items,
    total = FakeData.browsePage.total,
    sorts = io.github.steffenbb.lanterntv.api.model.Sort.entries,
    facets = FakeData.browsePage.facets,
    loading = false,
)

internal fun filtered(state: BrowseUiState): BrowseUiState {
    val filter = state.filter.copy(genres = setOf("Krimi", "Thriller"), kinds = setOf(io.github.steffenbb.lanterntv.api.model.CardKind.SERIES), minRating = 7f)
    return state.copy(filter = filter, draft = filter, total = 17, items = state.items.filter { it.kind == io.github.steffenbb.lanterntv.api.model.CardKind.SERIES })
}

internal fun titleState(series: Boolean): TitleUiState = if (series) {
    TitleUiState(
        contentId = FakeData.seriesDetail.card.id,
        detail = FakeData.seriesDetail,
        loading = false,
        selectedSeason = 4,
        episodes = FakeData.season4,
        play = NavIntent.Play("episode-405", PlayKind.EPISODE, 1980),
    )
} else {
    TitleUiState(
        contentId = FakeData.filmDetail.card.id,
        detail = FakeData.filmDetail,
        loading = false,
        inWatchlist = true,
        myRating = 8f,
        play = NavIntent.Play("movie-druk", PlayKind.MOVIE, null),
    )
}

@Composable
internal fun RowFrame(row: Row) {
    Column(Modifier.fillMaxSize().background(LanternColors.background)) {
        Spacer(Modifier.height(16.dp))
        LanternRow(row, RowActions.None)
    }
}

class PhoneScreensTest {
    @get:org.junit.Rule
    val paparazzi = Paparazzi(deviceConfig = Phone, maxPercentDifference = 0.1)

    @org.junit.Test
    fun home_top() = paparazzi.snapshot { Frame { Home() } }

    @org.junit.Test
    fun home_scrolled() = paparazzi.snapshot { Frame { Home(firstIndex = 3, offset = 0) } }

    @org.junit.Test
    fun home_scrolled_lower() = paparazzi.snapshot { Frame { Home(firstIndex = 7, offset = 0) } }

    @org.junit.Test
    fun home_bottom() = paparazzi.snapshot {
        Frame {
            Home(
                firstIndex = 11,
                moods = mapOf("mood" to MoodSelection("mood-1", listOf(FakeData.broen, FakeData.ryttere, FakeData.forbrydelsen, FakeData.pusher))),
            )
        }
    }

    @org.junit.Test
    fun home_loading() = paparazzi.snapshot { Frame { Home(state = PageUiState("home", loading = true)) } }

    @org.junit.Test
    fun home_error() = paparazzi.snapshot {
        Frame { Home(state = PageUiState("home", loading = false, failure = ApiFailure.Busy(30))) }
    }

    @org.junit.Test
    fun home_feedback_sheet() = paparazzi.snapshot {
        Frame {
            val controller = rememberController { open(FakeData.druk, FakeData.posterRow) }
            Box {
                Home(firstIndex = 2)
                FeedbackSheets(controller)
            }
        }
    }

    @org.junit.Test
    fun home_why_sheet() = paparazzi.snapshot {
        Frame {
            val controller = rememberController {
                open(FakeData.druk, FakeData.posterRow)
                show(FeedbackTarget.Sheet.WHY)
            }
            Box {
                Home(firstIndex = 2)
                FeedbackSheets(controller) { card ->
                    WhySheetContent(card, WhyUiState(card.id, FakeData.why, loading = false), onRetry = {})
                }
            }
        }
    }

    @org.junit.Test
    fun home_rate_sheet() = paparazzi.snapshot {
        Frame {
            val controller = rememberController {
                open(FakeData.borgen, FakeData.posterRow)
                show(FeedbackTarget.Sheet.RATE)
            }
            Box {
                Home(firstIndex = 2)
                FeedbackSheets(controller)
            }
        }
    }

    @org.junit.Test
    fun browse_grid() = paparazzi.snapshot {
        Frame { PhoneBrowseContent(browseState, BrowseActions.None, RowActions.None, sheet = null, onSheet = {}) }
    }

    @org.junit.Test
    fun browse_filtered() = paparazzi.snapshot {
        Frame { PhoneBrowseContent(filtered(browseState), BrowseActions.None, RowActions.None, sheet = null, onSheet = {}) }
    }

    @org.junit.Test
    fun browse_genre_sheet() = paparazzi.snapshot {
        Frame {
            val state = browseState.copy(draft = browseState.filter.copy(genres = setOf("Krimi", "Thriller")))
            PhoneBrowseContent(state, BrowseActions.None, RowActions.None, sheet = BrowseSheet.Group(FilterGroup.GENRE), onSheet = {})
        }
    }

    @org.junit.Test
    fun browse_sort_sheet() = paparazzi.snapshot {
        Frame { PhoneBrowseContent(browseState, BrowseActions.None, RowActions.None, sheet = BrowseSheet.SortSheet, onSheet = {}) }
    }

    @org.junit.Test
    fun browse_all_filters_sheet() = paparazzi.snapshot {
        Frame { PhoneBrowseContent(filtered(browseState), BrowseActions.None, RowActions.None, sheet = BrowseSheet.AllFilters, onSheet = {}) }
    }

    @org.junit.Test
    fun browse_loading() = paparazzi.snapshot {
        Frame { PhoneBrowseContent(BrowseUiState("nordic-crime", title = "Nordisk krimi"), BrowseActions.None, RowActions.None, sheet = null, onSheet = {}) }
    }

    @org.junit.Test
    fun browse_empty_filtered() = paparazzi.snapshot {
        Frame {
            val state = filtered(browseState).copy(items = emptyList(), total = 0)
            PhoneBrowseContent(state, BrowseActions.None, RowActions.None, sheet = null, onSheet = {})
        }
    }

    @org.junit.Test
    fun title_film() = paparazzi.snapshot { Frame { PhoneTitleContent(titleState(series = false), TitleActions.None, RowActions.None) } }

    @org.junit.Test
    fun title_film_scrolled() = paparazzi.snapshot {
        Frame {
            PhoneTitleContent(titleState(series = false), TitleActions.None, RowActions.None, listState = rememberLazyListState(1, 700), plotInitiallyExpanded = true)
        }
    }

    @org.junit.Test
    fun title_series() = paparazzi.snapshot { Frame { PhoneTitleContent(titleState(series = true), TitleActions.None, RowActions.None) } }

    @org.junit.Test
    fun title_series_episodes() = paparazzi.snapshot {
        Frame { PhoneTitleContent(titleState(series = true), TitleActions.None, RowActions.None, listState = rememberLazyListState(2, 0)) }
    }

    @org.junit.Test
    fun title_loading() = paparazzi.snapshot {
        Frame { PhoneTitleContent(TitleUiState("movie-druk"), TitleActions.None, RowActions.None, openingArtwork = "fake://backdrop/druk") }
    }

    @org.junit.Test
    fun title_error() = paparazzi.snapshot {
        Frame { PhoneTitleContent(TitleUiState("movie-druk", loading = false, failure = ApiFailure.Network()), TitleActions.None, RowActions.None) }
    }

    @org.junit.Test
    fun search_empty() = paparazzi.snapshot {
        Frame { PhoneSearchContent(SearchUiState(), listOf("Borgen", "Mads Mikkelsen", "Bølgen"), SearchActions.None, RowActions.None) }
    }

    @org.junit.Test
    fun search_typed() = paparazzi.snapshot {
        Frame {
            val state = SearchUiState(
                text = "bor",
                items = listOf(FakeData.borgen, FakeData.broen, FakeData.forbrydelsen, FakeData.nattevagten, FakeData.babette, FakeData.noArt),
                suggestion = "Borgen",
                resultsFor = "bor",
            )
            PhoneSearchContent(state, emptyList(), SearchActions.None, RowActions.None)
        }
    }

    @org.junit.Test
    fun search_suggestions() = paparazzi.snapshot {
        Frame {
            val state = SearchUiState(
                text = "borg",
                items = listOf(FakeData.borgen, FakeData.broen, FakeData.forbrydelsen),
                resultsFor = "borg",
                suggestions = listOf(
                io.github.steffenbb.lanterntv.api.model.SearchSuggestion("title", "series-borgen", "Borgen", 2010, "tv"),
                io.github.steffenbb.lanterntv.api.model.SearchSuggestion("title", "series-borgen-magt", "Borgen – Riget, magten og æren", 2022, "tv"),
                io.github.steffenbb.lanterntv.api.model.SearchSuggestion("person", "1234", "Birgitte Hjort Sørensen"),
                io.github.steffenbb.lanterntv.api.model.SearchSuggestion("title", "movie-borg", "Borg vs McEnroe", 2017, "movie"),
            ),
            )
            PhoneSearchContent(state, emptyList(), SearchActions.None, RowActions.None, showSuggestions = true)
        }
    }

    @org.junit.Test
    fun search_mood() = paparazzi.snapshot {
        Frame {
            val state = SearchUiState(
                text = "noget varmt og sjovt i aften",
                mode = SearchMode.MOOD,
                items = listOf(FakeData.druk, FakeData.klovn, FakeData.frisoer, FakeData.babette, FakeData.smaa, FakeData.matador),
                resultsFor = "noget varmt og sjovt i aften",
            )
            PhoneSearchContent(state, emptyList(), SearchActions.None, RowActions.None)
        }
    }

    @org.junit.Test
    fun search_mood_loading() = paparazzi.snapshot {
        Frame {
            val state = SearchUiState(text = "nordisk noir med sne", mode = SearchMode.MOOD, moodType = "tv", loading = true)
            PhoneSearchContent(state, emptyList(), SearchActions.None, RowActions.None)
        }
    }
}

class PhoneTabletTest {
    @get:org.junit.Rule
    val paparazzi = Paparazzi(deviceConfig = Tablet, maxPercentDifference = 0.1)

    @org.junit.Test
    fun home_tablet() = paparazzi.snapshot { Frame { Home() } }

    @org.junit.Test
    fun browse_tablet() = paparazzi.snapshot {
        Frame { PhoneBrowseContent(browseState, BrowseActions.None, RowActions.None, sheet = null, onSheet = {}) }
    }
}

class RowStylesTest {
    @get:org.junit.Rule
    val paparazzi = Paparazzi(deviceConfig = RowStrip, maxPercentDifference = 0.1)

    @org.junit.Test fun row_hero() = paparazzi.snapshot { Frame { RowFrame(Row("hero", "hero", io.github.steffenbb.lanterntv.api.model.Style.HERO, title = "", items = FakeData.hero)) } }
    @org.junit.Test fun row_continue() = paparazzi.snapshot { Frame { RowFrame(FakeData.continueRow) } }
    @org.junit.Test fun row_poster() = paparazzi.snapshot { Frame { RowFrame(FakeData.posterRow) } }
    @org.junit.Test fun row_landscape() = paparazzi.snapshot { Frame { RowFrame(FakeData.landscapeRow) } }
    @org.junit.Test fun row_top10() = paparazzi.snapshot { Frame { RowFrame(FakeData.top10Row) } }
    @org.junit.Test fun row_spotlight() = paparazzi.snapshot { Frame { RowFrame(FakeData.spotlightRow) } }
    @org.junit.Test fun row_because() = paparazzi.snapshot { Frame { RowFrame(FakeData.becauseRow) } }
    @org.junit.Test fun row_collection() = paparazzi.snapshot { Frame { RowFrame(FakeData.collectionRow) } }
    @org.junit.Test fun row_people() = paparazzi.snapshot { Frame { RowFrame(FakeData.peopleRow) } }
    @org.junit.Test fun row_friends() = paparazzi.snapshot { Frame { RowFrame(FakeData.friendsRow) } }
    @org.junit.Test fun row_mood() = paparazzi.snapshot { Frame { RowFrame(FakeData.moodRow) } }
    @org.junit.Test fun row_coming() = paparazzi.snapshot { Frame { RowFrame(FakeData.comingRow) } }
    @org.junit.Test fun row_trailers() = paparazzi.snapshot { Frame { RowFrame(FakeData.trailerRow) } }
    @org.junit.Test fun row_grid() = paparazzi.snapshot { Frame { RowFrame(FakeData.gridRow) } }
}
