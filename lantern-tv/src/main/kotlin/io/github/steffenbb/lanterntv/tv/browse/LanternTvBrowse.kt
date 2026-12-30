package io.github.steffenbb.lanterntv.tv.browse

import io.github.steffenbb.lanterntv.tv.design.hygFocusRestorer

import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.graphicsLayer
import io.github.steffenbb.lanterntv.api.model.Genre
import io.github.steffenbb.lanterntv.core.data.GenresRepository
import io.github.steffenbb.lanterntv.core.ui.LanternCatalogViewModel
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Filter
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.onFocusChanged
import io.github.steffenbb.lanterntv.api.model.Sort
import io.github.steffenbb.lanterntv.api.model.Watched
import io.github.steffenbb.lanterntv.core.R
import io.github.steffenbb.lanterntv.core.data.FeedbackRepository
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.core.format.LanternFormat
import io.github.steffenbb.lanterntv.core.ui.BrowseUiState
import io.github.steffenbb.lanterntv.core.ui.LanternBrowseViewModel
import io.github.steffenbb.lanterntv.core.ui.LanternLabels
import io.github.steffenbb.lanterntv.tv.LocalLanternTvNavigator
import io.github.steffenbb.lanterntv.tv.R as TvR
import io.github.steffenbb.lanterntv.tv.browse.BrowseFilters.toggled
import io.github.steffenbb.lanterntv.tv.common.HygErrorState
import io.github.steffenbb.lanterntv.tv.common.UndoPill
import io.github.steffenbb.lanterntv.tv.design.HygButton
import io.github.steffenbb.lanterntv.tv.design.HygButtonKind
import io.github.steffenbb.lanterntv.tv.design.HygChip
import io.github.steffenbb.lanterntv.tv.design.HygText
import io.github.steffenbb.lanterntv.tv.design.TvType
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackHandler
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackPanel
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackTarget
import io.github.steffenbb.lanterntv.tv.feedback.HygSidePanel
import io.github.steffenbb.lanterntv.tv.feedback.PanelAction
import io.github.steffenbb.lanterntv.tv.feedback.rememberFeedbackHandler
import io.github.steffenbb.lanterntv.tv.rows.PosterTile
import io.github.steffenbb.lanterntv.tv.rows.TileActions
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import org.koin.compose.koinInject
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.steffenbb.lanterntv.core.data.BrowseRepository
import io.github.steffenbb.lanterntv.core.data.ImpressionReporter
import java.util.Locale

/** What the grid's sort and filter controls do. */
@Immutable
data class BrowseCallbacks(
    val onSort: (Sort) -> Unit = {},
    val onFilter: (Filter) -> Unit = {},
    val onClearFilters: () -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onVisible: (List<String>) -> Unit = {},
    /** "Nulstil": default sort, no filters, the remembered choice forgotten. */
    val onReset: () -> Unit = {},
)

/** Snapshot tests: an open sheet and a focused key. */
@Immutable
data class BrowsePreview(val sheet: BrowseSheet? = null)

enum class BrowseSheet { Sort, Filter }

/** "Se alle" for [rowId] of [page]; sort and filters are remembered per row kind for the session. */
@Composable
fun LanternTvBrowseScreen(rowId: String, page: String?) {
    val vm = koinViewModel<LanternBrowseViewModel>(key = "lantern-browse:$page:$rowId") { parametersOf(rowId, page) }
    BrowseRoute(vm)
}

/**
 * The whole catalog of [type] ("movie" or "tv") with genre chips across the
 * top, sorted Populære first, remembered per type. [genre] starts with that
 * genre chosen (a genre tile); [myList] shows Min liste instead, with a
 * Film/Serier switch, and is not remembered.
 */
