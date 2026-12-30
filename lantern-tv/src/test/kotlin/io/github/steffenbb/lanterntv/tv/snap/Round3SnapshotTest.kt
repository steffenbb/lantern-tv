package io.github.steffenbb.lanterntv.tv.snap

import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.PersonPage
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.ui.PageUiState
import io.github.steffenbb.lanterntv.core.ui.PersonUiState
import io.github.steffenbb.lanterntv.tv.common.LanternTvRail
import io.github.steffenbb.lanterntv.tv.common.LanternTvShell
import io.github.steffenbb.lanterntv.tv.common.RailDestination
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackHandler
import io.github.steffenbb.lanterntv.tv.page.FocusedCard
import io.github.steffenbb.lanterntv.tv.page.LanternTvPageContent
import io.github.steffenbb.lanterntv.tv.page.PageCallbacks
import io.github.steffenbb.lanterntv.tv.page.PagePreview
import io.github.steffenbb.lanterntv.tv.person.LanternTvPersonContent
import io.github.steffenbb.lanterntv.tv.rows.TileActions
import org.junit.Rule
import org.junit.Test

/**
 * Round 3: "Nyt og kommende" in the rail (lantern-tv-api's page "new", as it
 * sends it: ISO dates, "S4:E2" first in an episode's meta, request states as
 * callouts; today is 25 December 2026), and Følg / Følger on a person page.
 */
class Round3SnapshotTest {
    @get:Rule
    val paparazzi = tvPaparazzi()

    private fun Card.on(date: String) = copy(date = date)

    private fun episode(id: String, series: String, code: String, name: String?, date: String, logo: String? = null, color: String = "#2b3a55") =
        FakeData.movie(
            id, series, 2024, listOfNotNull(code, name), kind = CardKind.EPISODE,
            artwork = FakeData.art(id, series, logo = logo, color = color),
            overview = if (date > "2026-12-25") "$code af $series kommer på Lantern, så snart det er sendt." else "Et nyt afsnit af $series er klar på Lantern.",
        ).on(date)

    private val newEpisodes = Row(
        "new_episodes", "new_episodes", Style.LANDSCAPE, title = "Nye afsnit",
        items = listOf(
            episode("ep-borgen-4-2", "Borgen – Magt & Ære", "S4:E2", "Grønlandsk is", "2026-12-24T20:00:00Z", logo = "BORGEN"),
            episode("ep-broen-2-7", "Broen", "S2:E7", "Skibet", "2026-12-23T21:00:00+01:00", color = "#283848").copy(progress = 0.3f),
            episode("ep-riget-1-4", "Riget: Exodus", "S1:E4", "Brødrene", "2026-12-19", color = "#2a3a2a"),
            episode("ep-matador-2-3", "Matador", "S2:E3", "Komme fremmede", "2026-12-18", color = "#4a3826"),
            episode("ep-laerkevej-3-1", "Lærkevej", "S3:E1", null, "2026-12-16", color = "#3e4a2e"),
            episode("ep-oernen-1-2", "Ørnen", "S1:E2", "Hjem", "2026-12-15", color = "#2f3448"),
        ),
    )

    private val upcoming = Row(
        "upcoming", "upcoming", Style.COMING, title = "Kommer snart",
        items = listOf(
            episode("ep-vogter-2-1", "Vogteren", "S2:E1", "Ny sæson", "2026-12-26T20:00:00Z", color = "#28323e"),
            episode("ep-oernen-3-5", "Ørnen: En krimi-odyssé", "S3:E5", null, "2026-12-28", color = "#2f3448"),
            episode("ep-matador-1-24", "Matador", "S1:E24", "Fred og ingen fare", "2027-01-01T19:00:00Z", color = "#4a3826"),
            episode("ep-riget-2-1", "Riget: Exodus", "S2:E1", null, "2027-01-09", color = "#2a3a2a"),
            episode("ep-broen-5-1", "Broen", "S5:E1", "Sidste sæson", "2027-01-20", color = "#283848"),
            episode("ep-borgen-5-1", "Borgen – Magt & Ære", "S5:E1", null, "2027-02-02", logo = "BORGEN"),
        ),
    )

    private val newSeasons = Row(
        "new_seasons", "new_seasons", Style.LANDSCAPE, title = "Nye sæsoner",
        items = listOf(
            FakeData.laerkevej.copy(meta = listOf("Sæson 4"), callout = "Alle 10 afsnit").on("2026-12-23"),
            FakeData.matador.copy(meta = listOf("Sæson 2")).on("2026-12-12"),
            FakeData.riget.copy(meta = listOf("Sæson 2")).on("2026-12-09"),
        ),
    )

