package io.github.steffenbb.lanterntv.core.extras

import io.github.steffenbb.lanterntv.api.model.RecapPoint
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime

/** "Hvad skete der sidst?": when it is offered before playing on, and how far it may tell. */
object RecapGate {
    const val PAUSE_DAYS = 14L

    /** Days since [point] was watched, or null when unknown. */
    fun daysSince(point: RecapPoint, now: Instant): Long? {
        val at = point.lastWatched?.let { runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull() } ?: return null
        return Duration.between(at, now).toDays().takeIf { it >= 0 }
    }

    /** Whether to offer the recap before playing [season]'s next episode: after more than [PAUSE_DAYS] days away. */
    fun offerBeforePlay(point: RecapPoint, now: Instant): Boolean =
        point.season != null && point.episode != null && (daysSince(point, now) ?: 0) > PAUSE_DAYS

    /**
     * (season, last episode) the recap may cover: up to the last episode the
     * user watched and never past it; on the title page with [season] chosen,
     * that season up to where they are in it (all of an earlier, finished season).
     */
    fun range(point: RecapPoint, season: Int? = null, watchedInSeason: Int? = null): Pair<Int, Int>? {
        val lastSeason = point.season ?: return null
        val lastEpisode = point.episode ?: return null
        if (season == null || season == lastSeason) return lastSeason to lastEpisode
        if (season > lastSeason) return null
        val upto = watchedInSeason?.takeIf { it > 0 } ?: return null
        return season to upto
    }
}
