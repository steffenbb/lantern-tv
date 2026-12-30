package io.github.steffenbb.lanterntv.core.format

import io.github.steffenbb.lanterntv.api.model.Card
import java.time.LocalDate

/**
 * A card's facts laid out by the app from the card's own fields
 * ([Card.ageRating], [Card.seasons], [Card.newEpisodes], [Card.addedAt],
 * [Card.episodeTitle]), falling back to the server's ready-made [Card.meta]
 * strings where a field is missing (older servers). Nothing here is shown
 * twice: a meta string that says what a field says is left out.
 */
object CardFacts {
    private fun en(lang: String) = lang.startsWith("en")

    private val seasonsText = Regex("""^\d+\s+(sæson|sæsoner|season|seasons)$""", RegexOption.IGNORE_CASE)
    private val ageText = Regex("""^(fra \d+ år|tilladt for alle|all ages|\d+\+|pg-?13|pg|r|g|nc-17|tv-ma|tv-14|tv-pg)$""", RegexOption.IGNORE_CASE)

    /** "4 sæsoner" / "1 sæson"; English "4 seasons". */
    fun seasons(count: Int, lang: String = "da"): String = when {
        en(lang) -> if (count == 1) "1 season" else "$count seasons"
        else -> if (count == 1) "1 sæson" else "$count sæsoner"
    }

    /** "10 afsnit" / "1 afsnit"; English "10 episodes". */
    fun episodes(count: Int, lang: String = "da"): String = when {
        en(lang) -> if (count == 1) "1 episode" else "$count episodes"
        else -> "$count afsnit"
    }

    /** An episode's air date: "3. mar." this year, "3. mar. 2010" before; English "3 Mar", "3 Mar 2010". Null when unreadable. */
    fun airDate(iso: String?, today: LocalDate, lang: String = "da"): String? {
        val date = LanternFormat.parseDate(iso) ?: return null
        val english = en(lang)
        val locale = if (english) java.util.Locale.ENGLISH else java.util.Locale.forLanguageTag("da")
        val month = date.month.getDisplayName(java.time.format.TextStyle.SHORT, locale)
        // Danish keeps the abbreviation's own dot ("mar.", but "maj").
        val base = if (english) "${date.dayOfMonth} ${month.trimEnd('.').replaceFirstChar { it.titlecase(locale) }}" else "${date.dayOfMonth}. ${month.lowercase(locale)}"
        return if (date.year == today.year) base else "$base ${date.year}"
    }

    /** "3 nye afsnit" / "1 nyt afsnit"; English "3 new episodes"; null for none. */
    fun newEpisodes(count: Int?, lang: String = "da"): String? {
        if (count == null || count <= 0) return null
        return when {
            en(lang) -> if (count == 1) "1 new episode" else "$count new episodes"
            else -> if (count == 1) "1 nyt afsnit" else "$count nye afsnit"
        }
    }

    /**
     * The first line's words, without the age box and the match (drawn on
     * their own): year, then "4 sæsoner" for a series that says so, then
     * the server's meta strings that are not the same fact again.
     */
    fun line(card: Card, lang: String = "da", withYear: Boolean = true): List<String> = buildList {
        if (withYear) card.year?.let { add(it.toString()) }
        card.seasons?.takeIf { it > 0 }?.let { add(seasons(it, lang)) }
        card.meta.forEach { m ->
            val text = m.trim()
            val repeat = (card.seasons != null && seasonsText.matches(text)) ||
                (card.ageRating != null && ageText.matches(text)) ||
                (card.newEpisodes != null && text.equals(newEpisodes(card.newEpisodes, lang), ignoreCase = true))
            if (text.isNotEmpty() && !repeat) add(text)
        }
    }.distinct()

    /** The age box's text ("A", "7", "15"), from [Card.ageRating]; null when unknown. */
    fun ageBox(card: Card): String? = LanternFormat.ageBadge(card.ageRating)

    /**
     * "Tilføjet i dag", "Tilføjet i går", "Tilføjet for 3 dage siden", from
     * [Card.addedAt] when it is at most [withinDays] old (a fresh arrival is
     * worth saying; a year-old one is not).
     */
    fun added(card: Card, today: LocalDate, lang: String = "da", withinDays: Int = 14): String? {
        val day = LanternFormat.parseDate(card.addedAt) ?: return null
        val days = -LanternFormat.daysUntil(day, today)
        if (days < 0 || days > withinDays) return null
        val ago = LanternFormat.ago(day, today, lang) ?: return null
        return if (en(lang)) "Added " + ago.replaceFirstChar { it.lowercase() } else "Tilføjet " + ago.replaceFirstChar { it.lowercase() }
    }

    /**
     * Continue watching's line under the title: "S2:E5 · Afsnittets titel"
     * when the card names its episode, then the rest of the meta (time left).
     */
    fun continueLine(card: Card): String {
        val title = card.episodeTitle?.trim()?.takeIf { it.isNotEmpty() && it != card.title }
        if (title == null) return card.meta.joinToString(" · ")
        val code = card.meta.firstOrNull { EpisodeCode.matches(it.trim()) }
        val rest = card.meta.filterNot { it == code || it.trim().equals(title, ignoreCase = true) }
        return (listOfNotNull(code, title) + rest).joinToString(" · ")
    }

    private val EpisodeCode = Regex("""^S\d+:E\d+$""")
}

/** What a person is, from the server's "known for" department. */
object PersonFacts {
    /**
     * "Skuespiller", "Instruktør", "Manuskriptforfatter" (English: Actor,
     * Director, Writer) for TMDB's departments ("Acting", "Directing") and
     * their Danish nouns ("skuespil"); null for a department without a
     * word, so the caller falls back to "Kendt for …".
     */
    fun role(knownFor: String?, lang: String = "da"): String? {
        val key = knownFor?.trim()?.lowercase() ?: return null
        val en = lang.startsWith("en")
        return when (key) {
            "acting", "actor", "skuespil", "skuespiller" -> if (en) "Actor" else "Skuespiller"
            "directing", "director", "instruktion", "instruktør" -> if (en) "Director" else "Instruktør"
            "writing", "writer", "manuskript", "manuskriptforfatter" -> if (en) "Writer" else "Manuskriptforfatter"
            "production", "produktion", "producer" -> if (en) "Producer" else "Producer"
            "camera", "fotografering", "fotograf" -> if (en) "Cinematographer" else "Fotograf"
            "editing", "klipning", "klipper" -> if (en) "Editor" else "Klipper"
            "sound", "lyd", "music", "musik", "komponist" -> if (en) "Composer" else "Komponist"
            "creator", "skaber" -> if (en) "Creator" else "Skaber"
            else -> null
        }
    }
}
