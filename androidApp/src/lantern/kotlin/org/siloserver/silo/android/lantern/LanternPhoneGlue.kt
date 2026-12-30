package org.siloserver.silo.android.lantern

import android.content.ActivityNotFoundException
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.phone.browse.LanternPhoneCatalog
import io.github.steffenbb.lanterntv.phone.logic.LanternTab
import io.github.steffenbb.lanterntv.phone.person.LanternPhonePerson
import io.github.steffenbb.lanterntv.phone.tabs.LanternBottomBar
import io.github.steffenbb.lanterntv.phone.tabs.LanternPhoneMySide
import io.github.steffenbb.lanterntv.phone.tabs.LanternPhoneNewAndComing
import io.github.steffenbb.lanterntv.phone.tabs.MySideEntries
import io.github.steffenbb.lanterntv.phone.tabs.MySideProfile
import org.siloserver.silo.android.ui.navigation.BottomNavAccessory
import org.siloserver.silo.android.ui.navigation.LocalTabSwitch
import org.siloserver.silo.android.ui.navigation.Tab
import org.siloserver.silo.repository.DownloadsRepository
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import io.github.steffenbb.lanterntv.core.nav.PlayKind
import io.github.steffenbb.lanterntv.phone.title.LocalTitlePlatform
import io.github.steffenbb.lanterntv.phone.LanternPhoneNavigator
import io.github.steffenbb.lanterntv.phone.browse.LanternPhoneBrowse
import io.github.steffenbb.lanterntv.phone.home.HomeHeader
import io.github.steffenbb.lanterntv.phone.home.LanternPhoneHome
import io.github.steffenbb.lanterntv.phone.search.LanternPhoneSearch
import io.github.steffenbb.lanterntv.phone.title.LanternPhoneTitle
import io.github.steffenbb.lanterntv.phone.ui.LanternPhoneHost
import io.github.steffenbb.lanterntv.phone.ui.LanternSharedElements
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import org.koin.compose.koinInject
import org.siloserver.silo.android.cast.SiloCastController
import org.siloserver.silo.android.ui.components.TabTopBarActions
import org.siloserver.silo.android.ui.components.TopBarRemoteControl
import org.siloserver.silo.android.ui.navigation.LocalBottomChromeInset
import org.siloserver.silo.android.ui.navigation.LocalHeroSourceHandoff
import org.siloserver.silo.android.ui.navigation.LocalNavAnimatedVisibilityScope
import org.siloserver.silo.android.ui.navigation.LocalProfileSwitcher
import org.siloserver.silo.android.ui.navigation.Route
import org.siloserver.silo.android.ui.navigation.SoloPlayer
import org.siloserver.silo.android.ui.navigation.heroSource
import org.siloserver.silo.android.ui.navigation.heroTarget
import org.siloserver.silo.android.ui.screens.profiles.LocalProfileOpeningCover
import org.siloserver.silo.android.ui.screens.watchparty.WatchPartySoloGuardDialog
import org.siloserver.silo.android.ui.screens.watchparty.rememberWatchPartySoloGuard
import org.siloserver.silo.cast.SiloCastPlaybackRequest
import org.siloserver.silo.model.profile.Profile

// Lantern's phone screens (:lantern-phone) wired into the forked app. The
// upstream files only call into here: MainScreen's Home tab and bottom bar,
// AppNavigation's Search route and one line registering the destinations below.
//
// Bottom tabs. Lantern's five tabs (Hjem, Film, Serier, Nyt og kommende, Min
// side) live inside the upstream Home tab: MainScreen's Home body calls
// [LanternHomeTab], which draws whichever Lantern tab is chosen
// ([LanternTabs]), and MainScreen's bottom bar is wrapped in
// [LanternBottomBarOr], which draws Lantern's bar instead of the upstream
// one. The upstream Tab enum, NavigationBar and tab routes are untouched. The
// upstream tabs that are not Lantern tabs (Biblioteker, Til dig, Kalender,
// Downloads) stay real upstream tab destinations, opened from Min side; while
// one shows, Lantern's bar marks Min side and any tab goes back to Home.
// When lantern-tv-api cannot be reached and Hjem shows the Silo home instead,
// the upstream bar comes back with it.

/** The Lantern phone destinations. */
object LanternPhoneRoutes {
    const val ROW = "lantern_row/{rowId}?page={page}"
    const val TITLE = "lantern_title/{contentId}"
    const val SEARCH = "lantern_search?mood={mood}"
    const val CATALOG = "lantern_catalog/{type}?genre={genre}"
    const val PERSON = "lantern_person/{id}"
    const val REQUEST = "lantern_request/{type}/{tmdbId}"

