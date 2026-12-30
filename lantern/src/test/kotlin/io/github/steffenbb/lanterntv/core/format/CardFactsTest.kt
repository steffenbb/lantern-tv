package io.github.steffenbb.lanterntv.core.format

import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CardFactsTest {
    private val today = LocalDate.of(2026, 12, 25)

    @Test
    fun `seasons from the field replace the meta's own words, age comes out for the box`() {
        val card = Card("s", CardKind.SERIES, "Borgen", year = 2010, meta = listOf("4 sæsoner", "Fra 11 år", "DR1"), seasons = 4, ageRating = "11")
        assertEquals(listOf("2010", "4 sæsoner", "DR1"), CardFacts.line(card))
        assertEquals("11", CardFacts.ageBox(card))
        assertEquals(listOf("2010", "4 seasons", "DR1"), CardFacts.line(card, "en"))
    }

    @Test
    fun `an older server's meta is kept as it is`() {
        val card = Card("m", CardKind.MOVIE, "Druk", year = 2020, meta = listOf("1 t 57 min", "Fra 15 år"))
        assertEquals(listOf("2020", "1 t 57 min", "Fra 15 år"), CardFacts.line(card))
        assertNull(CardFacts.ageBox(card))
    }

    @Test
    fun `new episodes, singular and plural`() {
        assertEquals("3 nye afsnit", CardFacts.newEpisodes(3))
        assertEquals("1 nyt afsnit", CardFacts.newEpisodes(1))
        assertEquals("2 new episodes", CardFacts.newEpisodes(2, "en"))
        assertNull(CardFacts.newEpisodes(0))
        assertNull(CardFacts.newEpisodes(null))
    }

    @Test
    fun `added recently, not a year ago`() {
        val card = Card("m", CardKind.MOVIE, "Druk", addedAt = "2026-12-22T10:00:00Z")
        assertEquals("Tilføjet for 3 dage siden", CardFacts.added(card, today))
        assertEquals("Added 3 days ago", CardFacts.added(card, today, "en"))
        assertEquals("Tilføjet i går", CardFacts.added(card.copy(addedAt = "2026-12-24"), today))
        assertNull(CardFacts.added(card.copy(addedAt = "2025-12-24"), today))
        assertNull(CardFacts.added(card.copy(addedAt = null), today))
    }

    @Test
    fun `episode counts and air dates`() {
        assertEquals("10 afsnit", CardFacts.episodes(10))
        assertEquals("1 episode", CardFacts.episodes(1, "en"))
        assertEquals("3. mar. 2010", CardFacts.airDate("2010-03-03", today))
        assertEquals("1. dec.", CardFacts.airDate("2026-12-01", today))
        assertEquals("3 Mar 2010", CardFacts.airDate("2010-03-03", today, "en"))
        assertNull(CardFacts.airDate(null, today))
    }

    @Test
    fun `continue line names the episode`() {
        val card = Card("e", CardKind.EPISODE, "Borgen", meta = listOf("S2:E5", "12 min tilbage"), episodeTitle = "Over stregen")
        assertEquals("S2:E5 · Over stregen · 12 min tilbage", CardFacts.continueLine(card))
        assertEquals("S2:E5 · 12 min tilbage", CardFacts.continueLine(card.copy(episodeTitle = null)))
    }
}

class PersonFactsTest {
    @Test
    fun `a department becomes what the person is`() {
        assertEquals("Skuespiller", PersonFacts.role("Acting"))
        assertEquals("Instruktør", PersonFacts.role("Directing"))
        assertEquals("Skuespiller", PersonFacts.role("skuespil"))
        assertEquals("Actor", PersonFacts.role("Acting", "en"))
        assertNull(PersonFacts.role("Visual Effects"))
        assertNull(PersonFacts.role(null))
    }
}
