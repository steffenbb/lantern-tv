package io.github.steffenbb.lanterntv.tv.snap

import androidx.compose.foundation.layout.Box
import io.github.steffenbb.lanterntv.api.model.Facets
import io.github.steffenbb.lanterntv.api.model.Filter
import io.github.steffenbb.lanterntv.api.model.Genre
import io.github.steffenbb.lanterntv.api.model.PersonPage
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Sort
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.core.ui.BrowseUiState
import io.github.steffenbb.lanterntv.core.ui.PageUiState
import io.github.steffenbb.lanterntv.core.ui.PersonUiState
import io.github.steffenbb.lanterntv.core.ui.SearchUiState
import io.github.steffenbb.lanterntv.tv.browse.BrowseCallbacks
import io.github.steffenbb.lanterntv.tv.browse.BrowsePreview
import io.github.steffenbb.lanterntv.tv.browse.BrowseSheet
import io.github.steffenbb.lanterntv.tv.browse.CatalogHeader
import io.github.steffenbb.lanterntv.tv.browse.LanternTvBrowseContent
import io.github.steffenbb.lanterntv.tv.common.HygExitDialog
import io.github.steffenbb.lanterntv.tv.common.LanternTvProfileMenu
import io.github.steffenbb.lanterntv.tv.common.LanternTvShell
import io.github.steffenbb.lanterntv.tv.common.RailDestination
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackHandler
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackPanel
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackTarget
import io.github.steffenbb.lanterntv.tv.page.FocusedCard
import io.github.steffenbb.lanterntv.tv.page.HeroRow
import io.github.steffenbb.lanterntv.tv.page.LanternTvPageContent
import io.github.steffenbb.lanterntv.tv.page.PageCallbacks
import io.github.steffenbb.lanterntv.tv.page.PagePreview
import io.github.steffenbb.lanterntv.tv.person.LanternTvPersonContent
import io.github.steffenbb.lanterntv.tv.rows.TileActions
import io.github.steffenbb.lanterntv.tv.search.LanternTvSearchContent
import io.github.steffenbb.lanterntv.tv.search.RequestsRowId
import io.github.steffenbb.lanterntv.tv.search.SearchCallbacks
import org.junit.Rule
import org.junit.Test

/** Round 2: Film page with genres, catalog grid, Min liste, person page, rail, exit, profile menu, requests in search. */
class Round2SnapshotTest {
    @get:Rule
    val paparazzi = tvPaparazzi()

    private val moviePage = PageUiState(
        pageId = "movie",
        hero = listOf(FakeData.druk),
        rows = listOf(FakeData.genresRow, FakeData.posterRow, FakeData.moodRow, FakeData.landscapeRow, FakeData.deferredRow),
        loading = false,
    )

    private fun page(state: PageUiState, preview: PagePreview, focus: String?, rail: Boolean = false) = paparazzi.snapshot {
        TvSnapshot(focusKey = focus) {
            val content = @androidx.compose.runtime.Composable {
                LanternTvPageContent(state, TileActions.None, FeedbackHandler.None, PageCallbacks(), preview = preview)
            }
            if (rail) {
                LanternTvShell(RailDestination.Movies, {}, "Mette", {}, {}, {}) { content() }
            } else {
                content()
            }
        }
    }

    @Test fun moviesGenreTiles() = page(moviePage, PagePreview(focused = FocusedCard(FakeData.genresRow.items[2], "movie.genres")), "genre-Krimi", rail = true)

    @Test fun moviesAllMoviesTileFocused() = page(moviePage, PagePreview(focused = FocusedCard(FakeData.genresRow.items[0], "movie.genres")), "genre-all", rail = true)

    @Test fun homeWithRail() = page(
        PageUiState("home", hero = listOf(FakeData.borgen), rows = FakeData.allRows.take(4), loading = false),
        PagePreview(focused = FocusedCard(FakeData.borgen, HeroRow)),
        "hero:play",
        rail = true,
    )

