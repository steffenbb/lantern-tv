package io.github.steffenbb.lanterntv.tv

import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import io.github.steffenbb.lanterntv.core.nav.PlayKind

/**
 * Where the Lantern TV screens send the person. The TV app implements it
 * with its own routes and player, so this module never sees them.
 */
@Stable
interface LanternTvNavigator {
    /** The Lantern title page. */
    fun openTitle(contentId: String)

    /** Starts playback through the app's player (and its Watch Party guard). Null resume: where it was left. */
    fun play(contentId: String, kind: PlayKind, resumeSeconds: Long?)

    /** Plays [intent] with its chosen file and tracks ("Lyd og undertekster") when it has them. */
    fun play(intent: NavIntent.Play) = play(intent.id, intent.kind, intent.resumeSeconds)

    /** The app's settings (Indstillinger). */
    fun openSettings() {}

    /** The app's profile picker (Skift profil). */
    fun switchProfile() {}

    /** "Se alle": a row full screen; [page] is the page it came from. */
    fun openRow(rowId: String, page: String?)

    /** A person's page; [personId] is TMDB's person id. */
    fun openPerson(personId: String)

    /** The whole catalog of [type] ("movie" or "tv") as a grid, optionally with [genre] chosen. */
    fun openCatalog(type: String, genre: String?)

    /** Min liste: the catalog grids filtered to the list. */
    fun openMyList(type: String = "movie") = openCatalog(type, null)

    fun openSearch()

    /**
     * A request ("Ønske") for a title Silo does not have yet: the app's own
     * request page for TMDB [tmdbId] of [type] ("movie" or "tv").
     */
    fun openRequest(type: String, tmdbId: String) {}

    /** A studio's or network's page (when the app has one). */
    fun openBrand(id: String) {}

    /** A film series' page (when the app has one). */
    fun openCollection(id: String) {}

    /** One of the person's lists (when the app has one). */
    fun openList(id: String) {}

    /** "Mine lister": the person's custom and smart lists. */
    fun openLists() {}

    /** "Hele kalenderen": the full calendar, from Nyt og kommende's "Denne uge". */
    fun openCalendar() {}

    /** "Venner": friends hub, incoming recommendations, requests, and shared picks. */
    fun openFriends() {}

    /** "Dit år" ([month] null) or "Din november": the recap slides (when the app has them). */
    fun openWrapup(year: Int, month: Int?) {}

    /** Leaves a full-screen Lantern route. */
    fun back()

    /** Runs [intent] with the calls above. */
    fun go(intent: NavIntent) {
        when (intent) {
            is NavIntent.OpenTitle -> openTitle(intent.id)
            is NavIntent.Play -> play(intent)
            is NavIntent.OpenRow -> openRow(intent.rowId, intent.page)
            is NavIntent.OpenPerson -> openPerson(intent.id)
            is NavIntent.OpenCatalog -> openCatalog(intent.type, intent.genre)
            is NavIntent.OpenRequest -> openRequest(intent.type, intent.tmdbId)
            is NavIntent.OpenBrand -> openBrand(intent.id)
            is NavIntent.OpenCollection -> openCollection(intent.id)
            is NavIntent.OpenList -> openList(intent.id)
            is NavIntent.OpenMood -> openSearch()
        }
    }

    /** Does nothing: previews and snapshot tests. */
    object None : LanternTvNavigator {
        override fun openTitle(contentId: String) = Unit
        override fun play(contentId: String, kind: PlayKind, resumeSeconds: Long?) = Unit
        override fun openRow(rowId: String, page: String?) = Unit
        override fun openPerson(personId: String) = Unit
        override fun openCatalog(type: String, genre: String?) = Unit
        override fun openSearch() = Unit
        override fun back() = Unit
    }
}

/** The navigator for the Lantern screens below. */
val LocalLanternTvNavigator = staticCompositionLocalOf<LanternTvNavigator> { LanternTvNavigator.None }
