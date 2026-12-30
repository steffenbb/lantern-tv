package org.siloserver.silo.tv.ui.navigation

// Lantern glue (kept out of the upstream files): the Lantern TV routes, and
// the navigator the Lantern screens use to reach the app's own routes and
// player. TvAppNavigation provides [LocalLanternOuterNav] and calls
// [lanternTvDestinations]; everything else lives here.

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import io.github.steffenbb.lanterntv.core.nav.PlayKind
import io.github.steffenbb.lanterntv.tv.LanternTvNavigator
import io.github.steffenbb.lanterntv.tv.LocalLanternTvNavigator
import io.github.steffenbb.lanterntv.tv.browse.LanternTvBrowseScreen
import io.github.steffenbb.lanterntv.tv.browse.LanternTvCatalogScreen
import io.github.steffenbb.lanterntv.tv.person.LanternTvPersonScreen
import io.github.steffenbb.lanterntv.tv.calm.LocalLanternMotion
import io.github.steffenbb.lanterntv.tv.calm.rememberLanternMotionPolicy
import io.github.steffenbb.lanterntv.tv.title.LanternTvTitleScreen
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import org.siloserver.silo.tv.ui.components.LocalTvCardPlay
import org.siloserver.silo.tv.ui.screens.watchparty.TvWatchPartyPlayGuard
import org.siloserver.silo.tv.ui.screens.watchparty.TvWatchPartyPlayGuardDialog
import org.siloserver.silo.tv.ui.screens.watchparty.rememberTvWatchPartyPlayGuard
import org.siloserver.silo.tv.ui.components.TvCardPlay
import kotlinx.coroutines.launch
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/** The app's root NavController, for Lantern screens drawn inside the shell. */
internal val LocalLanternOuterNav = staticCompositionLocalOf<NavHostController?> { null }

/** Lantern's root routes. */
internal object LanternTvRoutes {
    const val ARG_CONTENT_ID = "contentId"
    const val ARG_ROW_ID = "rowId"
    const val ARG_PAGE = "page"
    const val ARG_TYPE = "type"
    const val ARG_GENRE = "genre"
    const val ARG_MY_LIST = "mylist"
    const val ARG_PERSON = "personId"
    const val ARG_TMDB = "tmdbId"
    const val TITLE = "lantern_title/{$ARG_CONTENT_ID}"
    const val ROW = "lantern_row/{$ARG_ROW_ID}?$ARG_PAGE={$ARG_PAGE}"
    const val CATALOG = "lantern_catalog/{$ARG_TYPE}?$ARG_GENRE={$ARG_GENRE}&$ARG_MY_LIST={$ARG_MY_LIST}"
    const val PERSON = "lantern_person/{$ARG_PERSON}"
    const val REQUEST = "lantern_request/{$ARG_TYPE}/{$ARG_TMDB}"
    const val ARG_ID = "id"
    const val BRAND = "lantern_brand/{$ARG_ID}"
    const val COLLECTION = "lantern_collection/{$ARG_ID}"
    const val LIST = "lantern_list/{$ARG_ID}"
    const val LISTS = "lantern_lists"
    const val CALENDAR = "lantern_calendar"
    const val FRIENDS = "lantern_friends"

    fun brand(id: String) = "lantern_brand/${id.encode()}"
    fun collection(id: String) = "lantern_collection/${id.encode()}"
    fun list(id: String) = "lantern_list/${id.encode()}"

    /** The app's own settings, without its classic shell around them. */
    const val SETTINGS = "lantern_settings"

    fun catalog(type: String, genre: String?, myList: Boolean = false) = buildString {
        append("lantern_catalog/${type.encode()}")
        val query = listOfNotNull(genre?.let { "$ARG_GENRE=${it.encode()}" }, "$ARG_MY_LIST=$myList".takeIf { myList })
        if (query.isNotEmpty()) append("?" + query.joinToString("&"))
    }

    fun person(personId: String) = "lantern_person/${personId.encode()}"

    fun request(mediaType: String, tmdbId: Int) = "lantern_request/${mediaType.encode()}/$tmdbId"

    fun title(contentId: String) = "lantern_title/${contentId.encode()}"

    fun row(rowId: String, page: String?) =
        "lantern_row/${rowId.encode()}" + (page?.let { "?$ARG_PAGE=${it.encode()}" } ?: "")

    private fun String.encode(): String = URLEncoder.encode(this, StandardCharsets.UTF_8.name()).replace("+", "%20")
}

