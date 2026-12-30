package io.github.steffenbb.lanterntv.phone.logic

import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.Facets
import io.github.steffenbb.lanterntv.api.model.Filter
import io.github.steffenbb.lanterntv.api.model.Genre
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.core.ui.PageUiState
import io.github.steffenbb.lanterntv.phone.FakeData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class Round2LogicTest {
    private val genres = listOf(Genre("Krimi", 40, "b1"), Genre("Drama", 30))

    @Test
    fun genresRowFromTheApiAndItsPlace() {
        val row = GenreRowLogic.fromGenres("movie", genres, "Genrer", "Alle film", 1204)
        assertTrue(GenreRowLogic.isGenreRow(row))
        val all = GenreRowLogic.allCard(row)!!
        assertEquals(Action.OpenCatalog("movie", null), all.action)
        assertEquals(1204, GenreRowLogic.count(all))
        assertEquals(listOf("Krimi", "Drama"), GenreRowLogic.genreCards(row).map { it.title })
        assertEquals(Action.OpenCatalog("movie", "Krimi"), GenreRowLogic.genreCards(row).first().action)

        val rows = listOf(FakeData.top10Row, FakeData.posterRow)
        assertEquals(listOf("top10", row.id, FakeData.posterRow.id), GenreRowLogic.withGenres(rows, row).map { it.id })
        // The server's own genres row wins.
        val server = row.copy(id = "movie.genres")
        assertEquals(rows + server, GenreRowLogic.withGenres(rows + server, row))
        assertEquals(rows, GenreRowLogic.withGenres(rows, null))
    }

    @Test
    fun allCardCountFromTheCatalogWhenTheServerSentNone() {
        val row = GenreRowLogic.fromGenres("tv", genres, "Genrer", "Alle serier", null)
        assertNull(GenreRowLogic.count(GenreRowLogic.allCard(row)!!))
        assertEquals(318, GenreRowLogic.count(GenreRowLogic.allCard(GenreRowLogic.withTotal(row, 318))!!))
        assertEquals(1204, GenreRowLogic.count(FakeData.card("x", "x", meta = listOf("1.204 titler"))))
        assertFalse(GenreRowLogic.isGenreRow(FakeData.moodRow))
    }

    @Test
    fun newAndComingTakesTheHomeRowsInOrder() {
        fun row(id: String, kind: String, style: Style = Style.LANDSCAPE) = Row(id, kind, style, title = id, items = listOf(FakeData.druk))
        val state = PageUiState(
            "home",
            rows = listOf(
                row("c", "home.coming:1", Style.COMING), row("p", "because:2", Style.POSTER), row("n", "new"),
                row("s", "new_seasons"), row("r", "released"), row("e", "new").copy(id = "empty", items = emptyList()),
            ),
            loading = false,
        )
        val parts = NewAndComingLogic.parts(state)
        assertEquals(listOf("n", "r", "s", "c"), parts.map { it.row.id })
        assertEquals(NewAndComingLogic.Section.COMING, parts.last().section)
        assertEquals(listOf("n", "r", "c"), NewAndComingLogic.parts(state, hiddenRows = listOf("s")).map { it.row.id })
    }

    @Test
    fun mySideRows() {
        val state = PageUiState("home", rows = FakeData.homeRows, loading = false)
        assertEquals(FakeData.continueRow.id, MySideLogic.continueRow(state)?.id)
        assertEquals(FakeData.gridRow.id, MySideLogic.myListRow(state)?.id)
    }

    @Test
    fun catalogFilterGroupsCountriesAndAges() {
        val facets = Facets(countries = mapOf("DK" to 5), ageRatings = mapOf("A" to 2, "11" to 3, "15" to 4))
        val groups = FilterBar.groups(facets, includeType = false)
        assertFalse(FilterGroup.TYPE in groups)
        assertTrue(FilterGroup.COUNTRY in groups)
        assertFalse(FilterGroup.COUNTRY in FilterBar.groups(Facets()))
        assertEquals(listOf("A" to 2, "7" to 2, "11" to 5, "15" to 9), FilterBar.ageOptions(facets))
        assertEquals(listOf<Pair<String, Int?>>("A" to null, "7" to null, "11" to null, "15" to null), FilterBar.ageOptions(Facets()))
        assertEquals(ActiveFilter.Country("DK"), ActiveFilter.of(Filter(countries = setOf("DK"))).single())
        assertEquals(FilterGroup.COUNTRY, ActiveFilter.Country("DK").group)
    }
}
