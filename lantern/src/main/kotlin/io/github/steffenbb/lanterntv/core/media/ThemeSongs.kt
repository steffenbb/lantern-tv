package io.github.steffenbb.lanterntv.core.media

import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.layout
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import io.github.steffenbb.lanterntv.api.model.ThemeSong
import io.github.steffenbb.lanterntv.core.data.LanternPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.siloserver.silo.common.thememusic.ThemeAudioHost
import org.siloserver.silo.model.catalog.ThemeSelection
import org.siloserver.silo.model.catalog.ThemeTrack
import org.siloserver.silo.network.ApiResult
import org.siloserver.silo.network.TokenManager
import org.siloserver.silo.network.apiv2.ThemeMusicV2Api
import org.siloserver.silo.playback.theme.ThemeGrant
import org.siloserver.silo.playback.theme.ThemeMusicCoordinator
import org.siloserver.silo.playback.theme.ThemeMusicPlayer

/**
 * Title-page theme songs ("Titelmelodier"): which theme a page plays, and
 * when. Silo's own theme plays through Silo's theme grant; Plex's TV theme is
 * a plain URL the player streams (nothing is stored).
 */
object ThemeSongs {
    /** The page settles this long before its theme fades in. */
    const val START_DELAY_MS = 1_000L

    /** The owner id that marks a plain theme URL (the track id is the URL). */
    const val EXTERNAL_OWNER = "lantern:url"

    /** A YouTube theme's video id (ThemerrDB's, played in the YouTube player); null for any other theme. */
    fun youtubeKey(theme: ThemeSong?): String? =
        theme?.takeIf { it.site.equals("youtube", ignoreCase = true) }?.themeId?.trim()?.takeIf(TrailerPreviews::isYouTubeKey)

    /** What the theme player plays for [theme]; null when there is nothing playable (or it is a YouTube theme). */
    fun selection(theme: ThemeSong?): ThemeSelection? {
        theme ?: return null
        return when (theme.site.lowercase()) {
            "youtube" -> null
            "silo" -> {
                val owner = theme.ownerId?.takeIf { it.isNotBlank() } ?: return null
                val id = theme.themeId?.takeIf { it.isNotBlank() } ?: return null
                ThemeSelection(owner, listOf(ThemeTrack(id)))
            }
            else -> {
                val url = theme.url?.trim()?.takeIf { it.startsWith("https://") || it.startsWith("http://") } ?: return null
                ThemeSelection(EXTERNAL_OWNER, listOf(ThemeTrack(url)))
            }
        }
    }

    /** Whether a page plays its theme: the setting on, not Calm mode, something playable. */
    fun shouldPlay(setting: Boolean, calm: Boolean, theme: ThemeSong?): Boolean =
        setting && !calm && selection(theme) != null

    /** The theme's audio address: a plain URL as it is, a Silo theme through [siloGrant]. */
    suspend fun grant(ownerId: String, themeId: String, siloGrant: suspend (String, String) -> ThemeGrant?): ThemeGrant? =
        if (ownerId == EXTERNAL_OWNER) ThemeGrant(themeId, converted = false) else siloGrant(ownerId, themeId)
}

/**
 * The app's one title-page theme player: Silo's [ThemeMusicCoordinator] and
 * [ThemeMusicPlayer] (fade in to 35 %, loop, fade out on leaving, continue
 * on a next page with the same theme), fed by "Titelmelodier" and stopped at
 * once when a video starts. Main thread.
 */
