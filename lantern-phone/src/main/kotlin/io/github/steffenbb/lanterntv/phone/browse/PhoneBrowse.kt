package io.github.steffenbb.lanterntv.phone.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Facets
import io.github.steffenbb.lanterntv.api.model.Filter
import io.github.steffenbb.lanterntv.api.model.Genre
import io.github.steffenbb.lanterntv.api.model.Sort
import io.github.steffenbb.lanterntv.api.model.Watched
import io.github.steffenbb.lanterntv.core.R as CoreR
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.core.format.LanternFormat
import io.github.steffenbb.lanterntv.core.ui.BrowseUiState
import io.github.steffenbb.lanterntv.core.ui.LanternLabels
import io.github.steffenbb.lanterntv.phone.R
import io.github.steffenbb.lanterntv.phone.home.HygSnackbar
import io.github.steffenbb.lanterntv.phone.logic.ActiveFilter
import io.github.steffenbb.lanterntv.phone.logic.FilterBar
import io.github.steffenbb.lanterntv.phone.logic.FilterGroup
import io.github.steffenbb.lanterntv.phone.logic.PhoneRowLogic
import io.github.steffenbb.lanterntv.phone.logic.RuntimeBand
import io.github.steffenbb.lanterntv.phone.rows.PosterTile
import io.github.steffenbb.lanterntv.phone.rows.RowActions
import io.github.steffenbb.lanterntv.phone.ui.ErrorState
import io.github.steffenbb.lanterntv.phone.ui.Gutter
import io.github.steffenbb.lanterntv.phone.ui.HygChip
import io.github.steffenbb.lanterntv.phone.ui.HygSheet
import io.github.steffenbb.lanterntv.phone.ui.PrimaryButton
import io.github.steffenbb.lanterntv.phone.ui.SecondaryButton
import io.github.steffenbb.lanterntv.phone.ui.Skeleton
import io.github.steffenbb.lanterntv.phone.ui.Type
import io.github.steffenbb.lanterntv.phone.ui.currentLanguage
import io.github.steffenbb.lanterntv.phone.ui.sharedKey

/** "Se alle"'s calls into its view model. */
interface BrowseActions {
    fun back() {}
    fun setSort(sort: Sort) {}
    fun editDraft(change: (Filter) -> Filter) {}
    fun apply() {}
    fun discardDraft() {}
    fun applyFilter(filter: Filter) {}
    fun clearFilters() {}
    fun loadMore() {}
    fun retry() {}

    /** "Nulstil": default sort, no filters, the remembered choice forgotten. */
    fun reset() {}

    /** A genre chip of the catalog grid (null: "Alle"). */
    fun selectGenre(genre: String?) {}

    object None : BrowseActions
}

/** Which sheet "Se alle" shows: the sort list, every filter, or one group. */
sealed interface BrowseSheet {
    data object SortSheet : BrowseSheet
    data object AllFilters : BrowseSheet
    data class Group(val group: FilterGroup) : BrowseSheet
}

/**
 * "Se alle" (design.md): header with the count, a sticky sort and filter bar,
 * active filter chips with "Ryd filtre", then a 3-column grid (4 on tablets).
 */
