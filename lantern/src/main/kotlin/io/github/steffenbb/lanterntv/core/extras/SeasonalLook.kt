package io.github.steffenbb.lanterntv.core.extras

import java.time.LocalDate
import java.time.Month
import java.time.MonthDay

/** The Danish seasons Lantern decorates for ("Sæsonpynt"). */
enum class Festive {
    /** 1–26 December: gentle snow. */
    JUL,

    /** 28 December – 2 January: a few fireworks sparks. */
    NYTAAR,

    /** The week up to fastelavnssøndag (49 days before Easter) and its Monday: confetti. */
    FASTELAVN,

    /** Palm Sunday to 2nd Easter Day: pale yellow petals. */
    PAASKE,

    /** 21–24 June: drifting embers from the bonfire. */
    SANKTHANS,

    /** 25–31 October: a few falling leaves in pumpkin orange. */
    HALLOWEEN,
}

/** When the seasonal look shows, and whether it may. */
object SeasonalLook {
    /** The season [date] falls in, or null. */
    fun at(date: LocalDate): Festive? {
        val day = MonthDay.from(date)
        return when {
            day in MonthDay.of(Month.DECEMBER, 1)..MonthDay.of(Month.DECEMBER, 26) -> Festive.JUL
            day >= MonthDay.of(Month.DECEMBER, 28) || day <= MonthDay.of(Month.JANUARY, 2) -> Festive.NYTAAR
            day in MonthDay.of(Month.OCTOBER, 25)..MonthDay.of(Month.OCTOBER, 31) -> Festive.HALLOWEEN
            day in MonthDay.of(Month.JUNE, 21)..MonthDay.of(Month.JUNE, 24) -> Festive.SANKTHANS
            else -> {
                val easter = easterSunday(date.year)
                val fastelavn = easter.minusDays(49)
                when {
                    !date.isBefore(fastelavn.minusDays(6)) && !date.isAfter(fastelavn.plusDays(1)) -> Festive.FASTELAVN
                    !date.isBefore(easter.minusDays(7)) && !date.isAfter(easter.plusDays(1)) -> Festive.PAASKE
                    else -> null
                }
            }
        }
    }

    /** What shows: [at] when the setting is on, not in Calm mode and not on a low-RAM device. */
    fun showing(date: LocalDate, setting: Boolean, calm: Boolean, lowRam: Boolean): Festive? =
        if (!setting || calm || lowRam) null else at(date)

    /** Easter Sunday of [year] (the anonymous Gregorian computus). */
    fun easterSunday(year: Int): LocalDate {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = (h + l - 7 * m + 114) % 31 + 1
        return LocalDate.of(year, month, day)
    }
}
