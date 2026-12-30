package io.github.steffenbb.lanterntv.phone.logic

import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Facets
import io.github.steffenbb.lanterntv.api.model.Filter
import io.github.steffenbb.lanterntv.api.model.Person
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.api.model.TitleDetail
import io.github.steffenbb.lanterntv.api.model.Watched
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import io.github.steffenbb.lanterntv.core.nav.PlayKind
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.ui.PageUiState
import io.github.steffenbb.lanterntv.phone.browse.BrowseSheet
import io.github.steffenbb.lanterntv.phone.browse.BrowseSheets
import io.github.steffenbb.lanterntv.phone.ui.CalmMode
import io.github.steffenbb.lanterntv.phone.ui.RecentSearches
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhoneRowLogicTest {
    private fun cards(n: Int) = (1..n).map { Card("m$it", CardKind.MOVIE, "T$it") }
    private fun row(style: Style, n: Int, cursor: String? = null, browsable: Boolean = true, fallback: Style = Style.POSTER) =
        Row("r", "k", style, fallback, "Titel", items = cards(n), itemsCursor = cursor, browsable = browsable)

    @Test
    fun top10NeedsTenCardsElseFallsBack() {
        assertEquals(Style.TOP10, PhoneRowLogic.style(row(Style.TOP10, 12)))
        assertEquals(10, PhoneRowLogic.items(row(Style.TOP10, 12)).size)
        assertEquals(Style.LANDSCAPE, PhoneRowLogic.style(row(Style.TOP10, 7, fallback = Style.LANDSCAPE)))
        assertEquals(Style.POSTER, PhoneRowLogic.style(row(Style.TOP10, 7, fallback = Style.TOP10)))
    }

    @Test
    fun collectionNeedsItsSeriesAndThreePosters() {
        val seed = cards(1).first()
        assertEquals(Style.POSTER, PhoneRowLogic.style(row(Style.COLLECTION, 2).copy(seed = seed)))
        assertEquals(Style.COLLECTION, PhoneRowLogic.style(row(Style.COLLECTION, 3).copy(seed = seed)))
        // A row of several series' next films has no seed: posters.
        assertEquals(Style.POSTER, PhoneRowLogic.style(row(Style.COLLECTION, 8)))
        assertEquals(5, PhoneRowLogic.items(row(Style.COLLECTION, 9).copy(seed = seed)).size)
    }

    @Test
    fun seeAllOnlyWhenBrowsableAndMoreThanFits() {
        assertFalse(PhoneRowLogic.showSeeAll(row(Style.POSTER, 3)))
        assertTrue(PhoneRowLogic.showSeeAll(row(Style.POSTER, 5)))
        assertTrue(PhoneRowLogic.showSeeAll(row(Style.POSTER, 2, cursor = "c")))
        assertFalse(PhoneRowLogic.showSeeAll(row(Style.POSTER, 20, browsable = false)))
        assertFalse(PhoneRowLogic.showSeeAll(row(Style.TOP10, 10)))
        assertFalse(PhoneRowLogic.showSeeAll(row(Style.MOOD, 10, cursor = "c")))
    }

    @Test
    fun gridKeepsOneCellForSeeAll() {
        assertEquals(6, PhoneRowLogic.items(row(Style.GRID, 6)).size)
        assertFalse(PhoneRowLogic.showSeeAll(row(Style.GRID, 6)))
        assertEquals(5, PhoneRowLogic.items(row(Style.GRID, 9)).size)
        assertTrue(PhoneRowLogic.showSeeAll(row(Style.GRID, 9)))
    }

    @Test
    fun gridColumnsAndPaging() {
        assertEquals(3, PhoneRowLogic.gridColumns(411))
        assertEquals(4, PhoneRowLogic.gridColumns(600))
        // 60 items, 3 columns: loads from item 53 (two rows before the end).
        assertFalse(PhoneRowLogic.shouldLoadMore(52, 60, 3))
        assertTrue(PhoneRowLogic.shouldLoadMore(53, 60, 3))
        assertFalse(PhoneRowLogic.shouldLoadMore(-1, 0, 3))
    }

    @Test
    fun heroAdvancesOnlyWhenNotCalm() {
        assertTrue(PhoneRowLogic.heroAutoAdvances(calm = false, pageCount = 5, interacting = false))
        assertFalse(PhoneRowLogic.heroAutoAdvances(calm = true, pageCount = 5, interacting = false))
        assertFalse(PhoneRowLogic.heroAutoAdvances(calm = false, pageCount = 1, interacting = false))
        assertFalse(PhoneRowLogic.heroAutoAdvances(calm = false, pageCount = 5, interacting = true))
    }

    @Test
    fun heroWaitsLongerWhileItsTrailerPreviews() {
        assertEquals(PhoneRowLogic.HERO_ADVANCE_MS, PhoneRowLogic.heroAdvanceMs(previews = false))
        assertEquals(PhoneRowLogic.HERO_PREVIEW_ADVANCE_MS, PhoneRowLogic.heroAdvanceMs(previews = true))
        assertTrue(PhoneRowLogic.HERO_PREVIEW_ADVANCE_MS > PhoneRowLogic.HERO_ADVANCE_MS)
    }

    @Test
    fun calmFollowsSettingAndSystem() {
        assertTrue(CalmMode.resolve(preference = true, animatorScale = 1f))
        assertTrue(CalmMode.resolve(preference = false, animatorScale = 0f))
        assertFalse(CalmMode.resolve(preference = false, animatorScale = 0.5f))
    }
}

