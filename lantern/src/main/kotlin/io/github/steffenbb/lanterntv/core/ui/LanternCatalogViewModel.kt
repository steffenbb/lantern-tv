package io.github.steffenbb.lanterntv.core.ui

import androidx.lifecycle.viewModelScope
import io.github.steffenbb.lanterntv.api.model.Filter
import io.github.steffenbb.lanterntv.api.model.Genre
import io.github.steffenbb.lanterntv.core.data.BrowseMemory
import io.github.steffenbb.lanterntv.core.data.BrowseRepository
import io.github.steffenbb.lanterntv.core.data.FeedbackRepository
import io.github.steffenbb.lanterntv.core.data.GenresRepository
import io.github.steffenbb.lanterntv.core.data.ImpressionReporter
import io.github.steffenbb.lanterntv.core.net.LanternResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import io.github.steffenbb.lanterntv.core.ui.LanternBrowseViewModel.Companion.PAGE_SIZE

/**
 * Film or Serier as one sortable, filterable grid over the whole catalog of
 * [type] ("movie" or "tv"), from `GET /v1/catalog/{type}`. Everything of
 * [LanternBrowseViewModel] (sorts incl. POPULAR, filters, facets, paging,
 * remembered per type) plus the genre chips across the top.
 *
 * [initialGenre] (from a genre tile) starts with that genre chosen and no
 * other genre; null ("Alle film") starts with no genre. The other remembered
 * filters and the sort apply either way.
 */
class LanternCatalogViewModel(
    val type: String,
    val initialGenre: String?,
    browse: BrowseRepository,
    private val genresRepository: GenresRepository,
    feedback: FeedbackRepository,
    impressions: ImpressionReporter,
    memory: BrowseMemory?,
    pageSize: Int = PAGE_SIZE,
    /** Opens with these filters (Min liste opens on `onMyList = true`, with no full-catalog flash). */
    initialFilter: Filter? = null,
    /** Opens with this sort (Min liste: [io.github.steffenbb.lanterntv.api.model.Sort.LIST_ADDED]). */
    initialSort: io.github.steffenbb.lanterntv.api.model.Sort? = null,
) : LanternBrowseViewModel(
    source = BrowseSource.Catalog(type),
    browse = browse,
    feedback = feedback,
    impressions = impressions,
    memory = memory,
    initialGenres = setOfNotNull(initialGenre),
    pageSize = pageSize,
    initialFilter = initialFilter,
    initialSort = initialSort,
) {
    private val _genres = MutableStateFlow(genresRepository.cached(type)?.genres.orEmpty())

    /** The genre chips, most titles first as the server sends them. */
    val genres: StateFlow<List<Genre>> = _genres.asStateFlow()

    init {
        if (_genres.value.isEmpty()) loadGenres()
    }

    /** A genre chip: shows only [genre]; null ("Alle") shows every genre. */
    fun selectGenre(genre: String?) {
        val genres = setOfNotNull(genre)
        if (appliedFilter.genres == genres) return
        updateFilter { it.copy(genres = genres) }
    }

    /** The one genre chosen, for the chips; null for none or several. */
    fun selectedGenre(): String? = appliedFilter.genres.singleOrNull()

    private fun loadGenres() {
        viewModelScope.launch {
            val result = genresRepository.genres(type)
            if (result is LanternResult.Ok) _genres.value = result.value.genres
        }
    }
}
