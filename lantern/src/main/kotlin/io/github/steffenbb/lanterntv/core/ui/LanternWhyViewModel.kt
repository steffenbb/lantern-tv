package io.github.steffenbb.lanterntv.core.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.steffenbb.lanterntv.api.model.Why
import io.github.steffenbb.lanterntv.core.data.WhyRepository
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.net.LanternResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class WhyUiState(
    val contentId: String,
    val why: Why? = null,
    val loading: Boolean = true,
    val failure: ApiFailure? = null,
    /** The AI-written sentence is being fetched (after the plain answer is shown). */
    val sentenceLoading: Boolean = false,
)

/**
 * "Hvorfor?": the plain answer first, then (when [withSentence]) the one
 * AI-written sentence, which takes longer.
 */
class LanternWhyViewModel(
    val contentId: String,
    private val repository: WhyRepository,
    private val withSentence: Boolean = true,
) : ViewModel() {
    private val _state = MutableStateFlow(WhyUiState(contentId))
    val state: StateFlow<WhyUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun retry() = load()

    private fun load() {
        _state.update { it.copy(loading = it.why == null, failure = null) }
        viewModelScope.launch {
            when (val plain = repository.why(contentId)) {
                is LanternResult.Ok -> _state.update { it.copy(why = plain.value, loading = false) }
                is LanternResult.Err -> {
                    _state.update { it.copy(loading = false, failure = plain.failure) }
                    return@launch
                }
            }
            if (!withSentence || _state.value.why?.sentence != null) return@launch
            _state.update { it.copy(sentenceLoading = true) }
            val ai = repository.why(contentId, ai = true)
            _state.update { state ->
                val sentence = (ai as? LanternResult.Ok)?.value?.sentence
                state.copy(
                    why = if (sentence != null) state.why?.copy(sentence = sentence) else state.why,
                    sentenceLoading = false,
                )
            }
        }
    }
}
