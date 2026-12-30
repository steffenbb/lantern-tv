package io.github.steffenbb.lanterntv.tv.page

import io.github.steffenbb.lanterntv.tv.design.hygFocusRestorer

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.background
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import io.github.steffenbb.lanterntv.tv.rows.RowStage
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import io.github.steffenbb.lanterntv.api.model.BrowseQuery
import io.github.steffenbb.lanterntv.api.model.Filter
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.core.data.BrowseRepository
import io.github.steffenbb.lanterntv.core.net.LanternResult
import io.github.steffenbb.lanterntv.tv.R as TvR
import io.github.steffenbb.lanterntv.tv.design.safeStart
import io.github.steffenbb.lanterntv.tv.rows.RowStyles
import io.github.steffenbb.lanterntv.tv.rows.TrailerPreviewOverlay
import io.github.steffenbb.lanterntv.tv.rows.moodGenre
import kotlinx.coroutines.launch
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.core.R
import io.github.steffenbb.lanterntv.core.data.FeedbackRepository
import io.github.steffenbb.lanterntv.core.data.SearchMode
import io.github.steffenbb.lanterntv.core.data.SearchRepository
import io.github.steffenbb.lanterntv.core.data.SearchRequest
import io.github.steffenbb.lanterntv.core.calendar.CalendarAgenda
import io.github.steffenbb.lanterntv.core.calendar.CalendarWeek
import io.github.steffenbb.lanterntv.core.calendar.LocalCalendarWeek
import io.github.steffenbb.lanterntv.core.ui.FinishPrompt
import io.github.steffenbb.lanterntv.core.ui.LanternCalendarViewModel
import io.github.steffenbb.lanterntv.core.ui.SessionPivot
import io.github.steffenbb.lanterntv.tv.discovery.FinishPanel
import io.github.steffenbb.lanterntv.tv.discovery.PickThreePanel
import io.github.steffenbb.lanterntv.tv.discovery.SurprisePanel
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternMotion
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.net.LanternApi
import io.github.steffenbb.lanterntv.core.ui.LanternPageViewModel
import io.github.steffenbb.lanterntv.core.ui.PageUiState
import io.github.steffenbb.lanterntv.tv.LocalLanternTvNavigator
import io.github.steffenbb.lanterntv.tv.calm.LocalLanternMotion
import io.github.steffenbb.lanterntv.tv.common.HygErrorState
import io.github.steffenbb.lanterntv.tv.common.UndoPill
import io.github.steffenbb.lanterntv.tv.design.HygButton
import io.github.steffenbb.lanterntv.tv.design.HygButtonKind
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackHandler
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackPanel
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackTarget
import io.github.steffenbb.lanterntv.tv.feedback.rememberFeedbackHandler
import io.github.steffenbb.lanterntv.tv.focus.PivotBringIntoViewSpec
import io.github.steffenbb.lanterntv.tv.rows.HeroRotation
import io.github.steffenbb.lanterntv.tv.rows.HygRow
import io.github.steffenbb.lanterntv.tv.rows.SkeletonRow
import io.github.steffenbb.lanterntv.tv.rows.TileActions
import io.github.steffenbb.lanterntv.tv.rows.playIntentFor
import kotlinx.coroutines.delay
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** The card the detail area shows, and the row it came from ([HeroRow] for the hero). */
@Immutable
data class FocusedCard(val card: Card, val rowId: String?)

const val HeroRow = "\u0000hero"

/** Whether a page that could not load should give way to the forked client's own screen. */
fun shouldFallBack(state: PageUiState): Boolean {
    if (!state.isEmpty || state.loading || state.fromCache) return false
    return when (state.failure) {
        ApiFailure.Unauthorized, is ApiFailure.Network, is ApiFailure.Server -> true
        else -> false
    }
}

/** Fetches a row's cards (`GET /v1/rows/{id}`), optionally filtered; null when it fails. */
fun interface RowLoader {
    suspend fun load(rowId: String, filter: Filter?): List<Card>?

    companion object {
        val None = RowLoader { _, _ -> null }
    }
}

/** What the page's rows and panels ask of the app beyond the tiles' own actions. */
@Immutable
data class PageCallbacks(
    val onRetry: () -> Unit = {},
    val onVisible: (rowId: String?, ids: List<String>) -> Unit = { _, _ -> },
    /** "Færre som denne række", sent to the server; the page hides the row at once. */
    val onFewerRow: (Row) -> Unit = {},
    val onUndoFewerRow: (Row) -> Unit = {},
    val rowLoader: RowLoader = RowLoader.None,
    /** Fetches mood-search cards (`GET /v1/mood?q=`); null when it fails. */
    val moodLoader: suspend (String) -> List<Card>? = { null },
    /** Back steps inside the page (start of row, top of page); off where the app handles Back itself. */
    val handleBack: Boolean = false,
    /** "Overrask mig" beside the hero's buttons (home); null: no button. */
    val onSurprise: (() -> Unit)? = null,
    /** "Vælg mellem 3" beside "Overrask mig" (home); null: no button. */
    val onPickThree: (() -> Unit)? = null,
    /** "Start smagstest" when [PageUiState.tasteKnown] is false on home; null: no button. */
    val onStartTasteTest: (() -> Unit)? = null,
)

/**
 * Home ("home"), Film ("movie") or Serier ("tv") from lantern-tv-api.
 *
 * [topInset] keeps the detail text clear of the app's menu bar.
 * [focusRequest] changing (a tab chosen in the menu) moves focus to the
 * page's first item; [entryFocusRequester] is attached to that item so the
 * app can claim it too. [fallback] is drawn instead when lantern-tv-api
 * cannot be reached and nothing is cached. [handleBack]: Back goes to the
 * start of the row, then the top of the page, before the app's own Back.
 */