    fun request(type: String, tmdbId: Int): String = "lantern_request/${type.encode()}/$tmdbId"

    fun catalog(type: String, genre: String?): String =
        "lantern_catalog/${type.encode()}" + (genre?.let { "?genre=${it.encode()}" } ?: "")

    fun person(id: String): String = "lantern_person/${id.encode()}"

    fun row(rowId: String, page: String?): String =
        "lantern_row/${rowId.encode()}" + (page?.let { "?page=${it.encode()}" } ?: "")

    fun title(contentId: String): String = "lantern_title/${contentId.encode()}"

    fun search(mood: String?): String = if (mood.isNullOrBlank()) "lantern_search" else "lantern_search?mood=${mood.encode()}"

    private fun String.encode(): String = URLEncoder.encode(this, StandardCharsets.UTF_8.toString()).replace("+", "%20")
}

/** Poster → title page morph through the app's own shared-element helpers. */
private object AppSharedElements : LanternSharedElements {
    @Composable
    override fun source(modifier: Modifier, key: String): Modifier = modifier.heroSource(key)

    @Composable
    override fun target(modifier: Modifier): Modifier = modifier.heroTarget()
}

/**
 * Plays like the forked client's quick play: a connected TV takes it (cast
 * hand-off), else the solo player opens, after the Watch Party guard.
 * [Dialog] must be composed where the guard may ask.
 */
@Stable
class LanternPlayback internal constructor(
    private val start: (NavIntent.Play) -> Unit,
    private val guard: org.siloserver.silo.android.ui.screens.watchparty.WatchPartySoloGuard,
) {
    fun play(contentId: String, resumeSeconds: Double?) =
        play(NavIntent.Play(contentId, PlayKind.MOVIE, resumeSeconds?.toLong()))

    /** With the title page's "Lyd og undertekster" choice: the file and tracks go to the player. */
    fun play(intent: NavIntent.Play) = guard.run { start(intent) }

    @Composable
    fun Dialog() = WatchPartySoloGuardDialog(guard)
}

@Composable
fun rememberLanternPlayback(navController: NavHostController): LanternPlayback {
    val context = LocalContext.current
    val soloPlayer: SoloPlayer = koinInject()
    val cast: SiloCastController = koinInject()
    val guard = rememberWatchPartySoloGuard()
    return remember(navController, soloPlayer, cast, guard, context) {
        LanternPlayback(
            start = { intent ->
                val resume = intent.resumeSeconds?.toDouble()
                val remote = cast.launchOnConnectedTarget(
                    SiloCastPlaybackRequest(
                        contentId = intent.id,
                        fileId = intent.fileId,
                        audioTrackIndex = intent.audioIndex,
                        subtitleTrackIndex = intent.subtitleIndex,
                        startFromBeginning = false,
                        resumePosition = resume,
                        libraryId = null,
                        pinsVersion = true.takeIf { intent.fileId != null },
                    ),
                )
                if (remote) {
                    navController.navigate(Route.SiloCastRemote.route) { launchSingleTop = true }
                } else {
                    soloPlayer.open(
                        context,
                        Route.Player(
                            contentId = intent.id,
                            fileId = intent.fileId,
                            versionChosen = intent.fileId != null,
                            audioTrackIndex = intent.audioIndex,
                            subtitleTrackIndex = intent.subtitleIndex,
                            resumePositionSeconds = resume,
                        ).route,
                    )
                }
            },
            guard = guard,
        )
    }
}

/** Per-contentId opening artwork handoff so rapid taps never overwrite another title's artwork. */
private val pendingArtwork = java.util.concurrent.ConcurrentHashMap<String, Pair<String?, String?>>()