@Composable
fun LanternTvCatalogScreen(type: String, genre: String?, myList: Boolean = false) {
    val navigator = LocalLanternTvNavigator.current
    var shownType by rememberSaveable { mutableStateOf(type) }
    val vm: LanternCatalogViewModel = if (myList) {
        val browse = koinInject<BrowseRepository>()
        val genres = koinInject<GenresRepository>()
        val feedbackRepository = koinInject<FeedbackRepository>()
        val impressions = koinInject<ImpressionReporter>()
        viewModel(key = "lantern-mylist:$shownType") {
            LanternCatalogViewModel(shownType, null, browse, genres, feedbackRepository, impressions, memory = null, initialFilter = Filter(onMyList = true), initialSort = Sort.LIST_ADDED)
        }
    } else {
        koinViewModel(key = "lantern-catalog:$type:$genre") { parametersOf(type, genre) }
    }
    val genres by vm.genres.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    val selected = state.filter.genres.singleOrNull()
    androidx.compose.runtime.key(if (myList) "mylist:$shownType" else "catalog:$type:$genre") {
        BrowseRoute(
            vm,
            header = if (myList) {
                CatalogHeader.MyList(shownType, onMyLists = { navigator.openLists() }, onType = { shownType = it })
            } else {
                CatalogHeader.Genres(genres, selected, vm::selectGenre)
            },
            title = if (myList) androidx.compose.ui.res.stringResource(R.string.hyg_my_list) else null,
        )
    }
}

/** What sits above a catalog grid's sort bar. */
sealed interface CatalogHeader {
    data class Genres(val genres: List<Genre>, val selected: String?, val onSelect: (String?) -> Unit) : CatalogHeader
    data class MyList(val type: String, val onMyLists: (() -> Unit)? = null, val onType: (String) -> Unit) : CatalogHeader
}

/** One of the person's lists ("Mine lister" → a list) as a sortable, filterable grid. */
@Composable
fun LanternTvListScreen(listId: String) {
    val vm = koinViewModel<io.github.steffenbb.lanterntv.core.ui.LanternListBrowseViewModel>(key = "lantern-list:$listId") { parametersOf(listId) }
    BrowseRoute(vm)
}

@Composable
private fun BrowseRoute(vm: LanternBrowseViewModel, header: CatalogHeader? = null, title: String? = null) {
    val navigator = LocalLanternTvNavigator.current
    val state by vm.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(vm) { onPauseOrDispose { vm.onPause() } }
    val handler = rememberFeedbackHandler(koinInject<FeedbackRepository>())
    val actions = remember(vm, navigator) {
        TileActions(
            onOpen = { card, _ -> navigator.go(vm.open(card)) },
            onPlay = { intent, card, _ ->
                vm.open(card)
                navigator.play(intent.id, intent.kind, intent.resumeSeconds)
            },
        )
    }
    LanternTvBrowseContent(
        state = if (title != null) state.copy(title = title) else state,
        actions = actions,
        feedback = handler,
        callbacks = BrowseCallbacks(
            onSort = vm::setSort,
            onFilter = vm::applyFilter,
            // Min liste keeps its own filter through "Ryd filtre" and "Nulstil".
            onClearFilters = if (header is CatalogHeader.MyList) ({ vm.applyFilter(Filter(onMyList = true)) }) else vm::clearFilters,
            onLoadMore = vm::loadMore,
            onRetry = vm::retry,
            onVisible = vm::onVisible,
            onReset = if (header is CatalogHeader.MyList) ({ vm.setSort(Sort.LIST_ADDED); vm.applyFilter(Filter(onMyList = true)) }) else vm::reset,
        ),
        header = header,
    )
}