@Composable
fun LanternTvPage(
    pageId: String,
    modifier: Modifier = Modifier,
    topInset: Dp = 0.dp,
    focusRequest: Int = 0,
    entryFocusRequester: FocusRequester? = null,
    onInitialContentFocus: () -> Unit = {},
    onEntryFocusChanged: (Boolean) -> Unit = {},
    handleBack: Boolean = false,
    fallback: (@Composable () -> Unit)? = null,
) {
    val navigator = LocalLanternTvNavigator.current
    val vm = koinViewModel<LanternPageViewModel>(key = "lantern-page:$pageId") { parametersOf(pageId) }
    val state by vm.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(vm) {
        vm.onResume()
        onPauseOrDispose { vm.onPause() }
    }
    if (fallback != null && shouldFallBack(state)) {
        fallback()
        return
    }
    val scope = rememberCoroutineScope()
    val handler = rememberFeedbackHandler(koinInject<FeedbackRepository>())
    val browse = koinInject<BrowseRepository>()
    val search = koinInject<SearchRepository>()
    val api = koinInject<LanternApi>()
    val finishPrompt = koinInject<FinishPrompt>()
    val tastePrompt = koinInject<io.github.steffenbb.lanterntv.core.ui.TasteTestPrompt>()
    val sessionPivot = koinInject<SessionPivot>()
    val pivot by sessionPivot.state.collectAsStateWithLifecycle()
    // "Blev du færdig?" and "taste_test" open their questions; "Overrask mig" its pick; "Vælg mellem 3" quick picker.
    var finishCard by remember { mutableStateOf<Card?>(null) }
    var tasteQueue by remember { mutableStateOf<List<Card>>(emptyList()) }
    var surprise by remember { mutableStateOf(false) }
    var pickThree by remember { mutableStateOf(false) }
    val startTasteTest: () -> Unit = {
        val existing = vm.state.value.rows
            .firstOrNull { io.github.steffenbb.lanterntv.core.ui.TasteTestPrompt.isTasteRow(it) }
            ?.items.orEmpty()
            .distinctBy { it.id }
            .take(5)
        if (existing.isNotEmpty()) {
            tasteQueue = existing
        } else {
            scope.launch {
                val loaded = (api.tasteTest() as? LanternResult.Ok)?.value?.items.orEmpty()
                    .distinctBy { it.id }
                    .take(5)
                if (loaded.isNotEmpty()) tasteQueue = loaded
            }
        }
    }
    val actions = remember(vm, navigator, sessionPivot) {
        TileActions(
            onOpen = { card, rowId ->
                val row = rowId?.let { id -> vm.state.value.rows.firstOrNull { it.id == id } }
                when {
                    row?.kind == FinishPrompt.KIND -> finishCard = card
                    row != null && io.github.steffenbb.lanterntv.core.ui.TasteTestPrompt.isTasteRow(row) -> {
                        val rest = row.items.filterNot { it.id == card.id }.distinctBy { it.id }.take(4)
                        tasteQueue = listOf(card) + rest
                    }
                    else -> {
                        scope.launch { sessionPivot.noteViewed(card) }
                        navigator.go(vm.open(card, rowId?.takeUnless { it == HeroRow }))
                    }
                }
            },
            onPlay = { intent, card, rowId ->
                sessionPivot.notePlayed(intent.id)
                vm.open(card, rowId?.takeUnless { it == HeroRow })
                navigator.play(intent.id, intent.kind, intent.resumeSeconds)
            },
            onSeeAll = { rowId -> navigator.openRow(rowId, pageId) },
        )
    }
    val callbacks = remember(vm, browse, search, handleBack, pageId) {
        PageCallbacks(
            onRetry = vm::refresh,
            onVisible = vm::onVisible,
            onFewerRow = { row ->
                if (row.id == SessionPivot.ROW_ID) sessionPivot.dismissCurrent() else vm.fewerRow(row)
            },
            onUndoFewerRow = vm::undoFewerRow,
            rowLoader = RowLoader { rowId, filter ->
                (browse.load(rowId, pageId, BrowseQuery(filter = filter ?: Filter(), limit = 30)) as? LanternResult.Ok)?.value?.items
            },
            moodLoader = { query ->
                (search.search(SearchRequest(query, SearchMode.MOOD)) as? LanternResult.Ok)?.value?.items
            },
            handleBack = handleBack,
            onSurprise = if (pageId == "home") ({ surprise = true }) else null,
            onPickThree = if (pageId == "home") ({ pickThree = true }) else null,
            onStartTasteTest = if (pageId == "home") startTasteTest else null,
        )
    }
    // "Nyt og kommende": "Denne uge", the calendar's agenda for the week, after "Kommer snart".
    val calendarWeek: CalendarAgenda.OnPage? = if (pageId == "new") {
        val calendarVm = koinViewModel<LanternCalendarViewModel>(key = "lantern-calendar")
        val calendar by calendarVm.state.collectAsStateWithLifecycle()
        val title = stringResource(R.string.hyg_cal_this_week)
        val today = io.github.steffenbb.lanterntv.tv.rows.LocalHygToday.current()
        remember(state, calendar.calendar, title, today) { CalendarAgenda.onPage(state.rows, calendar.calendar, title, today) }
    } else {
        null
    }
    val pivotRowTitle = stringResource(R.string.hyg_pivot_row)
    val pivotSeedText = pivot.seedTitle?.let { stringResource(R.string.hyg_pivot_seed, it) }
    val shown = if (calendarWeek != null) {
        remember(state, calendarWeek) { state.copy(rows = calendarWeek.rows) }
    } else if (pageId == "home" && pivot.items.isNotEmpty() && state.rows.none { pivot.seedId != null && it.reason?.key == pivot.seedId }) {
        remember(state, pivot, pivotRowTitle, pivotSeedText) {
            val pivotRow = Row(
                id = SessionPivot.ROW_ID,
                kind = SessionPivot.ROW_KIND,
                style = Style.POSTER,
                title = pivotRowTitle,
                subtitle = pivotSeedText,
                items = pivot.items,
                browsable = false,
            )
            val withoutOld = state.rows.filterNot { it.id == SessionPivot.ROW_ID }
            val insertAt = if (withoutOld.firstOrNull()?.style == Style.CONTINUE) 1 else 0
            state.copy(rows = withoutOld.toMutableList().apply { add(insertAt.coerceAtMost(size), pivotRow) })
        }
    } else {
        state
    }
    finishCard?.let { card ->
        FinishPanel(card, onAnswer = { answer -> finishPrompt.answer(card, answer) }, onDismiss = { finishCard = null })
    }
    tasteQueue.firstOrNull()?.let { card ->
        val isLast = tasteQueue.size <= 1
        androidx.compose.runtime.key(card.id) {
            io.github.steffenbb.lanterntv.tv.discovery.TasteTestPanel(
                card = card,
                onAnswer = { verdict ->
                    tastePrompt.answer(card, verdict)
                    tasteQueue = tasteQueue.drop(1)
                },
                onOpenTitle = {
                    tasteQueue = emptyList()
                    navigator.go(vm.open(card, null))
                },
                onDismiss = { tasteQueue = emptyList() },
                closeOnAnswer = isLast,
            )
        }
    }
    if (surprise) SurprisePanel(onDismiss = { surprise = false })
    if (pickThree) {
        PickThreePanel(
            rows = shown.rows,
            onPick = { card ->
                scope.launch { sessionPivot.noteViewed(card) }
                navigator.go(vm.open(card, null))
            },
            onDismiss = { pickThree = false },
        )
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalCalendarWeek provides (calendarWeek?.week ?: CalendarWeek())) {
        LanternTvPageContent(
            state = shown,
            baseActions = actions,
            feedback = handler,
            callbacks = callbacks,
            modifier = modifier,
            topInset = topInset,
            focusRequest = focusRequest,
            entryFocusRequester = entryFocusRequester,
            onInitialContentFocus = onInitialContentFocus,
            onEntryFocusChanged = onEntryFocusChanged,
        )
    }
}

