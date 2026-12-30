package io.github.steffenbb.lanterntv.core.extras

import io.github.steffenbb.lanterntv.api.model.Artwork
import io.github.steffenbb.lanterntv.api.model.CastMember
import io.github.steffenbb.lanterntv.api.model.KnownTitle
import io.github.steffenbb.lanterntv.api.model.Person
import io.github.steffenbb.lanterntv.api.model.RecapPoint
import io.github.steffenbb.lanterntv.api.model.WrappedSlide
import io.github.steffenbb.lanterntv.core.FakeProfile
import io.github.steffenbb.lanterntv.core.MockApi
import io.github.steffenbb.lanterntv.core.card
import io.github.steffenbb.lanterntv.core.data.MemoryStore
import io.github.steffenbb.lanterntv.core.json
import io.github.steffenbb.lanterntv.core.net.LanternResult
import io.github.steffenbb.lanterntv.core.net.getOrNull
import io.github.steffenbb.lanterntv.api.model.CardKind
import kotlinx.coroutines.test.runTest
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExtrasLogicTest {
    // Sæsonpynt -------------------------------------------------------------

    @Test
    fun seasonalWindows() {
        fun at(y: Int, m: Int, d: Int) = SeasonalLook.at(LocalDate.of(y, m, d))
        assertEquals(Festive.JUL, at(2026, 12, 1))
        assertEquals(Festive.JUL, at(2026, 12, 26))
        assertNull(at(2026, 12, 27))
        assertEquals(Festive.NYTAAR, at(2026, 12, 28))
        assertEquals(Festive.NYTAAR, at(2026, 12, 31))
        assertEquals(Festive.NYTAAR, at(2027, 1, 2))
        assertNull(at(2027, 1, 3))
        assertNull(at(2026, 11, 30))
        assertEquals(Festive.HALLOWEEN, at(2026, 10, 25))
        assertEquals(Festive.HALLOWEEN, at(2026, 10, 31))
        assertNull(at(2026, 10, 24))
        assertNull(at(2026, 11, 1))
        assertEquals(Festive.SANKTHANS, at(2026, 6, 23))
        assertNull(at(2026, 6, 25))
        // Easter 2027 is 28 March: Palm Sunday 21 March to 2nd Easter Day 29 March
        assertEquals(LocalDate.of(2027, 3, 28), SeasonalLook.easterSunday(2027))
        assertEquals(LocalDate.of(2026, 4, 5), SeasonalLook.easterSunday(2026))
        assertEquals(LocalDate.of(2025, 4, 20), SeasonalLook.easterSunday(2025))
        assertEquals(Festive.PAASKE, at(2027, 3, 21))
        assertEquals(Festive.PAASKE, at(2027, 3, 29))
        assertNull(at(2027, 3, 30))
        assertNull(at(2027, 3, 20))
        // Fastelavn 2027: 7 February (49 days before Easter); the week up to it and its Monday
        assertEquals(Festive.FASTELAVN, at(2027, 2, 7))
        assertEquals(Festive.FASTELAVN, at(2027, 2, 1))
        assertEquals(Festive.FASTELAVN, at(2027, 2, 8))
        assertNull(at(2027, 2, 9))
        assertNull(at(2027, 1, 31))
        assertNull(at(2026, 8, 1))
    }

    @Test
    fun seasonalIsOffInCalmModeOnLowRamAndBySetting() {
        val christmas = LocalDate.of(2026, 12, 24)
        assertEquals(Festive.JUL, SeasonalLook.showing(christmas, setting = true, calm = false, lowRam = false))
        assertNull(SeasonalLook.showing(christmas, setting = false, calm = false, lowRam = false))
        assertNull(SeasonalLook.showing(christmas, setting = true, calm = true, lowRam = false))
        assertNull(SeasonalLook.showing(christmas, setting = true, calm = false, lowRam = true))
    }

    @Test
    fun seasonalSettingIsRemembered() {
        val store = MemoryStore()
        val prefs = ExtrasPreferences(store)
        assertTrue(prefs.seasonal.value)
        prefs.setSeasonal(false)
        assertFalse(ExtrasPreferences(store).seasonal.value)
        assertEquals(IdleMode.DEFAULT_MINUTES, prefs.idleMinutes.value)
        prefs.setIdleMinutes(0)
        assertEquals(0, ExtrasPreferences(store).idleMinutes.value)
        assertFalse(prefs.familyScreensaver.value)
        prefs.setFamilyScreensaver(true)
        assertTrue(ExtrasPreferences(store).familyScreensaver.value)
        prefs.dismissOffer("wrapped:2026")
        assertTrue(prefs.dismissedOffer("wrapped:2026"))
        assertFalse(prefs.dismissedOffer("month:2027-01"))
    }

    // "Ser du stadig med?" ------------------------------------------------------

    @Test
    fun stillWatchingAsksAfterThreeAutoplaysAndTwoAtNight() {
        val evening = LocalTime.of(21, 0)
        val late = LocalTime.of(23, 15)
        val small = LocalTime.of(2, 0)
        assertEquals(3, NightPassOut.threshold(3, evening))
        assertEquals(2, NightPassOut.threshold(3, late))
        assertEquals(2, NightPassOut.threshold(3, small))
        assertEquals(3, NightPassOut.threshold(3, LocalTime.of(5, 0)))
        assertEquals(1, NightPassOut.threshold(1, late))
        assertEquals(0, NightPassOut.threshold(0, late)) // off stays off
        assertFalse(NightPassOut.asks(3, 2, evening))
        assertTrue(NightPassOut.asks(3, 3, evening))
        assertTrue(NightPassOut.asks(3, 2, late))
        assertFalse(NightPassOut.asks(3, 1, late))
        assertFalse(NightPassOut.asks(0, 9, late))
    }

    // Wrapped and the month ---------------------------------------------------------

    @Test
    fun hjemOffersWrappedInEarlyJanuaryAndTheMonthOnTheFirstDays() {
        assertEquals(WrapupOffer(2026, null), WrapupOffer.at(LocalDate.of(2027, 1, 1)))
        assertEquals(WrapupOffer(2026, null), WrapupOffer.at(LocalDate.of(2027, 1, 14)))
        assertNull(WrapupOffer.at(LocalDate.of(2027, 1, 15)))
        assertEquals(WrapupOffer(2026, 11), WrapupOffer.at(LocalDate.of(2026, 12, 1)))
        assertEquals(WrapupOffer(2026, 11), WrapupOffer.at(LocalDate.of(2026, 12, 5)))
        assertNull(WrapupOffer.at(LocalDate.of(2026, 12, 6)))
        assertEquals(WrapupOffer(2027, 1), WrapupOffer.at(LocalDate.of(2027, 2, 3)))
        assertEquals("wrapped:2026", WrapupOffer(2026, null).key)
        assertEquals("month:2026-03", WrapupOffer(2026, 3).key)
        assertEquals(WrapupOffer(2026, 12), WrapupOffer.lastMonth(LocalDate.of(2027, 1, 20)))
        assertEquals(2026, WrapupOffer.wrappedYear(LocalDate.of(2027, 1, 20)))
        assertEquals(2026, WrapupOffer.wrappedYear(LocalDate.of(2026, 12, 27)))
    }

    @Test
    fun slidesKeepTheTotalFirstAndDropEmptyOnes() {
        val slides = listOf(
            WrappedSlide("genres", "Dine genrer", text = "Drama"),
            WrappedSlide("total", "Dit år", value = "142"),
            WrappedSlide("binge", "Største binge"),
            WrappedSlide("weekday", "Din yndlingsdag", text = "fredag", value = "31"),
            WrappedSlide("genres", "Igen", text = "Krimi"),
            WrappedSlide("top_movies", "Årets film", cards = listOf(card("m1"))),
        )
        val shown = WrapupSlides.prepare(slides)
        assertEquals(listOf("total", "genres", "weekday", "top_movies"), shown.map { it.kind })
        assertEquals("Drama", shown[1].text)
        assertEquals("142", WrapupSlides.bigNumber(shown[0]))
        assertEquals("31", WrapupSlides.bigNumber(shown[2]))
        assertNull(WrapupSlides.bigNumber(WrappedSlide("first", "Det første", text = "Dune", value = "2026-01-02")))
        assertEquals(0, WrapupSlides.move(0, -1, 4))
        assertEquals(3, WrapupSlides.move(3, 1, 4))
        assertEquals(2, WrapupSlides.move(1, 1, 4))
        assertEquals(0, WrapupSlides.move(0, 1, 0))
    }

    // "Hvad skete der sidst?" ----------------------------------------------------------

    @Test
    fun recapIsOfferedAfterMoreThanTwoWeeksAndNeverPastWhereYouAre() {
        val now = Instant.parse("2026-12-27T20:00:00Z")
        val old = RecapPoint(2, 4, "2026-12-01T20:00:00+00:00")
        val recent = RecapPoint(2, 4, "2026-12-20T20:00:00+00:00")
        assertEquals(26, RecapGate.daysSince(old, now))
        assertTrue(RecapGate.offerBeforePlay(old, now))
        assertFalse(RecapGate.offerBeforePlay(recent, now))
        assertFalse(RecapGate.offerBeforePlay(RecapPoint(), now))
        assertFalse(RecapGate.offerBeforePlay(RecapPoint(2, 4, "not a date"), now))
        assertEquals(2 to 4, RecapGate.range(old))
        assertEquals(2 to 4, RecapGate.range(old, season = 2))
        assertEquals(1 to 10, RecapGate.range(old, season = 1, watchedInSeason = 10))
        assertNull(RecapGate.range(old, season = 3))
        assertNull(RecapGate.range(old, season = 1, watchedInSeason = 0))
        assertNull(RecapGate.range(RecapPoint()))
    }

    @Test
    fun recapsAreAskedOncePerEpisode() = runTest {
        var asked = 0
        val mock = MockApi { request ->
            asked++
            assertEquals("/v1/titles/series-1/recap", request.url.encodedPath)
            assertEquals("4", request.url.parameters["upto"])
            json("""{"text":"De fandt skatten."}""")
        }
        val repo = ExtrasRepository(mock.api, FakeProfile().tracker)
        assertEquals("De fandt skatten.", repo.recap("series-1", 2, 4).getOrNull())
        assertEquals("De fandt skatten.", repo.recap("series-1", 2, 4).getOrNull())
        assertEquals("De fandt skatten.", repo.cachedRecap("series-1", 2, 4))
        assertEquals(1, asked)
    }

    @Test
    fun aMissingRecapIsNullAndAskedOnce() = runTest {
        var asked = 0
        val mock = MockApi {
            asked++
            json("""{"text":null}""")
        }
        val profile = FakeProfile()
        val repo = ExtrasRepository(mock.api, profile.tracker)
        assertEquals(LanternResult.Ok(null), repo.recap("series-1", 1, 2))
        assertEquals(LanternResult.Ok(null), repo.recap("series-1", 1, 2))
        assertEquals(1, asked)
        profile.key = "server|acc|p2"
        repo.recap("series-1", 1, 2)
        assertEquals(2, asked)
    }

    @Test
    fun castPanelAndWrapupRoutes() = runTest {
        val mock = MockApi { request ->
            when (request.url.encodedPath) {
                "/v1/titles/series-1/cast" -> {
                    assertEquals("episode-5", request.url.parameters["episode"])
                    json("""{"people":[{"person":{"id":"20","name":"Sidse"},"knownFrom":[{"id":"s2","title":"Borgen","year":2022,"kind":"series"}]}]}""")
                }
                "/v1/wrapup" -> {
                    assertEquals("11", request.url.parameters["month"])
                    json("""{"year":2026,"month":11,"slides":[{"kind":"total","title":"Din måned","value":"14"}]}""")
                }
                "/v1/screensaver" -> {
                    assertEquals("1", request.url.parameters["family"])
                    json("""{"items":[]}""")
                }
                else -> json("""{"season":2,"episode":4,"lastWatched":"2026-12-01T20:00:00Z"}""")
            }
        }
        val repo = ExtrasRepository(mock.api, FakeProfile().tracker)
        val panel = repo.cast("series-1", "episode-5").getOrNull()!!
        assertEquals("Borgen", panel.people.single().knownFrom.single().title)
        assertEquals(14.toString(), repo.wrapup(2026, 11).getOrNull()!!.slides.single().value)
        assertEquals(0, repo.screensaver(true).getOrNull()!!.items.size)
        assertEquals(4, repo.recapPoint("series-1").getOrNull()!!.episode)
    }

    // "Hvor kender jeg hende fra?" ----------------------------------------------------------

    @Test
    fun knownFromLines() {
        val borgen = KnownTitle("s1", "Borgen", 2022, CardKind.SERIES)
        val killing = KnownTitle("s2", "Forbrydelsen", 2007, CardKind.SERIES)
        val film = KnownTitle("m1", "Jagten", null)
        assertEquals("Borgen (2022)", KnownFromText.titles(listOf(borgen)))
        assertEquals("Borgen (2022) og Forbrydelsen (2007)", KnownFromText.titles(listOf(borgen, killing)))
        assertEquals("Borgen (2022), Forbrydelsen (2007) and Jagten", KnownFromText.titles(listOf(borgen, killing, film), "and", most = 3))
        assertNull(KnownFromText.titles(emptyList()))
        val people = listOf(
            CastMember(Person("1", "A")),
            CastMember(Person("2", "B"), knownFrom = listOf(borgen)),
            CastMember(Person("3", "C")),
            CastMember(Person("4", "D"), guest = true, knownFrom = listOf(film)),
        )
        assertEquals(listOf("B", "D", "A", "C"), KnownFromText.ordered(people).map { it.person.name })
    }

    // The screensaver -----------------------------------------------------------------------

    @Test
    fun screensaverSlidesAreUnseenWellMatchedAndFamilyFriendlyWhenAsked() {
        fun c(id: String, match: Int?, rating: String?, backdrop: String? = "b", badges: List<String> = emptyList()) =
            card(id).copy(match = match, ageRating = rating, artwork = Artwork(backdrop = backdrop), badges = badges)
        val cards = listOf(
            c("a", 94, "A"),
            c("b", 60, "7"),
            c("c", 88, "15"),
            c("d", 90, "11", backdrop = null),
            c("e", 91, "PG", badges = listOf("watched")),
            c("f", null, null),
            c("a", 94, "A"),
            card("p", CardKind.PERSON).copy(artwork = Artwork(backdrop = "b")),
        )
        assertEquals(listOf("a", "c", "f"), Screensaver.slides(cards).map { it.id })
        assertEquals(listOf("a"), Screensaver.slides(cards, family = true).map { it.id })
        assertTrue(Screensaver.familyFriendly("tv-pg"))
        assertTrue(Screensaver.familyFriendly("11"))
        assertFalse(Screensaver.familyFriendly("15"))
        assertFalse(Screensaver.familyFriendly(null))
    }

    @Test
    fun kenBurnsMovesSlowlyExceptInCalmMode() {
        assertEquals(KenBurns.STILL, Screensaver.move(3, calm = true))
        val first = Screensaver.move(0, calm = false)
        val second = Screensaver.move(1, calm = false)
        assertTrue(first.toScale > first.fromScale)
        assertTrue(second.toScale < second.fromScale)
        assertEquals(1.06f, first.scale(0.5f), 0.0001f)
        assertTrue(first.scale(1f) <= 1.12f)
    }

    @Test
    fun idleModeStartsAfterTheChosenMinutesUnlessTheSystemsIsOurs() {
        assertFalse(IdleMode.shouldStart(9 * 60_000L, 10, systemDreamIsOurs = false))
        assertTrue(IdleMode.shouldStart(10 * 60_000L, 10, systemDreamIsOurs = false))
        assertFalse(IdleMode.shouldStart(60 * 60_000L, 10, systemDreamIsOurs = true))
        assertFalse(IdleMode.shouldStart(60 * 60_000L, 0, systemDreamIsOurs = false))
        assertEquals(15, IdleMode.next(10))
        assertEquals(0, IdleMode.next(30))
        assertEquals(5, IdleMode.next(7))
    }
}
