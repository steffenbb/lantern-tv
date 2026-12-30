package io.github.steffenbb.lanterntv.core.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.FriendPage
import io.github.steffenbb.lanterntv.api.model.FriendRecommendation
import io.github.steffenbb.lanterntv.api.model.FriendRef
import io.github.steffenbb.lanterntv.api.model.FriendRequest
import io.github.steffenbb.lanterntv.api.model.FriendsHub
import io.github.steffenbb.lanterntv.api.model.RecommendationAction
import io.github.steffenbb.lanterntv.api.model.UserList
import io.github.steffenbb.lanterntv.core.data.SearchRepository
import io.github.steffenbb.lanterntv.core.data.SearchRequest
import io.github.steffenbb.lanterntv.core.data.SocialRepository
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.net.LanternResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A short line a social screen shows once (a snackbar), then forgets. */
enum class SocialMessage { SAVED, FAILED, NOT_ALLOWED, ADDED, REMOVED, DELETED, LEFT, SENT, THANKED, ACCEPTED }

/** What an [ApiFailure] from a change means for the line shown. */
private fun messageOf(failure: ApiFailure): SocialMessage =
    if (failure is ApiFailure.Server && failure.status == 403) SocialMessage.NOT_ALLOWED else SocialMessage.FAILED

// ---- One list, read and edited ----

@Immutable
data class ListEditorUiState(
    val listId: String,
    val info: UserList? = null,
    val items: List<Card> = emptyList(),
    val loading: Boolean = true,
    val failure: ApiFailure? = null,
    val editing: Boolean = false,
    val busy: Boolean = false,
    val message: SocialMessage? = null,
    /** The list is gone for the person (deleted, or they left it): the screen closes. */
    val closed: Boolean = false,
    /** "Tilføj titler": what the search field holds and its results. */
    val query: String = "",
    val results: List<Card> = emptyList(),
    val searching: Boolean = false,
) {
    val editable: Boolean get() = info?.let { it.editable && !it.smart } == true
    val owner: Boolean get() = info?.role == UserList.ROLE_OWNER
    val collaborator: Boolean get() = info?.role == UserList.ROLE_COLLABORATOR
    val ids: Set<String> get() = items.mapTo(HashSet()) { it.id }
}

/**
 * One list: its titles in the list's order and, for the owner and
 * collaborators, the editor: name and description, order (moves are shown
 * at once and sent; a refusal puts the order back), removing and adding
 * titles, collaborators (owner), delete (owner) and leave (collaborator).
 */
