package io.github.steffenbb.lanterntv.core.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.steffenbb.lanterntv.api.model.Brand
import io.github.steffenbb.lanterntv.api.model.Calendar
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.Page
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.SurprisePick
import io.github.steffenbb.lanterntv.api.model.TrackStatus
import io.github.steffenbb.lanterntv.api.model.UserList
import io.github.steffenbb.lanterntv.core.data.DiscoveryRepository
import io.github.steffenbb.lanterntv.core.data.FeedbackRepository
import io.github.steffenbb.lanterntv.core.data.FinishedTitles
import io.github.steffenbb.lanterntv.core.data.ImpressionReporter
import io.github.steffenbb.lanterntv.core.data.PageRepository
import io.github.steffenbb.lanterntv.core.data.PageState
import io.github.steffenbb.lanterntv.core.nav.ActionRouter
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.net.LanternApi
import io.github.steffenbb.lanterntv.core.net.LanternResult
import io.github.steffenbb.lanterntv.core.net.map
import io.github.steffenbb.lanterntv.core.ui.LanternPageViewModel.Companion.toUi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * A page built from something other than `GET /v1/pages/{id}`: a studio's or
 * network's page ([LanternBrandViewModel]) or a film series
 * ([LanternCollectionViewModel]). Draws like a page ([page]), with hidden
 * cards left out.
 */
abstract class LoadedPageViewModel(
    val pageId: String,
    private val feedback: FeedbackRepository,
    private val impressions: ImpressionReporter,
) : ViewModel() {
    protected val source = MutableStateFlow(PageState(pageId, loading = true))

    val page: StateFlow<PageUiState> = combine(source, feedback.hidden, feedback.hiddenRows) { state, hidden, rows ->
        state.toUi(hidden, rows)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, PageUiState(pageId))

    protected abstract suspend fun fetch(force: Boolean): LanternResult<Page>

    /**
     * Loads the page: each subclass calls this at the end of its own init.
     * Not from this class's init: on Android viewModelScope runs on
     * Dispatchers.Main.immediate, so the load would start at once, before the
     * subclass's own properties (what [fetch] uses) were set, and crash.
     */
    protected fun start() {
        viewModelScope.launch { load(false) }
    }

    fun retry() {
        viewModelScope.launch { load(true) }
    }

    protected open fun onLoaded(page: Page) {}

    private suspend fun load(force: Boolean) {
        source.value = source.value.copy(loading = true, failure = null)
        source.value = when (val result = fetch(force)) {
            is LanternResult.Ok -> {
                onLoaded(result.value)
                PageState(pageId, result.value)
            }
            is LanternResult.Err -> source.value.copy(loading = false, failure = result.failure)
        }
    }

    fun onVisible(rowId: String?, ids: Collection<String>) = impressions.visible(rowId, ids)

    fun open(card: Card, rowId: String?): NavIntent {
        impressions.opened(rowId, card.id)
        return ActionRouter.route(card)
    }

    fun notForMe(card: Card) = feedback.notForMe(card.id)

    override fun onCleared() {
        impressions.flush()
    }
}

/** A studio's or network's page (`GET /v1/brands/{id}`): the logo header and its rows. */
class LanternBrandViewModel(
    val brandId: String,
    private val discovery: DiscoveryRepository,
    feedback: FeedbackRepository,
    impressions: ImpressionReporter,
) : LoadedPageViewModel("brand:$brandId", feedback, impressions) {
    private val _brandPage = MutableStateFlow(discovery.cachedBrand(brandId))
    val brandPage: StateFlow<io.github.steffenbb.lanterntv.api.model.BrandPage?> = _brandPage.asStateFlow()
    private val _brand = MutableStateFlow(discovery.cachedBrand(brandId)?.brand)
    val brand: StateFlow<Brand?> = _brand.asStateFlow()

    init {
        start()
    }

    override suspend fun fetch(force: Boolean): LanternResult<Page> =
        discovery.brand(brandId, force).map { BrandPages.page(it) }

    override fun onLoaded(page: Page) {
        discovery.cachedBrand(brandId)?.let {
            _brandPage.value = it
            _brand.value = it.brand
        }
    }
}

/** A film series' page (`GET /v1/collections/{id}`): the series as hero, its films in order. */
class LanternCollectionViewModel(
    val collectionId: String,
    private val discovery: DiscoveryRepository,
    feedback: FeedbackRepository,
    impressions: ImpressionReporter,
) : LoadedPageViewModel("collection:$collectionId", feedback, impressions) {
    override suspend fun fetch(force: Boolean): LanternResult<Page> = discovery.collection(collectionId, force)

    init {
        start()
    }
}

