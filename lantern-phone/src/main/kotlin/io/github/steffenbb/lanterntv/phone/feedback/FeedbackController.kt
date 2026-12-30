package io.github.steffenbb.lanterntv.phone.feedback

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.core.R as CoreR
import io.github.steffenbb.lanterntv.core.data.FeedbackRepository
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternMotion
import io.github.steffenbb.lanterntv.core.format.LanternFormat
import io.github.steffenbb.lanterntv.phone.R
import io.github.steffenbb.lanterntv.phone.ui.HygSheet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.compose.getKoin

/** Which sheet is open, about which card (and the row it came from). */
@Stable
data class FeedbackTarget(val card: Card, val row: Row?, val sheet: Sheet) {
    enum class Sheet { ACTIONS, WHY, RATE }
}

/**
 * The feedback sheet's state and effects for one screen: which sheet shows,
 * "Ikke for mig" with its 5 s Undo, Min liste and ratings as last set this
 * session, and rows asked to show fewer.
 */
@Stable
class FeedbackController(
    private val repository: FeedbackRepository?,
    private val scope: CoroutineScope,
    private val context: Context,
    val snackbar: SnackbarHostState,
    private val onDismissRow: ((Row) -> Unit)? = null,
) {
    var target by mutableStateOf<FeedbackTarget?>(null)
        private set

    /** Min liste as set this session (cards carry no list state). */
    val myList = mutableStateMapOf<String, Boolean>()
    val ratings = mutableStateMapOf<String, Float?>()

    /** Rows the person asked to see fewer of; screens leave them out for the session. */
    val fewerRows = mutableStateListOf<String>()

    fun open(card: Card, row: Row?) {
        target = FeedbackTarget(card, row, FeedbackTarget.Sheet.ACTIONS)
    }

    fun show(sheet: FeedbackTarget.Sheet) {
        target = target?.copy(sheet = sheet)
    }

    fun dismiss() {
        target = null
    }

    fun notForMe(card: Card) {
        dismiss()
        repository?.notForMe(card.id)
        scope.launch {
            val undone = showWithUndo(context.getString(CoreR.string.hyg_hidden, card.title))
            if (undone) repository?.undoNotForMe(card.id)
        }
    }

    fun notNow(card: Card) {
        dismiss()
        repository?.notNow(card.id)
        scope.launch {
            val undone = showWithUndo(context.getString(R.string.hyg_ph_not_now_done))
            if (undone) repository?.undoNotForMe(card.id)
        }
    }

    /** "Fjern fra Fortsæt med at se": gone from the continue row at once (rolled back with a line if the server says no). */
    fun removeFromContinue(card: Card) {
        dismiss()
        repository?.removeFromContinue(card.id)
        toast(context.getString(CoreR.string.hyg_tw_remove_continue))
    }

    /** "Fjern anbefalingen": the friend's recommendation leaves Hjem at once. */
    fun dismissRecommendation(card: Card) {
        val rec = card.recommendation ?: return
        dismiss()
        repository?.dismissRecommendation(rec.id)
        toast(context.getString(CoreR.string.hyg_so_recommendation_removed))
    }

    fun seen(card: Card) {
        dismiss()
        repository?.seen(card.id)
        toast(context.getString(R.string.hyg_ph_marked_seen))
    }

    /**
     * "Færre som denne række": `fewer_row` with the row's id and reason key.
     * The row (and every row of its kind) leaves the page at once through
     * [FeedbackRepository.hiddenRows]; "Fortryd" within 5 s sends
     * `undo_fewer_row` and it comes back. Without a repository (previews)
     * [fewerRows] does the hiding.
     */
    fun fewerLikeRow(row: Row) {
        dismiss()
        onDismissRow?.invoke(row)
        if (repository != null) {
            repository.fewerRow(row.id, row.kind, row.reason?.key)
        } else if (row.id !in fewerRows) {
            fewerRows += row.id
        }
        scope.launch {
            if (showWithUndo(context.getString(CoreR.string.hyg_row_hidden, row.title))) {
                if (repository != null) repository.undoFewerRow(row.id) else fewerRows.remove(row.id)
            }
        }
    }

    fun toggleMyList(card: Card, current: Boolean) {
        val add = !current
        myList[card.id] = add
        dismiss()
        val sent = repository?.watchlist(card.id, add)
        toast(context.getString(if (add) R.string.hyg_ph_added_to_list else R.string.hyg_ph_removed_from_list))
        scope.launch {
            if (sent?.await() is io.github.steffenbb.lanterntv.core.net.LanternResult.Err) myList[card.id] = current
        }
    }

    fun rate(card: Card, value: Float) {
        val hadBefore = card.id in ratings
        val before = ratings[card.id]
        ratings[card.id] = value.takeIf { it > 0f }
        dismiss()
        val sent = repository?.rate(card.id, value)
        if (value > 0f) toast(context.getString(R.string.hyg_ph_rated, LanternFormat.score(value) ?: ""))
        scope.launch {
            if (sent?.await() is io.github.steffenbb.lanterntv.core.net.LanternResult.Err) {
                if (hadBefore) ratings[card.id] = before else ratings.remove(card.id)
            }
        }
    }

    private fun toast(message: String) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message, duration = SnackbarDuration.Short)
        }
    }

    /** Shows [message] with "Fortryd" for 5 s; true when it was pressed. */
    private suspend fun showWithUndo(message: String): Boolean {
        snackbar.currentSnackbarData?.dismiss()
        val result = withTimeoutOrNull(LanternMotion.undoMs) {
            snackbar.showSnackbar(message, actionLabel = context.getString(CoreR.string.hyg_undo), duration = SnackbarDuration.Indefinite)
        }
        if (result == null) snackbar.currentSnackbarData?.dismiss()
        return result == SnackbarResult.ActionPerformed
    }
}

