package io.github.steffenbb.lanterntv.tv.rows

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.res.stringResource
import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.core.R
import io.github.steffenbb.lanterntv.core.nav.ActionRouter
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import kotlin.math.roundToInt
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp

/** What a tile does when focused, pressed, held or played. One instance per screen. */
@Stable
class TileActions(
    /** OK on a card ([rowId] null outside rows). */
    val onOpen: (card: Card, rowId: String?) -> Unit,
    /** Focus moved to a card: drives the detail area. */
    val onFocus: (card: Card, rowId: String?) -> Unit = { _, _ -> },
    /** OK held: the feedback panel. */
    val onLongPress: ((card: Card, rowId: String?) -> Unit)? = null,
    /** The remote's Play key on a card that can play. */
    val onPlay: (intent: NavIntent.Play, card: Card, rowId: String?) -> Unit = { _, _, _ -> },
    /** "Se alle" at a row's end, or OK on its header. */
    val onSeeAll: (rowId: String) -> Unit = {},
    /**
     * A mood chip chosen ([card]) or cleared (null) on [moodRow]: the page
     * filters the row under it. Null: the chip opens like any card.
     */
    val onMood: ((moodRow: io.github.steffenbb.lanterntv.api.model.Row, card: Card?) -> Unit)? = null,
) {
    companion object {
        val None = TileActions(onOpen = { _, _ -> })
    }
}

/**
 * What the Play key starts on [card]: its own Play action, or the movie or
 * episode itself. Series, people, requests and the like have nothing single to start.
 */
fun playIntentFor(card: Card): NavIntent.Play? {
    if (ActionRouter.request(card.id) != null) return null
    val action = card.action
    if (action is Action.Play) return ActionRouter.route(card) as? NavIntent.Play
    return when (card.kind) {
        CardKind.MOVIE, CardKind.EPISODE -> NavIntent.Play(card.id, ActionRouter.playKind(card.kind, card.id), null)
        else -> null
    }
}

/** "Borgen, 2010, S2:E5 · 12 min tilbage, 40 %": what a screen reader says for a tile. */
fun tileDescription(card: Card): String = buildList {
    add(card.title)
    card.year?.let { add(it.toString()) }
    if (card.meta.isNotEmpty()) add(card.meta.joinToString(" · "))
    card.progress?.takeIf { it > 0f }?.let { add("${(it * 100).roundToInt()} %") }
}.joinToString(", ")

/** The day of a dated card ("I morgen", "Fre 1. jan · om 7 dage"), for "Nyt og kommende". */
@Composable
private fun dayParts(card: Card): List<String> {
    val date = NewPageTiles.date(card) ?: return emptyList()
    val today = LocalHygToday.current()
    val lang = tvLanguage()
    return listOfNotNull(
        io.github.steffenbb.lanterntv.core.format.LanternFormat.dayLabel(date, today, lang),
        io.github.steffenbb.lanterntv.core.format.LanternFormat.countdown(date, today, lang)?.takeIf { io.github.steffenbb.lanterntv.core.format.LanternFormat.daysUntil(date, today) > 1 },
    )
}

/**
 * "2010 · 4 sæsoner · DR1 · Fra 15 år · 92 % match" as one line of text,
 * where there is no room for the age box and rating marks ([CardFactLines]
 * draws those).
 */
@Composable
internal fun metaLine(card: Card, includeMatch: Boolean = true): String {
    val lang = tvLanguage()
    val day = dayParts(card)
    return buildList {
        addAll(day)
        addAll(io.github.steffenbb.lanterntv.core.format.CardFacts.line(card, lang, withYear = day.isEmpty()))
        io.github.steffenbb.lanterntv.core.format.LanternFormat.ageRating(card.ageRating, lang)?.let { add(it) }
        if (includeMatch) card.match?.let { add(stringResource(R.string.hyg_match, it)) }
    }.distinct().joinToString(" · ")
}

/**
 * A card's facts in two lines: "2010 · 4 sæsoner · DR1", the age in a box
 * and the match; then Rotten Tomatoes and IMDb as drawn marks ("Tilføjet i
 * går" before them for a fresh arrival).
 */
@Composable
internal fun CardFactLines(
    card: Card,
    modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier,
    includeMatch: Boolean = true,
    ratings: Boolean = true,
) {
    val lang = tvLanguage()
    val day = dayParts(card)
    val words = (day + io.github.steffenbb.lanterntv.core.format.CardFacts.line(card, lang, withYear = day.isEmpty())).distinct().joinToString(" · ")
    val age = io.github.steffenbb.lanterntv.core.format.CardFacts.ageBox(card)
    val match = card.match?.takeIf { includeMatch }
    val marks = if (ratings) io.github.steffenbb.lanterntv.core.ratings.TitleRatings.short(card.rating, lang) else emptyList()
    val added = io.github.steffenbb.lanterntv.core.format.CardFacts.added(card, LocalHygToday.current(), lang)
    androidx.compose.foundation.layout.Column(modifier, verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
        if (words.isNotEmpty() || age != null || match != null) {
            androidx.compose.foundation.layout.Row(
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
            ) {
                if (words.isNotEmpty()) io.github.steffenbb.lanterntv.tv.design.HygText(words, io.github.steffenbb.lanterntv.tv.design.TvType.meta, io.github.steffenbb.lanterntv.core.design.LanternColors.textMuted, modifier = androidx.compose.ui.Modifier.weight(1f, fill = false))
                age?.let { AgeBox(it) }
                match?.let {
                    io.github.steffenbb.lanterntv.tv.design.HygText(
                        stringResource(R.string.hyg_match, it),
                        io.github.steffenbb.lanterntv.tv.design.TvType.meta.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                        io.github.steffenbb.lanterntv.core.design.LanternColors.match(it),
                    )
                }
            }
        }
        if (marks.isNotEmpty() || added != null) {
            androidx.compose.foundation.layout.Row(
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp),
            ) {
                added?.let { io.github.steffenbb.lanterntv.tv.design.HygText(it, io.github.steffenbb.lanterntv.tv.design.TvType.label, io.github.steffenbb.lanterntv.core.design.LanternColors.text) }
                io.github.steffenbb.lanterntv.core.ratings.RatingChips(marks, io.github.steffenbb.lanterntv.tv.design.TvType.label, spacing = 14.dp, plain = true)
            }
        }
    }
}

/** The age rating in a small outlined box ("15", "A"), as Danish TV listings print it. */
@Composable
internal fun AgeBox(text: String, modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier) {
    androidx.compose.foundation.layout.Box(
        modifier
            .androidxBorder()
            .padding(horizontal = 5.dp),
    ) {
        io.github.steffenbb.lanterntv.tv.design.HygText(text, io.github.steffenbb.lanterntv.tv.design.TvType.label.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), io.github.steffenbb.lanterntv.core.design.LanternColors.text, maxLines = 1)
    }
}

private fun androidx.compose.ui.Modifier.androidxBorder(): androidx.compose.ui.Modifier =
    this.then(
        androidx.compose.ui.Modifier.border(
            1.dp,
            io.github.steffenbb.lanterntv.core.design.LanternColors.textMuted,
            androidx.compose.foundation.shape.RoundedCornerShape(3.dp),
        ),
    )
