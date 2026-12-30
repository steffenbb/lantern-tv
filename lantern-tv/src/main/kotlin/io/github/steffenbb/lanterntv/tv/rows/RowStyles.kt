package io.github.steffenbb.lanterntv.tv.rows

import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style

/**
 * Which composable draws a row. Every [Style] this build knows is drawn as
 * itself; a style it cannot draw (newer server, a style switched off) falls
 * back to [Row.fallbackStyle], then to [Style.POSTER].
 */
object RowStyles {
    /** Styles the TV app draws. All of them today; kept as data so one can be switched off. */
    val supported: Set<Style> = Style.entries.toSet()

    fun resolve(style: Style?, fallback: Style?, drawable: Set<Style> = supported): Style = when {
        style != null && style in drawable -> style
        fallback != null && fallback in drawable -> fallback
        else -> Style.POSTER
    }

    /**
     * A COLLECTION row is one film series (or season) with its [Row.seed];
     * without one (a mix of series, an older server) it is drawn as its
     * fallback, else as posters.
     */
    fun resolve(row: Row, drawable: Set<Style> = supported): Style {
        val style = if (row.style == Style.COLLECTION && row.seed == null) null else row.style
        return resolve(style, row.fallbackStyle?.takeUnless { it == Style.COLLECTION && row.seed == null }, drawable)
    }

    /** Tiles a TV row shows at once (design.md); the "Se alle" tile follows a row longer than this. */
    fun visibleCount(style: Style): Float = when (style) {
        Style.CONTINUE -> 4.5f
        Style.POSTER, Style.BECAUSE, Style.FRIENDS -> 7.5f
        Style.LANDSCAPE, Style.COMING, Style.TRAILERS -> 5.5f
        Style.TOP10 -> 5f
        Style.PEOPLE -> 7f
        Style.HERO, Style.SPOTLIGHT -> 2.7f
        Style.COLLECTION -> 6f
        Style.GRID -> 1f
        Style.MOOD -> Float.MAX_VALUE
        Style.LOGO -> 4.5f
    }

    /** Whether [row] ends with a "Se alle" tile. */
    fun showsSeeAll(row: Row, style: Style = resolve(row)): Boolean {
        if (!row.browsable || style == Style.MOOD || style == Style.LOGO) return false
        if (style == Style.GRID) return true
        return row.items.size > visibleCount(style) || row.itemsCursor != null
    }

    /**
     * Styles that take the whole screen while one of their tiles has focus
     * (a "Fredagsfilm" spotlight, a film series), and are compact tiles otherwise.
     */
    fun expands(style: Style): Boolean = style == Style.SPOTLIGHT || style == Style.HERO || style == Style.COLLECTION

    /** Rows of this kind (style MOOD) are genre tiles that open the catalog. */
    const val GENRES_KIND = "genres"

    /** Whether OK (and Up) on the row's header opens "Se alle". */
    fun headerOpensGrid(row: Row, style: Style = resolve(row)): Boolean =
        row.browsable && row.kind != GENRES_KIND && style !in setOf(Style.MOOD, Style.HERO, Style.SPOTLIGHT, Style.LOGO)

    /**
     * Deferred rows whose cards should load now: those within [ahead] rows
     * after the last row in view that have no cards and are not loading.
     */
    fun deferredToFetch(rows: List<Row>, lastVisibleIndex: Int, inFlight: Set<String>, ahead: Int = 2): List<String> =
        rows.withIndex()
            .filter { (i, row) -> row.deferred && row.items.isEmpty() && i <= lastVisibleIndex + ahead && row.id !in inFlight }
            .map { it.value.id }

    /** Top 10 rows show exactly ten. */
    fun itemsFor(row: Row, style: Style): List<io.github.steffenbb.lanterntv.api.model.Card> = when (style) {
        Style.TOP10 -> row.items.take(10)
        Style.GRID -> row.items.take(5)
        else -> row.items
    }
}

/** The page's hero rotates per app session, not per visit. */
object HeroRotation {
    private val sessionSeed: Int = (System.nanoTime() and 0x7fffffff).toInt()

    fun index(pageId: String, size: Int, seed: Int = sessionSeed): Int {
        if (size <= 1) return 0
        val mixed = (pageId.hashCode() * 31 + seed) and 0x7fffffff
        return mixed % size
    }
}