    @Test fun railFocused() = page(
        PageUiState("home", hero = listOf(FakeData.borgen), rows = FakeData.allRows.take(4), loading = false),
        PagePreview(focused = FocusedCard(FakeData.borgen, HeroRow)),
        "rail:Hjem",
        rail = true,
    )

    @Test fun moodChipFiltersRowBelow() = page(
        moviePage.copy(rows = listOf(FakeData.moodRow, FakeData.posterRow, FakeData.landscapeRow)),
        PagePreview(focused = FocusedCard(FakeData.moods[1], "mood"), moods = mapOf("mood" to FakeData.moods[1].id)),
        FakeData.moods[1].id,
        rail = true,
    )

    @Test fun deferredRowLoading() = page(
        moviePage.copy(hero = emptyList(), rows = listOf(FakeData.posterRow, FakeData.deferredRow, FakeData.landscapeRow)),
        PagePreview(focused = FocusedCard(FakeData.druk, "foryou")),
        FakeData.druk.id,
        rail = true,
    )

    @Test fun fewerRowUndo() = page(
        PageUiState("home", hero = listOf(FakeData.borgen), rows = FakeData.allRows.take(3), loading = false),
        PagePreview(focused = FocusedCard(FakeData.continueCards[0], "continue"), undoRow = FakeData.becauseRow),
        "undo",
        rail = true,
    )

    @Test
    fun exitDialog() = paparazzi.snapshot {
        TvSnapshot(focusKey = "exit:stay") {
            Box {
                LanternTvShell(RailDestination.Home, {}, "Mette", {}, {}, {}) {
                    LanternTvPageContent(
                        PageUiState("home", hero = listOf(FakeData.borgen), rows = FakeData.allRows.take(3), loading = false),
                        TileActions.None, FeedbackHandler.None, PageCallbacks(),
                        preview = PagePreview(focused = FocusedCard(FakeData.borgen, HeroRow)),
                    )
                }
                HygExitDialog(onExit = {}, onStay = {}, inline = true)
            }
        }
    }

    @Test
    fun profileMenu() = paparazzi.snapshot {
        TvSnapshot(focusKey = "menu:calm") {
            Box {
                LanternTvShell(RailDestination.Home, {}, "Mette", {}, {}, {}) {
                    LanternTvPageContent(
                        PageUiState("home", hero = listOf(FakeData.borgen), rows = FakeData.allRows.take(3), loading = false),
                        TileActions.None, FeedbackHandler.None, PageCallbacks(),
                        preview = PagePreview(focused = FocusedCard(FakeData.borgen, HeroRow)),
                    )
                }
                LanternTvProfileMenu("Mette", onDismiss = {}, onSettings = {}, onSwitchProfile = {}, calmMode = true, autoPreviews = false, spoilers = true, previewsAvailable = true)
            }
        }
    }

    private val gridItems = FakeData.posters + FakeData.posters.map { it.copy(id = it.id + "-b") } + FakeData.posters.map { it.copy(id = it.id + "-c") }

    private val catalog = BrowseUiState(
        rowId = "catalog:movie",
        title = "Alle film",
        items = gridItems,
        total = 412,
        sort = Sort.POPULAR,
        defaultSort = Sort.POPULAR,
        sorts = listOf(Sort.POPULAR, Sort.ADDED, Sort.RELEASED, Sort.RATING, Sort.MATCH, Sort.SHORTEST, Sort.TITLE),
        filter = Filter(genres = setOf("Krimi"), maxAgeRating = "11"),
        facets = Facets(
            genres = FakeData.genreNames.toMap(),
            decades = mapOf(2020 to 80, 2010 to 160, 2000 to 90, 1990 to 50),
            languages = mapOf("da" to 120, "sv" to 40, "no" to 25, "en" to 200),
            countries = mapOf("DK" to 130, "SE" to 41, "NO" to 26, "US" to 160, "GB" to 30),
            ageRatings = mapOf("A" to 60, "7" to 90, "11" to 150, "15" to 112),
        ),
        loading = false,
    )
    private val genres = FakeData.genreNames.map { (g, n) -> Genre(g, n) }

