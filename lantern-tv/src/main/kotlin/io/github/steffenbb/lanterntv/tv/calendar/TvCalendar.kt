package io.github.steffenbb.lanterntv.tv.calendar

import io.github.steffenbb.lanterntv.tv.design.hygFocusRestorer

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.steffenbb.lanterntv.api.model.CalendarEntry
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.core.R
import io.github.steffenbb.lanterntv.core.calendar.AgendaDay
import io.github.steffenbb.lanterntv.core.calendar.CalendarAgenda
import io.github.steffenbb.lanterntv.core.data.FeedbackRepository
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.core.format.LanternFormat
import io.github.steffenbb.lanterntv.core.nav.ActionRouter
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import io.github.steffenbb.lanterntv.core.ui.CalendarUiState
import io.github.steffenbb.lanterntv.core.ui.LanternCalendarViewModel
import io.github.steffenbb.lanterntv.tv.LocalLanternTvNavigator
import io.github.steffenbb.lanterntv.tv.common.HygErrorState
import io.github.steffenbb.lanterntv.tv.design.HygArtwork
import io.github.steffenbb.lanterntv.tv.design.HygIcon
import io.github.steffenbb.lanterntv.tv.design.HygText
import io.github.steffenbb.lanterntv.tv.design.TileShape
import io.github.steffenbb.lanterntv.tv.design.TvType
import io.github.steffenbb.lanterntv.tv.design.hygFocusFrame
import io.github.steffenbb.lanterntv.tv.design.hygPressable
import io.github.steffenbb.lanterntv.tv.design.rememberFocusState
import io.github.steffenbb.lanterntv.tv.design.safeStart
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackPanel
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackTarget
import io.github.steffenbb.lanterntv.tv.feedback.rememberFeedbackHandler
import io.github.steffenbb.lanterntv.tv.rows.CalendarFlagChip
import io.github.steffenbb.lanterntv.tv.rows.LocalHygToday
import io.github.steffenbb.lanterntv.tv.rows.calendarEntryLine
import io.github.steffenbb.lanterntv.tv.rows.tvLanguage
import java.time.LocalDate
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/** What the full calendar's entries do. */
class TvCalendarActions(
    val open: (CalendarEntry) -> Unit = {},
    val play: (NavIntent.Play) -> Unit = {},
    val longPress: ((CalendarEntry) -> Unit)? = null,
) {
    companion object {
        val None = TvCalendarActions()
    }
}

/** "Hele kalenderen" on its own route: two days back to 30 ahead. Back leaves. */
@Composable
fun LanternTvCalendarScreen() {
    val navigator = LocalLanternTvNavigator.current
    val vm = koinViewModel<LanternCalendarViewModel>(key = "lantern-calendar")
    val state by vm.state.collectAsStateWithLifecycle()
    val handler = rememberFeedbackHandler(koinInject<FeedbackRepository>())
    var feedback by remember { mutableStateOf<Card?>(null) }
    val actions = remember(navigator) {
        TvCalendarActions(
            open = { entry -> navigator.go(ActionRouter.route(entry.card)) },
            play = { intent -> navigator.play(intent) },
            longPress = { entry -> feedback = entry.card },
        )
    }
    TvCalendarContent(state, actions, onRetry = vm::retry)
    feedback?.let { card ->
        FeedbackPanel(
            target = FeedbackTarget(card, null),
            handler = handler,
            onDismiss = { feedback = null },
            onNotForMe = { handler.notForMe(it) },
            onFewerLikeRow = null,
        )
    }
}

/**
 * The calendar on TV: a vertical agenda on the right (day headers, then
 * each episode or release as a line: time, series, "S2:E5 · Titel", chip),
 * and the focused entry large on the left (its still, day and time, what it
 * is). Up and Down move through the entries; focus starts at today, with
 * what just aired above. OK opens the title, Play plays what has aired and
 * is on the server, holding OK opens the feedback panel.
 */