class LanternListEditorViewModel(
    val listId: String,
    private val social: SocialRepository,
    private val search: SearchRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(ListEditorUiState(listId))
    val state: StateFlow<ListEditorUiState> = _state.asStateFlow()
    private var searchJob: Job? = null

    init {
        load()
    }

    fun retry() = load()

    private fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, failure = null) }
            val info = social.listInfo(listId)
            val items = social.listItems(listId)
            _state.update {
                when {
                    info is LanternResult.Err -> it.copy(loading = false, failure = info.failure)
                    items is LanternResult.Err -> it.copy(loading = false, failure = items.failure, info = (info as LanternResult.Ok).value)
                    else -> it.copy(
                        loading = false,
                        info = (info as LanternResult.Ok).value,
                        items = (items as LanternResult.Ok).value,
                    )
                }
            }
        }
    }

    fun setEditing(editing: Boolean) {
        _state.update { it.copy(editing = editing && it.editable) }
    }

    fun consumeMessage() {
        _state.update { it.copy(message = null) }
    }

    /** New name and description; a blank name keeps the old one. */
    fun save(name: String, description: String) {
        val info = _state.value.info ?: return
        val newName = name.trim().takeIf { it.isNotEmpty() && it != info.name }
        val newDescription = description.trim().takeIf { it != (info.description ?: "") }
        if (newName == null && newDescription == null) return
        change { social.updateList(listId, newName, newDescription).also { r -> if (r is LanternResult.Ok) _state.update { it.copy(info = r.value) } } }
    }

    /** Show or hide this list (AI or manual) as a permanent poster row on Home/Movies/TV. */
    fun toggleShowOnHome(show: Boolean) {
        val info = _state.value.info ?: return
        if (info.showOnHome == show) return
        _state.update { it.copy(info = info.copy(showOnHome = show)) }
        viewModelScope.launch {
            when (val r = social.updateList(listId, showOnHome = show)) {
                is LanternResult.Ok -> _state.update { it.copy(info = r.value, message = SocialMessage.SAVED) }
                is LanternResult.Err -> _state.update { it.copy(info = info, message = messageOf(r.failure)) }
            }
        }
    }

    /** Edit an AI list's prompt and immediately regenerate its items. */
    fun saveAiPrompt(prompt: String) {
        val info = _state.value.info ?: return
        val clean = prompt.trim()
        if (clean.isEmpty() || clean == info.aiPrompt) return
        change {
            social.updateList(listId, aiPrompt = clean).also { r ->
                if (r is LanternResult.Ok) {
                    _state.update { it.copy(info = r.value) }
                    load()
                }
            }
        }
    }

    /** Manually refresh/rotate an AI list's items. */
    fun refreshAi() {
        val info = _state.value.info ?: return
        if (!info.isAi) return
        change {
            social.refreshAiList(listId).also { r ->
                if (r is LanternResult.Ok) {
                    _state.update { it.copy(info = r.value) }
                    load()
                }
            }
        }
    }

    /** Takes [card] off the list at once; it comes back if the server says no. */
    fun remove(card: Card) {
        val before = _state.value.items
        val index = before.indexOfFirst { it.id == card.id }.takeIf { it >= 0 } ?: return
        _state.update { it.copy(items = before - card, info = it.info?.let { i -> i.copy(count = (i.count - 1).coerceAtLeast(0)) }) }
        viewModelScope.launch {
            when (val result = social.setOnList(listId, card.id, add = false)) {
                is LanternResult.Ok -> _state.update { it.copy(message = SocialMessage.REMOVED) }
                is LanternResult.Err -> _state.update {
                    it.copy(
                        items = it.items.toMutableList().apply { add(index.coerceAtMost(size), card) },
                        info = it.info?.let { i -> i.copy(count = i.count + 1) },
                        message = messageOf(result.failure),
                    )
                }
            }
        }
    }

    /** Moves the title at [from] to [to] at once, then tells the server. */
    fun move(from: Int, to: Int) {
        val before = _state.value.items
        if (from !in before.indices || to !in before.indices || from == to) return
        val moved = ListOrder.move(before, from, to)
        _state.update { it.copy(items = moved) }
        viewModelScope.launch {
            val result = social.move(listId, before[from].id, to)
            if (result is LanternResult.Err) _state.update { it.copy(items = before, message = messageOf(result.failure)) }
        }
    }

    /** "Tilføj titler": search as the person types (two letters or more). */
    fun setQuery(text: String) {
        _state.update { it.copy(query = text) }
        searchJob?.cancel()
        if (text.trim().length < 2) {
            _state.update { it.copy(results = emptyList(), searching = false) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            _state.update { it.copy(searching = true) }
            val found = search.search(SearchRequest(text))
            _state.update {
                if (it.query != text) {
                    it
                } else {
                    val cards = (found as? LanternResult.Ok)?.value?.let { r ->
                        (r.items + r.sections.filter { s -> s.kind == "titles" }.flatMap { s -> s.items })
                    }.orEmpty()
                    it.copy(searching = false, results = cards.filter { c -> c.kind == CardKind.MOVIE || c.kind == CardKind.SERIES }.distinctBy { c -> c.id })
                }
            }
        }
    }

    /** Puts [card] on the list (first: new titles come first). */
    fun add(card: Card) {
        if (card.id in _state.value.ids) return
        _state.update { it.copy(items = listOf(card) + it.items, info = it.info?.let { i -> i.copy(count = i.count + 1) }) }
        viewModelScope.launch {
            when (val result = social.setOnList(listId, card.id, add = true)) {
                is LanternResult.Ok -> _state.update { it.copy(message = SocialMessage.ADDED) }
                is LanternResult.Err -> _state.update {
                    it.copy(items = it.items.filterNot { c -> c.id == card.id }, info = it.info?.let { i -> i.copy(count = (i.count - 1).coerceAtLeast(0)) }, message = messageOf(result.failure))
                }
            }
        }
    }

    /** The owner adds or removes [username]. */
    fun collaborator(username: String, add: Boolean) {
        change { social.collaborator(listId, username, add).also { r -> if (r is LanternResult.Ok) _state.update { it.copy(info = r.value) } } }
    }

    fun delete() {
        change(onOk = { _state.update { it.copy(closed = true, message = SocialMessage.DELETED) } }) { social.deleteList(listId) }
    }

    fun leave() {
        change(onOk = { _state.update { it.copy(closed = true, message = SocialMessage.LEFT) } }) { social.leaveList(listId) }
    }

    private fun <T> change(onOk: () -> Unit = { _state.update { it.copy(message = SocialMessage.SAVED) } }, call: suspend () -> LanternResult<T>) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            when (val result = call()) {
                is LanternResult.Ok -> {
                    _state.update { it.copy(busy = false) }
                    onOk()
                }
                is LanternResult.Err -> _state.update { it.copy(busy = false, message = messageOf(result.failure)) }
            }
        }
    }

    companion object {
        const val SEARCH_DEBOUNCE_MS = 300L
    }
}

