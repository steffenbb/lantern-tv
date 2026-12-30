package io.github.steffenbb.lanterntv.core.ratings

import io.github.steffenbb.lanterntv.api.model.ExternalRating
import io.github.steffenbb.lanterntv.api.model.Ratings
import io.github.steffenbb.lanterntv.core.format.LanternFormat

/**
 * A title's ratings as the apps draw them (docs/lantern/ratings.md): Rotten
 * Tomatoes' critics and audience, IMDb, TMDB and Trakt, from Silo by way of
 * lantern-tv-api. Pure, so phone and TV say the same and tests can check it.
 */
object TitleRatings {
    /** What a chip shows; the colour and glyph follow [kind]. */
    enum class Kind { RT_FRESH, RT_ROTTEN, AUDIENCE_UPRIGHT, AUDIENCE_SPILLED, IMDB, TMDB, TRAKT }

    data class Badge(val kind: Kind, val value: String, val votes: Int? = null)

    /** Rotten Tomatoes: 60 % and up is fresh (critics) or upright (audience). */
    const val FRESH = 60

    /** Most chips a phone-width title page shows on one line. */
    const val PHONE_LIMIT = 4

    private fun percent(value: Int, lang: String) = if (lang.startsWith("en")) "$value%" else "$value %"

    private fun critics(value: Int) = if (value >= FRESH) Kind.RT_FRESH else Kind.RT_ROTTEN

    private fun audience(value: Int) = if (value >= FRESH) Kind.AUDIENCE_UPRIGHT else Kind.AUDIENCE_SPILLED

    /**
     * A title page's chips, in order: from [external] (the page's full list)
     * when it has any, else from the card's short [rating]. Unknown sources
     * are left out; TMDB only when there is no IMDb (they say much the same).
     */
    fun badges(rating: Ratings?, external: List<ExternalRating> = emptyList(), lang: String = "da"): List<Badge> {
        val found = mutableListOf<Badge>()
        if (external.isNotEmpty()) {
            for (r in external) {
                val badge = when (r.source) {
                    "rt_critics" -> r.value.toInt().let {
                        Badge(if (r.state == "rotten") Kind.RT_ROTTEN else if (r.state == "fresh") Kind.RT_FRESH else critics(it), percent(it, lang), r.votes)
                    }
                    "rt_audience" -> r.value.toInt().let {
                        Badge(if (r.state == "spilled") Kind.AUDIENCE_SPILLED else if (r.state == "upright") Kind.AUDIENCE_UPRIGHT else audience(it), percent(it, lang), r.votes)
                    }
                    "imdb" -> Badge(Kind.IMDB, LanternFormat.score(r.value, lang).orEmpty(), r.votes)
                    "tmdb" -> Badge(Kind.TMDB, LanternFormat.score(r.value, lang).orEmpty(), r.votes)
                    "trakt" -> Badge(Kind.TRAKT, percent(r.value.toInt(), lang), r.votes)
                    else -> null
                }
                if (badge != null && found.none { it.kind.source == badge.kind.source }) found += badge
            }
        } else if (rating != null) {
            rating.rtCritics?.let { found += Badge(critics(it), percent(it, lang)) }
            rating.rtAudience?.let { found += Badge(audience(it), percent(it, lang)) }
            rating.imdb?.let { found += Badge(Kind.IMDB, LanternFormat.score(it, lang).orEmpty()) }
            rating.tmdb?.let { found += Badge(Kind.TMDB, LanternFormat.score(it, lang).orEmpty()) }
            rating.trakt?.let { found += Badge(Kind.TRAKT, percent(it, lang)) }
        }
        if (found.any { it.kind == Kind.IMDB }) found.removeAll { it.kind == Kind.TMDB }
        return found
    }

    private val Kind.source: String
        get() = when (this) {
            Kind.RT_FRESH, Kind.RT_ROTTEN -> "rt_critics"
            Kind.AUDIENCE_UPRIGHT, Kind.AUDIENCE_SPILLED -> "rt_audience"
            Kind.IMDB -> "imdb"
            Kind.TMDB -> "tmdb"
            Kind.TRAKT -> "trakt"
        }

    /**
     * The two marks a card shows beside its facts (TV detail area): Rotten
     * Tomatoes' critics (else audience) and IMDb (else TMDB), drawn as
     * [RatingChips] rather than emoji.
     */
    fun short(rating: Ratings?, lang: String = "da"): List<Badge> {
        val all = badges(rating, lang = lang)
        return listOfNotNull(
            all.firstOrNull { it.kind == Kind.RT_FRESH || it.kind == Kind.RT_ROTTEN }
                ?: all.firstOrNull { it.kind == Kind.AUDIENCE_UPRIGHT || it.kind == Kind.AUDIENCE_SPILLED },
            all.firstOrNull { it.kind == Kind.IMDB } ?: all.firstOrNull { it.kind == Kind.TMDB },
        )
    }

    /**
     * The short text for a meta line (TV detail area, long-press info):
     * Rotten Tomatoes' critics (else audience) and IMDb (else TMDB),
     * "🍅 92 % · IMDb 7,8". Empty when the card has none.
     */
    fun metaParts(rating: Ratings?, lang: String = "da"): List<String> {
        rating ?: return emptyList()
        return listOfNotNull(
            rating.rtCritics?.let { "🍅 " + percent(it, lang) }
                ?: rating.rtAudience?.let { "🍿 " + percent(it, lang) },
            rating.imdb?.let { "IMDb " + LanternFormat.score(it, lang) }
                ?: rating.tmdb?.let { "TMDB " + LanternFormat.score(it, lang) },
        )
    }
}
