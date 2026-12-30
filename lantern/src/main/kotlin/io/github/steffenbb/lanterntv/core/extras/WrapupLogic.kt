package io.github.steffenbb.lanterntv.core.extras

import io.github.steffenbb.lanterntv.api.model.WrappedSlide
import java.time.LocalDate

/** Which recap Hjem offers: the year's Wrapped from 1 to 14 January, a month's recap from the 1st to the 5th. */
data class WrapupOffer(val year: Int, val month: Int?) {
    /** Remembers a put-away card ("wrapped:2026", "month:2026-11"). */
    val key: String get() = if (month == null) "wrapped:$year" else "month:$year-${month.toString().padStart(2, '0')}"

    companion object {
        const val WRAPPED_LAST_DAY = 14
        const val MONTH_LAST_DAY = 5

        /** The offer on [date], or null. Early January offers the year before, not December. */
        fun at(date: LocalDate): WrapupOffer? = when {
            date.monthValue == 1 && date.dayOfMonth <= WRAPPED_LAST_DAY -> WrapupOffer(date.year - 1, null)
            date.dayOfMonth <= MONTH_LAST_DAY -> date.minusMonths(1).let { WrapupOffer(it.year, it.monthValue) }
            else -> null
        }

        /** The latest full month and year to open from Min side / the profile menu (any day). */
        fun lastMonth(date: LocalDate): WrapupOffer = date.minusMonths(1).let { WrapupOffer(it.year, it.monthValue) }

        /** The year Wrapped is about: last year in January, else this year so far. */
        fun wrappedYear(date: LocalDate): Int = if (date.monthValue == 1) date.year - 1 else date.year
    }
}

/** How a recap's slides are shown, one per screen. */
object WrapupSlides {
    /** Kinds drawn as a big number ([WrappedSlide.value]) with a unit. */
    val NUMBER_KINDS = setOf("total", "streak", "binge", "milestone", "friend")

    /** Kinds the apps know how to draw; others still show their title and text. */
    val KNOWN = setOf(
        "total", "top_movies", "top_series", "top_titles", "genres", "best_month", "binge", "streak",
        "weekday", "first", "last", "person", "director", "friend", "milestone",
    )

    /** The slides worth a screen, in the server's order, each kind once; the total first. */
    fun prepare(slides: List<WrappedSlide>): List<WrappedSlide> {
        val kept = slides
            .filter { !it.text.isNullOrBlank() || !it.value.isNullOrBlank() || it.cards.isNotEmpty() }
            .distinctBy { it.kind }
        val total = kept.firstOrNull { it.kind == "total" }
        return listOfNotNull(total) + kept.filter { it !== total }
    }

    /** The big number of a slide, when it has one worth drawing large. */
    fun bigNumber(slide: WrappedSlide): String? =
        slide.value?.takeIf { slide.kind in NUMBER_KINDS || slide.kind == "weekday" || slide.kind == "person" || slide.kind == "director" }
            ?.takeIf { it.isNotBlank() && it.all(Char::isDigit) }

    /** The slide to start on after [index] moves by [delta], clamped. */
    fun move(index: Int, delta: Int, count: Int): Int = (index + delta).coerceIn(0, (count - 1).coerceAtLeast(0))
}
