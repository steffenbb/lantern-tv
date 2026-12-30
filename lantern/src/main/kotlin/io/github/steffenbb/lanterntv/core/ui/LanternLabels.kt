package io.github.steffenbb.lanterntv.core.ui

import androidx.annotation.StringRes
import io.github.steffenbb.lanterntv.api.model.Sort
import io.github.steffenbb.lanterntv.api.model.Watched
import io.github.steffenbb.lanterntv.core.R
import io.github.steffenbb.lanterntv.core.net.ApiFailure

/** String resources for model values, so phone and TV say the same. */
object LanternLabels {
    @StringRes
    fun sort(sort: Sort): Int = when (sort) {
        Sort.RECOMMENDED -> R.string.hyg_sort_recommended
        Sort.MATCH -> R.string.hyg_sort_match
        Sort.ADDED -> R.string.hyg_sort_added
        Sort.RELEASED -> R.string.hyg_sort_released
        Sort.RATING -> R.string.hyg_sort_rating
        Sort.FRIENDS -> R.string.hyg_sort_friends
        Sort.SHORTEST -> R.string.hyg_sort_shortest
        Sort.LONGEST -> R.string.hyg_sort_longest
        Sort.TITLE -> R.string.hyg_sort_title
        Sort.POPULAR -> R.string.hyg_sort_popular
        Sort.ROTTEN_TOMATOES -> R.string.hyg_sort_rt
        Sort.IMDB -> R.string.hyg_sort_imdb
        Sort.LIST_ADDED -> R.string.hyg_sort_list_added
    }

    @StringRes
    fun watched(watched: Watched): Int = when (watched) {
        Watched.ANY -> R.string.hyg_filter_watched_any
        Watched.UNWATCHED -> R.string.hyg_filter_watched_unwatched
        Watched.STARTED -> R.string.hyg_filter_watched_started
        Watched.WATCHED -> R.string.hyg_filter_watched_watched
    }

    /** "4k", "hdr", "dolby_vision" → label; null for an unknown quality. */
    @StringRes
    fun quality(value: String): Int? = when (value) {
        "4k" -> R.string.hyg_filter_quality_4k
        "hdr" -> R.string.hyg_filter_quality_hdr
        "dolby_vision" -> R.string.hyg_filter_quality_dolby_vision
        else -> null
    }

    /** A country code ("DK") in [locale]'s words ("Danmark"); the code itself when unknown. */
    fun country(code: String, locale: java.util.Locale = java.util.Locale.getDefault()): String =
        runCatching { java.util.Locale.Builder().setRegion(code.uppercase()).build().getDisplayCountry(locale) }.getOrNull()
            ?.takeIf { it.isNotBlank() && !it.equals(code, ignoreCase = true) } ?: code.uppercase()

    /** A language code ("da") in [locale]'s words, capitalised ("Dansk"). */
    fun language(code: String, locale: java.util.Locale = java.util.Locale.getDefault()): String =
        java.util.Locale.forLanguageTag(code).getDisplayLanguage(locale)
            .takeIf { it.isNotBlank() }?.replaceFirstChar { it.titlecase(locale) } ?: code

    /** Danish age ratings in the order of the filter: "A", "7", "11", "15". */
    val AGE_RATINGS: List<String> = listOf("A", "7", "11", "15")

    /** The label of an age rating: "Tilladt for alle" for "A", else "11+" ([R.string.hyg_age_from]). */
    @StringRes
    fun ageRating(rating: String): Int = if (rating.equals("A", ignoreCase = true)) R.string.hyg_age_all else R.string.hyg_age_from

    /** The one calm line an error screen shows (with "Prøv igen"). */
    @StringRes
    fun failure(failure: ApiFailure): Int = when (failure) {
        ApiFailure.Unauthorized -> R.string.hyg_error_unauthorized
        is ApiFailure.NotFound -> R.string.hyg_error_not_found
        is ApiFailure.Busy -> R.string.hyg_error_busy
        is ApiFailure.Network -> R.string.hyg_error_network
        is ApiFailure.Server -> R.string.hyg_error_generic
    }
}
