package io.github.steffenbb.lanterntv.core.ui

import androidx.compose.runtime.Immutable
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.core.data.SearchMode
import io.github.steffenbb.lanterntv.core.data.SearchRepository
import io.github.steffenbb.lanterntv.core.data.SearchRequest
import io.github.steffenbb.lanterntv.core.net.LanternResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared in-session discovery intent unifying "Vælg mellem 3", "Overrask mig",
 * and "Lignende det du lige kiggede på" (SessionPivot):
 * - Remembers cards rejected in this session so pickers never re-deal them.
 * - Tracks an optional `< 100 min` quick runtime preference for PickThree.
 * - Remembers dismissed SessionPivot seeds so dismissed mood rows stay gone.
 */
@Immutable
data class SessionIntentState(
    val rejectedIds: Set<String> = emptySet(),
    val shortRuntimeOnly: Boolean = false,
    val dismissedPivotSeeds: Set<String> = emptySet(),
)

class SessionIntent(profile: io.github.steffenbb.lanterntv.core.data.ProfileScopeTracker? = null) {
    private val _state = MutableStateFlow(SessionIntentState())
    val state: StateFlow<SessionIntentState> = _state.asStateFlow()

    init {
        profile?.onChange { _, _ -> reset() }
    }

    fun reject(ids: Collection<String>) {
        if (ids.isEmpty()) return
        _state.value = _state.value.copy(rejectedIds = _state.value.rejectedIds + ids)
    }

    fun reject(id: String) {
        if (id.isBlank()) return
        _state.value = _state.value.copy(rejectedIds = _state.value.rejectedIds + id)
    }

    fun resetRejected() {
        if (_state.value.rejectedIds.isEmpty()) return
        _state.value = _state.value.copy(rejectedIds = emptySet())
    }

    fun isRejected(id: String): Boolean = id in _state.value.rejectedIds

    fun setShortRuntimeOnly(shortOnly: Boolean) {
        _state.value = _state.value.copy(shortRuntimeOnly = shortOnly)
    }

    fun dismissPivotSeed(seedId: String) {
        if (seedId.isBlank()) return
        _state.value = _state.value.copy(dismissedPivotSeeds = _state.value.dismissedPivotSeeds + seedId)
    }

    fun isPivotSeedDismissed(seedId: String): Boolean = seedId in _state.value.dismissedPivotSeeds

    fun reset() {
        _state.value = SessionIntentState()
    }
}

/** One slot in the "Vælg mellem 3" anti-paralysis quick picker. */
enum class PickThreeSlot { SAFE, FRESH, WILDCARD }

@Immutable
data class PickThreeItem(
    val slot: PickThreeSlot,
    val card: Card,
)

/**
 * Picks 3 deliberately distinct unwatched candidates from the current page rows
 * (zero extra server round-trip):
 * - [PickThreeSlot.SAFE]: highest match score (comfort zone)
 * - [PickThreeSlot.FRESH]: strong match from a newer/different card not yet seen in this round
 * - [PickThreeSlot.WILDCARD]: high critic rating or unexpected genre outside the safe pick
 */
object PickThreeSelector {
    private val HOURS_MINUTES_RE = Regex("""\b(\d+)\s*(?:timer|time|[th])(?:\s*(\d+)\s*(?:min|m)?\b|\b)""", RegexOption.IGNORE_CASE)
    private val MINUTES_RE = Regex("""\b(\d+)\s*(?:min|m)\b""", RegexOption.IGNORE_CASE)

    /** Best-effort parse of formatted runtime from [Card.meta] (e.g. "1 t 52 min", "94 min"). */
    internal fun parseRuntimeMinutes(meta: List<String>): Int? {
        for (entry in meta) {
            HOURS_MINUTES_RE.find(entry)?.let { m ->
                val hours = m.groupValues[1].toIntOrNull() ?: 0
                val mins = m.groupValues.getOrNull(2)?.toIntOrNull() ?: 0
                val total = hours * 60 + mins
                if (total in 20..600) return total
            }
            MINUTES_RE.find(entry)?.let { m ->
                val mins = m.groupValues[1].toIntOrNull()
                if (mins != null && mins in 20..600) return mins
            }
        }
        return null
    }

