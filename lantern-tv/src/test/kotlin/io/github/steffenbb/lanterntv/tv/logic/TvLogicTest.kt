package io.github.steffenbb.lanterntv.tv.logic

import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Filter
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Sort
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.api.model.Watched
import io.github.steffenbb.lanterntv.core.nav.PlayKind
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.ui.PageUiState
import io.github.steffenbb.lanterntv.tv.browse.ActiveFilter
import io.github.steffenbb.lanterntv.tv.browse.BrowseFilters
import io.github.steffenbb.lanterntv.tv.browse.RuntimePreset
import io.github.steffenbb.lanterntv.tv.calm.LanternMotionPolicy
import io.github.steffenbb.lanterntv.tv.focus.EdgeBringIntoViewSpec
import io.github.steffenbb.lanterntv.tv.focus.FocusPivot
import io.github.steffenbb.lanterntv.tv.page.shouldFallBack
import io.github.steffenbb.lanterntv.tv.rows.HeroRotation
import io.github.steffenbb.lanterntv.tv.rows.RowStyles
import io.github.steffenbb.lanterntv.tv.rows.playIntentFor
import io.github.steffenbb.lanterntv.tv.rows.tileDescription
import io.github.steffenbb.lanterntv.core.data.RecentSearches
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RowStylesTest {
    private fun card(i: Int) = Card("c$i", CardKind.MOVIE, "T$i")
    private fun row(style: Style, n: Int, browsable: Boolean = true, cursor: String? = null, fallback: Style = Style.POSTER) =
        Row("r", "k", style, fallback, "Titel", items = (1..n).map(::card), browsable = browsable, itemsCursor = cursor)

    @Test fun knownStyleIsDrawnAsItself() = assertEquals(Style.TOP10, RowStyles.resolve(Style.TOP10, Style.POSTER))

    @Test fun undrawableStyleFallsBackToRowFallback() =
        assertEquals(Style.LANDSCAPE, RowStyles.resolve(Style.TRAILERS, Style.LANDSCAPE, drawable = Style.entries.toSet() - Style.TRAILERS))

    @Test fun undrawableFallbackEndsAtPoster() =
        assertEquals(Style.POSTER, RowStyles.resolve(Style.TRAILERS, Style.COMING, drawable = setOf(Style.POSTER)))

    @Test fun missingStyleIsPoster() = assertEquals(Style.POSTER, RowStyles.resolve(null, null))

    @Test fun seeAllOnlyWhenLongerThanVisible() {
        assertFalse(RowStyles.showsSeeAll(row(Style.POSTER, 7)))
        assertTrue(RowStyles.showsSeeAll(row(Style.POSTER, 8)))
        assertTrue(RowStyles.showsSeeAll(row(Style.POSTER, 3, cursor = "next")))
        assertFalse(RowStyles.showsSeeAll(row(Style.POSTER, 20, browsable = false)))
        assertFalse(RowStyles.showsSeeAll(row(Style.MOOD, 20)))
        assertTrue(RowStyles.showsSeeAll(row(Style.GRID, 4)))
        assertFalse(RowStyles.showsSeeAll(row(Style.CONTINUE, 4)))
        assertTrue(RowStyles.showsSeeAll(row(Style.CONTINUE, 5)))
    }

    @Test fun top10ShowsExactlyTen() = assertEquals(10, RowStyles.itemsFor(row(Style.TOP10, 14), Style.TOP10).size)

    @Test fun heroRotationIsStableForASessionAndInRange() {
        val first = HeroRotation.index("home", 5, seed = 42)
        repeat(3) { assertEquals(first, HeroRotation.index("home", 5, seed = 42)) }
        assertTrue(first in 0 until 5)
        assertEquals(0, HeroRotation.index("home", 1))
        assertEquals(0, HeroRotation.index("home", 0))
    }

    @Test fun playKeyPlaysMoviesEpisodesAndPlayActionsOnly() {
        assertEquals(PlayKind.MOVIE, playIntentFor(Card("m", CardKind.MOVIE, "M"))?.kind)
        assertEquals(PlayKind.EPISODE, playIntentFor(Card("e", CardKind.EPISODE, "E"))?.kind)
        assertNull(playIntentFor(Card("s", CardKind.SERIES, "S")))
        val next = playIntentFor(Card("s", CardKind.SERIES, "S", action = Action.Play("episode-9", 120)))
        assertEquals("episode-9", next?.id)
        assertEquals(PlayKind.EPISODE, next?.kind)
        assertEquals(120L, next?.resumeSeconds)
        assertNull(playIntentFor(Card("p", CardKind.PERSON, "P")))
    }

    @Test fun tileDescriptionSaysTitleYearMetaAndProgress() =
        assertEquals("Borgen, 2010, S2:E5 · 12 min tilbage, 80 %", tileDescription(Card("b", CardKind.EPISODE, "Borgen", year = 2010, meta = listOf("S2:E5", "12 min tilbage"), progress = 0.8f)))
}

