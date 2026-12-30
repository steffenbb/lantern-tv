package io.github.steffenbb.lanterntv.tv.search

import io.github.steffenbb.lanterntv.tv.design.hygFocusRestorer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SpaceBar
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.core.R
import io.github.steffenbb.lanterntv.core.data.FeedbackRepository
import io.github.steffenbb.lanterntv.core.data.SearchMode
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.core.ui.LanternLabels
import io.github.steffenbb.lanterntv.core.ui.LanternSearchViewModel
import io.github.steffenbb.lanterntv.core.ui.SearchUiState
import io.github.steffenbb.lanterntv.tv.LocalLanternTvNavigator
import io.github.steffenbb.lanterntv.tv.R as TvR
import io.github.steffenbb.lanterntv.tv.design.hygFocusFrame
import io.github.steffenbb.lanterntv.tv.design.HygButton
import io.github.steffenbb.lanterntv.tv.design.HygButtonKind
import io.github.steffenbb.lanterntv.tv.design.HygChip
import io.github.steffenbb.lanterntv.tv.design.HygIcon
import io.github.steffenbb.lanterntv.tv.design.HygText
import io.github.steffenbb.lanterntv.tv.design.TvType
import io.github.steffenbb.lanterntv.tv.design.LocalHygStartInset
import io.github.steffenbb.lanterntv.tv.rows.HygRow
import androidx.compose.runtime.CompositionLocalProvider
import io.github.steffenbb.lanterntv.tv.design.safeStart
import io.github.steffenbb.lanterntv.tv.design.hygPressable
import io.github.steffenbb.lanterntv.tv.design.rememberFocusState
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackHandler
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackPanel
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackTarget
import io.github.steffenbb.lanterntv.tv.feedback.rememberFeedbackHandler
import io.github.steffenbb.lanterntv.tv.rows.PosterTile
import io.github.steffenbb.lanterntv.tv.rows.TileActions
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/** What the search screen's keyboard and chips do. */
@Immutable
data class SearchCallbacks(
    val onText: (String) -> Unit = {},
    val onMode: (SearchMode) -> Unit = {},
    val onSubmit: () -> Unit = {},
    val onUseSuggestion: () -> Unit = {},
    val onVisible: (List<String>) -> Unit = {},
    /** Null when no speech recogniser is installed. */
    val onVoice: (() -> Unit)? = null,
    /** Cards of a universal-search section ("search:people" …) on screen. */
    val onSectionVisible: (rowId: String, ids: List<String>) -> Unit = { _, _ -> },
    val onRemoveRecent: (String) -> Unit = {},
    val onClearRecent: () -> Unit = {},
    /** A suggestion chip chosen: its title or person opens. */
    val onOpenSuggestion: (io.github.steffenbb.lanterntv.api.model.SearchSuggestion) -> Unit = {},
    /** Removes a parsed mood filter chip and re-runs mood search. */
    val onRemoveMoodChip: (io.github.steffenbb.lanterntv.api.model.MoodChip) -> Unit = {},
    /** Filters mood search to "movie", "tv", or null (all). */
    val onMoodType: (String?) -> Unit = {},
)

/**
 * Search: the on-screen keyboard on the left, results on the right. [voice]
 * gives the app's speech search, when there is one; its result arrives
 * through [voiceText].
 */