/**
 * Lantern's navigation over the app's: titles and "Se alle" are Lantern
 * routes; playback goes through [TvCardPlay] (the Watch Party guard and
 * resume from server progress included), or, with a version or track chosen
 * in "Lyd og undertekster", straight into the player route with them (as
 * the forked title page starts it). Settings and the profile picker are the
 * app's own; nothing else leads into the forked client's screens.
 */
internal class AppLanternTvNavigator(
    private val nav: NavHostController,
    private val cardPlay: TvCardPlay?,
    private val guard: TvWatchPartyPlayGuard? = null,
    private val liveRefresh: io.github.steffenbb.lanterntv.core.data.LiveRefresh? = null,
) : LanternTvNavigator {
    override fun openBrand(id: String) {
        nav.navigate(LanternTvRoutes.brand(id)) { launchSingleTop = true }
    }

    override fun openCollection(id: String) {
        nav.navigate(LanternTvRoutes.collection(id)) { launchSingleTop = true }
    }

    override fun openList(id: String) {
        nav.navigate(LanternTvRoutes.list(id)) { launchSingleTop = true }
    }

    override fun openLists() {
        nav.navigate(LanternTvRoutes.LISTS) { launchSingleTop = true }
    }

    override fun openCalendar() {
        nav.navigate(LanternTvRoutes.CALENDAR) { launchSingleTop = true }
    }

    override fun openFriends() {
        nav.navigate(LanternTvRoutes.FRIENDS) { launchSingleTop = true }
    }

    override fun openWrapup(year: Int, month: Int?) {
        nav.navigate(LanternTvExtrasRoutes.wrapup(year, month)) { launchSingleTop = true }
    }

    override fun openTitle(contentId: String) {
        nav.navigate(LanternTvRoutes.title(contentId)) { launchSingleTop = true }
    }

    override fun play(contentId: String, kind: PlayKind, resumeSeconds: Long?) {
        // Pages fetch again when they show after playback (progress, finished titles),
        // and report where it stopped (LiveRefresh.returnedFromPlayer).
        liveRefresh?.playbackStarted(contentId)
        // Null resumes from the server's progress, as a card's Play key does; 0 starts over.
        cardPlay?.play(contentId, kind.itemType, resumeSeconds?.takeIf { it >= 0 }?.toDouble(), null)
    }

    override fun play(intent: NavIntent.Play) {
        if (!intent.chosen) return play(intent.id, intent.kind, intent.resumeSeconds)
        liveRefresh?.playbackStarted(intent.id)
        val start = {
            nav.navigate(
                tvPlayDestinationFor(
                    itemType = intent.kind.itemType,
                    contentId = intent.id,
                    fileId = intent.fileId,
                    resumePositionSeconds = intent.resumeSeconds?.takeIf { it >= 0 }?.toDouble(),
                    audioTrackIndex = intent.audioIndex,
                    audioPickedThisSession = intent.audioIndex != null,
                    subtitleSelection = explicitTvSubtitleLaunchSelection(intent.subtitleIndex),
                    versionChosen = intent.fileId != null,
                ),
            ) { launchSingleTop = true }
        }
        guard?.requestPlay(start) ?: start()
    }

    override fun openSettings() {
        nav.navigate(LanternTvRoutes.SETTINGS) { launchSingleTop = true }
    }

    override fun switchProfile() = switchTvProfile(nav)

    override fun openRow(rowId: String, page: String?) {
        nav.navigate(LanternTvRoutes.row(rowId, page)) { launchSingleTop = true }
    }

    override fun openPerson(personId: String) {
        // TMDB's person id, for lantern-tv-api's person page.
        nav.navigate(LanternTvRoutes.person(personId)) { launchSingleTop = true }
    }

    override fun openCatalog(type: String, genre: String?) {
        nav.navigate(LanternTvRoutes.catalog(type, genre)) { launchSingleTop = true }
    }

    override fun openMyList(type: String) {
        nav.navigate(LanternTvRoutes.catalog(type, null, myList = true)) { launchSingleTop = true }
    }

    override fun openSearch() {
        org.siloserver.silo.tv.cast.LanternTvRemoteShell.show(io.github.steffenbb.lanterntv.tv.common.RailDestination.Search)
        if (!nav.popBackStack(TvRoute.Main.route, inclusive = false)) {
            nav.navigate(TvRoute.Main.route) { launchSingleTop = true }
        }
    }

    override fun openRequest(type: String, tmdbId: String) {
        // The forked client's request page names series "series", not lantern-tv-api's "tv".
        val id = tmdbId.toIntOrNull() ?: return
        val mediaType = if (type == "tv") org.siloserver.silo.model.request.RequestMediaType.Series
        else org.siloserver.silo.model.request.RequestMediaType.Movie
        nav.navigate(LanternTvRoutes.request(mediaType, id)) { launchSingleTop = true }
    }

    override fun back() {
        nav.popBackStack()
    }
}

