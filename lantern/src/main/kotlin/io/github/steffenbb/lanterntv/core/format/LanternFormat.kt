package io.github.steffenbb.lanterntv.core.format

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Small facts in Danish ("da", the default) or English ("en"), written the
 * way lantern-tv-api writes a card's `meta`, so app-made text matches it.
 */
object LanternFormat {
    private fun en(lang: String) = lang.lowercase().startsWith("en")

    /** "1 t 52 min" / "1 h 52 min", "45 min", "2 t". */
    fun runtime(minutes: Int, lang: String = "da"): String {
        val total = minutes.coerceAtLeast(0)
        val h = total / 60
        val m = total % 60
        val hourUnit = if (en(lang)) "h" else "t"
        return when {
            h == 0 -> "$m min"
            m == 0 -> "$h $hourUnit"
            else -> "$h $hourUnit $m min"
        }
    }

    /** "S2:E5"; "E5" without a season; null without an episode. */
    fun episodeCode(season: Int?, episode: Int?): String? = when {
        season != null && episode != null -> "S$season:E$episode"
        episode != null -> "E$episode"
        else -> null
    }

    /** "12 min tilbage" / "12 min left"; at least one minute. */
    fun timeLeft(minutes: Int, lang: String = "da"): String =
        runtime(minutes.coerceAtLeast(1), lang) + if (en(lang)) " left" else " tilbage"

    /** [timeLeft] from a position and duration in seconds; null when done or unknown. */
    fun timeLeft(positionSeconds: Double?, durationSeconds: Double?, lang: String = "da"): String? {
        if (positionSeconds == null || durationSeconds == null || durationSeconds <= 0) return null
        val left = ceil((durationSeconds - positionSeconds) / 60.0).toInt()
        return if (left > 0) timeLeft(left, lang) else null
    }

    /**
     * Danish age ratings, spelt out: "A" → "Tilladt for alle" / "All ages",
     * "7" → "Fra 7 år" / "7+". Other ratings (a source's own) pass through.
     */
    /**
     * An age filter's label: the highest rating shown. "A" → "Tilladt for alle" /
     * "All ages", "11" → "Op til 11 år" / "Up to 11".
     */
    fun ageUpTo(rating: String?, lang: String = "da"): String? {
        val value = rating?.trim()?.ifEmpty { null } ?: return null
        return when {
            value.equals("A", ignoreCase = true) -> if (en(lang)) "All ages" else "Tilladt for alle"
            value.toIntOrNull() != null -> if (en(lang)) "Up to $value" else "Op til $value år"
            else -> value
        }
    }

    fun ageRating(rating: String?, lang: String = "da"): String? {
        val value = rating?.trim()?.ifEmpty { null } ?: return null
        return when {
            value.equals("A", ignoreCase = true) -> if (en(lang)) "All ages" else "Tilladt for alle"
            value.toIntOrNull() != null -> if (en(lang)) "$value+" else "Fra $value år"
            else -> value
        }
    }

    /** The short badge for an age rating: "A", "7", "11", "15". */
    fun ageBadge(rating: String?): String? = rating?.trim()?.ifEmpty { null }?.uppercase(Locale.ROOT)

    /** A score with one decimal: "7,8" / "7.8"; "8" for a whole number. */
    fun score(value: Float?, lang: String = "da"): String? {
        value ?: return null
        val tenths = (value * 10).roundToInt()
        val text = if (tenths % 10 == 0) (tenths / 10).toString() else "${tenths / 10}.${tenths % 10}"
        return if (en(lang)) text else text.replace('.', ',')
    }

    /** "92 % match" / "92% match". */
    fun match(percent: Int?, lang: String = "da"): String? =
        percent?.let { if (en(lang)) "$it% match" else "$it % match" }

    /** "1 titel", "24 titler" / "1 title", "24 titles". */
    fun titleCount(count: Int, lang: String = "da"): String = when {
        en(lang) -> if (count == 1) "1 title" else "$count titles"
        else -> if (count == 1) "1 titel" else "$count titler"
    }

    /** "Sæson 2" / "Season 2". */
    fun season(number: Int, lang: String = "da"): String =
        if (number == 0) (if (en(lang)) "Specials" else "Ekstramateriale")
        else (if (en(lang)) "Season $number" else "Sæson $number")

    // --- dates (Card.date, ISO 8601, on "Nyt og kommende") ---

    /**
     * The calendar day of an ISO 8601 date or time as lantern-tv-api sends
     * it ("2027-01-03", "2027-01-03T20:00:00Z", "…+01:00", or a local time),
     * in [zone]; null when missing or unreadable.
     */
    fun parseDate(iso: String?, zone: ZoneId = ZoneId.systemDefault()): LocalDate? {
        val text = iso?.trim()?.ifEmpty { null } ?: return null
        if (text.length == 10) return runCatching { LocalDate.parse(text) }.getOrNull()
        runCatching { return OffsetDateTime.parse(text).atZoneSameInstant(zone).toLocalDate() }
        runCatching { return java.time.Instant.parse(text).atZone(zone).toLocalDate() }
        runCatching { return LocalDateTime.parse(text).toLocalDate() }
        return runCatching { LocalDate.parse(text.take(10)) }.getOrNull()
    }

    /** "Fre 3. jan" / "Fri 3 Jan". */
    fun shortDate(date: LocalDate, lang: String = "da"): String {
        val english = en(lang)
        val locale = if (english) Locale.ENGLISH else Locale.forLanguageTag("da")
        val day = date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).trimEnd('.').replaceFirstChar { it.titlecase(locale) }
        val month = date.month.getDisplayName(TextStyle.SHORT, locale).trimEnd('.')
        return if (english) "$day ${date.dayOfMonth} ${month.replaceFirstChar { it.titlecase(locale) }}"
        else "$day ${date.dayOfMonth}. ${month.lowercase(locale)}"
    }

    /** Days from [today] to [date]; negative when it has passed. */
    fun daysUntil(date: LocalDate, today: LocalDate): Long = ChronoUnit.DAYS.between(today, date)

    /**
     * A date chip: "I dag", "I morgen", "I går" (Today, Tomorrow,
     * Yesterday), else "Fre 3. jan" / "Fri 3 Jan".
     */
    fun dayLabel(date: LocalDate, today: LocalDate, lang: String = "da"): String = when (daysUntil(date, today)) {
        0L -> if (en(lang)) "Today" else "I dag"
        1L -> if (en(lang)) "Tomorrow" else "I morgen"
        -1L -> if (en(lang)) "Yesterday" else "I går"
        else -> shortDate(date, lang)
    }

    /**
     * How far off [date] is: "I dag", "I morgen", "om 3 dage" / "Today",
     * "Tomorrow", "in 3 days"; null once it has passed.
     */
    fun countdown(date: LocalDate, today: LocalDate, lang: String = "da"): String? {
        val days = daysUntil(date, today)
        return when {
            days < 0 -> null
            days == 0L -> if (en(lang)) "Today" else "I dag"
            days == 1L -> if (en(lang)) "Tomorrow" else "I morgen"
            else -> if (en(lang)) "in $days days" else "om $days dage"
        }
    }

    /** How long ago [date] was: "I dag", "I går", "for 3 dage siden" / "3 days ago"; null in the future. */
    fun ago(date: LocalDate, today: LocalDate, lang: String = "da"): String? {
        val days = -daysUntil(date, today)
        return when {
            days < 0 -> null
            days == 0L -> if (en(lang)) "Today" else "I dag"
            days == 1L -> if (en(lang)) "Yesterday" else "I går"
            else -> if (en(lang)) "$days days ago" else "for $days dage siden"
        }
    }
}
