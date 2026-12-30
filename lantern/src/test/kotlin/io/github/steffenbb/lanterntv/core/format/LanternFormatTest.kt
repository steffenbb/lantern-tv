package io.github.steffenbb.lanterntv.core.format

import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LanternFormatTest {
    @Test
    fun runtimeInDanishAndEnglish() {
        assertEquals("1 t 52 min", LanternFormat.runtime(112))
        assertEquals("45 min", LanternFormat.runtime(45))
        assertEquals("2 t", LanternFormat.runtime(120))
        assertEquals("1 h 52 min", LanternFormat.runtime(112, "en"))
    }

    @Test
    fun episodeCodes() {
        assertEquals("S2:E5", LanternFormat.episodeCode(2, 5))
        assertEquals("E5", LanternFormat.episodeCode(null, 5))
        assertNull(LanternFormat.episodeCode(2, null))
    }

    @Test
    fun timeLeft() {
        assertEquals("12 min tilbage", LanternFormat.timeLeft(12))
        assertEquals("1 t 5 min tilbage", LanternFormat.timeLeft(65))
        assertEquals("1 min tilbage", LanternFormat.timeLeft(0))
        assertEquals("12 min left", LanternFormat.timeLeft(12, "en"))
        assertEquals("12 min tilbage", LanternFormat.timeLeft(positionSeconds = 1_000.0, durationSeconds = 1_700.0))
        assertNull(LanternFormat.timeLeft(positionSeconds = 1_700.0, durationSeconds = 1_700.0))
    }

    @Test
    fun ageRatings() {
        assertEquals("Tilladt for alle", LanternFormat.ageRating("A"))
        assertEquals("Fra 11 år", LanternFormat.ageRating("11"))
        assertEquals("15+", LanternFormat.ageRating("15", "en"))
        assertEquals("PG-13", LanternFormat.ageRating("PG-13"))
        assertNull(LanternFormat.ageRating(" "))
    }

    @Test
    fun numbersAndCounts() {
        assertEquals("7,8", LanternFormat.score(7.84f))
        assertEquals("7.8", LanternFormat.score(7.84f, "en"))
        assertEquals("8", LanternFormat.score(8f))
        assertEquals("92 % match", LanternFormat.match(92))
        assertEquals("1 titel", LanternFormat.titleCount(1))
        assertEquals("48 titler", LanternFormat.titleCount(48))
        assertEquals("Sæson 2", LanternFormat.season(2))
    }

    @Test
    fun ageFiltersSayUpTo() {
        assertEquals("Op til 11 år", LanternFormat.ageUpTo("11"))
        assertEquals("Up to 11", LanternFormat.ageUpTo("11", "en"))
        assertEquals("Tilladt for alle", LanternFormat.ageUpTo("A"))
    }

    @Test
    fun cardDatesReadEveryIsoShape() {
        val cph = ZoneId.of("Europe/Copenhagen")
        assertEquals(LocalDate.of(2027, 1, 3), LanternFormat.parseDate("2027-01-03", cph))
        // 23:30 UTC is already the next day in Copenhagen.
        assertEquals(LocalDate.of(2027, 1, 4), LanternFormat.parseDate("2027-01-03T23:30:00Z", cph))
        assertEquals(LocalDate.of(2027, 1, 3), LanternFormat.parseDate("2027-01-03T21:00:00+01:00", cph))
        assertEquals(LocalDate.of(2027, 1, 3), LanternFormat.parseDate("2027-01-03T21:00:00", cph))
        assertNull(LanternFormat.parseDate("snart", cph))
        assertNull(LanternFormat.parseDate(null, cph))
    }

    @Test
    fun dayLabelsAndCountdowns() {
        val today = LocalDate.of(2026, 12, 31) // a Thursday
        assertEquals("I dag", LanternFormat.dayLabel(today, today))
        assertEquals("I morgen", LanternFormat.dayLabel(today.plusDays(1), today))
        assertEquals("I går", LanternFormat.dayLabel(today.minusDays(1), today))
        assertEquals("Today", LanternFormat.dayLabel(today, today, "en"))
        assertEquals("Tomorrow", LanternFormat.dayLabel(today.plusDays(1), today, "en"))

        assertEquals("I dag", LanternFormat.countdown(today, today))
        assertEquals("I morgen", LanternFormat.countdown(today.plusDays(1), today))
        assertEquals("om 3 dage", LanternFormat.countdown(today.plusDays(3), today))
        assertEquals("in 3 days", LanternFormat.countdown(today.plusDays(3), today, "en"))
        assertNull(LanternFormat.countdown(today.minusDays(1), today))

        assertEquals("I går", LanternFormat.ago(today.minusDays(1), today))
        assertEquals("for 4 dage siden", LanternFormat.ago(today.minusDays(4), today))
        assertEquals("4 days ago", LanternFormat.ago(today.minusDays(4), today, "en"))
        assertNull(LanternFormat.ago(today.plusDays(1), today))
    }

    @Test
    fun shortDates() {
        // 3 January 2025 was a Friday.
        assertEquals("Fre 3. jan", LanternFormat.shortDate(LocalDate.of(2025, 1, 3)))
        assertEquals("Fri 3 Jan", LanternFormat.shortDate(LocalDate.of(2025, 1, 3), "en"))
        assertEquals("Fre 3. jan", LanternFormat.dayLabel(LocalDate.of(2025, 1, 3), LocalDate.of(2024, 12, 20)))
    }
}
