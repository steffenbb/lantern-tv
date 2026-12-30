package io.github.steffenbb.lanterntv.core.ui

import io.github.steffenbb.lanterntv.api.model.Page
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.core.card
import io.github.steffenbb.lanterntv.core.data.PageState
import io.github.steffenbb.lanterntv.core.ui.LanternPageViewModel.Companion.toUi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class DistinctCardsTest {
    @Test
    fun repeatedIdsAreDroppedKeepingTheFirst() {
        val a = card("a")
        val list = listOf(a, card("b"), a.copy(title = "again"), card("c"))
        assertEquals(listOf("a", "b", "c"), list.distinctCards().map { it.id })
        assertEquals("Title a", list.distinctCards().first().title)
    }

    @Test
    fun aListWithoutRepeatsIsReturnedAsIs() {
        val list = listOf(card("a"), card("b"))
        assertSame(list, list.distinctCards())
    }

    @Test
    fun pageRowsAndRowIdsAreUnique() {
        val row = Row(id = "r", kind = "k", style = Style.POSTER, title = "R", items = listOf(card("a"), card("a"), card("b")))
        val page = Page(id = "home", rows = listOf(row, row.copy(title = "dup")))
        val ui = PageState("home", page).toUi(emptySet())
        assertEquals(1, ui.rows.size)
        assertEquals(listOf("a", "b"), ui.rows.single().items.map { it.id })
    }
}
