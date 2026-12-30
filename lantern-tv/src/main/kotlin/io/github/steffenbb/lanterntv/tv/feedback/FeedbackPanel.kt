package io.github.steffenbb.lanterntv.tv.feedback

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.core.R
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.format.LanternFormat
import io.github.steffenbb.lanterntv.tv.R as TvR
import io.github.steffenbb.lanterntv.tv.design.HygArtwork
import io.github.steffenbb.lanterntv.tv.design.HygChip
import io.github.steffenbb.lanterntv.tv.design.HygIcon
import io.github.steffenbb.lanterntv.tv.design.HygText
import io.github.steffenbb.lanterntv.tv.design.TvType
import io.github.steffenbb.lanterntv.tv.design.hygPressable
import io.github.steffenbb.lanterntv.tv.design.rememberFocusState
import io.github.steffenbb.lanterntv.tv.rows.metaLine

/** The card (and row) the feedback panel is about. */
@Immutable
data class FeedbackTarget(val card: Card, val rowId: String?)

enum class FeedbackMode { Menu, Why, Rate }

/**
 * The feedback panel: the title's poster and name, then Hvorfor?, Ikke for
 * mig, Ikke nu, Har set den, Færre som denne række, Min liste and Bedøm.
 */
@Composable
fun FeedbackPanel(
    target: FeedbackTarget,
    handler: FeedbackHandler,
    onDismiss: () -> Unit,
    onNotForMe: (Card) -> Unit,
    onFewerLikeRow: ((rowId: String) -> Unit)?,
    inline: Boolean = androidx.compose.ui.platform.LocalInspectionMode.current,
    initialMode: FeedbackMode = FeedbackMode.Menu,
    whyContent: @Composable (contentId: String) -> Unit = { WhyPanelRoute(it) },
) {
    val first = remember { FocusRequester() }
    HygSidePanel(onDismiss = onDismiss, inline = inline, initialFocus = first) { close ->
        var mode by remember { mutableStateOf(initialMode) }
        androidx.activity.compose.BackHandler(enabled = mode != FeedbackMode.Menu) {
            mode = FeedbackMode.Menu
        }
        val card = target.card
        Column(Modifier.verticalScroll(rememberScrollState())) {
            PanelHeader(card)
            Spacer(Modifier.height(20.dp))
            when (mode) {
                FeedbackMode.Menu -> FeedbackMenu(
                    target = target,
                    handler = handler,
                    first = first,
                    onWhy = { mode = FeedbackMode.Why },
                    onRate = { mode = FeedbackMode.Rate },
                    onNotForMe = {
                        close()
                        onNotForMe(card)
                    },
                    onFewerLikeRow = onFewerLikeRow?.let { fewer -> { rowId: String -> close(); fewer(rowId) } },
                    close = close,
                )
                FeedbackMode.Why -> whyContent(card.id)
                FeedbackMode.Rate -> RatePicker(
                    current = handler.rating(card),
                    first = first,
                    onRate = { value ->
                        handler.rate(card, value)
                        close()
                    },
                )
            }
        }
    }
}

@Composable
private fun PanelHeader(card: Card) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        HygArtwork(
            card.artwork.poster,
            card.artwork.thumbHash,
            card.title,
            Modifier.size(64.dp, 96.dp).clip(RoundedCornerShape(8.dp)),
            width = 64.dp,
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            HygText(card.title, TvType.rowTitle, maxLines = 2)
            val meta = metaLine(card, includeMatch = false)
            if (meta.isNotEmpty()) HygText(meta, TvType.label, LanternColors.textMuted, maxLines = 2)
            card.match?.let {
                HygText(stringResource(R.string.hyg_match, it), TvType.label, if (it >= 85) LanternColors.success else LanternColors.text)
            }
        }
    }
}