@Composable
fun PhoneBrowseContent(
    state: BrowseUiState,
    actions: BrowseActions,
    rowActions: RowActions,
    sheet: BrowseSheet?,
    onSheet: (BrowseSheet?) -> Unit,
    modifier: Modifier = Modifier,
    gridState: LazyGridState = rememberLazyGridState(),
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    bottomInset: Dp = 0.dp,
    /** The catalog grid's genre chips; empty for "Se alle". */
    genres: List<Genre> = emptyList(),
    selectedGenre: String? = null,
    /** "Alle" first in the genre chips ("Alle film" / "Alle serier" in the title). */
    titleOverride: String? = null,
    /** The catalog is one type already: no Type filter. */
    showTypeFilter: Boolean = true,
    /** Above the filter bar (Min liste: Film / Serier). */
    header: (@Composable () -> Unit)? = null,
) {
    val columns = PhoneRowLogic.gridColumns(LocalConfiguration.current.screenWidthDp)
    Box(modifier.fillMaxSize().background(LanternColors.background)) {
        Column(Modifier.fillMaxSize()) {
            BrowseHeader(state, actions::back, titleOverride, actions::reset)
            header?.invoke()
            if (genres.isNotEmpty()) GenreChips(genres, selectedGenre, actions::selectGenre)
            FilterBarRow(state, onSheet, actions, showTypeFilter, hideGenre = genres.isNotEmpty())
            ActiveFilterRow(if (genres.isNotEmpty()) state.filter.copy(genres = emptySet()) else state.filter, actions)
            Box(Modifier.weight(1f)) {
                when {
                    state.loading && state.items.isEmpty() -> SkeletonGrid(columns)
                    state.items.isEmpty() && state.failure != null -> ErrorState(state.failure, actions::retry, Modifier.fillMaxSize())
                    state.isEmpty -> EmptyFiltered(state.activeFilterCount > 0, actions::clearFilters)
                    else -> ResultGrid(state, columns, gridState, rowActions, actions, bottomInset)
                }
                if (state.refreshing) {
                    // The old grid stays, dimmed, until the new first page lands.
                    LinearProgressIndicator(
                        color = LanternColors.accent,
                        trackColor = Color.Transparent,
                        modifier = Modifier.fillMaxWidth().height(2.dp).align(Alignment.TopCenter),
                    )
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = bottomInset + 12.dp, start = Gutter, end = Gutter)) { HygSnackbar(it) }
        when (sheet) {
            null -> Unit
            BrowseSheet.SortSheet -> HygSheet(onDismiss = { onSheet(null) }) {
                SortSheetContent(state.sorts, state.sort) {
                    actions.setSort(it)
                    onSheet(null)
                }
            }
            else -> HygSheet(onDismiss = {
                actions.discardDraft()
                onSheet(null)
            }) {
                FilterSheetContent(
                    groups = if (sheet is BrowseSheet.Group) listOf(sheet.group) else FilterBar.groups(state.facets, showTypeFilter).filterNot { genres.isNotEmpty() && it == FilterGroup.GENRE },
                    draft = state.draft,
                    facets = state.facets,
                    actions = actions,
                    onDone = {
                        actions.apply()
                        onSheet(null)
                    },
                )
            }
        }
    }
}

/** Min liste's Film / Serier switch. */
@Composable
internal fun TypeChips(type: String, onType: (String) -> Unit) {
    androidx.compose.foundation.layout.Row(
        Modifier.padding(start = Gutter, end = Gutter, top = 2.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HygChip(stringResource(CoreR.string.hyg_movies), onClick = { onType("movie") }, selected = type == "movie")
        HygChip(stringResource(CoreR.string.hyg_series), onClick = { onType("tv") }, selected = type == "tv")
    }
}

/** The catalog's genres as quick chips: "Alle", then most titles first. */
@Composable
private fun GenreChips(genres: List<Genre>, selected: String?, onSelect: (String?) -> Unit) {
    val state = rememberLazyListState()
    LazyRow(
        state = state,
        contentPadding = PaddingValues(start = Gutter, end = Gutter, top = 2.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "all") {
            HygChip(stringResource(CoreR.string.hyg_all_genres), onClick = { onSelect(null) }, selected = selected == null)
        }
        items(genres, key = { it.name }) { genre ->
            HygChip(genre.name, onClick = { onSelect(if (genre.name == selected) null else genre.name) }, selected = genre.name == selected)
        }
    }
}

@Composable
private fun BrowseHeader(state: BrowseUiState, onBack: () -> Unit, titleOverride: String?, onReset: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .heightIn(min = 60.dp)
            .padding(start = 4.dp, end = Gutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val back = stringResource(R.string.hyg_ph_back)
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .semantics { contentDescription = back }
                .combinedClickable(role = Role.Button, onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = LanternColors.text)
        }
        Column(Modifier.weight(1f)) {
            Text((titleOverride ?: state.title).ifBlank { " " }, style = Type.headline, color = LanternColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!state.loading || state.refreshing) {
                Text(pluralStringResource(CoreR.plurals.hyg_title_count, state.total, state.total), style = Type.meta, color = LanternColors.textMuted)
            }
        }
        if (state.canReset) {
            Text(
                stringResource(CoreR.string.hyg_reset),
                style = Type.label.copy(fontSize = 14.sp),
                color = LanternColors.accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .combinedClickable(role = Role.Button, onClick = onReset)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun FilterBarRow(state: BrowseUiState, onSheet: (BrowseSheet) -> Unit, actions: BrowseActions, showTypeFilter: Boolean, hideGenre: Boolean) {
    // With genre chips above, the Genre group is theirs.
    val groups = FilterBar.groups(state.facets, showTypeFilter).filterNot { hideGenre && it == FilterGroup.GENRE }
    LazyRow(
        contentPadding = PaddingValues(horizontal = Gutter, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "sort") {
            HygChip(
                stringResource(LanternLabels.sort(state.sort)),
                onClick = { onSheet(BrowseSheet.SortSheet) },
                selected = true,
                accentWhenSelected = true,
                leading = Icons.AutoMirrored.Rounded.Sort,
                trailing = Icons.Rounded.KeyboardArrowDown,
                contentDescription = stringResource(R.string.hyg_ph_sort_by) + ": " + stringResource(LanternLabels.sort(state.sort)),
            )
        }
        item(key = "all") {
            val count = state.activeFilterCount
            HygChip(
                if (count > 0) stringResource(R.string.hyg_ph_filters_count, count) else stringResource(R.string.hyg_ph_filters),
                onClick = { onSheet(BrowseSheet.AllFilters) },
                selected = count > 0,
                leading = Icons.Rounded.Tune,
            )
        }
        items(groups, key = { it.name }) { group ->
            HygChip(
                stringResource(groupLabel(group)),
                onClick = { onSheet(BrowseSheet.Group(group)) },
                selected = FilterBar.isActive(group, state.filter),
                trailing = Icons.Rounded.KeyboardArrowDown,
            )
        }
    }
}

@Composable
private fun ActiveFilterRow(filter: Filter, actions: BrowseActions) {
    val active = ActiveFilter.of(filter)
    if (active.isEmpty()) return
    LazyRow(
        contentPadding = PaddingValues(start = Gutter, end = Gutter, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(active, key = { it.toString() }) { chip ->
            val label = activeLabel(chip)
            Row(
                Modifier
                    .height(30.dp)
                    .clip(RoundedCornerShape(50))
                    .background(LanternColors.accent.copy(alpha = 0.16f))
                    .border(1.dp, LanternColors.accent.copy(alpha = 0.5f), RoundedCornerShape(50))
                    .combinedClickable(role = Role.Button, onClickLabel = label, onClick = { actions.applyFilter(chip.remove(filter)) })
                    .padding(start = 12.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, style = Type.label.copy(fontSize = 13.sp), color = LanternColors.accent, maxLines = 1)
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Rounded.Close, stringResource(R.string.hyg_ph_remove_filter, label), tint = LanternColors.accent, modifier = Modifier.size(16.dp))
            }
        }
        // No "Ryd filtre" here: with any filter on, "Nulstil" sits in the header and does it (one way back).
    }
}

@Composable
private fun ResultGrid(
    state: BrowseUiState,
    columns: Int,
    gridState: LazyGridState,
    rowActions: RowActions,
    actions: BrowseActions,
    bottomInset: Dp,
) {
    val current by rememberUpdatedState(state)
    LaunchedEffect(gridState, columns) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .collect { last ->
                if (PhoneRowLogic.shouldLoadMore(last, current.items.size, columns)) actions.loadMore()
            }
    }
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.mapNotNull { current.items.getOrNull(it.index)?.id } }
            .collect { ids -> if (ids.isNotEmpty()) rowActions.visible(current.rowId, ids) }
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = gridState,
        userScrollEnabled = !state.refreshing,
        contentPadding = PaddingValues(start = Gutter, end = Gutter, top = 8.dp, bottom = bottomInset + 32.dp),
        horizontalArrangement = Arrangement.spacedBy(LanternSpacing.phoneTileGap),
        verticalArrangement = Arrangement.spacedBy(LanternSpacing.phoneTileGap),
        modifier = Modifier.fillMaxSize().alpha(if (state.refreshing) 0.4f else 1f),
    ) {
        items(state.items, key = { it.id }, contentType = { "poster" }) { card ->
            val key = sharedKey(card.id, state.rowId)
            val calm = io.github.steffenbb.lanterntv.phone.ui.LocalCalmMode.current
            // "Ikke for mig" fades the tile and the grid closes the gap.
            PosterTile(
                card, key, null, rowActions, fill = true,
                modifier = if (calm) Modifier else Modifier.animateItem(),
            )
        }
        if (state.loadingMore) {
            // Skeleton tiles for the page on its way: the rest of this line, then one more line.
            val pending = (columns - state.items.size % columns) % columns + columns
            items(pending, key = { "more-$it" }, contentType = { "skeleton" }) {
                Skeleton(Modifier.fillMaxWidth().aspectRatio(2f / 3f))
            }
        } else if (state.failure != null) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "failed") {
                ErrorState(state.failure, actions::retry)
            }
        }
    }
}

