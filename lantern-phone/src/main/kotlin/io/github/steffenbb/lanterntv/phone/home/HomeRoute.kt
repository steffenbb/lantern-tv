package io.github.steffenbb.lanterntv.phone.home

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.steffenbb.lanterntv.api.model.BrowseQuery
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.core.data.BrowseRepository
import io.github.steffenbb.lanterntv.core.data.SearchMode
import io.github.steffenbb.lanterntv.core.data.SearchRepository
import io.github.steffenbb.lanterntv.core.data.SearchRequest
import io.github.steffenbb.lanterntv.core.net.LanternResult
import io.github.steffenbb.lanterntv.core.ui.LanternPageViewModel
import io.github.steffenbb.lanterntv.phone.LanternPhoneNavigator
import io.github.steffenbb.lanterntv.phone.LocalLanternNavigator
import io.github.steffenbb.lanterntv.phone.feedback.FeedbackController
import io.github.steffenbb.lanterntv.phone.feedback.FeedbackSheets
import io.github.steffenbb.lanterntv.phone.feedback.rememberFeedbackController
import io.github.steffenbb.lanterntv.phone.go
import io.github.steffenbb.lanterntv.phone.logic.CardPlay
import io.github.steffenbb.lanterntv.phone.logic.HomeLogic
import io.github.steffenbb.lanterntv.phone.rows.MoodSelection
import io.github.steffenbb.lanterntv.phone.rows.RowActions
import io.github.steffenbb.lanterntv.phone.ui.LocalLanternPhonePrefs
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** The [RowActions] every Lantern phone screen shares: open, play, long-press, "Se alle". */
internal class ScreenRowActions(
    private val navigator: LanternPhoneNavigator,
    private val feedback: FeedbackController,
    private val openCard: (Card, String?) -> io.github.steffenbb.lanterntv.core.nav.NavIntent?,
    private val openRow: (Row) -> io.github.steffenbb.lanterntv.core.nav.NavIntent,
    private val report: (String?, List<String>) -> Unit,
    private val onMood: (Row, Card?) -> Unit = { _, _ -> },
) : RowActions {
    override fun open(card: Card, row: Row?, sharedKey: String?) {
        if (card.kind == io.github.steffenbb.lanterntv.api.model.CardKind.PERSON && card.action !is io.github.steffenbb.lanterntv.api.model.Action.OpenPerson) return
        val intent = openCard(card, row?.id) ?: return
        navigator.go(intent, sharedKey, card.artwork.backdrop ?: card.artwork.poster, card.artwork.thumbHash)
    }

    override fun play(card: Card, row: Row?) {
        openCard(card, row?.id) // reports the open
        val intent = CardPlay.intent(card)
        // Pages fetch again when they show after playback (progress, finished titles).
        org.koin.core.context.GlobalContext.getOrNull()?.getOrNull<io.github.steffenbb.lanterntv.core.data.LiveRefresh>()?.playbackStarted(card.id)
        navigator.go(intent)
    }

    override fun longPress(card: Card, row: Row?) = feedback.open(card, row)
    override fun seeAll(row: Row) = navigator.go(openRow(row))
    override fun visible(rowId: String?, ids: List<String>) = report(rowId, ids)
    override fun mood(row: Row, card: Card?) = onMood(row, card)
}

/**
 * Hjem: the Lantern page "home". When lantern-tv-api cannot be reached and
 * nothing is cached, the calm error with "Prøv igen" shows, or [fallback]
 * when one is given (the app gives none: no way back into Silo's own home). [onFirstContent] runs once when the page
 * (or its error) is first on screen.
 */
