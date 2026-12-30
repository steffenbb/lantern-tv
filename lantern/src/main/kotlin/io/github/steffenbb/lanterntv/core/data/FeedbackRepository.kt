package io.github.steffenbb.lanterntv.core.data

import io.github.steffenbb.lanterntv.api.model.ContinueRemoveRequest
import io.github.steffenbb.lanterntv.api.model.FeedbackAction
import io.github.steffenbb.lanterntv.api.model.FeedbackRequest
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.net.LanternApi
import io.github.steffenbb.lanterntv.core.net.LanternResult
import io.github.steffenbb.lanterntv.core.net.recommendationAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * A feedback call that failed after the screen had already shown its effect.
 * [contentId] is empty and [rowId] set for row feedback.
 */
data class FeedbackFailure(
    val action: FeedbackAction,
    val contentId: String,
    val failure: ApiFailure,
    val rowId: String? = null,
)

/** A row the person asked to see fewer of, and its kind ([io.github.steffenbb.lanterntv.api.model.Row.kind]). */
data class HiddenRow(val rowId: String, val kind: String)

/**
 * What the person tells Lantern about a title, sent to `POST /v1/feedback`.
 *
 * "Ikke for mig" and "Ikke nu" hide the card at once: [hidden] gains the id
 * before the request goes out, and every screen filters on it. "Fortryd"
 * ([undoNotForMe]) shows it again and sends `undo_not_for_me`. A failed hide
 * is rolled back and reported on [failures].
 *
 * Requests are sent one at a time, in order, on the app's scope, so an undo
 * can never overtake its hide and closing a screen does not cancel either.
 * Every successful change makes the pages stale and forgets the title.
 */
/** The [FeedbackRepository.hidden] entry of a dismissed recommendation: its cards leave every row. */
fun recommendationKey(recommendationId: String) = "recommendation:$recommendationId"