@Composable
private fun SkeletonGrid(columns: Int) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = Gutter, vertical = 8.dp)) {
        val gap = LanternSpacing.phoneTileGap
        val cell = (maxWidth - gap * (columns - 1)) / columns
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            repeat(4) {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    repeat(columns) { Skeleton(Modifier.width(cell).aspectRatio(2f / 3f)) }
                }
            }
        }
    }
}

@Composable
private fun EmptyFiltered(filtered: Boolean, onClear: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(
            stringResource(if (filtered) CoreR.string.hyg_empty_filtered else CoreR.string.hyg_empty_row),
            style = Type.body,
            color = LanternColors.textMuted,
            textAlign = TextAlign.Center,
        )
        if (filtered) {
            Spacer(Modifier.height(16.dp))
            SecondaryButton(stringResource(CoreR.string.hyg_clear_filters), onClick = onClear)
        }
    }
}

// ---- Sheets ----

@Composable
fun SortSheetContent(sorts: List<Sort>, selected: Sort, onSelect: (Sort) -> Unit) {
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
        Text(stringResource(R.string.hyg_ph_sort_by), style = Type.headline, color = LanternColors.text, modifier = Modifier.padding(horizontal = Gutter, vertical = 8.dp))
        sorts.forEach { sort ->
            OptionRow(stringResource(LanternLabels.sort(sort)), null, sort == selected, multi = false) { onSelect(sort) }
        }
    }
}

