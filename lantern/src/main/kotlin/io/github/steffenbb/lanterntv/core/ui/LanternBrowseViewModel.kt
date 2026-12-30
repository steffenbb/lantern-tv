package io.github.steffenbb.lanterntv.core.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.steffenbb.lanterntv.api.model.BrowsePage
import io.github.steffenbb.lanterntv.api.model.BrowseQuery
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Facets
import io.github.steffenbb.lanterntv.api.model.Filter
import io.github.steffenbb.lanterntv.api.model.Sort
import io.github.steffenbb.lanterntv.api.model.Watched
import io.github.steffenbb.lanterntv.core.data.BrowseMemory
import io.github.steffenbb.lanterntv.core.data.BrowseRepository
import io.github.steffenbb.lanterntv.core.data.FeedbackRepository
import io.github.steffenbb.lanterntv.core.data.ImpressionReporter
import io.github.steffenbb.lanterntv.core.nav.ActionRouter
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.net.LanternResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** "Se alle": a row full screen with sort and filters. */
@Immutable
data class BrowseUiState(
    val rowId: String,
    val title: String = "",
    val items: List<Card> = emptyList(),
    /** Titles matching the applied filters (the "%d titler" count). */
    val total: Int = 0,
    val sort: Sort = Sort.RECOMMENDED,
    /** The sorts this row offers, for the sort chip's list. */
    val sorts: List<Sort> = listOf(Sort.RECOMMENDED),
    /** The filters the grid shows. */
    val filter: Filter = Filter(),
    /** The filters being chosen in the sheet, not applied yet. */
    val draft: Filter = Filter(),
    /** Values present in the row with their counts; values with 0 are left out. */
    val facets: Facets = Facets(),
    /** Loading the first page (after open, sort or filter change). */
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val endReached: Boolean = false,
    val failure: ApiFailure? = null,
    /** The sort a fresh grid starts with (RECOMMENDED for rows, POPULAR for the catalog). */
    val defaultSort: Sort = Sort.RECOMMENDED,
) {
    /** Sort or filters differ from a fresh grid: "Nulstil" makes sense. */
    val canReset: Boolean get() = sort != defaultSort || !filter.isEmpty

    /**
     * A new sort or filter is loading over the previous results: the old grid
     * stays, dimmed, until the new first page arrives.
     */
    val refreshing: Boolean get() = loading && items.isNotEmpty()
    val activeFilterCount: Int get() = filterCount(filter)
    val draftChanged: Boolean get() = draft != filter
    val isEmpty: Boolean get() = !loading && items.isEmpty() && failure == null

    companion object {
        /** How many separate filters [filter] sets (each chip counts once). */
        fun filterCount(filter: Filter): Int = listOf(
            filter.kinds.isNotEmpty(),
            filter.genres.isNotEmpty(),
            filter.yearFrom != null || filter.yearTo != null,
            filter.runtimeMinMinutes != null || filter.runtimeMaxMinutes != null,
            filter.languages.isNotEmpty(),
            filter.countries.isNotEmpty(),
            filter.maxAgeRating != null,
            filter.minRating != null,
            filter.watched != Watched.ANY,
            filter.onMyList != null,
            filter.quality.isNotEmpty(),
            filter.friendsSeen != null,
        ).count { it }
    }
}

/** What a grid shows: a row of a page, or the whole catalog of one type. */
sealed interface BrowseSource {
    /** The grid's id for impressions: the row id, or "catalog:movie". */
    val id: String

    /** The key its sort and filters are remembered under in [BrowseMemory]. */
    val memoryKey: String

    val defaultSort: Sort

    /** A row full screen ("Se alle"); [page] is the page it came from, or null. */
    data class PageRow(val rowId: String, val page: String?) : BrowseSource {
        override val id: String get() = rowId
        override val memoryKey: String get() = BrowseMemory.keyForRow(rowId)
        override val defaultSort: Sort get() = Sort.RECOMMENDED
    }

    /** The whole catalog of [type] ("movie" or "tv"). */
    data class Catalog(val type: String) : BrowseSource {
        override val id: String get() = "catalog:$type"
        override val memoryKey: String get() = BrowseMemory.keyForCatalog(type)
        override val defaultSort: Sort get() = Sort.POPULAR
    }

    /** One of the person's lists ("Mine lister"), `GET /v1/lists/{id}`. */
    data class UserList(val listId: String) : BrowseSource {
        override val id: String get() = "list:$listId"
        override val memoryKey: String get() = "list/$listId"
        override val defaultSort: Sort get() = Sort.RECOMMENDED
    }
}

/**
 * The state behind "Se alle" and the catalog grid. The server sorts, filters
 * and pages; this keeps the applied sort and filters, a draft for the filter
 * sheet, and the pages loaded so far. A change of sort or filters starts
 * again from the first page and drops any answer still on its way for the
 * old ones.
 *
 * With a [memory], the grid opens with the sort and filters last used for
 * the same row kind (or catalog type) this session, remembers every change,
 * and [reset] ("Nulstil") forgets them. [initialFilter], when given, replaces
 * the remembered filters' genres.
 */
