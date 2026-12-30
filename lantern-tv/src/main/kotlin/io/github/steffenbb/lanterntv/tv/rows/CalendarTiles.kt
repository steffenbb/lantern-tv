package io.github.steffenbb.lanterntv.tv.rows

import io.github.steffenbb.lanterntv.tv.design.hygFocusRestorer

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.steffenbb.lanterntv.api.model.CalendarEntry
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.core.R
import io.github.steffenbb.lanterntv.core.calendar.CalendarAgenda
import io.github.steffenbb.lanterntv.core.calendar.LocalCalendarWeek
import io.github.steffenbb.lanterntv.core.calendar.label
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.core.format.LanternFormat
import io.github.steffenbb.lanterntv.tv.LocalLanternTvNavigator
import io.github.steffenbb.lanterntv.tv.design.HygIcon
import io.github.steffenbb.lanterntv.tv.design.HygText
import io.github.steffenbb.lanterntv.tv.design.PillShape
import io.github.steffenbb.lanterntv.tv.design.TileShape
import io.github.steffenbb.lanterntv.tv.design.TvType
import io.github.steffenbb.lanterntv.tv.design.hygFocusFrame
import io.github.steffenbb.lanterntv.tv.design.hygPressable
import io.github.steffenbb.lanterntv.tv.design.rememberFocusState
import io.github.steffenbb.lanterntv.tv.design.safeStart
import io.github.steffenbb.lanterntv.tv.focus.hygHoldAccelerate
import java.time.LocalDate

/** "Denne uge" tiles: text cards, well inside the 170 dp page-row rule. */
object CalendarTileSize {
    val entryW = 236.dp
    val entryH = 100.dp
    val fullW = 150.dp
}

/** The chip colour of an entry's flag: "Se nu" in `success`, the rest in `accent`. */
internal fun flagColor(flag: CalendarAgenda.Flag): Color =
    if (flag == CalendarAgenda.Flag.WATCH_NOW) LanternColors.success else LanternColors.accent

/** "S2:E5 · Fem", or "Film" for a release. */
@Composable
internal fun calendarEntryLine(entry: CalendarEntry): String =
    if (entry.kind == CalendarEntry.MOVIE) stringResource(R.string.hyg_cal_film)
    else listOfNotNull(CalendarAgenda.episodeCode(entry), entry.episodeTitle).joinToString(" · ")

@Composable
internal fun CalendarFlagChip(flag: CalendarAgenda.Flag, modifier: Modifier = Modifier) {
    HygText(
        stringResource(flag.label()),
        TvType.label.copy(fontWeight = FontWeight.SemiBold),
        flagColor(flag),
        modifier.background(flagColor(flag).copy(alpha = 0.16f), PillShape).padding(horizontal = 8.dp, vertical = 1.dp),
    )
}

/**
 * Nyt og kommende's "Denne uge": the next seven days as a row of short
 * agenda cards (day and time, the series, "S2:E5 · Titel", a chip), then
 * "Hele kalenderen ›". OK opens the title, holding OK the feedback panel,
 * Play an episode that has aired and is on the server.
 */
@Composable
internal fun CalendarWeekRow(
    row: Row,
    actions: TileActions,
    firstTileRequester: FocusRequester?,
    onVisible: (String, List<String>) -> Unit,
) {
    val week = LocalCalendarWeek.current
    val navigator = LocalLanternTvNavigator.current
    val today = LocalHygToday.current()
    val lang = tvLanguage()
    val report by rememberUpdatedState(onVisible)
    LaunchedEffect(row.id, week) { if (!week.isEmpty) report(row.id, row.items.map { it.id }) }
    val entries = week.days.flatMap { day -> day.entries.mapIndexed { i, entry -> Triple(day.date, i == 0, entry) } }
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .hygHoldAccelerate()
            .hygFocusRestorer(firstTileRequester ?: FocusRequester.Default)
            .focusGroup(),
        contentPadding = PaddingValues(start = safeStart(), end = LanternSpacing.tvSafeHorizontal, top = TileBleed, bottom = TileBleed),
        horizontalArrangement = Arrangement.spacedBy(LanternSpacing.tvTileGap),
        verticalAlignment = Alignment.Top,
    ) {
        if (entries.isEmpty()) {
            item(key = "quiet", contentType = "quiet") {
                Box(Modifier.size(CalendarTileSize.entryW + 80.dp, CalendarTileSize.entryH).padding(end = 8.dp), contentAlignment = Alignment.CenterStart) {
                    HygText(stringResource(R.string.hyg_cal_nothing_this_week), TvType.body, LanternColors.textMuted, maxLines = 3)
                }
            }
        }
        itemsIndexed(entries, key = { _, (date, _, entry) -> "$date|" + CalendarAgenda.key(entry) }, contentType = { _, _ -> "entry" }) { index, (date, first, entry) ->
            CalendarEntryTile(
                entry, date, first, today, lang, row.id, actions,
                if (index == 0 && firstTileRequester != null) Modifier.focusRequester(firstTileRequester) else Modifier,
            )
        }
        item(key = "full", contentType = "full") {
            FullCalendarTile(
                more = week.more,
                onOpen = navigator::openCalendar,
                modifier = if (entries.isEmpty() && firstTileRequester != null) Modifier.focusRequester(firstTileRequester) else Modifier,
            )
        }
    }
}

