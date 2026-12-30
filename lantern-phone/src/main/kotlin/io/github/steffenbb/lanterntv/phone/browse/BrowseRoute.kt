package io.github.steffenbb.lanterntv.phone.browse

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.steffenbb.lanterntv.api.model.Filter
import io.github.steffenbb.lanterntv.api.model.Sort
import io.github.steffenbb.lanterntv.core.ui.LanternBrowseViewModel
import io.github.steffenbb.lanterntv.core.ui.LanternCatalogViewModel
import io.github.steffenbb.lanterntv.phone.LocalLanternNavigator
import io.github.steffenbb.lanterntv.phone.feedback.FeedbackSheets
import io.github.steffenbb.lanterntv.phone.feedback.rememberFeedbackController
import io.github.steffenbb.lanterntv.phone.home.ScreenRowActions
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** "Se alle" for [rowId] from [page], bound to its view model. */
@Composable
fun LanternPhoneBrowse(
    rowId: String,
    page: String?,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
) {
    val viewModel = koinViewModel<LanternBrowseViewModel>(key = "lantern-row-$rowId-$page") { parametersOf(rowId, page) }
    PhoneBrowseRoute(viewModel, page, modifier, bottomInset)
}

/** One of the person's lists ("Mine lister" → a list) as a sortable, filterable grid. */
@Composable
fun LanternPhoneList(
    listId: String,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
) {
    val viewModel = koinViewModel<io.github.steffenbb.lanterntv.core.ui.LanternListBrowseViewModel>(key = "lantern-list-$listId") { parametersOf(listId) }
    PhoneBrowseRoute(viewModel, null, modifier, bottomInset)
}

@Composable
private fun PhoneBrowseRoute(
    viewModel: LanternBrowseViewModel,
    page: String?,
    modifier: Modifier,
    bottomInset: Dp,
) {
    val navigator = LocalLanternNavigator.current
    val state by viewModel.state.collectAsState()
    val feedback = rememberFeedbackController()
    var sheetKey by rememberSaveable { mutableStateOf<String?>(null) }
    val sheet = BrowseSheets.decode(sheetKey)

    LifecycleResumeEffect(viewModel) {
        onPauseOrDispose { viewModel.onPause() }
    }

    val actions = remember(viewModel, navigator) {
        object : BrowseActions {
            override fun back() = navigator.back()
            override fun setSort(sort: Sort) = viewModel.setSort(sort)
            override fun editDraft(change: (Filter) -> Filter) = viewModel.editDraft(change)
            override fun apply() = viewModel.apply()
            override fun discardDraft() = viewModel.discardDraft()
            override fun applyFilter(filter: Filter) = viewModel.applyFilter(filter)
            override fun clearFilters() = viewModel.clearFilters()
            override fun loadMore() = viewModel.loadMore()
            override fun retry() = viewModel.retry()
            override fun reset() = viewModel.reset()
        }
    }
    val rowActions = remember(viewModel, navigator, feedback) {
        ScreenRowActions(
            navigator,
            feedback,
            openCard = { card, _ -> viewModel.open(card) },
            openRow = { row -> NavIntent.OpenRow(row.id, page) },
            report = { _, ids -> viewModel.onVisible(ids) },
        )
    }
    PhoneBrowseContent(
        state = state,
        actions = actions,
        rowActions = rowActions,
        sheet = sheet,
        onSheet = { sheetKey = BrowseSheets.encode(it) },
        modifier = modifier,
        snackbar = feedback.snackbar,
        bottomInset = bottomInset,
    )
    FeedbackSheets(feedback)
}

/**
 * Film or Serier as one grid over the whole catalog of [type] ("movie" or
 * "tv"), starting with [genre] chosen: genre chips, sort (Populære first),
 * every filter with facet counts, 30 titles a page, remembered per type.
 */
@Composable
fun LanternPhoneCatalog(
    type: String,
    genre: String?,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
) {
    val navigator = LocalLanternNavigator.current
    val viewModel = koinViewModel<LanternCatalogViewModel>(key = "lantern-catalog-$type-$genre") { parametersOf(type, genre) }
    val state by viewModel.state.collectAsState()
    val genres by viewModel.genres.collectAsState()
    val feedback = rememberFeedbackController()
    var sheetKey by rememberSaveable { mutableStateOf<String?>(null) }
    val sheet = BrowseSheets.decode(sheetKey)

    LifecycleResumeEffect(viewModel) {
        onPauseOrDispose { viewModel.onPause() }
    }

    val actions = remember(viewModel, navigator) {
        object : BrowseActions {
            override fun back() = navigator.back()
            override fun setSort(sort: Sort) = viewModel.setSort(sort)
            override fun editDraft(change: (Filter) -> Filter) = viewModel.editDraft(change)
            override fun apply() = viewModel.apply()
            override fun discardDraft() = viewModel.discardDraft()
            override fun applyFilter(filter: Filter) = viewModel.applyFilter(filter)
            override fun clearFilters() = viewModel.clearFilters()
            override fun loadMore() = viewModel.loadMore()
            override fun retry() = viewModel.retry()
            override fun reset() = viewModel.reset()
            override fun selectGenre(genre: String?) = viewModel.selectGenre(genre)
        }
    }
    val rowActions = remember(viewModel, navigator, feedback) {
        ScreenRowActions(
            navigator,
            feedback,
            openCard = { card, _ -> viewModel.open(card) },
            openRow = { row -> NavIntent.OpenRow(row.id, null) },
            report = { _, ids -> viewModel.onVisible(ids) },
        )
    }
    PhoneBrowseContent(
        state = state,
        actions = actions,
        rowActions = rowActions,
        sheet = sheet,
        onSheet = { sheetKey = BrowseSheets.encode(it) },
        modifier = modifier,
        snackbar = feedback.snackbar,
        bottomInset = bottomInset,
        genres = genres,
        selectedGenre = state.filter.genres.singleOrNull(),
        titleOverride = catalogTitle(type, state.filter.genres.singleOrNull()),
        showTypeFilter = false,
    )
    FeedbackSheets(feedback)
}