/** Provides the Lantern navigator and motion policy to [content]. */
@Composable
internal fun ProvideLanternTv(content: @Composable () -> Unit) {
    val nav = LocalLanternOuterNav.current
    val cardPlay = LocalTvCardPlay.current
    val guard = rememberTvWatchPartyPlayGuard()
    TvWatchPartyPlayGuardDialog(guard)
    val liveRefresh = org.koin.compose.koinInject<io.github.steffenbb.lanterntv.core.data.LiveRefresh>()
    val diagApi = org.koin.compose.koinInject<io.github.steffenbb.lanterntv.core.net.LanternApi>()
    val diagScope = org.koin.compose.koinInject<kotlinx.coroutines.CoroutineScope>(org.koin.core.qualifier.named("lanternScope"))
    // Diagnostics (when the server turns them on) only while a Lantern page is in front.
    androidx.compose.runtime.DisposableEffect(Unit) {
        io.github.steffenbb.lanterntv.core.diag.HygDiag.shell(true)
        onDispose { io.github.steffenbb.lanterntv.core.diag.HygDiag.shell(false) }
    }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        io.github.steffenbb.lanterntv.core.diag.HygDiag.start(diagApi, diagScope, "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} sdk=${android.os.Build.VERSION.SDK_INT}")
    }
    val navigator = remember(nav, cardPlay, guard, liveRefresh) {
        nav?.let { AppLanternTvNavigator(it, cardPlay, guard, liveRefresh) } ?: LanternTvNavigator.None
    }
    val platform = nav?.let { rememberAppTvTitlePlatform(it) } ?: io.github.steffenbb.lanterntv.tv.title.TvTitlePlatform.None
    val motion = rememberLanternMotionPolicy()
    LanternTvTransitions.calm = motion.calm
    val previews = rememberLanternTvPreviewPlayer()
    CompositionLocalProvider(
        LocalLanternTvNavigator provides navigator,
        LocalLanternMotion provides motion,
        io.github.steffenbb.lanterntv.tv.title.LocalTvTitlePlatform provides platform,
        io.github.steffenbb.lanterntv.tv.rows.LocalLanternPreviewPlayer provides previews,
        content = content,
    )
}

/**
 * The detail area's previews (sound fading in with "Lyd på trailere"): the focused title's YouTube trailer in
 * YouTube's embedded player while "Trailere fra YouTube" is on (a local
 * trailer would need a full Silo playback session; see
 * docs/lantern/trailers-and-themes.md). Calm mode, low-RAM TVs and
 * "Spil previews automatisk" are the motion policy's to decide.
 */
@Composable
private fun rememberLanternTvPreviewPlayer(): io.github.steffenbb.lanterntv.tv.rows.LanternPreviewPlayer {
    val prefs = org.koin.compose.koinInject<io.github.steffenbb.lanterntv.core.data.LanternPreferences>()
    val youtube by prefs.youtubeTrailers.collectAsState()
    val sound by prefs.trailerSound.collectAsState()
    return remember(youtube, sound) { LanternTvPreviewPlayer(youtube, sound) }
}

private class LanternTvPreviewPlayer(private val youtube: Boolean, private val sound: Boolean) : io.github.steffenbb.lanterntv.tv.rows.LanternPreviewPlayer {
    override fun canPlay(preview: io.github.steffenbb.lanterntv.api.model.Trailer): Boolean =
        io.github.steffenbb.lanterntv.core.media.TrailerPreviews.source(preview, youtubeAllowed = youtube) != null

    @Composable
    override fun Preview(preview: io.github.steffenbb.lanterntv.api.model.Trailer, modifier: androidx.compose.ui.Modifier, scrim: @Composable () -> Unit) {
        when (val source = io.github.steffenbb.lanterntv.core.media.TrailerPreviews.source(preview, youtubeAllowed = youtube)) {
            is io.github.steffenbb.lanterntv.core.media.PreviewSource.YouTube ->
                io.github.steffenbb.lanterntv.core.media.YouTubePreview(source.key, modifier, fade = LocalLanternMotion.current.backdropCrossfade, sound = sound, over = scrim)
            else -> Unit
        }
    }
}

