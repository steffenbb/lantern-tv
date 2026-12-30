package io.github.steffenbb.lanterntv.tv.snap

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Episode
import io.github.steffenbb.lanterntv.api.model.Facets
import io.github.steffenbb.lanterntv.api.model.Filter
import io.github.steffenbb.lanterntv.api.model.FriendActivity
import io.github.steffenbb.lanterntv.api.model.MyState
import io.github.steffenbb.lanterntv.api.model.Person
import io.github.steffenbb.lanterntv.api.model.SeasonEpisodes
import io.github.steffenbb.lanterntv.api.model.SeasonSummary
import io.github.steffenbb.lanterntv.api.model.Sort
import io.github.steffenbb.lanterntv.api.model.TitleDetail
import io.github.steffenbb.lanterntv.api.model.Trailer
import io.github.steffenbb.lanterntv.api.model.Why
import io.github.steffenbb.lanterntv.api.model.WhyFriends
import io.github.steffenbb.lanterntv.api.model.WhyTitle
import io.github.steffenbb.lanterntv.core.data.SearchMode
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import io.github.steffenbb.lanterntv.core.nav.PlayKind
import io.github.steffenbb.lanterntv.core.ui.BrowseUiState
import io.github.steffenbb.lanterntv.core.ui.SearchUiState
import io.github.steffenbb.lanterntv.core.ui.TitleUiState
import io.github.steffenbb.lanterntv.core.ui.WhyUiState
import io.github.steffenbb.lanterntv.tv.browse.BrowseCallbacks
import io.github.steffenbb.lanterntv.tv.browse.BrowsePreview
import io.github.steffenbb.lanterntv.tv.browse.BrowseSheet
import io.github.steffenbb.lanterntv.tv.browse.LanternTvBrowseContent
import io.github.steffenbb.lanterntv.tv.common.LanternTvRail
import io.github.steffenbb.lanterntv.tv.common.RailDestination
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackHandler
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackMode
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackPanel
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackTarget
import io.github.steffenbb.lanterntv.tv.feedback.WhyPanelContent
import io.github.steffenbb.lanterntv.tv.page.FocusedCard
import io.github.steffenbb.lanterntv.tv.page.HeroRow
import io.github.steffenbb.lanterntv.tv.page.LanternTvPageContent
import io.github.steffenbb.lanterntv.tv.page.PageCallbacks
import io.github.steffenbb.lanterntv.tv.page.PagePreview
import io.github.steffenbb.lanterntv.tv.rows.TileActions
import io.github.steffenbb.lanterntv.tv.search.LanternTvSearchContent
import io.github.steffenbb.lanterntv.tv.search.SearchCallbacks
import io.github.steffenbb.lanterntv.tv.title.LanternTvTitleContent
import io.github.steffenbb.lanterntv.tv.title.TitleCallbacks
import io.github.steffenbb.lanterntv.tv.title.TitlePreview
import io.github.steffenbb.lanterntv.tv.title.TitleSheet
import io.github.steffenbb.lanterntv.core.ui.PageUiState
import org.junit.Rule
import org.junit.Test

/** "Se alle", the title page (film and series), search, feedback, Why and the rail. */
class ScreensSnapshotTest {
    @get:Rule
    val paparazzi = tvPaparazzi()

    private val gridItems = (FakeData.posters + FakeData.posters.map { it.copy(id = it.id + "-b") } + FakeData.posters.map { it.copy(id = it.id + "-c") })

    private val browse = BrowseUiState(
        rowId = "foryou",
        title = "Udvalgt til dig",
        items = gridItems,
        total = 48,
        sort = Sort.RECOMMENDED,
        sorts = listOf(Sort.RECOMMENDED, Sort.MATCH, Sort.ADDED, Sort.RELEASED, Sort.RATING, Sort.FRIENDS, Sort.SHORTEST, Sort.TITLE),
        filter = Filter(genres = setOf("Krimi"), yearFrom = 2010, yearTo = 2019, kinds = setOf(CardKind.MOVIE)),
        facets = Facets(
            genres = mapOf("Drama" to 31, "Krimi" to 18, "Komedie" to 12, "Thriller" to 9, "Familie" to 4, "Dokumentar" to 0),
            decades = mapOf(2020 to 12, 2010 to 20, 2000 to 9, 1990 to 5, 1970 to 2),
            languages = mapOf("da" to 30, "sv" to 8, "no" to 5, "en" to 4),
            quality = mapOf("4k" to 14, "hdr" to 9, "dolby_vision" to 3),
        ),
        loading = false,
    )

