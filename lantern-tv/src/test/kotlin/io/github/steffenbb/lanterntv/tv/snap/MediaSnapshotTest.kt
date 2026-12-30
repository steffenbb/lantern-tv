package io.github.steffenbb.lanterntv.tv.snap

import androidx.compose.foundation.layout.Box
import io.github.steffenbb.lanterntv.core.ui.PageUiState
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
import org.junit.Rule
import org.junit.Test

/** "Titelmelodier" in the profile menu (docs/lantern/trailers-and-themes.md). */
class MediaSnapshotTest {
    @get:Rule
    val paparazzi = tvPaparazzi()

    @Test
    fun profileMenuThemeSongsOff() = paparazzi.snapshot {
        TvSnapshot(focusKey = "menu:themes") {
            Box {
                LanternTvShell(RailDestination.Series, {}, "Mette", {}, {}, {}) {
                    LanternTvPageContent(
                        PageUiState("tv", hero = listOf(FakeData.borgen), rows = FakeData.allRows.take(3), loading = false),
                        TileActions.None, FeedbackHandler.None, PageCallbacks(),
                        preview = PagePreview(focused = FocusedCard(FakeData.borgen, HeroRow)),
                    )
                }
                LanternTvProfileMenu(
                    "Mette", onDismiss = {}, onSettings = {}, onSwitchProfile = {},
                    calmMode = false, autoPreviews = true, spoilers = true, previewsAvailable = true,
                    themeSongs = false, onCheckUpdate = {}, installedVersion = "1.42",
                )
            }
        }
    }
}
