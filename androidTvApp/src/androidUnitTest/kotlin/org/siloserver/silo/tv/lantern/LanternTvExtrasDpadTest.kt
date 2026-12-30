package org.siloserver.silo.tv.lantern

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.Artwork
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.CastMember
import io.github.steffenbb.lanterntv.api.model.CastPanel
import io.github.steffenbb.lanterntv.api.model.KnownTitle
import io.github.steffenbb.lanterntv.api.model.Person
import io.github.steffenbb.lanterntv.api.model.WrappedSlide
import io.github.steffenbb.lanterntv.api.model.Wrapup
import io.github.steffenbb.lanterntv.core.extras.Loadable
import io.github.steffenbb.lanterntv.tv.extras.LanternScreensaverSlides
import io.github.steffenbb.lanterntv.tv.extras.TvCastPanelContent
import io.github.steffenbb.lanterntv.tv.extras.TvWrapupContent
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** D-pad on wave 4's TV screens: Dit år's slides, the cast panel and the screensaver. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w960dp-h540dp-land-television-xhdpi")
class LanternTvExtrasDpadTest {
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

    private fun settle() {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    private fun press(key: Key, times: Int = 1) = repeat(times) {
        compose.onRoot().performKeyInput { pressKey(key) }
        compose.waitForIdle()
    }

    private fun focused(): String {
        val nodes = compose.onAllNodes(isFocused()).fetchSemanticsNodes()
        return nodes.firstNotNullOfOrNull { n ->
            n.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()
                ?: n.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text
        } ?: "none:${nodes.size}"
    }

    @Test
    fun wrapupSlidesTurnWithLeftAndRightAndOkOpens() {
        val dune = Card("movie-1", CardKind.MOVIE, "Dune")
        val wrapup = Wrapup(
            year = 2026,
            slides = listOf(
                WrappedSlide("total", "Dit år på Lantern", "41 film og 212 afsnit", "142"),
                WrappedSlide("top_movies", "Årets film", "Dune", cards = listOf(dune)),
                WrappedSlide("weekday", "Din yndlingsdag", "fredag", "31"),
            ),
        )
        val opened = mutableListOf<String>()
        compose.setContent { TvWrapupContent(2026, null, Loadable.Ready(wrapup), onOpen = { opened += it.id }, onRetry = {}) }
        settle()
        assertTrue(focused(), focused().endsWith("1/3"))
        press(Key.DirectionRight)
        assertTrue(focused(), focused().endsWith("2/3"))
        press(Key.DirectionCenter)
        assertEquals(listOf("movie-1"), opened)
        press(Key.DirectionRight, 3)
        assertTrue(focused(), focused().endsWith("3/3"))
        press(Key.DirectionLeft, 5)
        assertTrue(focused(), focused().endsWith("1/3"))
    }

    @Test
    fun castPanelPutsKnownPeopleFirstAndOkOpensThePerson() {
        val panel = CastPanel(
            listOf(
                CastMember(Person("1", "Anders", "Kasper")),
                CastMember(Person("20", "Sidse Babett Knudsen", "Birgitte Nyborg"), knownFrom = listOf(KnownTitle("s7", "Borgen", 2022, CardKind.SERIES))),
                CastMember(Person("30", "Lars Mikkelsen", "Gæst"), guest = true),
            ),
        )
        val opened = mutableListOf<String>()
        compose.setContent {
            val first = androidx.compose.runtime.remember { FocusRequester() }
            Column { TvCastPanelContent(Loadable.Ready(panel), first, onPerson = { opened += it }, onRetry = {}) }
            androidx.compose.runtime.LaunchedEffect(Unit) { first.requestFocus() }
        }
        settle()
        assertTrue(focused(), focused().startsWith("Sidse Babett Knudsen") && focused().contains("Borgen (2022)"))
        press(Key.DirectionDown)
        assertTrue(focused(), focused().startsWith("Anders"))
        press(Key.DirectionUp)
        press(Key.DirectionCenter)
        settle()
        assertEquals(listOf("20"), opened)
    }

    @Test
    fun screensaverOkOpensTheTitleAndOtherKeysEndIt() {
        compose.mainClock.autoAdvance = false
        val cards = listOf(
            Card("m1", CardKind.MOVIE, "Jagten", match = 94, artwork = Artwork(backdrop = "https://img/b1")),
            Card("m2", CardKind.MOVIE, "Druk", match = 90, artwork = Artwork(backdrop = "https://img/b2"), action = Action.OpenDetail("m2")),
        )
        val opened = mutableListOf<String>()
        var exits = 0
        compose.setContent { LanternScreensaverSlides(cards, calm = true, onOpen = { opened += it.id }, onExit = { exits++ }) }
        compose.mainClock.advanceTimeBy(500)
        press(Key.DirectionCenter)
        assertEquals(listOf("m1"), opened)
        press(Key.DirectionDown)
        assertEquals(1, exits)
    }
}