    private fun browseShot(state: BrowseUiState, sheet: BrowseSheet? = null, focus: String? = null) = paparazzi.snapshot {
        TvSnapshot(focusKey = focus) {
            LanternTvBrowseContent(state, TileActions.None, FeedbackHandler.None, BrowseCallbacks(), BrowsePreview(sheet))
        }
    }

    @Test fun seeAllGrid() = browseShot(browse, focus = gridItems[2].id)
    @Test fun seeAllBarFocused() = browseShot(browse, focus = "sort")
    @Test fun seeAllFilterSheet() = browseShot(browse, BrowseSheet.Filter, focus = "f:g:Drama")
    @Test fun seeAllSortSheet() = browseShot(browse, BrowseSheet.Sort, focus = "sort:RECOMMENDED")
    @Test fun seeAllLoading() = browseShot(BrowseUiState("foryou", title = "Udvalgt til dig"))
    @Test fun seeAllEmptyFiltered() = browseShot(browse.copy(items = emptyList(), total = 0), focus = null)

    private val borgenPlay = FakeData.borgen.copy(action = Action.Play("ep-borgen-2-5", 2400), rating = io.github.steffenbb.lanterntv.api.model.Ratings(imdb = 8.4f))

    private val series = TitleDetail(
        card = borgenPlay,
        overview = "Birgitte Nyborg bliver Danmarks første kvindelige statsminister og må vælge mellem idealer, familie og magtens hårde spil på Christiansborg, mens tv-journalisten Katrine Fønsmark graver i det, ingen vil tale om.",
        genres = listOf("Drama", "Politik", "Dansk"),
        ageRating = "11",
        cast = FakeData.people.take(7).map { Person(it.id, it.title, it.meta.firstOrNull(), it.artwork.poster) },
        friendsActivity = listOf(FriendActivity("Mette Hansen", 9f, "Completed"), FriendActivity("Jonas Ø.", 8f, "In progress"), FriendActivity("Åse Lund", null, "Planning")),
        moreLikeThis = FakeData.posters.take(8),
        trailer = Trailer(key = "abc123"),
        playContentId = "ep-borgen-2-5",
        resumeSeconds = 2400,
        seasons = (1..4).map { SeasonSummary(it, episodeCount = 10) },
    )

    private val episodes = SeasonEpisodes(
        seriesId = "series-borgen",
        number = 2,
        episodes = (1..8).map { n ->
            Episode(
                id = "ep-borgen-2-$n",
                number = n,
                title = listOf("Den sidste sang", "Ærlighed varer længst", "Væltet", "Plads til alle", "Over stregen", "I nattens mørke", "Østen for solen", "Åbent hav")[n - 1],
                overview = "Birgitte må træffe et svært valg, da en gammel allieret truer med at vælte regeringen.",
                still = if (n == 6) null else "fake://still/ep$n",
                runtimeMinutes = 58,
                progress = when { n < 5 -> 1f; n == 5 -> 0.4f; else -> null },
                watched = n < 5,
                resumeSeconds = if (n == 5) 1400 else null,
            )
        },
    )

    private val seriesState = TitleUiState(
        contentId = "series-borgen",
        detail = series,
        loading = false,
        selectedSeason = 2,
        episodes = episodes.copy(episodes = episodes.episodes.map { if (it.id == "ep-borgen-2-5") it else it }),
        inWatchlist = true,
        myRating = 9f,
        play = NavIntent.Play("ep-borgen-2-5", PlayKind.EPISODE, 2400),
    )

    private val movieState = TitleUiState(
        contentId = "movie-druk",
        detail = TitleDetail(
            card = FakeData.druk,
            overview = FakeData.druk.overview,
            genres = listOf("Drama", "Komedie"),
            runtimeMinutes = 117,
            ageRating = "15",
            cast = FakeData.people.take(6).map { Person(it.id, it.title, it.meta.firstOrNull(), it.artwork.poster) },
            moreLikeThis = FakeData.posters.drop(2),
            trailer = Trailer(key = "xyz"),
            playContentId = "movie-druk",
            mine = MyState(score = null),
        ),
        loading = false,
        play = NavIntent.Play("movie-druk", PlayKind.MOVIE, null),
    )

    private fun titleShot(state: TitleUiState, focus: String?, sheet: TitleSheet? = null) = paparazzi.snapshot {
        TvSnapshot(focusKey = focus) {
            LanternTvTitleContent(state, FeedbackHandler.None, TitleCallbacks(), TitlePreview(sheet))
        }
    }

