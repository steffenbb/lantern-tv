package io.github.steffenbb.lanterntv.phone

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.Paparazzi
import io.github.steffenbb.lanterntv.api.model.CardKind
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
import io.github.steffenbb.lanterntv.phone.FakeData.card
import io.github.steffenbb.lanterntv.phone.browse.BrowseActions
import io.github.steffenbb.lanterntv.phone.browse.BrowseSheet
import io.github.steffenbb.lanterntv.phone.browse.PhoneBrowseContent
import io.github.steffenbb.lanterntv.phone.home.HomeCallbacks
import io.github.steffenbb.lanterntv.phone.home.HygSnackbar
import io.github.steffenbb.lanterntv.phone.home.PhoneHomeContent
import io.github.steffenbb.lanterntv.phone.logic.FilterGroup
import io.github.steffenbb.lanterntv.phone.logic.GenreRowLogic
import io.github.steffenbb.lanterntv.phone.logic.LanternTab
import io.github.steffenbb.lanterntv.phone.person.PhonePersonContent
import io.github.steffenbb.lanterntv.phone.rows.RowActions
import io.github.steffenbb.lanterntv.phone.tabs.LanternBottomBar
import io.github.steffenbb.lanterntv.phone.tabs.LanternBottomBarHeight
import io.github.steffenbb.lanterntv.phone.tabs.MySideContent
import io.github.steffenbb.lanterntv.phone.tabs.MySideEntries
import io.github.steffenbb.lanterntv.phone.tabs.MySideProfile
import io.github.steffenbb.lanterntv.phone.tabs.NewAndComingContent

/** Fake data for Film, Serier, the catalog, people, Nyt og kommende and Min side. */
internal object FakeData2 {
    val movieGenres = listOf(
        Genre("Drama", 412, "fake://backdrop/jagten", "#3b4a2c"),
        Genre("Komedie", 268, "fake://backdrop/klovn", "#5c4a1e"),
        Genre("Krimi", 231, "fake://backdrop/pusher", "#3a2222"),
        Genre("Thriller", 187, "fake://backdrop/flammen", "#5b2a22"),
        Genre("Familie", 142, "fake://backdrop/babette", "#4a3a2e"),
        Genre("Gyser", 96, "fake://backdrop/nattevagten", "#1f2b3b"),
        Genre("Romantik", 88, "fake://backdrop/smaa", "#3a3349"),
        Genre("Dokumentar", 64, "fake://backdrop/ditte", "#3d3a33"),
        Genre("Science fiction", 51, "fake://backdrop/boelgen", "#22404a"),
        Genre("Animation", 47, "fake://backdrop/hygge", "#5a3a2a"),
    )

    val seriesGenres = listOf(
        Genre("Krimi", 96, "fake://backdrop/forbrydelsen", "#2a2a33"),
        Genre("Drama", 88, "fake://backdrop/borgen", "#2c3e57"),
        Genre("Komedie", 41, "fake://backdrop/laerkevej", "#3e4a2e"),
        Genre("Historisk", 33, "fake://backdrop/matador", "#4a3826"),
        Genre("Thriller", 29, "fake://backdrop/broen", "#283848"),
        Genre("Dokumentar", 22, "fake://backdrop/oernen", "#2f3448"),
        Genre("Gyser", 12, "fake://backdrop/riget", "#2a3a2a"),
    )

    /** As the server sends it on /v1/pages/movie (count of "Alle film" in its meta). */
    val movieGenresRow: Row = GenreRowLogic.fromGenres("movie", movieGenres, "Genrer", "Alle film", 1204)
        .copy(id = "movie.genres", subtitle = null)

    val seriesGenresRow: Row = GenreRowLogic.fromGenres("tv", seriesGenres, "Genrer", "Alle serier", 318)
        .copy(id = "tv.genres")

    val movieTop10 = Row(
        id = "movie.top10", kind = "top10", style = Style.TOP10, title = "Top 10 film i Danmark",
        items = FakeData.all.filter { it.kind == CardKind.MOVIE }.take(10),
    )

    val moviePage = PageUiState(
        pageId = "movie",
        hero = listOf(FakeData.druk, FakeData.jagten, FakeData.ryttere),
        rows = listOf(
            movieTop10,
            movieGenresRow,
            FakeData.becauseRow,
            FakeData.posterRow.copy(id = "movie.theme:2", kind = "theme", title = "Nordisk noir"),
        ),
        loading = false,
    )

