package io.github.steffenbb.lanterntv.core.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Episode
import io.github.steffenbb.lanterntv.api.model.FriendRef
import io.github.steffenbb.lanterntv.api.model.SeasonEpisodes
import io.github.steffenbb.lanterntv.api.model.TitleDetail
import io.github.steffenbb.lanterntv.api.model.TrackStatus
import io.github.steffenbb.lanterntv.api.model.TrackingState
import io.github.steffenbb.lanterntv.api.model.UserList
import io.github.steffenbb.lanterntv.core.data.FeedbackRepository
import io.github.steffenbb.lanterntv.core.data.LanternPreferences
import io.github.steffenbb.lanterntv.core.data.ImpressionReporter
import io.github.steffenbb.lanterntv.core.data.PlaybackChoice
import io.github.steffenbb.lanterntv.core.data.PlaybackChoices
import io.github.steffenbb.lanterntv.core.data.TitleRepository
import io.github.steffenbb.lanterntv.core.data.TrackingRepository
import io.github.steffenbb.lanterntv.core.nav.ActionRouter
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.net.LanternResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class TitleUiState(
    val contentId: String,
    val detail: TitleDetail? = null,
    val loading: Boolean = true,
    val failure: ApiFailure? = null,
    /** The season tab shown, for series. */
    val selectedSeason: Int? = null,
    val episodes: SeasonEpisodes? = null,
    val episodesLoading: Boolean = false,
    val episodesFailure: ApiFailure? = null,
    /** Min liste, as the person last set it (shown before the server confirms). */
    val inWatchlist: Boolean = false,
    /** The person's own rating 0–10, as last set. */
    val myRating: Float? = null,
    /** Hidden with "Ikke for mig" (the page offers "Fortryd"). */
    val notForMe: Boolean = false,
    /** What "Afspil"/"Fortsæt" plays, with the "Lyd og undertekster" choice; null when Silo cannot play it. */
    val play: NavIntent.Play? = null,
    /** The version and tracks chosen for this title (remembered per title). */
    val choice: PlaybackChoice? = null,
    /** The person's tracking (status, score, progress), as last set. */
    val tracking: TrackingState? = null,
    /** Followed for reminders (titles that are coming). */
    val following: Boolean = false,
    /** Spoiler protection is on (the setting). */
    val spoilerProtection: Boolean = true,
    /** Episodes the person asked to see despite spoiler protection. */
    val revealed: Set<String> = emptySet(),
    /** A watched mark, status or list change is on its way. */
    val trackingBusy: Boolean = false,
) {
    /** "Fortsæt" rather than "Afspil". */
    val canResume: Boolean get() = (play?.resumeSeconds ?: 0) > 0

    /** Whether a film (or a whole series) counts as seen. */
    val watched: Boolean get() = tracking?.status == TrackStatus.COMPLETED ||
        (detail?.card?.kind == CardKind.MOVIE && (tracking?.progress ?: 0) >= 1)

    /** Whether [episode]'s still and plot stay hidden. */
    fun hides(episode: Episode): Boolean =
        spoilerProtection && episode.id !in revealed && TitleMedia.isSpoiler(episode, episodes?.episodes.orEmpty())
}

/** One-off news for the title page's snackbar. */
sealed interface TitleEvent {
    /** A tracking change failed and was rolled back. */
    data class Failed(val failure: ApiFailure) : TitleEvent
    data class Recommended(val friend: String) : TitleEvent
    data class ListChanged(val list: String, val added: Boolean) : TitleEvent
    data class Watched(val watched: Boolean) : TitleEvent
}

