package org.siloserver.silo.tv.lantern

import android.app.Application
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.core.ui.PageUiState
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackHandler
import io.github.steffenbb.lanterntv.tv.page.LanternTvPageContent
import io.github.steffenbb.lanterntv.tv.page.PageCallbacks
import io.github.steffenbb.lanterntv.tv.rows.TileActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** D-pad on a Lantern TV page: Right/Left along a row, Down/Up between rows and to the hero. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w960dp-h540dp-land-television-xhdpi")
class LanternTvPageDpadTest {
    @get:Rule
    val compose = createComposeRule()

    private fun card(id: String) = Card(id, CardKind.MOVIE, "Titel $id")
    private fun row(id: String, style: Style = Style.POSTER) =
        Row(id = id, kind = "foryou", style = style, title = "Række $id", items = (1..12).map { card("$id-$it") })

    private val focused = mutableListOf<String>()

    @org.junit.Before
    fun koin() {
        org.koin.core.context.stopKoin()
        org.koin.core.context.startKoin { }
    }

    @org.junit.After
    fun noKoin() {
        org.koin.core.context.stopKoin()
    }

    private fun page(rows: List<Row>, shell: Boolean = true) {
        compose.setContent {
            if (shell) {
                io.github.steffenbb.lanterntv.tv.common.LanternTvShell(
                    selected = io.github.steffenbb.lanterntv.tv.common.RailDestination.entries.first { it.name.contains("HOME", true) || it.name.contains("HJEM", true) },
                    onSelect = {}, profileName = "Mette", onSettings = {}, onSwitchProfile = {}, onExit = {},
                ) { content(rows) }
            } else {
                content(rows)
            }
        }
        compose.waitForIdle()
        // The page's own first focus (after a few frames) lands before a test moves it.
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    @androidx.compose.runtime.Composable
    private fun content(rows: List<Row>) {
            LanternTvPageContent(
                state = PageUiState(pageId = "home", hero = listOf(card("hero")), rows = rows, loading = false),
                baseActions = TileActions(onOpen = { _, _ -> }, onFocus = { c, _ -> focused += c.id }),
                feedback = FeedbackHandler.None,
                callbacks = PageCallbacks(),
            )
    }

    private fun press(key: Key) {
        compose.onRoot().performKeyInput { pressKey(key) }
        compose.waitForIdle()
    }

    /** The focused tile's card id, read from its description ("Titel a-2, ..."). */
    private fun last(): String? {
        val nodes = compose.onAllNodes(isFocused()).fetchSemanticsNodes()
        val text = nodes.firstNotNullOfOrNull { n ->
            n.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()
                ?: n.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text
        } ?: return "none:${nodes.size}"
        return text.removePrefix("Titel ").substringBefore(',')
    }

    private fun focus(id: String) {
        io.github.steffenbb.lanterntv.tv.design.HygFocusRestore.exactly {
            compose.onAllNodes(hasContentDescription("Titel $id", substring = true)).onFirst().requestFocus()
        }
        compose.waitForIdle()
    }

    /** One press a row: Down and Up go tile to tile (row titles take no focus), Left/Right along the row. */
    @Test
    fun rightAndUpMoveFocus() {
        page(listOf(row("a"), row("b"), row("c")))
        focus("a-1")
        assertEquals("a-1", last())
        press(Key.DirectionRight)
        assertEquals("a-2", last())
        press(Key.DirectionRight)
        assertEquals("a-3", last())
        press(Key.DirectionLeft)
        assertEquals("a-2", last())
        press(Key.DirectionDown)
        assertEquals("b", last()?.substringBefore('-'))
        press(Key.DirectionRight)
        assertEquals("b", last()?.substringBefore('-'))
        press(Key.DirectionDown)
        assertEquals("c", last()?.substringBefore('-'))
        press(Key.DirectionUp)
        assertEquals("b", last()?.substringBefore('-'))
        press(Key.DirectionUp)
        assertEquals("a", last()?.substringBefore('-'))
        press(Key.DirectionUp)
        assertEquals("Play", last())
    }

    /** Where the focused element is on screen (dp from the top), so a move that leaves it off screen shows. */
    private fun focusedTop(): Int? {
        val node = compose.onAllNodes(isFocused()).fetchSemanticsNodes().firstOrNull() ?: return null
        return (node.boundsInRoot.top / 2f).toInt()  // xhdpi: 2 px a dp
    }

    @Test
    fun focusedRowStaysOnScreen() {
        page(listOf(row("a"), row("b"), row("c"), row("d"), row("e"), row("f")))
        focus("a-1")
        val seq = mutableListOf("${last()}@${focusedTop()}")
        repeat(5) { press(Key.DirectionDown); seq += "${last()}@${focusedTop()}" }
        repeat(5) { press(Key.DirectionUp); seq += "${last()}@${focusedTop()}" }
        println("TRACE2 " + seq.joinToString(" | "))
        seq.drop(1).forEach { entry ->
            val top = entry.substringAfter('@').toIntOrNull()
            assertTrue("$entry is off screen", top != null && top in 0..500)
        }
    }

    /** Hjem opens on the hero's Afspil: Down must reach the first row (it did not on the TV). */
    @Test
    fun downFromTheHeroReachesTheRows() {
        page(listOf(row("a"), row("b"), row("c")))
        // As the page opens: focus on Afspil (from the first row, Up gets there too).
        focus("a-1")
        press(Key.DirectionUp)
        assertEquals("Play", last())
        val seq = mutableListOf(last())
        press(Key.DirectionDown); seq += last()
        press(Key.DirectionDown); seq += last()
        println("TRACE3 " + seq.joinToString(" | "))
        assertEquals("a", seq[1]?.substringBefore('-'))
        assertEquals("b", seq[2]?.substringBefore('-'))
    }

    /** Every row style Hjem mixes (GRID moves inside its own 2 × 3 first): Down then Up through all, one row a press. */
    @Test
    fun throughEveryStyle() {
        val styles = listOf(Style.CONTINUE, Style.POSTER, Style.TOP10, Style.LANDSCAPE, Style.BECAUSE, Style.FRIENDS,
            Style.COMING, Style.TRAILERS, Style.PEOPLE, Style.POSTER, Style.LANDSCAPE, Style.POSTER)
        val rows = styles.mapIndexed { i, st ->
            val r = row("r$i", st)
            if (st == Style.BECAUSE) r.copy(seed = card("seed")) else r
        }
        page(rows)
        focus("r0-1")
        val seq = mutableListOf(last())
        repeat(rows.size - 1) { press(Key.DirectionDown); seq += last() }
        repeat(rows.size - 1) { press(Key.DirectionUp); seq += last() }
        println("TRACE " + seq.joinToString(" | "))
        val rowsSeen = seq.map { it?.substringBefore('-') }
        val expected = (0 until rows.size).map { "r$it" } + (rows.size - 2 downTo 0).map { "r$it" }
        assertEquals(expected, rowsSeen)
    }

    /** A Spotlight row between: it goes full screen with focus, and Down/Up still move one row a press. */
    @Test
    fun withSpotlightRow() {
        page(listOf(row("a"), row("s", Style.SPOTLIGHT), row("c")))
        focus("a-1")
        press(Key.DirectionDown)
        assertEquals("s-1", last())
        press(Key.DirectionRight)
        assertEquals("s-2", last())
        press(Key.DirectionDown)
        assertEquals("c", last()?.substringBefore('-'))
        press(Key.DirectionUp)
        assertEquals("s", last()?.substringBefore('-'))
        press(Key.DirectionUp)
        assertEquals("a", last()?.substringBefore('-'))
    }

    /** Left from a tile goes into the rail on the selected tab (Hjem); Right comes back to the same tile. */
    @Test
    fun railAndBack() {
        page(listOf(row("a"), row("b"), row("c")))
        focus("b-3")
        assertEquals("b-3", last())
        press(Key.DirectionLeft); press(Key.DirectionLeft)
        assertEquals("b-1", last())
        press(Key.DirectionLeft)
        assertEquals("Home", last())
        press(Key.DirectionRight)
        assertEquals("b-1", last())
        // Back into the rail by Back's way too (the rail takes focus on the selected tab).
        focus("c-4")
        press(Key.DirectionLeft); press(Key.DirectionLeft); press(Key.DirectionLeft); press(Key.DirectionLeft)
        assertEquals("Home", last())
        press(Key.DirectionRight)
        assertEquals("c-1", last())
        // From the hero's Afspil too.
        focus("a-1")
        press(Key.DirectionUp)
        assertEquals("Play", last())
        press(Key.DirectionLeft)
        assertEquals("Home", last())
        press(Key.DirectionRight)
        assertEquals("Play", last())
    }

    /** Moving in the rail and then Right still returns to the page, not to a dead end. */
    @Test
    fun railMoveThenRight() {
        page(listOf(row("a"), row("b")))
        focus("a-2")
        press(Key.DirectionLeft); press(Key.DirectionLeft)
        assertEquals("Home", last())
        press(Key.DirectionDown)
        assertEquals("Movies", last())
        press(Key.DirectionRight)
        assertEquals("a-1", last())
    }
}
