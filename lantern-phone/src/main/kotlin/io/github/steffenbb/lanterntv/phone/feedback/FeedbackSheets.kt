package io.github.steffenbb.lanterntv.phone.feedback

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.Why
import io.github.steffenbb.lanterntv.core.R as CoreR
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.format.LanternFormat
import io.github.steffenbb.lanterntv.core.ui.WhyUiState
import io.github.steffenbb.lanterntv.phone.R
import io.github.steffenbb.lanterntv.phone.ui.ErrorState
import io.github.steffenbb.lanterntv.phone.ui.Gutter
import io.github.steffenbb.lanterntv.phone.ui.HygImage
import io.github.steffenbb.lanterntv.phone.ui.SheetShape
import io.github.steffenbb.lanterntv.phone.ui.TileShape
import io.github.steffenbb.lanterntv.phone.ui.Type
import io.github.steffenbb.lanterntv.phone.ui.currentLanguage

/** What the feedback sheet can do with a card. */
interface FeedbackSheetActions {
    fun why()
    fun notForMe()
    fun notNow()
    fun seen()

    /** Null-safe: only offered when the card came from a row. */
    fun fewerLikeRow()
    fun toggleMyList()
    fun rate()

    /** "Fjern fra Fortsæt med at se" (continue rows only). */
    fun removeFromContinue() {}

    /** "Fjern anbefalingen": a friend's recommendation off Hjem (cards with one only). */
    fun dismissRecommendation() {}
}

/** The drag handle at the top of every sheet. */
@Composable
fun SheetHandle(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(36.dp, 4.dp).clip(CircleShape).background(LanternColors.outline))
    }
}

/**
 * A sheet's surface for screenshot tests and previews, where Material's
 * modal sheet (a window of its own) is not drawn: the same shape and colour.
 */
@Composable
fun SheetFrame(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(SheetShape)
            .background(LanternColors.surface),
    ) {
        SheetHandle()
        content()
    }
}

/** The card a sheet is about: poster, name, small facts. */
@Composable
fun SheetCardHeader(card: Card, subtitle: String? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        HygImage(card.artwork.poster, card.artwork.thumbHash, card.title, Modifier.size(48.dp, 72.dp).clip(RoundedCornerShape(6.dp)))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(card.title, style = Type.headline.copy(fontSize = 19.sp), color = LanternColors.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val meta = subtitle ?: listOfNotNull(card.year?.toString()).plus(card.meta.take(2)).joinToString(" · ")
            if (meta.isNotBlank()) Text(meta, style = Type.meta, color = LanternColors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Long-press on a tile: the seven actions (design.md, "Feedback sheet"). */
@Composable
fun FeedbackSheetContent(
    card: Card,
    inMyList: Boolean,
    myRating: Float?,
    hasRow: Boolean,
    actions: FeedbackSheetActions,
    modifier: Modifier = Modifier,
    continueRow: Boolean = false,
) {
    Column(modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
        SheetCardHeader(card)
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(LanternColors.outline.copy(alpha = 0.6f)))
        Spacer(Modifier.height(6.dp))
        if (continueRow) {
            SheetAction(Icons.Rounded.RemoveCircleOutline, stringResource(CoreR.string.hyg_tw_remove_continue), onClick = actions::removeFromContinue)
        }
        card.recommendation?.let { rec ->
            SheetAction(
                Icons.Rounded.RemoveCircleOutline,
                stringResource(CoreR.string.hyg_so_dismiss_recommendation),
                hint = rec.note?.let { "“$it” – ${rec.from.name}" } ?: stringResource(CoreR.string.hyg_so_recommended_by, rec.from.name),
                onClick = actions::dismissRecommendation,
            )
        }
        SheetAction(Icons.AutoMirrored.Rounded.HelpOutline, stringResource(CoreR.string.hyg_why), onClick = actions::why)
        SheetAction(Icons.Rounded.VisibilityOff, stringResource(CoreR.string.hyg_not_for_me), onClick = actions::notForMe)
        SheetAction(Icons.Rounded.Schedule, stringResource(CoreR.string.hyg_not_now), hint = stringResource(CoreR.string.hyg_not_now_hint), onClick = actions::notNow)
        SheetAction(Icons.Rounded.DoneAll, stringResource(CoreR.string.hyg_seen_it), onClick = actions::seen)
        if (hasRow) SheetAction(Icons.Rounded.Tune, stringResource(CoreR.string.hyg_fewer_like_row), onClick = actions::fewerLikeRow)
        SheetAction(
            if (inMyList) Icons.Rounded.Check else Icons.Rounded.Add,
            stringResource(if (inMyList) CoreR.string.hyg_remove_from_my_list else CoreR.string.hyg_add_to_my_list),
            onClick = actions::toggleMyList,
            active = inMyList,
        )
        SheetAction(
            Icons.Rounded.StarOutline,
            stringResource(CoreR.string.hyg_rate),
            hint = myRating?.let { stringResource(R.string.hyg_ph_your_rating, LanternFormat.score(it, currentLanguage()) ?: "") },
            onClick = actions::rate,
        )
    }
}

@Composable
private fun SheetAction(icon: ImageVector, text: String, onClick: () -> Unit, hint: String? = null, active: Boolean = false) {
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Gutter, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (active) LanternColors.accent else LanternColors.text, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(18.dp))
        Text(text, style = Type.body.copy(fontWeight = FontWeight.Medium), color = LanternColors.text, modifier = Modifier.weight(1f))
        if (hint != null) Text(hint, style = Type.meta, color = LanternColors.textFaint)
    }
}