@Composable
fun LanternTvBrowseContent(
    state: BrowseUiState,
    actions: TileActions,
    feedback: FeedbackHandler,
    callbacks: BrowseCallbacks,
    preview: BrowsePreview? = null,
    header: CatalogHeader? = null,
) {
    var sheet by remember { mutableStateOf(preview?.sheet) }
    var feedbackTarget by remember { mutableStateOf<FeedbackTarget?>(null) }
    var undo by remember { mutableStateOf<Card?>(null) }
    val gridState = rememberLazyGridState()
    val firstTile = remember { FocusRequester() }
    val sortChip = remember { FocusRequester() }
    val undoButton = remember { FocusRequester() }
    var undoFocused by remember { mutableStateOf(false) }
    val tileActions = remember(actions) {
        TileActions(
            onOpen = actions.onOpen,
            onPlay = actions.onPlay,
            onLongPress = { card, _ -> feedbackTarget = FeedbackTarget(card, null) },
        )
    }
    val tint = LanternColors.ambient(state.items.firstOrNull()?.artwork?.color).copy(alpha = LanternColors.ambientAlpha)

    Box(
        Modifier
            .fillMaxSize()
            .background(LanternColors.background)
            .background(Brush.verticalGradient(0f to tint, 0.5f to Color.Transparent)),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(top = LanternSpacing.tvSafeVertical + 8.dp),
        ) {
            BrowseHeader(state)
            Spacer(Modifier.height(12.dp))
            header?.let { CatalogHeaderRow(it) }
            SortFilterBar(
                // The genre chips above already show the chosen genre.
                hideGenres = header is CatalogHeader.Genres,
                hideMyList = header is CatalogHeader.MyList,
                state = state,
                sortChip = sortChip,
                onOpenSort = { sheet = BrowseSheet.Sort },
                onOpenFilter = { sheet = BrowseSheet.Filter },
                callbacks = callbacks,
            )
            Spacer(Modifier.height(8.dp))
            when {
                state.loading && state.items.isEmpty() -> SkeletonGrid()
                state.failure != null && state.items.isEmpty() -> HygErrorState(state.failure!!, callbacks.onRetry, claimFocus = preview == null)
                state.isEmpty -> EmptyFiltered(state, callbacks)
                else -> Box(Modifier.graphicsLayer { alpha = if (state.refreshing) 0.55f else 1f }) {
                    ResultsGrid(state, gridState, firstTile, tileActions, callbacks)
                }
            }
        }
        undo?.let { card ->
            UndoPill(
                stringResource(R.string.hyg_hidden, card.title),
                onUndo = {
                    feedback.undoNotForMe(card)
                    undo = null
                    runCatching { firstTile.requestFocus() }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = LanternSpacing.tvSafeVertical + 8.dp)
                    .onFocusChanged { undoFocused = it.hasFocus },
                focusRequester = undoButton,
            )
            // As on the page: the pill takes focus once (it sits below the grid, out of the D-pad's reach),
            // and focus goes back to the grid when it closes only if it still had it.
            LaunchedEffect(card.id) {
                if (preview == null) {
                    var focused = false
                    repeat(4) {
                        if (focused) return@repeat
                        withFrameNanos { }
                        focused = runCatching { undoButton.requestFocus() }.getOrDefault(false)
                    }
                }
                delay(io.github.steffenbb.lanterntv.core.design.LanternMotion.undoMs)
                val hadFocus = undoFocused
                undo = null
                if (hadFocus) runCatching { firstTile.requestFocus() }
            }
        }
    }

    // A new sort or filter starts at the top; Down from the bar lands on the first tile.
    LaunchedEffect(state.sort, state.filter) {
        if (gridState.firstVisibleItemIndex > 0) gridState.scrollToItem(0)
    }
    // First focus waits for the first page: a grid still loading has no tile to land on, and the
    // sort chip must not grab focus just because the server took a moment.
    val settled = state.items.isNotEmpty() || (!state.loading && (state.failure != null || state.isEmpty))
    var claimed by remember { mutableStateOf(preview != null) }
    LaunchedEffect(settled) {
        if (claimed || !settled) return@LaunchedEffect
        repeat(10) {
            delay(32)
            if (runCatching { firstTile.requestFocus() }.getOrDefault(false)) {
                claimed = true
                return@LaunchedEffect
            }
        }
        claimed = true
        if (state.failure == null) runCatching { sortChip.requestFocus() }
    }

    when (sheet) {
        BrowseSheet.Sort -> SortSheet(state, onDismiss = { sheet = null }, onSort = callbacks.onSort)
        BrowseSheet.Filter -> FilterSheet(state, onDismiss = { sheet = null }, callbacks = callbacks, hideMyList = header is CatalogHeader.MyList)
        null -> Unit
    }
    feedbackTarget?.let { target ->
        FeedbackPanel(
            target = target,
            handler = feedback,
            onDismiss = { feedbackTarget = null },
            onNotForMe = { card ->
                feedback.notForMe(card)
                undo = card
            },
            onFewerLikeRow = null,
        )
    }
}

