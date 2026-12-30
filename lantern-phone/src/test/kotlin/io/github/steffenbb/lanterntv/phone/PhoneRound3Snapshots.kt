package io.github.steffenbb.lanterntv.phone

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.Paparazzi
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.ui.PageUiState
import io.github.steffenbb.lanterntv.core.ui.PersonUiState
import io.github.steffenbb.lanterntv.phone.FakeData.card
import io.github.steffenbb.lanterntv.phone.logic.LanternTab
import io.github.steffenbb.lanterntv.phone.person.PhonePersonContent
import io.github.steffenbb.lanterntv.phone.rows.RowActions
import io.github.steffenbb.lanterntv.phone.tabs.LanternBottomBar
import io.github.steffenbb.lanterntv.phone.tabs.LanternBottomBarHeight
import io.github.steffenbb.lanterntv.phone.tabs.NewAndComingContent

/**
 * "Nyt og kommende" as lantern-tv-api's page "new" sends it (today is
 * 25 December 2026 in these tests): ISO dates on every card, "S4:E2" first
 * in an episode's meta, request states as callouts, request ids for titles
 * Silo does not have yet.
 */
internal object FakeData3 {
    private fun Card.on(date: String) = copy(date = date)

    val newEpisodes = Row(
        id = "new_episodes", kind = "new_episodes", style = Style.LANDSCAPE, title = "Nye afsnit",
        items = listOf(
            card("borgen", "Borgen – Magt & Ære", CardKind.EPISODE, 2022, "#2c3e57", meta = listOf("S4:E2", "Grønlandsk is"))
                .on("2026-12-24T20:00:00Z").copy(id = "episode-borgen-4-2"),
            card("broen", "Broen", CardKind.EPISODE, 2011, "#283848", meta = listOf("S2:E7", "Skibet"))
                .on("2026-12-23T21:00:00+01:00").copy(id = "episode-broen-2-7", progress = 0.3f),
            card("riget", "Riget Exodus", CardKind.EPISODE, 2022, "#2a3a2a", meta = listOf("S1:E4", "Brødrene"))
                .on("2026-12-19").copy(id = "episode-riget-1-4"),
        ),
    )

    val upcoming = Row(
        id = "upcoming", kind = "upcoming", style = Style.COMING, title = "Kommer snart",
        items = listOf(
            card("vogter", "Vogteren", CardKind.EPISODE, 2026, "#28323e", meta = listOf("S2:E1", "Ny sæson"))
                .on("2026-12-26T20:00:00Z").copy(id = "episode-vogter-2-1"),
            card("oernen", "Ørnen: En krimi-odyssé", CardKind.EPISODE, 2004, "#2f3448", meta = listOf("S3:E5"))
                .on("2026-12-28").copy(id = "episode-oernen-3-5"),
            card("matador", "Matador", CardKind.EPISODE, 1978, "#4a3826", meta = listOf("S1:E24", "Fred og ingen fare"))
                .on("2027-01-01T19:00:00Z").copy(id = "episode-matador-1-24"),
        ),
    )

    val newSeasons = Row(
        id = "new_seasons", kind = "new_seasons", style = Style.LANDSCAPE, title = "Nye sæsoner",
        items = listOf(
            card("laerkevej", "Lærkevej", CardKind.SERIES, 2009, "#3e4a2e", meta = listOf("Sæson 4"), callout = "Alle 10 afsnit").on("2026-12-23"),
            card("stoevet", "Når støvet har lagt sig", CardKind.SERIES, 2020, "#4b3a2a", meta = listOf("Sæson 2")).on("2026-12-12"),
        ),
    )