/** Moving one entry of a list, as the editor and its tests do it. */
object ListOrder {
    fun <T> move(items: List<T>, from: Int, to: Int): List<T> {
        if (from !in items.indices) return items
        val result = items.toMutableList()
        val item = result.removeAt(from)
        result.add(to.coerceIn(0, result.size), item)
        return result
    }
}

// ---- Venner ----

@Immutable
data class FriendsUiState(
    val hub: FriendsHub? = null,
    val loading: Boolean = true,
    val failure: ApiFailure? = null,
    val message: SocialMessage? = null,
    /** "Find venner": the search field and who it found. */
    val query: String = "",
    val people: List<FriendRef> = emptyList(),
    val searching: Boolean = false,
) {
    /** The inbox without what the person took off Hjem, newest first. */
    val inbox: List<FriendRecommendation> get() = hub?.inbox.orEmpty().filterNot { it.dismissed }
    val unseen: Int get() = hub?.inbox.orEmpty().count { !it.seen && !it.dismissed }
}

/**
 * "Venner": friends, requests to answer, recommendations in and out, and
 * finding people. Actions show at once and go back if the server says no.
 */
class LanternFriendsViewModel(private val social: SocialRepository) : ViewModel() {
    private val _state = MutableStateFlow(
        social.cachedHub()?.let { FriendsUiState(it, loading = false) } ?: FriendsUiState(),
    )
    val state: StateFlow<FriendsUiState> = _state.asStateFlow()
    private var searchJob: Job? = null

    init {
        load(force = _state.value.hub != null)
    }

    fun retry() = load(true)

    fun refresh() = load(true)