class ComingDateTest {
    @Test
    fun readsIsoDateFromMeta() {
        val card = Card("m", CardKind.MOVIE, "T", meta = listOf("Sæson 2", "2027-01-03"))
        assertEquals(LocalDate.of(2027, 1, 3), ComingDate.of(card))
        assertEquals(listOf("Sæson 2"), ComingDate.otherMeta(card))
        assertNull(ComingDate.of(Card("m", CardKind.MOVIE, "T", meta = listOf("snart"))))
    }

    @Test
    fun chipInDanishAndEnglish() {
        val date = LocalDate.of(2027, 1, 3) // a Sunday
        assertEquals("Søn 3. jan", ComingDate.chip(date, "da"))
        assertEquals("Sun 3 Jan", ComingDate.chip(date, "en"))
        assertEquals(9, ComingDate.daysUntil(date, LocalDate.of(2026, 12, 25)))
    }
}

class CardPlayTest {
    @Test
    fun playActionMovieOrOpen() {
        val episode = Card("episode-1", CardKind.EPISODE, "E", action = Action.Play("episode-1", 90))
        assertEquals(NavIntent.Play("episode-1", PlayKind.EPISODE, 90), CardPlay.intent(episode))
        val movie = Card("movie-1", CardKind.MOVIE, "M")
        assertEquals(NavIntent.Play("movie-1", PlayKind.MOVIE, null), CardPlay.intent(movie))
        val series = Card("series-1", CardKind.SERIES, "S")
        assertEquals(NavIntent.OpenTitle("series-1"), CardPlay.intent(series))
    }

    @Test
    fun resumesWhenStartedButNotDone() {
        assertTrue(CardPlay.resumes(Card("m", CardKind.MOVIE, "M", progress = 0.4f)))
        assertFalse(CardPlay.resumes(Card("m", CardKind.MOVIE, "M", progress = 0.99f)))
        assertFalse(CardPlay.resumes(Card("m", CardKind.MOVIE, "M")))
    }
}

class ActiveFiltersTest {
    @Test
    fun everyValueIsOneChipAndRemovesItself() {
        val filter = Filter(
            kinds = setOf(CardKind.SERIES),
            genres = setOf("Krimi", "Drama"),
            yearFrom = 1990, yearTo = 1999,
            runtimeMaxMinutes = 89,
            maxAgeRating = "11",
            minRating = 7f,
            watched = Watched.UNWATCHED,
            onMyList = true,
            quality = setOf("4k"),
            friendsSeen = true,
        )
        val chips = ActiveFilter.of(filter)
        assertEquals(11, chips.size)
        assertEquals(ActiveFilter.Genre("Drama"), chips[1])
        assertEquals(ActiveFilter.Runtime(RuntimeBand.SHORT, null, 89), chips.first { it.group == FilterGroup.RUNTIME })
        val withoutDrama = ActiveFilter.Genre("Drama").remove(filter)
        assertEquals(setOf("Krimi"), withoutDrama.genres)
        val cleared = chips.fold(filter) { f, chip -> chip.remove(f) }
        assertTrue(cleared.isEmpty)
    }

    @Test
    fun barOffersFacetGroupsOnlyWithValues() {
        val groups = FilterBar.groups(Facets(genres = mapOf("Krimi" to 3)))
        assertTrue(FilterGroup.GENRE in groups)
        assertFalse(FilterGroup.DECADE in groups)
        assertFalse(FilterGroup.QUALITY in groups)
        assertTrue(FilterGroup.TYPE in groups)
        assertTrue(FilterBar.isActive(FilterGroup.GENRE, Filter(genres = setOf("Krimi"))))
    }

    @Test
    fun facetsBestFirstAndDecadesNewestFirst() {
        assertEquals(listOf("Drama" to 9, "Krimi" to 9, "Komedie" to 2), FilterBar.ordered(mapOf("Komedie" to 2, "Krimi" to 9, "Drama" to 9)))
        assertEquals(listOf(2010, 1990), FilterBar.decades(Facets(decades = mapOf(1990 to 4, 2010 to 1))).map { it.first })
        assertEquals("Dansk", FilterBar.languageName("da", "da"))
        assertEquals("Swedish", FilterBar.languageName("sv", "en"))
    }

    @Test
    fun sheetSurvivesAsString() {
        listOf(null, BrowseSheet.SortSheet, BrowseSheet.AllFilters, BrowseSheet.Group(FilterGroup.QUALITY)).forEach {
            assertEquals(it, BrowseSheets.decode(BrowseSheets.encode(it)))
        }
        assertNull(BrowseSheets.decode("group:NOPE"))
    }
}

