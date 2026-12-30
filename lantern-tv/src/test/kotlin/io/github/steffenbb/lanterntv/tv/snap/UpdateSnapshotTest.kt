package io.github.steffenbb.lanterntv.tv.snap

import androidx.compose.foundation.layout.Box
import io.github.steffenbb.lanterntv.api.model.AppRelease
import io.github.steffenbb.lanterntv.core.ui.PageUiState
import io.github.steffenbb.lanterntv.core.update.UpdateFailure
import io.github.steffenbb.lanterntv.core.update.UpdateState
import io.github.steffenbb.lanterntv.tv.common.LanternTvProfileMenu
import io.github.steffenbb.lanterntv.tv.common.LanternTvShell
import io.github.steffenbb.lanterntv.tv.common.RailDestination
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackHandler
import io.github.steffenbb.lanterntv.tv.page.FocusedCard
import io.github.steffenbb.lanterntv.tv.page.HeroRow
import io.github.steffenbb.lanterntv.tv.page.LanternTvPageContent
import io.github.steffenbb.lanterntv.tv.page.PageCallbacks
import io.github.steffenbb.lanterntv.tv.page.PagePreview
import io.github.steffenbb.lanterntv.tv.rows.TileActions
import io.github.steffenbb.lanterntv.tv.update.TvUpdateActions
import io.github.steffenbb.lanterntv.tv.update.TvUpdateDialog
import org.junit.Rule
import org.junit.Test

/** The in-app updater on TV: the dialog in its states, and "Søg efter opdatering" in the profile menu. */
class UpdateSnapshotTest {
    @get:Rule
    val paparazzi = tvPaparazzi()

    private val release = AppRelease(
        versionCode = 2085,
        versionName = "1.42",
        notes = "Netværk og studier åbner igen fra titelsiden\nKommer snart og Kalender viser hver sit\nMatch-procent på alle titler\nFjernbetjening fra telefonen virker på TV",
        sha256 = "a".repeat(64),
        size = 61_234_567,
        url = "/v1/app/tv/2085/arm64-v8a.apk",
    )

    private fun dialog(state: UpdateState, focus: String = "update:main") = paparazzi.snapshot {
        TvSnapshot(focusKey = focus) {
            Box {
                LanternTvShell(RailDestination.Home, {}, "Mette", {}, {}, {}) {
                    LanternTvPageContent(
                        PageUiState("home", hero = listOf(FakeData.borgen), rows = FakeData.allRows.take(3), loading = false),
                        TileActions.None, FeedbackHandler.None, PageCallbacks(),
                        preview = PagePreview(focused = FocusedCard(FakeData.borgen, HeroRow)),
                    )
                }
                TvUpdateDialog(state, installedVersion = "1.41", actions = TvUpdateActions(), inline = true)
            }
        }
    }

    @Test fun available() = dialog(UpdateState.Available(release))

    @Test fun downloading() = dialog(UpdateState.Downloading(release, 0.42f))

    @Test fun needsPermission() = dialog(UpdateState.NeedsPermission(release))

    @Test fun failed() = dialog(UpdateState.Failed(release, UpdateFailure.CHECKSUM))

    @Test fun upToDate() = dialog(UpdateState.UpToDate)

    @Test
    fun profileMenuWithUpdateCheck() = paparazzi.snapshot {
        TvSnapshot(focusKey = "menu:update") {
            Box {
                LanternTvShell(RailDestination.Home, {}, "Mette", {}, {}, {}) {
                    LanternTvPageContent(
                        PageUiState("home", hero = listOf(FakeData.borgen), rows = FakeData.allRows.take(3), loading = false),
                        TileActions.None, FeedbackHandler.None, PageCallbacks(),
                        preview = PagePreview(focused = FocusedCard(FakeData.borgen, HeroRow)),
                    )
                }
                LanternTvProfileMenu(
                    "Mette", onDismiss = {}, onSettings = {}, onSwitchProfile = {},
                    calmMode = false, autoPreviews = true, spoilers = true, previewsAvailable = true,
                    onCheckUpdate = {}, installedVersion = "1.41",
                )
            }
        }
    }
}