@Composable
private fun CalendarEntryTile(
    entry: CalendarEntry,
    date: LocalDate,
    firstOfDay: Boolean,
    today: LocalDate,
    lang: String,
    rowId: String,
    actions: TileActions,
    modifier: Modifier = Modifier,
) {
    val flag = rememberFocusState("cal:" + CalendarAgenda.key(entry))
    val time = CalendarAgenda.timeLabel(entry)
    val day = LanternFormat.dayLabel(date, today, lang)
    val line = calendarEntryLine(entry)
    val chip = CalendarAgenda.flag(entry)
    val play = CalendarAgenda.playIntent(entry)
    // The detail area reads the card's date: the entry's day and time.
    val card = entry.card.copy(date = entry.date)
    Column(
        modifier
            .size(CalendarTileSize.entryW, CalendarTileSize.entryH)
            .hygFocusFrame(flag.focused)
            .clip(TileShape)
            .background(if (flag.focused) LanternColors.surface2 else LanternColors.surface)
            .onFocusChanged { if (it.isFocused) actions.onFocus(card, rowId) }
            .hygPressable(
                flag = flag,
                label = listOfNotNull(day, time, entry.card.title, line).joinToString(", "),
                onClick = { actions.onOpen(entry.card, rowId) },
                onLongClick = actions.onLongPress?.let { long -> { long(entry.card, rowId) } },
                onPlay = play?.let { intent -> { actions.onPlay(intent, entry.card, rowId) } },
            )
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        // The day shows on its first card; the next ones of the day only say the time.
        val eyebrow = listOfNotNull(day.takeIf { firstOfDay }, time).joinToString(" · ").ifEmpty { day }
        HygText(
            eyebrow.uppercase(),
            TvType.label.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp),
            if (date == today) LanternColors.accent else LanternColors.textMuted,
        )
        HygText(entry.card.title, TvType.meta.copy(fontWeight = FontWeight.SemiBold), LanternColors.text)
        if (line.isNotEmpty()) HygText(line, TvType.label, LanternColors.textMuted)
        chip?.let { CalendarFlagChip(it, Modifier.padding(top = 2.dp)) }
    }
}

/** "Hele kalenderen ›", with "+2 mere i denne uge" when the week had more. */
@Composable
private fun FullCalendarTile(more: Int, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val flag = rememberFocusState("cal:full")
    val title = stringResource(R.string.hyg_cal_full)
    Column(
        modifier
            .size(CalendarTileSize.fullW, CalendarTileSize.entryH)
            .hygFocusFrame(flag.focused)
            .clip(TileShape)
            .background(if (flag.focused) LanternColors.text else LanternColors.surface2)
            .hygPressable(flag, title, onOpen)
            .padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        val ink = if (flag.focused) LanternColors.background else LanternColors.text
        HygIcon(Icons.Rounded.CalendarMonth, if (flag.focused) LanternColors.background else LanternColors.accent, size = 22.dp)
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HygText(title, TvType.meta.copy(fontWeight = FontWeight.SemiBold), ink, Modifier.width(CalendarTileSize.fullW - 44.dp), maxLines = 2)
                HygIcon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, ink, size = 18.dp)
            }
            if (more > 0) {
                HygText(stringResource(R.string.hyg_cal_more, more), TvType.label, if (flag.focused) ink.copy(alpha = 0.7f) else LanternColors.textMuted, maxLines = 2)
            }
        }
    }
}
