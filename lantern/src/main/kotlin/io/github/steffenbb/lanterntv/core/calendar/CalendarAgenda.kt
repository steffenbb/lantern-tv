package io.github.steffenbb.lanterntv.core.calendar

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import io.github.steffenbb.lanterntv.api.model.Calendar
import io.github.steffenbb.lanterntv.api.model.CalendarDay
import io.github.steffenbb.lanterntv.api.model.CalendarEntry
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.core.format.LanternFormat
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import io.github.steffenbb.lanterntv.core.nav.PlayKind
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId

/** One day of the calendar and what airs or comes out on it, in air order. */
@Immutable
data class AgendaDay(val date: LocalDate, val entries: List<CalendarEntry>)

/**
 * "Denne uge" on Nyt og kommende: the next seven days' entries (at most
 * [CalendarAgenda.WEEK_MOST]) and how many more there are, for the compact
 * block; [later] says whether anything comes after the week.
 */
@Immutable
data class CalendarWeek(val days: List<AgendaDay> = emptyList(), val more: Int = 0, val later: Boolean = false) {
    val isEmpty: Boolean get() = days.isEmpty()
    val size: Int get() = days.sumOf { it.entries.size }
}

/** The week block's entries, given by the page that shows the calendar row. */
val LocalCalendarWeek = compositionLocalOf { CalendarWeek() }

/**
 * The calendar as a schedule (`GET /v1/calendar`): episodes and releases by
 * day, rather than a row of the same posters as "Kommer snart". Kommer snart
 * shows titles; the calendar shows what airs when.
 */
object CalendarAgenda {
    const val KIND = "calendar"
    const val ROW_ID = "calendar"

    /** Days ahead the calendar covers, and days back (what just aired, playable when on the server). */
    const val DAYS = 30
    const val DAYS_BACK = 2

    /** The page's block: the next seven days, at most six entries. */
    const val WEEK_DAYS = 7
    const val WEEK_MOST = 6

    private val episodeMeta = Regex("""^S(\d+):E(\d+)$""")

    /** A day's entries: the server's, or (an older server) made from its cards. */
    fun entries(day: CalendarDay): List<CalendarEntry> =
        day.entries.ifEmpty { day.items.map { fromCard(it, day.date) } }

    /** An older server's card as an entry: its "S2:E5" meta gives the numbers. */
    fun fromCard(card: Card, dayDate: String): CalendarEntry {
        val numbers = card.meta.firstNotNullOfOrNull { episodeMeta.matchEntire(it.trim()) }
        val date = card.date ?: dayDate
        return CalendarEntry(
            card = card.copy(date = date),
            kind = if (card.kind == CardKind.MOVIE) CalendarEntry.MOVIE else CalendarEntry.EPISODE,
            date = date,
            season = numbers?.groupValues?.get(1)?.toIntOrNull(),
            episode = numbers?.groupValues?.get(2)?.toIntOrNull(),
        )
    }

    /** The entry's day in [zone]. */
    fun dayOf(entry: CalendarEntry, zone: ZoneId = ZoneId.systemDefault()): LocalDate? =
        LanternFormat.parseDate(entry.date, zone)

    /** The clock time in [zone], when the server knows it; null for a day-only date. */
    fun timeOf(entry: CalendarEntry, zone: ZoneId = ZoneId.systemDefault()): LocalTime? {
        if (!entry.timeKnown) return null
        val text = entry.date.trim()
        if (text.length <= 10) return null
        runCatching { return OffsetDateTime.parse(text).atZoneSameInstant(zone).toLocalTime() }
        runCatching { return Instant.parse(text).atZone(zone).toLocalTime() }
        return runCatching { LocalDateTime.parse(text).toLocalTime() }.getOrNull()
    }

    /** "21:00", or null without a known time. */
    fun timeLabel(entry: CalendarEntry, zone: ZoneId = ZoneId.systemDefault()): String? =
        timeOf(entry, zone)?.let { "%02d:%02d".format(it.hour, it.minute) }

    /** "S2:E5" ("E5" without a season), null for a film. */
    fun episodeCode(entry: CalendarEntry): String? = when {
        entry.kind == CalendarEntry.MOVIE -> null
        entry.season != null && entry.episode != null -> "S${entry.season}:E${entry.episode}"
        entry.episode != null -> "E${entry.episode}"
        else -> null
    }

    /** What is special about an entry, shown as a small chip. */
    enum class Flag { WATCH_NOW, NEW_SERIES, NEW_SEASON, FINALE, MID_SEASON_FINALE }

    fun flag(entry: CalendarEntry): Flag? = when {
        playIntent(entry) != null -> Flag.WATCH_NOW
        entry.premiere && entry.season == 1 -> Flag.NEW_SERIES
        entry.premiere -> Flag.NEW_SEASON
        entry.episodeType == "finale" -> Flag.FINALE
        entry.episodeType == "mid_season" -> Flag.MID_SEASON_FINALE
        else -> null
    }

    /** What the Play key or "Se nu" starts: an aired episode or film on the server. */
    fun playIntent(entry: CalendarEntry): NavIntent.Play? {
        val id = entry.playId?.takeIf { it.isNotBlank() && entry.aired } ?: return null
        return NavIntent.Play(id, if (entry.kind == CalendarEntry.MOVIE) PlayKind.MOVIE else PlayKind.EPISODE)
    }