/**
 * Skift profil as the forked app does it: leave the main shell first, then
 * clear the profile, so nothing of the old profile draws behind the picker.
 */
internal fun switchTvProfile(nav: NavHostController) {
    val reset = org.koin.core.context.GlobalContext.get().get<org.siloserver.silo.tv.profiles.TvActiveProfileReset>()
    nav.navigate(TvRoute.ProfileSelection.route) {
        popUpTo(TvRoute.Main.route) { inclusive = true }
    }
    val scope = org.koin.core.context.GlobalContext.get().get<kotlinx.coroutines.CoroutineScope>(org.koin.core.qualifier.named("lanternScope"))
    scope.launch(kotlinx.coroutines.Dispatchers.Main.immediate) { reset.clearActiveProfile() }
}


/**
 * Opening a title from a page: the title rises out of the tile (a short
 * fade and scale from 94 %), not a slide; nothing in Calm mode.
 */
internal object LanternTvTransitions {
    @Volatile var calm: Boolean = false

    fun titleEnter(): androidx.compose.animation.EnterTransition =
        if (calm) androidx.compose.animation.EnterTransition.None
        else androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(260)) +
            androidx.compose.animation.scaleIn(androidx.compose.animation.core.tween(320, easing = io.github.steffenbb.lanterntv.core.design.LanternMotion.emphasizedDecelerate), initialScale = 0.94f)

    fun titlePopExit(): androidx.compose.animation.ExitTransition =
        if (calm) androidx.compose.animation.ExitTransition.None
        else androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(200)) +
            androidx.compose.animation.scaleOut(androidx.compose.animation.core.tween(200), targetScale = 0.96f)
}

