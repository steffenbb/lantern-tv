package io.github.steffenbb.lanterntv.core.wave

import io.github.steffenbb.lanterntv.api.model.Calendar
import io.github.steffenbb.lanterntv.api.model.CalendarDay
import io.github.steffenbb.lanterntv.api.model.CalendarEntry
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.core.calendar.CalendarAgenda
import io.github.steffenbb.lanterntv.core.card
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import io.github.steffenbb.lanterntv.core.nav.PlayKind
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CalendarAgendaTest {
    private val zone = ZoneId.of("Europe/Copenhagen")
    private val today = LocalDate.of(2026, 12, 26)
    private val series = card("series-1", CardKind.SERIES)
    private val film = card("movie-7")

    private fun episode(date: String, season: Int, number: Int, timeKnown: Boolean = true, card: Card = series, title: String? = null) =
        CalendarEntry(card = card, date = date, timeKnown = timeKnown, season = season, episode = number, episodeTitle = title)

    private val calendar = Calendar(
        days = listOf(
            CalendarDay(
                "2026-12-24",
                entries = listOf(
                    episode("2026-12-24T20:00:00+00:00", 2, 4).copy(aired = true, playId = "episode-24"),
                ),
            ),
            CalendarDay(
                "2026-12-26",
                entries = listOf(
                    // Day only: after the ones with a time
                    episode("2026-12-26T11:59:59.999999+00:00", 2, 6, timeKnown = false),
                    episode("2026-12-26T20:00:00+00:00", 2, 5, title = "Fem"),
                    // A known time late at night UTC is the next day in Copenhagen
                    episode("2026-12-26T23:30:00+00:00", 1, 1, card = card("series-2", CardKind.SERIES)).copy(premiere = true),
                ),
            ),
            CalendarDay("2026-12-29", entries = listOf(CalendarEntry(card = film, kind = CalendarEntry.MOVIE, date = "2026-12-29"))),
            CalendarDay("2027-01-20", entries = listOf(episode("2027-01-20T21:00:00+00:00", 3, 1).copy(premiere = true))),
        ),
    )

    @Test
    fun daysAreInTheDevicesZoneAndInAirOrder() {
        val days = CalendarAgenda.days(calendar, today, zone)
        assertEquals(
            listOf(LocalDate.of(2026, 12, 24), today, LocalDate.of(2026, 12, 27), LocalDate.of(2026, 12, 29), LocalDate.of(2027, 1, 20)),
            days.map { it.date },
        )
        assertEquals(listOf(5, 6), days[1].entries.map { it.episode })
        assertEquals(LocalTime.of(21, 0), CalendarAgenda.timeOf(days[1].entries[0], zone))
        assertEquals("21:00", CalendarAgenda.timeLabel(days[1].entries[0], zone))
        assertNull(CalendarAgenda.timeLabel(days[1].entries[1], zone))
        assertEquals("series-2", days[2].entries.single().card.id)
        // Three days back is outside the two the calendar keeps
        assertEquals(today, CalendarAgenda.days(calendar, today, zone, from = today).first().date)
    }

    @Test
    fun theWeekLeavesOutFilmsComingSoonShowsAndKeepsCount() {
        val week = CalendarAgenda.week(calendar, today, coming = setOf("movie-7"), zone = zone)
        assertEquals(listOf(today, LocalDate.of(2026, 12, 27)), week.days.map { it.date })
        assertEquals(3, week.size)
        assertEquals(0, week.more)
        assertTrue(week.later)

        val small = CalendarAgenda.week(calendar, today, zone = zone, most = 2)
        assertEquals(2, small.size)
        assertEquals(2, small.more) // the premiere on the 27th and the film
    }

    @Test
    fun flagsCodesAndPlaying() {
        val aired = calendar.days[0].entries.single()
        assertEquals(CalendarAgenda.Flag.WATCH_NOW, CalendarAgenda.flag(aired))
        assertEquals(NavIntent.Play("episode-24", PlayKind.EPISODE), CalendarAgenda.playIntent(aired))
        assertNull(CalendarAgenda.playIntent(aired.copy(aired = false)))
        assertEquals(CalendarAgenda.Flag.NEW_SERIES, CalendarAgenda.flag(calendar.days[1].entries[2]))
        assertEquals(CalendarAgenda.Flag.NEW_SEASON, CalendarAgenda.flag(calendar.days[3].entries.single()))
        assertEquals(CalendarAgenda.Flag.FINALE, CalendarAgenda.flag(episode("2026-12-26", 2, 10).copy(episodeType = "finale")))
        assertNull(CalendarAgenda.flag(calendar.days[1].entries[0]))
        assertEquals("S2:E5", CalendarAgenda.episodeCode(calendar.days[1].entries[1]))
        assertNull(CalendarAgenda.episodeCode(calendar.days[2].entries.single()))
    }

    @Test
    fun anOlderServersCardsBecomeEntries() {
        val old = Calendar(days = listOf(CalendarDay("2026-12-27", items = listOf(series.copy(meta = listOf("S3:E2", "2020")), film))))
        val entries = CalendarAgenda.days(old, today, zone).single().entries
        assertEquals(listOf(3 to 2, null to null), entries.map { it.season to it.episode })
        assertEquals(listOf(CalendarEntry.EPISODE, CalendarEntry.MOVIE), entries.map { it.kind })
        assertEquals("2026-12-27", entries[0].card.date)
        assertFalse(entries[0].timeKnown)
    }

    @Test
    fun thePageGetsTheBlockAfterComingSoon() {
        val coming = Row(id = "upcoming", kind = "upcoming", style = Style.COMING, title = "Kommer snart", items = listOf(film))
        val rows = listOf(Row(id = "new_episodes", kind = "new_episodes", style = Style.LANDSCAPE, title = "N", items = listOf(card("a"))), coming)
        val page = CalendarAgenda.onPage(rows, calendar, "Denne uge", today, zone)
        assertEquals(listOf("new_episodes", "upcoming", "calendar"), page.rows.map { it.id })
        val block = page.rows.last()
        assertEquals(CalendarAgenda.KIND, block.kind)
        assertFalse(block.browsable)
        assertEquals(listOf("series-1", "series-2"), block.items.map { it.id })
        // The film is Kommer snart's: not in the week
        assertTrue(page.week.days.none { day -> day.entries.any { it.card.id == "movie-7" } })
        // Nothing at all: no block
        assertNull(CalendarAgenda.row(Calendar(), "x", CalendarAgenda.week(Calendar(), today), today))
        // A quiet week still links to the rest
        val later = Calendar(days = listOf(calendar.days[3]))
        val quiet = CalendarAgenda.week(later, today, zone = zone)
        assertTrue(quiet.isEmpty && quiet.later)
        assertEquals(listOf("series-1"), CalendarAgenda.row(later, "x", quiet, today, zone)!!.items.map { it.id })
    }
}