/** The page drawn from [state]: detail area, ambient backdrop, rows, panels. Stateless apart from focus. */
@Composable
fun LanternTvPageContent(
    state: PageUiState,
    baseActions: TileActions,
    feedback: FeedbackHandler,
    callbacks: PageCallbacks,
    modifier: Modifier = Modifier,
    topInset: Dp = 0.dp,
    focusRequest: Int = 0,
    entryFocusRequester: FocusRequester? = null,
    onInitialContentFocus: () -> Unit = {},
    onEntryFocusChanged: (Boolean) -> Unit = {},
    preview: PagePreview? = null,
    /** Drawn at the top of the detail area (a brand's logo). */
    header: (@Composable () -> Unit)? = null,
    /** Optional focusable strip rendered inside the LazyColumn above the rows (e.g. Studio Filmserier). */
    leadingItem: (@Composable () -> Unit)? = null,
) {
    BoxWithConstraints(modifier.fillMaxSize().background(LanternColors.background)) {
        val pivotY = maxHeight * LanternSpacing.tvFocusedRowTop
        when {
            state.isEmpty && state.loading -> PageSkeleton(topInset, pivotY)
            state.isEmpty -> HygErrorState(
                failure = state.failure ?: ApiFailure.Server(200, "empty"),
                onRetry = callbacks.onRetry,
                focusRequester = entryFocusRequester,
            )
            else -> PageBody(
                state, baseActions, feedback, callbacks, topInset, pivotY, maxHeight, maxWidth,
                focusRequest, entryFocusRequester, onInitialContentFocus, onEntryFocusChanged, preview, header, leadingItem,
            )
        }
    }
}

/** Snapshot tests: what to show as focused or open, since nothing holds real focus there. */
@Immutable
data class PagePreview(
    val focused: FocusedCard? = null,
    val feedback: FeedbackTarget? = null,
    val undo: Card? = null,
    val undoRow: Row? = null,
    /** Mood row id to chosen chip id. */
    val moods: Map<String, String> = emptyMap(),
)

/** What the five-second undo pill takes back. */
private sealed interface Undoable {
    data class NotForMe(val card: Card) : Undoable
    data class FewerRow(val row: Row) : Undoable
}