object BrandPages {
    /** A brand page as a [Page]: rows only (the header is drawn from the brand). */
    fun page(brand: io.github.steffenbb.lanterntv.api.model.BrandPage): Page =
        Page(id = "brand:${brand.brand.id}", rows = brand.rows.distinctBy { it.id }.map { it.withDistinctItems() })
}

@Immutable
data class ListsUiState(
    val lists: List<UserList> = emptyList(),
    val loading: Boolean = true,
    val failure: ApiFailure? = null,
) {
    /** The person's own lists first, then smart lists; each group as the server orders it. */
    val custom: List<UserList> get() = lists.filterNot { it.smart }
    val smart: List<UserList> get() = lists.filter { it.smart }
}

/**
 * "Mine lister": the person's custom and smart lists (`GET /v1/lists`),
 * asked again whenever a list changed; "Ny liste" through [social].
 */
class LanternListsViewModel(
    private val discovery: DiscoveryRepository,
    private val social: io.github.steffenbb.lanterntv.core.data.SocialRepository? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(
        discovery.cachedLists()?.let { ListsUiState(it.items, loading = false) } ?: ListsUiState(),
    )
    val state: StateFlow<ListsUiState> = _state.asStateFlow()

    init {
        load(force = _state.value.lists.isNotEmpty())
        viewModelScope.launch {
            // The first value is the one already shown
            discovery.listsVersion.drop(1).collect { load(force = true) }
        }
    }

    /** "Ny liste": made, then [onCreated] with it (the screen opens it). */
    fun create(name: String, onCreated: (UserList) -> Unit) {
        val social = social ?: return
        if (name.isBlank()) return
        viewModelScope.launch {
            when (val result = social.createList(name)) {
                is LanternResult.Ok -> onCreated(result.value)
                is LanternResult.Err -> _state.value = _state.value.copy(failure = result.failure.takeIf { _state.value.lists.isEmpty() })
            }
        }
    }

    /** "Ny AI-liste": created from a natural-language prompt, then [onCreated] opens it. */
    fun createAi(
        prompt: String,
        name: String? = null,
        showOnHome: Boolean = false,
        onCreated: (UserList) -> Unit,
        onFinished: () -> Unit = {},
    ) {
        val social = social ?: return
        if (prompt.isBlank()) {
            onFinished()
            return
        }
        viewModelScope.launch {
            when (val result = social.createAiList(prompt, name, showOnHome)) {
                is LanternResult.Ok -> {
                    onFinished()
                    onCreated(result.value)
                }
                is LanternResult.Err -> {
                    onFinished()
                    _state.value = _state.value.copy(failure = result.failure.takeIf { _state.value.lists.isEmpty() })
                }
            }
        }
    }

    fun retry() = load(true)

    private fun load(force: Boolean) {
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, failure = null)
            _state.value = when (val result = discovery.lists(force)) {
                is LanternResult.Ok -> ListsUiState(result.value.items, loading = false)
                is LanternResult.Err -> _state.value.copy(loading = false, failure = result.failure)
            }
        }
    }
}

@Immutable
data class CalendarUiState(
    val calendar: Calendar? = null,
    val loading: Boolean = true,
    val failure: ApiFailure? = null,
)

/**
 * "Kalender": episodes and releases from two days back to 30 days ahead
 * (`GET /v1/calendar`); the page's "Denne uge" block and the full calendar
 * screen share it ([io.github.steffenbb.lanterntv.core.calendar.CalendarAgenda]).
 */
class LanternCalendarViewModel(private val discovery: DiscoveryRepository) : ViewModel() {
    private val _state = MutableStateFlow(
        discovery.cachedCalendar()?.let { CalendarUiState(it, loading = false) } ?: CalendarUiState(),
    )
    val state: StateFlow<CalendarUiState> = _state.asStateFlow()

    init {
        load(force = _state.value.calendar != null)
    }

    fun retry() = load(true)

    private fun load(force: Boolean) {
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, failure = null)
            _state.value = when (val result = discovery.calendar(force = force)) {
                is LanternResult.Ok -> CalendarUiState(result.value, loading = false)
                is LanternResult.Err -> _state.value.copy(loading = false, failure = result.failure)
            }
        }
    }
}

@Immutable
data class SurpriseUiState(
    val pick: SurprisePick? = null,
    val loading: Boolean = true,
    val failure: ApiFailure? = null,
    /** Picks shown so far this time, so "En anden" never shows one twice in a row. */
    val seen: List<String> = emptyList(),
)