    val peopleNew = Row(
        id = "people_new", kind = "people_new", style = Style.POSTER, title = "Nyt med folk, du følger",
        items = listOf(
            FakeData.jagten.copy(callout = "Med Mads Mikkelsen").on("2026-12-24"),
            FakeData.flammen.copy(callout = "Med Mads Mikkelsen").on("2026-12-21"),
            FakeData.smaa.copy(callout = "Instrueret af Annette K. Olesen").on("2026-12-14"),
            FakeData.babette.copy(callout = "Med Bodil Kjer").on("2026-12-10"),
            FakeData.pusher.copy(callout = "Med Mads Mikkelsen").on("2026-12-08"),
            FakeData.nattevagten.copy(callout = "Med Nikolaj Coster-Waldau").on("2026-12-05"),
            FakeData.ditte.copy(callout = "Med Tove Maës").on("2026-12-01"),
        ),
    )

    val newForYou = Row(
        id = "new_for_you", kind = "new_for_you", style = Style.LANDSCAPE, title = "Nyt på Lantern til dig",
        items = listOf(FakeData.dronningen.on("2026-12-24"), FakeData.skammer.on("2026-12-22"), FakeData.frisoer.on("2026-12-20")),
    )

    private fun request(slug: String, title: String, kind: CardKind, type: String, tmdb: Int, state: String, date: String) =
        card(slug, title, kind, 2026, "#3a2a2a").copy(id = "request-$type-$tmdb", callout = state, date = date)

    val requests = Row(
        id = "requests", kind = "requests", style = Style.POSTER, title = "Dine ønsker",
        items = listOf(
            request("bastarden", "Bastarden", CardKind.MOVIE, "movie", 1_008_042, "Venter", "2026-12-24T09:12:00Z"),
            request("hygge", "Hyggens hemmelighed", CardKind.MOVIE, "movie", 1_204_311, "Klar", "2026-12-20"),
            request("kastanje", "Kastanjemanden", CardKind.SERIES, "tv", 129_552, "Downloader", "2026-12-18"),
            request("ternet", "Ternet Ninja 2", CardKind.MOVIE, "movie", 834_103, "Venter", "2026-12-02"),
        ),
    )

    val newPage = PageUiState(
        pageId = "new",
        rows = listOf(newEpisodes, upcoming, newSeasons, peopleNew, newForYou, requests),
        loading = false,
    )

    private val p = FakeData2.person.copy(following = false)
    val notFollowing = PersonUiState("1019", p, loading = false)
    val following = PersonUiState("1019", p.copy(following = true), loading = false)
    val followFailed = PersonUiState("1019", p, loading = false, followFailure = ApiFailure.Network())
}

@Composable
private fun WithBar(tab: LanternTab, content: @Composable (bottomInset: Dp) -> Unit) {
    Box(Modifier.fillMaxSize()) {
        content(LanternBottomBarHeight + 1.dp)
        LanternBottomBar(tab, onSelect = {}, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

class PhoneRound3Test {
    @get:org.junit.Rule
    val paparazzi = Paparazzi(deviceConfig = Phone, maxPercentDifference = 0.1)

    @org.junit.Test
    fun new_page_top() = paparazzi.snapshot {
        Frame { WithBar(LanternTab.NEW) { inset -> NewAndComingContent(FakeData3.newPage, RowActions.None, bottomInset = inset) } }
    }

    @org.junit.Test
    fun new_page_people_and_requests() = paparazzi.snapshot {
        Frame {
            WithBar(LanternTab.NEW) { inset ->
                NewAndComingContent(FakeData3.newPage, RowActions.None, bottomInset = inset, listState = rememberLazyListState(3, 160))
            }
        }
    }

    @org.junit.Test
    fun person_follow() = paparazzi.snapshot {
        Frame { PhonePersonContent(FakeData3.notFollowing, RowActions.None, onBack = {}, onRetry = {}) }
    }

    @org.junit.Test
    fun person_following() = paparazzi.snapshot {
        Frame { PhonePersonContent(FakeData3.following, RowActions.None, onBack = {}, onRetry = {}) }
    }

    @org.junit.Test
    fun person_follow_failed() = paparazzi.snapshot {
        Frame { PhonePersonContent(FakeData3.followFailed, RowActions.None, onBack = {}, onRetry = {}) }
    }
}
