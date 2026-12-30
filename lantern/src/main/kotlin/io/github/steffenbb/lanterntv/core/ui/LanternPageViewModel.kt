package io.github.steffenbb.lanterntv.core.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.Page
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.core.data.FeedbackRepository
import io.github.steffenbb.lanterntv.core.data.FinishedTitles
import io.github.steffenbb.lanterntv.core.data.LiveRefresh
import io.github.steffenbb.lanterntv.core.data.HiddenRow
import io.github.steffenbb.lanterntv.core.data.recommendationKey
import io.github.steffenbb.lanterntv.core.data.ImpressionReporter
import io.github.steffenbb.lanterntv.core.data.PageRepository
import io.github.steffenbb.lanterntv.core.data.PageState
import io.github.steffenbb.lanterntv.core.nav.ActionRouter
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A page ready to draw: hidden cards are already left out. */
@Immutable
data class PageUiState(
    val pageId: String,
    val hero: List<Card> = emptyList(),
    val rows: List<Row> = emptyList(),
    /** First load with nothing cached: draw skeleton rows. */
    val loading: Boolean = true,
    /** A refresh is under way over what is shown. */
    val refreshing: Boolean = false,
    /** Shown as a calm line with "Prøv igen"; with [rows] empty it is the whole screen. */
    val failure: ApiFailure? = null,
    val fromCache: Boolean = false,
    val impressionId: String? = null,
    /** False until the profile has enough taste signals (cold start). */
    val tasteKnown: Boolean = true,
) {
    val isEmpty: Boolean get() = hero.isEmpty() && rows.isEmpty()
}

/**
 * Home ("home"), Film ("movie"), Serier ("tv") or "Nyt og kommende" ("new",
 * rows only, no hero; its cards carry [Card.date]). Call [onResume] when the
 * screen shows (revalidates when stale) and [onPause] when it leaves (sends
 * impressions). [onHomeLoaded] is called once, when "home" first shows a page
 * without a failure (the updater reports the build as good).
 */
