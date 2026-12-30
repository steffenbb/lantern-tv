package io.github.steffenbb.lanterntv.phone.logic

import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.phone.PhoneDiscoveryRouter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class WaveLogicTest {
    private val brands = Row(
        "brands", "brands", Style.LOGO, fallbackStyle = Style.MOOD, title = "Netværk og studier",
        items = List(9) { Card("network-$it", CardKind.BRAND, "N$it") },
    )

    @Test fun logoRowsAreTilesWithoutAGrid() {
        assertEquals(Style.LOGO, PhoneRowLogic.style(brands))
        assertFalse(PhoneRowLogic.showSeeAll(brands))
        assertFalse(PhoneRowLogic.showSeeAll(brands.copy(itemsCursor = "c")))
        assertFalse(PhoneRowLogic.headerOpensGrid(brands))
    }

    @Test fun calendarIsComing() {
        val row = Row("calendar", "calendar", Style.LANDSCAPE, title = "Kalender", items = listOf(Card("e", CardKind.EPISODE, "E")))
        assertEquals(NewAndComingLogic.Section.COMING, NewAndComingLogic.sectionOf(row))
    }

    @Test fun calendarHeadingsAndStartAtToday() {
        val today = java.time.LocalDate.of(2026, 12, 26)
        assertEquals("I dag · Lør 26. dec", io.github.steffenbb.lanterntv.phone.calendar.dayHeading(today, today, "da"))
        assertEquals("Tomorrow · Sun 27 Dec", io.github.steffenbb.lanterntv.phone.calendar.dayHeading(today.plusDays(1), today, "en"))
        assertEquals("Tirs 29. dec", io.github.steffenbb.lanterntv.phone.calendar.dayHeading(today.plusDays(3), today, "da"))
        val entry = io.github.steffenbb.lanterntv.api.model.CalendarEntry(card = Card("s", CardKind.SERIES, "S"), date = "2026-12-24")
        val days = listOf(
            io.github.steffenbb.lanterntv.core.calendar.AgendaDay(today.minusDays(2), listOf(entry, entry)),
            io.github.steffenbb.lanterntv.core.calendar.AgendaDay(today.plusDays(1), listOf(entry)),
        )
        // The first day's header and its two entries come before tomorrow's header
        assertEquals(3, io.github.steffenbb.lanterntv.core.calendar.CalendarAgenda.firstIndexFrom(days, today))
        assertEquals(0, io.github.steffenbb.lanterntv.core.calendar.CalendarAgenda.firstIndexFrom(days.drop(1), today))
    }

    @Test fun discoveryRouterSendsTargets() {
        val seen = mutableListOf<PhoneDiscoveryRouter.Target>()
        PhoneDiscoveryRouter.navigate = { seen += it }
        try {
            io.github.steffenbb.lanterntv.phone.NoOpNavigator.openBrand("network-213")
            io.github.steffenbb.lanterntv.phone.NoOpNavigator.openLists()
            io.github.steffenbb.lanterntv.phone.NoOpNavigator.openCalendar()
            assertEquals(
                listOf(PhoneDiscoveryRouter.Target.Brand("network-213"), PhoneDiscoveryRouter.Target.Lists, PhoneDiscoveryRouter.Target.Calendar),
                seen,
            )
        } finally {
            PhoneDiscoveryRouter.navigate = null
        }
    }
}
