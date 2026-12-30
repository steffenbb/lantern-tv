package io.github.steffenbb.lanterntv.core.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.core.data.FeedbackRepository
import io.github.steffenbb.lanterntv.core.data.ImpressionReporter
import io.github.steffenbb.lanterntv.core.data.SearchMode
import io.github.steffenbb.lanterntv.core.data.SearchRepository
import io.github.steffenbb.lanterntv.core.data.SearchRequest
import io.github.steffenbb.lanterntv.core.data.SearchState
import io.github.steffenbb.lanterntv.core.data.RecentSearches
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.core.nav.ActionRouter
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.mapLatest

@Immutable
data class SearchUiState(
    /** What is in the field. */
    val text: String = "",
    val mode: SearchMode = SearchMode.TYPED,
    /** "movie", "tv" or null, for mood searches. */
    val moodType: String? = null,
    /** Results for the last request sent (may lag [text] while typing). */
    val items: List<Card> = emptyList(),
    /** "Mente du …?" */
    val suggestion: String? = null,
    val loading: Boolean = false,
    val failure: ApiFailure? = null,
    /** The text the results are for. */
    val resultsFor: String? = null,
    /** The best match (a person or a title), drawn large first; null without a strong match. */
    val top: Card? = null,
    /**
     * Universal search's sections in the server's order: "Personer",
     * "Film med …", "Titler", "Filmserier", "Genrer". Empty from an older
     * server: then [items] is the whole answer.
     */
    val sections: List<Row> = emptyList(),
    /** Recent searches, newest first (shown while the field is empty). */
    val recent: List<String> = emptyList(),
    /** Titles and people for what is typed so far, best first, to open at once (typed search only). */
    val suggestions: List<io.github.steffenbb.lanterntv.api.model.SearchSuggestion> = emptyList(),
    /** Mood search: parsed constraint chips returned by Lantern Track. */
    val moodChips: List<io.github.steffenbb.lanterntv.api.model.MoodChip> = emptyList(),
    /** Mood search: true when fallback keyword search ran instead of semantic embeddings. */
    val moodSimple: Boolean? = null,
    /** Unreleased & not-in-Silo TMDB titles matching [text], fetched in parallel so local search stays instant. */
    val requestable: List<Card> = emptyList(),
) {
    val isEmptyResult: Boolean get() = !loading && failure == null && resultsFor != null && items.isEmpty() && top == null && sections.isEmpty() && requestable.isEmpty()
}

/**
 * Search: typed text searches titles as the person types (debounced); mood
 * mode ("Prøv en stemning") sends the described mood on [submit] only.
 */
