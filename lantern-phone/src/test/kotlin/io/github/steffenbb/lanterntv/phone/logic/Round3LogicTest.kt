package io.github.steffenbb.lanterntv.phone.logic

import io.github.steffenbb.lanterntv.core.nav.NavIntent
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.ui.PageUiState
import io.github.steffenbb.lanterntv.phone.FakeData3
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class Round3LogicTest {
    @Test
    fun theNewPageKeepsTheServersOrderAndKnowsEverySection() {
        val parts = NewAndComingLogic.pageParts(FakeData3.newPage)
        assertEquals(listOf("new_episodes", "upcoming", "new_seasons", "people_new", "new_for_you", "requests"), parts.map { it.row.id })
        assertEquals(
            listOf(
                NewAndComingLogic.Section.NEW_EPISODES, NewAndComingLogic.Section.COMING, NewAndComingLogic.Section.NEW_SEASONS,
                NewAndComingLogic.Section.PEOPLE, NewAndComingLogic.Section.FOR_YOU, NewAndComingLogic.Section.REQUESTS,
            ),
            parts.map { it.section },
        )
        assertEquals(5, NewAndComingLogic.pageParts(FakeData3.newPage, hiddenRows = listOf("requests")).size)
    }

    @Test
    fun theHomeFallbackOnlyWhenTheNewPageFailedWithNothing() {
        assertFalse(NewAndComingLogic.useFallback(PageUiState("new")))
        assertFalse(NewAndComingLogic.useFallback(FakeData3.newPage.copy(failure = ApiFailure.Network())))
        assertTrue(NewAndComingLogic.useFallback(PageUiState("new", loading = false, failure = ApiFailure.Network())))
    }

    @Test
    fun cardDatesAndRequestStates() {
        val episode = FakeData3.upcoming.items[0]
        assertEquals(LocalDate.of(2026, 12, 26), ComingDate.of(episode, ZoneId.of("Europe/Copenhagen")))
        assertEquals("I morgen", ComingDate.dayChip(ComingDate.of(episode, ZoneId.of("UTC"))!!, LocalDate.of(2026, 12, 25)))
        assertEquals(listOf("S2:E1", "Ny sæson"), ComingDate.otherMeta(episode))
        assertTrue(NewAndComingLogic.requestReady("Klar"))
        assertFalse(NewAndComingLogic.requestReady("Venter"))
    }

    @Test
    fun requestCardsOpenTheRequestEvenFromPlay() {
        val request = FakeData3.requests.items[2]
        assertEquals(NavIntent.OpenRequest("tv", "129552"), CardPlay.intent(request))
    }
}
