package io.github.steffenbb.lanterntv.phone.logic

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.core.format.LanternFormat
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** A row style's tile on the phone: size and how many tiles show at once (design.md, "Row styles"). */
data class PhoneTileSpec(val width: Dp, val height: Dp, val visible: Float)

object PhoneRowLogic {
    /** Phone tile sizes per style. HERO, SPOTLIGHT, COLLECTION, MOOD and GRID fill the width. */
    fun tile(style: Style): PhoneTileSpec = when (style) {
        Style.CONTINUE -> PhoneTileSpec(240.dp, 135.dp, 1.6f)
        Style.POSTER, Style.BECAUSE, Style.FRIENDS -> PhoneTileSpec(112.dp, 168.dp, 3.2f)
        Style.LANDSCAPE, Style.COMING, Style.TRAILERS -> PhoneTileSpec(200.dp, 113.dp, 1.9f)
        Style.TOP10 -> PhoneTileSpec(96.dp, 144.dp, 2.6f)
        Style.PEOPLE -> PhoneTileSpec(88.dp, 88.dp, 3.6f)
        Style.HERO, Style.SPOTLIGHT, Style.COLLECTION, Style.GRID -> PhoneTileSpec(0.dp, 0.dp, 1f)
        Style.MOOD -> PhoneTileSpec(0.dp, 0.dp, 0f)
        Style.LOGO -> PhoneTileSpec(144.dp, 81.dp, 2.4f)
    }

    /**
     * The style a row is drawn in. Every style has a phone drawing, so this
     * is the row's own style, except a row that cannot be drawn in it: a
     * TOP10 without ten cards, a COLLECTION without enough posters. Those use
     * [Row.fallbackStyle], then POSTER.
     */
    fun style(row: Row): Style {
        val ok = when (row.style) {
            Style.TOP10 -> row.items.size >= 10
            // One film series with its seed; "Næste film i dine filmserier" mixes series and has none.
            Style.COLLECTION -> row.items.size >= 3 && row.seed != null
            Style.HERO -> row.items.isNotEmpty()
            else -> true
        }
        if (ok) return row.style
        return row.fallbackStyle.takeIf { it != row.style && it != Style.TOP10 && it != Style.COLLECTION } ?: Style.POSTER
    }

    /** The cards a style draws: exactly ten for TOP10, six for GRID (five and "Se alle" when there is more). */
    fun items(row: Row, style: Style = style(row)): List<Card> = when (style) {
        Style.TOP10 -> row.items.take(10)
        Style.GRID -> if (row.items.size > 6 || row.itemsCursor != null) row.items.take(5) else row.items.take(6)
        Style.COLLECTION -> row.items.take(5)
        else -> row.items
    }

    /**
     * Whether a row ends with a "Se alle" tile: it may be browsed, and it has
     * more than fits on screen (or more on the server).
     */
    fun showSeeAll(row: Row, style: Style = style(row)): Boolean {
        if (!row.browsable) return false
        if (row.itemsCursor != null) return style != Style.MOOD && style != Style.LOGO
        return when (style) {
            Style.HERO, Style.MOOD, Style.TOP10, Style.LOGO -> false
            Style.GRID -> row.items.size > 6
            Style.COLLECTION -> row.items.size > 5
            Style.SPOTLIGHT -> row.items.size > 1
            else -> row.items.size > kotlin.math.ceil(tile(style).visible).toInt()
        }
    }

    /** Whether tapping the row title opens the grid. */
    fun headerOpensGrid(row: Row): Boolean = row.browsable && row.style != Style.LOGO

    /** "Se alle" grid columns: 3 on phones, 4 from 600 dp. */
    fun gridColumns(widthDp: Int): Int = if (widthDp >= 600) 4 else 3

    /** The next page loads two grid rows before the end. */
    fun shouldLoadMore(lastVisibleIndex: Int, itemCount: Int, columns: Int): Boolean =
        itemCount > 0 && lastVisibleIndex >= itemCount - 1 - columns * 2

    /** The hero moves on by itself only when not calm, not touched, and there is somewhere to go. */
    fun heroAutoAdvances(calm: Boolean, pageCount: Int, interacting: Boolean): Boolean =
        !calm && pageCount > 1 && !interacting

    const val HERO_ADVANCE_MS = 7_000L

    /** A hero page whose trailer previews stays this long before the next page. */
    const val HERO_PREVIEW_ADVANCE_MS = 45_000L

    /** How long the hero waits on the current page: longer while its trailer can preview. */
    fun heroAdvanceMs(previews: Boolean): Long = if (previews) HERO_PREVIEW_ADVANCE_MS else HERO_ADVANCE_MS
}

/** The Film/Serier genres row: genre tiles that open the catalog, and its "Alle film" entry. */
object GenreRowLogic {
    const val KIND = "genres"

    /** A row of genre tiles: kind "genres", or every card opens the catalog. */
    fun isGenreRow(row: Row): Boolean =
        row.kind == KIND || (row.items.isNotEmpty() && row.items.all { it.action is io.github.steffenbb.lanterntv.api.model.Action.OpenCatalog })

    /** The "Alle film" / "Alle serier" card: it opens the catalog without a genre. */
    fun allCard(row: Row): Card? = row.items.firstOrNull { (it.action as? io.github.steffenbb.lanterntv.api.model.Action.OpenCatalog)?.genre == null && it.action is io.github.steffenbb.lanterntv.api.model.Action.OpenCatalog }

