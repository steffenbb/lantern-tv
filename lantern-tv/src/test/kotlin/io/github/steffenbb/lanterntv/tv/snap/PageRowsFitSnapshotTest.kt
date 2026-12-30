package io.github.steffenbb.lanterntv.tv.snap

import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackHandler
import io.github.steffenbb.lanterntv.tv.page.*
import io.github.steffenbb.lanterntv.core.ui.PageUiState
import io.github.steffenbb.lanterntv.tv.rows.TileActions
import org.junit.Rule
import org.junit.Test

/**
 * Rows at the page's focused-row line (55 % down) must be wholly on screen.
 * Spotlight rows ("Fredagsfilm") and film series rows fill the screen while
 * they have focus, and are compact tiles otherwise; they were cut off here before.
 */
class PageRowsFitSnapshotTest {
    @get:Rule
    val paparazzi = tvPaparazzi()

    private fun page(first: io.github.steffenbb.lanterntv.api.model.Row, focusCard: io.github.steffenbb.lanterntv.api.model.Card, focusKey: String) =
        paparazzi.snapshot {
            TvSnapshot(focusKey = focusKey) {
                LanternTvPageContent(
                    state = PageUiState(pageId = "home", hero = listOf(FakeData.borgen), rows = listOf(first, FakeData.posterRow, FakeData.landscapeRow), loading = false),
                    baseActions = TileActions.None,
                    feedback = FeedbackHandler.None,
                    callbacks = PageCallbacks(),
                    preview = PagePreview(focused = FocusedCard(focusCard, first.id)),
                )
            }
        }

    @Test fun spotlight() = page(FakeData.spotlightRow.copy(items = FakeData.spotlightRow.items.map { it.copy(callout = "Fredagsfilm") } + FakeData.posters.drop(3).take(2)), FakeData.druk, FakeData.druk.id)
    @Test fun seriesMixRow() = page(
        FakeData.row("series", Style.COLLECTION, "Næste film i dine filmserier", FakeData.posters.take(8)),
        FakeData.posters[0], FakeData.posters[0].id,
    )
    @Test fun filmSeriesRow() = page(
        FakeData.collectionRow.copy(subtitle = "2 af 5 set"),
        FakeData.kongekabale, FakeData.kongekabale.id,
    )
    @Test fun spotlightCompactUnderFocusedRow() = paparazzi.snapshot {
        TvSnapshot(focusKey = FakeData.druk.id) {
            LanternTvPageContent(
                state = PageUiState(pageId = "home", hero = listOf(FakeData.borgen), rows = listOf(FakeData.posterRow, FakeData.spotlightRow.copy(items = FakeData.spotlightRow.items + FakeData.posters.drop(3).take(2))), loading = false),
                baseActions = TileActions.None,
                feedback = FeedbackHandler.None,
                callbacks = PageCallbacks(),
                preview = PagePreview(focused = FocusedCard(FakeData.druk, FakeData.posterRow.id)),
            )
        }
    }
    @Test fun because() = page(FakeData.becauseRow, FakeData.posters[3], FakeData.posters[3].id)
    @Test fun friends() = page(FakeData.friendsRow.copy(items = FakeData.posters), FakeData.posters[0], FakeData.posters[0].id)
}
