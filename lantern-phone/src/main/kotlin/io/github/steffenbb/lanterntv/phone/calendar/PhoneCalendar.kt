package io.github.steffenbb.lanterntv.phone.calendar

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.steffenbb.lanterntv.api.model.CalendarEntry
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.core.R as CoreR
import io.github.steffenbb.lanterntv.core.calendar.AgendaDay
import io.github.steffenbb.lanterntv.core.calendar.CalendarAgenda
import io.github.steffenbb.lanterntv.core.calendar.CalendarWeek
import io.github.steffenbb.lanterntv.core.calendar.label
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.format.LanternFormat
import io.github.steffenbb.lanterntv.core.nav.ActionRouter
import io.github.steffenbb.lanterntv.core.ui.CalendarUiState
import io.github.steffenbb.lanterntv.core.ui.LanternCalendarViewModel
import io.github.steffenbb.lanterntv.phone.LocalLanternNavigator
import io.github.steffenbb.lanterntv.phone.feedback.FeedbackSheets
import io.github.steffenbb.lanterntv.phone.feedback.rememberFeedbackController
import io.github.steffenbb.lanterntv.phone.go
import io.github.steffenbb.lanterntv.phone.ui.ErrorState
import io.github.steffenbb.lanterntv.phone.ui.Gutter
import io.github.steffenbb.lanterntv.phone.ui.HygImage
import io.github.steffenbb.lanterntv.phone.ui.LocalToday
import io.github.steffenbb.lanterntv.phone.ui.Type
import io.github.steffenbb.lanterntv.phone.ui.currentLanguage
import io.github.steffenbb.lanterntv.phone.ui.tileClicks
import java.time.LocalDate
import org.koin.compose.viewmodel.koinViewModel

/** What an agenda entry does when tapped, held or played. */
class AgendaActions(
    val open: (CalendarEntry) -> Unit = {},
    val longPress: ((CalendarEntry) -> Unit)? = null,
    val play: (CalendarEntry) -> Unit = {},
) {
    companion object {
        val None = AgendaActions()
    }
}

/** The week block's actions, given by the page that shows it. */
val LocalAgendaActions = compositionLocalOf { AgendaActions.None }

/** "I dag · Lør 26. dec" for today, tomorrow and yesterday; else "Fre 2. jan". */
internal fun dayHeading(date: LocalDate, today: LocalDate, lang: String): String {
    val label = LanternFormat.dayLabel(date, today, lang)
    val short = LanternFormat.shortDate(date, lang)
    return if (label == short) short else "$label · $short"
}

/** "S2:E5 · Fem", or "Film" for a release. */
@Composable
internal fun entryLine(entry: CalendarEntry): String =
    if (entry.kind == CalendarEntry.MOVIE) {
        stringResource(CoreR.string.hyg_cal_film)
    } else {
        listOfNotNull(CalendarAgenda.episodeCode(entry), entry.episodeTitle).joinToString(" · ")
    }

private fun flagColor(flag: CalendarAgenda.Flag): Color = when (flag) {
    CalendarAgenda.Flag.WATCH_NOW -> LanternColors.success
    else -> LanternColors.accent
}

