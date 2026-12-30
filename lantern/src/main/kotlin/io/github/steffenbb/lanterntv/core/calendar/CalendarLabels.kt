package io.github.steffenbb.lanterntv.core.calendar

import androidx.annotation.StringRes
import io.github.steffenbb.lanterntv.core.R

/** The chip text of a [CalendarAgenda.Flag]. */
@StringRes
fun CalendarAgenda.Flag.label(): Int = when (this) {
    CalendarAgenda.Flag.WATCH_NOW -> R.string.hyg_cal_watch_now
    CalendarAgenda.Flag.NEW_SERIES -> R.string.hyg_cal_new_series
    CalendarAgenda.Flag.NEW_SEASON -> R.string.hyg_cal_new_season
    CalendarAgenda.Flag.FINALE -> R.string.hyg_cal_finale
    CalendarAgenda.Flag.MID_SEASON_FINALE -> R.string.hyg_cal_mid_season_finale
}
