package org.siloserver.silo.tv.cast

// Lantern glue: the phone remote's keys, text and "open this title" played
// into the TV app, and what the TV shows sent back. TvAppNavigation calls
// [LanternTvRemoteInput] once; the rail shell and the search page listen to
// [LanternTvRemoteShell].

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import io.github.steffenbb.lanterntv.tv.LanternTvNowShowing
import io.github.steffenbb.lanterntv.tv.common.RailDestination
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import org.koin.compose.koinInject
import org.siloserver.silo.cast.SiloCastRemoteInput
import org.siloserver.silo.cast.SiloCastTvScreen
import org.siloserver.silo.tv.ui.navigation.LanternTvRoutes
import org.siloserver.silo.tv.ui.navigation.TvRoute
import org.siloserver.silo.tv.ui.screens.player.TvPlayerRemoteKeyBridge

/** One key event to play: [repeat] and [longPress] make a held key, [atMs] is its time after the press. */
internal data class RemoteStroke(val down: Boolean, val repeat: Int = 0, val longPress: Boolean = false, val atMs: Long = 0)

/** How the phone remote's keys become the TV remote's. */
internal object LanternRemoteKeys {
    /** The Android key for [key], or null for keys the shell handles itself (Home, Search) or doesn't know. */
    fun keyCode(key: String): Int? = when (key) {
        SiloCastRemoteInput.Up -> KeyEvent.KEYCODE_DPAD_UP
        SiloCastRemoteInput.Down -> KeyEvent.KEYCODE_DPAD_DOWN
        SiloCastRemoteInput.Left -> KeyEvent.KEYCODE_DPAD_LEFT
        SiloCastRemoteInput.Right -> KeyEvent.KEYCODE_DPAD_RIGHT
        SiloCastRemoteInput.Ok, SiloCastRemoteInput.LongOk -> KeyEvent.KEYCODE_DPAD_CENTER
        SiloCastRemoteInput.Back -> KeyEvent.KEYCODE_BACK
        SiloCastRemoteInput.PlayPause -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        SiloCastRemoteInput.Rewind -> KeyEvent.KEYCODE_MEDIA_REWIND
        SiloCastRemoteInput.FastForward -> KeyEvent.KEYCODE_MEDIA_FAST_FORWARD
        else -> null
    }

    /** A press, or for [SiloCastRemoteInput.LongOk] OK held past the tiles' 500 ms long press. */
    fun strokes(key: String): List<RemoteStroke> = if (key == SiloCastRemoteInput.LongOk) {
        listOf(RemoteStroke(down = true), RemoteStroke(down = true, repeat = 1, longPress = true, atMs = 600), RemoteStroke(down = false, atMs = 650))
    } else {
        listOf(RemoteStroke(down = true), RemoteStroke(down = false, atMs = 40))
    }

    /** A playback route: Home, Search and typing leave the player alone there. */
    fun isPlayback(route: String?): Boolean = route != null && (route.startsWith("player") || route.contains("player/"))

    /** What the phone's header says the TV shows. */
    fun screen(route: String?, rail: RailDestination?, shown: LanternTvNowShowing.Shown?): SiloCastTvScreen {
        val kind = when {
            isPlayback(route) -> SiloCastTvScreen.Player
            route == null -> SiloCastTvScreen.Other
            route.startsWith("lantern_title") -> SiloCastTvScreen.Title
            route == TvRoute.Main.route && rail == RailDestination.Search -> SiloCastTvScreen.Search
            route == TvRoute.Main.route || route.startsWith("lantern_") -> SiloCastTvScreen.Browse
            else -> SiloCastTvScreen.Other
        }
        val withTitle = kind == SiloCastTvScreen.Browse || kind == SiloCastTvScreen.Title
        return SiloCastTvScreen(
            screen = kind,
            contentId = shown?.contentId?.takeIf { withTitle },
            title = shown?.title?.takeIf { withTitle },
            subtitle = shown?.subtitle?.takeIf { withTitle },
            posterUrl = shown?.posterUrl?.takeIf { withTitle },
            backdropUrl = shown?.backdropUrl?.takeIf { withTitle },
            textInput = kind == SiloCastTvScreen.Search,
        )
    }
}

/** Requests from the phone remote to the rail shell and the search page. */
object LanternTvRemoteShell {
    /** Text from the phone, with a counter so the same text sent twice still arrives. */
    data class Text(val value: String, val serial: Long)