    @Test fun titleSeries() = titleShot(seriesState, "title:play")
    @Test fun titleMovie() = titleShot(movieState, "title:trailer")
    @Test fun titleSeriesRateSheet() = titleShot(seriesState, "rate:9", TitleSheet.Rate)
    @Test fun titleLoading() = titleShot(TitleUiState("x"), null)

    @Test
    fun whyPanel() = paparazzi.snapshot {
        TvSnapshot {
            Box {
                LanternTvPageContent(
                    PageUiState("home", hero = listOf(FakeData.borgen), rows = FakeData.allRows.take(3), loading = false),
                    TileActions.None, FeedbackHandler.None, PageCallbacks(),
                    preview = PagePreview(focused = FocusedCard(FakeData.borgen, HeroRow)),
                )
                FeedbackPanel(
                    FeedbackTarget(FakeData.jagten, "foryou"), FeedbackHandler.None, {}, {}, null,
                    inline = true,
                    initialMode = FeedbackMode.Why,
                    whyContent = {
                        WhyPanelContent(
                            WhyUiState(
                                "movie-jagten",
                                why = Why(
                                    id = "movie-jagten",
                                    match = 92,
                                    points = listOf("Nordisk drama", "Mads Mikkelsen", "Mørk stemning", "Stærke præstationer", "Lille by"),
                                    like = WhyTitle("movie-druk", "Druk", 2020, "fake://poster/movie-druk/Druk"),
                                    friends = WhyFriends(8.4f, listOf("Mette", "Jonas", "Åse")),
                                    sentence = "Du kan lide stille, intense danske dramaer med Mads Mikkelsen – og Jagten er måske hans stærkeste.",
                                ),
                                loading = false,
                            ),
                        )
                    },
                )
            }
        }
    }

    @Test
    fun ratePanel() = paparazzi.snapshot {
        TvSnapshot(focusKey = "rate:up") {
            FeedbackPanel(FeedbackTarget(FakeData.oen, null), FeedbackHandler.None, {}, {}, null, inline = true, initialMode = FeedbackMode.Rate)
        }
    }

    private fun searchShot(state: SearchUiState, focus: String?, recent: List<String> = emptyList()) = paparazzi.snapshot {
        TvSnapshot(focusKey = focus) {
            LanternTvSearchContent(
                state, TileActions.None, FeedbackHandler.None, SearchCallbacks(onVoice = {}), recent = recent, claimFocus = false,
            )
        }
    }

    @Test fun searchResults() = searchShot(
        SearchUiState(text = "bor", items = FakeData.posters.take(9), resultsFor = "bor", suggestion = "Borgen"),
        "key:r",
    )
    @Test fun searchSuggestions() = searchShot(
        SearchUiState(
            text = "borg", items = FakeData.posters.take(9), resultsFor = "borg",
            suggestions = listOf(
            io.github.steffenbb.lanterntv.api.model.SearchSuggestion("title", "series-borgen", "Borgen", 2010, "tv"),
            io.github.steffenbb.lanterntv.api.model.SearchSuggestion("title", "series-borgen-magt", "Borgen – Riget, magten og æren", 2022, "tv"),
            io.github.steffenbb.lanterntv.api.model.SearchSuggestion("person", "1234", "Birgitte Hjort Sørensen"),
            io.github.steffenbb.lanterntv.api.model.SearchSuggestion("title", "movie-borg", "Borg vs McEnroe", 2017, "movie"),
        ),
        ),
        "suggest:title:series-borgen",
    )
    @Test fun searchEmpty() = searchShot(SearchUiState(), "key:a", recent = listOf("Borgen", "Mads Mikkelsen", "Æblemand"))
    @Test fun searchMood() = searchShot(SearchUiState(text = "noget varmt og sjovt", mode = SearchMode.MOOD), "mood:submit")

    @Test
    fun railExpanded() = paparazzi.snapshot {
        TvSnapshot(focusKey = "rail:Film") {
            Box {
                LanternTvPageContent(
                    PageUiState("home", hero = listOf(FakeData.borgen), rows = FakeData.allRows.take(3), loading = false),
                    TileActions.None, FeedbackHandler.None, PageCallbacks(),
                    modifier = Modifier,
                    preview = PagePreview(focused = FocusedCard(FakeData.borgen, HeroRow)),
                )
                LanternTvRail(RailDestination.Home, {}, "Mette", {}, forceExpanded = true)
            }
        }
    }

    @Suppress("unused")
    private val unused = 0.dp
}
