package io.github.steffenbb.lanterntv.phone

import androidx.compose.foundation.layout.Box
import app.cash.paparazzi.Paparazzi
import io.github.steffenbb.lanterntv.api.model.AppRelease
import io.github.steffenbb.lanterntv.core.update.UpdateFailure
import io.github.steffenbb.lanterntv.core.update.UpdateState
import io.github.steffenbb.lanterntv.phone.rows.RowActions
import io.github.steffenbb.lanterntv.phone.tabs.MySideContent
import io.github.steffenbb.lanterntv.phone.tabs.MySideEntries
import io.github.steffenbb.lanterntv.phone.tabs.MySideProfile
import io.github.steffenbb.lanterntv.phone.update.PhoneUpdateDialog
import io.github.steffenbb.lanterntv.phone.update.UpdateActions
import org.junit.Rule
import org.junit.Test

/** The in-app updater on the phone: the dialog in its states, and "Søg efter opdatering" on Min side. */
class PhoneUpdateTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = Phone, maxPercentDifference = 0.1)

    private val release = AppRelease(
        versionCode = 2084,
        versionName = "1.42",
        notes = "Netværk og studier åbner igen fra titelsiden\nKommer snart og Kalender viser hver sit\nMatch-procent på alle titler\nFjernbetjening fra telefonen virker på TV",
        sha256 = "a".repeat(64),
        size = 58_765_432,
        url = "/v1/app/phone/2084/arm64-v8a.apk",
    )

    private fun dialog(state: UpdateState) = paparazzi.snapshot {
        Frame {
            Box {
                MySideContent(
                    profile = MySideProfile("Mette", null),
                    continueRow = null,
                    myListRow = null,
                    entries = MySideEntries(settings = {}, switchProfile = {}, signOut = {}),
                    actions = RowActions.None,
                    calm = false,
                    onCalm = {},
                    onCheckUpdate = {},
                )
                PhoneUpdateDialog(state, installedVersion = "1.41", actions = UpdateActions.None, inline = true)
            }
        }
    }

    @Test fun available() = dialog(UpdateState.Available(release))

    @Test fun downloading() = dialog(UpdateState.Downloading(release, 0.42f))

    @Test fun needsPermission() = dialog(UpdateState.NeedsPermission(release))

    @Test fun failed() = dialog(UpdateState.Failed(null, UpdateFailure.NETWORK))

    @Test
    fun mySideWithUpdateCheck() = paparazzi.snapshot {
        Frame {
            MySideContent(
                profile = MySideProfile("Mette", null),
                continueRow = null,
                myListRow = null,
                entries = MySideEntries(settings = {}, switchProfile = {}, signOut = {}),
                actions = RowActions.None,
                calm = false,
                onCalm = {},
                onCheckUpdate = {},
            )
        }
    }
}
