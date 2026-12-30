package io.github.steffenbb.lanterntv.tv.snap

import io.github.steffenbb.lanterntv.api.model.Friend
import io.github.steffenbb.lanterntv.api.model.FriendRef
import io.github.steffenbb.lanterntv.api.model.RecommendationRef
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.core.ui.PageUiState
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackHandler
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackPanel
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackTarget
import io.github.steffenbb.lanterntv.tv.page.FocusedCard
import io.github.steffenbb.lanterntv.tv.page.LanternTvPageContent
import io.github.steffenbb.lanterntv.tv.page.PageCallbacks
import io.github.steffenbb.lanterntv.tv.page.PagePreview
import io.github.steffenbb.lanterntv.tv.rows.TileActions
import org.junit.Rule
import org.junit.Test

/** "Anbefalet af venner" on the TV's Hjem, and taking a recommendation off it. */
class SocialSnapshotTest {
    @get:Rule
    val paparazzi = tvPaparazzi()

    private val mette = FriendRef("mette", "Mette")
    private val recommended = FakeData.jagten.copy(
        friends = listOf(Friend("Mette", rating = 9)),
        callout = "“Den skal du se i julen” – Mette",
        recommendation = RecommendationRef("11", mette, "Den skal du se i julen"),
    )
    private val recsRow = Row(
        "friend_recs", "friend_recs", Style.FRIENDS, title = "Mette anbefaler", browsable = false,
        items = listOf(
            recommended,
            FakeData.druk.copy(friends = listOf(Friend("Mette")), callout = "Mette anbefaler", recommendation = RecommendationRef("12", mette)),
        ),
    )

    @Test
    fun homeFriendsRowFocused() = paparazzi.snapshot {
        TvSnapshot(focusKey = recommended.id) {
            LanternTvPageContent(
                PageUiState("home", hero = listOf(FakeData.borgen), rows = listOf(recsRow) + FakeData.allRows.take(2), loading = false),
                TileActions.None, FeedbackHandler.None, PageCallbacks(),
                preview = PagePreview(focused = FocusedCard(recommended, "friend_recs")),
            )
        }
    }

    @Test
    fun feedbackOnARecommendation() = paparazzi.snapshot {
        TvSnapshot(focusKey = "fb:recommendation") {
            FeedbackPanel(FeedbackTarget(recommended, "friend_recs"), FeedbackHandler.None, {}, {}, { }, inline = true)
        }
    }
}