class LanternPageViewModel(
    val pageId: String,
    private val pages: PageRepository,
    private val feedback: FeedbackRepository,
    private val impressions: ImpressionReporter,
    private val live: LiveRefresh? = null,
    finished: FinishedTitles? = null,
    private val onHomeLoaded: (() -> Unit)? = null,
) : ViewModel() {

    val state: StateFlow<PageUiState> = combine(
        pages.observe(pageId),
        feedback.hidden,
        feedback.hiddenRows,
        feedback.continueRemoved,
        finished?.ids ?: MutableStateFlow(emptySet()),
    ) { page, hidden, rows, continueRemoved, done ->
        page.toUi(hidden, rows, continueRemoved).withoutFinished(done)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, PageUiState(pageId))

    /** [LiveRefresh.playbacks] when this page last loaded: more means something played since. */
    private var seenPlaybacks = live?.playbacks ?: 0

    init {
        // The home socket's refreshes start with the first page shown.
        live?.ensureStarted()
        viewModelScope.launch { pages.load(pageId) }
        if (pageId == HOME && onHomeLoaded != null) {
            viewModelScope.launch {
                state.first { it.loaded }
                onHomeLoaded.invoke()
            }
        }
    }

    fun refresh() {
        viewModelScope.launch { pages.load(pageId, force = true) }
    }

    /**
     * The screen shows again: back from the player, the page is fetched
     * again; otherwise a stale page loads and a fresh one polls its version.
     */
    fun onResume() {
        val played = live?.playbacks ?: 0
        val back = played != seenPlaybacks
        seenPlaybacks = played
        // A tile or the hero started playback: where it stopped goes to the server.
        if (back) live?.returnedFromPlayer()
        viewModelScope.launch { if (back) pages.load(pageId, force = true) else pages.resume(pageId) }
    }

    fun onPause() = impressions.flush()

    /** Cards [ids] of [rowId] are on screen now (null: the hero). */
    fun onVisible(rowId: String?, ids: Collection<String>) = impressions.visible(rowId, ids)

    /** Pressing [card]: reports the open and says where to go. */
    fun open(card: Card, rowId: String?): NavIntent {
        impressions.opened(rowId, card.id)
        return ActionRouter.route(card, pageId)
    }

    /** "Se alle" on [row]. */
    fun openRow(row: Row): NavIntent = NavIntent.OpenRow(row.id, pageId)

    fun notForMe(card: Card) {
        feedback.notForMe(card.id)
    }

    fun undoNotForMe(card: Card) {
        feedback.undoNotForMe(card.id)
    }

    fun notNow(card: Card) {
        feedback.notNow(card.id)
    }

    /** "Fjern fra Fortsæt med at se" on a continue tile. */
    fun removeFromContinue(card: Card, stop: Boolean = false) {
        feedback.removeFromContinue(card.id, stop)
    }

    /** "Færre som denne række": [row] and the page's other rows of its kind go at once. */
    fun fewerRow(row: Row) {
        feedback.fewerRow(row.id, row.kind, row.reason?.key)
    }

    fun undoFewerRow(row: Row) {
        feedback.undoFewerRow(row.id)
    }

    override fun onCleared() {
        impressions.flush()
    }

    companion object {
        const val HOME = "home"

        /** A page is on screen and the last request did not fail. */
        val PageUiState.loaded: Boolean get() = !loading && failure == null

        /** "Fortsæt med at se": style CONTINUE or a row of kind "continue…". */
        fun isContinueRow(row: Row): Boolean =
            row.style == io.github.steffenbb.lanterntv.api.model.Style.CONTINUE || row.kind.startsWith("continue")

        /** Finished titles ([FinishedTitles]) out of the hero and rows. */
        fun PageUiState.withoutFinished(finished: Set<String>): PageUiState {
            if (finished.isEmpty()) return this
            return copy(
                hero = hero.filterNot { FinishedTitles.isFinished(it, finished, byPlayId = false) },
                rows = FinishedTitles.withoutFinished(rows, finished),
            )
        }

        /**
         * Leaves [hidden] cards out of the hero and rows, rows left empty out
         * of the page, and rows of a kind in [hiddenRows] out altogether.
         * [continueRemoved] cards leave the continue rows only.
         */
        fun PageState.toUi(
            hidden: Set<String>,
            hiddenRows: Set<HiddenRow> = emptySet(),
            continueRemoved: Set<String> = emptySet(),
        ): PageUiState {
            val page: Page? = page
            val hero = page?.hero?.items.orEmpty().filterNot { it.id in hidden }.distinctCards()
            val hiddenIds = hiddenRows.mapTo(HashSet()) { it.rowId }
            val hiddenKinds = hiddenRows.mapTo(HashSet()) { it.kind }
            val rows = page?.rows.orEmpty().distinctBy { it.id }.mapNotNull { original ->
                val distinct = original.withDistinctItems()
                val row = if (continueRemoved.isNotEmpty() && isContinueRow(distinct)) {
                    distinct.copy(items = distinct.items.filterNot { it.id in continueRemoved })
                        .takeIf { it.items.isNotEmpty() } ?: return@mapNotNull null
                } else {
                    distinct
                }
                if (row.id in hiddenIds || row.kind in hiddenKinds) return@mapNotNull null
                if (hidden.isEmpty()) return@mapNotNull row.takeIf { it.items.isNotEmpty() || it.deferred }
                val items = row.items.filterNot { it.id in hidden || it.recommendation?.let { r -> recommendationKey(r.id) in hidden } == true }
                when {
                    items.isEmpty() && !row.deferred -> null
                    items.size == row.items.size -> row
                    else -> row.copy(items = items)
                }
            }
            return PageUiState(
                pageId = pageId,
                hero = hero,
                rows = rows,
                loading = page == null && failure == null,
                refreshing = loading && page != null,
                failure = failure,
                fromCache = fromCache,
                impressionId = page?.impressionId,
                tasteKnown = page?.tasteKnown ?: true,
            )
        }

    }
}