@Composable
fun TvCalendarContent(
    state: CalendarUiState,
    actions: TvCalendarActions,
    onRetry: () -> Unit,
    claimFocus: Boolean = true,
    /** Snapshots: the entry to show as focused (by [CalendarAgenda.key]). */
    previewFocus: String? = null,
) {
    val today = LocalHygToday.current()
    val lang = tvLanguage()
    val days = remember(state.calendar, today) { CalendarAgenda.days(state.calendar, today) }
    val firstFromToday = remember(days, today) { days.firstOrNull { !it.date.isBefore(today) }?.let(::shownEntries)?.firstOrNull() ?: days.lastOrNull()?.let(::shownEntries)?.firstOrNull() }
    var focused by remember(days) {
        mutableStateOf(previewFocus?.let { key -> days.flatMap { it.entries }.firstOrNull { CalendarAgenda.key(it) == key } } ?: firstFromToday)
    }
    val first = remember { FocusRequester() }
    Row(
        Modifier
            .fillMaxSize()
            .background(LanternColors.background)
            .padding(top = LanternSpacing.tvSafeVertical),
    ) {
        Column(Modifier.padding(start = safeStart()).width(DetailWidth).fillMaxHeight()) {
            HygText(stringResource(R.string.hyg_w_calendar), TvType.headline)
            Spacer(Modifier.height(16.dp))
            focused?.let { EntryDetail(it, today, lang) }
        }
        Spacer(Modifier.width(28.dp))
        Box(Modifier.weight(1f).fillMaxHeight()) {
            when {
                days.isEmpty() && state.loading -> Column(Modifier.padding(top = 8.dp, end = LanternSpacing.tvSafeHorizontal), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    repeat(6) { Box(Modifier.fillMaxWidth().height(LineHeight).clip(TileShape).background(LanternColors.surface2)) }
                }
                days.isEmpty() && state.failure != null -> HygErrorState(state.failure!!, onRetry, focusRequester = first)
                days.isEmpty() -> Column(Modifier.padding(top = 48.dp, end = LanternSpacing.tvSafeHorizontal)) {
                    HygIcon(Icons.Rounded.CalendarMonth, LanternColors.textFaint, size = 40.dp)
                    Spacer(Modifier.height(12.dp))
                    HygText(stringResource(R.string.hyg_cal_empty), TvType.body, LanternColors.textMuted, maxLines = 3)
                }
                else -> {
                    val start = remember(days, today) { CalendarAgenda.firstIndexFrom(days, today) }
                    // A header above the first focused line, so its day shows.
                    val listState = remember(days.size) { LazyListState(firstVisibleItemIndex = start) }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().hygFocusRestorer(first).focusGroup(),
                        contentPadding = PaddingValues(end = LanternSpacing.tvSafeHorizontal, top = 4.dp, bottom = 160.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        days.forEach { day ->
                            item(key = "day:${day.date}", contentType = "day") { DayHeader(day, today, lang) }
                            // What has no clock time ("Hele dagen") first, under its own small heading.
                            val shown = shownEntries(day)
                            val untimed = shown.count { CalendarAgenda.timeLabel(it) == null }
                            if (untimed > 0 && untimed < shown.size) {
                                item(key = "allday:${day.date}", contentType = "allday") {
                                    HygText(
                                        stringResource(R.string.hyg_cal_whole_day),
                                        TvType.label.copy(fontWeight = FontWeight.SemiBold),
                                        LanternColors.textMuted,
                                        Modifier.padding(start = 4.dp, top = 2.dp),
                                    )
                                }
                            }
                            items(shown, key = { "${day.date}|" + CalendarAgenda.key(it) }, contentType = { "entry" }) { entry ->
                                EntryLine(
                                    entry = entry,
                                    actions = actions,
                                    preview = previewFocus,
                                    onFocused = { focused = entry },
                                    modifier = if (entry === firstFromToday) Modifier.focusRequester(first) else Modifier,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    if (claimFocus) {
        LaunchedEffect(days.isNotEmpty()) {
            repeat(6) {
                kotlinx.coroutines.delay(32)
                if (runCatching { first.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            }
        }
    }
}

/** A day's entries as listed: those without a clock time first, then by time as the agenda has them. */
private fun shownEntries(day: AgendaDay): List<CalendarEntry> {
    val (untimed, timed) = day.entries.partition { CalendarAgenda.timeLabel(it) == null }
    return untimed + timed
}

private val DetailWidth = 300.dp
private val LineHeight = 64.dp

@Composable
private fun DayHeader(day: AgendaDay, today: LocalDate, lang: String) {
    val label = LanternFormat.dayLabel(day.date, today, lang)
    val short = LanternFormat.shortDate(day.date, lang)
    HygText(
        if (label == short) short else "$label · $short",
        TvType.rowTitle.copy(fontSize = 18.sp),
        when {
            day.date == today -> LanternColors.accent
            day.date.isBefore(today) -> LanternColors.textMuted
            else -> LanternColors.text
        },
        Modifier.padding(top = 12.dp, bottom = 2.dp, start = 4.dp),
    )
}

/** One entry: time, series and "S2:E5 · Titel", a chip; a play mark when it can play. */
@Composable
private fun EntryLine(
    entry: CalendarEntry,
    actions: TvCalendarActions,
    preview: String?,
    onFocused: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val key = CalendarAgenda.key(entry)
    val flag = rememberFocusState(if (preview != null) key else "calendar:$key")
    val time = CalendarAgenda.timeLabel(entry)
    val line = calendarEntryLine(entry)
    val chip = CalendarAgenda.flag(entry)
    val play = CalendarAgenda.playIntent(entry)
    Row(
        modifier
            .fillMaxWidth()
            .height(LineHeight)
            .hygFocusFrame(flag.focused, scaleTo = 1.02f, glow = false)
            .clip(TileShape)
            .background(if (flag.focused) LanternColors.surface2 else LanternColors.surface)
            .onFocusChanged { if (it.isFocused) onFocused() }
            .hygPressable(
                flag = flag,
                label = listOfNotNull(entry.card.title, line, time).joinToString(", "),
                onClick = { actions.open(entry) },
                onLongClick = actions.longPress?.let { long -> { long(entry) } },
                onPlay = play?.let { intent -> { actions.play(intent) } },
            )
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HygText(
            time ?: "",
            TvType.meta.copy(fontWeight = FontWeight.SemiBold),
            if (time != null) LanternColors.text else LanternColors.textFaint,
            Modifier.width(60.dp),
        )
        Column(Modifier.weight(1f)) {
            HygText(entry.card.title, TvType.meta.copy(fontWeight = FontWeight.SemiBold), LanternColors.text)
            if (line.isNotEmpty()) HygText(line, TvType.label, LanternColors.textMuted)
        }
        chip?.let { CalendarFlagChip(it, Modifier.padding(start = 10.dp)) }
        if (play != null) HygIcon(Icons.Rounded.PlayArrow, LanternColors.success, Modifier.padding(start = 8.dp), size = 22.dp)
    }
}

/** The focused entry, large: its still, day and time, series and episode, chip. */
@Composable
private fun EntryDetail(entry: CalendarEntry, today: LocalDate, lang: String) {
    val day = CalendarAgenda.dayOf(entry)?.let { LanternFormat.dayLabel(it, today, lang) }
    val time = CalendarAgenda.timeLabel(entry) ?: stringResource(R.string.hyg_cal_all_day)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HygArtwork(
            entry.still ?: entry.card.artwork.backdrop ?: entry.card.artwork.poster,
            entry.card.artwork.thumbHash,
            entry.card.title,
            Modifier.size(DetailWidth, DetailWidth * 9 / 16).clip(TileShape),
            width = DetailWidth,
            height = DetailWidth * 9 / 16,
        )
        Spacer(Modifier.height(4.dp))
        HygText(listOfNotNull(day, time).joinToString(" · ").uppercase(), TvType.label.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp), LanternColors.accent)
        HygText(entry.card.title, TvType.rowTitle, LanternColors.text, maxLines = 2)
        val line = calendarEntryLine(entry)
        if (line.isNotEmpty()) HygText(line, TvType.body, LanternColors.textMuted, maxLines = 2)
        CalendarAgenda.flag(entry)?.let { CalendarFlagChip(it) }
        entry.runtime?.let { HygText(LanternFormat.runtime(it, lang), TvType.meta, LanternColors.textMuted) }
        // The plot, so the panel says what the episode or film is, not only when.
        entry.card.overview?.let { HygText(it, TvType.label, LanternColors.textMuted, maxLines = 6, modifier = Modifier.padding(top = 4.dp)) }
    }
}