    private fun load(force: Boolean) {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, failure = null) }
            when (val result = social.hub(force)) {
                is LanternResult.Ok -> _state.update { it.copy(hub = result.value, loading = false) }
                is LanternResult.Err -> _state.update { it.copy(loading = false, failure = result.failure) }
            }
        }
    }

    fun consumeMessage() {
        _state.update { it.copy(message = null) }
    }

    /** Accept or decline a friend request; it leaves the list at once. */
    fun answer(request: FriendRequest, accept: Boolean) {
        val before = _state.value.hub ?: return
        _state.update {
            it.copy(
                hub = before.copy(
                    incoming = before.incoming - request,
                    friends = if (accept) (before.friends + request.user).sortedBy { f -> f.name.lowercase() } else before.friends,
                ),
            )
        }
        viewModelScope.launch {
            when (val result = social.answer(request.id, accept)) {
                is LanternResult.Ok -> _state.update { it.copy(message = if (accept) SocialMessage.ACCEPTED else null) }
                is LanternResult.Err -> _state.update { it.copy(hub = before, message = messageOf(result.failure)) }
            }
        }
    }

    /** Opened (seen), taken off Hjem, back on Hjem, "Tak" or (sent ones) withdrawn. */
    fun recommendation(rec: FriendRecommendation, action: String) {
        val before = _state.value.hub ?: return
        val changed = when (action) {
            RecommendationAction.SEEN -> if (rec.seen) return else rec.copy(seen = true)
            RecommendationAction.DISMISS -> rec.copy(dismissed = true, seen = true)
            RecommendationAction.RESTORE -> rec.copy(dismissed = false)
            RecommendationAction.THANKS -> if (rec.thanked) return else rec.copy(thanked = true, seen = true)
            else -> null
        }
        _state.update {
            it.copy(
                hub = if (changed == null) {
                    before.copy(sent = before.sent.filterNot { r -> r.id == rec.id })
                } else {
                    before.copy(inbox = before.inbox.map { r -> if (r.id == rec.id) changed else r })
                },
            )
        }
        viewModelScope.launch {
            when (val result = social.recommendation(rec.id, action)) {
                is LanternResult.Ok -> if (action == RecommendationAction.THANKS) _state.update { it.copy(message = SocialMessage.THANKED) }
                is LanternResult.Err -> _state.update { it.copy(hub = before, message = messageOf(result.failure)) }
            }
        }
    }

    fun setQuery(text: String) {
        _state.update { it.copy(query = text) }
        searchJob?.cancel()
        if (text.trim().length < 2) {
            _state.update { it.copy(people = emptyList(), searching = false) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(LanternListEditorViewModel.SEARCH_DEBOUNCE_MS)
            _state.update { it.copy(searching = true) }
            val found = social.searchPeople(text)
            _state.update { if (it.query != text) it else it.copy(searching = false, people = (found as? LanternResult.Ok)?.value.orEmpty()) }
        }
    }

    /** Asks [person] to be friends; their line says "Sendt" at once. */
    fun ask(person: FriendRef) {
        _state.update { it.copy(people = it.people.map { p -> if (p.username == person.username) p.copy(state = "sent") else p }) }
        viewModelScope.launch {
            when (val result = social.ask(person.username)) {
                is LanternResult.Ok -> {
                    _state.update { it.copy(people = it.people.map { p -> if (p.username == person.username) p.copy(state = result.value) else p }, message = SocialMessage.SENT) }
                    if (result.value == "friends") load(true)
                }
                is LanternResult.Err -> _state.update {
                    it.copy(people = it.people.map { p -> if (p.username == person.username) person else p }, message = messageOf(result.failure))
                }
            }
        }
    }
}

// ---- A friend's page ----

@Immutable
data class FriendUiState(
    val username: String,
    val page: FriendPage? = null,
    val loading: Boolean = true,
    val failure: ApiFailure? = null,
    val message: SocialMessage? = null,
    val closed: Boolean = false,
)

/** A friend's page: watching now, finished lately, "Jeres match", their lists. */
class LanternFriendViewModel(val username: String, private val social: SocialRepository) : ViewModel() {
    private val _state = MutableStateFlow(FriendUiState(username))
    val state: StateFlow<FriendUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun retry() = load()

    private fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, failure = null) }
            when (val result = social.friend(username)) {
                is LanternResult.Ok -> _state.update { it.copy(page = result.value, loading = false) }
                is LanternResult.Err -> _state.update { it.copy(loading = false, failure = result.failure) }
            }
        }
    }

    fun consumeMessage() {
        _state.update { it.copy(message = null) }
    }

    fun unfriend() {
        viewModelScope.launch {
            when (val result = social.unfriend(username)) {
                is LanternResult.Ok -> _state.update { it.copy(closed = true) }
                is LanternResult.Err -> _state.update { it.copy(message = messageOf(result.failure)) }
            }
        }
    }
}
