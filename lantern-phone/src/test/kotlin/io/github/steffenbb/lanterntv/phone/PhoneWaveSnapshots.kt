package io.github.steffenbb.lanterntv.phone

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import app.cash.paparazzi.Paparazzi
import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.Artwork
import io.github.steffenbb.lanterntv.api.model.Brand
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.api.model.SurprisePick
import io.github.steffenbb.lanterntv.api.model.UserList
import io.github.steffenbb.lanterntv.core.ui.ListsUiState
import io.github.steffenbb.lanterntv.core.ui.PageUiState
import io.github.steffenbb.lanterntv.core.ui.SearchUiState
import io.github.steffenbb.lanterntv.core.ui.SurpriseUiState
import io.github.steffenbb.lanterntv.phone.FakeData.card
import io.github.steffenbb.lanterntv.phone.discovery.BrandHeader
import io.github.steffenbb.lanterntv.phone.discovery.FinishSheet
import io.github.steffenbb.lanterntv.phone.discovery.LoadedPageContent
import io.github.steffenbb.lanterntv.phone.discovery.PhoneListsContent
import io.github.steffenbb.lanterntv.phone.discovery.SurpriseBody
import io.github.steffenbb.lanterntv.phone.rows.RowActions
import io.github.steffenbb.lanterntv.phone.search.PhoneSearchContent
import io.github.steffenbb.lanterntv.phone.search.SearchActions
import io.github.steffenbb.lanterntv.phone.tabs.NewAndComingContent
import io.github.steffenbb.lanterntv.phone.ui.HygSheet

/** Browsing and discovery (wave contract) on the phone. */
class PhoneWaveTest {
    @get:org.junit.Rule
    val paparazzi = Paparazzi(deviceConfig = Phone, maxPercentDifference = 0.1)

    private val mads = Card(
        "person-1019", CardKind.PERSON, "Mads Mikkelsen", meta = listOf("Skuespiller · 42 titler"),
        artwork = Artwork(poster = "fake://person/mads"), action = Action.OpenPerson("1019"),
    )

    private val sections = listOf(
        Row(
            "search:people", "people", Style.PEOPLE, title = "Personer", browsable = false,
            items = listOf(mads, Card("person-2", CardKind.PERSON, "Mads Brügger", artwork = Artwork(poster = "fake://person/brugger"))),
        ),
        Row("search:person_titles:1019", "person_titles", Style.POSTER, title = "Film med Mads Mikkelsen", browsable = false, items = listOf(FakeData.jagten, FakeData.flammen, FakeData.pusher, FakeData.druk)),
        Row("search:titles", "titles", Style.POSTER, title = "Titler", items = listOf(FakeData.matador, FakeData.oernen, FakeData.riget, FakeData.broen)),
    )

    private val voice = object : SearchActions {
        override val voiceAvailable: Boolean get() = true
    }

    @org.junit.Test
    fun search_universal() = paparazzi.snapshot {
        Frame { PhoneSearchContent(SearchUiState(text = "mads mik", resultsFor = "mads mik", top = mads, sections = sections), emptyList(), SearchActions.None, RowActions.None, autoFocus = false) }
    }

    @org.junit.Test
    fun search_empty_with_voice() = paparazzi.snapshot {
        Frame { PhoneSearchContent(SearchUiState(), listOf("Borgen", "Mads Mikkelsen"), voice, RowActions.None, autoFocus = false) }
    }

    private fun brand(id: String, name: String, count: Int) = Card(
        "network-$id", CardKind.BRAND, name, meta = listOf("$count titler"), logo = "fake://logo/${name.lowercase()}?dark=1", action = Action.OpenBrand("network-$id"),
    )

