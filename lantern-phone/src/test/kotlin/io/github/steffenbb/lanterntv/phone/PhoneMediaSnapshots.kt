package io.github.steffenbb.lanterntv.phone

import app.cash.paparazzi.Paparazzi
import io.github.steffenbb.lanterntv.phone.rows.RowActions
import io.github.steffenbb.lanterntv.phone.tabs.MySideContent
import io.github.steffenbb.lanterntv.phone.tabs.MySideEntries
import io.github.steffenbb.lanterntv.phone.tabs.MySideProfile
import org.junit.Rule
import org.junit.Test

/** "Titelmelodier" and "Trailere fra YouTube" on Min side (docs/lantern/trailers-and-themes.md). */
class PhoneMediaTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = Phone.copy(screenHeight = Phone.screenHeight * 3 / 2), maxPercentDifference = 0.1)

    @Test
    fun mySideThemeSongsAndTrailers() = paparazzi.snapshot {
        Frame {
            MySideContent(
                profile = MySideProfile("Mette", null),
                continueRow = null,
                myListRow = null,
                entries = MySideEntries(settings = {}, switchProfile = {}, signOut = {}),
                actions = RowActions.None,
                calm = false,
                onCalm = {},
                spoilers = true,
                onSpoilers = {},
                themeSongs = false,
                onThemeSongs = {},
                youtubeTrailers = true,
                onYoutubeTrailers = {},
            )
        }
    }
}
