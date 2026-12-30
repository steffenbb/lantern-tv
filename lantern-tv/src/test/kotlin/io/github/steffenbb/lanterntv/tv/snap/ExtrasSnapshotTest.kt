package io.github.steffenbb.lanterntv.tv.snap

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.CastMember
import io.github.steffenbb.lanterntv.api.model.CastPanel
import io.github.steffenbb.lanterntv.api.model.KnownTitle
import io.github.steffenbb.lanterntv.api.model.Person
import io.github.steffenbb.lanterntv.api.model.WrappedSlide
import io.github.steffenbb.lanterntv.api.model.Wrapup
import io.github.steffenbb.lanterntv.core.extras.Festive
import io.github.steffenbb.lanterntv.core.extras.Loadable
import io.github.steffenbb.lanterntv.core.extras.Screensaver
import io.github.steffenbb.lanterntv.core.extras.WrapupOffer
import io.github.steffenbb.lanterntv.core.extras.ui.SeasonalOverlay
import io.github.steffenbb.lanterntv.core.ui.PageUiState
import io.github.steffenbb.lanterntv.tv.common.LanternTvShell
import io.github.steffenbb.lanterntv.tv.common.RailDestination
import io.github.steffenbb.lanterntv.tv.extras.ScreensaverSlide
import io.github.steffenbb.lanterntv.tv.extras.TvCastPanelContent
import io.github.steffenbb.lanterntv.tv.extras.TvRecapPanelContent
import io.github.steffenbb.lanterntv.tv.extras.TvWrapupContent
import io.github.steffenbb.lanterntv.tv.extras.TvWrapupOfferCard
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackHandler
import io.github.steffenbb.lanterntv.tv.feedback.HygSidePanel
import io.github.steffenbb.lanterntv.tv.page.LanternTvPageContent
import io.github.steffenbb.lanterntv.tv.page.PageCallbacks
import io.github.steffenbb.lanterntv.tv.rows.TileActions
import org.junit.Rule
import org.junit.Test

/** Wave 4 on TV: the screensaver, Dit år, the recap and cast panels, Sæsonpynt and the Hjem card. */
class ExtrasSnapshotTest {
    @get:Rule
    val paparazzi = tvPaparazzi()

    private val wrapped = Wrapup(
        year = 2026,
        slides = listOf(
            WrappedSlide("total", "Dit år på Lantern", "41 film og 212 afsnit", "142"),
            WrappedSlide("top_movies", "Årets film", "Druk, Jagten, Retfærdighedens ryttere", cards = listOf(FakeData.druk, FakeData.jagten, FakeData.ryttere, FakeData.kongekabale)),
            WrappedSlide("friend", "Du og Mette", "I var enige 87 % af tiden (23 titler)", "87"),
        ),
    )

    @Test
    fun screensaver() = paparazzi.snapshot {
        TvSnapshot {
            ScreensaverSlide(FakeData.druk, Screensaver.move(0, calm = false), 0.4f, "21:30")
        }
    }

    @Test
    fun wrappedTotal() = paparazzi.snapshot {
        TvSnapshot { TvWrapupContent(2026, null, Loadable.Ready(wrapped), onOpen = {}, onRetry = {}) }
    }

    @Test
    fun wrappedTopFilms() = paparazzi.snapshot {
        TvSnapshot { TvWrapupContent(2026, null, Loadable.Ready(wrapped), onOpen = {}, onRetry = {}, startAt = 1) }
    }

    @Test
    fun monthPerson() = paparazzi.snapshot {
        val person = FakeData.people[1].copy(meta = listOf("3 titler"))
        val month = Wrapup(2026, 11, listOf(WrappedSlide("person", "Du så mest til", "Sidse Babett Knudsen", "3", listOf(person))))
        TvSnapshot { TvWrapupContent(2026, 11, Loadable.Ready(month), onOpen = {}, onRetry = {}) }
    }

    @Test
    fun castPanel() = paparazzi.snapshot {
        val panel = CastPanel(
            listOf(
                CastMember(Person("1", "Pilou Asbæk", "Kasper Juul", "fake://person/pilou")),
                CastMember(Person("20", "Sidse Babett Knudsen", "Birgitte Nyborg", "fake://person/sidse"), knownFrom = listOf(KnownTitle("s1", "Efter brylluppet", 2006), KnownTitle("s2", "Westworld", 2016, CardKind.SERIES))),
                CastMember(Person("30", "Lars Mikkelsen", "Troels Hartmann", "fake://person/lars"), guest = true, knownFrom = listOf(KnownTitle("s3", "Forbrydelsen", 2007, CardKind.SERIES))),
                CastMember(Person("40", "Birgitte Hjort Sørensen", "Katrine Fønsmark")),
            ),
        )
        TvSnapshot(focusKey = "cast:20") {
            HygSidePanel(onDismiss = {}, width = 440.dp) { TvCastPanelContent(Loadable.Ready(panel), FocusRequester(), onPerson = {}, onRetry = {}) }
        }
    }

    @Test
    fun recapBeforePlaying() = paparazzi.snapshot {
        val text = "Birgitte har samlet en skrøbelig regering, men Kasper og Katrine er havnet i hver sin lejr. " +
            "Partiet presser på for en hurtig aftale om finansloven, og Birgitte må vælge mellem sine idealer og flertallet. " +
            "Til sidst giver hun efter på et punkt, hun lovede vælgerne aldrig at røre."
        TvSnapshot(focusKey = "recap:play") {
            HygSidePanel(onDismiss = {}, width = 440.dp) {
                TvRecapPanelContent(Loadable.Ready(text), 2, 4, 26, FocusRequester(), onPlay = {}, onClose = {}, onRetry = {})
            }
        }
    }

    @Test
    fun christmasHomeWithTheOffer() = paparazzi.snapshot {
        val home = PageUiState("home", hero = listOf(FakeData.borgen), rows = listOf(FakeData.continueRow, FakeData.posterRow), loading = false)
        TvSnapshot(focusKey = "offer:open") {
            LanternTvShell(RailDestination.Home, {}, "Mette", {}, {}, {}) {
                LanternTvPageContent(home, TileActions.None, FeedbackHandler.None, PageCallbacks())
            }
            SeasonalOverlay(Festive.JUL, Modifier.fillMaxSize(), frozenAtMillis = 4_000)
            Box(Modifier.fillMaxSize()) { TvWrapupOfferCard(WrapupOffer(2026, null), onOpen = {}, onLater = {}) }
        }
    }

    @Test
    fun newYearSparks() = paparazzi.snapshot {
        TvSnapshot {
            ScreensaverSlide(FakeData.borgen, Screensaver.move(1, calm = true), 0f, "23:59")
            SeasonalOverlay(Festive.NYTAAR, Modifier.fillMaxSize(), frozenAtMillis = 900)
        }
    }
}

