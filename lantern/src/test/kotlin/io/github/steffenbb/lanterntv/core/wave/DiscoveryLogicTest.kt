package io.github.steffenbb.lanterntv.core.wave

import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.core.FakeProfile
import io.github.steffenbb.lanterntv.core.R
import io.github.steffenbb.lanterntv.core.card
import io.github.steffenbb.lanterntv.core.data.FinishedTitles
import io.github.steffenbb.lanterntv.core.data.LiveRefresh
import io.github.steffenbb.lanterntv.core.data.RecentSearchStore
import io.github.steffenbb.lanterntv.core.data.RecentSearches
import io.github.steffenbb.lanterntv.core.ui.BadgeLabels
import io.github.steffenbb.lanterntv.core.ui.SearchSections
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DiscoveryLogicTest {
    private fun row(id: String, style: Style, vararg ids: String, deferred: Boolean = false) =
        Row(id = id, kind = id, style = style, title = id, items = ids.map { card(it) }, deferred = deferred)

    @Test
    fun finishedTitlesLeaveEveryRowAndEmptyRowsGo() {
        val continueCard = card("series-1").copy(action = Action.Play("episode-5"))
        val rows = listOf(
            Row(id = "continue", kind = "continue", style = Style.CONTINUE, title = "F", items = listOf(continueCard, card("m2"))),
            row("top", Style.POSTER, "m1", "m3"),
            row("solo", Style.POSTER, "m1"),
            row("later", Style.POSTER, deferred = true),
        )
        val out = FinishedTitles.withoutFinished(rows, setOf("m1", "episode-5"))
        assertEquals(listOf("continue", "top", "later"), out.map { it.id })
        assertEquals(listOf("m2"), out[0].items.map { it.id })
        assertEquals(listOf("m3"), out[1].items.map { it.id })
        assertTrue(FinishedTitles.withoutFinished(rows, emptySet()) === rows)
    }

    @Test
    fun playByIdOnlyCountsInContinueRows() {
        // A poster row's card that plays an episode stays: only "Fortsæt" follows the play id.
        val card = card("series-1").copy(action = Action.Play("episode-5"))
        val out = FinishedTitles.withoutFinished(listOf(Row(id = "p", kind = "p", style = Style.POSTER, title = "P", items = listOf(card))), setOf("episode-5"))
        assertEquals(1, out.single().items.size)
    }

    @Test
    fun finishedShare() {
        assertTrue(LiveRefresh.isFinished(5_600, 6_000))
        assertFalse(LiveRefresh.isFinished(3_000, 6_000))
        assertFalse(LiveRefresh.isFinished(null, 6_000))
        assertFalse(LiveRefresh.isFinished(10, 0))
    }

    @Test
    fun recentSearchesNewestFirstWithoutRepeats() {
        var list = emptyList<String>()
        list = RecentSearches.remember(list, "borgen", 3)
        list = RecentSearches.remember(list, "  Mads   Mikkelsen ", 3)
        list = RecentSearches.remember(list, "Borgen", 3)
        list = RecentSearches.remember(list, "x", 3)
        assertEquals(listOf("Borgen", "Mads Mikkelsen"), list)
        list = RecentSearches.remember(list, "dune", 3)
        list = RecentSearches.remember(list, "toy story", 3)
        assertEquals(listOf("toy story", "dune", "Borgen"), list)
    }

    @Test
    fun recentSearchesArePerProfile() = runTest {
        val profile = FakeProfile("a")
        val store = RecentSearchStore.InMemory()
        val recent = RecentSearches(store, profile.tracker)
        profile.tracker.current()
        recent.add("borgen")
        assertEquals(listOf("borgen"), recent.items.value)
        profile.key = "b"
        profile.tracker.current()
        assertEquals(emptyList(), recent.items.value)
        recent.add("dune")
        profile.key = "a"
        profile.tracker.current()
        assertEquals(listOf("borgen"), recent.items.value)
        recent.remove("BORGEN")
        assertEquals(emptyList(), recent.items.value)
    }

    @Test
    fun searchSectionsShowEachCardOnce() {
        val sections = listOf(
            row("search:people", Style.PEOPLE, "p1"),
            row("search:person_titles:1", Style.POSTER, "m1", "m2"),
            row("search:titles", Style.POSTER, "m2", "m3", "hidden"),
            row("search:collections", Style.POSTER, "hidden"),
        )
        val out = SearchSections.sections(sections, setOf("hidden"))
        assertEquals(listOf("search:people", "search:person_titles:1", "search:titles"), out.map { it.id })
        assertEquals(listOf("m3"), out[2].items.map { it.id })
    }

    @Test
    fun badgesAreLabelledUrgentFirst() {
        val shown = BadgeLabels.shown(listOf("watchlist", "4k", "watched", "last_chance", "some_code", "next"), max = 3)
        assertEquals(BadgeLabels.Shown(R.string.hyg_w_badge_last_chance, null, true), shown[0])
        assertEquals(BadgeLabels.Shown(null, "4K", false), shown[1])
        assertEquals(BadgeLabels.Shown(R.string.hyg_w_badge_watched, null, false), shown[2])
        assertEquals(listOf(BadgeLabels.Shown(null, "Ny", false)), BadgeLabels.shown(listOf("Ny")))
        // The picture's quality is one chip.
        assertEquals(listOf(BadgeLabels.Shown(null, "4K HDR", false), BadgeLabels.Shown(null, "Ny", false)), BadgeLabels.shown(listOf("4k", "Ny", "hdr")))
        assertEquals("4K HDR", BadgeLabels.quality(listOf("4K", "dolby_vision")))
        assertEquals("HDR", BadgeLabels.quality(listOf("hdr")))
    }
}