@Composable
private fun PageBody(
    state: PageUiState,
    baseActions: TileActions,
    feedback: FeedbackHandler,
    callbacks: PageCallbacks,
    topInset: Dp,
    pivotY: Dp,
    screenHeight: Dp,
    screenWidth: Dp,
    focusRequest: Int,
    entryFocusRequester: FocusRequester?,
    onInitialContentFocus: () -> Unit,
    onEntryFocusChanged: (Boolean) -> Unit,
    preview: PagePreview?,
    header: (@Composable () -> Unit)?,
    leadingItem: (@Composable () -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val hero = remember(state.pageId, state.hero) {
        state.hero.getOrNull(HeroRotation.index(state.pageId, state.hero.size))
    }
    // Cards fetched here: deferred rows' cards, and rows filtered by a mood chip.
    val rowItems = remember { mutableStateMapOf<String, List<Card>>() }
    val rowRefreshing = remember { mutableStateMapOf<String, Boolean>() }
    val failedDeferred = remember { mutableStateMapOf<String, Boolean>() }
    val inFlight = remember { mutableStateMapOf<String, Boolean>() }
    val moods = remember { mutableStateMapOf<String, String>().apply { preview?.moods?.let { putAll(it) } } }
    val moodTitles = remember { mutableStateMapOf<String, String>() }
    val moodResults = remember { mutableStateMapOf<String, Pair<String, List<Card>>>() }
    // The rows as drawn: deferred rows' cards and mood-filtered rows put in. Derived, so the maps are
    // read (not copied) and the list only changes when one of them does.
    // One state object for the life of the page (not keyed on the rows), so the closures and derived
    // states below that read it always see the current rows.
    val stateNow by rememberUpdatedState(state)
    val rows by remember {
        derivedStateOf {
            buildList {
                stateNow.rows.forEach { row ->
                    if (row.id in failedDeferred) return@forEach
                    val items = rowItems[row.id]
                    val mood = moodTitles[row.id]
                    val resolved = when {
                        mood != null && items != null -> row.copy(items = items, title = row.title + " · " + mood)
                        items != null -> row.copy(items = items)
                        else -> row
                    }
                    add(resolved)
                    moodResults[row.id]?.let { (chipTitle, resultItems) ->
                        if (resultItems.isNotEmpty()) {
                            add(
                                Row(
                                    id = "mood_results:${row.id}",
                                    kind = "mood_results",
                                    title = chipTitle,
                                    style = Style.POSTER,
                                    items = resultItems,
                                    browsable = false,
                                ),
                            )
                        }
                    }
                }
            }.distinctBy { it.id }
        }
    }
    // The focused card. Written on every move along a row; read only by the detail text, the
    // backdrop, the trailer preview and the full-screen row, so a move does not recompose the page.
    var focused by remember { mutableStateOf(preview?.focused) }
    var focusedRowId by remember { mutableStateOf(preview?.focused?.rowId) }
    var focusedIndex by remember { mutableIntStateOf(0) }
    val rowScrolledAlong by remember { derivedStateOf { focusedIndex > 0 } }
    // The last row that had focus (-1 on the hero): rows above it are hidden, as the detail area is there.
    var pivotRowIndex by remember { mutableIntStateOf(preview?.focused?.rowId?.let { id -> state.rows.distinctBy { it.id }.indexOfFirst { it.id == id } } ?: -1) }
    var feedbackTarget by remember { mutableStateOf(preview?.feedback) }
    var undo by remember {
        mutableStateOf<Undoable?>(preview?.undo?.let { Undoable.NotForMe(it) } ?: preview?.undoRow?.let { Undoable.FewerRow(it) })
    }

    // Where focus was when a title opened, so the return lands on the same tile.
    var returnRow by rememberSaveable { mutableStateOf<String?>(null) }
    var returnCard by rememberSaveable { mutableStateOf<String?>(null) }
    val rowScroll = rememberSaveable { HashMap<String, Int>() }
    // Per-row scroll states and focus requesters, made as rows first draw. Plain maps: nothing
    // observes them, and filling an observed map while composing is not allowed.
    val rowStates = remember { HashMap<String, LazyListState>() }
    val rowFirst = remember { HashMap<String, FocusRequester>() }
    val listState = rememberLazyListState()

    val heroPlay = remember { FocusRequester() }
    val restoreTile = remember { FocusRequester() }
    val rowsGroup = remember { FocusRequester() }
    val undoButton = remember { FocusRequester() }
    var undoFocused by remember { mutableStateOf(false) }
    val entry = entryFocusRequester ?: remember { FocusRequester() }
    val firstRowRequester = rows.firstOrNull()?.let { r -> if (hero == null) entry else rowFirst.getOrPut(r.id) { FocusRequester() } }

    val rememberReturn: (Card, String?) -> Unit = { card, rowId ->
        returnRow = rowId
        returnCard = card.id
        rowStates.forEach { (id, s) -> rowScroll[id] = s.firstVisibleItemIndex }
    }
    val loader by rememberUpdatedState(callbacks.rowLoader)
    val moodLoader by rememberUpdatedState(callbacks.moodLoader)
    val actions = remember(baseActions) {
        TileActions(
            onOpen = { card, rowId ->
                rememberReturn(card, rowId)
                baseActions.onOpen(card, rowId)
            },
            onFocus = { card, rowId ->
                io.github.steffenbb.lanterntv.core.diag.HygDiag.log { "tile ${stateNow.pageId} row=$rowId card=${card.id}" }
                focused = FocusedCard(card, rowId)
                focusedIndex = rows.firstOrNull { it.id == rowId }?.items?.indexOfFirst { it.id == card.id }?.coerceAtLeast(0) ?: 0
            },
            onLongPress = { card, rowId -> feedbackTarget = FeedbackTarget(card, rowId) },
            onPlay = { intent, card, rowId ->
                rememberReturn(card, rowId)
                baseActions.onPlay(intent, card, rowId)
            },
            onSeeAll = { rowId ->
                returnRow = rowId
                returnCard = null
                baseActions.onSeeAll(rowId)
            },
            onMood = { moodRow, chip ->
                val all = stateNow.rows
                val target = all.getOrNull(all.indexOfFirst { it.id == moodRow.id } + 1)
                // Always clear previous chip results immediately so switching or removing never leaves stale cards.
                moodResults.remove(moodRow.id)
                rowRefreshing.remove(moodRow.id)
                target?.let {
                    rowItems.remove(it.id)
                    moodTitles.remove(it.id)
                    rowRefreshing.remove(it.id)
                }
                if (chip == null) {
                    moods.remove(moodRow.id)
                } else {
                    moods[moodRow.id] = chip.id
                    when (val action = chip.action) {
                        is Action.OpenCatalog -> if (target != null) {
                            rowRefreshing[target.id] = true
                            scope.launch {
                                val items = loader.load(target.id, Filter(genres = setOf(moodGenre(chip))))
                                if (moods[moodRow.id] == chip.id && !items.isNullOrEmpty()) {
                                    rowItems[target.id] = items
                                    moodTitles[target.id] = chip.title
                                }
                                rowRefreshing.remove(target.id)
                            }
                        }
                        is Action.OpenRow -> {
                            rowRefreshing[moodRow.id] = true
                            scope.launch {
                                val items = loader.load(action.rowId, null)
                                if (moods[moodRow.id] == chip.id && !items.isNullOrEmpty()) {
                                    moodResults[moodRow.id] = chip.title to items
                                }
                                rowRefreshing.remove(moodRow.id)
                            }
                        }
                        else -> {
                            val query = (action as? Action.OpenMood)?.query?.ifBlank { null } ?: chip.title
                            rowRefreshing[moodRow.id] = true
                            scope.launch {
                                val items = moodLoader(query)
                                if (moods[moodRow.id] == chip.id && !items.isNullOrEmpty()) {
                                    moodResults[moodRow.id] = chip.title to items
                                }
                                rowRefreshing.remove(moodRow.id)
                            }
                        }
                    }
                }
            },
        )
    }

    val leadingOffset = if (leadingItem != null) 1 else 0

    // Deferred rows: their cards load when they come within two rows of view.
    LaunchedEffect(listState, state.rows, leadingOffset) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { last ->
                RowStyles.deferredToFetch(rows, (last - leadingOffset).coerceAtLeast(0), inFlight.keys).forEach { id ->
                    inFlight[id] = true
                    launch {
                        val items = loader.load(id, null)
                        if (items.isNullOrEmpty()) failedDeferred[id] = true else rowItems[id] = items
                        inFlight.remove(id)
                    }
                }
            }
    }

    // Rows whose middle is inside the screen: only their cards count as seen (not prefetched rows below).
    val inView by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            info.visibleItemsInfo.filter { it.offset + it.size / 2 in 0..info.viewportEndOffset }.mapNotNullTo(HashSet()) { it.key as? String }
        }
    }

    // Read through these (in small composables and draw blocks), never here: see [focused].
    val detailCard = remember(hero) { derivedStateOf { focused?.card ?: hero ?: rows.firstOrNull()?.items?.firstOrNull() } }
    val heroActive = remember(hero) { derivedStateOf { hero != null && (focused == null || focused?.rowId == HeroRow) } }
    val reason = remember {
        derivedStateOf {
            val reasonRow = rows.firstOrNull { it.id == focused?.rowId }
            reasonRow?.reason?.text?.takeIf { it != reasonRow.title }
        }
    }

    LaunchedEffect(hero?.id) { hero?.let { callbacks.onVisible(null, listOf(it.id)) } }
    // For the phone remote: what the detail area shows.
    LaunchedEffect(Unit) { snapshotFlow { detailCard.value }.collect { io.github.steffenbb.lanterntv.tv.LanternTvNowShowing.report(it) } }

    val density = LocalDensity.current
    val motion = LocalLanternMotion.current
    val listTop = pivotY - ListLead
    // Rows that fill the screen while they have focus ("Fredagsfilm", a film series).
    val expanding = remember(rows) { rows.map { RowStyles.expands(RowStyles.resolve(it)) && it.items.isNotEmpty() } }
    val expandingNow by rememberUpdatedState(expanding)
    val stageRowId = focusedRowId?.takeIf { id -> rows.indexOfFirst { it.id == id }.let { it >= 0 && expanding[it] } }
    val chromeAlpha by animateFloatAsState(if (stageRowId != null) 0f else 1f, if (motion.calm) snap() else tween(250), label = "chrome")
    val pivotSpec = remember(listState, density, motion.calm, listTop, leadingOffset) {
        PivotBringIntoViewSpec(listState, with(density) { (listTop + ListLead).toPx() }, motion.calm) { index ->
            if (expandingNow.getOrNull(index - leadingOffset) == true) 0f else null
        }
    }

    // A full-screen row rises to the screen's top (focus asks for the same; this makes sure, also in snapshots).
    LaunchedEffect(stageRowId, leadingOffset) {
        val index = stageRowId?.let { id -> rows.indexOfFirst { it.id == id } }?.takeIf { it >= 0 } ?: return@LaunchedEffect
        val targetIndex = index + leadingOffset
        val lead = with(density) { (listTop + ListLead).roundToPx() }
        if (motion.calm || preview != null) listState.scrollToItem(targetIndex, lead) else listState.animateScrollToItem(targetIndex, lead)
    }

    // First show: rows rise in one after another (not in Calm mode, on low-RAM TVs or in snapshots).
    val inspection = androidx.compose.ui.platform.LocalInspectionMode.current
    var entrance by remember { mutableStateOf(motion.entrance && preview == null && !inspection) }
    LaunchedEffect(Unit) {
        delay(EntranceWindowMs)
        entrance = false
    }

    Box(Modifier.fillMaxSize()) {
        val staged = stageRowId != null
        FocusedBackdrop(
            card = { detailCard.value },
            previewOn = { focused != null && !staged },
            alpha = { chromeAlpha },
            height = screenHeight * 0.68f,
        )

        // The detail area: everything above the focused row.
        Column(
            Modifier
                .graphicsLayer {
                    alpha = chromeAlpha
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
                .padding(start = safeStart(), top = detailTop(topInset))
                .height((listTop - detailTop(topInset) - 4.dp).coerceAtLeast(0.dp))
                .fillMaxWidth(),
            verticalArrangement = Arrangement.Bottom,
        ) {
            header?.invoke()
            FocusedDetailText({ detailCard.value }, { reason.value }, Modifier.weight(1f, fill = false))
            if (hero != null) {
                Spacer(Modifier.height(14.dp))
                // While a row has focus the buttons fade; what OK and Play do on the focused card takes
                // their place, so no empty band sits between the text and the rows.
                Box {
                QuietKeys(visible = { !heroActive.value }, playable = { detailCard.value?.let { playIntentFor(it) } != null })
                HeroButtons(
                    hero = hero,
                    visible = { heroActive.value },
                    playRequester = heroPlay,
                    entryRequester = entry,
                    onFocus = {
                        focused = FocusedCard(hero, HeroRow)
                        focusedRowId = HeroRow
                        pivotRowIndex = -1
                    },
                    onFocusChanged = onEntryFocusChanged,
                    actions = actions,
                    onSurprise = callbacks.onSurprise,
                    onPickThree = callbacks.onPickThree,
                    onStartTasteTest = if (state.pageId == "home" && !state.tasteKnown) callbacks.onStartTasteTest else null,
                    onDown = { (rows.isNotEmpty() || leadingItem != null) && runCatching { rowsGroup.requestFocus() }.getOrDefault(false) },
                )
                }
            }
        }

        CompositionLocalProvider(LocalBringIntoViewSpec provides pivotSpec) {
            // The whole screen, so a full-screen row can rise to its top; rows above the focused one are hidden.
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(screenHeight)
                    .focusRequester(rowsGroup)
                    .hygFocusRestorer(firstRowRequester ?: FocusRequester.Default)
                    .focusGroup(),
                contentPadding = PaddingValues(top = listTop + ListLead, bottom = screenHeight * 0.45f),
                verticalArrangement = Arrangement.spacedBy(RowSpacing),
            ) {
                if (leadingItem != null) {
                    item(key = "leading", contentType = "leading") {
                        val leadingAlpha by animateFloatAsState(
                            if (pivotRowIndex >= 0) 0f else 1f,
                            if (motion.calm) snap() else tween(200),
                            label = "leading",
                        )
                        Box(
                            Modifier
                                .graphicsLayer {
                                    alpha = leadingAlpha
                                    compositingStrategy = CompositingStrategy.ModulateAlpha
                                }
                                .onFocusChanged {
                                    if (it.hasFocus) {
                                        focusedRowId = "leading"
                                        pivotRowIndex = -1
                                    }
                                },
                        ) {
                            leadingItem()
                        }
                    }
                }
                itemsIndexed(rows, key = { _, row -> row.id }, contentType = { _, row -> row.style }) { index, row ->
                    val rowState = rowStates.getOrPut(row.id) { LazyListState(firstVisibleItemIndex = rowScroll[row.id] ?: 0) }
                    val requester = when {
                        index == 0 -> firstRowRequester
                        else -> rowFirst.getOrPut(row.id) { FocusRequester() }
                    }
                    val above = index < pivotRowIndex
                    val rowAlpha by animateFloatAsState(if (above) 0f else 1f, if (motion.calm) snap() else tween(200), label = "row")
                    // The row just under the focused one shows the tops of its tiles at the screen's foot,
                    // not half its title: its title fades and its tiles rise into the title's place (drawn only).
                    // (On the hero, the first row sits on the line, so the second one peeks.)
                    val peeking = index == pivotRowIndex.coerceAtLeast(0) + 1 && stageRowId == null
                    val peek by animateFloatAsState(if (peeking) 1f else 0f, if (motion.calm) snap() else tween(200), label = "peek")
                    val appear = remember(row.id) { Animatable(if (entrance && index < EntranceRows) 0f else 1f) }
                    LaunchedEffect(row.id) {
                        if (appear.value < 1f) {
                            delay(index * EntranceStaggerMs)
                            appear.animateTo(1f, tween(420, easing = LanternMotion.emphasizedDecelerate))
                        }
                    }
                    val restore = remember(row.id, returnRow, returnCard) { if (row.id == returnRow) returnCard?.let { it to restoreTile } else null }
                    // Only the full-screen row follows the focused card (its backdrop and text).
                    val stage = if (row.id == stageRowId) RowStage(screenWidth, screenHeight, focused?.card?.takeIf { focused?.rowId == row.id }) else null
                    Box(
                        Modifier.animateItem(fadeInSpec = null, fadeOutSpec = tween(LanternMotion.tileRemoveFadeMs)).graphicsLayer {
                            alpha = rowAlpha * appear.value
                            translationY = (1f - appear.value) * EntranceRise.toPx()
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        },
                    ) {
                        HygRow(
                            row = row,
                            actions = actions,
                            dimmedBy = { focusedRowId.let { it != null && it != row.id && it != HeroRow } },
                            onVisible = { id, ids -> callbacks.onVisible(id, ids) },
                            onRowFocusChanged = { id, has ->
                                if (has) {
                                    io.github.steffenbb.lanterntv.core.diag.HygDiag.log { "row ${state.pageId} #$index/${rows.size} $id ${RowStyles.resolve(row)} stage=$stageRowId first=${listState.firstVisibleItemIndex}" }
                                    focusedRowId = id
                                    pivotRowIndex = index
                                    if (focused?.rowId != id) focusedIndex = 0
                                } else if (focusedRowId == id && preview == null) {
                                    // (Snapshots hold no real focus: their row stays as the preview set it.)
                                    focusedRowId = null
                                }
                                if (hero == null && index == 0) onEntryFocusChanged(has)
                            },
                            firstTileRequester = requester,
                            listState = rowState,
                            restore = restore,
                            moodSelection = moods[row.id],
                            refreshing = rowRefreshing[row.id] == true,
                            stage = stage,
                            peek = { peek },
                            onScreen = preview != null || (!above && row.id in inView),
                        )
                    }
                }
            }
        }

        // The server failed and this is the saved page: one calm line, top right, until it answers.
        if (state.fromCache && state.failure != null) {
            OfflineLine(Modifier.align(Alignment.TopEnd).padding(top = LanternSpacing.tvSafeVertical, end = LanternSpacing.tvSafeHorizontal))
        }

        undo?.let { u ->
            val (title, undoAction) = when (u) {
                is Undoable.NotForMe -> stringResource(R.string.hyg_hidden, u.card.title) to { feedback.undoNotForMe(u.card) }
                is Undoable.FewerRow -> stringResource(R.string.hyg_row_hidden, u.row.title) to { callbacks.onUndoFewerRow(u.row) }
            }
            UndoPill(
                text = title,
                onUndo = {
                    undoAction()
                    undo = null
                    runCatching { rowsGroup.requestFocus() }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = LanternSpacing.tvSafeVertical + 8.dp)
                    .onFocusChanged { undoFocused = it.hasFocus },
                focusRequester = undoButton,
            )
        }
    }

    // Back: the start of the row, then the top of the page, then the app's own Back.
    val firstRowId = rows.firstOrNull()?.id
    val step = PageBack.decide(
        sheetOpen = feedbackTarget != null,
        rowScrolled = focusedRowId != null && focusedRowId != HeroRow && rowScrolledAlong,
        pageScrolled = focusedRowId != null && focusedRowId != HeroRow && (hero != null || focusedRowId != firstRowId),
        inRail = false,
    )
    BackHandler(enabled = callbacks.handleBack && preview == null && (step == BackStep.RowStart || step == BackStep.PageTop)) {
        val rowId = focusedRowId ?: return@BackHandler
        scope.launch {
            when (step) {
                BackStep.RowStart -> {
                    rowStates[rowId]?.scrollToItem(0)
                    focusedIndex = 0
                    withFrameNanos { }
                    runCatching { (if (rowId == firstRowId) firstRowRequester else rowFirst[rowId])?.requestFocus() }
                }
                else -> {
                    listState.scrollToItem(0)
                    rowStates.values.forEach { it.scrollToItem(0) }
                    withFrameNanos { }
                    runCatching { entry.requestFocus() }
                }
            }
        }
    }

    // First focus: back to the tile a title was opened from, else the hero's Play or the first tile.
    val onInitial by rememberUpdatedState(onInitialContentFocus)
    LaunchedEffect(focusRequest, rows.isNotEmpty()) {
        if (preview != null || rows.isEmpty() && hero == null) return@LaunchedEffect
        val target = if (returnCard != null) restoreTile else entry
        repeat(8) {
            withFrameNanos { }
            if (runCatching { target.requestFocus() }.getOrDefault(false)) {
                returnCard = null
                onInitial()
                return@LaunchedEffect
            }
        }
        returnCard = null
        if (runCatching { entry.requestFocus() }.getOrDefault(false)) onInitial()
    }

    // The pill takes focus once (it is below the rows, out of the D-pad's reach); when it closes by
    // itself, focus goes back to the rows only if it was still on the pill.
    LaunchedEffect(undo) {
        if (undo == null || preview != null) return@LaunchedEffect
        for (attempt in 0 until 4) {
            withFrameNanos { }
            if (runCatching { undoButton.requestFocus() }.getOrDefault(false)) break
        }
        delay(LanternMotion.undoMs)
        val hadFocus = undoFocused
        undo = null
        if (hadFocus) runCatching { rowsGroup.requestFocus() }
    }

    feedbackTarget?.let { target ->
        FeedbackPanel(
            target = target,
            handler = feedback,
            onDismiss = { feedbackTarget = null },
            onNotForMe = { card ->
                feedback.notForMe(card)
                undo = Undoable.NotForMe(card)
            },
            onFewerLikeRow = { rowId ->
                stateNow.rows.firstOrNull { it.id == rowId }?.let { row ->
                    callbacks.onFewerRow(row)
                    undo = Undoable.FewerRow(row)
                }
            },
        )
    }
}

