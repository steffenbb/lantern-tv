package io.github.steffenbb.lanterntv.core.data

import io.github.steffenbb.lanterntv.api.model.CreateListRequest
import io.github.steffenbb.lanterntv.api.model.FriendRef
import io.github.steffenbb.lanterntv.api.model.ListItemRequest
import io.github.steffenbb.lanterntv.api.model.RecommendRequest
import io.github.steffenbb.lanterntv.api.model.TrackStatus
import io.github.steffenbb.lanterntv.api.model.TrackingState
import io.github.steffenbb.lanterntv.api.model.TrackingUpdate
import io.github.steffenbb.lanterntv.api.model.UserList
import io.github.steffenbb.lanterntv.api.model.WatchedRequest
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.net.ClientInfoProvider
import io.github.steffenbb.lanterntv.core.net.LanternApi
import io.github.steffenbb.lanterntv.core.net.LanternResult
import io.github.steffenbb.lanterntv.core.net.map
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Tracking as on the website (wave contract §7): watched marks for films,
 * episodes, seasons and whole series, status and score, "Anbefal til en
 * ven", lists and reminders for titles that are coming.
 *
 * Every change that succeeds forgets the title (and its seasons) and makes
 * the pages stale, and is announced on [changed] so an open title page asks
 * again. Calls are refused without a profile, like every other repository.
 */
class TrackingRepository(
    private val api: LanternApi,
    private val titles: TitleRepository,
    private val pages: PageRepository,
    private val why: WhyRepository,
    profile: ProfileScopeTracker,
    clientInfo: ClientInfoProvider = DanishClient,
    private val discovery: DiscoveryRepository? = null,
    private val extras: io.github.steffenbb.lanterntv.core.extras.ExtrasRepository? = null,
) {
    private val scope = AnswerScope(profile, clientInfo)
    private val friendsCache = MemoryCache<String, List<FriendRef>>(2)
    private val _changed = MutableSharedFlow<String>(extraBufferCapacity = 8)

    /** Content ids whose tracking changed (from any screen). */
    val changed: SharedFlow<String> = _changed.asSharedFlow()

    init {
        profile.onChange { _, _ -> friendsCache.clear() }
    }

    /** A film (or the whole series) seen or unseen. */
    suspend fun setWatched(id: String, watched: Boolean): LanternResult<TrackingState> =
        changing(id) { api.watched(id, WatchedRequest(watched = watched)) }

    /** Season [season] of series [id] seen or unseen. */
    suspend fun setSeasonWatched(id: String, season: Int, watched: Boolean): LanternResult<TrackingState> =
        changing(id) { api.watched(id, WatchedRequest(watched = watched, season = season)) }

    /** One episode of series [id] seen or unseen. */
    suspend fun setEpisodeWatched(id: String, season: Int, episode: Int, watched: Boolean): LanternResult<TrackingState> =
        changing(id) { api.watched(id, WatchedRequest(watched = watched, season = season, episode = episode)) }

    suspend fun setStatus(id: String, status: TrackStatus): LanternResult<TrackingState> =
        changing(id) { api.tracking(id, TrackingUpdate(status = status)) }

    /** The score 0–10 in Lantern Track; null clears it. */
    suspend fun setScore(id: String, score: Float?): LanternResult<TrackingState> =
        changing(id) {
            api.tracking(id, if (score == null) TrackingUpdate(clear = setOf("score")) else TrackingUpdate(score = score.coerceIn(0f, 10f)))
        }

    /** "Slet": stop tracking the title. */
    suspend fun stopTracking(id: String): LanternResult<TrackingState> = changing(id) { api.stopTracking(id) }

    /** Follow a title that is coming, for reminders. Answers whether it is followed now. */
    suspend fun follow(id: String, follow: Boolean): LanternResult<Boolean> =
        changing(id) { api.followTitle(id, follow) }.map { it.following }

    suspend fun recommend(id: String, friend: String, message: String?): LanternResult<Unit> {
        scope.current() ?: return LanternResult.Err(ApiFailure.Unauthorized)
        val note = message?.trim()?.take(500)?.ifBlank { null }
        return api.recommend(id, RecommendRequest(friend, note)).map { }
    }

    /** The person's friends on Lantern Track, kept for the profile. */
    suspend fun friends(force: Boolean = false): LanternResult<List<FriendRef>> {
        val owner = scope.current() ?: return LanternResult.Err(ApiFailure.Unauthorized)
        if (!force) friendsCache[owner]?.let { return LanternResult.Ok(it) }
        return scope.fetch(owner, { api.friends().map { it.items } }) { friendsCache[owner] = it }
    }

    /** The person's lists, each saying whether [contentId] is on it. Never cached: they change elsewhere. */
    suspend fun lists(contentId: String?): LanternResult<List<UserList>> {
        scope.current() ?: return LanternResult.Err(ApiFailure.Unauthorized)
        return api.lists(contentId).map { it.items }
    }

    suspend fun setOnList(listId: String, contentId: String, add: Boolean): LanternResult<Unit> =
        changing(contentId) { api.listItem(listId, ListItemRequest(contentId, add)) }.also {
            if (it is LanternResult.Ok) discovery?.invalidateLists()
        }.map { }

    /** A new list, with [contentId] on it when given. */
    suspend fun createList(name: String, contentId: String?): LanternResult<UserList> {
        scope.current() ?: return LanternResult.Err(ApiFailure.Unauthorized)
        val created = api.createList(CreateListRequest(name.trim()))
        if (created !is LanternResult.Ok) return created
        discovery?.invalidateLists()
        if (contentId == null) return created
        return when (val added = setOnList(created.value.id, contentId, add = true)) {
            is LanternResult.Ok -> LanternResult.Ok(created.value.copy(count = created.value.count + 1, contains = true))
            is LanternResult.Err -> added
        }
    }

    private suspend fun <T> changing(id: String, call: suspend () -> LanternResult<T>): LanternResult<T> {
        scope.current() ?: return LanternResult.Err(ApiFailure.Unauthorized)
        val result = call()
        if (result is LanternResult.Ok) {
            titles.invalidate(id)
            why.invalidate(id)
            extras?.invalidateRecapPoint(id)
            pages.invalidate()
            _changed.tryEmit(id)
        }
        return result
    }
}