class FocusMathTest {
    @Test fun pivotAlignsTheRowHoldingTheTile() {
        // Rows at 0–300, 300–600, 600–900; a tile at 380 in the second row.
        val rows = listOf(0f to 300f, 300f to 600f, 600f to 900f)
        assertEquals(300f - 20f, FocusPivot.scrollDistance(offset = 380f, pivotPx = 20f, itemStarts = rows))
        // Back up: the first row's start returns to the pivot.
        assertEquals(-20f + 0f, FocusPivot.scrollDistance(offset = 50f, pivotPx = 20f, itemStarts = rows))
    }

    @Test fun pivotWithoutRowsAlignsTheRequestItself() = assertEquals(80f, FocusPivot.scrollDistance(100f, 20f))

    @Test fun pivotInListComesFromTheScreenFraction() {
        assertEquals(1080f * 0.55f - 500f, FocusPivot.pivotInList(0.55f, 1080f, 500f), 0.001f)
        assertEquals(0f, FocusPivot.pivotInList(0.55f, 1080f, 900f))
    }

    @Test fun rowsKeepTheFocusedTileInsideTheEdges() {
        // Visible already.
        assertEquals(0f, EdgeBringIntoViewSpec.edgeDistance(200f, 100f, 1000f, 96f, 200f))
        // Past the trailing edge: scroll so it ends 200 px before the end.
        assertEquals(50f, EdgeBringIntoViewSpec.edgeDistance(750f, 100f, 1000f, 96f, 200f))
        // Before the leading edge.
        assertEquals(-46f, EdgeBringIntoViewSpec.edgeDistance(50f, 100f, 1000f, 96f, 200f))
        // A tile wider than the room never scrolls its start past the leading edge.
        assertEquals(4f, EdgeBringIntoViewSpec.edgeDistance(100f, 900f, 1000f, 96f, 200f))
    }
}

class CalmModeTest {
    @Test fun fullMotionByDefault() = assertEquals(LanternMotionPolicy.Full, LanternMotionPolicy.decide(false, 1f, false))

    @Test fun calmSettingDropsPreviewsCrossfadesAndScale() {
        val p = LanternMotionPolicy.decide(calmSetting = true, animatorScale = 1f, lowRamDevice = false)
        assertFalse(p.previews)
        assertFalse(p.backdropCrossfade)
        assertFalse(p.focusScale)
        assertFalse(p.textMotion)
        assertTrue(p.calm)
    }

    @Test fun removeAnimationsIsCalmMode() = assertTrue(LanternMotionPolicy.decide(false, 0f, false).calm)

    @Test fun lowRamKeepsScaleButDropsPreviewsAndCrossfades() {
        val p = LanternMotionPolicy.decide(calmSetting = false, animatorScale = 1f, lowRamDevice = true)
        assertTrue(p.focusScale)
        assertFalse(p.previews)
        assertFalse(p.backdropCrossfade)
        assertTrue(p.smallBackdrops)
    }
}

class FallbackTest {
    private fun failed(f: ApiFailure, fromCache: Boolean = false) = PageUiState("home", loading = false, failure = f, fromCache = fromCache)

    @Test fun unreachableWithNothingCachedFallsBack() {
        assertTrue(shouldFallBack(failed(ApiFailure.Unauthorized)))
        assertTrue(shouldFallBack(failed(ApiFailure.Network())))
        assertTrue(shouldFallBack(failed(ApiFailure.Server(502, "upstream_unavailable"))))
    }