    @org.junit.Test
    fun film_logo_row() = paparazzi.snapshot {
        val brands = Row(
            "brands", "brands", Style.LOGO, fallbackStyle = Style.MOOD, title = "Netværk og studier",
            items = listOf(brand("213", "Netflix", 124), brand("2", "DR", 86), Card("company-7", CardKind.BRAND, "Zentropa", meta = listOf("22 titler"))),
        )
        Frame { Home(PageUiState("movie", rows = listOf(brands) + FakeData.homeRows.take(2), loading = false)) }
    }

    @org.junit.Test
    fun network_page() = paparazzi.snapshot {
        val rows = listOf(
            Row("brand:network-213:popular", "brand_popular", Style.POSTER, title = "Populært", items = FakeData.all.take(8)),
            Row("brand:network-213:new", "brand_new", Style.LANDSCAPE, title = "Nyeste", items = FakeData.all.drop(3).take(5)),
            Row("brand:network-213:genre:Drama", "brand_genre", Style.POSTER, title = "Drama", items = FakeData.all.drop(5).take(6)),
        )
        Frame {
            LoadedPageContent(
                PageUiState("brand:network-213", rows = rows, loading = false),
                RowActions.None,
                header = { BrandHeader(Brand("network-213", "network", "Netflix", logo = "fake://logo/netflix?dark=1", count = 124, backdrop = "fake://backdrop/netflix")) },
                onBack = {}, onRetry = {},
            )
        }
    }

    private val lists = listOf(
        UserList("12", "Juleklassikere", count = 14, posters = FakeData.all.take(4).mapNotNull { it.artwork.poster }),
        UserList("13", "Med Mette", description = "Det vi ser sammen", count = 6, posters = FakeData.all.drop(4).take(2).mapNotNull { it.artwork.poster }),
        UserList("14", "Tom liste", count = 0),
        UserList("s1", "Kort og godt", description = "Under 100 minutter", smart = true, count = 31, posters = FakeData.all.drop(6).take(4).mapNotNull { it.artwork.poster }),
    )

    @org.junit.Test
    fun my_lists() = paparazzi.snapshot {
        Frame { PhoneListsContent(ListsUiState(lists, loading = false), onOpen = {}, onBack = {}, onRetry = {}) }
    }

    @org.junit.Test
    fun my_lists_empty() = paparazzi.snapshot {
        Frame { PhoneListsContent(ListsUiState(emptyList(), loading = false), onOpen = {}, onBack = {}, onRetry = {}) }
    }

    @org.junit.Test
    fun surprise_sheet() = paparazzi.snapshot {
        Frame {
            Box(Modifier.fillMaxSize()) {
                Home()
                HygSheet(onDismiss = {}) {
                    SurpriseBody(SurpriseUiState(SurprisePick(FakeData.jagten.copy(overview = "En pædagog bliver anklaget for noget, han ikke har gjort."), "Fordi du kunne lide Druk"), loading = false), {}, {}, {})
                }
            }
        }
    }

    @org.junit.Test
    fun did_you_finish_sheet() = paparazzi.snapshot {
        Frame {
            Box(Modifier.fillMaxSize()) {
                Home()
                FinishSheet(card("broen", "Broen", CardKind.SERIES, 2011, "#283848", meta = listOf("2 afsnit tilbage"), callout = "Sidst set for 5 uger siden", progress = 0.9f), {}, {})
            }
        }
    }

    @org.junit.Test
    fun badges_and_leaving_row() = paparazzi.snapshot {
        val leaving = Row(
            "leaving", "leaving", Style.LANDSCAPE, title = "Forsvinder snart",
            items = FakeData.all.take(4).mapIndexed { i, c -> c.copy(badges = if (i < 2) listOf("last_chance") else listOf("4k", "watched")) },
        )
        val gems = Row("gems", "gems", Style.POSTER, title = "Skjulte perler", items = FakeData.all.drop(4).take(5).map { it.copy(badges = listOf("new_episode", "watched")) })
        Frame { Home(PageUiState("home", rows = listOf(leaving, gems), loading = false)) }
    }
}