    private val _destinations = MutableSharedFlow<RailDestination>(replay = 1, extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** A rail page to show (Hjem, Søg). */
    val destinations: SharedFlow<RailDestination> = _destinations.asSharedFlow()

    /** Clears the replayed destination once the shell has handled it. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun clearDestination() {
        _destinations.resetReplayCache()
    }

    private val _text = MutableStateFlow<Text?>(null)

    /** The phone's latest search text, until the search page takes it. */
    val text: StateFlow<Text?> = _text.asStateFlow()

    private val _rail = MutableStateFlow<RailDestination?>(null)
    internal val rail: StateFlow<RailDestination?> = _rail.asStateFlow()

    private var serial = 0L

    /** The shell reports its rail page, for what the phone shows. */
    fun railShown(destination: RailDestination) {
        _rail.value = destination
    }

    internal fun show(destination: RailDestination) {
        _destinations.tryEmit(destination)
    }

    internal fun type(value: String) {
        _text.value = Text(value, ++serial)
    }

    /** The search page took [text]. */
    fun taken(text: Text) {
        _text.compareAndSet(text, null)
    }
}

/**
 * Plays the phone remote's input into the app and reports what it shows.
 * Composed once, around the root NavHost.
 */
@OptIn(FlowPreview::class)
@Composable
internal fun LanternTvRemoteInput(navController: NavHostController) {
    val receiver: TvSiloCastReceiver = koinInject()
    val activity = LocalContext.current.findComponentActivity() ?: return
    val entry by navController.currentBackStackEntryAsState()
    val route by rememberUpdatedState(entry?.destination?.route)

    LaunchedEffect(receiver, navController, activity) {
        receiver.remoteInputs.collect { input ->
            val current = navController.currentBackStackEntry?.destination?.route
            val key = input.key
            when {
                // Only from the signed-in shell, and never over a playing title.
                input.openContentId != null -> if (!LanternRemoteKeys.isPlayback(current) && navController.hasMainShell()) {
                    navController.navigate(LanternTvRoutes.title(input.openContentId!!)) { launchSingleTop = true }
                }
                input.text != null -> if (!LanternRemoteKeys.isPlayback(current) && navController.hasMainShell()) {
                    showRail(navController, RailDestination.Search)
                    LanternTvRemoteShell.type(input.text!!)
                }
                key == SiloCastRemoteInput.Home -> if (!LanternRemoteKeys.isPlayback(current)) showRail(navController, RailDestination.Home)
                key == SiloCastRemoteInput.Search -> if (!LanternRemoteKeys.isPlayback(current)) showRail(navController, RailDestination.Search)
                key != null -> activity.playKey(key)
            }
        }
    }

    LaunchedEffect(receiver) {
        combine(
            androidx.compose.runtime.snapshotFlow { route },
            LanternTvRemoteShell.rail,
            LanternTvNowShowing.shown,
        ) { r, rail, shown -> LanternRemoteKeys.screen(r, rail, shown) }
            .distinctUntilChanged()
            // Moving along a row changes the title many times a second; send where it rests.
            .debounce(150)
            .collect(receiver::publishScreen)
    }
}

private fun NavHostController.hasMainShell(): Boolean = runCatching { getBackStackEntry(TvRoute.Main.route) }.isSuccess

private fun showRail(navController: NavHostController, destination: RailDestination) {
    // Not from sign-in or the profile picker: Hjem and Søg live in the signed-in shell.
    if (!navController.hasMainShell()) return
    if (navController.currentBackStackEntry?.destination?.route != TvRoute.Main.route) {
        // Back to the shell, as the TV remote's Back would get there.
        navController.popBackStack(TvRoute.Main.route, inclusive = false)
    }
    LanternTvRemoteShell.show(destination)
}

/** Plays [key] as the TV remote would press it: the player's key bridge first, then the window. */
private fun ComponentActivity.playKey(key: String) {
    val code = LanternRemoteKeys.keyCode(key) ?: return
    val start = SystemClock.uptimeMillis()
    val source = if (code == KeyEvent.KEYCODE_BACK || code >= KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) InputDevice.SOURCE_KEYBOARD else InputDevice.SOURCE_DPAD
    var consumed = false
    LanternRemoteKeys.strokes(key).forEach { stroke ->
        val event = KeyEvent(
            start,
            start + stroke.atMs,
            if (stroke.down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP,
            code,
            stroke.repeat,
            0,
            KeyCharacterMap.VIRTUAL_KEYBOARD,
            0,
            if (stroke.longPress) KeyEvent.FLAG_LONG_PRESS else 0,
            source,
        )
        consumed = if (code == KeyEvent.KEYCODE_BACK) {
            // Back goes to the views only; the activity's own Back handling is the dispatcher below.
            TvPlayerRemoteKeyBridge.dispatch(event) || window.superDispatchKeyEvent(event) || consumed
        } else {
            dispatchKeyEvent(event) || consumed
        }
    }
    if (code == KeyEvent.KEYCODE_BACK && !consumed) onBackPressedDispatcher.onBackPressed()
}

private fun Context.findComponentActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is Activity -> null
    is ContextWrapper -> baseContext.findComponentActivity()
    else -> null
}