    fun pick(
        rows: List<Row>,
        excludeIds: Set<String> = emptySet(),
        maxRuntimeMinutes: Int? = null,
    ): List<PickThreeItem> {
        val basePool = rows
            .filter { it.style != Style.CONTINUE && it.style != Style.PEOPLE && it.style != Style.MOOD && it.style != Style.LOGO }
            .flatMap { it.items }
            .filter { it.kind == CardKind.MOVIE || it.kind == CardKind.SERIES }
            .filter { it.id !in excludeIds && !it.id.startsWith("request-") }
            .distinctBy { it.id }
        val pool = if (maxRuntimeMinutes != null) {
            basePool.filter { card ->
                val mins = parseRuntimeMinutes(card.meta)
                mins != null && mins <= maxRuntimeMinutes
            }
        } else {
            basePool
        }
        if (pool.isEmpty()) return emptyList()

        val safe = pool.maxByOrNull { (it.match ?: 0) * 10 + ((it.rating?.imdb ?: it.rating?.tmdb ?: 0f) * 10).toInt() }
            ?: pool.first()
        val remaining1 = pool.filterNot { it.id == safe.id }
        val fresh = remaining1
            .sortedByDescending { card ->
                val yearBonus = (card.year ?: 2000).coerceIn(1980, 2030) - 2000
                (card.match ?: 50) + yearBonus
            }
            .firstOrNull { it.year != safe.year || it.kind != safe.kind }
            ?: remaining1.firstOrNull()

        val used = setOfNotNull(safe.id, fresh?.id)
        val remaining2 = pool.filterNot { it.id in used }
        val safeMeta = safe.meta.toSet()
        val wildcard = remaining2
            .sortedByDescending { card ->
                val critic = (card.rating?.rtCritics ?: ((card.rating?.imdb ?: card.rating?.tmdb ?: 0f) * 10).toInt())
                val diffBonus = if (card.meta.none { it in safeMeta }) 25 else 0
                critic + diffBonus
            }
            .firstOrNull()

        return buildList {
            add(PickThreeItem(PickThreeSlot.SAFE, safe))
            fresh?.let { add(PickThreeItem(PickThreeSlot.FRESH, it)) }
            wildcard?.let { add(PickThreeItem(PickThreeSlot.WILDCARD, it)) }
        }
    }
}

/**
 * In-session realtime pivot (Netflix 2025 style): remembers the last title the
 * user looked at closely (opened its detail page or lingered 10s+ without
 * playing) and fetches a small "Lignende det du lige kiggede på" row via
 * `GET /v1/mood?q=som <title>` to float near the top of Home on return.
 * Respects [SessionIntent] rejected ids, dismissed seeds, and a 45-minute TTL decay.
 */
@Immutable
data class SessionPivotState(
    val seedId: String? = null,
    val seedTitle: String? = null,
    val items: List<Card> = emptyList(),
    val loading: Boolean = false,
    val createdAtMs: Long = 0L,
)

class SessionPivot(
    private val search: SearchRepository,
    private val intent: SessionIntent = SessionIntent(),
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val profile: io.github.steffenbb.lanterntv.core.data.ProfileScopeTracker? = null,
) {
    private val _state = MutableStateFlow(SessionPivotState())
    val state: StateFlow<SessionPivotState> = _state.asStateFlow()

    @Volatile
    private var lastPlayedId: String? = null

    init {
        profile?.onChange { _, _ -> clear() }
    }

    fun notePlayed(contentId: String) {
        lastPlayedId = contentId
        if (_state.value.seedId == contentId) {
            _state.value = SessionPivotState()
        }
    }

    /** Dismiss the active pivot row so it won't re-appear for the same seed this session. */
    fun dismissCurrent() {
        _state.value.seedId?.let(intent::dismissPivotSeed)
        _state.value = SessionPivotState()
    }

    /** Drop the pivot row once its 45-minute session TTL expires. */
    fun expireIfStale() {
        val current = _state.value
        if (current.seedId != null && current.createdAtMs > 0L && clockMs() - current.createdAtMs > TTL_MS) {
            _state.value = SessionPivotState()
        }
    }

    /** Record interest in [card] (e.g. opened detail page without pressing play). */
    suspend fun noteViewed(card: Card) {
        expireIfStale()
        if (card.kind != CardKind.MOVIE && card.kind != CardKind.SERIES) return
        if (card.id.startsWith("request-") || card.id == lastPlayedId) return
        if (intent.isPivotSeedDismissed(card.id)) return
        if (_state.value.seedId == card.id && _state.value.items.isNotEmpty()) return
        val startProfile = profile?.key?.value
        val now = clockMs()
        _state.value = SessionPivotState(seedId = card.id, seedTitle = card.title, loading = true, createdAtMs = now)
        val result = search.search(SearchRequest("som ${card.title}", SearchMode.MOOD))
        if (profile != null && profile.key.value != startProfile) return
        val rejected = intent.state.value.rejectedIds
        val items = (result as? LanternResult.Ok)?.value?.items
            .orEmpty()
            .filterNot { it.id == card.id || it.id in rejected }
            .distinctBy { it.id }
            .take(12)
        if (_state.value.seedId == card.id) {
            _state.value = if (items.size >= 3) {
                SessionPivotState(seedId = card.id, seedTitle = card.title, items = items, loading = false, createdAtMs = now)
            } else {
                SessionPivotState()
            }
        }
    }

    fun clear() {
        lastPlayedId = null
        _state.value = SessionPivotState()
    }

    companion object {
        const val ROW_ID = "session_pivot"
        const val ROW_KIND = "session_pivot"
        const val TTL_MS = 45L * 60L * 1000L
    }
}
