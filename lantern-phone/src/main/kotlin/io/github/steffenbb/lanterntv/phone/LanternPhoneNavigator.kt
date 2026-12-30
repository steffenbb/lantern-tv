package io.github.steffenbb.lanterntv.phone

import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import io.github.steffenbb.lanterntv.core.nav.PlayKind

/**
 * Where the Lantern phone screens send the person. The app implements it with
 * its own navigation and player (Watch Party guard, cast hand-off), so this
 * module never touches the forked client's routes.
 */
@Stable
interface LanternPhoneNavigator {
    /**
     * The Lantern title page. [sharedKey] is the tapped tile's shared-element
     * key and [artworkUrl] the image it showed, for the poster → backdrop morph.
     */
    fun openTitle(id: String, sharedKey: String? = null, artworkUrl: String? = null, thumbHash: String? = null)

    /** Plays [id]; a null [resumeSeconds] resumes from the server's progress. */
    fun play(id: String, kind: PlayKind, resumeSeconds: Long? = null)

    /** Plays [intent], with its chosen file and tracks when it has them. */
    fun play(intent: NavIntent.Play) = play(intent.id, intent.kind, intent.resumeSeconds)

    /** "Se alle": [rowId] full screen; [page] is the page it came from. */
    fun openRow(rowId: String, page: String?)

    /** A person's page; [id] is TMDB's person id. */
    fun openPerson(id: String)

    /** The whole catalog of [type] ("movie" or "tv") as a grid, optionally with [genre] chosen. */
    fun openCatalog(type: String, genre: String?) {}

    /**
     * A request ("Ønske") for a title Silo does not have yet: the app's own
     * request page for TMDB [tmdbId] of [type] ("movie" or "tv").
     */
    fun openRequest(type: String, tmdbId: String) {}

    /** A studio's or network's page (by default through [PhoneDiscoveryRouter]). */
    fun openBrand(id: String) {
        PhoneDiscoveryRouter.open(PhoneDiscoveryRouter.Target.Brand(id))
    }

    /** A film series' page (by default through [PhoneDiscoveryRouter]). */
    fun openCollection(id: String) {
        PhoneDiscoveryRouter.open(PhoneDiscoveryRouter.Target.Collection(id))
    }

    /** One of the person's lists (by default through [PhoneDiscoveryRouter]). */
    fun openList(id: String) {
        PhoneDiscoveryRouter.open(PhoneDiscoveryRouter.Target.List(id))
    }

    /** Min liste (by default through [PhoneDiscoveryRouter]). */
    fun openMyList() {
        PhoneDiscoveryRouter.open(PhoneDiscoveryRouter.Target.MyList)
    }

    /** "Mine lister" (by default through [PhoneDiscoveryRouter]). */
    fun openLists() {
        PhoneDiscoveryRouter.open(PhoneDiscoveryRouter.Target.Lists)
    }

    /** "Venner": friends, requests and recommendations (by default through [PhoneDiscoveryRouter]). */
    fun openFriends() {
        PhoneDiscoveryRouter.open(PhoneDiscoveryRouter.Target.Friends)
    }

    /** A friend's page (by default through [PhoneDiscoveryRouter]). */
    fun openFriend(username: String) {
        PhoneDiscoveryRouter.open(PhoneDiscoveryRouter.Target.Friend(username))
    }

    /** "Hele kalenderen": the full calendar (by default through [PhoneDiscoveryRouter]). */
    fun openCalendar() {
        PhoneDiscoveryRouter.open(PhoneDiscoveryRouter.Target.Calendar)
    }

    /** "Dit år" ([month] null) or "Din november" (by default through [PhoneDiscoveryRouter]). */
    fun openWrapup(year: Int, month: Int?) {
        PhoneDiscoveryRouter.open(PhoneDiscoveryRouter.Target.Wrapup(year, month))
    }

    /** Search; with [mood], straight into "Prøv en stemning" with that text. */
    fun openSearch(mood: String? = null)

    /** A trailer (YouTube [key]) in the YouTube app or the browser. */
    fun openTrailer(key: String)

    fun back()
}

/** Sends [intent] to the matching [LanternPhoneNavigator] call. */
fun LanternPhoneNavigator.go(
    intent: NavIntent,
    sharedKey: String? = null,
    artworkUrl: String? = null,
    thumbHash: String? = null,
) = when (intent) {
    is NavIntent.OpenTitle -> openTitle(intent.id, sharedKey, artworkUrl, thumbHash)
    is NavIntent.Play -> play(intent)
    is NavIntent.OpenRow -> openRow(intent.rowId, intent.page)
    is NavIntent.OpenPerson -> openPerson(intent.id)
    is NavIntent.OpenCatalog -> openCatalog(intent.type, intent.genre)
    is NavIntent.OpenRequest -> openRequest(intent.type, intent.tmdbId)
    is NavIntent.OpenBrand -> openBrand(intent.id)
    is NavIntent.OpenCollection -> openCollection(intent.id)
    is NavIntent.OpenList -> openList(intent.id)
    is NavIntent.OpenMood -> openSearch(mood = intent.query)
}

/** Does nothing: previews and screenshot tests. */
object NoOpNavigator : LanternPhoneNavigator {
    override fun openTitle(id: String, sharedKey: String?, artworkUrl: String?, thumbHash: String?) = Unit
    override fun play(id: String, kind: PlayKind, resumeSeconds: Long?) = Unit
    override fun openRow(rowId: String, page: String?) = Unit
    override fun openPerson(id: String) = Unit
    override fun openSearch(mood: String?) = Unit
    override fun openTrailer(key: String) = Unit
    override fun back() = Unit
}

val LocalLanternNavigator = staticCompositionLocalOf<LanternPhoneNavigator> { NoOpNavigator }

/**
 * Where the discovery pages (brand, film series, a list, "Mine lister") open
 * when the app's navigator does not override [LanternPhoneNavigator.openBrand]
 * and the like: the app registers [navigate] with its routes (the phone
 * discovery glue does, next to its destinations). Nothing happens before.
 */
object PhoneDiscoveryRouter {
    sealed interface Target {
        data class Brand(val id: String) : Target
        data class Collection(val id: String) : Target
        data class List(val id: String) : Target
        data object Lists : Target
        data object Calendar : Target
        data object Friends : Target
        data class Friend(val username: String) : Target
        data class Wrapup(val year: Int, val month: Int?) : Target
        /** Min liste: the catalog filtered to the list, newest added first. */
        data object MyList : Target
        /** A person's page from outside the Lantern screens (the remote's cast sheet while casting). */
        data class Person(val id: String) : Target
    }

    @Volatile var navigate: ((Target) -> Unit)? = null

    fun open(target: Target) {
        navigate?.invoke(target)
    }
}
