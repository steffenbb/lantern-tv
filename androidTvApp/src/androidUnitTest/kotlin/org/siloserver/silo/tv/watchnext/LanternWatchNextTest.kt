package org.siloserver.silo.tv.watchnext

import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.Artwork
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Hero
import io.github.steffenbb.lanterntv.api.model.Page
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.siloserver.silo.common.i18n.UiText
import org.siloserver.silo.tv.ui.navigation.LanternTvExtrasRoutes

class LanternWatchNextTest {
    private fun field(
        id: String,
        group: String,
        type: Int = WatchNextProgramMapper.WATCH_NEXT_TYPE_NEXT,
        at: Long? = null,
        intent: String = "silo://item/$id",
        title: String = group,
    ) = WatchNextProgramFields(
        externalId = "row:$id",
        title = UiText.Raw(title),
        watchNextType = type,
        programType = WatchNextProgramMapper.PROGRAM_TYPE_TV_EPISODE,
        posterArtUri = "https://img/$id",
        posterArtAspectRatio = WatchNextProgramMapper.ASPECT_RATIO_16_9,
        lastEngagementTimeMs = at,
        intentUri = intent,
        groupKey = group,
        groupTitle = title,
    )

    @Test
    fun oneCardPerSeriesUnderWayFirst() {
        val fields = listOf(
            field("e5", "borgen", at = 50),
            field("e4", "borgen", type = WatchNextProgramMapper.WATCH_NEXT_TYPE_CONTINUE, at = 10, intent = "silo://play/e4?type=episode"),
            field("m1", "m1", type = WatchNextProgramMapper.WATCH_NEXT_TYPE_CONTINUE, at = 30),
            field("k2", "killing", at = 20),
            field("k3", "killing", at = 40),
        )
        val kept = WatchNextSelection.onePerSeries(fields)
        assertEquals(listOf("row:e4", "row:m1", "row:k3"), kept.map { it.externalId })
    }

    @Test
    fun nextUpOpensTheLanternTitlePageAndPlayLinksStay() {
        val next = WatchNextSelection.withLanternLink(field("e5", "series-tvdb-9"))
        assertEquals("silo://lantern/title/series-tvdb-9", next.intentUri)
        val play = field("e4", "series-tvdb-9", intent = "silo://play/e4?type=episode")
        assertEquals(play, WatchNextSelection.withLanternLink(play))
        assertEquals("a%20b%2Fc", WatchNextSelection.encode("a b/c"))
    }

    @Test
    fun newEpisodesOfCaughtUpSeriesJoinAtMostFiveAndNeverTwice() {
        val card = { id: String, title: String ->
            Card(
                id = id, kind = CardKind.EPISODE, title = title, episodeTitle = "Afsnit",
                artwork = Artwork(still = "https://img/$id"), action = Action.Play("ep-$id"), date = "2026-12-20",
            )
        }
        val page = Page(
            id = "new",
            rows = listOf(
                Row(id = "new_episodes", kind = "new_episodes", style = Style.LANDSCAPE, title = "Nye afsnit",
                    items = listOf(card("a", "Borgen"), card("b", "Severance"), card("c", "Severance"))),
                Row(id = "upcoming", kind = "upcoming", style = Style.COMING, title = "Kommer", items = listOf(card("z", "Z"))),
            ),
        )
        val cards = WatchNextSelection.newEpisodeCards(page)
        assertEquals(listOf("a", "b", "c"), cards.map { it.id })
        val fresh = cards.mapNotNull(WatchNextSelection::newField)
        val first = fresh.first()
        assertEquals(WatchNextSelection.WATCH_NEXT_TYPE_NEW, first.watchNextType)
        assertEquals("silo://play/ep-a?type=episode", first.intentUri)
        assertTrue((first.lastEngagementTimeMs ?: 0) > 0)
        val base = listOf(field("e5", "borgen", title = "Borgen"))
        val dupById = card("e5", "Borgen")
        val movieCard = Card(
            id = "m-1", kind = CardKind.MOVIE, title = "Borgen",
            artwork = Artwork(poster = "https://img/m-1"), action = Action.Play("mov-1"), date = "2026-12-21",
        )
        val movieField = WatchNextSelection.newField(movieCard)!!
        assertEquals("silo://play/mov-1?type=movie", movieField.intentUri)
        val all = WatchNextSelection.withNew(base, listOfNotNull(WatchNextSelection.newField(dupById)) + fresh + movieField)
        assertEquals(listOf("row:e5", "lantern_new:a", "lantern_new:b", "lantern_new:c", "lantern_new:m-1"), all.map { it.externalId })
        val many = (1..9).map { card("n$it", "Serie $it") }.mapNotNull(WatchNextSelection::newField)
        assertEquals(WatchNextSelection.MAX_NEW, WatchNextSelection.withNew(emptyList(), many).size)
        assertNull(WatchNextSelection.newField(Card(id = "x", kind = CardKind.EPISODE, title = "No art")))
    }

    @Test
    fun forYouFeedsTheChannel() {
        val movie = Card(id = "m", kind = CardKind.MOVIE, title = "M")
        val person = Card(id = "p", kind = CardKind.PERSON, title = "P")
        val withRow = Page(id = "home", rows = listOf(Row(id = "foryou", kind = "foryou", style = Style.POSTER, title = "Til dig", items = listOf(movie, person))))
        assertEquals(listOf("m"), WatchNextSelection.forYou(withRow).map { it.id })
        val heroOnly = Page(id = "home", hero = Hero(listOf(movie)))
        assertEquals(listOf("m"), WatchNextSelection.forYou(heroOnly).map { it.id })
    }

    @Test
    fun lanternLinksOpenTheirRoutes() {
        assertEquals("lantern_title/series-tvdb-9", LanternTvExtrasRoutes.forLink("lantern", listOf("title", "series-tvdb-9")))
        assertEquals("lantern_wrapup/2026?month=11", LanternTvExtrasRoutes.forLink("lantern", listOf("wrapup", "2026", "11")))
        assertEquals("lantern_wrapup/2026", LanternTvExtrasRoutes.forLink("lantern", listOf("wrapup", "2026")))
        assertNull(LanternTvExtrasRoutes.forLink("lantern", listOf("home")))
        assertNull(LanternTvExtrasRoutes.forLink("item", listOf("title", "x")))
    }
}