class FeedbackRepository(
    private val api: LanternApi,
    private val pages: PageRepository,
    private val titles: TitleRepository,
    private val why: WhyRepository,
    profile: ProfileScopeTracker,
    private val scope: CoroutineScope,
) {
    private val _hidden = MutableStateFlow<Set<String>>(emptySet())
    private val _hiddenRows = MutableStateFlow<Set<HiddenRow>>(emptySet())
    private val _continueRemoved = MutableStateFlow<Set<String>>(emptySet())
    private val _failures = MutableSharedFlow<FeedbackFailure>(extraBufferCapacity = 8)
    private val sendLock = Mutex()

    /** Content ids the person just hid; screens leave these cards out. */
    val hidden: StateFlow<Set<String>> = _hidden.asStateFlow()
    val failures: SharedFlow<FeedbackFailure> = _failures.asSharedFlow()

    /**
     * Rows the person asked to see fewer of ("Færre som denne række"). Pages
     * leave out these rows and every other row of the same kind at once.
     */
    val hiddenRows: StateFlow<Set<HiddenRow>> = _hiddenRows.asStateFlow()

    /** Titles taken out of "Fortsæt med at se"; continue rows leave them out (other rows keep them). */
    val continueRemoved: StateFlow<Set<String>> = _continueRemoved.asStateFlow()

    init {
        profile.onChange { _, _ ->
            _hidden.value = emptySet()
            _hiddenRows.value = emptySet()
            _continueRemoved.value = emptySet()
            rowKeys.clear()
        }
    }

    /**
     * "Færre som denne række": rows of [kind] leave the page at once and
     * `fewer_row` goes out with [rowId]. Rolled back if the server says no.
     */
    /** [key]: the row's reason key, so the server leaves out rows about the same thing only. */
    fun fewerRow(rowId: String, kind: String, key: String? = null): Deferred<LanternResult<Unit>> {
        val row = HiddenRow(rowId, kind)
        _hiddenRows.update { it + row }
        if (key != null) rowKeys[rowId] = key else rowKeys.remove(rowId)
        return sendRow(FeedbackAction.FEWER_ROW, rowId, key) { _hiddenRows.update { it - row } }
    }

    /** "Fortryd" after [fewerRow]: the rows come back at once. */
    fun undoFewerRow(rowId: String): Deferred<LanternResult<Unit>> {
        val removed = _hiddenRows.value.filter { it.rowId == rowId }.toSet()
        _hiddenRows.update { it - removed }
        return sendRow(FeedbackAction.UNDO_FEWER_ROW, rowId, rowKeys[rowId]) { _hiddenRows.update { it + removed } }
    }

    fun notForMe(contentId: String): Deferred<LanternResult<Unit>> = hide(FeedbackAction.NOT_FOR_ME, contentId)

    /** "Ikke nu": out of the rows for a while. Hidden at once like [notForMe]. */
    fun notNow(contentId: String): Deferred<LanternResult<Unit>> = hide(FeedbackAction.NOT_NOW, contentId)

    /** "Fortryd" after [notForMe]: the card comes back at once. */
    fun undoNotForMe(contentId: String): Deferred<LanternResult<Unit>> {
        _hidden.update { it - contentId }
        return send(FeedbackAction.UNDO_NOT_FOR_ME, contentId) { _hidden.update { it + contentId } }
    }

    /** "Bedøm": [value] 0–10 (0 clears the rating). */
    fun rate(contentId: String, value: Float): Deferred<LanternResult<Unit>> =
        send(FeedbackAction.RATE, contentId, value.coerceIn(0f, 10f))

    fun watchlist(contentId: String, add: Boolean): Deferred<LanternResult<Unit>> =
        send(if (add) FeedbackAction.WATCHLIST_ADD else FeedbackAction.WATCHLIST_REMOVE, contentId)

    /**
     * "Fjern fra Fortsæt med at se": out of the continue row at once, then
     * `POST /v1/continue/{id}/remove`. [stop] also marks a series dropped.
     * Rolled back (and reported as [FeedbackAction.NOT_NOW]) when it fails.
     */
    fun removeFromContinue(contentId: String, stop: Boolean = false): Deferred<LanternResult<Unit>> {
        _continueRemoved.update { it + contentId }
        return scope.async {
            val request = ContinueRemoveRequest(mode = if (stop) "stop" else "not_now")
            when (val result = sendLock.withLock { api.removeFromContinue(contentId, request) }) {
                is LanternResult.Ok -> {
                    titles.invalidate(contentId)
                    pages.invalidate()
                    LanternResult.Ok(Unit)
                }
                is LanternResult.Err -> {
                    _continueRemoved.update { it - contentId }
                    _failures.tryEmit(FeedbackFailure(FeedbackAction.NOT_NOW, contentId, result.failure))
                    result
                }
            }
        }
    }

    /**
     * Takes a friend's recommendation off Hjem (the "friend_recs" row): its
     * cards leave at once ([hidden] gains [recommendationKey]), then
     * `POST /v1/recommendations/{id}` "dismiss". Rolled back when it fails.
     */
    fun dismissRecommendation(recommendationId: String): Deferred<LanternResult<Unit>> {
        val key = recommendationKey(recommendationId)
        _hidden.update { it + key }
        return scope.async {
            val action = io.github.steffenbb.lanterntv.api.model.RecommendationAction(io.github.steffenbb.lanterntv.api.model.RecommendationAction.DISMISS)
            when (val result = sendLock.withLock { api.recommendationAction(recommendationId, action) }) {
                is LanternResult.Ok -> {
                    pages.invalidate()
                    LanternResult.Ok(Unit)
                }
                is LanternResult.Err -> {
                    _hidden.update { it - key }
                    _failures.tryEmit(FeedbackFailure(FeedbackAction.NOT_NOW, "", result.failure))
                    result
                }
            }
        }
    }

    /** "Har set den". */
    fun seen(contentId: String): Deferred<LanternResult<Unit>> = send(FeedbackAction.SEEN, contentId)

    private fun hide(action: FeedbackAction, contentId: String): Deferred<LanternResult<Unit>> {
        _hidden.update { it + contentId }
        return send(action, contentId) { _hidden.update { it - contentId } }
    }

    private fun send(
        action: FeedbackAction,
        contentId: String,
        value: Float? = null,
        rollback: () -> Unit = {},
    ): Deferred<LanternResult<Unit>> = scope.async {
        val result = sendLock.withLock { api.feedback(FeedbackRequest(action, contentId, value = value)) }
        when (result) {
            is LanternResult.Ok -> {
                titles.invalidate(contentId)
                why.invalidate(contentId)
                pages.invalidate()
                LanternResult.Ok(Unit)
            }
            is LanternResult.Err -> {
                rollback()
                _failures.tryEmit(FeedbackFailure(action, contentId, result.failure))
                result
            }
        }
    }

    /** The reason key each row was asked about with, for its undo. */
    private val rowKeys = java.util.concurrent.ConcurrentHashMap<String, String>()

    private fun sendRow(action: FeedbackAction, rowId: String, key: String?, rollback: () -> Unit): Deferred<LanternResult<Unit>> = scope.async {
        val result = sendLock.withLock { api.feedback(FeedbackRequest(action, rowId = rowId, rowKey = key)) }
        when (result) {
            is LanternResult.Ok -> {
                pages.invalidate()
                LanternResult.Ok(Unit)
            }
            is LanternResult.Err -> {
                rollback()
                _failures.tryEmit(FeedbackFailure(action, "", result.failure, rowId))
                result
            }
        }
    }
}