class LanternThemeSongs(
    private val host: ThemeAudioHost,
    private val api: ThemeMusicV2Api,
    private val tokens: TokenManager,
    prefs: LanternPreferences,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val player = ThemeMusicPlayer(
        scope,
        { owner, id ->
            ThemeSongs.grant(owner, id, ::siloGrant).also { granted ->
                io.github.steffenbb.lanterntv.core.diag.HygDiag.player { "theme grant ${if (owner == ThemeSongs.EXTERNAL_OWNER) "url" else "silo"} ok=${granted != null}" }
            }
        },
        ::createAudio,
    )

    private val coordinator = ThemeMusicCoordinator(
        scope = scope,
        player = player,
        // A plain URL needs no server capability; a Silo grant the server refuses just stays silent.
        capability = { true },
        otherAudioActive = host::otherAudioActive,
    )

    init {
        scope.launch { prefs.themeSongs.collect { on -> coordinator.setPreferences(enabled = on, loop = true) } }
        scope.launch { host.playbackStarts.collect { coordinator.interrupt() } }
    }

    private var shown: Any? = null
    private var retry: kotlinx.coroutines.Job? = null

    fun show(page: Any, selection: ThemeSelection) {
        shown = page
        io.github.steffenbb.lanterntv.core.diag.HygDiag.player {
            "theme show ${if (selection.ownerId == ThemeSongs.EXTERNAL_OWNER) "url" else "silo"} otherAudio=${host.otherAudioActive()}"
        }
        coordinator.show(page, selection)
        // The coordinator only starts a theme when nothing else is playing at
        // that moment (a trailer still fading out, the last of a video): look
        // again a few times while the page is still in front.
        retry?.cancel()
        retry = scope.launch {
            repeat(RETRIES) {
                delay(RETRY_MS)
                if (shown !== page || player.isAudible) return@launch
                io.github.steffenbb.lanterntv.core.diag.HygDiag.player { "theme retry otherAudio=${host.otherAudioActive()}" }
                coordinator.show(page, selection)
            }
        }
    }

    fun hide(page: Any) {
        if (shown === page) {
            shown = null
            retry?.cancel()
        }
        coordinator.hide(page)
    }

    /** The theme's ExoPlayer, its events kept for diagnostics (no addresses). */
    private fun createAudio(url: String, loop: Boolean, listener: org.siloserver.silo.playback.theme.ThemeAudio.Listener) =
        host.create(
            url,
            loop,
            object : org.siloserver.silo.playback.theme.ThemeAudio.Listener by listener {
                override fun onPlaying() {
                    io.github.steffenbb.lanterntv.core.diag.HygDiag.player { "theme playing" }
                    listener.onPlaying()
                }

                override fun onError() {
                    io.github.steffenbb.lanterntv.core.diag.HygDiag.player { "theme error ${if (url.contains("plexapp")) "plex" else "other"}" }
                    listener.onError()
                }

                override fun onInterrupted() {
                    io.github.steffenbb.lanterntv.core.diag.HygDiag.player { "theme interrupted" }
                    listener.onInterrupted()
                }
            },
        )

    private companion object {
        const val RETRIES = 4
        const val RETRY_MS = 2_500L
    }

    private suspend fun siloGrant(ownerId: String, themeId: String): ThemeGrant? = try {
        val scope = tokens.snapshotCurrentScope()?.takeIf { !it.profileId.isNullOrBlank() }
        if (scope == null) {
            null
        } else {
            when (val result = api.grant(ownerId, themeId, emptyList(), scope)) {
                is ApiResult.Success -> ThemeGrant(result.data.url, result.data.isConverted)
                else -> null
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}

/**
 * Plays [theme] quietly on repeat while this title page is on screen, fading
 * in after [ThemeSongs.START_DELAY_MS] and out when the page leaves, the app
 * goes to the background or a video starts. Nothing in Calm mode or with
 * "Titelmelodier" off; nothing in snapshots. A YouTube theme (ThemerrDB)
 * plays in the YouTube player, unseen and taking no room, never on mobile data.
 */
@Composable
fun TitleThemeSong(theme: ThemeSong?, calm: Boolean) {
    if (LocalInspectionMode.current) return
    val youtube = ThemeSongs.youtubeKey(theme)
    if (youtube != null) {
        YouTubeThemeSong(youtube, calm)
        return
    }
    val service = remember { runCatching { org.koin.core.context.GlobalContext.get().getOrNull<LanternThemeSongs>() }.getOrNull() } ?: return
    val selection = remember(theme) { ThemeSongs.selection(theme) }
    val page = remember { Any() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state by lifecycle.currentStateAsState()
    val visible = state.isAtLeast(Lifecycle.State.STARTED)
    LaunchedEffect(service, visible, selection, calm) {
        if (visible && selection != null && !calm) {
            delay(ThemeSongs.START_DELAY_MS)
            service.show(page, selection)
        } else {
            service.hide(page)
        }
    }
    DisposableEffect(service) {
        onDispose { service.hide(page) }
    }
}

/** A YouTube theme song: the screen's YouTube player, invisible and laid out in no space, sound fading in. */
@Composable
private fun YouTubeThemeSong(key: String, calm: Boolean) {
    val prefs = remember { runCatching { org.koin.core.context.GlobalContext.get().getOrNull<LanternPreferences>() }.getOrNull() } ?: return
    val on by prefs.themeSongs.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val metered = remember(context) {
        context.getSystemService(android.net.ConnectivityManager::class.java)?.isActiveNetworkMetered ?: true
    }
    if (!on || calm || metered) return
    var started by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key) {
        delay(ThemeSongs.START_DELAY_MS)
        started = true
        io.github.steffenbb.lanterntv.core.diag.HygDiag.player { "theme youtube start" }
    }
    if (!started) return
    YouTubePreview(
        key,
        androidx.compose.ui.Modifier
            .layout { measurable, _ ->
                // Laid out at a size YouTube plays at, placed in no room on the page
                val placeable = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(320, 180))
                layout(0, 0) { placeable.place(0, 0) }
            }
            .alpha(0f),
        fade = false,
        sound = true,
        volume = TrailerPreviews.THEME_VOLUME,
    )
}