/**
 * Min liste: the whole catalog filtered to the person's list, Film or
 * Serier, newest on the list first ("Senest tilføjet"); not remembered, and
 * "Nulstil" / "Ryd filtre" keep the list.
 */
@Composable
fun LanternPhoneMyList(
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
) {
    val navigator = LocalLanternNavigator.current
    var type by rememberSaveable { mutableStateOf("movie") }
    val browse = org.koin.compose.koinInject<io.github.steffenbb.lanterntv.core.data.BrowseRepository>()
    val genresRepository = org.koin.compose.koinInject<io.github.steffenbb.lanterntv.core.data.GenresRepository>()
    val feedbackRepository = org.koin.compose.koinInject<io.github.steffenbb.lanterntv.core.data.FeedbackRepository>()
    val impressions = org.koin.compose.koinInject<io.github.steffenbb.lanterntv.core.data.ImpressionReporter>()
    val viewModel: LanternCatalogViewModel = androidx.lifecycle.viewmodel.compose.viewModel(key = "lantern-mylist:$type") {
        LanternCatalogViewModel(
            type, null, browse, genresRepository, feedbackRepository, impressions,
            memory = null, initialFilter = Filter(onMyList = true), initialSort = Sort.LIST_ADDED,
        )
    }
    val state by viewModel.state.collectAsState()
    val feedback = rememberFeedbackController()
    var sheetKey by rememberSaveable { mutableStateOf<String?>(null) }
    val sheet = BrowseSheets.decode(sheetKey)
    LifecycleResumeEffect(viewModel) {
        onPauseOrDispose { viewModel.onPause() }
    }
    val actions = remember(viewModel, navigator) {
        object : BrowseActions {
            override fun back() = navigator.back()
            override fun setSort(sort: Sort) = viewModel.setSort(sort)
            override fun editDraft(change: (Filter) -> Filter) = viewModel.editDraft(change)
            override fun apply() = viewModel.apply()
            override fun discardDraft() = viewModel.discardDraft()
            override fun applyFilter(filter: Filter) = viewModel.applyFilter(filter.copy(onMyList = true))
            override fun clearFilters() = viewModel.applyFilter(Filter(onMyList = true))
            override fun loadMore() = viewModel.loadMore()
            override fun retry() = viewModel.retry()
            override fun reset() {
                viewModel.setSort(Sort.LIST_ADDED)
                viewModel.applyFilter(Filter(onMyList = true))
            }
            override fun selectGenre(genre: String?) = viewModel.selectGenre(genre)
        }
    }
    val rowActions = remember(viewModel, navigator, feedback) {
        ScreenRowActions(
            navigator,
            feedback,
            openCard = { card, _ -> viewModel.open(card) },
            openRow = { row -> NavIntent.OpenRow(row.id, null) },
            report = { _, ids -> viewModel.onVisible(ids) },
        )
    }
    PhoneBrowseContent(
        state = state,
        actions = actions,
        rowActions = rowActions,
        sheet = sheet,
        onSheet = { sheetKey = BrowseSheets.encode(it) },
        modifier = modifier,
        snackbar = feedback.snackbar,
        bottomInset = bottomInset,
        titleOverride = androidx.compose.ui.res.stringResource(io.github.steffenbb.lanterntv.core.R.string.hyg_my_list),
        showTypeFilter = false,
        header = { TypeChips(type) { type = it } },
    )
    FeedbackSheets(feedback)
}

/** "Krimi" with a genre chosen, else "Alle film" / "Alle serier". */
@Composable
internal fun catalogTitle(type: String, genre: String?): String =
    genre ?: androidx.compose.ui.res.stringResource(
        if (type == "tv") io.github.steffenbb.lanterntv.core.R.string.hyg_all_series else io.github.steffenbb.lanterntv.core.R.string.hyg_all_movies,
    )

/** [BrowseSheet] as a saveable string, so an open sheet survives rotation. */
internal object BrowseSheets {
    fun encode(sheet: BrowseSheet?): String? = when (sheet) {
        null -> null
        BrowseSheet.SortSheet -> "sort"
        BrowseSheet.AllFilters -> "all"
        is BrowseSheet.Group -> "group:${sheet.group.name}"
    }

    fun decode(value: String?): BrowseSheet? = when {
        value == null -> null
        value == "sort" -> BrowseSheet.SortSheet
        value == "all" -> BrowseSheet.AllFilters
        value.startsWith("group:") -> runCatching { BrowseSheet.Group(io.github.steffenbb.lanterntv.phone.logic.FilterGroup.valueOf(value.removePrefix("group:"))) }.getOrNull()
        else -> null
    }
}