/** "Overrask mig": one pick at a time; [another] asks again. [type] narrows to "movie" or "tv". */
class LanternSurpriseViewModel(
    private val discovery: DiscoveryRepository,
    private val type: String? = null,
    private val sessionIntent: SessionIntent? = null,
    private val maxMinutes: Int? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(SurpriseUiState())
    val state: StateFlow<SurpriseUiState> = _state.asStateFlow()
    private var fetchJob: kotlinx.coroutines.Job? = null

    init {
        another()
    }

    fun another() {
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            val previousId = _state.value.pick?.card?.id
            if (previousId != null) sessionIntent?.reject(previousId)
            _state.value = _state.value.copy(loading = true, failure = null)
            var result = discovery.surprise(type, maxMinutes)
            var tries = 0
            while (
                result is LanternResult.Ok &&
                tries < 3 &&
                (result.value.card.id == previousId || sessionIntent?.isRejected(result.value.card.id) == true)
            ) {
                result = discovery.surprise(type, maxMinutes)
                tries++
            }
            _state.value = when (result) {
                is LanternResult.Ok -> SurpriseUiState(result.value, loading = false, seen = _state.value.seen + result.value.card.id)
                is LanternResult.Err -> _state.value.copy(loading = false, failure = result.failure)
            }
        }
    }
}

/** What "Blev du færdig?" can answer for a card. */
enum class FinishAnswer { YES, PAUSE, STOP, NOT_NOW }

/**
 * The "Blev du færdig?" row (kind `did_you_finish`): the answer leaves the
 * card out at once (through [FinishedTitles]) and is
 * sent; pages are revalidated afterwards.
 */
class FinishPrompt(
    private val api: LanternApi,
    private val tracking: io.github.steffenbb.lanterntv.core.data.TrackingRepository,
    private val gone: FinishedTitles,
    private val pages: PageRepository,
    private val scope: kotlinx.coroutines.CoroutineScope,
) {
    fun answer(card: Card, answer: FinishAnswer, onFailure: () -> Unit = {}) {
        gone.add(card.id)
        scope.launch {
            val result = when (answer) {
                // The title page's own tracking calls (they also forget the title and stale the pages).
                FinishAnswer.YES -> tracking.setWatched(card.id, true)
                FinishAnswer.PAUSE -> tracking.setStatus(card.id, TrackStatus.PAUSED)
                FinishAnswer.STOP -> tracking.setStatus(card.id, TrackStatus.DROPPED)
                FinishAnswer.NOT_NOW -> api.removeFromContinue(card.id, io.github.steffenbb.lanterntv.api.model.ContinueRemoveRequest())
            }
            if (result is LanternResult.Err) {
                gone.remove(card.id)
                onFailure()
            } else {
                pages.invalidate()
            }
        }
    }

    companion object {
        const val KIND = "did_you_finish"
    }
}

/** Verdicts accepted by `POST /v1/onboarding/taste`. */
enum class TasteVerdict(val wire: String) {
    LOVE("love"),
    LIKE("like"),
    MEH("meh"),
    DISLIKE("dislike"),
    UNSEEN("unseen"),
}

/**
 * The "Lær din smag at kende" row (`action == "taste_test"` / `kind == "taste_test"`):
 * hides the answered card immediately (through [FinishedTitles]), posts the verdict
 * to `POST /v1/onboarding/taste`, and invalidates pages when accepted so personalized
 * recommendations appear right away.
 */
class TasteTestPrompt(
    private val api: LanternApi,
    private val gone: FinishedTitles,
    private val pages: PageRepository,
    private val scope: kotlinx.coroutines.CoroutineScope,
) {
    fun answer(card: Card, verdict: TasteVerdict, onFailure: () -> Unit = {}) {
        gone.add(card.id)
        scope.launch {
            val result = api.tasteAnswers(
                io.github.steffenbb.lanterntv.api.model.TasteAnswers(
                    listOf(io.github.steffenbb.lanterntv.api.model.TasteAnswer(card.id, verdict.wire)),
                ),
            )
            if (result is LanternResult.Err) {
                if (verdict != TasteVerdict.UNSEEN) {
                    gone.remove(card.id)
                    onFailure()
                }
            } else if (result is LanternResult.Ok && result.value.taken > 0) {
                pages.invalidate()
            }
        }
    }

    companion object {
        const val ACTION = "taste_test"
        const val KIND = "taste_test"

        fun isTasteRow(row: io.github.steffenbb.lanterntv.api.model.Row): Boolean =
            row.action == ACTION || row.kind == KIND
    }
}

/** One of the person's lists as a sortable, filterable grid ("Mine lister" → a list). */
class LanternListBrowseViewModel(
    val listId: String,
    browse: io.github.steffenbb.lanterntv.core.data.BrowseRepository,
    feedback: FeedbackRepository,
    impressions: ImpressionReporter,
) : LanternBrowseViewModel(BrowseSource.UserList(listId), browse, feedback, impressions)