/** The focused card's wash, ambient backdrop and trailer preview: the only part of the page behind the text that follows focus. */
@Composable
private fun FocusedBackdrop(card: () -> Card?, previewOn: () -> Boolean, alpha: () -> Float, height: Dp) {
    val shown = card()
    AmbientWash(shown)
    Box(
        Modifier.graphicsLayer {
            this.alpha = alpha()
            compositingStrategy = CompositingStrategy.ModulateAlpha
        },
    ) {
        AmbientBackdrop(shown, Modifier.fillMaxWidth().height(height))
        shown?.let {
            TrailerPreviewOverlay(it, previewOn(), Modifier.fillMaxWidth().height(height)) { BackdropScrims() }
        }
    }
}

/** "Viser gemt side – prøver igen", with a cloud. */
@Composable
internal fun OfflineLine(modifier: Modifier = Modifier) {
    Row(
        modifier
            .background(LanternColors.background.copy(alpha = 0.72f), RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        io.github.steffenbb.lanterntv.tv.design.HygIcon(Icons.Rounded.CloudOff, LanternColors.textMuted, size = 18.dp)
        io.github.steffenbb.lanterntv.tv.design.HygText(stringResource(R.string.hyg_offline_saved_page), io.github.steffenbb.lanterntv.tv.design.TvType.label, LanternColors.textMuted)
    }
}

/** "OK Mere info · ▶ Afspil", quiet, where the hero's buttons were. */
@Composable
private fun QuietKeys(visible: () -> Boolean, playable: () -> Boolean) {
    Box(
        Modifier
            .padding(top = 6.dp)
            .graphicsLayer {
                alpha = if (visible()) 0.72f else 0f
                compositingStrategy = CompositingStrategy.ModulateAlpha
            },
    ) {
        io.github.steffenbb.lanterntv.tv.rows.StageKeys(playable = playable())
    }
}

/** [DetailText] reading the focused card where it is drawn, so only the text recomposes on a move. */
@Composable
private fun FocusedDetailText(card: () -> Card?, reason: () -> String?, modifier: Modifier) {
    DetailText(card(), reason(), modifier)
}

private val ListLead = 10.dp

/** The staggered entrance: the first rows, 70 ms apart, rising 28 dp, within the page's first 1.2 s. */
private const val EntranceRows = 6
private const val EntranceStaggerMs = 70L
private const val EntranceWindowMs = 1_200L
private val EntranceRise = 28.dp

/** Under the app's menu bar when there is one, else the TV safe area. */
private fun detailTop(topInset: Dp): Dp = if (topInset > 0.dp) topInset + 8.dp else LanternSpacing.tvSafeVertical
private val RowSpacing = 6.dp

@Composable
private fun HeroButtons(
    hero: Card,
    visible: () -> Boolean,
    playRequester: FocusRequester,
    entryRequester: FocusRequester,
    onFocus: () -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    actions: TileActions,
    onSurprise: (() -> Unit)? = null,
    onPickThree: (() -> Unit)? = null,
    onStartTasteTest: (() -> Unit)? = null,
    /** Down from the buttons: into the rows (true when focus went there). */
    onDown: () -> Boolean = { false },
) {
    val play = playIntentFor(hero)
    Row(
        Modifier
            .graphicsLayer { alpha = if (visible()) 1f else 0f }
            // Keep hero buttons focusable so Up/Back can always return focus to the hero.
            // The rows' list spans the whole screen (a Spotlight row can fill it), so it does not
            // count as "below" the buttons for the D-pad's own search: Down goes to the rows here.
            .onPreviewKeyEvent { event ->
                event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown && onDown()
            }
            .focusRequester(entryRequester)
            .hygFocusRestorer(playRequester)
            .onFocusChanged {
                onFocusChanged(it.hasFocus)
                if (it.hasFocus) onFocus()
            }
            .focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (play != null) {
            HygButton(
                stringResource(R.string.hyg_play),
                onClick = { actions.onPlay(play, hero, HeroRow) },
                icon = Icons.Rounded.PlayArrow,
                kind = HygButtonKind.Primary,
                modifier = Modifier.focusRequester(playRequester),
                previewKey = "hero:play",
                onPlay = { actions.onPlay(play, hero, HeroRow) },
            )
        }
        HygButton(
            stringResource(R.string.hyg_more_info),
            onClick = { actions.onOpen(hero, HeroRow) },
            icon = Icons.Rounded.Info,
            modifier = if (play == null) Modifier.focusRequester(playRequester) else Modifier,
            previewKey = "hero:info",
        )
        if (onSurprise != null) {
            HygButton(
                stringResource(R.string.hyg_w_surprise),
                onClick = onSurprise,
                icon = Icons.Rounded.Casino,
                previewKey = "hero:surprise",
            )
        }
        if (onPickThree != null) {
            HygButton(
                stringResource(R.string.hyg_pick3),
                onClick = onPickThree,
                icon = Icons.Rounded.AutoAwesome,
                previewKey = "hero:pick3",
            )
        }
        if (onStartTasteTest != null) {
            HygButton(
                stringResource(R.string.hyg_taste_start),
                onClick = onStartTasteTest,
                icon = Icons.Rounded.AutoAwesome,
                previewKey = "hero:taste",
            )
        }
    }
}

/** Loading with nothing cached: flat blocks where the detail text and rows go. */
@Composable
private fun PageSkeleton(topInset: Dp, pivotY: Dp) {
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .padding(start = safeStart(), top = topInset + LanternSpacing.tvSafeVertical)
                .height((pivotY - topInset - LanternSpacing.tvSafeVertical - ListLead - 4.dp).coerceAtLeast(0.dp)),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Bottom),
        ) {
            SkeletonBlock(320.dp, 44.dp)
            SkeletonBlock(220.dp, 16.dp)
            SkeletonBlock(460.dp, 16.dp)
            SkeletonBlock(400.dp, 16.dp)
        }
        Column(
            Modifier.offset(y = pivotY),
            verticalArrangement = Arrangement.spacedBy(LanternSpacing.tvRowGap),
        ) {
            SkeletonRow(Style.CONTINUE)
            SkeletonRow(Style.POSTER)
        }
    }
}

@Composable
private fun SkeletonBlock(width: Dp, height: Dp) {
    Box(Modifier.size(width, height).background(LanternColors.surface2, RoundedCornerShape(6.dp)))
}