    @Test fun busyOrUnknownPageShowsTheCalmError() {
        assertFalse(shouldFallBack(failed(ApiFailure.Busy(5))))
        assertFalse(shouldFallBack(failed(ApiFailure.NotFound("unknown_page"))))
    }

    @Test fun aPageOnScreenNeverFallsBack() {
        val withRows = failed(ApiFailure.Network()).copy(rows = listOf(Row("r", "k", Style.POSTER, title = "x", items = listOf(Card("a", CardKind.MOVIE, "A")))))
        assertFalse(shouldFallBack(withRows))
        assertFalse(shouldFallBack(PageUiState("home", loading = true)))
    }
}

class BrowseFiltersTest {
    private val filter = Filter(
        kinds = setOf(CardKind.SERIES, CardKind.MOVIE),
        genres = setOf("Krimi", "Drama"),
        yearFrom = 2010, yearTo = 2019,
        runtimeMinMinutes = 90, runtimeMaxMinutes = 120,
        languages = setOf("da"),
        maxAgeRating = "11",
        minRating = 7f,
        watched = Watched.UNWATCHED,
        onMyList = true,
        quality = setOf("4k"),
        friendsSeen = true,
    )

    @Test fun everyAppliedFilterBecomesAChipInSheetOrder() {
        val chips = BrowseFilters.active(filter)
        assertEquals(
            listOf(
                ActiveFilter.Kind(CardKind.MOVIE), ActiveFilter.Kind(CardKind.SERIES),
                ActiveFilter.Genre("Drama"), ActiveFilter.Genre("Krimi"),
                ActiveFilter.Decade(2010, 2019), ActiveFilter.Runtime(90, 120),
                ActiveFilter.Language("da"), ActiveFilter.Age("11"), ActiveFilter.MinRating(7f),
                ActiveFilter.WatchedState(Watched.UNWATCHED), ActiveFilter.OnMyList(true),
                ActiveFilter.Quality("4k"), ActiveFilter.FriendsSeen(true),
            ),
            chips,
        )
        assertTrue(BrowseFilters.active(Filter()).isEmpty())
    }

    @Test fun removingEveryChipClearsTheFilter() {
        val cleared = BrowseFilters.active(filter).fold(filter) { f, chip -> BrowseFilters.remove(f, chip) }
        assertTrue(cleared.isEmpty)
    }

    @Test fun removingOneGenreKeepsTheOthers() =
        assertEquals(setOf("Drama"), BrowseFilters.remove(filter, ActiveFilter.Genre("Krimi")).genres)

    @Test fun facetValuesWithZeroAreHiddenAndSortedByCount() =
        assertEquals(listOf("Drama" to 31, "Krimi" to 18, "Familie" to 4), BrowseFilters.visible(mapOf("Krimi" to 18, "Dokumentar" to 0, "Drama" to 31, "Familie" to 4)))

    @Test fun nextPageTwoRowsBeforeTheEnd() {
        assertEquals(30, io.github.steffenbb.lanterntv.tv.browse.BrowsePageSize)
        assertFalse(io.github.steffenbb.lanterntv.tv.browse.shouldLoadMore(lastVisibleIndex = 17, loaded = 30, columns = 6))
        assertTrue(io.github.steffenbb.lanterntv.tv.browse.shouldLoadMore(lastVisibleIndex = 18, loaded = 30, columns = 6))
        assertFalse(io.github.steffenbb.lanterntv.tv.browse.shouldLoadMore(lastVisibleIndex = 0, loaded = 0, columns = 6))
    }

    @Test fun runtimePresetsRoundTrip() {
        RuntimePreset.entries.forEach { assertEquals(it, RuntimePreset.of(it.min, it.max)) }
        assertNull(RuntimePreset.of(10, 20))
    }

    @Test fun recentSearchesAreNewestFirstWithoutDuplicates() {
        // Kept per profile in the core now (RecentSearches); the TV draws its list.
        var all = emptyList<String>()
        listOf("Borgen", "druk", "borgen", "x").forEach { all = RecentSearches.remember(all, it, 6) }
        assertEquals("borgen", all[0])
        assertEquals(1, all.count { it.equals("borgen", ignoreCase = true) })
        assertFalse("x" in all)
    }
}