    private fun catalogShot(state: BrowseUiState, header: CatalogHeader, sheet: BrowseSheet? = null, focus: String?) = paparazzi.snapshot {
        TvSnapshot(focusKey = focus) {
            LanternTvBrowseContent(state, TileActions.None, FeedbackHandler.None, BrowseCallbacks(), BrowsePreview(sheet), header = header)
        }
    }

    @Test fun catalogGrid() = catalogShot(catalog, CatalogHeader.Genres(genres, "Krimi") {}, focus = "genre:Krimi")
    @Test fun catalogRefreshing() = catalogShot(catalog.copy(loading = true), CatalogHeader.Genres(genres, "Krimi") {}, focus = gridItems[0].id)
    @Test fun catalogFilterSheetCountryAge() = catalogShot(catalog, CatalogHeader.Genres(genres, "Krimi") {}, BrowseSheet.Filter, focus = "f:c:DK")
    @Test fun catalogSortPopular() = catalogShot(catalog, CatalogHeader.Genres(genres, "Krimi") {}, BrowseSheet.Sort, focus = "sort:POPULAR")
    @Test fun catalogLoadingMore() = catalogShot(catalog.copy(items = gridItems.take(6), loadingMore = true), CatalogHeader.Genres(genres, null) {}, focus = "genre:all")
    @Test fun myList() = catalogShot(
        catalog.copy(title = "Min liste", total = 23, filter = Filter(onMyList = true), sort = Sort.POPULAR, items = gridItems.take(23)),
        CatalogHeader.MyList("movie") {},
        focus = "type:movie",
    )

    @Test
    fun personPage() = paparazzi.snapshot {
        TvSnapshot(focusKey = FakeData.jagten.id) {
            LanternTvPersonContent(
                PersonUiState(
                    "71580",
                    person = PersonPage(
                        id = "71580",
                        name = "Mads Mikkelsen",
                        photo = "fake://person/mads",
                        biography = "Dansk skuespiller, kendt fra Jagten, Druk og Pusher. Uddannet danser, før han kom på Skuespillerskolen ved Aarhus Teater i 1996. Han har siden spillet i både danske og internationale film.",
                        knownFor = "skuespil",
                        birthYear = 1965,
                        following = true,
                        rows = listOf(
                            Row("person:71580:actor", "person_actor", Style.POSTER, title = "Som skuespiller", items = FakeData.posters.take(9)),
                            Row("person:71580:director", "person_director", Style.LANDSCAPE, title = "Mere med Mads", items = FakeData.posters.drop(3)),
                        ),
                    ),
                    loading = false,
                ),
                TileActions.None, FeedbackHandler.None, onRetry = {}, claimFocus = false,
            )
        }
    }

    @Test
    fun searchWithRequests() = paparazzi.snapshot {
        TvSnapshot(focusKey = "key:k") {
            LanternTvSearchContent(
                SearchUiState(text = "kastanje", resultsFor = "kastanje"),
                TileActions.None, FeedbackHandler.None, SearchCallbacks(), claimFocus = false,
                requestRow = Row(
                    RequestsRowId, "requests", Style.POSTER, title = "Kan ønskes", browsable = false,
                    items = FakeData.comingCards.map { it.copy(badges = if (it.id == "coming-2") listOf("Ønsket") else emptyList(), artwork = FakeData.art(it.id, it.title)) },
                ),
            )
        }
    }

    @Test
    fun feedbackOnMyListFromBadge() = paparazzi.snapshot {
        TvSnapshot(focusKey = "fb:list") {
            FeedbackPanel(FeedbackTarget(FakeData.jagten.copy(badges = listOf("watchlist")), "foryou"), FeedbackHandler.None, {}, {}, { }, inline = true)
        }
    }
}