    /** A stable key for lists. */
    fun key(entry: CalendarEntry): String = "${entry.card.id}|${entry.date}|${entry.season}|${entry.episode}"

    /**
     * Every entry from [from] to [until] (both included; null: no end), by
     * day in [zone], each day in air order (known times first by time, then
     * those with only a day), each entry once.
     */
    fun days(
        calendar: Calendar?,
        today: LocalDate,
        zone: ZoneId = ZoneId.systemDefault(),
        from: LocalDate = today.minusDays(DAYS_BACK.toLong()),
        until: LocalDate? = null,
    ): List<AgendaDay> {
        if (calendar == null) return emptyList()
        val byDay = sortedMapOf<LocalDate, MutableList<CalendarEntry>>()
        val seen = HashSet<String>()
        for (day in calendar.days) {
            val fallback = LanternFormat.parseDate(day.date, zone)
            for (entry in entries(day)) {
                val date = dayOf(entry, zone) ?: fallback ?: continue
                if (date.isBefore(from) || (until != null && date.isAfter(until))) continue
                if (!seen.add(key(entry))) continue
                byDay.getOrPut(date) { mutableListOf() } += entry
            }
        }
        return byDay.map { (date, entries) ->
            AgendaDay(date, entries.sortedWith(compareBy({ timeOf(it, zone) == null }, { timeOf(it, zone) ?: LocalTime.MIDNIGHT })))
        }
    }

    /**
     * The page's "Denne uge": today and the six days after, at most [most]
     * entries. Films that "Kommer snart" already shows ([coming], card ids)
     * are left out: there they are titles, here they would only repeat.
     */
    fun week(
        calendar: Calendar?,
        today: LocalDate,
        coming: Set<String> = emptySet(),
        zone: ZoneId = ZoneId.systemDefault(),
        most: Int = WEEK_MOST,
    ): CalendarWeek {
        val end = today.plusDays((WEEK_DAYS - 1).toLong())
        val all = days(calendar, today, zone, from = today, until = end)
            .map { day -> day.copy(entries = day.entries.filterNot { it.kind == CalendarEntry.MOVIE && it.card.id in coming }) }
            .filter { it.entries.isNotEmpty() }
        val later = days(calendar, today, zone, from = end.plusDays(1)).isNotEmpty()
        var left = most
        val shown = all.mapNotNull { day ->
            if (left <= 0) return@mapNotNull null
            val taken = day.entries.take(left)
            left -= taken.size
            day.copy(entries = taken)
        }
        val total = all.sumOf { it.entries.size }
        return CalendarWeek(shown, more = total - shown.sumOf { it.entries.size }, later = later)
    }

    /**
     * The index of [today]'s day (or the first after it) in a list that draws
     * each day as a header followed by its entries; 0 when all are past.
     */
    fun firstIndexFrom(days: List<AgendaDay>, today: LocalDate): Int {
        var index = 0
        for (day in days) {
            if (!day.date.isBefore(today)) return index
            index += 1 + day.entries.size
        }
        return 0
    }

    /** Card ids of the page's "Kommer snart" rows. */
    fun comingIds(rows: List<Row>): Set<String> =
        rows.filter { it.kind == "upcoming" || it.kind == "coming" || it.style == Style.COMING }
            .flatMapTo(HashSet()) { row -> row.items.map { it.id } }

    /**
     * The page's place for the week block: a row of [KIND] whose cards are
     * the titles in it (what the page reports as seen); the block draws
     * [LocalCalendarWeek]. Null when the calendar has nothing at all (from
     * [CalendarAgenda.DAYS_BACK] days back); a quiet week still gets the row,
     * with its "Hele kalenderen" link, when something comes later.
     */
    fun row(calendar: Calendar?, title: String, week: CalendarWeek, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Row? {
        val cards = week.days.flatMap { day -> day.entries.map { it.card } }.distinctBy { it.id }
            .ifEmpty {
                days(calendar, today, zone, from = today).flatMap { day -> day.entries.map { it.card } }.distinctBy { it.id }.take(WEEK_MOST)
            }
        if (cards.isEmpty()) return null
        return Row(id = ROW_ID, kind = KIND, style = Style.LANDSCAPE, title = title, items = cards, browsable = false)
    }

    /** A page's rows with the week block after "Kommer snart", and the week it draws. */
    @Immutable
    data class OnPage(val rows: List<Row>, val week: CalendarWeek)

    fun onPage(rows: List<Row>, calendar: Calendar?, title: String, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): OnPage {
        val week = week(calendar, today, comingIds(rows), zone)
        return OnPage(insert(rows, row(calendar, title, week, today, zone)), week)
    }

    /** [rows] with the calendar row after the "upcoming" row (else first). */
    fun insert(rows: List<Row>, calendar: Row?): List<Row> {
        if (calendar == null || rows.any { it.id == calendar.id }) return rows
        val at = rows.indexOfFirst { it.kind == "upcoming" }.let { if (it < 0) 0 else it + 1 }
        return rows.take(at) + calendar + rows.drop(at)
    }
}