    val seriesPage = PageUiState(
        pageId = "tv",
        hero = listOf(FakeData.borgen, FakeData.broen),
        rows = listOf(
            FakeData.continueRow.copy(id = "tv.continue", items = FakeData.continueRow.items),
            seriesGenresRow,
            Row(
                id = "tv.theme:1", kind = "theme", style = Style.POSTER, title = "Danske klassikere",
                items = listOf(FakeData.matador, FakeData.riget, FakeData.laerkevej, FakeData.oernen, FakeData.broen, FakeData.stoevet),
            ),
        ),
        loading = false,
    )

    val catalogItems = listOf(
        FakeData.pusher, FakeData.flammen, FakeData.jagten, FakeData.nattevagten, FakeData.ryttere, FakeData.boelgen,
        FakeData.druk, FakeData.dronningen, FakeData.frisoer, FakeData.smaa, FakeData.skammer, FakeData.noArt,
        FakeData.babette, FakeData.klovn, FakeData.ditte,
    )

    val catalogFacets = Facets(
        genres = movieGenres.associate { it.name to it.count },
        decades = mapOf(2020 to 88, 2010 to 61, 2000 to 42, 1990 to 25, 1980 to 9),
        languages = mapOf("da" to 140, "sv" to 31, "no" to 22, "en" to 18, "is" to 4),
        countries = mapOf("DK" to 152, "SE" to 33, "NO" to 24, "GB" to 12, "IS" to 5, "FI" to 3),
        ageRatings = mapOf("A" to 21, "7" to 48, "11" to 77, "15" to 85),
    )

    val catalogState = BrowseUiState(
        rowId = "catalog:movie",
        title = "Alle film",
        items = catalogItems,
        total = 231,
        sort = Sort.POPULAR,
        sorts = listOf(Sort.POPULAR, Sort.RECOMMENDED, Sort.ADDED, Sort.RELEASED, Sort.RATING, Sort.TITLE, Sort.SHORTEST, Sort.LONGEST),
        filter = Filter(genres = setOf("Krimi"), countries = setOf("DK"), maxAgeRating = "15"),
        draft = Filter(genres = setOf("Krimi"), countries = setOf("DK", "SE"), maxAgeRating = "11"),
        facets = catalogFacets,
        loading = false,
        defaultSort = Sort.POPULAR,
    )

    val person = PersonPage(
        id = "1019",
        name = "Mads Mikkelsen",
        photo = "fake://person/mads",
        birthYear = 1965,
        knownFor = "Skuespil",
        following = true,
        biography = "Mads Dittmann Mikkelsen er en dansk skuespiller, uddannet fra Skuespillerskolen ved Aarhus Teater i 1996. " +
            "Han slog igennem i Nicolas Winding Refns Pusher og blev kendt i hele landet som Allan i Rejseholdet. " +
            "Siden har han spillet skurk over for James Bond, Hannibal Lecter i tre sæsoner og vundet prisen for bedste " +
            "mandlige skuespiller i Cannes for Jagten.",
        rows = listOf(
            Row(
                id = "person:1019:actor", kind = "person_actor", style = Style.POSTER, title = "Som skuespiller",
                items = listOf(FakeData.druk, FakeData.jagten, FakeData.ryttere, FakeData.flammen, FakeData.pusher, FakeData.babette),
            ),
            Row(
                id = "person:1019:popular", kind = "person_popular", style = Style.LANDSCAPE, title = "Mest sete med Mads Mikkelsen",
                items = listOf(FakeData.ryttere, FakeData.druk, FakeData.flammen),
            ),
        ),
    )

    private fun dated(slug: String, title: String, date: String, kind: CardKind = CardKind.MOVIE, color: String = "#3a2a2a", extra: List<String> = emptyList(), callout: String? = null) =
        card(slug, title, kind, 2026, color, meta = listOf(date) + extra, callout = callout)

    val newRow = Row(
        id = "home.new", kind = "new", style = Style.LANDSCAPE, title = "Nyt på din server",
        items = listOf(
            dated("dronningen", "Dronningen", "2026-12-22", color = "#3c2a33", extra = listOf("Drama"), callout = "Tilføjet i går"),
            dated("skammer", "Skammerens datter", "2026-12-20", color = "#4a2a4a", extra = listOf("Eventyr")),
            dated("frisoer", "Den skaldede frisør", "2026-12-18", color = "#5a4a32"),
        ),
    )