/** The navigator the Lantern screens call, over the app's NavController and player. */
@Composable
fun rememberLanternNavigator(
    navController: NavHostController,
    play: (contentId: String, resumeSeconds: Double?) -> Unit,
    playWith: ((NavIntent.Play) -> Unit)? = null,
): LanternPhoneNavigator {
    val context = LocalContext.current
    val handoff = LocalHeroSourceHandoff.current
    val currentPlay = rememberUpdatedState(play)
    val currentPlayWith = rememberUpdatedState(playWith)
    return remember(navController, context, handoff) {
        object : LanternPhoneNavigator {
            override fun openTitle(id: String, sharedKey: String?, artworkUrl: String?, thumbHash: String?) {
                handoff?.pendingKey = sharedKey
                if (artworkUrl != null || thumbHash != null) {
                    if (pendingArtwork.size > 32) {
                        pendingArtwork.keys.firstOrNull()?.let { pendingArtwork.remove(it) }
                    }
                    pendingArtwork[id] = artworkUrl to thumbHash
                } else {
                    pendingArtwork.remove(id)
                }
                navController.navigate(LanternPhoneRoutes.title(id))
            }

            override fun play(id: String, kind: PlayKind, resumeSeconds: Long?) {
                // Where it stopped is reported when a Lantern page shows again (LiveRefresh.returnedFromPlayer).
                liveRefresh()?.playbackStarted(id)
                currentPlay.value(id, resumeSeconds?.toDouble())
            }

            override fun play(intent: NavIntent.Play) {
                val with = currentPlayWith.value
                if (with != null && intent.chosen) {
                    liveRefresh()?.playbackStarted(intent.id)
                    with(intent)
                } else {
                    play(intent.id, intent.kind, intent.resumeSeconds)
                }
            }

            override fun openRow(rowId: String, page: String?) = navController.navigate(LanternPhoneRoutes.row(rowId, page))

            // TMDB person ids, as lantern-tv-api's cast and people rows carry them.
            override fun openPerson(id: String) = navController.navigate(LanternPhoneRoutes.person(id))

            override fun openCatalog(type: String, genre: String?) = navController.navigate(LanternPhoneRoutes.catalog(type, genre))

            override fun openSearch(mood: String?) = navController.navigate(LanternPhoneRoutes.search(mood))

            // A request card ("request-tv-1399"): Lantern's own request page over
            // the app's request service, not the forked client's request pages.
            override fun openRequest(type: String, tmdbId: String) {
                val id = tmdbId.toIntOrNull() ?: return
                navController.navigate(LanternPhoneRoutes.request(type, id))
            }

            override fun openTrailer(key: String) = openYouTube(context, key)

            override fun back() {
                navController.popBackStack()
            }
        }
    }
}

private fun openYouTube(context: Context, key: String) {
    val app = Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube:$key")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(app)
    } catch (_: ActivityNotFoundException) {
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$key")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(web) }
    }
}

/** The Lantern tab shown, for the app session; and whether Lantern's tabs are in charge. */
object LanternTabs {
    var selected by mutableStateOf(LanternTab.HOME)

    /** False while Hjem shows the Silo home (lantern-tv-api unreachable): the upstream bar is back. */
    var active by mutableStateOf(true)
}

/**
 * MainScreen's bottom bar: Lantern's tabs while the Lantern UI is active,
 * else [upstream] (the forked client's own bar). The bar's accessory (cast
 * mini bar, audiobook player) rests above Lantern's bar as it does above
 * the upstream one.
 */
@Composable
fun LanternBottomBarOr(currentTab: Tab, accessory: BottomNavAccessory?, upstream: @Composable () -> Unit) {
    if (!LanternTabs.active) {
        upstream()
        return
    }
    val switchTab = LocalTabSwitch.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (accessory != null) {
            // A fixed-height card: the forked bars fill their slot and draw no card here,
            // so a bare one took the whole screen as one invisible "open remote" button.
            io.github.steffenbb.lanterntv.phone.remote.LanternAccessoryCard(
                height = org.siloserver.silo.android.ui.navigation.AccessoryHeight + 4.dp,
            ) {
                androidx.compose.runtime.key(accessory.key) { accessory.content(false) }
            }
        }
        LanternBottomBar(
            selected = if (currentTab == Tab.Home) LanternTabs.selected else LanternTab.MINE,
            onSelect = { tab ->
                LanternTabs.selected = tab
                if (currentTab != Tab.Home) switchTab(Tab.Home.route)
            },
        )
    }
}

/**
 * Hjem, Film, Serier, Nyt og kommende and Min side as Lantern draws them,
 * inside the upstream Home tab. [fallback] is the forked client's own home,
 * shown on Hjem when lantern-tv-api cannot be reached and nothing is cached.
 */