    fun genreCards(row: Row): List<Card> = row.items.filter { it !== allCard(row) }

    /** A count carried in a card's meta ("1204", "1.204 titler"), or null. */
    fun count(card: Card): Int? = card.meta.firstNotNullOfOrNull { meta ->
        Regex("^\\s*([0-9][0-9.\u00a0 ]*)").find(meta)?.groupValues?.get(1)?.filter(Char::isDigit)?.toIntOrNull()
    }

    /**
     * The genres row built on the phone from `GET /v1/catalog/{type}/genres`,
     * for a Film/Serier page that has none: "Alle film" first, then a tile per genre.
     */
    fun fromGenres(type: String, genres: List<io.github.steffenbb.lanterntv.api.model.Genre>, title: String, allTitle: String, total: Int?): Row = Row(
        id = "$type.$KIND:local",
        kind = KIND,
        style = io.github.steffenbb.lanterntv.api.model.Style.MOOD,
        title = title,
        browsable = false,
        items = listOf(
            Card(
                id = "catalog:$type",
                kind = io.github.steffenbb.lanterntv.api.model.CardKind.MOOD,
                title = allTitle,
                meta = listOfNotNull(total?.toString()),
                action = io.github.steffenbb.lanterntv.api.model.Action.OpenCatalog(type, null),
            ),
        ) + genres.map { genre ->
            Card(
                id = "genre:$type:${genre.name}",
                kind = io.github.steffenbb.lanterntv.api.model.CardKind.MOOD,
                title = genre.name,
                meta = listOf(genre.count.toString()),
                artwork = io.github.steffenbb.lanterntv.api.model.Artwork(backdrop = genre.backdrop, color = genre.color),
                action = io.github.steffenbb.lanterntv.api.model.Action.OpenCatalog(type, genre.name),
            )
        },
    )

    /**
     * [rows] with a genres row: the server's when it sends one, else [local]
     * placed after the first row (Continue or Top 10 stay first).
     */
    fun withGenres(rows: List<Row>, local: Row?): List<Row> {
        if (local == null || rows.any(::isGenreRow)) return rows
        val at = if (rows.isEmpty()) 0 else 1
        return rows.take(at) + local + rows.drop(at)
    }

    /** [row]'s "Alle film" card showing [total] when the server sent no count. */
    fun withTotal(row: Row, total: Int?): Row {
        val all = allCard(row) ?: return row
        if (total == null || count(all) != null) return row
        return row.copy(items = row.items.map { if (it === all) it.copy(meta = listOf(total.toString())) else it })
    }
}

/** A COMING card's date: the first ISO date in its meta ("2027-01-03"). */
object ComingDate {
    private val iso = Regex("""\d{4}-\d{2}-\d{2}""")

    /** The card's day: [Card.date] (ISO 8601, in [zone]), else an ISO date in its meta (older servers). */
    fun of(card: Card, zone: ZoneId = ZoneId.systemDefault()): LocalDate? =
        LanternFormat.parseDate(card.date, zone) ?: card.meta.firstNotNullOfOrNull { meta ->
            iso.find(meta)?.value?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        }

    /** "Fre 3. jan" (da) / "Fri 3 Jan" (en). */
    fun chip(date: LocalDate, lang: String = "da"): String = LanternFormat.shortDate(date, lang)

    /** A date chip that says "I dag" / "I morgen" / "I går" when it can, else [chip]. */
    fun dayChip(date: LocalDate, today: LocalDate, lang: String = "da"): String = LanternFormat.dayLabel(date, today, lang)

    /** Days from [today] to [date]: negative when out already. */
    fun daysUntil(date: LocalDate, today: LocalDate): Long = LanternFormat.daysUntil(date, today)

    /** The meta lines a COMING tile shows besides the date. */
    fun otherMeta(card: Card): List<String> = card.meta.filterNot { iso.containsMatchIn(it) }

    internal val isoFormat: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
}

/** What "Afspil" on a hero or spotlight card does. */
object CardPlay {
    /**
     * The card's own play action; a movie plays itself (resuming from the
     * server's progress); anything else (a series without a known next
     * episode) opens its title page.
     */
    fun intent(card: Card): io.github.steffenbb.lanterntv.core.nav.NavIntent = io.github.steffenbb.lanterntv.core.nav.ActionRouter.request(card.id) ?: when (val action = card.action) {
        is io.github.steffenbb.lanterntv.api.model.Action.Play -> io.github.steffenbb.lanterntv.core.nav.ActionRouter.route(card)
        else -> when (card.kind) {
            io.github.steffenbb.lanterntv.api.model.CardKind.MOVIE, io.github.steffenbb.lanterntv.api.model.CardKind.EPISODE -> io.github.steffenbb.lanterntv.core.nav.NavIntent.Play(
                card.id,
                io.github.steffenbb.lanterntv.core.nav.ActionRouter.playKind(card.kind, card.id),
                null,
            )
            else -> io.github.steffenbb.lanterntv.core.nav.NavIntent.OpenTitle((action as? io.github.steffenbb.lanterntv.api.model.Action.OpenDetail)?.id?.ifBlank { null } ?: card.id)
        }
    }

    /** "Fortsæt" rather than "Afspil": the card was started. */
    fun resumes(card: Card): Boolean = (card.progress ?: 0f) > 0f && (card.progress ?: 0f) < 0.97f
}
