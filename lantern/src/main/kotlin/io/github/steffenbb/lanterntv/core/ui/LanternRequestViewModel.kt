package io.github.steffenbb.lanterntv.core.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.siloserver.silo.model.request.CreateMediaRequest
import org.siloserver.silo.model.request.RequestAvailability
import org.siloserver.silo.model.request.RequestMediaDetail
import org.siloserver.silo.model.request.RequestMediaType
import org.siloserver.silo.model.request.RequestUserState
import org.siloserver.silo.model.request.requestBackdropUrl
import org.siloserver.silo.model.request.requestPosterUrl
import org.siloserver.silo.network.ApiResult
import org.siloserver.silo.repository.RequestsRepository

/** Where a title Silo does not have stands. */
enum class RequestStage {
    /** It can be requested. */
    REQUESTABLE,

    /** Requested; waiting for approval. */
    PENDING,

    /** Approved, downloading or being added. */
    COMING,

    /** On the server: open its title page. */
    AVAILABLE,

    /** Declined, failed or not allowed; [RequestUiState.reason] says why when the server does. */
    UNAVAILABLE,
}

@Immutable
data class RequestUiState(
    val loading: Boolean = true,
    val failed: Boolean = false,
    val title: String = "",
    val year: Int? = null,
    val overview: String? = null,
    val poster: String? = null,
    val backdrop: String? = null,
    val stage: RequestStage = RequestStage.UNAVAILABLE,
    val reason: String? = null,
    /** The title in the library, when it is there. */
    val libraryContentId: String? = null,
    val sending: Boolean = false,
)

/**
 * "Ønsk den": a title Silo does not have (a request card,
 * "request-movie-603"), asked for through the app's own request service
 * ([RequestsRepository]) and drawn by Lantern, without the forked client's
 * request pages. [type] is lantern-tv-api's "movie" or "tv".
 */
class LanternRequestViewModel(
    type: String,
    private val tmdbId: Int,
    private val requests: RequestsRepository,
) : ViewModel() {
    private val mediaType = if (type == "tv" || type == RequestMediaType.Series) RequestMediaType.Series else RequestMediaType.Movie
    private val _state = MutableStateFlow(RequestUiState())
    val state: StateFlow<RequestUiState> = _state.asStateFlow()
    private var detail: RequestMediaDetail? = null

    init {
        load()
    }

    fun load() {
        _state.update { it.copy(loading = true, failed = false) }
        viewModelScope.launch {
            when (val result = requests.detail(mediaType, tmdbId)) {
                is ApiResult.Success -> {
                    detail = result.data
                    _state.value = stateOf(result.data)
                }
                else -> _state.update { it.copy(loading = false, failed = true) }
            }
        }
    }

    fun request() {
        val d = detail ?: return
        if (_state.value.stage != RequestStage.REQUESTABLE || _state.value.sending) return
        _state.update { it.copy(sending = true) }
        viewModelScope.launch {
            val result = requests.create(
                CreateMediaRequest(
                    mediaType = mediaType,
                    tmdbId = tmdbId,
                    tvdbId = d.tvdbId,
                    imdbId = d.imdbId,
                    title = d.title,
                    year = d.year,
                    overview = d.overview,
                    posterPath = d.posterPath,
                    backdropPath = d.backdropPath,
                ),
            )
            if (result is ApiResult.Success) {
                _state.update { it.copy(sending = false, stage = RequestStage.PENDING) }
                load()
            } else {
                _state.update { it.copy(sending = false, reason = (result as? ApiResult.Error)?.message?.takeIf { m -> m.isNotBlank() }) }
            }
        }
    }

    companion object {
        fun stateOf(d: RequestMediaDetail): RequestUiState = RequestUiState(
            loading = false,
            title = d.title,
            year = d.year,
            overview = d.overview.ifBlank { null },
            poster = requestPosterUrl(d.posterPath),
            backdrop = requestBackdropUrl(d.backdropPath),
            stage = stageOf(d),
            reason = d.request.reason.ifBlank { null },
            libraryContentId = d.libraryContentId?.takeIf { d.availability == RequestAvailability.Available },
        )

        fun stageOf(d: RequestMediaDetail): RequestStage {
            if (d.availability == RequestAvailability.Available && d.libraryContentId != null && d.request.status == null) return RequestStage.AVAILABLE
            return when (d.request.state ?: d.request.status) {
                RequestUserState.Pending -> RequestStage.PENDING
                RequestUserState.Approved, RequestUserState.Processing, RequestUserState.PartiallyAvailable,
                "queued", "downloading" -> RequestStage.COMING
                RequestUserState.Available, "completed" -> if (d.libraryContentId != null) RequestStage.AVAILABLE else RequestStage.COMING
                null -> if (d.request.requestable) RequestStage.REQUESTABLE else RequestStage.UNAVAILABLE
                else -> if (d.request.requestable) RequestStage.REQUESTABLE else RequestStage.UNAVAILABLE
            }
        }
    }
}