@Composable
private fun FlagChip(flag: CalendarAgenda.Flag, modifier: Modifier = Modifier) {
    Text(
        stringResource(flag.label()),
        style = Type.label.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
        color = flagColor(flag),
        maxLines = 1,
        modifier = modifier
            .background(flagColor(flag).copy(alpha = 0.14f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

// ---- "Denne uge" on Nyt og kommende ----

/**
 * The page's compact calendar: the next seven days as an agenda (at most
 * six entries, grouped by day), "+2 mere i denne uge", and "Hele kalenderen ›"
 * in the header. Lines, not posters: "Kommer snart" above shows the titles.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CalendarWeekBlock(
    row: Row,
    week: CalendarWeek,
    actions: AgendaActions,
    onOpenFull: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val today = LocalToday.current()
    val lang = currentLanguage()
    val full = stringResource(CoreR.string.hyg_cal_full)
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .combinedClickable(role = Role.Button, onClick = onOpenFull)
                .padding(horizontal = Gutter),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(LanternColors.accent))
            Spacer(Modifier.width(10.dp))
            Text(
                row.title,
                style = Type.rowTitle,
                color = LanternColors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            Text(full, style = Type.label.copy(fontWeight = FontWeight.SemiBold), color = LanternColors.textMuted)
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = LanternColors.textMuted, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(10.dp))
        Column(
            Modifier
                .padding(horizontal = Gutter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(LanternColors.surface)
                .padding(vertical = 6.dp),
        ) {
            if (week.isEmpty) {
                Text(
                    stringResource(CoreR.string.hyg_cal_nothing_this_week),
                    style = Type.body,
                    color = LanternColors.textMuted,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                )
            }
            week.days.forEachIndexed { index, day ->
                if (index > 0) Box(Modifier.padding(horizontal = 14.dp).fillMaxWidth().height(1.dp).background(LanternColors.outline.copy(alpha = 0.5f)))
                val isToday = day.date == today
                Text(
                    LanternFormat.dayLabel(day.date, today, lang).uppercase(),
                    style = Type.label.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.1.sp),
                    color = if (isToday) LanternColors.accent else LanternColors.textMuted,
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 2.dp).semantics { heading() },
                )
                day.entries.forEach { entry -> CompactEntry(entry, actions) }
            }
            if (week.more > 0) {
                Text(
                    stringResource(CoreR.string.hyg_cal_more, week.more),
                    style = Type.label.copy(fontWeight = FontWeight.SemiBold),
                    color = LanternColors.accent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(role = Role.Button, onClick = onOpenFull)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }
    }
}

/** One line of the week: time, the series and its episode, a chip. */
@Composable
private fun CompactEntry(entry: CalendarEntry, actions: AgendaActions) {
    val time = CalendarAgenda.timeLabel(entry)
    val line = entryLine(entry)
    val flag = CalendarAgenda.flag(entry)
    Row(
        Modifier
            .fillMaxWidth()
            .tileClicks(
                listOfNotNull(entry.card.title, line, time).joinToString(", "),
                onClick = { actions.open(entry) },
                onLongPress = actions.longPress?.let { long -> { long(entry) } },
            )
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            time ?: "–",
            style = Type.meta.copy(fontWeight = FontWeight.SemiBold),
            color = if (time != null) LanternColors.text else LanternColors.textFaint,
            modifier = Modifier.width(48.dp),
        )
        HygImage(
            entry.still ?: entry.card.artwork.backdrop ?: entry.card.artwork.poster,
            entry.card.artwork.thumbHash,
            entry.card.title,
            Modifier.size(64.dp, 36.dp).clip(RoundedCornerShape(6.dp)),
            showTitleWhenMissing = false,
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(entry.card.title, style = Type.body.copy(fontWeight = FontWeight.SemiBold), color = LanternColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (line.isNotEmpty()) Text(line, style = Type.meta, color = LanternColors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (flag != null) {
            Spacer(Modifier.width(8.dp))
            FlagChip(flag)
        }
    }
}

// ---- Hele kalenderen ----

/** The full calendar on its own route: two days back to 30 ahead, by day. */
@Composable
fun LanternPhoneCalendar(modifier: Modifier = Modifier, bottomInset: Dp = 0.dp) {
    val navigator = LocalLanternNavigator.current
    val vm = koinViewModel<LanternCalendarViewModel>(key = "lantern-calendar")
    val state by vm.state.collectAsState()
    val feedback = rememberFeedbackController()
    val actions = remember(navigator, feedback) {
        AgendaActions(
            open = { entry ->
                val card = entry.card
                navigator.go(ActionRouter.route(card), null, card.artwork.backdrop ?: card.artwork.poster, card.artwork.thumbHash)
            },
            longPress = { entry -> feedback.open(entry.card, null) },
            play = { entry -> CalendarAgenda.playIntent(entry)?.let { navigator.go(it) } },
        )
    }
    PhoneCalendarContent(state, actions, onBack = navigator::back, onRetry = vm::retry, modifier = modifier, bottomInset = bottomInset)
    FeedbackSheets(feedback)
}

/**
 * The calendar as an agenda: a sticky day header ("I dag · Lør 26. dec"),
 * then each episode or release with its still, "S2:E5 · Titel", the time
 * and a chip ("Se nu" when it has aired and is on the server). Opens at today;
 * the two days before sit above it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PhoneCalendarContent(
    state: CalendarUiState,
    actions: AgendaActions,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
) {
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val today = LocalToday.current()
    val lang = currentLanguage()
    val days = remember(state.calendar, today) { CalendarAgenda.days(state.calendar, today) }
    Column(modifier.fillMaxSize().background(LanternColors.background).padding(top = statusTop)) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            val back = stringResource(CoreR.string.hyg_cal_back)
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .semantics { contentDescription = back }
                    .combinedClickable(role = Role.Button, onClick = onBack),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = LanternColors.text) }
            Spacer(Modifier.width(4.dp))
            Text(stringResource(CoreR.string.hyg_w_calendar), style = Type.headline, color = LanternColors.text)
        }
        when {
            days.isEmpty() && state.loading -> Column(Modifier.padding(Gutter), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(5) { Box(Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(12.dp)).background(LanternColors.surface2)) }
            }
            days.isEmpty() && state.failure != null -> ErrorState(state.failure, onRetry, Modifier.fillMaxSize())
            days.isEmpty() -> CalendarEmpty()
            else -> {
                // Open near today: the last few things that just aired stay in view above it.
                val start = remember(days, today) { (CalendarAgenda.firstIndexFrom(days, today) - JustAiredShown).coerceAtLeast(0) }
                val listState = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = start)
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(bottom = bottomInset + 32.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    days.forEach { day ->
                        stickyHeader(key = "day:${day.date}", contentType = "day") { DayHeader(day, today, lang) }
                        items(day.entries, key = { "${day.date}|" + CalendarAgenda.key(it) }, contentType = { "entry" }) { entry ->
                            AgendaEntry(entry, actions)
                        }
                    }
                }
            }
        }
    }
}

/** Lines of what just aired kept in view above today when the calendar opens. */
private const val JustAiredShown = 3

@Composable
private fun DayHeader(day: AgendaDay, today: LocalDate, lang: String) {
    val isToday = day.date == today
    Text(
        dayHeading(day.date, today, lang),
        style = Type.rowTitle.copy(fontSize = 16.sp),
        color = if (isToday) LanternColors.accent else if (day.date.isBefore(today)) LanternColors.textMuted else LanternColors.text,
        modifier = Modifier
            .fillMaxWidth()
            .background(LanternColors.background.copy(alpha = 0.96f))
            .padding(horizontal = Gutter, vertical = 10.dp)
            .semantics { heading() },
    )
}

/** One episode or release: still, series, "S2:E5 · Titel", time and chip; a play button when it can play. */
@Composable
private fun AgendaEntry(entry: CalendarEntry, actions: AgendaActions) {
    val time = CalendarAgenda.timeLabel(entry)
    val line = entryLine(entry)
    val flag = CalendarAgenda.flag(entry)
    val unknownTime = stringResource(CoreR.string.hyg_cal_all_day)
    Row(
        Modifier
            .fillMaxWidth()
            .tileClicks(
                listOfNotNull(entry.card.title, line, time).joinToString(", "),
                onClick = { actions.open(entry) },
                onLongPress = actions.longPress?.let { long -> { long(entry) } },
            )
            .padding(horizontal = Gutter, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HygImage(
            entry.still ?: entry.card.artwork.backdrop ?: entry.card.artwork.poster,
            entry.card.artwork.thumbHash,
            entry.card.title,
            Modifier.size(120.dp, 68.dp).clip(RoundedCornerShape(8.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(entry.card.title, style = Type.body.copy(fontWeight = FontWeight.SemiBold), color = LanternColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (line.isNotEmpty()) Text(line, style = Type.meta, color = LanternColors.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(time ?: unknownTime, style = Type.label, color = if (time != null) LanternColors.text else LanternColors.textFaint)
                flag?.let { FlagChip(it) }
            }
        }
        if (flag == CalendarAgenda.Flag.WATCH_NOW) {
            val play = stringResource(CoreR.string.hyg_cal_play, entry.card.title)
            Box(
                Modifier
                    .padding(start = 8.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(LanternColors.accent)
                    .semantics { contentDescription = play }
                    .combinedClickable(role = Role.Button, onClick = { actions.play(entry) }),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.PlayArrow, null, tint = LanternColors.background) }
        }
    }
}

@Composable
private fun CalendarEmpty() {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Rounded.CalendarMonth, null, tint = LanternColors.textFaint, modifier = Modifier.size(44.dp))
        Spacer(Modifier.height(12.dp))
        Text(stringResource(CoreR.string.hyg_cal_empty), style = Type.body, color = LanternColors.textMuted, textAlign = TextAlign.Center)
    }
}
