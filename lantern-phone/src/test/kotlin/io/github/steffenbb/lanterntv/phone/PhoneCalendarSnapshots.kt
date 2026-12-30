package io.github.steffenbb.lanterntv.phone

import androidx.compose.runtime.CompositionLocalProvider
import app.cash.paparazzi.Paparazzi
import io.github.steffenbb.lanterntv.api.model.Calendar
import io.github.steffenbb.lanterntv.api.model.CalendarDay
import io.github.steffenbb.lanterntv.api.model.CalendarEntry
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.core.calendar.CalendarAgenda
import io.github.steffenbb.lanterntv.core.calendar.LocalCalendarWeek
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.ui.CalendarUiState
import io.github.steffenbb.lanterntv.phone.calendar.AgendaActions
import io.github.steffenbb.lanterntv.phone.calendar.PhoneCalendarContent
import io.github.steffenbb.lanterntv.phone.rows.RowActions
import io.github.steffenbb.lanterntv.phone.tabs.NewAndComingContent
import java.time.LocalDate
import java.time.ZoneId

/** A calendar around the snapshots' today (Fri 25 Dec 2026), as lantern-tv-api sends it. */
internal object FakeCalendar {
    val today: LocalDate = LocalDate.of(2026, 12, 25)
    val zone: ZoneId = ZoneId.systemDefault()

    private fun episode(card: Card, at: String, season: Int, number: Int, title: String?, still: String? = null, known: Boolean = true) =
        CalendarEntry(card = card.copy(date = at), date = at, timeKnown = known, season = season, episode = number, episodeTitle = title, still = still)

    val calendar = Calendar(
        listOf(
            CalendarDay(
                "2026-12-23",
                entries = listOf(
                    episode(FakeData.matador, "2026-12-23T19:00:00Z", 2, 4, "Hvad med os?", "fake://still/matador")
                        .copy(aired = true, playId = "episode-matador-2-4"),
                ),
            ),
            CalendarDay(
                "2026-12-25",
                entries = listOf(
                    episode(FakeData.borgen, "2026-12-25T20:00:00Z", 4, 5, "Magtens pris", "fake://still/borgen"),
                    episode(FakeData.riget, "2026-12-25T21:30:00Z", 2, 1, "Den store sygdom").copy(premiere = true),
                    episode(FakeData.broen, "2026-12-25T11:59:59.999999Z", 3, 8, null, known = false).copy(episodeType = "finale"),
                ),
            ),
            CalendarDay("2026-12-26", entries = listOf(episode(FakeData.borgen, "2026-12-26T20:00:00Z", 4, 6, "Grønland"))),
            CalendarDay(
                "2026-12-29",
                entries = listOf(CalendarEntry(card = FakeData.ryttere, kind = CalendarEntry.MOVIE, date = "2026-12-29")),
            ),
            CalendarDay("2027-01-08", entries = listOf(episode(FakeData.matador, "2027-01-08T19:00:00Z", 3, 1, "Begyndelsen").copy(premiere = true))),
        ),
    )

    val onPage = CalendarAgenda.onPage(FakeData3.newPage.rows, calendar, "Denne uge", today, zone)
}

class PhoneCalendarTest {
    @get:org.junit.Rule
    val paparazzi = Paparazzi(deviceConfig = Phone, maxPercentDifference = 0.1)

    @org.junit.Test
    fun new_page_this_week() = paparazzi.snapshot {
        val state = FakeData3.newPage.copy(rows = FakeCalendar.onPage.rows)
        Frame {
            CompositionLocalProvider(LocalCalendarWeek provides FakeCalendar.onPage.week) {
                NewAndComingContent(state, RowActions.None, listState = androidx.compose.foundation.lazy.rememberLazyListState(1, 120))
            }
        }
    }

    @org.junit.Test
    fun calendar_full() = paparazzi.snapshot {
        Frame { PhoneCalendarContent(CalendarUiState(FakeCalendar.calendar, loading = false), AgendaActions.None, onBack = {}, onRetry = {}) }
    }

    @org.junit.Test
    fun calendar_full_error() = paparazzi.snapshot {
        Frame { PhoneCalendarContent(CalendarUiState(null, loading = false, failure = ApiFailure.Network()), AgendaActions.None, onBack = {}, onRetry = {}) }
    }
}
