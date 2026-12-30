package io.github.steffenbb.lanterntv.core.data

import androidx.compose.runtime.Immutable
import io.github.steffenbb.lanterntv.api.model.SearchResults
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.net.LanternApi
import io.github.steffenbb.lanterntv.core.net.LanternResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.transformLatest

enum class SearchMode {
    /** Titles, people … as typed. */
    TYPED,

    /** "Prøv en stemning": a described mood, answered by Lantern Track's AI (slow). */
    MOOD,
}

/** What to search for. [moodType] narrows a mood search to "movie" or "tv". */
data class SearchRequest(
    val text: String,
    val mode: SearchMode = SearchMode.TYPED,
    val moodType: String? = null,
)

@Immutable
data class SearchState(
    val request: SearchRequest = SearchRequest(""),
    val results: SearchResults? = null,
    val loading: Boolean = false,
    val failure: ApiFailure? = null,
)

/** Letters typed before suggestions show. */
const val SUGGEST_MIN = 2

class SearchRepository(
    private val api: LanternApi,
    private val profile: ProfileScopeTracker,
) {
    /** Suggestions for [text] as it is typed (empty for less than two letters, or signed out). */
    suspend fun suggest(text: String): List<io.github.steffenbb.lanterntv.api.model.SearchSuggestion> {
        val query = text.trim()
        if (query.length < SUGGEST_MIN || profile.current() == null) return emptyList()
        return (api.suggest(query) as? LanternResult.Ok)?.value?.suggestions.orEmpty()
    }

    /** Unreleased & not-in-Silo TMDB titles matching [text] as request cards. */
    suspend fun searchRequestable(text: String): List<io.github.steffenbb.lanterntv.api.model.Card> {
        val query = text.trim()
        if (query.length < SUGGEST_MIN || profile.current() == null) return emptyList()
        return (api.searchRequestable(query) as? LanternResult.Ok)?.value?.items.orEmpty()
    }

    suspend fun search(request: SearchRequest): LanternResult<SearchResults> {
        profile.current() ?: return LanternResult.Err(ApiFailure.Unauthorized)
        val text = request.text.trim()
        return when (request.mode) {
            SearchMode.TYPED -> api.search(text)
            SearchMode.MOOD -> api.mood(text, request.moodType)
        }
    }

    /**
     * Searches as the person types: waits [debounceMs] after the last change,
     * skips text shorter than [minLength], and drops an answer that a newer
     * request overtook. Mood requests are not debounced (they are sent on
     * submit), only de-duplicated.
     */
    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    fun results(requests: Flow<SearchRequest>, debounceMs: Long = 500, minLength: Int = 2): Flow<SearchState> = flow {
        // The previous answer stays on screen while the next one loads.
        var last: SearchResults? = null
        emitAll(
            requests
                .debounce { if (it.mode == SearchMode.TYPED && it.text.isNotBlank()) debounceMs else 0L }
                .distinctUntilChanged { old, new -> old.copy(text = old.text.trim()) == new.copy(text = new.text.trim()) }
                .transformLatest { request ->
                    if (request.text.trim().length < minLength) {
                        last = null
                        emit(SearchState(request))
                        return@transformLatest
                    }
                    emit(SearchState(request, last, loading = true))
                    emit(
                        when (val result = search(request)) {
                            is LanternResult.Ok -> SearchState(request, result.value).also { last = result.value }
                            is LanternResult.Err -> SearchState(request, last, failure = result.failure)
                        },
                    )
                },
        )
    }
}