@Composable
fun LanternHomeTab(
    navController: NavHostController,
    activeProfile: Profile?,
    remoteControl: TopBarRemoteControl,
    onRequestsClick: (() -> Unit)?,
    onWatchPartyClick: (() -> Unit)?,
    onSignOutClick: (removeServer: Boolean) -> Unit,
    play: (contentId: String, resumeSeconds: Double?) -> Unit,
    fallback: @Composable () -> Unit,
) {
    val playback = rememberLanternPlayback(navController)
    val navigator = rememberLanternNavigator(navController, play, playWith = playback::play)
    val diagApi = koinInject<io.github.steffenbb.lanterntv.core.net.LanternApi>()
    val diagScope = koinInject<kotlinx.coroutines.CoroutineScope>(org.koin.core.qualifier.named("lanternScope"))
    DisposableEffect(Unit) {
        io.github.steffenbb.lanterntv.core.diag.HygDiag.shell(true)
        onDispose { io.github.steffenbb.lanterntv.core.diag.HygDiag.shell(false) }
    }
    LaunchedEffect(diagApi, diagScope) {
        io.github.steffenbb.lanterntv.core.diag.HygDiag.start(
            diagApi,
            diagScope,
            "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} sdk=${android.os.Build.VERSION.SDK_INT}",
        )
    }
    val openSwitcher = LocalProfileSwitcher.current
    val cover = LocalProfileOpeningCover.current
    val switchTab = LocalTabSwitch.current
    val bottomInset = LocalBottomChromeInset.current
    val tab = LanternTabs.selected
    BackHandler(enabled = tab != LanternTab.HOME) { LanternTabs.selected = LanternTab.HOME }
    val topActions: @Composable () -> Unit = {
        TabTopBarActions(
            glass = null,
            activeProfile = activeProfile,
            remoteControl = remoteControl,
            onSearchClick = { navController.navigate(Route.Search().route) },
            // Requests open Silo's own request pages: left out.
            onRequestsClick = null,
            onWatchPartyClick = onWatchPartyClick,
            onSettingsClick = { navController.navigate(Route.Settings.route) },
            onSignOutClick = onSignOutClick,
        )
    }
    val tabState = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    LanternPhoneHost(navigator, AppSharedElements) {
        tabState.SaveableStateProvider(tab.name) {
        when (tab) {
            // No fallback to Silo's own home: the page retries in place ("Prøv igen").
            LanternTab.HOME -> LanternPhoneHome(
                header = HomeHeader(
                    profileName = activeProfile?.name.orEmpty(),
                    profileAvatarUrl = activeProfile?.avatarUrl,
                    castActive = remoteControl.isActive,
                ),
                onProfile = openSwitcher,
                onCast = remoteControl.onOpen,
                onFirstContent = { cover?.onHomeLoaded() },
                bottomInset = bottomInset,
                topActions = topActions,
            )
            LanternTab.MOVIES, LanternTab.SERIES -> {
                val type = if (tab == LanternTab.MOVIES) "movie" else "tv"
                // Each page keeps its own scroll position and view model.
                key(type) {
                    LanternPhoneHome(
                        pageId = type,
                        catalogType = type,
                        onFirstContent = { cover?.onHomeLoaded() },
                        bottomInset = bottomInset,
                        topActions = topActions,
                    )
                }
            }
            LanternTab.NEW -> LanternPhoneNewAndComing(bottomInset = bottomInset, topActions = topActions)
            LanternTab.MINE -> {
                val downloads: DownloadsRepository = koinInject()
                val records by downloads.records.collectAsState()
                LanternPhoneMySide(
                    profile = MySideProfile(activeProfile?.name.orEmpty(), activeProfile?.avatarUrl),
                    // Only Lantern's own screens, settings and the app's download
                    // manager (offline playback lives there); no way back into Silo's
                    // own pages. Min liste opens Lantern's grid of the home row.
                    entries = MySideEntries(
                        // The Downloads tab only exists with something downloaded.
                        downloads = if (records.isNotEmpty()) ({ switchTab(Route.Downloads.route) }) else null,
                        settings = { navController.navigate(Route.Settings.route) },
                        switchProfile = openSwitcher,
                        signOut = { onSignOutClick(false) },
                    ),
                    bottomInset = bottomInset,
                    topActions = topActions,
                )
            }
        }
        }
        // "Ny version (x.y) klar" over every tab (docs/lantern/releases.md).
        io.github.steffenbb.lanterntv.phone.update.LanternPhoneUpdates()
    }
    playback.Dialog()
}

/** Søg: Lantern's search, except a library's own search ([mediaType] set), which stays upstream. */
@Composable
fun LanternSearchOr(mediaType: String?, navController: NavHostController, upstream: @Composable () -> Unit) {
    if (!mediaType.isNullOrBlank()) {
        upstream()
        return
    }
    LanternStandalone(navController) { inset -> LanternPhoneSearch(bottomInset = inset) }
}