class HomeLogicTest {
    private val rowA = Row("a", "k", Style.POSTER, title = "A", items = listOf(Card("m1", CardKind.MOVIE, "M")))
    private val deferred = Row("d", "k", Style.POSTER, title = "D", deferred = true)
    private val heroRow = Row("h", "k", Style.HERO, title = "", items = listOf(Card("m2", CardKind.MOVIE, "H")))

    @Test
    fun fallsBackOnlyWhenNothingToShow() {
        assertTrue(HomeLogic.fallBack(PageUiState("home", loading = false, failure = ApiFailure.Network())))
        assertTrue(HomeLogic.fallBack(PageUiState("home", loading = false, failure = ApiFailure.Unauthorized)))
        assertTrue(HomeLogic.fallBack(PageUiState("home", loading = false, failure = ApiFailure.Server(502, null))))
        assertFalse(HomeLogic.fallBack(PageUiState("home", loading = false, failure = ApiFailure.Busy(5))))
        assertFalse(HomeLogic.fallBack(PageUiState("home", rows = listOf(rowA), loading = false, failure = ApiFailure.Network())))
        assertFalse(HomeLogic.fallBack(PageUiState("home", loading = true)))
    }

    @Test
    fun firstContentWhenSettled() {
        assertFalse(HomeLogic.firstContentShown(PageUiState("home", loading = true)))
        assertTrue(HomeLogic.firstContentShown(PageUiState("home", rows = listOf(rowA), loading = false)))
        assertTrue(HomeLogic.firstContentShown(PageUiState("home", loading = false, failure = ApiFailure.Busy(null))))
    }

    @Test
    fun rowsDropHiddenAndFillDeferred() {
        val state = PageUiState("home", rows = listOf(heroRow, rowA, deferred), loading = false)
        assertEquals(listOf("h", "a", "d"), HomeLogic.rows(state, emptyList(), emptyMap()).map { it.id })
        assertEquals(listOf("h", "d"), HomeLogic.rows(state, listOf("a"), emptyMap()).map { it.id })
        val filled = HomeLogic.rows(state, emptyList(), mapOf("d" to listOf(Card("x", CardKind.MOVIE, "X"))))
        assertEquals(1, filled.last().items.size)
        assertFalse(filled.last().deferred)
        // A HERO row becomes the pager when the page has no hero of its own.
        assertEquals(listOf("m2"), HomeLogic.hero(state).map { it.id })
        val withHero = state.copy(hero = listOf(Card("m9", CardKind.MOVIE, "H")))
        assertEquals(listOf("a", "d"), HomeLogic.rows(withHero, emptyList(), emptyMap()).map { it.id })
    }

    @Test
    fun moodChipOpensItsRow() {
        assertEquals("r1", HomeLogic.moodRowId(Card("mood", CardKind.MOOD, "Grin", action = Action.OpenRow("r1"))))
        assertNull(HomeLogic.moodRowId(Card("mood", CardKind.MOOD, "Grin")))
    }
}

class TitleLogicTest {
    private val detail = TitleDetail(
        card = Card("series-1", CardKind.SERIES, "Borgen", meta = listOf("S2:E5", "12 min tilbage"), callout = "Fordi du så Matador"),
        cast = listOf(Person("7", "Sidse Babett Knudsen", "Birgitte"), Person(null, "Ukendt")),
    )

    @Test
    fun resumeCodeAndReason() {
        assertEquals("S2:E5", TitleLogic.resumeCode(detail))
        assertEquals("Fordi du så Matador", TitleLogic.reasonLine(detail))
    }

    @Test
    fun castBecomesPeopleRow() {
        val row = TitleLogic.castRow(detail)!!
        assertEquals(Style.PEOPLE, row.style)
        assertEquals(listOf("Birgitte"), row.items[0].meta)
        assertEquals(Action.OpenPerson("7"), row.items[0].action)
        assertNull(TitleLogic.castRow(detail.copy(cast = emptyList())))
    }

    @Test
    fun datesStatusesAndPersonIds() {
        assertEquals("1. mar. 2024", TitleLogic.airDate("2024-03-01", "da"))
        assertEquals("1 Mar 2024", TitleLogic.airDate("2024-03-01", "en"))
        assertNull(TitleLogic.airDate("snart"))
        assertEquals("Har set den", TitleLogic.friendStatus("Completed"))
        assertEquals("Rewatching", TitleLogic.friendStatus("Rewatching", "en"))
        assertEquals(123L, TitleLogic.personNumber("person-tmdb-123"))
        assertEquals(5L, TitleLogic.personNumber("5"))
        assertNull(TitleLogic.personNumber("nobody"))
    }
}

class RecentSearchesTest {
    @Test
    fun newestFirstNoDuplicatesCapped() {
        var list = emptyList<String>()
        listOf("Borgen", "druk", "x", "Druk ", "a1", "a2", "a3", "a4", "a5").forEach { list = RecentSearches.add(list, it) }
        assertEquals(listOf("a5", "a4", "a3", "a2", "a1", "Druk"), list)
    }
}
