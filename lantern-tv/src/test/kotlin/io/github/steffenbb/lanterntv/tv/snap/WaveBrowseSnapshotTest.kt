package io.github.steffenbb.lanterntv.tv.snap

import androidx.compose.ui.focus.FocusRequester
import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.Artwork
import io.github.steffenbb.lanterntv.api.model.Brand
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.api.model.SurprisePick
import io.github.steffenbb.lanterntv.api.model.UserList
import io.github.steffenbb.lanterntv.core.data.SearchMode
import io.github.steffenbb.lanterntv.core.ui.ListsUiState
import io.github.steffenbb.lanterntv.core.ui.PageUiState
import io.github.steffenbb.lanterntv.core.ui.SearchUiState
import io.github.steffenbb.lanterntv.core.ui.SurpriseUiState
import io.github.steffenbb.lanterntv.tv.common.LanternTvShell
import io.github.steffenbb.lanterntv.tv.common.RailDestination
import io.github.steffenbb.lanterntv.tv.discovery.BrandHeader
import io.github.steffenbb.lanterntv.tv.discovery.FinishPanelBody
import io.github.steffenbb.lanterntv.tv.discovery.LanternTvListsContent
import io.github.steffenbb.lanterntv.tv.discovery.SurprisePanelBody
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackHandler
import io.github.steffenbb.lanterntv.tv.feedback.HygSidePanel
import io.github.steffenbb.lanterntv.tv.page.FocusedCard
import io.github.steffenbb.lanterntv.tv.page.HeroRow
import io.github.steffenbb.lanterntv.tv.page.LanternTvPageContent
import io.github.steffenbb.lanterntv.tv.page.PageCallbacks
import io.github.steffenbb.lanterntv.tv.page.PagePreview
import io.github.steffenbb.lanterntv.tv.rows.TileActions
import io.github.steffenbb.lanterntv.tv.search.LanternTvSearchContent
import io.github.steffenbb.lanterntv.tv.search.SearchCallbacks
import org.junit.Rule
import org.junit.Test

/**
 * Browsing and discovery (wave contract): universal search, a network page
 * and the "Netværk og studier" logo row, Mine lister, Overrask mig, "Blev du
 * færdig?" and the new home rows with
 * their badges.
 */
class WaveBrowseSnapshotTest {
    @get:Rule
    val paparazzi = tvPaparazzi()

    private val mads = Card(
        "person-1019", CardKind.PERSON, "Mads Mikkelsen", meta = listOf("Skuespiller · 42 titler"),
        artwork = Artwork(poster = "fake://person/mads"), action = Action.OpenPerson("1019"),
    )

    private val sections = listOf(
        Row("search:people", "people", Style.PEOPLE, title = "Personer", browsable = false, items = listOf(mads) + FakeData.people.take(4)),
        Row("search:person_titles:1019", "person_titles", Style.POSTER, title = "Film med Mads Mikkelsen", browsable = false, items = listOf(FakeData.jagten, FakeData.druk, FakeData.flammen, FakeData.ryttere)),
        Row("search:titles", "titles", Style.POSTER, title = "Titler", items = FakeData.posters.drop(4).take(6)),
        Row(
            "search:collections", "collections", Style.POSTER, title = "Filmserier", browsable = false,
            items = listOf(FakeData.movie("collection-1241", "Pusher-trilogien", 1996, listOf("3 film"), kind = CardKind.COLLECTION, action = Action.OpenCollection("1241"))),
        ),
        Row(
            "search:genres", "genres", Style.MOOD, title = "Genrer", browsable = false,
            items = listOf("Krimi", "Drama", "Komedie").map { g -> Card("genre:$g", CardKind.MOOD, g, artwork = FakeData.art("genre-$g", g), action = Action.OpenCatalog("movie", g)) },
        ),
    )