/** A Lantern screen on its own route: host, player and the Watch Party guard. */
@Composable
private fun LanternStandalone(navController: NavHostController, content: @Composable (bottomInset: androidx.compose.ui.unit.Dp) -> Unit) {
    val playback = rememberLanternPlayback(navController)
    val navigator = rememberLanternNavigator(navController, playback::play, playWith = playback::play)
    val inset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val switchTab = LocalTabSwitch.current
    // "Hentet" opens the app's download manager (its Downloads tab).
    val platform = rememberAppTitlePlatform(navController) { switchTab(Route.Downloads.route) }
    CompositionLocalProvider(LocalTitlePlatform provides platform) {
        LanternPhoneHost(navigator, AppSharedElements) { content(inset) }
    }
    playback.Dialog()
}

/** "Se alle", the catalog grid, people, the title page and mood search, added to [graph] (AppNavigation's NavHost). */
fun lanternPhoneDestinations(graph: NavGraphBuilder, navController: NavHostController) = with(graph) {
    composable(
        route = LanternPhoneRoutes.ROW,
        arguments = listOf(
            navArgument("rowId") { type = NavType.StringType },
            navArgument("page") {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            },
        ),
    ) { entry ->
        val rowId = entry.arguments?.getString("rowId").orEmpty()
        val page = entry.arguments?.getString("page")
        CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
            LanternStandalone(navController) { inset -> LanternPhoneBrowse(rowId, page, bottomInset = inset) }
        }
    }
    composable(
        route = LanternPhoneRoutes.TITLE,
        arguments = listOf(navArgument("contentId") { type = NavType.StringType }),
    ) { entry ->
        val contentId = entry.arguments?.getString("contentId").orEmpty()
        val handoff = LocalHeroSourceHandoff.current
        val handoffArt = remember(contentId) { pendingArtwork.remove(contentId) }
        val openingArtwork = remember(contentId) { handoffArt?.first ?: handoff?.pendingArtworkUrl }
        val openingThumbHash = remember(contentId) { handoffArt?.second ?: handoff?.pendingArtworkThumbhash }
        LaunchedEffect(Unit) {
            handoff?.pendingArtworkUrl = null
            handoff?.pendingArtworkThumbhash = null
        }
        CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
            LanternStandalone(navController) { inset ->
                LanternPhoneTitle(contentId, openingArtwork = openingArtwork, openingThumbHash = openingThumbHash, bottomInset = inset)
            }
        }
    }
    composable(
        route = LanternPhoneRoutes.CATALOG,
        arguments = listOf(
            navArgument("type") { type = NavType.StringType },
            navArgument("genre") {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            },
        ),
    ) { entry ->
        val type = entry.arguments?.getString("type").orEmpty()
        val genre = entry.arguments?.getString("genre")
        CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
            LanternStandalone(navController) { inset -> LanternPhoneCatalog(type, genre, bottomInset = inset) }
        }
    }
    composable(
        route = LanternPhoneRoutes.PERSON,
        arguments = listOf(navArgument("id") { type = NavType.StringType }),
    ) { entry ->
        val id = entry.arguments?.getString("id").orEmpty()
        CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
            LanternStandalone(navController) { inset -> LanternPhonePerson(id, bottomInset = inset) }
        }
    }
    composable(
        route = LanternPhoneRoutes.REQUEST,
        arguments = listOf(
            navArgument("type") { type = NavType.StringType },
            navArgument("tmdbId") { type = NavType.IntType },
        ),
    ) { entry ->
        val type = entry.arguments?.getString("type").orEmpty()
        val tmdbId = entry.arguments?.getInt("tmdbId") ?: 0
        LanternStandalone(navController) { inset -> io.github.steffenbb.lanterntv.phone.request.LanternPhoneRequest(type, tmdbId, bottomInset = inset) }
    }
    composable(
        route = LanternPhoneRoutes.SEARCH,
        arguments = listOf(
            navArgument("mood") {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            },
        ),
    ) { entry ->
        val mood = entry.arguments?.getString("mood")
        LanternStandalone(navController) { inset -> LanternPhoneSearch(initialMood = mood, bottomInset = inset) }
    }
}

/** Lantern's [io.github.steffenbb.lanterntv.core.data.LiveRefresh], when Koin has it. */
private fun liveRefresh(): io.github.steffenbb.lanterntv.core.data.LiveRefresh? =
    org.koin.core.context.GlobalContext.getOrNull()?.getOrNull<io.github.steffenbb.lanterntv.core.data.LiveRefresh>()
