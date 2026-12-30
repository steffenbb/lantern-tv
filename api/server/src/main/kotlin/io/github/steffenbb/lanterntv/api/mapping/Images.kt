package io.github.steffenbb.lanterntv.api.mapping

/**
 * TMDB image sizes for the device that asked. Lantern Track's posters come as
 * w500 and backdrops as w1280; a TMDB link's size segment is swapped, any
 * other link (Silo's signed links) is passed on untouched.
 */
object Images {
    private val tmdb = Regex("""^(https?://image\.tmdb\.org/t/p/)[^/]+(/.+)$""")

    fun resize(url: String?, size: String): String? {
        if (url.isNullOrBlank()) return null
        val match = tmdb.matchEntire(url) ?: return url
        return match.groupValues[1] + size + match.groupValues[2]
    }

    /** Posters: w342 on TV and phones, w500 on tablets. */
    fun posterSize(family: String) = if (family == "tablet") "w500" else "w342"

    /** Backdrops on cards and rows. */
    const val CARD_BACKDROP = "w780"

    /** Small backdrops: the TV's landscape tiles are 142 dp wide (about 284 px). */
    const val SMALL_BACKDROP = "w300"

    /**
     * A row card's backdrop for [style]: landscape, coming and trailer tiles
     * are small on the TV (w300); the phone's are 200 dp (over 500 px), and
     * continue and spotlight tiles are wide everywhere (w780).
     */
    fun rowBackdropSize(style: io.github.steffenbb.lanterntv.api.model.Style?, family: String): String = when (style) {
        io.github.steffenbb.lanterntv.api.model.Style.LANDSCAPE, io.github.steffenbb.lanterntv.api.model.Style.COMING, io.github.steffenbb.lanterntv.api.model.Style.TRAILERS ->
            if (family == "tv") SMALL_BACKDROP else CARD_BACKDROP
        else -> CARD_BACKDROP
    }

    /** Backdrops filling the screen: the hero, the TV's ambient background. */
    fun heroBackdropSize(family: String) = if (family == "mobile") "w780" else "w1280"

    const val AMBIENT = "w1280"
}

/** Small facts under a title, in Danish or English. */
object Texts {
    /** What a row card's plot may hold: enough for the TV's detail area (two to three lines). */
    const val SHORT_PLOT = 150
    private val SENTENCE_END = Regex("""[.!?](?=\s)""")

    /**
     * [text] cut to at most [most] characters: at the end of a sentence that
     * fits when there is one past half way, else at a word, with "…".
     */
    fun short(text: String?, most: Int = SHORT_PLOT): String? {
        val t = text?.trim()?.ifBlank { null } ?: return null
        if (t.length <= most) return t
        val head = t.take(most)
        val sentence = SENTENCE_END.findAll(head).lastOrNull()?.range?.last
        if (sentence != null && sentence >= most / 2) return head.take(sentence + 1)
        val word = head.lastIndexOf(' ').takeIf { it > most / 2 } ?: most
        return head.take(word).trimEnd(',', ';', ':', '–', '-', ' ') + "…"
    }

    fun duration(minutes: Int, lang: String): String {
        val h = minutes / 60
        val m = minutes % 60
        val hourUnit = if (lang == "en") "h" else "t"
        return when {
            h == 0 -> "$m min"
            m == 0 -> "$h $hourUnit"
            else -> "$h $hourUnit $m min"
        }
    }

    fun left(minutes: Int, lang: String): String =
        duration(minutes.coerceAtLeast(1), lang) + if (lang == "en") " left" else " tilbage"

    fun episode(season: Int?, episode: Int?): String? = when {
        season != null && episode != null -> "S$season:E$episode"
        episode != null -> "E$episode"
        else -> null
    }
}
