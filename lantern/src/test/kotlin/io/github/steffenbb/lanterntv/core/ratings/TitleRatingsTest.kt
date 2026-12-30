package io.github.steffenbb.lanterntv.core.ratings

import io.github.steffenbb.lanterntv.api.model.ExternalRating
import io.github.steffenbb.lanterntv.api.model.Ratings
import io.github.steffenbb.lanterntv.core.ratings.TitleRatings.Badge
import io.github.steffenbb.lanterntv.core.ratings.TitleRatings.Kind
import kotlin.test.Test
import kotlin.test.assertEquals

class TitleRatingsTest {
    @Test
    fun `card ratings become chips in order, Danish numbers`() {
        val badges = TitleRatings.badges(Ratings(imdb = 7.8f, tmdb = 7.6f, rtCritics = 92, rtAudience = 55, trakt = 81))
        assertEquals(
            listOf(
                Badge(Kind.RT_FRESH, "92 %"),
                Badge(Kind.AUDIENCE_SPILLED, "55 %"),
                Badge(Kind.IMDB, "7,8"),
                Badge(Kind.TRAKT, "81 %"),
            ),
            badges,
        )
    }

    @Test
    fun `English numbers, TMDB when there is no IMDb, rotten under 60`() {
        assertEquals(
            listOf(Badge(Kind.RT_ROTTEN, "59%"), Badge(Kind.TMDB, "6.5")),
            TitleRatings.badges(Ratings(tmdb = 6.5f, rtCritics = 59), lang = "en"),
        )
        assertEquals(emptyList(), TitleRatings.badges(null))
        assertEquals(emptyList(), TitleRatings.badges(Ratings(friends = 8f, mine = 9)))
    }

    @Test
    fun `the page's full list wins, its state is kept and unknown sources are skipped`() {
        val external = listOf(
            ExternalRating("rt_critics", 61f, state = "rotten"),
            ExternalRating("rt_audience", 70f),
            ExternalRating("imdb", 8.04f, votes = 900),
            ExternalRating("metacritic", 74f),
            ExternalRating("tmdb", 7f),
        )
        assertEquals(
            listOf(Badge(Kind.RT_ROTTEN, "61 %"), Badge(Kind.AUDIENCE_UPRIGHT, "70 %"), Badge(Kind.IMDB, "8", 900)),
            TitleRatings.badges(Ratings(rtCritics = 10), external),
        )
    }

    @Test
    fun `meta line parts`() {
        assertEquals(listOf("🍅 92 %", "IMDb 7,8"), TitleRatings.metaParts(Ratings(imdb = 7.8f, rtCritics = 92, rtAudience = 40)))
        assertEquals(listOf("🍿 40%", "TMDB 7.5"), TitleRatings.metaParts(Ratings(tmdb = 7.5f, rtAudience = 40), "en"))
        assertEquals(emptyList(), TitleRatings.metaParts(Ratings(friends = 8f)))
        assertEquals(emptyList(), TitleRatings.metaParts(null))
    }
}