/** The title page. */
class LanternTitleViewModel(
    val contentId: String,
    private val titles: TitleRepository,
    private val feedback: FeedbackRepository,
    private val impressions: ImpressionReporter,
    private val tracking: TrackingRepository? = null,
    private val choices: PlaybackChoices? = null,
    private val preferences: LanternPreferences? = null,
    private val live: io.github.steffenbb.lanterntv.core.data.LiveRefresh? = null,
    private val userItemState: org.siloserver.silo.repository.port.UserItemStatePort? = null,
) : ViewModel() {

    /** What this page started playing, until the player is left. */
    private var playing: String? = null

    private val _state = MutableStateFlow(
        TitleUiState(contentId, choice = choices?.choice(contentId), spoilerProtection = preferences?.spoilerProtection?.value ?: true),
    )
    private var loadJob: Job? = null
    private var seasonJob: Job? = null
    private val _events = MutableSharedFlow<TitleEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<TitleEvent> = _events.asSharedFlow()

    val state: StateFlow<TitleUiState> = combine(_state, feedback.hidden) { state, hidden ->
        val detail = state.detail
        val notForMe = state.notForMe || contentId in hidden
        if (detail == null || detail.moreLikeThis.none { it.id in hidden }) {
            state.copy(notForMe = notForMe)
        } else {
            state.copy(detail = detail.copy(moreLikeThis = detail.moreLikeThis.filterNot { it.id in hidden }), notForMe = notForMe)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, _state.value)

    init {
        load(force = false)
        preferences?.let { prefs ->
            viewModelScope.launch { prefs.spoilerProtection.collect { on -> _state.update { it.copy(spoilerProtection = on) } } }
        }
        tracking?.let { repo ->
            // Marked elsewhere (a tile's panel, another page): ask again.
            viewModelScope.launch { repo.changed.collect { id -> if (id == contentId && !_state.value.trackingBusy) refresh() } }
        }
    }

    fun retry() = load(force = true)

    /**
     * After playback returns (or a watched state changed): progress and what
     * plays next have moved, so the title and every season are asked again.
     */
    fun refresh() {
        titles.invalidateSeasons(contentId)
        playing?.let { id ->
            playing = null
            reportPlayerExit(id)
        }
        load(force = true)
    }

    /**
     * A Play button on this page started [intent]: pages fetch again after
     * playback ([io.github.steffenbb.lanterntv.core.data.LiveRefresh.playbackStarted]), and
     * the next [refresh] (back from the player) reports where it stopped.
     */
    fun playbackStarted(intent: NavIntent.Play) {
        playing = intent.id
        live?.playbackStarted(intent.id)
    }

    /**
     * The player was left: where [id] stopped, from the forked app's own
     * record of the last position it sampled, goes to lantern-tv-api
     * ([io.github.steffenbb.lanterntv.core.data.LiveRefresh.playbackEnded]), which drops a
     * finished title from the rows at once.
     */
    private fun reportPlayerExit(id: String) {
        val refresh = live ?: return
        viewModelScope.launch {
            val local = runCatching { userItemState?.localPlaybackProgress(id, includeSent = true) }
                .onFailure { io.github.steffenbb.lanterntv.core.log.HygLog.w("LanternTitle", "No local position for $id", it) }
                .getOrNull()
            refresh.playbackEnded(id, local?.positionSeconds?.toLong(), local?.durationSeconds?.toLong())
        }
    }

    /**
     * Shows season [number]. A tab already shown is left alone unless [force]
     * is set; [force] also skips the season cache (progress moved).
     */
    fun selectSeason(number: Int, force: Boolean = false) {
        val current = _state.value
        if (!force && current.selectedSeason == number && current.episodes?.number == number && current.episodesFailure == null) return
        _state.update {
            it.copy(
                selectedSeason = number,
                // Another season's episodes never show under this tab.
                episodes = it.episodes?.takeIf { e -> e.number == number },
                episodesLoading = true,
                episodesFailure = null,
            )
        }
        seasonJob?.cancel()
        seasonJob = viewModelScope.launch {
            when (val result = titles.season(contentId, number, force)) {
                is LanternResult.Ok -> _state.update { it.copy(episodes = result.value, episodesLoading = false) }
                is LanternResult.Err -> _state.update { it.copy(episodesLoading = false, episodesFailure = result.failure) }
            }
        }
    }

    fun toggleWatchlist() {
        val add = !_state.value.inWatchlist
        _state.update { it.copy(inWatchlist = add) }
        val sent = feedback.watchlist(contentId, add)
        viewModelScope.launch {
            val res = sent.await()
            if (res is LanternResult.Err) {
                _state.update { it.copy(inWatchlist = !add) }
                _events.tryEmit(TitleEvent.Failed(res.failure))
            }
        }
    }

    /** "Bedøm": 1–10, or 0 to clear. */
    fun rate(value: Float) {
        val before = _state.value.myRating
        _state.update { it.copy(myRating = value.takeIf { v -> v > 0f }) }
        val sent = feedback.rate(contentId, value)
        viewModelScope.launch {
            val res = sent.await()
            if (res is LanternResult.Err) {
                _state.update { it.copy(myRating = before) }
                _events.tryEmit(TitleEvent.Failed(res.failure))
            }
        }
    }

    fun seen() {
        val sent = feedback.seen(contentId)
        viewModelScope.launch {
            val res = sent.await()
            if (res is LanternResult.Err) _events.tryEmit(TitleEvent.Failed(res.failure))
        }
    }

    // --- "Lyd og undertekster" ---

    /** The person's choice of version and tracks; remembered for this title. Null goes back to automatic. */
    fun choose(choice: PlaybackChoice?) {
        val kept = choice?.takeUnless { it.isEmpty }
        choices?.remember(contentId, kept)
        _state.update { s ->
            s.copy(choice = kept, play = s.detail?.let { TitleMedia.play(ActionRouter.play(it), it, kept) } ?: s.play)
        }
    }

    // --- tracking ---

    /** "Markér som set" / "Markér som ikke set": the film, or the whole series. */
    fun setWatched(watched: Boolean) = track(
        optimistic = { s ->
            val now = s.tracking ?: TrackingState()
            s.copy(
                tracking = now.copy(
                    tracked = true,
                    status = if (watched) TrackStatus.COMPLETED else now.status?.takeUnless { it == TrackStatus.COMPLETED },
                    progress = if (watched) now.progressTotal ?: 1 else 0,
                ),
            )
        },
        event = TitleEvent.Watched(watched),
    ) { it.setWatched(contentId, watched) }

    /** A whole season seen or unseen; its episodes flip at once. */
    fun setSeasonWatched(season: Int, watched: Boolean) = track(
        optimistic = { s ->
            val episodes = s.episodes?.takeIf { it.number == season }
            s.copy(episodes = episodes?.copy(episodes = episodes.episodes.map { it.copy(watched = watched, progress = if (watched) 1f else null) }) ?: s.episodes)
        },
        event = TitleEvent.Watched(watched),
    ) { it.setSeasonWatched(contentId, season, watched) }

    /** One episode seen or unseen; it flips at once. */
    fun setEpisodeWatched(episode: Episode, watched: Boolean) {
        val season = _state.value.episodes?.takeIf { e -> e.episodes.any { it.id == episode.id } }?.number ?: return
        track(
            optimistic = { s ->
                s.copy(episodes = s.episodes?.copy(episodes = s.episodes.episodes.map { if (it.id == episode.id) it.copy(watched = watched, progress = if (watched) 1f else null) else it }))
            },
            event = TitleEvent.Watched(watched),
        ) { it.setEpisodeWatched(contentId, season, episode.number, watched) }
    }

    fun setStatus(status: TrackStatus) = track(
        optimistic = { s -> s.copy(tracking = (s.tracking ?: TrackingState()).copy(tracked = true, status = status)) },
    ) { it.setStatus(contentId, status) }

    /** "Følg": reminders for a title that is coming. */
    fun toggleFollow() {
        val repo = tracking ?: return
        val want = !_state.value.following
        _state.update { it.copy(following = want) }
        viewModelScope.launch {
            when (val result = repo.follow(contentId, want)) {
                is LanternResult.Ok -> _state.update { it.copy(following = result.value) }
                is LanternResult.Err -> {
                    _state.update { it.copy(following = !want) }
                    _events.tryEmit(TitleEvent.Failed(result.failure))
                }
            }
        }
    }

    /** Episodes shown despite spoiler protection. */
    fun reveal(episode: Episode) = _state.update { it.copy(revealed = it.revealed + episode.id) }

    fun setSpoilerProtection(on: Boolean) {
        preferences?.setSpoilerProtection(on)
        _state.update { it.copy(spoilerProtection = on) }
    }

    /** "Anbefal til en ven". */
    fun recommend(friend: FriendRef, message: String?) {
        val repo = tracking ?: return
        viewModelScope.launch {
            when (val result = repo.recommend(contentId, friend.username, message)) {
                is LanternResult.Ok -> _events.tryEmit(TitleEvent.Recommended(friend.name))
                is LanternResult.Err -> _events.tryEmit(TitleEvent.Failed(result.failure))
            }
        }
    }

    suspend fun friends(): LanternResult<List<FriendRef>> =
        tracking?.friends() ?: LanternResult.Err(ApiFailure.NotFound("no_tracking"))

    suspend fun lists(): LanternResult<List<UserList>> =
        tracking?.lists(contentId) ?: LanternResult.Err(ApiFailure.NotFound("no_tracking"))

    /** "Tilføj til liste": on [list] or off it; answers whether it worked. */
    suspend fun setOnList(list: UserList, add: Boolean): Boolean {
        val repo = tracking ?: return false
        return when (val result = repo.setOnList(list.id, contentId, add)) {
            is LanternResult.Ok -> {
                _events.tryEmit(TitleEvent.ListChanged(list.name, add))
                true
            }
            is LanternResult.Err -> {
                _events.tryEmit(TitleEvent.Failed(result.failure))
                false
            }
        }
    }

    suspend fun createList(name: String): UserList? {
        val repo = tracking ?: return null
        return when (val result = repo.createList(name, contentId)) {
            is LanternResult.Ok -> result.value.also { _events.tryEmit(TitleEvent.ListChanged(it.name, true)) }
            is LanternResult.Err -> null.also { _events.tryEmit(TitleEvent.Failed(result.failure)) }
        }
    }

    /** "Fjern fra Fortsæt med at se". */
    fun removeFromContinue() {
        feedback.removeFromContinue(contentId)
    }

    /**
     * Shows [optimistic] at once, sends [call], then asks for the title
     * again (progress, what plays next and the rows have moved). A failure
     * puts the state back and says so.
     */
    private fun track(
        optimistic: (TitleUiState) -> TitleUiState,
        event: TitleEvent? = null,
        call: suspend (TrackingRepository) -> LanternResult<TrackingState>,
    ) {
        val repo = tracking ?: return
        val before = _state.value
        _state.update { optimistic(it).copy(trackingBusy = true) }
        viewModelScope.launch {
            when (val result = call(repo)) {
                is LanternResult.Ok -> {
                    _state.update { s ->
                        val updatedDetail = s.detail?.copy(tracking = result.value)
                        s.copy(detail = updatedDetail, tracking = result.value, trackingBusy = false)
                    }
                    event?.let { _events.tryEmit(it) }
                    load(force = true)
                }
                is LanternResult.Err -> {
                    _state.update { it.copy(tracking = before.tracking, episodes = before.episodes, trackingBusy = false) }
                    _events.tryEmit(TitleEvent.Failed(result.failure))
                }
            }
        }
    }

    fun notForMe() {
        feedback.notForMe(contentId)
    }

    fun undoNotForMe() {
        _state.update { it.copy(notForMe = false) }
        feedback.undoNotForMe(contentId)
    }

    fun notNow() {
        feedback.notNow(contentId)
    }

    /** "Mere som denne" and other cards on the page. */
    fun open(card: Card, rowId: String? = MORE_LIKE_THIS_ROW): NavIntent {
        impressions.opened(rowId, card.id)
        return ActionRouter.route(card)
    }

    fun onVisible(ids: Collection<String>) = impressions.visible(MORE_LIKE_THIS_ROW, ids)

    private fun load(force: Boolean) {
        val cached = titles.cached(contentId)
        _state.update { it.copy(loading = it.detail == null && cached == null, failure = null) }
        if (cached != null && !force) {
            show(cached, fresh = false)
            return
        }
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            when (val result = titles.title(contentId, force)) {
                is LanternResult.Ok -> show(result.value, fresh = force)
                is LanternResult.Err -> _state.update { it.copy(loading = false, failure = result.failure) }
            }
        }
    }

    /** [fresh]: the title was just asked again, so the open season is asked again too. */
    private fun show(loaded: TitleDetail, fresh: Boolean) {
        val detail = loaded.copy(moreLikeThis = loaded.moreLikeThis.distinctCards())
        _state.update {
            it.copy(
                detail = detail,
                loading = false,
                failure = null,
                inWatchlist = detail.inWatchlist,
                myRating = detail.mine?.score ?: detail.card.rating?.mine?.toFloat(),
                notForMe = detail.notForMe,
                play = TitleMedia.play(ActionRouter.play(detail), detail, it.choice),
                tracking = detail.tracking ?: it.tracking.takeIf { _ -> it.detail?.card?.id == detail.card.id },
                following = detail.following,
            )
        }
        val season = _state.value.selectedSeason?.takeIf { n -> detail.seasons.any { it.number == n } } ?: defaultSeason(detail)
        if (season != null) selectSeason(season, force = fresh)
    }

    companion object {
        const val MORE_LIKE_THIS_ROW = "more_like_this"

        /**
         * The season of the episode that plays next (the "S2:E5" on the card), else the first regular season.
         */
        fun defaultSeason(detail: TitleDetail): Int? {
            if (detail.seasons.isEmpty()) return null
            val numbers = detail.seasons.map { it.number }
            playSeason(detail)?.takeIf { it in numbers }?.let { return it }
            return numbers.filter { it > 0 }.minOrNull() ?: numbers.first()
        }

        private val episodeCode = Regex("""\bS(\d{1,3})\s*:?\s*E\d{1,4}\b""", RegexOption.IGNORE_CASE)

        /** The season number of what "Afspil"/"Fortsæt" plays, when known. */
        fun playSeason(detail: TitleDetail): Int? =
            detail.card.meta.firstNotNullOfOrNull { episodeCode.find(it)?.groupValues?.get(1)?.toIntOrNull() }
    }
}