@Composable
private fun BrowseHeader(state: BrowseUiState) {
    Row(
        Modifier.padding(horizontal = LanternSpacing.tvSafeHorizontal),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        HygText(state.title, TvType.headline)
        if (!state.loading || state.total > 0) {
            HygText(
                pluralStringResource(R.plurals.hyg_title_count, state.total, state.total),
                TvType.meta,
                LanternColors.textMuted,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
    }
}

@Composable
private fun SortFilterBar(
    state: BrowseUiState,
    sortChip: FocusRequester,
    onOpenSort: () -> Unit,
    onOpenFilter: () -> Unit,
    callbacks: BrowseCallbacks,
    hideGenres: Boolean = false,
    hideMyList: Boolean = false,
) {
    val labels = rememberFilterLabels()
    val active = BrowseFilters.active(state.filter)
        .filterNot { (hideGenres && it is ActiveFilter.Genre) || (hideMyList && it is ActiveFilter.OnMyList) }
    LazyRow(
        Modifier
            .fillMaxWidth()
            .hygFocusRestorer(sortChip)
            .focusGroup(),
        contentPadding = PaddingValues(horizontal = LanternSpacing.tvSafeHorizontal, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = "sort") {
            HygChip(
                stringResource(TvR.string.hyg_tv_sort_value, stringResource(LanternLabels.sort(state.sort))),
                onClick = onOpenSort,
                selected = true,
                gradient = true,
                leadingIcon = Icons.Rounded.SwapVert,
                modifier = Modifier.focusRequester(sortChip),
                previewKey = "sort",
            )
        }
        item(key = "filter") {
            HygChip(
                stringResource(R.string.hyg_filter),
                onClick = onOpenFilter,
                leadingIcon = Icons.Rounded.Tune,
                count = state.activeFilterCount.takeIf { it > 0 },
                previewKey = "filter",
            )
        }
        items(active, key = { it.toString() }) { chip ->
            val label = labels.label(chip)
            HygChip(
                label,
                onClick = { callbacks.onFilter(BrowseFilters.remove(state.filter, chip)) },
                trailingIcon = Icons.Rounded.Close,
                contentDescription = stringResource(TvR.string.hyg_tv_remove_filter, label),
                previewKey = "active:$chip",
                modifier = Modifier.animateItem(),
            )
        }
        // One way back to a fresh grid: "Nulstil" (sort and filters) when the sort differs, else "Ryd filtre".
        val sortChanged = state.sort != state.defaultSort
        if (sortChanged && state.canReset) {
            item(key = "reset") {
                HygChip(stringResource(R.string.hyg_reset), onClick = callbacks.onReset, leadingIcon = Icons.Rounded.RestartAlt, previewKey = "reset")
            }
        } else if (active.isNotEmpty()) {
            item(key = "reset") {
                HygChip(stringResource(R.string.hyg_clear_filters), onClick = callbacks.onClearFilters, leadingIcon = Icons.Rounded.RestartAlt, previewKey = "clear")
            }
        }
    }
}

private const val SkeletonKeyPrefix = "\u0000more:"

@Composable
private fun ResultsGrid(
    state: BrowseUiState,
    gridState: LazyGridState,
    firstTile: FocusRequester,
    actions: TileActions,
    callbacks: BrowseCallbacks,
) {
    val loadMore by rememberUpdatedState(callbacks.onLoadMore)
    val report by rememberUpdatedState(callbacks.onVisible)
    val count by rememberUpdatedState(state.items.size)
    LaunchedEffect(gridState) {
        // Keyed on the count too, so a page that still leaves the end in view asks for the next.
        snapshotFlow { (gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) to count }
            .distinctUntilChanged()
            .collect { (last, count) ->
                if (shouldLoadMore(last, count, Columns)) loadMore()
            }
    }
    LaunchedEffect(gridState) {
        snapshotFlow {
            gridState.layoutInfo.visibleItemsInfo
                .mapNotNull { it.key as? String }
                .filterNot { it.startsWith(SkeletonKeyPrefix) }
        }
            .distinctUntilChanged()
            .collect { ids ->
                delay(600)
                if (ids.isNotEmpty()) report(ids)
            }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val gap = LanternSpacing.tvTileGap
        val cellW = (maxWidth - LanternSpacing.tvSafeHorizontal * 2 - gap * (Columns - 1)) / Columns
        LazyVerticalGrid(
            columns = GridCells.Fixed(Columns),
            state = gridState,
            modifier = Modifier
                .fillMaxSize()
                .hygFocusRestorer(firstTile)
                .focusGroup(),
            contentPadding = PaddingValues(
                start = LanternSpacing.tvSafeHorizontal,
                end = LanternSpacing.tvSafeHorizontal,
                top = 16.dp,
                bottom = LanternSpacing.tvSafeVertical + 48.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap + 8.dp),
        ) {
            itemsIndexed(state.items, key = { _, card -> card.id }, contentType = { _, _ -> "poster" }) { index, card ->
                PosterTile(
                    card,
                    null,
                    actions,
                    Modifier
                        .animateItem(fadeInSpec = null)
                        .then(if (index == 0) Modifier.focusRequester(firstTile) else Modifier),
                    width = cellW,
                    height = cellW * 1.5f,
                )
            }
            if (state.loadingMore) {
                items(Columns, key = { "$SkeletonKeyPrefix$it" }) { SkeletonTile(cellW) }
            }
        }
    }
}

private const val Columns = 6

/** The first page and each page after it: five rows of six, so the grid opens fast. */
const val BrowsePageSize = 30

/** The next page is asked for when the last tile in view is two rows from the end. */
fun shouldLoadMore(lastVisibleIndex: Int, loaded: Int, columns: Int): Boolean =
    loaded > 0 && lastVisibleIndex >= loaded - columns * 2

@Composable
private fun SkeletonTile(width: androidx.compose.ui.unit.Dp) {
    Box(Modifier.size(width, width * 1.5f).background(LanternColors.surface2, RoundedCornerShape(LanternSpacing.tileCorner)))
}

@Composable
private fun SkeletonGrid() {
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = LanternSpacing.tvSafeHorizontal).padding(top = 16.dp)) {
        val gap = LanternSpacing.tvTileGap
        val cellW = (maxWidth - gap * (Columns - 1)) / Columns
        Column(verticalArrangement = Arrangement.spacedBy(gap + 8.dp)) {
            repeat(2) {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) { repeat(Columns) { SkeletonTile(cellW) } }
            }
        }
    }
}

