package io.github.steffenbb.lanterntv.api.model

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class PageJsonTest {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun `page survives a round trip`() {
        val page = Page(
            id = "home",
            rows = listOf(
                Row(
                    id = "th:because:2",
                    kind = "because",
                    style = Style.BECAUSE,
                    title = "Fordi du så Borgen",
                    items = listOf(Card(id = "series-tvdb-433637", kind = CardKind.SERIES, title = "Forbrydelsen")),
                ),
            ),
        )
        assertEquals(page, json.decodeFromString<Page>(json.encodeToString(page)))
    }

    @Test
    fun `unknown fields from a newer server are ignored`() {
        val text = """{"id":"home","rows":[],"brandNewField":{"x":1}}"""
        assertEquals("home", json.decodeFromString<Page>(text).id)
    }

    @Test
    fun `styles and actions use their wire names`() {
        val card = Card(id = "movie-tmdb-1", kind = CardKind.MOVIE, title = "X", action = Action.Play("movie-tmdb-1", 60))
        val text = json.encodeToString(card)
        assert("\"type\":\"play\"" in text) { text }
        assertIs<Action.Play>(json.decodeFromString<Card>(text).action)
        assertEquals("\"top10\"", json.encodeToString(Style.TOP10))
    }

    @Test
    fun `an empty filter is empty`() {
        assert(Filter().isEmpty)
        assert(!Filter(watched = Watched.UNWATCHED).isEmpty)
    }
}