/** Registers the Lantern title page, "Se alle", catalog, person, request and settings routes. */
internal fun NavGraphBuilder.lanternTvDestinations(navController: NavHostController) {
    lanternTvExtrasDestinations(navController)
    composable(LanternTvRoutes.SETTINGS) {
        val signOut: org.siloserver.silo.tv.auth.TvSignOut = org.koin.compose.koinInject()
        org.siloserver.silo.tv.ui.screens.settings.TvSettingsScreen(
            onManageServers = { navController.navigate(TvRoute.ServerList.route) { launchSingleTop = true } },
            onSignOut = { removeServer -> signOut.start(removeServer) },
            onSwitchProfile = { switchTvProfile(navController) },
            onNavigateHome = { navController.popBackStack() },
            onOpenDiagnosticsReport = { id -> navController.navigate(TvRoute.DiagnosticsReport(id).route) { launchSingleTop = true } },
        )
    }
    composable(
        route = LanternTvRoutes.TITLE,
        arguments = listOf(navArgument(LanternTvRoutes.ARG_CONTENT_ID) { type = NavType.StringType }),
        enterTransition = { LanternTvTransitions.titleEnter() },
        popExitTransition = { LanternTvTransitions.titlePopExit() },
    ) { entry ->
        val contentId = entry.arguments?.getString(LanternTvRoutes.ARG_CONTENT_ID).orEmpty()
        CompositionLocalProvider(LocalLanternOuterNav provides navController) {
            ProvideLanternTv { LanternTvTitleScreen(contentId) }
        }
    }
    composable(
        route = LanternTvRoutes.ROW,
        arguments = listOf(
            navArgument(LanternTvRoutes.ARG_ROW_ID) { type = NavType.StringType },
            navArgument(LanternTvRoutes.ARG_PAGE) {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            },
        ),
    ) { entry ->
        val rowId = entry.arguments?.getString(LanternTvRoutes.ARG_ROW_ID).orEmpty()
        val page = entry.arguments?.getString(LanternTvRoutes.ARG_PAGE)
        CompositionLocalProvider(LocalLanternOuterNav provides navController) {
            ProvideLanternTv { LanternTvBrowseScreen(rowId, page) }
        }
    }
    composable(
        route = LanternTvRoutes.CATALOG,
        arguments = listOf(
            navArgument(LanternTvRoutes.ARG_TYPE) { type = NavType.StringType },
            navArgument(LanternTvRoutes.ARG_GENRE) {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            },
            navArgument(LanternTvRoutes.ARG_MY_LIST) {
                type = NavType.BoolType
                defaultValue = false
            },
        ),
    ) { entry ->
        val type = entry.arguments?.getString(LanternTvRoutes.ARG_TYPE) ?: "movie"
        val genre = entry.arguments?.getString(LanternTvRoutes.ARG_GENRE)
        val myList = entry.arguments?.getBoolean(LanternTvRoutes.ARG_MY_LIST) == true
        CompositionLocalProvider(LocalLanternOuterNav provides navController) {
            ProvideLanternTv { LanternTvCatalogScreen(type, genre, myList) }
        }
    }
    composable(
        route = LanternTvRoutes.PERSON,
        arguments = listOf(navArgument(LanternTvRoutes.ARG_PERSON) { type = NavType.StringType }),
    ) { entry ->
        val personId = entry.arguments?.getString(LanternTvRoutes.ARG_PERSON).orEmpty()
        CompositionLocalProvider(LocalLanternOuterNav provides navController) {
            ProvideLanternTv { LanternTvPersonScreen(personId) }
        }
    }
    composable(
        route = LanternTvRoutes.BRAND,
        arguments = listOf(navArgument(LanternTvRoutes.ARG_ID) { type = NavType.StringType }),
    ) { entry ->
        val id = entry.arguments?.getString(LanternTvRoutes.ARG_ID).orEmpty()
        CompositionLocalProvider(LocalLanternOuterNav provides navController) {
            ProvideLanternTv { io.github.steffenbb.lanterntv.tv.discovery.LanternTvBrandScreen(id) }
        }
    }
    composable(
        route = LanternTvRoutes.COLLECTION,
        arguments = listOf(navArgument(LanternTvRoutes.ARG_ID) { type = NavType.StringType }),
    ) { entry ->
        val id = entry.arguments?.getString(LanternTvRoutes.ARG_ID).orEmpty()
        CompositionLocalProvider(LocalLanternOuterNav provides navController) {
            ProvideLanternTv { io.github.steffenbb.lanterntv.tv.discovery.LanternTvCollectionScreen(id) }
        }
    }
    composable(
        route = LanternTvRoutes.LIST,
        arguments = listOf(navArgument(LanternTvRoutes.ARG_ID) { type = NavType.StringType }),
    ) { entry ->
        val id = entry.arguments?.getString(LanternTvRoutes.ARG_ID).orEmpty()
        CompositionLocalProvider(LocalLanternOuterNav provides navController) {
            ProvideLanternTv { io.github.steffenbb.lanterntv.tv.browse.LanternTvListScreen(id) }
        }
    }
    composable(route = LanternTvRoutes.LISTS) {
        CompositionLocalProvider(LocalLanternOuterNav provides navController) {
            ProvideLanternTv { io.github.steffenbb.lanterntv.tv.discovery.LanternTvListsScreen() }
        }
    }
    composable(route = LanternTvRoutes.CALENDAR) {
        CompositionLocalProvider(LocalLanternOuterNav provides navController) {
            ProvideLanternTv { io.github.steffenbb.lanterntv.tv.calendar.LanternTvCalendarScreen() }
        }
    }
    composable(route = LanternTvRoutes.FRIENDS) {
        CompositionLocalProvider(LocalLanternOuterNav provides navController) {
            ProvideLanternTv { io.github.steffenbb.lanterntv.tv.social.LanternTvFriendsScreen() }
        }
    }
    composable(
        route = LanternTvRoutes.REQUEST,
        arguments = listOf(
            navArgument(LanternTvRoutes.ARG_TYPE) { type = NavType.StringType },
            navArgument(LanternTvRoutes.ARG_TMDB) { type = NavType.IntType },
        ),
    ) { entry ->
        // "Ønsk den", opened from Lantern search's "Kan ønskes", request cards on
        // "Nyt og kommende" and the film series row: Lantern's own request page
        // over the app's request service (no more of the forked request pages).
        val type = entry.arguments?.getString(LanternTvRoutes.ARG_TYPE).orEmpty()
        val tmdbId = entry.arguments?.getInt(LanternTvRoutes.ARG_TMDB) ?: 0
        CompositionLocalProvider(LocalLanternOuterNav provides navController) {
            ProvideLanternTv { io.github.steffenbb.lanterntv.tv.request.LanternTvRequestScreen(type, tmdbId) }
        }
    }
}