@Composable
fun LanternTvSearchScreen(
    modifier: Modifier = Modifier,
    topInset: Dp = 0.dp,
    onVoice: (() -> Unit)? = null,
    voiceText: String? = null,
    entryFocusRequester: FocusRequester? = null,
    /** Titles the server does not have that can be requested ("Kan ønskes"), for the text in the field. */
    requestRow: io.github.steffenbb.lanterntv.api.model.Row? = null,
    onRequestOpen: (Card) -> Unit = {},
    onTextChanged: (String) -> Unit = {},
) {
    val navigator = LocalLanternTvNavigator.current
    val vm = koinViewModel<LanternSearchViewModel>(key = "lantern-search")
    val state by vm.state.collectAsStateWithLifecycle()
    val textChanged by rememberUpdatedState(onTextChanged)
    val requestOpen by rememberUpdatedState(onRequestOpen)
    LaunchedEffect(state.text, state.mode) { if (state.mode == SearchMode.TYPED) textChanged(state.text) }
    LaunchedEffect(voiceText) { voiceText?.takeIf { it.isNotBlank() }?.let(vm::setText) }
    LaunchedEffect(vm) { vm.refreshRecent() }
    val handler = rememberFeedbackHandler(koinInject<FeedbackRepository>())
    val actions = remember(vm, navigator) {
        TileActions(
            onOpen = { card, rowId ->
                if (rowId == RequestsRowId) {
                    requestOpen(card)
                    return@TileActions
                }
                // Opening a result keeps the text among the recent searches (per profile).
                navigator.go(vm.open(card, rowId ?: LanternSearchViewModel.ROW))
            },
            onPlay = { intent, card, _ ->
                vm.open(card)
                navigator.play(intent.id, intent.kind, intent.resumeSeconds)
            },
        )
    }
    LanternTvSearchContent(
        state = state,
        actions = actions,
        feedback = handler,
        callbacks = SearchCallbacks(
            onText = vm::setText,
            onMode = vm::setMode,
            onSubmit = vm::submit,
            onUseSuggestion = vm::useSuggestion,
            onVisible = vm::onVisible,
            onVoice = onVoice,
            onSectionVisible = { rowId, ids -> vm.onVisible(rowId, ids) },
            onRemoveRecent = vm::removeRecent,
            onClearRecent = vm::clearRecent,
            onOpenSuggestion = { navigator.go(vm.openSuggestion(it)) },
            onRemoveMoodChip = vm::removeMoodChip,
            onMoodType = { type ->
                vm.setMoodType(type)
                if (vm.state.value.text.trim().length >= 2) vm.submit()
            },
        ),
        modifier = modifier,
        topInset = topInset,
        entryFocusRequester = entryFocusRequester,
        requestRow = requestRow,
    )
}

/** The row id of request results in search. */
const val RequestsRowId = "requests"