/** A [FeedbackController] for this screen; the repository comes from Koin (none in previews). */
@Composable
fun rememberFeedbackController(
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    onDismissRow: ((Row) -> Unit)? = null,
): FeedbackController {
    val inspection = LocalInspectionMode.current
    val repository = if (inspection) null else getKoin().getOrNull<FeedbackRepository>()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val controller = remember(repository, scope, context, snackbar, onDismissRow) {
        FeedbackController(repository, scope, context, snackbar, onDismissRow)
    }
    if (repository != null) {
        // A hide that failed comes back with a line, not silently.
        LaunchedEffect(repository) {
            repository.failures.collect {
                snackbar.showSnackbar(context.getString(CoreR.string.hyg_feedback_failed))
            }
        }
    }
    return controller
}

/** Shows the open sheet of [controller] as a bottom sheet. */
@Composable
fun FeedbackSheets(controller: FeedbackController, whyContent: @Composable (Card) -> Unit = { WhySheet(it) }) {
    val target = controller.target ?: return
    HygSheet(onDismiss = controller::dismiss) {
        val card = target.card
        val inList = controller.myList[card.id] ?: false
        when (target.sheet) {
            FeedbackTarget.Sheet.ACTIONS -> FeedbackSheetContent(
                card = card,
                inMyList = inList,
                myRating = controller.ratings[card.id] ?: card.rating?.mine?.toFloat(),
                hasRow = target.row != null,
                continueRow = target.row?.let(io.github.steffenbb.lanterntv.core.ui.LanternPageViewModel::isContinueRow) == true,
                actions = object : FeedbackSheetActions {
                    override fun removeFromContinue() = controller.removeFromContinue(card)
                    override fun dismissRecommendation() = controller.dismissRecommendation(card)
                    override fun why() = controller.show(FeedbackTarget.Sheet.WHY)
                    override fun notForMe() = controller.notForMe(card)
                    override fun notNow() = controller.notNow(card)
                    override fun seen() = controller.seen(card)
                    override fun fewerLikeRow() { target.row?.let(controller::fewerLikeRow) }
                    override fun toggleMyList() = controller.toggleMyList(card, inList)
                    override fun rate() = controller.show(FeedbackTarget.Sheet.RATE)
                },
            )
            FeedbackTarget.Sheet.WHY -> whyContent(card)
            FeedbackTarget.Sheet.RATE -> RateSheetContent(
                card,
                controller.ratings[card.id] ?: card.rating?.mine?.toFloat(),
                onRate = { controller.rate(card, it) },
            )
        }
    }
}

/** The Why sheet bound directly to [io.github.steffenbb.lanterntv.core.data.WhyRepository] without retaining a ViewModel per card. */
@Composable
fun WhySheet(card: Card) {
    val repository = if (LocalInspectionMode.current) null else getKoin().getOrNull<io.github.steffenbb.lanterntv.core.data.WhyRepository>()
    var attempt by remember(card.id) { mutableStateOf(0) }
    var state by remember(card.id) { mutableStateOf(io.github.steffenbb.lanterntv.core.ui.WhyUiState(card.id)) }
    LaunchedEffect(card.id, repository, attempt) {
        if (repository == null) {
            state = state.copy(loading = false)
            return@LaunchedEffect
        }
        state = state.copy(loading = state.why == null, failure = null, sentenceLoading = false)
        when (val plain = repository.why(card.id)) {
            is io.github.steffenbb.lanterntv.core.net.LanternResult.Ok -> {
                state = state.copy(why = plain.value, loading = false)
            }
            is io.github.steffenbb.lanterntv.core.net.LanternResult.Err -> {
                state = state.copy(loading = false, failure = plain.failure)
                return@LaunchedEffect
            }
        }
        if (state.why?.sentence != null) return@LaunchedEffect
        state = state.copy(sentenceLoading = true)
        val ai = repository.why(card.id, ai = true)
        val sentence = (ai as? io.github.steffenbb.lanterntv.core.net.LanternResult.Ok)?.value?.sentence
        state = state.copy(
            why = if (sentence != null) state.why?.copy(sentence = sentence) else state.why,
            sentenceLoading = false,
        )
    }
    Box(Modifier.fillMaxWidth()) {
        WhySheetContent(card, state, onRetry = { attempt++ })
    }
}
