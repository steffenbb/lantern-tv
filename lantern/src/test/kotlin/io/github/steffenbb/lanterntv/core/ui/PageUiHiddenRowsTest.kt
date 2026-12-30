package io.github.steffenbb.lanterntv.core.ui

import io.github.steffenbb.lanterntv.api.model.Page
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.core.card
import io.github.steffenbb.lanterntv.core.data.HiddenRow
import io.github.steffenbb.lanterntv.core.data.PageState
import io.github.steffenbb.lanterntv.core.ui.LanternPageViewModel.Companion.toUi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PageUiHiddenRowsTest {
    private fun row(id: String, kind: String) = Row(id, kind, Style.POSTER, title = id, items = listOf(card("$id-1")))

    @Test
    fun fewerRowRemovesEveryRowOfThatKind() {
        val state = PageState(
            "movie",
            Page("movie", rows = listOf(row("movie.theme:1", "theme"), row("top10", "top10"), row("movie.theme:2", "theme"))),
        )
        assertEquals(3, state.toUi(emptySet()).rows.size)
        val ui = state.toUi(emptySet(), setOf(HiddenRow("movie.theme:1", "theme")))
        assertEquals(listOf("top10"), ui.rows.map { it.id })
    }

    @Test
    fun theNewPageHasNoHero() {
        val state = PageState("new", Page("new", rows = listOf(row("new.upcoming", "upcoming"), row("new.requests", "requests"))))
        val ui = state.toUi(setOf("new.requests-1"))
        assertTrue(ui.hero.isEmpty())
        assertEquals(listOf("new.upcoming"), ui.rows.map { it.id })
        assertFalse(ui.isEmpty)
        assertFalse(ui.loading)
    }
}
