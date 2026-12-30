package org.siloserver.silo.tv.lantern

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Episode
import io.github.steffenbb.lanterntv.api.model.PersonPage
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.SeasonEpisodes
import io.github.steffenbb.lanterntv.api.model.SeasonSummary
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.api.model.TitleDetail
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import io.github.steffenbb.lanterntv.core.nav.PlayKind
import io.github.steffenbb.lanterntv.core.ui.BrowseUiState
import io.github.steffenbb.lanterntv.core.ui.PersonUiState
import io.github.steffenbb.lanterntv.core.ui.SearchUiState
import io.github.steffenbb.lanterntv.core.ui.TitleUiState
import io.github.steffenbb.lanterntv.tv.browse.BrowseCallbacks
import io.github.steffenbb.lanterntv.tv.browse.LanternTvBrowseContent
import io.github.steffenbb.lanterntv.tv.common.LanternTvShell
import io.github.steffenbb.lanterntv.tv.common.RailDestination
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackHandler
import io.github.steffenbb.lanterntv.tv.person.LanternTvPersonContent
import io.github.steffenbb.lanterntv.tv.rows.TileActions
import io.github.steffenbb.lanterntv.tv.search.LanternTvSearchContent
import io.github.steffenbb.lanterntv.tv.search.SearchCallbacks
import io.github.steffenbb.lanterntv.tv.title.LanternTvTitleContent
import io.github.steffenbb.lanterntv.tv.title.TitleCallbacks
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** D-pad between the rail and the screens beside it: the catalog grid, search, a person, a title. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w960dp-h540dp-land-television-xhdpi")
class LanternTvScreensDpadTest {
    @get:Rule
    val compose = createComposeRule()

    @Before
    fun koin() {
        org.koin.core.context.stopKoin()
        org.koin.core.context.startKoin { }
    }

    @After
    fun noKoin() {
        org.koin.core.context.stopKoin()
    }

    private fun card(id: String) = Card(id, CardKind.MOVIE, "Titel $id")

