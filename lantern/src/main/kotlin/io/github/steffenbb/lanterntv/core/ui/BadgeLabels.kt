package io.github.steffenbb.lanterntv.core.ui

import androidx.annotation.StringRes
import io.github.steffenbb.lanterntv.core.R

/**
 * Card badges as drawn. The server sends codes ("4k", "watched",
 * "new_episode" …); known codes get a label, an accent for the urgent ones,
 * and an order; codes that only steer layout ("watchlist", "next", "current")
 * are not drawn as chips. Unknown codes that read as words are shown as sent.
 */
object BadgeLabels {
    /** A badge ready to draw: a string resource or literal [text]. */
    data class Shown(@StringRes val res: Int?, val text: String?, val accent: Boolean)

    private val hiddenCodes = setOf("watchlist", "next", "current", "request")

    /** Fixed labels that need no translation. */
    private val literal = mapOf("4k" to "4K", "hdr" to "HDR", "dolby_vision" to "Dolby Vision", "atmos" to "Atmos")

    @StringRes
    private fun res(code: String): Int? = when (code) {
        "watched" -> R.string.hyg_w_badge_watched
        "new_episode" -> R.string.hyg_w_badge_new_episode
        "new_season" -> R.string.hyg_w_badge_new_season
        "danish_audio", "da_audio" -> R.string.hyg_w_badge_danish_audio
        "last_chance", "leaving" -> R.string.hyg_w_badge_last_chance
        else -> null
    }

    private val accentCodes = setOf("new_episode", "new_season", "last_chance", "leaving")

    private val qualityCodes = setOf("4k", "hdr", "dolby_vision")

    /** The picture's quality as one chip: "4K HDR" rather than "4K" and "HDR" side by side. */
    fun quality(codes: Collection<String>): String? {
        val lower = codes.map { it.trim().lowercase() }.toSet()
        val uhd = "4k" in lower
        val hdr = "hdr" in lower || "dolby_vision" in lower
        return when {
            uhd && hdr -> "4K HDR"
            uhd -> "4K"
            "dolby_vision" in lower -> "Dolby Vision"
            hdr -> "HDR"
            else -> null
        }
    }

    /** [badges] with the quality codes folded into one (at the first one's place). */
    private fun foldQuality(badges: List<String>): List<String> {
        val label = quality(badges) ?: return badges
        var placed = false
        return badges.mapNotNull { badge ->
            if (badge.trim().lowercase() !in qualityCodes) {
                badge
            } else if (!placed) {
                placed = true
                label
            } else {
                null
            }
        }
    }

    /** Urgent first (last chance, new episode), then the rest as sent; at most [max]. */
    fun shown(badges: List<String>, max: Int = 2): List<Shown> =
        foldQuality(badges).asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && it.lowercase() !in hiddenCodes }
            .distinctBy { it.lowercase() }
            .sortedBy { if (it.lowercase() in accentCodes) 0 else 1 }
            .mapNotNull { badge ->
                val code = badge.lowercase()
                val accent = code in accentCodes
                res(code)?.let { Shown(it, null, accent) }
                    ?: literal[code]?.let { Shown(null, it, accent) }
                    // An unknown snake_case code is not for people; a word or phrase is.
                    ?: badge.takeUnless { it.contains('_') }?.let { Shown(null, it, accent) }
            }
            .take(max)
            .toList()
}
