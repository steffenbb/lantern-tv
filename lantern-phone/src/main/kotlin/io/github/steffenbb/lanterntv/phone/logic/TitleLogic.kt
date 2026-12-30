package io.github.steffenbb.lanterntv.phone.logic

import io.github.steffenbb.lanterntv.api.model.mergedById
import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.Artwork
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.api.model.TitleDetail
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

object TitleLogic {
    private val episodeCode = Regex("""S\d+:E\d+""")

    /** "S2:E5" for "Fortsæt S2:E5", from the card's meta. */
    fun resumeCode(detail: TitleDetail): String? = detail.card.meta.firstNotNullOfOrNull { episodeCode.find(it)?.value }

    /** "Fordi du så Borgen" and the like: the card's callout. */
    fun reasonLine(detail: TitleDetail): String? = detail.card.callout?.takeIf { it.isNotBlank() }

    /** Medvirkende as a PEOPLE row (photos, character under the name); null without cast. */
    fun castRow(detail: TitleDetail, max: Int = 15): Row? {
        // One tile a person: a repeated id would crash the row (its keys)
        val people = detail.cast.mergedById().take(max)
        if (people.isEmpty()) return null
        return Row(
            id = "cast",
            kind = "cast",
            style = Style.PEOPLE,
            title = "",
            items = people.mapIndexed { index, person ->
                Card(
                    id = person.id ?: "person-$index-${person.name}",
                    kind = CardKind.PERSON,
                    title = person.name,
                    artwork = Artwork(poster = person.photo),
                    meta = listOfNotNull(person.character?.takeIf { it.isNotBlank() }),
                    action = person.id?.let { Action.OpenPerson(it) } ?: Action.OpenDetail(""),
                )
            },
            browsable = false,
        )
    }

    /** An episode's air date: "1. mar. 2024" / "1 Mar 2024"; null when missing or unreadable. */
    fun airDate(iso: String?, lang: String = "da"): String? {
        val date = iso?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        val en = lang.startsWith("en")
        val pattern = if (en) "d MMM yyyy" else "d. MMM yyyy"
        return date.format(DateTimeFormatter.ofPattern(pattern, if (en) Locale.ENGLISH else Locale.forLanguageTag("da")))
    }

    /** Lantern Track's status in words; unknown statuses pass through. */
    fun friendStatus(status: String?, lang: String = "da"): String? {
        val value = status?.trim()?.ifEmpty { null } ?: return null
        val en = lang.startsWith("en")
        return when (value.lowercase()) {
            "completed" -> if (en) "Watched it" else "Har set den"
            "in progress", "watching" -> if (en) "Watching" else "Ser den nu"
            "planning" -> if (en) "Wants to watch" else "Vil se den"
            "paused" -> if (en) "Paused" else "Holder pause"
            "dropped" -> if (en) "Stopped" else "Stoppede"
            else -> value
        }
    }

    /** A person id the forked client opens: the digits of "person-tmdb-123" or "123". */
    fun personNumber(id: String): Long? = id.toLongOrNull() ?: Regex("""(\d+)$""").find(id)?.value?.toLongOrNull()
}