@Composable
private fun EmptyFiltered(state: BrowseUiState, callbacks: BrowseCallbacks) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
            HygText(
                stringResource(if (state.filter.isEmpty) R.string.hyg_empty_row else R.string.hyg_empty_filtered),
                TvType.rowTitle,
            )
            if (!state.filter.isEmpty) HygButton(stringResource(R.string.hyg_clear_filters), onClick = callbacks.onClearFilters)
        }
    }
}

@Composable
private fun SortSheet(state: BrowseUiState, onDismiss: () -> Unit, onSort: (Sort) -> Unit) {
    val first = remember { FocusRequester() }
    HygSidePanel(onDismiss = onDismiss, initialFocus = first) { close ->
        HygText(stringResource(R.string.hyg_sort), TvType.rowTitle)
        Spacer(Modifier.height(20.dp))
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            state.sorts.forEach { sort ->
                val selected = sort == state.sort
                PanelAction(
                    icon = if (selected) Icons.Rounded.Check else Icons.Rounded.SwapVert,
                    label = stringResource(LanternLabels.sort(sort)),
                    onClick = {
                        onSort(sort)
                        close()
                    },
                    modifier = if (selected) Modifier.focusRequester(first) else Modifier,
                    key = "sort:$sort",
                )
            }
        }
    }
}

