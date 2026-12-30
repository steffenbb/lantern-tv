package io.github.steffenbb.lanterntv.core.extras

import io.github.steffenbb.lanterntv.api.model.CastPanel
import io.github.steffenbb.lanterntv.api.model.RecapPoint
import io.github.steffenbb.lanterntv.api.model.ScreensaverPicks
import io.github.steffenbb.lanterntv.api.model.Wrapup
import io.github.steffenbb.lanterntv.core.data.AnswerScope
import io.github.steffenbb.lanterntv.core.data.DanishClient
import io.github.steffenbb.lanterntv.core.data.MemoryCache
import io.github.steffenbb.lanterntv.core.data.ProfileScopeTracker
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.net.ClientInfoProvider
import io.github.steffenbb.lanterntv.core.net.LanternApi
import io.github.steffenbb.lanterntv.core.net.LanternResult
import io.github.steffenbb.lanterntv.core.net.map

/**
 * The wave 4 extras for the current profile and language, kept in memory:
 * recaps (AI-written and slow, so asked once per title, season and episode),
 * cast panels, the screensaver's picks and the year's / month's recaps. A
 * profile switch empties it all.
 */
class ExtrasRepository(
    private val api: LanternApi,
    profile: ProfileScopeTracker,
    clientInfo: ClientInfoProvider = DanishClient,
) {
    private val scope = AnswerScope(profile, clientInfo)
    private val recaps = MemoryCache<String, Pair<String, Long>>(60)
    private val noRecap = MemoryCache<String, Long>(60)
    private val casts = MemoryCache<String, Pair<CastPanel, Long>>(20)
    private val points = MemoryCache<String, Pair<RecapPoint, Long>>(40)
    private val screensavers = MemoryCache<String, Pair<ScreensaverPicks, Long>>(4)
    private val wrapups = MemoryCache<String, Pair<Wrapup, Long>>(8)

    init {
        profile.onChange { _, _ -> clear() }
    }

    fun clear() {
        recaps.clear()
        noRecap.clear()
        casts.clear()
        points.clear()
        screensavers.clear()
        wrapups.clear()
    }

    /** Forget cached recap point for [id] (e.g. after watching or marking episodes). */
    fun invalidateRecapPoint(id: String) {
        points.removeIf { it.endsWith("|$id") }
    }

    /** The recap text up to episode [upto] of [season], or null when there is none. */
    suspend fun recap(id: String, season: Int, upto: Int): LanternResult<String?> {
        val owner = scope.current() ?: return LanternResult.Err(ApiFailure.Unauthorized)
        val key = "$owner|$id|$season|$upto"
        val now = System.currentTimeMillis()
        recaps[key]?.let { (text, savedAt) -> if (now - savedAt < RECAP_TTL_MS) return LanternResult.Ok(text) }
        noRecap[key]?.let { savedAt -> if (now - savedAt < NO_RECAP_TTL_MS) return LanternResult.Ok(null) }
        return scope.fetch(owner, { api.recap(id, season, upto).map { it.text?.takeIf(String::isNotBlank) } }) { text ->
            val savedAt = System.currentTimeMillis()
            if (text != null) {
                recaps[key] = text to savedAt
                noRecap.removeIf { it == key }
            } else {
                noRecap[key] = savedAt
            }
        }
    }

    /** A recap already asked for, without asking. */
    fun cachedRecap(id: String, season: Int, upto: Int): String? =
        scope.last?.let { recaps["$it|$id|$season|$upto"]?.first }

    suspend fun recapPoint(id: String, force: Boolean = false): LanternResult<RecapPoint> =
        cached(points, id, force, POINT_TTL_MS) { api.recapPoint(id) }

    suspend fun cast(id: String, episodeId: String?): LanternResult<CastPanel> =
        cached(casts, "$id|${episodeId.orEmpty()}", false, CAST_TTL_MS) { api.castPanel(id, episodeId) }

    suspend fun screensaver(family: Boolean, force: Boolean = false): LanternResult<ScreensaverPicks> =
        cached(screensavers, family.toString(), force, SCREENSAVER_TTL_MS) { api.screensaver(family) }

    suspend fun wrapup(year: Int, month: Int?): LanternResult<Wrapup> =
        cached(wrapups, "$year|${month ?: 0}", false, WRAPUP_TTL_MS) { api.wrapup(year, month) }

    private suspend fun <T> cached(
        cache: MemoryCache<String, Pair<T, Long>>,
        id: String,
        force: Boolean,
        ttlMs: Long,
        load: suspend () -> LanternResult<T>,
    ): LanternResult<T> {
        val owner = scope.current() ?: return LanternResult.Err(ApiFailure.Unauthorized)
        val key = "$owner|$id"
        if (!force) {
            cache[key]?.let { (value, savedAt) ->
                if (System.currentTimeMillis() - savedAt < ttlMs) return LanternResult.Ok(value)
            }
        }
        return scope.fetch(owner, load) { cache[key] = it to System.currentTimeMillis() }
    }

    private companion object {
        const val NO_RECAP_TTL_MS = 5L * 60L * 1000L
        const val POINT_TTL_MS = 2L * 60L * 1000L
        const val SCREENSAVER_TTL_MS = 10L * 60L * 1000L
        const val CAST_TTL_MS = 30L * 60L * 1000L
        const val RECAP_TTL_MS = 60L * 60L * 1000L
        const val WRAPUP_TTL_MS = 60L * 60L * 1000L
    }
}
