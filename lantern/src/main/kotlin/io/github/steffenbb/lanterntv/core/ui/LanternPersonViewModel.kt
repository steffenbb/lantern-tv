package io.github.steffenbb.lanterntv.core.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.PersonPage
import io.github.steffenbb.lanterntv.core.data.FeedbackRepository
import io.github.steffenbb.lanterntv.core.data.ImpressionReporter
import io.github.steffenbb.lanterntv.core.data.PersonRepository
import io.github.steffenbb.lanterntv.core.nav.ActionRouter
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.net.LanternResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class PersonUiState(
    val personId: String,
    /** The page with hidden cards left out of its rows. */
    val person: PersonPage? = null,
    val loading: Boolean = true,
    val failure: ApiFailure? = null,
    /** A follow change is on its way; the button already shows where it goes. */
    val followPending: Boolean = false,
    /** The last follow change failed and was rolled back (a calm line under the button). */
    val followFailure: ApiFailure? = null,
) {
    /** "Følger" (true) or "Følg"; optimistic while [followPending]. */
    val following: Boolean get() = person?.following == true
}

/**
 * An actor's or director's page (`GET /v1/people/{id}`, TMDB person id):
 * photo, facts, biography and their titles as rows. Each row's first cards
 * come with the page; "Se alle" on a row pages the rest lazily through
 * `GET /v1/rows/{rowId}` like any other row. [toggleFollow] follows or
 * stops following the person (`POST /v1/people/{id}/follow`) at once and
 * rolls back when the server says no.
 */
class LanternPersonViewModel(
    val personId: String,
    private val people: PersonRepository,
    private val feedback: FeedbackRepository,
    private val impressions: ImpressionReporter,
) : ViewModel() {

    private val _state = MutableStateFlow(PersonUiState(personId))

    val state: StateFlow<PersonUiState> = combine(_state, feedback.hidden) { state, hidden ->
        val person = state.person
        if (person == null || hidden.isEmpty()) return@combine state
        state.copy(
            person = person.copy(
                rows = person.rows.mapNotNull { row ->
                    val items = row.items.filterNot { it.id in hidden }
                    if (items.isEmpty()) null else row.copy(items = items)
                },
                collections = person.collections.mapNotNull { col ->
                    val items = col.items.filterNot { it.id in hidden }
                    if (items.isEmpty()) null else col.copy(items = items)
                },
            ),
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, _state.value)

    init {
        load(force = false)
    }

    fun retry() = load(force = true)

    fun onVisible(rowId: String, ids: Collection<String>) = impressions.visible(rowId, ids)

    fun open(card: Card, rowId: String?): NavIntent {
        impressions.opened(rowId, card.id)
        return ActionRouter.route(card)
    }

    /** "Følg" / "Følger": flips at once, then takes the server's answer, or rolls back on failure. */
    fun toggleFollow() {
        val current = _state.value
        val person = current.person ?: return
        if (current.followPending) return
        val want = !person.following
        _state.update { it.copy(person = person.copy(following = want), followPending = true, followFailure = null) }
        viewModelScope.launch {
            when (val result = people.follow(personId, want)) {
                is LanternResult.Ok -> _state.update { state ->
                    state.copy(
                        person = state.person?.copy(following = result.value.following),
                        followPending = false,
                    )
                }
                is LanternResult.Err -> _state.update { state ->
                    state.copy(
                        person = state.person?.copy(following = !want),
                        followPending = false,
                        followFailure = result.failure,
                    )
                }
            }
        }
    }

    fun notForMe(card: Card) {
        feedback.notForMe(card.id)
    }

    fun undoNotForMe(card: Card) {
        feedback.undoNotForMe(card.id)
    }

    fun onPause() = impressions.flush()

    override fun onCleared() {
        impressions.flush()
    }

    private fun load(force: Boolean) {
        _state.update { it.copy(loading = it.person == null, failure = null) }
        viewModelScope.launch {
            when (val result = people.person(personId, force)) {
                is LanternResult.Ok -> _state.update { it.copy(person = result.value.copy(rows = result.value.rows.distinctBy { r -> r.id }.map { r -> r.withDistinctItems() }), loading = false, failure = null) }
                is LanternResult.Err -> _state.update { it.copy(loading = false, failure = result.failure) }
            }
        }
    }
}
