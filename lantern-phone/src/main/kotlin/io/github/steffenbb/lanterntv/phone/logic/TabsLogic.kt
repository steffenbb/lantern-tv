package io.github.steffenbb.lanterntv.phone.logic

import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.core.data.BrowseMemory
import io.github.steffenbb.lanterntv.core.ui.PageUiState

/** The Lantern phone's bottom tabs. Search stays in every tab's top bar. */
enum class LanternTab { HOME, MOVIES, SERIES, NEW, MINE }

/**
 * "Nyt og kommende": lantern-tv-api's page "new" (rows `new_episodes`,
 * `upcoming`, `new_seasons`, `people_new`, `new_for_you`, `released`,
 * `requests`), drawn in the server's order. When that page cannot be had,
 * the tab is put together from the home page's rows instead ([parts]).
 */
object NewAndComingLogic {
    /** The page lantern-tv-api builds for the tab. */
    const val PAGE_ID = "new"

    /** Which part of the tab a row belongs to; the fallback shows them in this order. */
    enum class Section { NEW_EPISODES, NEW, RELEASED, NEW_SEASONS, COMING, PEOPLE, FOR_YOU, REQUESTS }

    data class Part(val section: Section, val row: Row)

    /** The row's section from its base kind (or COMING style), or null for rows the tab leaves out. */
    fun sectionOf(row: Row): Section? {
        val kind = BrowseMemory.baseKind(row.kind).lowercase()
        return when {
            kind == "new_episodes" || kind == "episodes" -> Section.NEW_EPISODES
            kind == "people_new" || kind == "people" -> Section.PEOPLE
            kind == "new_for_you" -> Section.FOR_YOU
            kind == "requests" -> Section.REQUESTS
            kind.contains("season") -> Section.NEW_SEASONS
            kind == "coming" || kind == "upcoming" || kind == "calendar" || row.style == Style.COMING -> Section.COMING
            kind == "released" || kind == "just_released" -> Section.RELEASED
            kind == "new" || kind == "added" || kind == "recently_added" || kind == "new_on" -> Section.NEW
            else -> null
        }
    }

    /**
     * The parts of the server's "new" page: every row with cards, in the
     * page's order; a row of a kind this build does not know counts as new.
     */
    fun pageParts(state: PageUiState, hiddenRows: Collection<String> = emptyList()): List<Part> =
        state.rows
            .filter { it.id !in hiddenRows && it.items.isNotEmpty() }
            .map { row -> Part(sectionOf(row) ?: Section.NEW, row) }

    /**
     * The fallback from the home page: one part per matching row with
     * cards, in [Section] order (page order within).
     */
    fun parts(state: PageUiState, hiddenRows: Collection<String> = emptyList()): List<Part> =
        state.rows.asSequence()
            .filter { it.id !in hiddenRows && it.items.isNotEmpty() }
            .mapNotNull { row -> sectionOf(row)?.let { Part(it, row) } }
            .sortedBy { it.section.ordinal }
            .toList()

    /**
     * Whether the tab falls back to the home page's rows: the "new" page
     * failed with nothing to show (not while it is still loading).
     */
    fun useFallback(newPage: PageUiState): Boolean =
        newPage.failure != null && newPage.rows.isEmpty() && !newPage.loading

    /**
     * "Se alle" on a part: the row may be browsed and has more than a
     * screen and a bit (four large cards, six posters) or more on the server.
     */
    fun showSeeAll(row: Row, posters: Boolean): Boolean =
        row.browsable && (row.itemsCursor != null || row.items.size > if (posters) 6 else 4)

    /** A request card's state from its callout: ready ("Klar", "Ready", "Tilgængelig") or still waiting. */
    fun requestReady(callout: String?): Boolean {
        val text = callout?.trim()?.lowercase() ?: return false
        return text == "klar" || text == "ready" || text.startsWith("tilgængelig") || text.startsWith("available")
    }
}

/** Min side: the rows it borrows from the home page. */
object MySideLogic {
    private val listKinds = setOf("watchlist", "mylist", "my_list", "list", "minliste")

    /** "Fortsæt med at se": the home page's CONTINUE row. */
    fun continueRow(state: PageUiState): Row? =
        state.rows.firstOrNull { (it.style == Style.CONTINUE || BrowseMemory.baseKind(it.kind) == "continue") && it.items.isNotEmpty() }

    /** "Min liste" when the home page has it as a row. */
    fun myListRow(state: PageUiState): Row? =
        state.rows.firstOrNull { BrowseMemory.baseKind(it.kind).lowercase() in listKinds && it.items.isNotEmpty() }
}