@Composable
fun LanternTvSearchContent(
    state: SearchUiState,
    actions: TileActions,
    feedback: FeedbackHandler,
    callbacks: SearchCallbacks,
    modifier: Modifier = Modifier,
    topInset: Dp = 0.dp,
    entryFocusRequester: FocusRequester? = null,
    recent: List<String> = state.recent,
    claimFocus: Boolean = true,
    requestRow: io.github.steffenbb.lanterntv.api.model.Row? = null,
) {
    var feedbackTarget by remember { mutableStateOf<FeedbackTarget?>(null) }
    val firstKey = entryFocusRequester ?: remember { FocusRequester() }
    val tileActions = remember(actions) {
        TileActions(onOpen = actions.onOpen, onPlay = actions.onPlay, onLongPress = { c, _ -> feedbackTarget = FeedbackTarget(c, null) })
    }
    Row(
        modifier
            .fillMaxSize()
            .background(LanternColors.background)
            .padding(top = topInset + LanternSpacing.tvSafeVertical, start = safeStart()),
        horizontalArrangement = Arrangement.spacedBy(32.dp),
    ) {
        Column(Modifier.width(KeyboardWidth).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SearchField(state)
            ModeChips(state, callbacks)
            if (state.mode == SearchMode.MOOD) {
                MoodTypeChips(state.moodType, callbacks.onMoodType)
            }
            Keyboard(
                firstKey = firstKey,
                onKey = { callbacks.onText(state.text + it) },
                onSpace = { if (state.text.isNotEmpty() && !state.text.endsWith(' ')) callbacks.onText(state.text + " ") },
                onDelete = { callbacks.onText(state.text.dropLast(1)) },
                onClear = { callbacks.onText("") },
                onVoice = callbacks.onVoice,
            )
            if (state.mode == SearchMode.MOOD) {
                HygButton(
                    stringResource(TvR.string.hyg_tv_mood_search),
                    onClick = callbacks.onSubmit,
                    icon = Icons.Rounded.AutoAwesome,
                    kind = HygButtonKind.Primary,
                    previewKey = "mood:submit",
                )
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight()) {
            val notInSiloTitle = stringResource(io.github.steffenbb.lanterntv.core.R.string.hyg_search_not_in_silo)
            val effectiveRequestRow = when {
                state.mode != SearchMode.TYPED -> null
                requestRow?.items?.isNotEmpty() == true -> requestRow
                state.requestable.isNotEmpty() -> io.github.steffenbb.lanterntv.api.model.Row(
                    id = "search:requests",
                    kind = "requests",
                    style = io.github.steffenbb.lanterntv.api.model.Style.POSTER,
                    title = notInSiloTitle,
                    items = state.requestable,
                    browsable = false,
                )
                else -> null
            }
            Results(state, tileActions, callbacks, recent, effectiveRequestRow)
        }
    }
    if (claimFocus) {
        LaunchedEffect(Unit) {
            repeat(8) {
                delay(32)
                if (runCatching { firstKey.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            }
        }
    }
    feedbackTarget?.let { target ->
        FeedbackPanel(target, feedback, onDismiss = { feedbackTarget = null }, onNotForMe = { feedback.notForMe(it) }, onFewerLikeRow = null)
    }
}

private val KeyboardWidth = 330.dp

@Composable
private fun SearchField(state: SearchUiState) {
    val mood = state.mode == SearchMode.MOOD
    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .background(LanternColors.surface2, RoundedCornerShape(14.dp))
            .border(1.dp, if (mood) LanternColors.accent.copy(alpha = 0.6f) else LanternColors.outline, RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HygIcon(if (mood) Icons.Rounded.AutoAwesome else Icons.Rounded.Search, if (mood) LanternColors.accent else LanternColors.textMuted, size = 22.dp)
        if (state.text.isEmpty()) {
            HygText(stringResource(if (mood) R.string.hyg_mood_hint else R.string.hyg_search_hint), TvType.meta, LanternColors.textFaint)
        } else {
            HygText(state.text + "▏", TvType.body.copy(fontWeight = FontWeight.Medium))
        }
    }
}

@Composable
private fun ModeChips(state: SearchUiState, callbacks: SearchCallbacks) {
    Row(Modifier.focusGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        HygChip(
            stringResource(TvR.string.hyg_tv_search_titles),
            onClick = { callbacks.onMode(SearchMode.TYPED) },
            selected = state.mode == SearchMode.TYPED,
            leadingIcon = Icons.Rounded.Search,
            previewKey = "mode:typed",
        )
        HygChip(
            stringResource(R.string.hyg_try_mood),
            onClick = { callbacks.onMode(SearchMode.MOOD) },
            selected = state.mode == SearchMode.MOOD,
            leadingIcon = Icons.Rounded.AutoAwesome,
            previewKey = "mode:mood",
        )
    }
}

@Composable
private fun MoodTypeChips(selected: String?, onSelect: (String?) -> Unit) {
    Row(Modifier.focusGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            null to R.string.hyg_pick_three_all,
            "movie" to R.string.hyg_movies,
            "tv" to R.string.hyg_series,
        ).forEach { (type, labelRes) ->
            HygChip(
                stringResource(labelRes),
                onClick = { onSelect(type) },
                selected = selected == type,
                previewKey = "moodtype:${type ?: "all"}",
            )
        }
    }
}

private val KeyRows = listOf("abcdefg", "hijklmn", "opqrstu", "vwxyzæø", "å123456", "7890-'.")

@Composable
private fun Keyboard(
    firstKey: FocusRequester,
    onKey: (String) -> Unit,
    onSpace: () -> Unit,
    onDelete: () -> Unit,
    onClear: () -> Unit,
    onVoice: (() -> Unit)?,
) {
    Column(Modifier.hygFocusRestorer(firstKey).focusGroup(), verticalArrangement = Arrangement.spacedBy(KeyGap)) {
        KeyRows.forEachIndexed { r, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(KeyGap)) {
                row.forEachIndexed { c, ch ->
                    Key(
                        ch.toString(),
                        onClick = { onKey(ch.toString()) },
                        modifier = if (r == 0 && c == 0) Modifier.focusRequester(firstKey) else Modifier,
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(KeyGap)) {
            Key(stringResource(TvR.string.hyg_tv_space), onSpace, icon = Icons.Rounded.SpaceBar, span = 3)
            Key(stringResource(TvR.string.hyg_tv_delete), onDelete, icon = Icons.AutoMirrored.Rounded.Backspace, span = 2)
            if (onVoice != null) {
                Key(stringResource(TvR.string.hyg_tv_voice), onVoice, icon = Icons.Rounded.Mic, span = 2)
            } else {
                Key(stringResource(TvR.string.hyg_tv_clear), onClear, span = 2)
            }
        }
    }
}

private val KeySize = 42.dp
private val KeyGap = 6.dp

@Composable
private fun Key(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, span: Int = 1) {
    val flag = rememberFocusState("key:$label")
    val focused = flag.focused
    Box(
        modifier
            .size(KeySize * span + KeyGap * (span - 1), KeySize)
            .hygFocusFrame(focused, corner = 10.dp, scaleTo = 1.08f, glow = false)
            .background(if (focused) LanternColors.text else LanternColors.surface, RoundedCornerShape(10.dp))
            .hygPressable(flag, label, onClick),
        contentAlignment = Alignment.Center,
    ) {
        val color = if (focused) LanternColors.background else LanternColors.text
        if (icon != null) {
            HygIcon(icon, color, size = 22.dp, description = label)
        } else {
            HygText(label, TvType.meta.copy(fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center), color)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Results(state: SearchUiState, actions: TileActions, callbacks: SearchCallbacks, recent: List<String>, requests: io.github.steffenbb.lanterntv.api.model.Row?) {
    val mood = state.mode == SearchMode.MOOD
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (!mood && state.suggestions.isNotEmpty()) SuggestionChips(state.suggestions, callbacks.onOpenSuggestion)
        if (mood && state.moodChips.isNotEmpty()) {
            FlowRow(
                Modifier.fillMaxWidth().focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.moodChips.forEach { chip ->
                    HygChip(
                        "${chip.label} ×",
                        onClick = { callbacks.onRemoveMoodChip(chip) },
                        selected = true,
                        previewKey = "moodchip:${chip.key}:${chip.value}",
                    )
                }
            }
        }
        state.suggestion?.let { s ->
            HygChip(stringResource(R.string.hyg_did_you_mean, s), onClick = callbacks.onUseSuggestion, leadingIcon = Icons.Rounded.AutoAwesome, previewKey = "suggestion")
        }
        when {
            state.top != null || state.sections.isNotEmpty() -> UniversalResults(state, actions, callbacks, requests)
            state.items.isNotEmpty() -> {
                state.resultsFor?.let { HygText(stringResource(TvR.string.hyg_tv_results_for, it), TvType.rowTitle) }
                if (requests != null) RequestRow(requests, actions)
                ResultGrid(state.items, actions, callbacks)
            }
            requests != null && !state.loading -> {
                // Nothing in Silo: what can be requested instead (suggestions remain visible above).
                state.resultsFor?.let { HygText(stringResource(R.string.hyg_empty_search, it), TvType.rowTitle, LanternColors.textMuted) }
                RequestRow(requests, actions)
            }
            state.loading -> SkeletonResults()
            state.failure != null -> HygText(stringResource(LanternLabels.failure(state.failure!!)), TvType.body, LanternColors.textMuted)
            state.isEmptyResult && state.resultsFor != null ->
                HygText(stringResource(R.string.hyg_empty_search, state.resultsFor!!), TvType.rowTitle, LanternColors.textMuted)
            else -> {
                if (!mood && recent.isNotEmpty()) {
                    HygText(stringResource(R.string.hyg_recent_searches), TvType.rowTitle)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        recent.forEach { r ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                HygChip(r, onClick = { callbacks.onText(r) }, leadingIcon = Icons.Rounded.History, previewKey = "recent:$r")
                                val removeFlag = rememberFocusState("recent:rm:$r")
                                Box(
                                    Modifier
                                        .size(36.dp)
                                        .hygFocusFrame(removeFlag.focused, corner = 999.dp, scaleTo = 1.05f, glow = false)
                                        .background(if (removeFlag.focused) LanternColors.text else LanternColors.surface2, RoundedCornerShape(999.dp))
                                        .border(1.dp, if (removeFlag.focused) LanternColors.text else LanternColors.outline, RoundedCornerShape(999.dp))
                                        .hygPressable(removeFlag, stringResource(TvR.string.hyg_tv_remove_recent, r), { callbacks.onRemoveRecent(r) }),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    HygIcon(Icons.Rounded.Close, if (removeFlag.focused) LanternColors.background else LanternColors.textMuted, size = 16.dp)
                                }
                            }
                        }
                        HygChip(stringResource(R.string.hyg_w_clear_recent), onClick = callbacks.onClearRecent, previewKey = "recent:clear")
                    }
                    Spacer(Modifier.height(8.dp))
                }
                HygText(stringResource(if (mood) R.string.hyg_empty_mood else TvR.string.hyg_tv_mood_examples_title), TvType.rowTitle)
                val examples = listOf(TvR.string.hyg_tv_mood_example_1, TvR.string.hyg_tv_mood_example_2, TvR.string.hyg_tv_mood_example_3).map { stringResource(it) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    examples.forEach { e ->
                        HygChip(
                            e,
                            onClick = {
                                callbacks.onMode(SearchMode.MOOD)
                                callbacks.onText(e)
                                callbacks.onSubmit()
                            },
                            leadingIcon = Icons.Rounded.AutoAwesome,
                            previewKey = "example:$e",
                        )
                    }
                }
            }
        }
    }
}

private const val ResultColumns = 4

@Composable
private fun ResultGrid(items: List<Card>, actions: TileActions, callbacks: SearchCallbacks) {
    val grid = rememberLazyGridState()
    val report by rememberUpdatedState(callbacks.onVisible)
    LaunchedEffect(grid) {
        snapshotFlow { grid.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String } }
            .distinctUntilChanged()
            .collect { ids ->
                delay(600)
                if (ids.isNotEmpty()) report(ids)
            }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val gap = LanternSpacing.tvTileGap
        val cellW = (maxWidth - LanternSpacing.tvSafeHorizontal - gap * (ResultColumns - 1)) / ResultColumns
        LazyVerticalGrid(
            columns = GridCells.Fixed(ResultColumns),
            state = grid,
            modifier = Modifier.fillMaxSize().hygFocusRestorer().focusGroup(),
            contentPadding = PaddingValues(end = LanternSpacing.tvSafeHorizontal, top = 14.dp, bottom = 60.dp),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap + 8.dp),
        ) {
            itemsIndexed(items, key = { _, c -> c.id }, contentType = { _, _ -> "poster" }) { _, card ->
                PosterTile(card, "search", actions, Modifier.animateItem(fadeInSpec = null), width = cellW, height = cellW * 1.5f)
            }
        }
    }
}

@Composable
private fun SkeletonResults() {
    Row(horizontalArrangement = Arrangement.spacedBy(LanternSpacing.tvTileGap), modifier = Modifier.padding(top = 14.dp)) {
        repeat(ResultColumns) {
            Box(Modifier.size(120.dp, 180.dp).background(LanternColors.surface2, RoundedCornerShape(LanternSpacing.tileCorner)))
        }
    }
}

/** Request results ("Kan ønskes") as a row flush with the results column. */
@Composable
private fun RequestRow(row: io.github.steffenbb.lanterntv.api.model.Row, actions: TileActions) {
    CompositionLocalProvider(LocalHygStartInset provides -LanternSpacing.tvSafeHorizontal) {
        HygRow(row, actions)
    }
}


/** Titles and people for what is typed so far, first on the right of the keyboard: OK opens them. */
@Composable
private fun SuggestionChips(
    suggestions: List<io.github.steffenbb.lanterntv.api.model.SearchSuggestion>,
    onOpen: (io.github.steffenbb.lanterntv.api.model.SearchSuggestion) -> Unit,
) {
    androidx.compose.foundation.lazy.LazyRow(
        Modifier.fillMaxWidth().focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(end = 48.dp),
    ) {
        items(suggestions.size, key = { "${suggestions[it].kind}:${suggestions[it].id}" }) { n ->
            val suggestion = suggestions[n]
            val text = suggestion.year?.takeIf { suggestion.kind == "title" && it > 0 }?.let { "${suggestion.text} · $it" } ?: suggestion.text
            HygChip(
                text,
                onClick = { onOpen(suggestion) },
                leadingIcon = when {
                    suggestion.kind == "person" -> Icons.Rounded.Person
                    suggestion.mediaType == "tv" -> Icons.Rounded.Tv
                    else -> Icons.Rounded.Movie
                },
                previewKey = "suggest:${suggestion.kind}:${suggestion.id}",
                contentDescription = "$text, ${stringResource(io.github.steffenbb.lanterntv.core.ui.SuggestionLabels.kind(suggestion))}",
            )
        }
    }
}