/** One or every filter group, editing the draft; "Vis resultater" applies it. */
@Composable
fun FilterSheetContent(
    groups: List<FilterGroup>,
    draft: Filter,
    facets: Facets,
    actions: BrowseActions,
    onDone: () -> Unit,
) {
    val lang = currentLanguage()
    Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
        ) {
            if (groups.size > 1) {
                Text(stringResource(R.string.hyg_ph_filters), style = Type.headline, color = LanternColors.text, modifier = Modifier.padding(horizontal = Gutter, vertical = 8.dp))
            }
            groups.forEach { group ->
                GroupSection(group, draft, facets, actions, lang, showTitle = true, large = groups.size == 1)
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Gutter, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SecondaryButton(stringResource(CoreR.string.hyg_clear_filters), onClick = {
                actions.editDraft { current -> groups.fold(current) { f, g -> clearGroup(f, g) } }
            })
            PrimaryButton(stringResource(R.string.hyg_ph_show_count), null, onClick = onDone, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun ColumnScope.GroupSection(
    group: FilterGroup,
    draft: Filter,
    facets: Facets,
    actions: BrowseActions,
    lang: String,
    showTitle: Boolean,
    large: Boolean,
) {
    if (showTitle) {
        Text(
            stringResource(groupLabel(group)),
            style = if (large) Type.headline else Type.rowTitle.copy(fontSize = 16.sp),
            color = LanternColors.text,
            modifier = Modifier.padding(start = Gutter, end = Gutter, top = if (large) 8.dp else 16.dp, bottom = 4.dp),
        )
    }
    val any = stringResource(R.string.hyg_ph_any)
    when (group) {
        FilterGroup.TYPE -> {
            OptionRow(stringResource(CoreR.string.hyg_filter_type_movies), null, CardKind.MOVIE in draft.kinds, multi = true) {
                actions.editDraft { it.copy(kinds = it.kinds.toggle(CardKind.MOVIE)) }
            }
            OptionRow(stringResource(CoreR.string.hyg_filter_type_series), null, CardKind.SERIES in draft.kinds, multi = true) {
                actions.editDraft { it.copy(kinds = it.kinds.toggle(CardKind.SERIES)) }
            }
        }
        FilterGroup.GENRE -> FilterBar.ordered(facets.genres).forEach { (genre, count) ->
            OptionRow(genre, count, genre in draft.genres, multi = true) { actions.editDraft { it.copy(genres = it.genres.toggle(genre)) } }
        }
        FilterGroup.DECADE -> {
            OptionRow(any, null, draft.yearFrom == null && draft.yearTo == null, multi = false) { actions.editDraft { it.copy(yearFrom = null, yearTo = null) } }
            FilterBar.decades(facets).forEach { (decade, count) ->
                OptionRow(stringResource(CoreR.string.hyg_filter_decade_value, decade), count, draft.yearFrom == decade, multi = false) {
                    actions.editDraft { it.copy(yearFrom = decade, yearTo = decade + 9) }
                }
            }
        }
        FilterGroup.RUNTIME -> {
            val band = RuntimeBand.of(draft)
            OptionRow(any, null, draft.runtimeMinMinutes == null && draft.runtimeMaxMinutes == null, multi = false) {
                actions.editDraft { it.copy(runtimeMinMinutes = null, runtimeMaxMinutes = null) }
            }
            RuntimeBand.entries.forEach { option ->
                OptionRow(stringResource(runtimeLabel(option)), null, band == option, multi = false) {
                    actions.editDraft { it.copy(runtimeMinMinutes = option.min, runtimeMaxMinutes = option.max) }
                }
            }
        }
        FilterGroup.LANGUAGE -> FilterBar.ordered(facets.languages).forEach { (code, count) ->
            OptionRow(FilterBar.languageName(code, lang), count, code in draft.languages, multi = true) {
                actions.editDraft { it.copy(languages = it.languages.toggle(code)) }
            }
        }
        FilterGroup.COUNTRY -> FilterBar.ordered(facets.countries).forEach { (code, count) ->
            OptionRow(FilterBar.countryName(code, lang), count, code in draft.countries, multi = true) {
                actions.editDraft { it.copy(countries = it.countries.toggle(code)) }
            }
        }
        FilterGroup.AGE -> {
            OptionRow(any, null, draft.maxAgeRating == null, multi = false) { actions.editDraft { it.copy(maxAgeRating = null) } }
            FilterBar.ageOptions(facets).forEach { (rating, count) ->
                OptionRow(ageLabel(rating, lang), count, draft.maxAgeRating == rating, multi = false) { actions.editDraft { it.copy(maxAgeRating = rating) } }
            }
        }
        FilterGroup.MIN_RATING -> {
            OptionRow(any, null, draft.minRating == null, multi = false) { actions.editDraft { it.copy(minRating = null) } }
            FilterBar.minRatings.forEach { rating ->
                OptionRow(stringResource(R.string.hyg_ph_rating_at_least, LanternFormat.score(rating, lang) ?: ""), null, draft.minRating == rating, multi = false) {
                    actions.editDraft { it.copy(minRating = rating) }
                }
            }
        }
        FilterGroup.WATCHED -> Watched.entries.forEach { watched ->
            OptionRow(stringResource(LanternLabels.watched(watched)), null, draft.watched == watched, multi = false) { actions.editDraft { it.copy(watched = watched) } }
        }
        FilterGroup.MY_LIST -> {
            OptionRow(any, null, draft.onMyList == null, multi = false) { actions.editDraft { it.copy(onMyList = null) } }
            OptionRow(stringResource(CoreR.string.hyg_filter_on_my_list), null, draft.onMyList == true, multi = false) { actions.editDraft { it.copy(onMyList = true) } }
        }
        FilterGroup.QUALITY -> FilterBar.ordered(facets.quality).forEach { (value, count) ->
            val label = LanternLabels.quality(value)?.let { stringResource(it) } ?: value.uppercase()
            OptionRow(label, count, value in draft.quality, multi = true) { actions.editDraft { it.copy(quality = it.quality.toggle(value)) } }
        }
        FilterGroup.FRIENDS -> {
            OptionRow(any, null, draft.friendsSeen == null, multi = false) { actions.editDraft { it.copy(friendsSeen = null) } }
            OptionRow(stringResource(CoreR.string.hyg_filter_friends_seen), null, draft.friendsSeen == true, multi = false) { actions.editDraft { it.copy(friendsSeen = true) } }
        }
    }
}

@Composable
private fun OptionRow(label: String, count: Int?, selected: Boolean, multi: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(role = if (multi) Role.Checkbox else Role.RadioButton, onClick = onClick)
            .padding(horizontal = Gutter, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val shape = if (multi) RoundedCornerShape(6.dp) else CircleShape
        Box(
            Modifier
                .size(22.dp)
                .clip(shape)
                .then(if (selected) Modifier.background(LanternColors.accent) else Modifier.border(1.5.dp, LanternColors.textFaint, shape)),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(Icons.Rounded.Check, null, tint = LanternColors.onAccent, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(14.dp))
        Text(label, style = Type.body, color = LanternColors.text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (count != null) Text(count.toString(), style = Type.meta, color = LanternColors.textFaint)
    }
}

private fun <T> Set<T>.toggle(value: T): Set<T> = if (value in this) this - value else this + value

internal fun clearGroup(filter: Filter, group: FilterGroup): Filter = when (group) {
    FilterGroup.TYPE -> filter.copy(kinds = emptySet())
    FilterGroup.GENRE -> filter.copy(genres = emptySet())
    FilterGroup.DECADE -> filter.copy(yearFrom = null, yearTo = null)
    FilterGroup.RUNTIME -> filter.copy(runtimeMinMinutes = null, runtimeMaxMinutes = null)
    FilterGroup.LANGUAGE -> filter.copy(languages = emptySet())
    FilterGroup.COUNTRY -> filter.copy(countries = emptySet())
    FilterGroup.AGE -> filter.copy(maxAgeRating = null)
    FilterGroup.MIN_RATING -> filter.copy(minRating = null)
    FilterGroup.WATCHED -> filter.copy(watched = Watched.ANY)
    FilterGroup.MY_LIST -> filter.copy(onMyList = null)
    FilterGroup.QUALITY -> filter.copy(quality = emptySet())
    FilterGroup.FRIENDS -> filter.copy(friendsSeen = null)
}

internal fun groupLabel(group: FilterGroup): Int = when (group) {
    FilterGroup.TYPE -> CoreR.string.hyg_filter_type
    FilterGroup.GENRE -> CoreR.string.hyg_filter_genre
    FilterGroup.DECADE -> CoreR.string.hyg_filter_decade
    FilterGroup.RUNTIME -> CoreR.string.hyg_filter_runtime
    FilterGroup.LANGUAGE -> CoreR.string.hyg_filter_language
    FilterGroup.COUNTRY -> CoreR.string.hyg_filter_country
    FilterGroup.AGE -> CoreR.string.hyg_filter_age
    FilterGroup.MIN_RATING -> CoreR.string.hyg_filter_min_rating
    FilterGroup.WATCHED -> CoreR.string.hyg_filter_watched
    FilterGroup.MY_LIST -> CoreR.string.hyg_filter_on_my_list
    FilterGroup.QUALITY -> CoreR.string.hyg_filter_quality
    FilterGroup.FRIENDS -> CoreR.string.hyg_filter_friends_seen
}

private fun runtimeLabel(band: RuntimeBand): Int = when (band) {
    RuntimeBand.SHORT -> CoreR.string.hyg_filter_runtime_short
    RuntimeBand.MEDIUM -> CoreR.string.hyg_filter_runtime_medium
    RuntimeBand.LONG -> CoreR.string.hyg_filter_runtime_long
}

@Composable
private fun ageLabel(rating: String, lang: String): String =
    if (rating == "A") stringResource(CoreR.string.hyg_age_all) else stringResource(R.string.hyg_ph_age_up_to, rating)

@Composable
private fun activeLabel(chip: ActiveFilter): String {
    val lang = currentLanguage()
    return when (chip) {
        is ActiveFilter.Kind -> stringResource(if (chip.kind == CardKind.SERIES) CoreR.string.hyg_filter_type_series else CoreR.string.hyg_filter_type_movies)
        is ActiveFilter.Genre -> chip.genre
        is ActiveFilter.Decade -> chip.from?.let { stringResource(CoreR.string.hyg_filter_decade_value, it) } ?: "–${chip.to}"
        is ActiveFilter.Runtime -> chip.band?.let { stringResource(runtimeLabel(it)) } ?: listOfNotNull(chip.min, chip.max).joinToString("–") + " min"
        is ActiveFilter.Language -> FilterBar.languageName(chip.code, lang)
        is ActiveFilter.Country -> FilterBar.countryName(chip.code, lang)
        is ActiveFilter.Age -> ageLabel(chip.rating, lang)
        is ActiveFilter.MinRating -> stringResource(R.string.hyg_ph_rating_at_least, LanternFormat.score(chip.rating, lang) ?: "")
        is ActiveFilter.Seen -> stringResource(LanternLabels.watched(chip.watched))
        is ActiveFilter.MyList -> stringResource(CoreR.string.hyg_filter_on_my_list)
        is ActiveFilter.Quality -> LanternLabels.quality(chip.value)?.let { stringResource(it) } ?: chip.value.uppercase()
        is ActiveFilter.Friends -> stringResource(CoreR.string.hyg_filter_friends_seen)
    }
}