/**
 * The filter sheet: every facet the row has, with counts. Choices apply at
 * once, so the count behind the sheet updates as the person chooses.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterSheet(
    state: BrowseUiState,
    onDismiss: () -> Unit,
    callbacks: BrowseCallbacks,
    hideMyList: Boolean = false,
) {
    val first = remember { FocusRequester() }
    val filter = state.filter
    val facets = state.facets
    val labels = rememberFilterLabels()
    val set: (Filter) -> Unit = callbacks.onFilter
    HygSidePanel(onDismiss = onDismiss, width = 440.dp, initialFocus = first) { close ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            HygText(stringResource(R.string.hyg_filter), TvType.rowTitle, modifier = Modifier.weight(1f))
            HygText(pluralStringResource(R.plurals.hyg_title_count, state.total, state.total), TvType.meta, LanternColors.textMuted)
        }
        Spacer(Modifier.height(12.dp))
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            FacetSection(stringResource(R.string.hyg_filter_type)) {
                listOf(CardKind.MOVIE to R.string.hyg_filter_type_movies, CardKind.SERIES to R.string.hyg_filter_type_series)
                    .forEachIndexed { i, (kind, label) ->
                        HygChip(
                            stringResource(label),
                            onClick = { set(filter.copy(kinds = filter.kinds.toggled(kind))) },
                            selected = kind in filter.kinds,
                            modifier = if (i == 0) Modifier.focusRequester(first) else Modifier,
                            previewKey = "f:kind:$kind",
                        )
                    }
            }
            BrowseFilters.visible(facets.genres).takeIf { it.isNotEmpty() }?.let { genres ->
                FacetSection(stringResource(R.string.hyg_filter_genre)) {
                    genres.forEach { (genre, n) ->
                        HygChip(genre, onClick = { set(filter.copy(genres = filter.genres.toggled(genre))) }, selected = genre in filter.genres, count = n, previewKey = "f:g:$genre")
                    }
                }
            }
            BrowseFilters.visible(facets.decades).sortedByDescending { it.first }.takeIf { it.isNotEmpty() }?.let { decades ->
                FacetSection(stringResource(R.string.hyg_filter_decade)) {
                    decades.forEach { (decade, n) ->
                        val on = filter.yearFrom == decade
                        HygChip(
                            stringResource(R.string.hyg_filter_decade_value, decade),
                            onClick = { set(if (on) filter.copy(yearFrom = null, yearTo = null) else filter.copy(yearFrom = decade, yearTo = decade + 9)) },
                            selected = on,
                            count = n,
                            previewKey = "f:d:$decade",
                        )
                    }
                }
            }
            FacetSection(stringResource(R.string.hyg_filter_runtime)) {
                RuntimePreset.entries.forEach { preset ->
                    val on = RuntimePreset.of(filter.runtimeMinMinutes, filter.runtimeMaxMinutes) == preset
                    HygChip(
                        labels.runtime(preset),
                        onClick = {
                            set(if (on) filter.copy(runtimeMinMinutes = null, runtimeMaxMinutes = null) else filter.copy(runtimeMinMinutes = preset.min, runtimeMaxMinutes = preset.max))
                        },
                        selected = on,
                        previewKey = "f:r:$preset",
                    )
                }
            }
            BrowseFilters.visible(facets.languages).takeIf { it.isNotEmpty() }?.let { languages ->
                FacetSection(stringResource(R.string.hyg_filter_language)) {
                    languages.forEach { (code, n) ->
                        HygChip(labels.language(code), onClick = { set(filter.copy(languages = filter.languages.toggled(code))) }, selected = code in filter.languages, count = n, previewKey = "f:l:$code")
                    }
                }
            }
            FacetSection(stringResource(R.string.hyg_filter_age)) {
                LanternLabels.AGE_RATINGS
                    .filter { facets.ageRatings.isEmpty() || (facets.ageRatings[it] ?: 0) > 0 }
                    .forEach { age ->
                        val on = filter.maxAgeRating == age
                        HygChip(
                            LanternFormat.ageUpTo(age, labels.lang) ?: age,
                            onClick = { set(filter.copy(maxAgeRating = if (on) null else age)) },
                            selected = on,
                            count = facets.ageRatings[age],
                            previewKey = "f:a:$age",
                        )
                    }
            }
            BrowseFilters.visible(facets.countries).takeIf { it.isNotEmpty() }?.let { countries ->
                FacetSection(stringResource(R.string.hyg_filter_country)) {
                    countries.take(12).forEach { (code, n) ->
                        HygChip(
                            LanternLabels.country(code, java.util.Locale(labels.lang)),
                            onClick = { set(filter.copy(countries = filter.countries.toggled(code))) },
                            selected = code in filter.countries,
                            count = n,
                            previewKey = "f:c:$code",
                        )
                    }
                }
            }
            FacetSection(stringResource(R.string.hyg_filter_min_rating)) {
                listOf(6f, 7f, 8f).forEach { min ->
                    val on = filter.minRating == min
                    HygChip(
                        stringResource(TvR.string.hyg_tv_min_rating_value, LanternFormat.score(min, labels.lang) ?: ""),
                        onClick = { set(filter.copy(minRating = if (on) null else min)) },
                        selected = on,
                        previewKey = "f:m:$min",
                    )
                }
            }
            FacetSection(stringResource(R.string.hyg_filter_watched)) {
                listOf(Watched.UNWATCHED, Watched.STARTED, Watched.WATCHED).forEach { w ->
                    val on = filter.watched == w
                    HygChip(stringResource(LanternLabels.watched(w)), onClick = { set(filter.copy(watched = if (on) Watched.ANY else w)) }, selected = on, previewKey = "f:w:$w")
                }
            }
            FacetSection(null) {
                if (!hideMyList) {
                    HygChip(
                        stringResource(R.string.hyg_filter_on_my_list),
                        onClick = { set(filter.copy(onMyList = if (filter.onMyList == true) null else true)) },
                        selected = filter.onMyList == true,
                        previewKey = "f:list",
                    )
                }
                HygChip(
                    stringResource(R.string.hyg_filter_friends_seen),
                    onClick = { set(filter.copy(friendsSeen = if (filter.friendsSeen == true) null else true)) },
                    selected = filter.friendsSeen == true,
                    previewKey = "f:friends",
                )
            }
            BrowseFilters.visible(facets.quality).filter { LanternLabels.quality(it.first) != null }.takeIf { it.isNotEmpty() }?.let { quality ->
                FacetSection(stringResource(R.string.hyg_filter_quality)) {
                    quality.forEach { (q, n) ->
                        HygChip(stringResource(LanternLabels.quality(q)!!), onClick = { set(filter.copy(quality = filter.quality.toggled(q))) }, selected = q in filter.quality, count = n, previewKey = "f:q:$q")
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HygButton(
                stringResource(TvR.string.hyg_tv_show_results, pluralStringResource(R.plurals.hyg_title_count, state.total, state.total)),
                onClick = close,
                kind = HygButtonKind.Primary,
                previewKey = "f:show",
            )
            if (!filter.isEmpty) {
                HygButton(stringResource(R.string.hyg_clear_filters), onClick = callbacks.onClearFilters, previewKey = "f:clear")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FacetSection(title: String?, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (title != null) HygText(title, TvType.label.copy(fontWeight = FontWeight.SemiBold), LanternColors.textMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

/** Labels for filter chips in the app's language. */
@Immutable
class FilterLabels(
    val lang: String,
    private val movies: String,
    private val series: String,
    private val decade: String,
    private val short: String,
    private val medium: String,
    private val long: String,
    private val onList: String,
    private val notOnList: String,
    private val friends: String,
    private val watched: Map<Watched, String>,
    private val quality: Map<String, String>,
    private val minRating: String,
) {
    fun label(chip: ActiveFilter): String = when (chip) {
        is ActiveFilter.Kind -> if (chip.kind == CardKind.SERIES) series else movies
        is ActiveFilter.Genre -> chip.genre
        is ActiveFilter.Decade -> chip.from?.let { decade.format(it) } ?: "–${chip.to}"
        is ActiveFilter.Runtime -> RuntimePreset.of(chip.min, chip.max)?.let(::runtime) ?: listOfNotNull(chip.min, chip.max).joinToString("–") + " min"
        is ActiveFilter.Language -> language(chip.code)
        is ActiveFilter.Country -> Locale("", chip.code).getDisplayCountry(Locale(lang))
        is ActiveFilter.Age -> LanternFormat.ageUpTo(chip.rating, lang) ?: chip.rating
        is ActiveFilter.MinRating -> minRating.format(LanternFormat.score(chip.rating, lang))
        is ActiveFilter.WatchedState -> watched[chip.watched].orEmpty()
        is ActiveFilter.OnMyList -> if (chip.value) onList else notOnList
        is ActiveFilter.Quality -> quality[chip.value] ?: chip.value
        is ActiveFilter.FriendsSeen -> friends
    }

    fun runtime(preset: RuntimePreset): String = when (preset) {
        RuntimePreset.SHORT -> short
        RuntimePreset.MEDIUM -> medium
        RuntimePreset.LONG -> long
    }

    fun language(code: String): String =
        Locale(code).getDisplayLanguage(Locale(lang)).replaceFirstChar { it.titlecase(Locale(lang)) }.ifBlank { code }
}