    @Test
    fun universalSearchPersonFirst() = paparazzi.snapshot {
        TvSnapshot(focusKey = mads.id) {
            LanternTvSearchContent(
                SearchUiState(text = "mads mik", resultsFor = "mads mik", top = mads, sections = sections, items = FakeData.posters.take(3)),
                TileActions.None, FeedbackHandler.None, SearchCallbacks(), claimFocus = false,
            )
        }
    }

    @Test
    fun universalSearchTitleTop() = paparazzi.snapshot {
        TvSnapshot(focusKey = FakeData.jagten.id) {
            LanternTvSearchContent(
                SearchUiState(text = "jagten", resultsFor = "jagten", top = FakeData.jagten, sections = sections.drop(2), suggestion = null),
                TileActions.None, FeedbackHandler.None, SearchCallbacks(), claimFocus = false,
            )
        }
    }

    @Test
    fun recentSearchesPerProfile() = paparazzi.snapshot {
        TvSnapshot(focusKey = "recent:Borgen") {
            LanternTvSearchContent(
                SearchUiState(mode = SearchMode.TYPED, recent = listOf("Borgen", "mads mikkelsen", "toy story")),
                TileActions.None, FeedbackHandler.None, SearchCallbacks(), claimFocus = false,
            )
        }
    }

    private fun brand(id: String, name: String, count: Int) = Card(
        "network-$id", CardKind.BRAND, name, meta = listOf("$count titler"),
        logo = "fake://logo/dark/${name.replace(' ', '_')}", action = Action.OpenBrand("network-$id"),
    )

    private val brands = Row(
        "brands", "brands", Style.LOGO, fallbackStyle = Style.MOOD, title = "Netværk og studier",
        items = listOf(brand("213", "Netflix", 124), brand("2", "DR", 86), brand("49", "HBO", 61), brand("3", "TV 2", 40), Card("company-7", CardKind.BRAND, "Zentropa", meta = listOf("22 titler")), brand("9", "Nordisk Film", 58)),
    )

    @Test
    fun filmPageLogoRow() = paparazzi.snapshot {
        TvSnapshot(focusKey = brands.items[0].id) {
            LanternTvShell(RailDestination.Movies, {}, "Mette", {}, {}, {}) {
                LanternTvPageContent(
                    PageUiState("movie", rows = listOf(brands, FakeData.posterRow, FakeData.landscapeRow), loading = false),
                    TileActions.None, FeedbackHandler.None, PageCallbacks(),
                    preview = PagePreview(focused = FocusedCard(brands.items[0], "brands")),
                )
            }
        }
    }

    @Test
    fun networkPage() = paparazzi.snapshot {
        val rows = listOf(
            FakeData.row("brand:network-213:popular", Style.POSTER, "Populært", FakeData.posters),
            FakeData.row("brand:network-213:new", Style.LANDSCAPE, "Nyeste", FakeData.posters.reversed()),
            FakeData.row("brand:network-213:genre:Drama", Style.POSTER, "Drama", FakeData.posters.drop(3)),
        )
        TvSnapshot(focusKey = FakeData.druk.id) {
            LanternTvPageContent(
                PageUiState("brand:network-213", rows = rows, loading = false),
                TileActions.None, FeedbackHandler.None, PageCallbacks(),
                preview = PagePreview(focused = FocusedCard(FakeData.druk, "brand:network-213:popular")),
                header = { BrandHeader(Brand("network-213", "network", "Netflix", logo = "fake://logo/dark/NETFLIX", count = 124)) },
            )
        }
    }

    private val lists = listOf(
        UserList("12", "Juleklassikere", count = 14, posters = FakeData.posters.take(4).mapNotNull { it.artwork.poster }),
        UserList("13", "Med Mette", count = 6, posters = FakeData.posters.drop(4).take(3).mapNotNull { it.artwork.poster }),
        UserList("14", "Tom liste", count = 0),
        UserList("s1", "Kort og godt", description = "Under 100 minutter", smart = true, count = 31, posters = FakeData.posters.drop(6).take(4).mapNotNull { it.artwork.poster }),
        UserList("s2", "Nordisk noir", smart = true, count = 18, posters = FakeData.posters.drop(2).take(4).mapNotNull { it.artwork.poster }),
    )