    private fun shell(selected: RailDestination, content: @Composable () -> Unit) {
        compose.setContent {
            LanternTvShell(selected = selected, onSelect = {}, profileName = "Mette", onSettings = {}, onSwitchProfile = {}, onExit = {}) {
                content()
            }
        }
        compose.waitForIdle()
        // Let the screen's own first focus (after a few frames) happen before the test moves it.
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    private fun press(key: Key, times: Int = 1) = repeat(times) {
        compose.onRoot().performKeyInput { pressKey(key) }
        compose.waitForIdle()
    }

    private fun last(): String {
        val nodes = compose.onAllNodes(isFocused()).fetchSemanticsNodes()
        val text = nodes.firstNotNullOfOrNull { n ->
            n.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()
                ?: n.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text
        } ?: return "none:${nodes.size}"
        return text.removePrefix("Titel ").substringBefore(',')
    }

    private fun focus(description: String) {
        // Exactly this item, as the rail's way back does it (focus groups on the way do not redirect it).
        io.github.steffenbb.lanterntv.tv.design.HygFocusRestore.exactly {
            compose.onAllNodes(hasContentDescription(description, substring = true)).onFirst().requestFocus()
        }
        compose.waitForIdle()
        println("FOCUS $description -> ${last()}")
    }

    /** Left until focus is in the rail; returns what had focus just before. */
    private fun leftIntoRail(rail: String): String {
        var before = last()
        repeat(12) {
            press(Key.DirectionLeft)
            if (last() == rail) return before
            before = last()
        }
        error("never reached the rail; focus on ${last()}")
    }

    @Test
    fun catalogGridAndRail() {
        val items = (1..24).map { card("g-$it") }
        shell(RailDestination.Movies) {
            LanternTvBrowseContent(
                BrowseUiState("catalog:movie", title = "Film", items = items, total = 24, loading = false),
                TileActions.None, FeedbackHandler.None, BrowseCallbacks(),
            )
        }
        focus("Titel g-9")
        assertEquals("g-9", last())
        val leftFrom = leftIntoRail("Movies")
        assertTrue(leftFrom, leftFrom.startsWith("g-"))
        press(Key.DirectionRight)
        assertEquals(leftFrom, last())
    }

    /** A grid still loading its first page does not give focus to the sort chip; the first tile gets it when it comes. */
    @Test
    fun catalogFirstFocusWaitsForTheFirstPage() {
        val loading = BrowseUiState("catalog:movie", title = "Film", loading = true)
        var state by androidx.compose.runtime.mutableStateOf(loading)
        shell(RailDestination.Movies) {
            LanternTvBrowseContent(state, TileActions.None, FeedbackHandler.None, BrowseCallbacks())
        }
        assertTrue(last(), !last().contains("Sort", ignoreCase = true) && !last().contains("Sortér"))
        state = loading.copy(items = (1..12).map { card("g-$it") }, total = 12, loading = false)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        assertEquals("g-1", last())
    }

    @Test
    fun searchKeyboardAndRail() {
        shell(RailDestination.Search) {
            LanternTvSearchContent(SearchUiState(), TileActions.None, FeedbackHandler.None, SearchCallbacks(), claimFocus = false)
        }
        focus("b")
        val start = last()
        val leftFrom = leftIntoRail("Search")
        press(Key.DirectionRight)
        assertEquals(leftFrom, last())
        assertTrue(start.isNotEmpty())
    }

    @Test
    fun personPageAndRail() {
        val person = PersonPage(
            id = "1", name = "Mads Mikkelsen", knownFor = "Acting", birthYear = 1965,
            rows = listOf(Row("person:1:actor", "person_actor", Style.POSTER, title = "Som skuespiller", items = (1..9).map { card("p-$it") })),
        )
        shell(RailDestination.Home) {
            LanternTvPersonContent(PersonUiState("1", person = person, loading = false), TileActions.None, FeedbackHandler.None, onRetry = {}, claimFocus = false)
        }
        focus("Titel p-2")
        val leftFrom = leftIntoRail("Home")
        assertEquals("p-1", leftFrom)
        press(Key.DirectionRight)
        assertEquals("p-1", last())
    }

    private fun seriesState(): TitleUiState {
        val series = Card("series-1", CardKind.SERIES, "Borgen", year = 2010)
        val episodes = SeasonEpisodes(
            seriesId = "series-1",
            number = 2,
            episodes = (1..8).map { n -> Episode(id = "ep-$n", number = n, title = "Afsnit nummer $n", runtimeMinutes = 58) },
        )
        return TitleUiState(
            contentId = "series-1",
            detail = TitleDetail(card = series, overview = "Plot.", seasons = (1..3).map { SeasonSummary(it, episodeCount = 8) }, playContentId = "ep-1"),
            loading = false,
            selectedSeason = 2,
            episodes = episodes,
            play = NavIntent.Play("ep-1", PlayKind.EPISODE, null),
        )
    }

    @Test
    fun titlePageAndRail() {
        shell(RailDestination.Series) {
            LanternTvTitleContent(seriesState(), FeedbackHandler.None, TitleCallbacks())
        }
        focus("S2:E3")
        assertTrue(last(), last().startsWith("S2:E3"))
        val leftFrom = leftIntoRail("Series")
        assertTrue(leftFrom, leftFrom.startsWith("S2:E1"))
        press(Key.DirectionRight)
        assertTrue(last(), last().startsWith("S2:E1"))
    }

    private fun seasonTwo(label: String) = !label.startsWith("S2:E") && (label.contains("æson 2") || label.contains("eason 2"))

    /** Up from an episode lands on the season tab that is chosen (Sæson 2), not on the nearest tab. */
    @Test
    fun upFromAnEpisodeGoesToTheSelectedSeason() {
        shell(RailDestination.Series) {
            LanternTvTitleContent(seriesState(), FeedbackHandler.None, TitleCallbacks())
        }
        focus("S2:E3")
        assertTrue(last(), last().startsWith("S2:E3"))
        press(Key.DirectionUp)
        assertTrue(last(), seasonTwo(last()))
        // From the first episode too, after moving along the tabs without choosing one.
        press(Key.DirectionRight)
        press(Key.DirectionDown)
        assertTrue(last(), last().startsWith("S2:E"))
        press(Key.DirectionUp)
        assertTrue(last(), seasonTwo(last()))
    }
}