@Composable
private fun rememberFilterLabels(): FilterLabels {
    val lang = LocalConfiguration.current.locales[0]?.language ?: "da"
    val watched = Watched.entries.associateWith { stringResource(LanternLabels.watched(it)) }
    val quality = listOf("4k", "hdr", "dolby_vision").associateWith { stringResource(LanternLabels.quality(it)!!) }
    val movies = stringResource(R.string.hyg_filter_type_movies)
    val series = stringResource(R.string.hyg_filter_type_series)
    val decade = stringResource(R.string.hyg_filter_decade_value).replace("%1\$d", "%d")
    val short = stringResource(R.string.hyg_filter_runtime_short)
    val medium = stringResource(R.string.hyg_filter_runtime_medium)
    val long = stringResource(R.string.hyg_filter_runtime_long)
    val onList = stringResource(R.string.hyg_filter_on_my_list)
    val notOnList = stringResource(TvR.string.hyg_tv_not_on_my_list)
    val friends = stringResource(R.string.hyg_filter_friends_seen)
    val minRating = stringResource(TvR.string.hyg_tv_min_rating_value).replace("%1\$s", "%s")
    return remember(lang, watched, quality, movies, series, decade, short, medium, long, onList, notOnList, friends, minRating) {
        FilterLabels(
            lang = lang,
            movies = movies,
            series = series,
            decade = decade,
            short = short,
            medium = medium,
            long = long,
            onList = onList,
            notOnList = notOnList,
            friends = friends,
            watched = watched,
            quality = quality,
            minRating = minRating,
        )
    }
}

