package io.github.steffenbb.lanterntv.core.extras.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import io.github.steffenbb.lanterntv.api.model.WrappedSlide
import io.github.steffenbb.lanterntv.core.R
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

/** The app's language for dates: English on an English device, otherwise Danish (the default resources). */
@Composable
fun appLocale(): Locale {
    val device = LocalConfiguration.current.locales[0]
    return if (device.language == "en") Locale.ENGLISH else Locale.forLanguageTag("da")
}

/** "november" (Danish) / "November" for month [month] (1–12). */
fun monthName(month: Int, locale: Locale): String = Month.of(month).getDisplayName(TextStyle.FULL_STANDALONE, locale)

/** "Dit 2026" / "Din november". */
@Composable
fun wrapupTitle(year: Int, month: Int?): String =
    if (month == null) stringResource(R.string.hyg_x_wrapped, year) else stringResource(R.string.hyg_x_month, monthName(month, appLocale()))

/** The unit under a slide's big number ("timer", "dage i træk" …), or null. */
@Composable
fun slideUnit(slide: WrappedSlide): String? = when (slide.kind) {
    "total" -> stringResource(R.string.hyg_x_unit_hours)
    "streak" -> stringResource(R.string.hyg_x_unit_days)
    "binge" -> stringResource(R.string.hyg_x_unit_episodes)
    "friend" -> stringResource(R.string.hyg_x_unit_percent)
    "weekday" -> stringResource(R.string.hyg_x_unit_viewings)
    "person", "director" -> stringResource(R.string.hyg_x_unit_titles)
    "milestone" -> stringResource(R.string.hyg_x_unit_milestone)
    else -> null
}

/** The big number as drawn: "87 %" for a friend's agreement. */
fun slideNumber(slide: WrappedSlide, number: String): String = if (slide.kind == "friend") "$number %" else number