@Composable
fun LanternPhoneHome(
    fallback: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    header: HomeHeader = HomeHeader(),
    onProfile: () -> Unit = {},
    onCast: () -> Unit = {},
    onFirstContent: () -> Unit = {},
    bottomInset: Dp = 0.dp,
    pageId: String = "home",
    topActions: (@Composable () -> Unit)? = null,
    /**
     * "movie" or "tv" for the Film / Serier tabs: the page of that id with
     * the tab's name on top and a genres row (the server's, else one built
     * from `GET /v1/catalog/{type}/genres`). No Silo fallback there: a page
     * that fails shows the calm error.
     */
    catalogType: String? = null,
) {
    val navigator = LocalLanternNavigator.current
    val prefs = LocalLanternPhonePrefs.current
    val viewModel = koinViewModel<LanternPageViewModel>(key = "lantern-page-$pageId") { parametersOf(pageId) }
    val state by viewModel.state.collectAsState()
    val browse = koinInject<BrowseRepository>()
    val search = koinInject<SearchRepository>()
    val scope = rememberCoroutineScope()
    val sessionPivot = koinInject<io.github.steffenbb.lanterntv.core.ui.SessionPivot>()
    val feedback = rememberFeedbackController(
        onDismissRow = { row ->
            if (row.id == io.github.steffenbb.lanterntv.core.ui.SessionPivot.ROW_ID) sessionPivot.dismissCurrent()
        },
    )
    val calm by (prefs?.calmMode ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) }).collectAsState()
    val currentOnFirstContent by rememberUpdatedState(onFirstContent)
    val currentOnProfile by rememberUpdatedState(onProfile)
    val currentOnCast by rememberUpdatedState(onCast)

    LifecycleResumeEffect(viewModel) {
        viewModel.onResume()
        onPauseOrDispose { viewModel.onPause() }
    }

    var reportedFirst by remember { mutableStateOf(false) }
    LaunchedEffect(state) {
        if (!reportedFirst && HomeLogic.firstContentShown(state)) {
            reportedFirst = true
            currentOnFirstContent()
        }
    }

    if (fallback != null && catalogType == null && HomeLogic.fallBack(state)) {
        fallback()
        return
    }

    // Film / Serier: genre tiles and the catalog's size for "Alle film (N)", fetched lazily.
    val genresRepository = koinInject<io.github.steffenbb.lanterntv.core.data.GenresRepository>()
    var genres by remember(catalogType) { mutableStateOf(catalogType?.let { genresRepository.cached(it)?.genres }.orEmpty()) }
    var catalogTotal by remember(catalogType) { mutableStateOf<Int?>(null) }
    if (catalogType != null) {
        LaunchedEffect(catalogType) {
            launch {
                val result = genresRepository.genres(catalogType)
                if (result is LanternResult.Ok) genres = result.value.genres
            }
            launch {
                val result = browse.catalog(catalogType, BrowseQuery(sort = io.github.steffenbb.lanterntv.api.model.Sort.POPULAR, limit = 1))
                if (result is LanternResult.Ok) catalogTotal = result.value.total
            }
        }
    }
    val genresTitle = androidx.compose.ui.res.stringResource(io.github.steffenbb.lanterntv.core.R.string.hyg_genres)
    val allTitle = androidx.compose.ui.res.stringResource(
        if (catalogType == "tv") io.github.steffenbb.lanterntv.core.R.string.hyg_all_series else io.github.steffenbb.lanterntv.core.R.string.hyg_all_movies,
    )
    val pageTitle = when (catalogType) {
        null -> null
        "tv" -> androidx.compose.ui.res.stringResource(io.github.steffenbb.lanterntv.core.R.string.hyg_series)
        else -> androidx.compose.ui.res.stringResource(io.github.steffenbb.lanterntv.core.R.string.hyg_movies)
    }
    val rowsTransform: (List<Row>) -> List<Row> = if (catalogType == null) {
        { it }
    } else {
        { rows ->
            val local = if (genres.isEmpty()) null else io.github.steffenbb.lanterntv.phone.logic.GenreRowLogic.fromGenres(catalogType, genres, genresTitle, allTitle, catalogTotal)
            io.github.steffenbb.lanterntv.phone.logic.GenreRowLogic.withGenres(rows, local).map { row ->
                if (io.github.steffenbb.lanterntv.phone.logic.GenreRowLogic.isGenreRow(row)) io.github.steffenbb.lanterntv.phone.logic.GenreRowLogic.withTotal(row, catalogTotal) else row
            }
        }
    }

    // Deferred rows: fetched once, before they scroll into view.
    val filled = remember { mutableStateMapOf<String, List<Card>>() }
    val deferredDone = remember { mutableStateMapOf<String, Boolean>() }
    LaunchedEffect(state.rows) {
        state.rows.filter { it.deferred && it.items.isEmpty() && it.id !in filled && it.id !in deferredDone }.forEach { row ->
            deferredDone[row.id] = true
            launch {
                val result = browse.load(row.id, pageId, BrowseQuery(limit = 20))
                if (result is LanternResult.Ok && result.value.items.isNotEmpty()) filled[row.id] = result.value.items
            }
        }
    }

    // MOOD rows: the chosen chip's titles, in place.
    val moods = remember { mutableStateMapOf<String, MoodSelection>() }
    val onMood: (Row, Card?) -> Unit = { row, chip ->
        if (chip == null) {
            moods.remove(row.id)
        } else {
            moods[row.id] = MoodSelection(chip.id, loading = true)
            scope.launch {
                val rowId = HomeLogic.moodRowId(chip)
                val items = if (rowId != null) {
                    (browse.load(rowId, pageId, BrowseQuery(limit = 20)) as? LanternResult.Ok)?.value?.items
                } else {
                    (search.search(SearchRequest(HomeLogic.moodQuery(chip), SearchMode.MOOD)) as? LanternResult.Ok)?.value?.items
                }
                if (moods[row.id]?.chipId == chip.id) moods[row.id] = MoodSelection(chip.id, items.orEmpty(), loading = false)
            }
        }
    }

    // "Blev du færdig?" and "taste_test" ask their questions; "Overrask mig" shows its pick; "Vælg mellem 3" quick picker.
    val api = koinInject<io.github.steffenbb.lanterntv.core.net.LanternApi>()
    val finishPrompt = koinInject<io.github.steffenbb.lanterntv.core.ui.FinishPrompt>()
    val tastePrompt = koinInject<io.github.steffenbb.lanterntv.core.ui.TasteTestPrompt>()
    val pivot by sessionPivot.state.collectAsState()
    var finishCard by remember { mutableStateOf<Card?>(null) }
    var tasteQueue by remember { mutableStateOf<List<Card>>(emptyList()) }
    var surprise by remember { mutableStateOf(false) }
    var pickThree by remember { mutableStateOf(false) }
    val startTasteTest: () -> Unit = {
        val existing = viewModel.state.value.rows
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
    val actions = remember(viewModel, navigator, feedback, sessionPivot) {
        ScreenRowActions(
            navigator,
            feedback,
            openCard = { card, rowId ->
                val row = rowId?.let { id -> viewModel.state.value.rows.firstOrNull { it.id == id } }
                when {
                    row?.kind == io.github.steffenbb.lanterntv.core.ui.FinishPrompt.KIND -> {
                        finishCard = card
                        null
                    }
                    row != null && io.github.steffenbb.lanterntv.core.ui.TasteTestPrompt.isTasteRow(row) -> {
                        val rest = row.items.filterNot { it.id == card.id }.distinctBy { it.id }.take(4)
                        tasteQueue = listOf(card) + rest
                        null
                    }
                    else -> {
                        scope.launch { sessionPivot.noteViewed(card) }
                        viewModel.open(card, rowId)
                    }
                }
            },
            openRow = { row -> viewModel.openRow(row) },
            report = { rowId, ids -> viewModel.onVisible(rowId, ids) },
            onMood = onMood,
        )
    }
    val callbacks = remember(viewModel, navigator, prefs) {
        object : HomeCallbacks {
            override fun refresh() = viewModel.refresh()
            override fun retry() = viewModel.refresh()
            override fun profile() = currentOnProfile()
            override fun cast() = currentOnCast()
            override fun search() = navigator.openSearch()
            override fun moodChip(card: Card?, text: String) {
                val rowId = card?.let(HomeLogic::moodRowId)
                if (rowId != null) {
                    navigator.openRow(rowId, pageId)
                } else {
                    navigator.openSearch(mood = card?.let(HomeLogic::moodQuery) ?: text)
                }
            }
            override fun calmMode(enabled: Boolean) {
                prefs?.setCalmMode(enabled)
            }
            override fun surprise() {
                surprise = true
            }
            override fun pickThree() {
                pickThree = true
            }
            override fun startTasteTest() = startTasteTest()
        }
    }

    val pivotRowTitle = androidx.compose.ui.res.stringResource(io.github.steffenbb.lanterntv.core.R.string.hyg_pivot_row)
    val pivotSeedText = pivot.seedTitle?.let { androidx.compose.ui.res.stringResource(io.github.steffenbb.lanterntv.core.R.string.hyg_pivot_seed, it) }
    val shownState = if (pageId == "home" && pivot.items.isNotEmpty() && state.rows.none { pivot.seedId != null && it.reason?.key == pivot.seedId }) {
        remember(state, pivot, pivotRowTitle, pivotSeedText) {
            val pivotRow = Row(
                id = io.github.steffenbb.lanterntv.core.ui.SessionPivot.ROW_ID,
                kind = io.github.steffenbb.lanterntv.core.ui.SessionPivot.ROW_KIND,
                style = io.github.steffenbb.lanterntv.api.model.Style.POSTER,
                title = pivotRowTitle,
                subtitle = pivotSeedText,
                items = pivot.items,
                browsable = false,
            )
            val withoutOld = state.rows.filterNot { it.id == io.github.steffenbb.lanterntv.core.ui.SessionPivot.ROW_ID }
            val insertAt = if (withoutOld.firstOrNull()?.style == io.github.steffenbb.lanterntv.api.model.Style.CONTINUE) 1 else 0
            state.copy(rows = withoutOld.toMutableList().apply { add(insertAt.coerceAtMost(size), pivotRow) })
        }
    } else {
        state
    }

    androidx.compose.foundation.layout.Box(modifier) {
    PhoneHomeContent(
        state = shownState,
        actions = actions,
        callbacks = callbacks,
        modifier = androidx.compose.ui.Modifier.fillMaxSize(),
        header = header,
        moodSelections = moods,
        filledRows = filled,
        hiddenRows = feedback.fewerRows,
        calmPreference = calm,
        bottomInset = bottomInset,
        snackbar = feedback.snackbar,
        topActions = topActions,
        pageTitle = pageTitle,
        rowsTransform = rowsTransform,
    )
        // Wave 4: "Sæsonpynt" over Hjem.
        if (pageId == "home") io.github.steffenbb.lanterntv.phone.extras.PhoneSeasonalOverlay()
    }
    if (pageId == "home") io.github.steffenbb.lanterntv.phone.extras.PhoneWrapupOffer()
    FeedbackSheets(feedback)
    val failed = androidx.compose.ui.res.stringResource(io.github.steffenbb.lanterntv.core.R.string.hyg_w_answer_failed)
    finishCard?.let { card ->
        io.github.steffenbb.lanterntv.phone.discovery.FinishSheet(
            card,
            onAnswer = { answer -> finishPrompt.answer(card, answer, onFailure = { scope.launch { feedback.snackbar.showSnackbar(failed) } }) },
            onDismiss = { finishCard = null },
        )
    }
    tasteQueue.firstOrNull()?.let { card ->
        io.github.steffenbb.lanterntv.phone.discovery.TasteTestSheet(
            card = card,
            onAnswer = { verdict ->
                tastePrompt.answer(card, verdict, onFailure = { scope.launch { feedback.snackbar.showSnackbar(failed) } })
                tasteQueue = tasteQueue.drop(1)
            },
            onOpenTitle = {
                tasteQueue = emptyList()
                navigator.go(viewModel.open(card, null))
            },
            onDismiss = { tasteQueue = emptyList() },
        )
    }
    if (surprise) io.github.steffenbb.lanterntv.phone.discovery.SurpriseSheet(onDismiss = { surprise = false })
    if (pickThree) {
        io.github.steffenbb.lanterntv.phone.discovery.PickThreeSheet(
            rows = shownState.rows,
            onPick = { card ->
                scope.launch { sessionPivot.noteViewed(card) }
                navigator.go(viewModel.open(card, null))
            },
            onDismiss = { pickThree = false },
        )
    }
}