/** Genre chips ("Alle" first) for the catalog, or Film/Serier for Min liste. */
@Composable
private fun CatalogHeaderRow(header: CatalogHeader) {
    LazyRow(
        Modifier.fillMaxWidth().hygFocusRestorer().focusGroup(),
        contentPadding = PaddingValues(horizontal = LanternSpacing.tvSafeHorizontal, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (header) {
            is CatalogHeader.Genres -> {
                item(key = "all") {
                    HygChip(stringResource(R.string.hyg_all_genres), onClick = { header.onSelect(null) }, selected = header.selected == null, previewKey = "genre:all")
                }
                items(header.genres, key = { it.name }) { g ->
                    HygChip(
                        g.name,
                        onClick = { header.onSelect(if (header.selected == g.name) null else g.name) },
                        selected = header.selected == g.name,
                        count = g.count,
                        previewKey = "genre:${g.name}",
                    )
                }
            }
            is CatalogHeader.MyList -> {
                listOf("movie" to R.string.hyg_movies, "tv" to R.string.hyg_series).forEach { (t, label) ->
                    item(key = t) {
                        HygChip(stringResource(label), onClick = { header.onType(t) }, selected = header.type == t, previewKey = "type:$t")
                    }
                }
                // "Mine lister": the person's own and smart lists.
                header.onMyLists?.let { open ->
                    item(key = "mylists") {
                        HygChip(
                            stringResource(R.string.hyg_w_my_lists),
                            onClick = open,
                            leadingIcon = androidx.compose.material.icons.Icons.AutoMirrored.Rounded.List,
                            previewKey = "mylists",
                        )
                    }
                }
            }
        }
    }
}