    @Test
    fun myLists() = paparazzi.snapshot {
        TvSnapshot(focusKey = "list:12") {
            LanternTvListsContent(ListsUiState(lists, loading = false), onOpen = {}, onRetry = {}, claimFocus = false)
        }
    }

    @Test
    fun myListsEmpty() = paparazzi.snapshot {
        TvSnapshot { LanternTvListsContent(ListsUiState(emptyList(), loading = false), onOpen = {}, onRetry = {}, claimFocus = false) }
    }

    private val home = PageUiState(
        "home",
        hero = listOf(FakeData.borgen),
        rows = listOf(FakeData.continueRow, FakeData.posterRow),
        loading = false,
    )

    @Test
    fun heroWithSurprise() = paparazzi.snapshot {
        TvSnapshot(focusKey = "hero:surprise") {
            LanternTvPageContent(
                home, TileActions.None, FeedbackHandler.None, PageCallbacks(onSurprise = {}),
                preview = PagePreview(focused = FocusedCard(FakeData.borgen, HeroRow)),
            )
        }
    }

    @Test
    fun surprisePick() = paparazzi.snapshot {
        TvSnapshot(focusKey = "surprise:play") {
            LanternTvPageContent(home, TileActions.None, FeedbackHandler.None, PageCallbacks(onSurprise = {}), preview = PagePreview(focused = FocusedCard(FakeData.borgen, HeroRow)))
            HygSidePanel(onDismiss = {}, width = 400.dp) {
                SurprisePanelBody(
                    SurpriseUiState(SurprisePick(FakeData.jagten, reason = "Fordi du kunne lide Druk"), loading = false),
                    FocusRequester(), onPlay = {}, onInfo = {}, onAnother = {},
                )
            }
        }
    }

    private val finish = Card(
        "series-broen", CardKind.SERIES, "Broen", meta = listOf("2 afsnit tilbage"), callout = "Sidst set for 5 uger siden",
        artwork = FakeData.art("series-broen", "Broen", color = "#283848"), progress = 0.9f,
    )

    @Test
    fun didYouFinishPanel() = paparazzi.snapshot {
        TvSnapshot(focusKey = "finish:yes") {
            LanternTvPageContent(home, TileActions.None, FeedbackHandler.None, PageCallbacks())
            HygSidePanel(onDismiss = {}) { FinishPanelBody(finish, FocusRequester()) {} }
        }
    }

    @Test
    fun newHomeRowsWithBadges() = paparazzi.snapshot {
        val leaving = Row(
            "leaving", "leaving", Style.LANDSCAPE, title = "Forsvinder snart",
            items = FakeData.posters.take(6).mapIndexed { i, c -> c.copy(badges = if (i < 2) listOf("last_chance") else listOf("4k")) },
        )
        val didYouFinish = Row("did_you_finish", "did_you_finish", Style.LANDSCAPE, title = "Blev du færdig?", items = listOf(finish, FakeData.riget.copy(callout = "Blev du færdig?")))
        val gems = Row("gems", "gems", Style.POSTER, title = "Skjulte perler", items = FakeData.posters.drop(2).map { it.copy(badges = listOf("watched", "new_episode")) })
        TvSnapshot(focusKey = leaving.items[0].id) {
            LanternTvPageContent(
                PageUiState("home", rows = listOf(leaving, didYouFinish, gems), loading = false),
                TileActions.None, FeedbackHandler.None, PageCallbacks(),
                preview = PagePreview(focused = FocusedCard(leaving.items[0], "leaving")),
            )
        }
    }

    private val Int.dp get() = androidx.compose.ui.unit.Dp(this.toFloat())
}