    private fun request(id: String, title: String, state: String, date: String, kind: CardKind = CardKind.MOVIE) =
        FakeData.movie(id, title, 2026, emptyList(), callout = state, kind = kind, artwork = FakeData.art(id, title)).on(date)

    private val requests = Row(
        "requests", "requests", Style.POSTER, title = "Dine ønsker",
        items = listOf(
            request("request-movie-1008042", "Bastarden", "Venter", "2026-12-24T09:12:00Z"),
            request("request-movie-1204311", "Hyggens hemmelighed", "Klar", "2026-12-20"),
            request("request-tv-129552", "Kastanjemanden", "Downloader", "2026-12-18", CardKind.SERIES),
            request("request-movie-834103", "Ternet Ninja 2", "Venter", "2026-12-02"),
            FakeData.oen.copy(callout = "Klar").on("2026-11-28"),
        ),
    )

    private val peopleNew = Row(
        "people_new", "people_new", Style.POSTER, title = "Nyt med folk, du følger",
        items = listOf(
            FakeData.jagten.copy(callout = "Med Mads Mikkelsen").on("2026-12-24"),
            FakeData.flammen.copy(callout = "Med Mads Mikkelsen").on("2026-12-21"),
            FakeData.kongekabale.copy(callout = "Med Nikolaj Lie Kaas").on("2026-12-14"),
        ),
    )

    private val newPage = PageUiState("new", rows = listOf(newEpisodes, upcoming, newSeasons, peopleNew, requests), loading = false)

    private fun shot(state: PageUiState, focused: FocusedCard?, focus: String?) = paparazzi.snapshot {
        TvSnapshot(focusKey = focus) {
            LanternTvShell(RailDestination.NewAndComing, {}, "Mette", {}, {}, {}) {
                LanternTvPageContent(state, TileActions.None, FeedbackHandler.None, PageCallbacks(), preview = PagePreview(focused = focused))
            }
        }
    }

    @Test fun newPageEpisodeFocused() = shot(newPage, FocusedCard(newEpisodes.items[0], "new_episodes"), newEpisodes.items[0].id)

    @Test fun newPageComing() = shot(
        newPage.copy(rows = listOf(upcoming, newSeasons, requests)),
        FocusedCard(upcoming.items[2], "upcoming"),
        upcoming.items[2].id,
    )

    @Test fun newPageRequests() = shot(
        newPage.copy(rows = listOf(requests, peopleNew, newSeasons)),
        FocusedCard(requests.items[1], "requests"),
        requests.items[1].id,
    )

    @Test
    fun railNewAndComing() = paparazzi.snapshot {
        TvSnapshot(focusKey = "rail:Nyt og kommende") {
            androidx.compose.foundation.layout.Box {
                LanternTvShell(RailDestination.NewAndComing, {}, "Mette", {}, {}, {}) {
                    LanternTvPageContent(
                        newPage, TileActions.None, FeedbackHandler.None, PageCallbacks(),
                        preview = PagePreview(focused = FocusedCard(newEpisodes.items[0], "new_episodes")),
                    )
                }
                // The rail as it opens when it has focus.
                LanternTvRail(RailDestination.NewAndComing, {}, "Mette", {}, forceExpanded = true)
            }
        }
    }

    private val person = PersonPage(
        id = "71580",
        name = "Mads Mikkelsen",
        photo = "fake://person/mads",
        biography = "Dansk skuespiller, kendt fra Jagten, Druk og Pusher. Uddannet danser, før han kom på Skuespillerskolen ved Aarhus Teater i 1996.",
        knownFor = "skuespil",
        birthYear = 1965,
        following = false,
        rows = listOf(
            Row("person:71580:actor", "person_actor", Style.POSTER, title = "Som skuespiller", items = FakeData.posters.take(9)),
            Row("person:71580:director", "person_director", Style.LANDSCAPE, title = "Som instruktør", items = FakeData.posters.drop(3).take(3)),
        ),
    )

    private fun personShot(state: PersonUiState, focus: String?) = paparazzi.snapshot {
        TvSnapshot(focusKey = focus) {
            LanternTvPersonContent(state, TileActions.None, FeedbackHandler.None, onRetry = {}, claimFocus = false)
        }
    }

    @Test fun personFollowFocused() = personShot(PersonUiState("71580", person, loading = false), "person:follow")

    @Test fun personFollowing() = personShot(PersonUiState("71580", person.copy(following = true), loading = false), "header:person:71580:actor")

    @Test fun personFollowFailed() = personShot(
        PersonUiState("71580", person, loading = false, followFailure = ApiFailure.Network()),
        "person:follow",
    )
}