@Composable
private fun FeedbackMenu(
    target: FeedbackTarget,
    handler: FeedbackHandler,
    first: FocusRequester,
    onWhy: () -> Unit,
    onRate: () -> Unit,
    onNotForMe: () -> Unit,
    onFewerLikeRow: ((String) -> Unit)?,
    close: () -> Unit,
) {
    val card = target.card
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // On "Fortsæt med at se" the first choice is taking it off the row.
        val continueRow = target.rowId?.startsWith("continue") == true
        if (continueRow) {
            PanelAction(
                Icons.Rounded.RemoveCircleOutline,
                stringResource(R.string.hyg_tw_remove_continue),
                { handler.removeFromContinue(card); close() },
                Modifier.focusRequester(first),
                key = "fb:continue",
            )
        }
        // A friend's recommendation: taking it off Hjem comes first
        val recommendation = card.recommendation
        if (recommendation != null && !continueRow) {
            PanelAction(
                Icons.Rounded.RemoveCircleOutline,
                stringResource(R.string.hyg_so_dismiss_recommendation),
                { handler.dismissRecommendation(card); close() },
                Modifier.focusRequester(first),
                hint = recommendation.from.name.substringBefore(' '),
                key = "fb:recommendation",
            )
        }
        PanelAction(Icons.Rounded.Lightbulb, stringResource(R.string.hyg_why), onWhy, if (continueRow || recommendation != null) Modifier else Modifier.focusRequester(first), key = "fb:why")
        PanelAction(Icons.Rounded.Block, stringResource(R.string.hyg_not_for_me), onNotForMe, key = "fb:notforme")
        PanelAction(
            Icons.Rounded.Schedule,
            stringResource(R.string.hyg_not_now),
            { handler.notNow(card); close() },
            hint = stringResource(R.string.hyg_not_now_hint),
            key = "fb:notnow",
        )
        PanelAction(Icons.Rounded.CheckCircleOutline, stringResource(R.string.hyg_seen_it), { handler.seen(card); close() }, key = "fb:seen")
        val rowId = target.rowId
        if (rowId != null && onFewerLikeRow != null) {
            PanelAction(Icons.Rounded.RemoveCircleOutline, stringResource(R.string.hyg_fewer_like_row), { onFewerLikeRow(rowId) }, key = "fb:fewer")
        }
        val onList = handler.onWatchlist(card) == true
        PanelAction(
            if (onList) Icons.Rounded.Check else Icons.Rounded.Add,
            stringResource(if (onList) R.string.hyg_remove_from_my_list else R.string.hyg_add_to_my_list),
            { handler.setWatchlist(card, !onList); close() },
            key = "fb:list",
        )
        val rating = handler.rating(card)
        PanelAction(
            Icons.Rounded.StarOutline,
            stringResource(R.string.hyg_rate),
            onRate,
            hint = rating?.let { LanternFormat.score(it) },
            key = "fb:rate",
        )
    }
}

/** One row of the panel: icon, label and a quiet hint. Focus fills it with `text`. */
@Composable
internal fun PanelAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
    key: String = label,
) {
    val flag = rememberFocusState(key)
    val focused = flag.focused
    val content = if (focused) LanternColors.background else LanternColors.text
    Row(
        modifier
            .fillMaxWidth()
            .background(if (focused) LanternColors.text else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(12.dp))
            .hygPressable(flag, label, onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        HygIcon(icon, if (focused) content else LanternColors.textMuted, size = 22.dp)
        HygText(label, TvType.meta.copy(fontWeight = FontWeight.Medium), content, modifier = Modifier.weight(1f))
        if (hint != null) HygText(hint, TvType.label, if (focused) content.copy(alpha = 0.7f) else LanternColors.textFaint)
    }
}

/** "Bedøm": thumbs for the quick answer, 1–10 for the exact one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RatePicker(current: Float?, first: FocusRequester, onRate: (Float) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        HygText(stringResource(TvR.string.hyg_tv_rate_title), TvType.meta.copy(fontWeight = FontWeight.SemiBold))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HygChip(
                stringResource(TvR.string.hyg_tv_thumbs_down),
                onClick = { onRate(ThumbsDown) },
                leadingIcon = Icons.Rounded.ThumbDown,
                selected = current != null && current <= 4f,
                previewKey = "rate:down",
            )
            HygChip(
                stringResource(TvR.string.hyg_tv_thumbs_up),
                onClick = { onRate(ThumbsUp) },
                leadingIcon = Icons.Rounded.ThumbUp,
                selected = current != null && current >= 7f,
                modifier = Modifier.focusRequester(first),
                previewKey = "rate:up",
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp), maxItemsInEachRow = 5) {
            (1..10).forEach { value ->
                HygChip(
                    value.toString(),
                    onClick = { onRate(value.toFloat()) },
                    selected = current?.toInt() == value,
                    modifier = Modifier.width(48.dp),
                    previewKey = "rate:$value",
                )
            }
        }
        if (current != null) {
            PanelAction(Icons.Rounded.RemoveCircleOutline, stringResource(TvR.string.hyg_tv_rate_clear), { onRate(0f) }, key = "rate:clear")
        }
        Box(Modifier.height(4.dp))
    }
}

/** What the thumbs send on the 1–10 scale. */
const val ThumbsUp = 8f
const val ThumbsDown = 3f
