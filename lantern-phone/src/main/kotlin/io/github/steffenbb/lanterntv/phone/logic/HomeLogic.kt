package io.github.steffenbb.lanterntv.phone.logic

import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.ui.PageUiState

object HomeLogic {
    /**
     * Whether the phone shows the forked client's own home instead: the
     * Lantern page failed (signed out, offline, server error) and nothing is
     * cached to show. A 404 or "busy" keeps the calm error with "Prøv igen".
     */
    fun fallBack(state: PageUiState): Boolean {
        if (!state.isEmpty || state.loading) return false
        return when (state.failure) {
            ApiFailure.Unauthorized, is ApiFailure.Network, is ApiFailure.Server -> true
            else -> false
        }
    }

    /** The page has something to draw (or settled on an error): the profile cover may lift. */
    fun firstContentShown(state: PageUiState): Boolean = !state.loading && (!state.isEmpty || state.failure != null)

    /** The rows the home draws: hero rows are the pager at the top, empty and hidden rows go. */
    fun rows(state: PageUiState, hiddenRows: Collection<String>, filled: Map<String, List<Card>>): List<Row> =
        state.rows.mapNotNull { row ->
            if (row.id in hiddenRows) return@mapNotNull null
            val items = filled[row.id]
            when {
                row.style == Style.HERO && state.hero.isNotEmpty() -> null
                row.deferred && row.items.isEmpty() -> if (items.isNullOrEmpty()) row else row.copy(items = items, deferred = false)
                row.items.isEmpty() -> null
                else -> row
            }
        }

    /** The hero cards: the page's hero, else a HERO row's cards. */
    fun hero(state: PageUiState): List<Card> =
        state.hero.ifEmpty { state.rows.firstOrNull { it.style == Style.HERO }?.items.orEmpty() }.take(5)

    /** The row a mood chip opens in place, when its action names one. */
    fun moodRowId(chip: Card): String? = (chip.action as? Action.OpenRow)?.rowId

    /** The mood query to send to GET /v1/mood?q=, preferring Action.OpenMood.query. */
    fun moodQuery(chip: Card): String =
        (chip.action as? Action.OpenMood)?.query?.ifBlank { null } ?: chip.title
}
