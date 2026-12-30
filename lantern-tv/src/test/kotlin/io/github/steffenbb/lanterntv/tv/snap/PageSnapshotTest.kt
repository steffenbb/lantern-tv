package io.github.steffenbb.lanterntv.tv.snap

import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.ui.PageUiState
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackHandler
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackTarget
import io.github.steffenbb.lanterntv.tv.page.FocusedCard
import io.github.steffenbb.lanterntv.tv.page.HeroRow
import io.github.steffenbb.lanterntv.tv.page.LanternTvPageContent
import io.github.steffenbb.lanterntv.tv.page.PageCallbacks
import io.github.steffenbb.lanterntv.tv.page.PagePreview
import io.github.steffenbb.lanterntv.tv.rows.TileActions
import org.junit.Rule
import org.junit.Test

/** Home with its detail area: on open (hero), with a row focused, loading, failed, feedback panel. */
class PageSnapshotTest {
    @get:Rule
    val paparazzi = tvPaparazzi()

    private val home = PageUiState(
        pageId = "home",
        hero = listOf(FakeData.borgen),
        rows = FakeData.allRows.filterNot { it.id == "herorow" },
        loading = false,
    )

    private fun page(state: PageUiState, preview: PagePreview?, focusKey: String? = null, topInset: Int = 0) =
        paparazzi.snapshot {
            TvSnapshot(focusKey = focusKey) {
                LanternTvPageContent(
                    state = state,
                    baseActions = TileActions.None,
                    feedback = FeedbackHandler.None,
                    callbacks = PageCallbacks(),
                    topInset = topInset.dp,
                    preview = preview,
                )
            }
        }

    @Test
    fun homeOnOpen() = page(home, PagePreview(focused = FocusedCard(FakeData.borgen, HeroRow)), focusKey = "hero:play")

    @Test
    fun homeOnOpenUnderMenuBar() = page(home, PagePreview(focused = FocusedCard(FakeData.borgen, HeroRow)), focusKey = "hero:play", topInset = 60)

    @Test
    fun homeRowFocused() = page(
        home,
        PagePreview(focused = FocusedCard(FakeData.continueCards[1], "continue")),
        focusKey = FakeData.continueCards[1].id,
    )

    @Test
    fun homeDarkLogoFocused() = page(
        home.copy(rows = listOf(FakeData.posterRow) + home.rows),
        PagePreview(focused = FocusedCard(FakeData.druk, "foryou")),
        focusKey = FakeData.druk.id,
    )

    /** The detail area's meta line with Silo's Rotten Tomatoes and IMDb ratings. */
    @Test
    fun homeFocusedWithRatings() {
        val rated = FakeData.druk.copy(rating = io.github.steffenbb.lanterntv.api.model.Ratings(imdb = 7.7f, rtCritics = 92, rtAudience = 88))
        page(
            home.copy(rows = listOf(FakeData.posterRow.copy(items = listOf(rated) + FakeData.posterRow.items.filterNot { it.id == rated.id })) + home.rows),
            PagePreview(focused = FocusedCard(rated, "foryou")),
            focusKey = rated.id,
        )
    }

    @Test
    fun homeLongTitleFocused() = page(
        home.copy(rows = listOf(FakeData.posterRow) + home.rows),
        PagePreview(focused = FocusedCard(FakeData.longTitle, "foryou")),
        focusKey = FakeData.longTitle.id,
    )

    @Test
    fun homeFeedbackPanel() = page(
        home,
        PagePreview(
            focused = FocusedCard(FakeData.continueCards[1], "continue"),
            feedback = FeedbackTarget(FakeData.jagten, "foryou"),
        ),
        focusKey = "fb:notforme",
    )

    @Test
    fun homeUndoPill() = page(
        home,
        PagePreview(focused = FocusedCard(FakeData.continueCards[0], "continue"), undo = FakeData.jagten),
        focusKey = "undo",
    )

    @Test
    fun loading() = page(PageUiState("home", loading = true), null)

    @Test
    fun homeSavedCopyOffline() = page(
        home.copy(fromCache = true, failure = ApiFailure.Network()),
        PagePreview(focused = FocusedCard(FakeData.borgen, HeroRow)),
        focusKey = "hero:play",
    )

    @Test
    fun error() = page(PageUiState("home", loading = false, failure = ApiFailure.Busy(null)), null, focusKey = "retry")
}