class LanternSearchViewModel(
    private val repository: SearchRepository,
    private val feedback: FeedbackRepository,
    private val impressions: ImpressionReporter,
    private val recentSearches: RecentSearches? = null,
) : ViewModel() {
    private val input = MutableStateFlow(SearchUiState())

    /** The request to run; mood requests only appear here on [submit]. */
    private val requests = MutableStateFlow<SearchRequest?>(null)

    private val results = repository.results(requests.filterNotNull())
        .stateIn(viewModelScope, SharingStarted.Eagerly, SearchState())

    /** Suggestions follow the text quicker than results: 150 ms after the last key, the newest text wins. */
    @OptIn(kotlinx.coroutines.FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val suggested = input
        .map { if (it.mode == SearchMode.TYPED) it.text.trim() else "" }
        .distinctUntilChanged()
        .debounce { if (it.length >= io.github.steffenbb.lanterntv.core.data.SUGGEST_MIN) SUGGEST_DEBOUNCE_MS else 0L }
        .mapLatest { text -> text to repository.suggest(text) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, "" to emptyList())

    /** Unreleased & not-in-Silo TMDB titles: fetched in parallel with a calm debounce so instant search never waits. */
    @OptIn(kotlinx.coroutines.FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val requestable = input
        .map { if (it.mode == SearchMode.TYPED) it.text.trim() else "" }
        .distinctUntilChanged()
        .debounce { if (it.length >= io.github.steffenbb.lanterntv.core.data.SUGGEST_MIN) REQUESTABLE_DEBOUNCE_MS else 0L }
        .mapLatest { text -> text to repository.searchRequestable(text) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, "" to emptyList())

    val state: StateFlow<SearchUiState> = combine(
        combine(
            input,
            results,
            feedback.hidden,
            recentSearches?.items ?: MutableStateFlow(emptyList()),
            suggested,
        ) { input, result, hidden, recent, (suggestedFor, suggestions) ->
            val current = result.request.mode == input.mode
            val answer = result.results.takeIf { current }
            input.copy(
                // Only while they still fit the text (a cleared field drops them at once)
                suggestions = if (input.mode == SearchMode.TYPED && suggestedFor.isNotEmpty() && input.text.trim().startsWith(suggestedFor, ignoreCase = true)) {
                    suggestions.filterNot { it.kind == "title" && it.id in hidden }.distinctBy { "${it.kind}:${it.id}" }
                } else {
                    emptyList()
                },
                top = answer?.top?.takeUnless { it.id in hidden },
                sections = SearchSections.sections(answer?.sections.orEmpty(), hidden),
                recent = recent,
                items = if (current) result.results?.items.orEmpty().filterNot { it.id in hidden }.distinctCards() else emptyList(),
                suggestion = if (current) result.results?.suggestion else null,
                loading = current && result.loading,
                failure = if (current) result.failure else null,
                resultsFor = if (current && result.results != null) result.request.text.trim() else null,
                moodChips = if (current && input.mode == SearchMode.MOOD) answer?.understood.orEmpty().distinctBy { "${it.key}:${it.value}" } else emptyList(),
                moodSimple = if (current && input.mode == SearchMode.MOOD) answer?.simple else null,
            )
        },
        requestable,
    ) { ui, (reqFor, reqItems) ->
        val matches = ui.mode == SearchMode.TYPED && reqFor.isNotEmpty() && ui.text.trim().startsWith(reqFor, ignoreCase = true)
        ui.copy(requestable = if (matches) reqItems.distinctCards() else emptyList())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SearchUiState())

    fun setText(text: String) {
        input.value = input.value.copy(text = text)
        if (input.value.mode == SearchMode.TYPED) requests.value = SearchRequest(text, SearchMode.TYPED)
    }

    /** Switch between titles and "Prøv en stemning". */
    fun setMode(mode: SearchMode) {
        if (mode == input.value.mode) return
        input.value = input.value.copy(mode = mode)
        val text = input.value.text
        requests.value = if (mode == SearchMode.TYPED) SearchRequest(text) else SearchRequest("", SearchMode.MOOD)
    }

    fun setMoodType(type: String?) {
        input.value = input.value.copy(moodType = type?.takeIf { it == "movie" || it == "tv" })
    }

    /** Removes a parsed mood chip's cue from the current mood query and re-runs the search. */
    fun removeMoodChip(chip: io.github.steffenbb.lanterntv.api.model.MoodChip) {
        val current = input.value
        if (current.mode != SearchMode.MOOD) return
        if (chip.key == "type") {
            setMoodType(null)
            submit()
            return
        }
        val cleaned = removeChipText(current.text, chip)
        input.value = current.copy(text = cleaned)
        requests.value = if (cleaned.length >= 2) {
            SearchRequest(cleaned, SearchMode.MOOD, current.moodType)
        } else {
            SearchRequest("", SearchMode.MOOD, current.moodType)
        }
    }

    private fun removeChipText(query: String, chip: io.github.steffenbb.lanterntv.api.model.MoodChip): String {
        val patterns = when (chip.key) {
            "seed" -> listOf(Regex("""(?i)\b(?:som|ligesom|like|similar to)\s+${Regex.escape(chip.value)}"""))
            "exclude_genre", "exclude_word" -> {
                val strippedLabel = chip.label
                    .replace(Regex("""(?i)^(?:ikke|uden|not|no|without)\s+"""), "")
                    .trim()
                listOf(
                    Regex("""(?i)\b(?:ikke|uden|not|no|without)\s+${Regex.escape(chip.value)}\b"""),
                    Regex("""(?i)\b(?:ikke|uden|not|no|without)\s+${Regex.escape(strippedLabel)}\b"""),
                )
            }
            "decade" -> listOf(
                Regex("""(?i)\b${Regex.escape(chip.value.takeLast(2))}'?erne\b"""),
                Regex("""(?i)\b${Regex.escape(chip.value)}s?\b"""),
            )
            "max_minutes" -> listOf(Regex("""(?i)\b(?:under|max|mindre end)\s+${Regex.escape(chip.value)}\s*(?:min|minutter|m)\b"""))
            else -> listOf(Regex("""(?i)\b${Regex.escape(chip.value.ifBlank { chip.label })}\b"""))
        }
        var out = query
        for (p in patterns) out = p.replace(out, " ")
        return out.replace(Regex("""\s+"""), " ").trim()
    }

    /** The keyboard's search key: in mood mode this sends the mood. */
    fun submit() {
        val state = input.value
        if (state.mode == SearchMode.TYPED) recentSearches?.add(state.text)
        requests.value = SearchRequest(state.text, state.mode, state.moodType.takeIf { state.mode == SearchMode.MOOD })
    }

    /** "Mente du …?" tapped. */
    fun useSuggestion() {
        state.value.suggestion?.let { setText(it) }
    }

    fun onVisible(ids: Collection<String>) = impressions.visible(ROW, ids)

    /** Cards [ids] of section [rowId] ("search:people" …) are on screen. */
    fun onVisible(rowId: String, ids: Collection<String>) = impressions.visible(rowId, ids)

    fun open(card: Card): NavIntent = open(card, ROW)

    /** Opening a result keeps the text among the recent searches. */
    fun open(card: Card, rowId: String): NavIntent {
        impressions.opened(rowId, card.id)
        state.value.resultsFor?.let { text -> if (state.value.mode == SearchMode.TYPED) recentSearches?.add(text) }
        return ActionRouter.route(card)
    }

    /** A suggestion chosen: its title or person opens, and the text is kept among the recent searches. */
    fun openSuggestion(suggestion: io.github.steffenbb.lanterntv.api.model.SearchSuggestion): NavIntent {
        recentSearches?.add(suggestion.text)
        impressions.opened(SUGGEST_ROW, suggestion.id)
        return if (suggestion.kind == "person") NavIntent.OpenPerson(suggestion.id) else NavIntent.OpenTitle(suggestion.id)
    }

    /** A recent search chosen: searched again. */
    fun useRecent(text: String) {
        if (input.value.mode != SearchMode.TYPED) setMode(SearchMode.TYPED)
        setText(text)
    }

    fun removeRecent(text: String) {
        recentSearches?.remove(text)
    }

    fun clearRecent() {
        recentSearches?.clear()
    }

    /** Recent searches are read again for the profile (call when search opens). */
    fun refreshRecent() {
        viewModelScope.launch { recentSearches?.refresh() }
    }

    fun notForMe(card: Card) {
        feedback.notForMe(card.id)
    }

    override fun onCleared() {
        impressions.flush()
    }

    companion object {
        const val ROW = "search"

        /** Suggestions' impressions and opens. */
        const val SUGGEST_ROW = "search:suggest"
        const val SUGGEST_DEBOUNCE_MS = 150L
        const val REQUESTABLE_DEBOUNCE_MS = 500L
    }
}

/** Universal search's sections, ready to draw. */
object SearchSections {
    const val PEOPLE = "people"
    const val PERSON_TITLES = "person_titles"
    const val TITLES = "titles"
    const val COLLECTIONS = "collections"
    const val GENRES = "genres"

    /** [sections] without hidden cards, each card once across all sections, empty sections left out. */
    fun sections(sections: List<Row>, hidden: Set<String>): List<Row> {
        if (sections.isEmpty()) return sections
        val seen = HashSet<String>()
        return sections.distinctBy { it.id }.mapNotNull { row ->
            val items = row.items.filter { it.id !in hidden && seen.add(it.id) }
            when {
                items.isEmpty() -> null
                items.size == row.items.size -> row
                else -> row.copy(items = items)
            }
        }
    }
}

/** A suggestion's second line: "2011 · Serie", "Film", "Person". */
object SuggestionLabels {
    @androidx.annotation.StringRes
    fun kind(suggestion: io.github.steffenbb.lanterntv.api.model.SearchSuggestion): Int = when {
        suggestion.kind == "person" -> io.github.steffenbb.lanterntv.core.R.string.hyg_suggest_person
        suggestion.mediaType == "tv" -> io.github.steffenbb.lanterntv.core.R.string.hyg_suggest_series
        else -> io.github.steffenbb.lanterntv.core.R.string.hyg_suggest_movie
    }

    fun line(suggestion: io.github.steffenbb.lanterntv.api.model.SearchSuggestion, kind: String): String =
        listOfNotNull(suggestion.year?.takeIf { suggestion.kind == "title" && it > 0 }?.toString(), kind).joinToString(" · ")
}