open class LanternBrowseViewModel(
    val source: BrowseSource,
    private val browse: BrowseRepository,
    private val feedback: FeedbackRepository,
    private val impressions: ImpressionReporter,
    private val memory: BrowseMemory? = null,
    initialGenres: Set<String>? = null,
    private val pageSize: Int = PAGE_SIZE,
    /** The filters the grid opens with, before its first request (Min liste: `onMyList`). */
    initialFilter: Filter? = null,
    /** The sort the grid opens with (Min liste: newest on the list first). */
    initialSort: Sort? = null,
) : ViewModel() {

    /** "Se alle" on [rowId] of [page], without memory (round 1's signature). */
    constructor(
        rowId: String,
        page: String?,
        browse: BrowseRepository,
        feedback: FeedbackRepository,
        impressions: ImpressionReporter,
        pageSize: Int = PAGE_SIZE,
    ) : this(BrowseSource.PageRow(rowId, page), browse, feedback, impressions, null, null, pageSize)

    val rowId: String get() = source.id

    /** The page the row came from ("home", "movie", "tv"), or null. */
    val page: String? get() = (source as? BrowseSource.PageRow)?.page

    private val _state = MutableStateFlow(initialState(source, memory, initialGenres, initialFilter, initialSort))
    private var cursor: String? = null
    private var loadJob: Job? = null

    /** [_state] with hidden cards left out. */
    val state: StateFlow<BrowseUiState> = combine(_state, feedback.hidden) { state, hidden ->
        if (hidden.isEmpty()) state else state.copy(items = state.items.filterNot { it.id in hidden })
    }.stateIn(viewModelScope, SharingStarted.Eagerly, _state.value)

    init {
        reload()
    }

    fun setSort(sort: Sort) {
        if (sort == _state.value.sort) return
        _state.update { it.copy(sort = sort) }
        remember()
        reload()
    }

    /** "Nulstil": the default sort, no filters, and the remembered choice forgotten. */
    fun reset() {
        memory?.forget(source.memoryKey)
        val state = _state.value
        if (!state.canReset && state.draft.isEmpty) return
        _state.update { it.copy(sort = it.defaultSort, filter = Filter(), draft = Filter()) }
        reload()
    }

    /** Change the draft in the filter sheet ([apply] shows it). */
    fun editDraft(change: (Filter) -> Filter) = _state.update { it.copy(draft = change(it.draft)) }

    fun toggleKind(kind: CardKind) = editDraft { it.copy(kinds = it.kinds.toggle(kind)) }
    fun toggleGenre(genre: String) = editDraft { it.copy(genres = it.genres.toggle(genre)) }
    fun toggleLanguage(language: String) = editDraft { it.copy(languages = it.languages.toggle(language)) }
    fun toggleQuality(quality: String) = editDraft { it.copy(quality = it.quality.toggle(quality)) }
    fun toggleCountry(country: String) = editDraft { it.copy(countries = it.countries.toggle(country)) }

    /** A decade from [Facets.decades] (1990 → 1990–1999); null clears it. */
    fun setDecade(decade: Int?) = editDraft { it.copy(yearFrom = decade, yearTo = decade?.let { d -> d + 9 }) }
    fun setRuntime(minMinutes: Int?, maxMinutes: Int?) = editDraft { it.copy(runtimeMinMinutes = minMinutes, runtimeMaxMinutes = maxMinutes) }
    fun setMaxAgeRating(rating: String?) = editDraft { it.copy(maxAgeRating = rating) }
    fun setMinRating(rating: Float?) = editDraft { it.copy(minRating = rating) }
    fun setWatched(watched: Watched) = editDraft { it.copy(watched = watched) }
    fun setOnMyList(value: Boolean?) = editDraft { it.copy(onMyList = value) }
    fun setFriendsSeen(value: Boolean?) = editDraft { it.copy(friendsSeen = value) }

    /** Shows the draft's results. */
    fun apply() {
        val state = _state.value
        if (state.draft == state.filter) return
        _state.update { it.copy(filter = it.draft) }
        remember()
        reload()
    }

    /** Forgets unapplied changes (the sheet was closed). */
    fun discardDraft() = _state.update { it.copy(draft = it.filter) }

    /** Applies [filter] at once (a removable chip, a facet tapped in place). */
    fun applyFilter(filter: Filter) {
        _state.update { it.copy(filter = filter, draft = filter) }
        remember()
        reload()
    }

    /** "Ryd filtre". */
    fun clearFilters() {
        val state = _state.value
        if (state.filter.isEmpty && state.draft.isEmpty) return
        _state.update { it.copy(filter = Filter(), draft = Filter()) }
        remember()
        reload()
    }

    /** The next page; call when the grid is two rows from its end. */
    fun loadMore() {
        val state = _state.value
        if (state.loading || state.loadingMore || state.endReached || state.failure != null) return
        val after = cursor ?: return
        _state.update { it.copy(loadingMore = true) }
        loadJob = viewModelScope.launch {
            val query = BrowseQuery(state.sort, state.filter, after, pageSize)
            when (val result = fetch(query)) {
                is LanternResult.Ok -> {
                    cursor = result.value.cursor
                    _state.update {
                        it.copy(
                            items = (it.items + result.value.items).distinctBy { card -> card.id },
                            total = result.value.total,
                            loadingMore = false,
                            endReached = result.value.cursor == null,
                        )
                    }
                }
                is LanternResult.Err -> _state.update { it.copy(loadingMore = false, failure = result.failure) }
            }
        }
    }

    /** "Prøv igen": the first page again, or the page that failed. */
    fun retry() {
        val state = _state.value
        if (state.items.isEmpty()) {
            reload()
        } else {
            _state.update { it.copy(failure = null) }
            loadMore()
        }
    }

    fun onVisible(ids: Collection<String>) = impressions.visible(rowId, ids)

    fun open(card: Card): NavIntent {
        impressions.opened(rowId, card.id)
        return ActionRouter.route(card, page)
    }

    fun notForMe(card: Card) {
        feedback.notForMe(card.id)
    }

    fun undoNotForMe(card: Card) {
        feedback.undoNotForMe(card.id)
    }

    fun onPause() = impressions.flush()

    override fun onCleared() {
        impressions.flush()
    }

    private suspend fun fetch(query: BrowseQuery) = when (val source = source) {
        is BrowseSource.PageRow -> browse.load(source.rowId, source.page, query)
        is BrowseSource.Catalog -> browse.catalog(source.type, query)
        is BrowseSource.UserList -> browse.list(source.listId, query)
    }

    private fun remember() {
        val state = _state.value
        memory?.remember(source.memoryKey, state.sort, state.filter, state.defaultSort)
    }

    /** Starts again from the first page with the current sort and filters. */
    protected fun reload() {
        loadJob?.cancel()
        cursor = null
        val state = _state.value
        // The old grid stays (dimmed, see [BrowseUiState.refreshing]) until the new first page lands.
        _state.update { it.copy(loading = true, loadingMore = false, endReached = false, failure = null) }
        loadJob = viewModelScope.launch {
            val query = BrowseQuery(state.sort, state.filter, null, pageSize)
            when (val result = fetch(query)) {
                is LanternResult.Ok -> {
                    cursor = result.value.cursor
                    val offered = result.value.sorts
                    if (offered.isNotEmpty() && state.sort !in offered) {
                        // A remembered sort this grid does not offer: its first one instead.
                        _state.update { it.copy(sort = offered.first(), sorts = offered) }
                        reload()
                        return@launch
                    }
                    _state.update { it.withFirstPage(result.value) }
                }
                is LanternResult.Err -> _state.update { it.copy(loading = false, failure = result.failure, items = emptyList()) }
            }
        }
    }

    private fun BrowseUiState.withFirstPage(page: BrowsePage) = copy(
        title = page.title,
        items = page.items.distinctCards(),
        total = page.total,
        sorts = page.sorts.ifEmpty { listOf(Sort.RECOMMENDED) },
        facets = page.facets.withoutEmpty(),
        loading = false,
        endReached = page.cursor == null,
        failure = null,
    )

    /** For subclasses: change the applied filters (and draft) and load again. */
    protected fun updateFilter(change: (Filter) -> Filter) {
        _state.update {
            val filter = change(it.filter)
            it.copy(filter = filter, draft = filter)
        }
        remember()
        reload()
    }

    /** The applied filters now. */
    protected val appliedFilter: Filter get() = _state.value.filter

    companion object {
        /** Cards per request: small, so the first page answers fast; more come while scrolling. */
        const val PAGE_SIZE = 30

        private fun initialState(source: BrowseSource, memory: BrowseMemory?, initialGenres: Set<String>?, initialFilter: Filter?, initialSort: Sort? = null): BrowseUiState {
            val remembered = memory?.get(source.memoryKey)
            var filter = initialFilter ?: remembered?.filter ?: Filter()
            if (initialGenres != null) filter = filter.copy(genres = initialGenres)
            return BrowseUiState(
                rowId = source.id,
                sort = initialSort ?: remembered?.sort ?: source.defaultSort,
                sorts = listOf(initialSort ?: remembered?.sort ?: source.defaultSort),
                filter = filter,
                draft = filter,
                defaultSort = source.defaultSort,
            )
        }

        private fun <T> Set<T>.toggle(value: T): Set<T> = if (value in this) this - value else this + value

        private fun Facets.withoutEmpty() = Facets(
            genres = genres.filterValues { it > 0 },
            decades = decades.filterValues { it > 0 },
            languages = languages.filterValues { it > 0 },
            quality = quality.filterValues { it > 0 },
            countries = countries.filterValues { it > 0 },
            ageRatings = ageRatings.filterValues { it > 0 },
        )
    }
}
