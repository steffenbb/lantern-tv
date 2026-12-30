package io.github.steffenbb.lanterntv.core.net

import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.TitleDetail
import io.github.steffenbb.lanterntv.core.card
import io.github.steffenbb.lanterntv.core.nav.ActionRouter
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import io.github.steffenbb.lanterntv.core.nav.PlayKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ActionRouterTest {
    @Test
    fun actionsBecomeIntents() {
        assertEquals(NavIntent.OpenTitle("m1"), ActionRouter.route(card("m1")))
        assertEquals(NavIntent.OpenTitle("m1"), ActionRouter.route(card("m1").copy(action = Action.OpenDetail(""))))
        assertEquals(
            NavIntent.Play("episode-9", PlayKind.EPISODE, 120),
            ActionRouter.route(card("series-1", CardKind.SERIES).copy(action = Action.Play("episode-9", 120))),
        )
        assertEquals(NavIntent.Play("m1", PlayKind.MOVIE), ActionRouter.route(card("m1").copy(action = Action.Play("m1"))))
        assertEquals(NavIntent.OpenRow("top10", "movie"), ActionRouter.route(card("x").copy(action = Action.OpenRow("top10")), "movie"))
        assertEquals(NavIntent.OpenPerson("p1"), ActionRouter.route(card("x").copy(action = Action.OpenPerson("p1"))))
        assertEquals(NavIntent.OpenCatalog("movie", "Krimi"), ActionRouter.route(card("g").copy(action = Action.OpenCatalog("movie", "Krimi"))))
        assertEquals(NavIntent.OpenCatalog("tv", null), ActionRouter.route(card("g").copy(action = Action.OpenCatalog("tv", ""))))
    }

    @Test
    fun requestCardsOpenTheRequest() {
        assertEquals(NavIntent.OpenRequest("tv", "1399"), ActionRouter.route(card("request-tv-1399", CardKind.SERIES)))
        assertEquals(NavIntent.OpenRequest("movie", "603"), ActionRouter.route(card("request-movie-603")))
        assertEquals(
            NavIntent.OpenRequest("movie", "603"),
            ActionRouter.route(card("request-movie-603").copy(action = Action.OpenDetail("request-movie-603"))),
        )
        // Not a request id after all: the title page as before.
        assertEquals(NavIntent.OpenTitle("request-book-1"), ActionRouter.route(card("request-book-1")))
        assertEquals(NavIntent.OpenTitle("request-tv-"), ActionRouter.route(card("request-tv-")))
        assertEquals(NavIntent.OpenTitle("movie-603"), ActionRouter.route(card("movie-603")))
        assertNull(ActionRouter.request("series-tvdb-1"))
    }

    @Test
    fun titlePagePlay() {
        val series = TitleDetail(card("series-1", CardKind.SERIES), playContentId = "ep-3", resumeSeconds = 60)
        assertEquals(NavIntent.Play("ep-3", PlayKind.EPISODE, 60), ActionRouter.play(series))
        assertNull(ActionRouter.play(series.copy(inSilo = false)))
        assertEquals("movie", ActionRouter.playerItemType(CardKind.MOVIE))
        assertNull(ActionRouter.playerItemType(CardKind.PERSON))
    }
}