class Round2LogicTest {
    @Test fun holdingAcceleratesAfter400ms() {
        assertEquals(1, io.github.steffenbb.lanterntv.tv.focus.HoldAcceleration.steps(0))
        assertEquals(1, io.github.steffenbb.lanterntv.tv.focus.HoldAcceleration.steps(399))
        assertEquals(2, io.github.steffenbb.lanterntv.tv.focus.HoldAcceleration.steps(400))
        assertEquals(2, io.github.steffenbb.lanterntv.tv.focus.HoldAcceleration.steps(1199))
        assertEquals(3, io.github.steffenbb.lanterntv.tv.focus.HoldAcceleration.steps(1200))
    }

    @Test fun backGoesSheetThenRowStartThenPageTopThenRailThenExit() {
        val b = io.github.steffenbb.lanterntv.tv.page.PageBack
        assertEquals(io.github.steffenbb.lanterntv.tv.page.BackStep.CloseSheet, b.decide(sheetOpen = true, rowScrolled = true, pageScrolled = true, inRail = false))
        assertEquals(io.github.steffenbb.lanterntv.tv.page.BackStep.RowStart, b.decide(false, rowScrolled = true, pageScrolled = true, inRail = false))
        assertEquals(io.github.steffenbb.lanterntv.tv.page.BackStep.PageTop, b.decide(false, rowScrolled = false, pageScrolled = true, inRail = false))
        assertEquals(io.github.steffenbb.lanterntv.tv.page.BackStep.FocusRail, b.decide(false, false, false, inRail = false))
        assertEquals(io.github.steffenbb.lanterntv.tv.page.BackStep.ConfirmExit, b.decide(false, false, false, inRail = true))
    }

    private fun r(id: String, deferred: Boolean = false, items: Int = 0) =
        Row(id, "k", Style.POSTER, title = id, deferred = deferred, items = (1..items).map { Card("$id-$it", CardKind.MOVIE, "x") })

    @Test fun deferredRowsLoadTwoRowsBeforeView() {
        val rows = listOf(r("a", items = 5), r("b", items = 5), r("c", deferred = true), r("d", deferred = true), r("e", deferred = true))
        assertEquals(listOf("c"), RowStyles.deferredToFetch(rows, lastVisibleIndex = 0, inFlight = emptySet()))
        assertEquals(listOf("c", "d"), RowStyles.deferredToFetch(rows, lastVisibleIndex = 1, inFlight = emptySet()))
        assertEquals(listOf("d"), RowStyles.deferredToFetch(rows, lastVisibleIndex = 1, inFlight = setOf("c")))
        // A deferred row already filled is not fetched again.
        assertTrue(RowStyles.deferredToFetch(listOf(r("x", deferred = true, items = 3)), 5, emptySet()).isEmpty())
    }

    @Test fun headersOpenGridsOnBrowsableRowsOnly() {
        assertTrue(RowStyles.headerOpensGrid(r("a", items = 3)))
        assertFalse(RowStyles.headerOpensGrid(r("a").copy(browsable = false)))
        assertFalse(RowStyles.headerOpensGrid(r("g").copy(kind = RowStyles.GENRES_KIND, style = Style.MOOD)))
        assertFalse(RowStyles.headerOpensGrid(r("s").copy(style = Style.SPOTLIGHT)))
    }

    @Test fun collectionRowsNeedTheirSeries() {
        // "Næste film i dine filmserier" mixes series: no seed, so posters (or its fallback).
        assertEquals(Style.POSTER, RowStyles.resolve(r("series").copy(style = Style.COLLECTION)))
        assertEquals(Style.LANDSCAPE, RowStyles.resolve(r("season").copy(style = Style.COLLECTION, fallbackStyle = Style.LANDSCAPE)))
        val seed = Card("hp", CardKind.MOVIE, "Harry Potter")
        assertEquals(Style.COLLECTION, RowStyles.resolve(r("hp").copy(style = Style.COLLECTION, seed = seed)))
    }