/** "Hvorfor?": match, up to five reasons, friends and the seed title. */
@Composable
fun WhySheetContent(card: Card, state: WhyUiState, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val lang = currentLanguage()
    Column(modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 20.dp)) {
        Text(
            stringResource(CoreR.string.hyg_why_title),
            style = Type.headline,
            color = LanternColors.text,
            modifier = Modifier.padding(horizontal = Gutter, vertical = 6.dp),
        )
        SheetCardHeader(card)
        val why = state.why
        when {
            state.loading -> Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = LanternColors.accent, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
            }
            why == null -> ErrorState(state.failure, onRetry, Modifier.fillMaxWidth())
            else -> WhyBody(why, state.sentenceLoading, lang)
        }
    }
}

@Composable
private fun WhyBody(why: Why, sentenceLoading: Boolean, lang: String) {
    Column(Modifier.padding(horizontal = Gutter), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        why.match?.let { match ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                MatchRing(match)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(stringResource(R.string.hyg_ph_why_match, match), style = Type.rowTitle, color = LanternColors.text)
                    val rating = LanternFormat.score(why.rating, lang)
                    if (rating != null) {
                        Text(
                            if (why.votes != null) stringResource(R.string.hyg_ph_why_rating, rating, why.votes!!) else stringResource(R.string.hyg_ph_why_rating_short, rating),
                            style = Type.meta,
                            color = LanternColors.textMuted,
                        )
                    }
                }
            }
        }
        when {
            why.sentence != null -> Text(why.sentence!!, style = Type.body.copy(fontWeight = FontWeight.Medium), color = LanternColors.text)
            sentenceLoading -> Box(Modifier.fillMaxWidth().height(20.dp).clip(RoundedCornerShape(6.dp)).background(LanternColors.surface2))
        }
        if (why.points.isNotEmpty()) {
            FlowChips(why.points.take(5))
        }
        why.like?.let { WhyLine(Icons.Rounded.Favorite, stringResource(CoreR.string.hyg_why_like, it.title), it.poster) }
        why.also?.let { WhyLine(Icons.Rounded.ThumbUp, stringResource(CoreR.string.hyg_why_also, it.title), it.poster) }
        why.friends?.let { friends ->
            val score = LanternFormat.score(friends.average, lang) ?: ""
            val names = friends.names.take(3).joinToString(", ")
            WhyLine(Icons.Rounded.Group, stringResource(CoreR.string.hyg_why_friends, score) + if (names.isNotBlank()) " ($names)" else "", null)
        }
        if (why.picked) WhyLine(Icons.Rounded.StarOutline, stringResource(CoreR.string.hyg_why_picked), null)
    }
}

@Composable
private fun MatchRing(match: Int) {
    val color = if (match >= 85) LanternColors.success else LanternColors.accent
    Box(
        Modifier
            .size(54.dp)
            .border(3.dp, color, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text("$match", style = Type.rowTitle.copy(fontSize = 19.sp), color = color)
    }
}

@Composable
private fun WhyLine(icon: ImageVector, text: String, poster: String?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (poster != null) {
            HygImage(poster, null, null, Modifier.size(28.dp, 42.dp).clip(RoundedCornerShape(4.dp)))
        } else {
            Box(Modifier.size(28.dp, 28.dp), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = LanternColors.accent, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(text, style = Type.body, color = LanternColors.text)
    }
}

@Composable
private fun FlowChips(values: List<String>) {
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        values.forEach {
            Text(
                it,
                style = Type.label.copy(fontSize = 13.sp),
                color = LanternColors.text,
                modifier = Modifier
                    .background(LanternColors.surface2, RoundedCornerShape(50))
                    .border(1.dp, LanternColors.outline, RoundedCornerShape(50))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
    }
}

/** "Bedøm": 1–10, with thumbs as shortcuts (down = 3, up = 8). */
@Composable
fun RateSheetContent(card: Card, current: Float?, onRate: (Float) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 20.dp)) {
        SheetCardHeader(card, subtitle = stringResource(R.string.hyg_ph_rate_title, card.title))
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Thumb(Icons.Rounded.ThumbDown, stringResource(R.string.hyg_ph_thumbs_down), current != null && current <= 4f, Modifier.weight(1f)) { onRate(3f) }
            Thumb(Icons.Rounded.ThumbUp, stringResource(R.string.hyg_ph_thumbs_up), current != null && current >= 7f, Modifier.weight(1f)) { onRate(8f) }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = Gutter), horizontalArrangement = Arrangement.SpaceBetween) {
            (1..10).forEach { value ->
                val selected = current?.toInt() == value
                Box(
                    Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .then(if (selected) Modifier.background(LanternColors.accentGradient) else Modifier.background(LanternColors.surface2))
                        .combinedClickable(role = Role.Button, onClick = { onRate(value.toFloat()) }),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("$value", style = Type.label.copy(fontWeight = FontWeight.SemiBold), color = if (selected) LanternColors.onAccent else LanternColors.text, textAlign = TextAlign.Center)
                }
            }
        }
        if (current != null) {
            Spacer(Modifier.height(14.dp))
            Text(
                stringResource(R.string.hyg_ph_clear_rating),
                style = Type.meta,
                color = LanternColors.textMuted,
                modifier = Modifier
                    .padding(horizontal = Gutter)
                    .clip(RoundedCornerShape(8.dp))
                    .combinedClickable(role = Role.Button, onClick = { onRate(0f) })
                    .padding(vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun Thumb(icon: ImageVector, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .height(48.dp)
            .clip(TileShape)
            .background(if (selected) LanternColors.accent.copy(alpha = 0.18f) else LanternColors.surface2)
            .border(1.dp, if (selected) LanternColors.accent else LanternColors.outline, TileShape)
            .combinedClickable(role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (selected) LanternColors.accent else LanternColors.text, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = Type.label.copy(fontSize = 13.sp), color = LanternColors.text)
    }
}
