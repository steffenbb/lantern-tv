package io.github.steffenbb.lanterntv.tv.snap

import androidx.compose.runtime.CompositionLocalProvider
import io.github.steffenbb.lanterntv.api.model.Calendar
import io.github.steffenbb.lanterntv.api.model.CalendarDay
import io.github.steffenbb.lanterntv.api.model.CalendarEntry
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.core.calendar.CalendarAgenda
import io.github.steffenbb.lanterntv.core.calendar.LocalCalendarWeek
import io.github.steffenbb.lanterntv.core.ui.CalendarUiState
import io.github.steffenbb.lanterntv.core.ui.PageUiState
import io.github.steffenbb.lanterntv.tv.calendar.TvCalendarActions
import io.github.steffenbb.lanterntv.tv.calendar.TvCalendarContent
import io.github.steffenbb.lanterntv.tv.common.LanternTvShell
import io.github.steffenbb.lanterntv.tv.common.RailDestination
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackHandler
import io.github.steffenbb.lanterntv.tv.page.FocusedCard
import io.github.steffenbb.lanterntv.tv.page.LanternTvPageContent
import io.github.steffenbb.lanterntv.tv.page.PageCallbacks
import io.github.steffenbb.lanterntv.tv.page.PagePreview
import io.github.steffenbb.lanterntv.tv.rows.TileActions
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Rule
import org.junit.Test

/** The calendar as a schedule: "Denne uge" on Nyt og kommende, and the full calendar. */
class CalendarSnapshotTest {
    @get:Rule
    val paparazzi = tvPaparazzi()

    private val today = LocalDate.of(2026, 12, 25)

    private fun episode(card: Card, at: String, season: Int, number: Int, title: String?, still: String? = null, known: Boolean = true) =
        CalendarEntry(card = card.copy(date = at), date = at, timeKnown = known, season = season, episode = number, episodeTitle = title, still = still)

    private val aired = episode(FakeData.matador, "2026-12-23T19:00:00Z", 2, 4, "Hvad med os?", "fake://still/matador")
        .copy(aired = true, playId = "episode-matador-2-4")
    private val borgen = episode(FakeData.borgen, "2026-12-25T20:00:00Z", 4, 5, "Magtens pris", "fake://still/borgen")

    private val calendar = Calendar(
        listOf(
            CalendarDay("2026-12-23", entries = listOf(aired)),
            CalendarDay(
                "2026-12-25",
                entries = listOf(
                    borgen,
                    episode(FakeData.riget, "2026-12-25T21:30:00Z", 2, 1, "Den store sygdom").copy(premiere = true),
                    episode(FakeData.matador, "2026-12-25T11:59:59.999999Z", 2, 5, null, known = false).copy(episodeType = "finale"),
                ),
            ),
            CalendarDay("2026-12-26", entries = listOf(episode(FakeData.borgen, "2026-12-26T20:00:00Z", 4, 6, "Grønland"))),
            CalendarDay("2026-12-29", entries = listOf(CalendarEntry(card = FakeData.ryttere, kind = CalendarEntry.MOVIE, date = "2026-12-29"))),
            CalendarDay("2027-01-08", entries = listOf(episode(FakeData.riget, "2027-01-08T19:00:00Z", 3, 1, null).copy(premiere = true))),
        ),
    )

    // Kommer snart shows the film as a title: the week leaves it out.
    private val coming = Row("upcoming", "upcoming", Style.COMING, title = "Kommer snart", items = listOf(FakeData.ryttere.copy(date = "2026-12-29"), FakeData.druk.copy(date = "2027-01-15")))

    @Test
    fun newPageThisWeek() = paparazzi.snapshot {
        // The week leaves out the film "Kommer snart" shows; the block is drawn as the focused row.
        val week = CalendarAgenda.week(calendar, today, CalendarAgenda.comingIds(listOf(coming)), ZoneId.systemDefault())
        val block = CalendarAgenda.row(calendar, "Denne uge", week, today, ZoneId.systemDefault())!!
        val page = CalendarAgenda.OnPage(listOf(block, FakeData.landscapeRow), week)
        val focused = borgen.card
        TvSnapshot(focusKey = "cal:" + CalendarAgenda.key(borgen)) {
            CompositionLocalProvider(LocalCalendarWeek provides page.week) {
                LanternTvShell(RailDestination.NewAndComing, {}, "Mette", {}, {}, {}) {
                    LanternTvPageContent(
                        PageUiState("new", rows = page.rows, loading = false),
                        TileActions.None, FeedbackHandler.None, PageCallbacks(),
                        preview = PagePreview(focused = FocusedCard(focused, CalendarAgenda.ROW_ID)),
                    )
                }
            }
        }
    }

    @Test
    fun fullCalendar() = paparazzi.snapshot {
        TvSnapshot(focusKey = CalendarAgenda.key(borgen)) {
            TvCalendarContent(
                CalendarUiState(calendar, loading = false), TvCalendarActions.None, onRetry = {},
                claimFocus = false, previewFocus = CalendarAgenda.key(borgen),
            )
        }
    }
}