    @Test fun everyRowStyleFitsUnderTheFocusedRowLine() {
        // 540 dp screen, focused row's top at 55 %: the title and the tallest tile must fit below.
        Style.entries.forEach { style ->
            val (_, h) = io.github.steffenbb.lanterntv.tv.rows.tileSize(style)
            assertTrue(h <= io.github.steffenbb.lanterntv.tv.rows.TvTileSize.maxRowTile, "$style is ${h.value} dp tall")
        }
    }

    @Test fun watchlistBadgeMarksMinListe() {
        assertEquals(true, io.github.steffenbb.lanterntv.tv.feedback.watchlistFromBadges(Card("a", CardKind.MOVIE, "A", badges = listOf("watchlist"))))
        assertNull(io.github.steffenbb.lanterntv.tv.feedback.watchlistFromBadges(Card("a", CardKind.MOVIE, "A", badges = listOf("4K"))))
    }

    @Test fun previewsOffBySettingEvenWithFullMotion() {
        val p = LanternMotionPolicy.decide(calmSetting = false, animatorScale = 1f, lowRamDevice = false, previewSetting = false)
        assertFalse(p.previews)
        assertTrue(p.focusScale)
    }

    @Test fun trailerPreviewNeedsALocalTrailerPermissionAndPlayer() {
        val tp = io.github.steffenbb.lanterntv.tv.rows.TrailerPreview
        val local = io.github.steffenbb.lanterntv.api.model.Trailer(site = "silo", contentId = "extra-77", fileId = "9912")
        assertFalse(tp.shouldPlay(true, null, LanternMotionPolicy.Full, hasPlayer = true))
        assertTrue(tp.shouldPlay(true, local, LanternMotionPolicy.Full, hasPlayer = true))
        assertFalse(tp.shouldPlay(true, local, LanternMotionPolicy.Calm, hasPlayer = true))
        assertFalse(tp.shouldPlay(true, local, LanternMotionPolicy.decide(false, 1f, lowRamDevice = true), hasPlayer = true))
        assertFalse(tp.shouldPlay(false, local, LanternMotionPolicy.Full, hasPlayer = true))
        assertFalse(tp.shouldPlay(true, local, LanternMotionPolicy.Full, hasPlayer = false))
        // What plays is the app's player's to say (TrailerPreviewTest); no preview, nothing.
        val any = object : io.github.steffenbb.lanterntv.tv.rows.LanternPreviewPlayer {
            @androidx.compose.runtime.Composable
            override fun Preview(preview: io.github.steffenbb.lanterntv.api.model.Trailer, modifier: androidx.compose.ui.Modifier, scrim: @androidx.compose.runtime.Composable () -> Unit) = Unit
        }
        assertNull(tp.playable(Card("a", CardKind.MOVIE, "A"), any))
        assertNull(tp.playable(Card("a", CardKind.MOVIE, "A", preview = local), null))
        assertEquals("extra-77", tp.playable(Card("a", CardKind.MOVIE, "A", preview = local), any)?.contentId)
    }

    @Test fun tileSizesShowTheSpecsVisibleCounts() {
        val t = io.github.steffenbb.lanterntv.tv.rows.TvTileSize
        assertEquals(7.5f, t.visible(t.posterW), 0.1f)
        assertEquals(4.5f, t.visible(t.continueW), 0.1f)
        assertEquals(5.5f, t.visible(t.landscapeW), 0.1f)
        assertEquals(5f, t.visible(t.top10W + t.top10Numeral, androidx.compose.ui.unit.Dp(8f)), 0.1f)
        assertEquals(7f, t.visible(t.person), 0.15f)
    }

    @Test fun moodChipsFilterByTheirCatalogGenre() {
        assertEquals("Krimi", io.github.steffenbb.lanterntv.tv.rows.moodGenre(Card("m", CardKind.MOOD, "Spændende krimi", action = Action.OpenCatalog("movie", "Krimi"))))
        assertEquals("Hyggeligt", io.github.steffenbb.lanterntv.tv.rows.moodGenre(Card("m", CardKind.MOOD, "Hyggeligt")))
    }
}