    val seasonsRow = Row(
        id = "home.new_seasons", kind = "new_seasons", style = Style.LANDSCAPE, title = "Nye sæsoner",
        items = listOf(
            card("borgen", "Borgen – Magt & Ære", CardKind.SERIES, 2022, "#2c3e57", meta = listOf("Sæson 5"), badges = listOf("Ny sæson"), callout = "Alle 8 afsnit"),
            card("laerkevej", "Lærkevej", CardKind.SERIES, 2009, "#3e4a2e", meta = listOf("Sæson 4"), badges = listOf("Ny sæson")),
        ),
    )

    val nowAndComingPage = PageUiState(
        pageId = "home",
        rows = listOf(FakeData.continueRow, FakeData.comingRow, newRow, FakeData.posterRow, seasonsRow),
        loading = false,
    )

    val myList = FakeData.gridRow.copy(style = Style.POSTER)

    val allEntries = MySideEntries(
        myList = {}, downloads = {}, calendar = {}, history = {}, libraries = {}, forYou = {},
        requests = {}, settings = {}, switchProfile = {}, signOut = {},
    )
}

/** A tab screen as the app shows it: content to the bottom, Lantern's bar over it. */
@Composable
private fun WithBar(tab: LanternTab, content: @Composable (bottomInset: Dp) -> Unit) {
    Box(Modifier.fillMaxSize()) {
        content(LanternBottomBarHeight + 1.dp)
        LanternBottomBar(tab, onSelect = {}, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

private class StaticSnackbar(message: String, action: String) : SnackbarData {
    override val visuals = object : SnackbarVisuals {
        override val message = message
        override val actionLabel = action
        override val withDismissAction = false
        override val duration = SnackbarDuration.Indefinite
    }
    override fun performAction() = Unit
    override fun dismiss() = Unit
}

class PhoneRound2Test {
    @get:org.junit.Rule
    val paparazzi = Paparazzi(deviceConfig = Phone, maxPercentDifference = 0.1)

    @org.junit.Test
    fun tabs_home_with_bar() = paparazzi.snapshot {
        Frame { WithBar(LanternTab.HOME) { inset -> PhoneHomeContent(homeState, RowActions.None, HomeCallbacks.None, header = header, bottomInset = inset) } }
    }

    @org.junit.Test
    fun film_page_genres() = paparazzi.snapshot {
        Frame {
            WithBar(LanternTab.MOVIES) { inset ->
                PhoneHomeContent(
                    FakeData2.moviePage, RowActions.None, HomeCallbacks.None, header = header, bottomInset = inset,
                    pageTitle = "Film", listState = rememberLazyListState(1, 420),
                )
            }
        }
    }

    @org.junit.Test
    fun film_page_top() = paparazzi.snapshot {
        Frame {
            WithBar(LanternTab.MOVIES) { inset ->
                PhoneHomeContent(FakeData2.moviePage, RowActions.None, HomeCallbacks.None, header = header, bottomInset = inset, pageTitle = "Film")
            }
        }
    }

    @org.junit.Test
    fun series_page() = paparazzi.snapshot {
        Frame {
            WithBar(LanternTab.SERIES) { inset ->
                // The page without a genres row: the phone builds it from /v1/catalog/tv/genres.
                val local = GenreRowLogic.fromGenres("tv", FakeData2.seriesGenres, "Genrer", "Alle serier", 318)
                val page = FakeData2.seriesPage.copy(rows = FakeData2.seriesPage.rows.filterNot(GenreRowLogic::isGenreRow))
                PhoneHomeContent(
                    page, RowActions.None, HomeCallbacks.None, header = header, bottomInset = inset,
                    pageTitle = "Serier", listState = rememberLazyListState(1, 300),
                    rowsTransform = { GenreRowLogic.withGenres(it, local) },
                )
            }
        }
    }

    @org.junit.Test
    fun catalog_grid() = paparazzi.snapshot {
        Frame {
            PhoneBrowseContent(
                FakeData2.catalogState.copy(draft = FakeData2.catalogState.filter), BrowseActions.None, RowActions.None, sheet = null, onSheet = {},
                genres = FakeData2.movieGenres, selectedGenre = "Krimi", titleOverride = "Krimi", showTypeFilter = false,
            )
        }
    }

    @org.junit.Test
    fun catalog_refreshing() = paparazzi.snapshot {
        Frame {
            PhoneBrowseContent(
                FakeData2.catalogState.copy(loading = true, loadingMore = false), BrowseActions.None, RowActions.None, sheet = null, onSheet = {},
                genres = FakeData2.movieGenres, selectedGenre = "Krimi", titleOverride = "Krimi", showTypeFilter = false,
            )
        }
    }

    @org.junit.Test
    fun catalog_sort_sheet() = paparazzi.snapshot {
        Frame {
            PhoneBrowseContent(
                FakeData2.catalogState, BrowseActions.None, RowActions.None, sheet = BrowseSheet.SortSheet, onSheet = {},
                genres = FakeData2.movieGenres, selectedGenre = "Krimi", titleOverride = "Krimi", showTypeFilter = false,
            )
        }
    }

    @org.junit.Test
    fun catalog_country_sheet() = paparazzi.snapshot {
        Frame {
            PhoneBrowseContent(
                FakeData2.catalogState, BrowseActions.None, RowActions.None, sheet = BrowseSheet.Group(FilterGroup.COUNTRY), onSheet = {},
                genres = FakeData2.movieGenres, selectedGenre = "Krimi", titleOverride = "Krimi", showTypeFilter = false,
            )
        }
    }

    @org.junit.Test
    fun catalog_age_sheet() = paparazzi.snapshot {
        Frame {
            PhoneBrowseContent(
                FakeData2.catalogState, BrowseActions.None, RowActions.None, sheet = BrowseSheet.Group(FilterGroup.AGE), onSheet = {},
                genres = FakeData2.movieGenres, selectedGenre = "Krimi", titleOverride = "Krimi", showTypeFilter = false,
            )
        }
    }

    @org.junit.Test
    fun new_and_coming() = paparazzi.snapshot {
        Frame { WithBar(LanternTab.NEW) { inset -> NewAndComingContent(FakeData2.nowAndComingPage, RowActions.None, bottomInset = inset) } }
    }

    @org.junit.Test
    fun new_and_coming_empty() = paparazzi.snapshot {
        Frame { WithBar(LanternTab.NEW) { inset -> NewAndComingContent(PageUiState("home", rows = listOf(FakeData.posterRow), loading = false), RowActions.None, bottomInset = inset) } }
    }

    @org.junit.Test
    fun my_side() = paparazzi.snapshot {
        Frame {
            WithBar(LanternTab.MINE) { inset ->
                MySideContent(
                    MySideProfile("Mette", null), FakeData.continueRow, FakeData2.myList, FakeData2.allEntries, RowActions.None,
                    calm = false, onCalm = {}, bottomInset = inset,
                )
            }
        }
    }

    @org.junit.Test
    fun my_side_scrolled() = paparazzi.snapshot {
        Frame {
            WithBar(LanternTab.MINE) { inset ->
                MySideContent(
                    MySideProfile("Mette", null), null, null, FakeData2.allEntries, RowActions.None,
                    calm = true, onCalm = {}, bottomInset = inset,
                )
            }
        }
    }

    @org.junit.Test
    fun person_page() = paparazzi.snapshot {
        Frame { PhonePersonContent(PersonUiState("1019", FakeData2.person, loading = false), RowActions.None, onBack = {}, onRetry = {}) }
    }

    @org.junit.Test
    fun person_loading() = paparazzi.snapshot {
        Frame { PhonePersonContent(PersonUiState("1019"), RowActions.None, onBack = {}, onRetry = {}) }
    }

    @org.junit.Test
    fun fewer_row_undo() = paparazzi.snapshot {
        Frame {
            WithBar(LanternTab.HOME) { inset ->
                Box(Modifier.fillMaxSize()) {
                    PhoneHomeContent(
                        homeState, RowActions.None, HomeCallbacks.None, header = header, bottomInset = inset,
                        hiddenRows = listOf(FakeData.becauseRow.id), listState = rememberLazyListState(2, 0),
                    )
                    Box(Modifier.align(Alignment.BottomCenter).padding(bottom = inset + 12.dp, start = 16.dp, end = 16.dp)) {
                        HygSnackbar(StaticSnackbar("Du vil se færre rækker som “${FakeData.becauseRow.title}”", "Fortryd"))
                    }
                }
            }
        }
    }
}
