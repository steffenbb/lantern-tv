package io.github.steffenbb.lanterntv.phone

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import app.cash.paparazzi.Paparazzi
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.CastMember
import io.github.steffenbb.lanterntv.api.model.CastPanel
import io.github.steffenbb.lanterntv.api.model.KnownTitle
import io.github.steffenbb.lanterntv.api.model.Person
import io.github.steffenbb.lanterntv.api.model.WrappedSlide
import io.github.steffenbb.lanterntv.api.model.Wrapup
import io.github.steffenbb.lanterntv.core.extras.Festive
import io.github.steffenbb.lanterntv.core.extras.Loadable
import io.github.steffenbb.lanterntv.core.extras.WrapupOffer
import io.github.steffenbb.lanterntv.core.extras.ui.SeasonalOverlay
import io.github.steffenbb.lanterntv.phone.extras.PhoneCastSheetContent
import io.github.steffenbb.lanterntv.phone.extras.PhoneRecapSheetContent
import io.github.steffenbb.lanterntv.phone.extras.PhoneWrapupContent
import io.github.steffenbb.lanterntv.phone.extras.PhoneWrapupOfferContent
import io.github.steffenbb.lanterntv.phone.ui.HygSheet
import io.github.steffenbb.lanterntv.phone.rows.RowActions

/** Wave 4 on the phone: Dit år's stories, the recap and cast sheets, the Hjem offer with Sæsonpynt. */
class PhoneExtrasSnapshots {
    @get:org.junit.Rule
    val paparazzi = Paparazzi(deviceConfig = Phone, maxPercentDifference = 0.1)

    private val wrapped = Wrapup(
        year = 2026,
        slides = listOf(
            WrappedSlide("total", "Dit år på Lantern", "41 film og 212 afsnit", "142"),
            WrappedSlide("top_movies", "Årets film", "Druk, Jagten og Retfærdighedens ryttere", cards = listOf(FakeData.druk, FakeData.jagten, FakeData.ryttere)),
            WrappedSlide("friend", "Du og Mette", "I var enige 87 % af tiden (23 titler)", "87"),
        ),
    )

    @org.junit.Test
    fun wrapped_story_total() = paparazzi.snapshot {
        Frame { PhoneWrapupContent(2026, null, Loadable.Ready(wrapped), onOpen = {}, onClose = {}, onRetry = {}) }
    }

    @org.junit.Test
    fun wrapped_story_films() = paparazzi.snapshot {
        Frame { PhoneWrapupContent(2026, null, Loadable.Ready(wrapped), onOpen = {}, onClose = {}, onRetry = {}, startAt = 1) }
    }

    @org.junit.Test
    fun recap_sheet_before_playing() = paparazzi.snapshot {
        val text = "Birgitte har samlet en skrøbelig regering, men Kasper og Katrine er havnet i hver sin lejr. " +
            "Partiet presser på for en hurtig aftale om finansloven, og Birgitte må vælge mellem sine idealer og flertallet."
        Frame { HygSheet(onDismiss = {}) { PhoneRecapSheetContent(Loadable.Ready(text), 2, 4, 26, onPlay = {}, onClose = {}, onRetry = {}) } }
    }

    @org.junit.Test
    fun cast_sheet() = paparazzi.snapshot {
        val panel = CastPanel(
            listOf(
                CastMember(Person("1", "Pilou Asbæk", "Kasper Juul")),
                CastMember(Person("20", "Sidse Babett Knudsen", "Birgitte Nyborg"), knownFrom = listOf(KnownTitle("s1", "Efter brylluppet", 2006), KnownTitle("s2", "Westworld", 2016, CardKind.SERIES))),
                CastMember(Person("30", "Lars Mikkelsen", "Troels Hartmann"), guest = true, knownFrom = listOf(KnownTitle("s3", "Forbrydelsen", 2007, CardKind.SERIES))),
            ),
        )
        Frame { HygSheet(onDismiss = {}) { PhoneCastSheetContent(Loadable.Ready(panel), onPerson = {}, onRetry = {}) } }
    }

    @org.junit.Test
    fun christmas_home_with_month_offer() = paparazzi.snapshot {
        Frame {
            Box(Modifier.fillMaxSize()) {
                io.github.steffenbb.lanterntv.phone.home.PhoneHomeContent(homeState, RowActions.None, io.github.steffenbb.lanterntv.phone.home.HomeCallbacks.None)
                SeasonalOverlay(Festive.JUL, Modifier.fillMaxSize(), frozenAtMillis = 4_000)
                HygSheet(onDismiss = {}) { PhoneWrapupOfferContent(WrapupOffer(2026, 11), onOpen = {}, onLater = {}) }
            }
        }
    }
}
