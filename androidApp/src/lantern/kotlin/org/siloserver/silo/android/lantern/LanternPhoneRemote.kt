package org.siloserver.silo.android.lantern

// Lantern glue: the phone remote's pad (:lantern-phone) over the forked
// remote controller. SiloCastRemoteScreen shows it while nothing plays on a
// Lantern TV, and behind "Fjernbetjening" while something does.

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.phone.remote.LanternRemotePad
import io.github.steffenbb.lanterntv.phone.remote.RemoteKey
import io.github.steffenbb.lanterntv.phone.remote.RemoteModeSwitch
import io.github.steffenbb.lanterntv.phone.remote.RemotePadState
import org.siloserver.silo.android.cast.SiloCastController
import org.siloserver.silo.android.cast.SiloCastControllerState
import org.siloserver.silo.cast.SiloCastRemoteInput

/** The wire name of [key] in `hyg_remote`. */
internal fun RemoteKey.wire(): String = when (this) {
    RemoteKey.Up -> SiloCastRemoteInput.Up
    RemoteKey.Down -> SiloCastRemoteInput.Down
    RemoteKey.Left -> SiloCastRemoteInput.Left
    RemoteKey.Right -> SiloCastRemoteInput.Right
    RemoteKey.Ok -> SiloCastRemoteInput.Ok
    RemoteKey.LongOk -> SiloCastRemoteInput.LongOk
    RemoteKey.Back -> SiloCastRemoteInput.Back
    RemoteKey.Home -> SiloCastRemoteInput.Home
    RemoteKey.PlayPause -> SiloCastRemoteInput.PlayPause
    RemoteKey.Search -> SiloCastRemoteInput.Search
}

/** Which body the remote screen shows. */
internal enum class RemoteBody { Pad, NowPlaying, Other }

/**
 * The pad while a Lantern TV is connected and nothing plays (or the viewer
 * chose "Fjernbetjening"); the forked now-playing remote while something
 * plays or starts; otherwise the forked status screens (connecting,
 * reconnecting, an older TV with nothing on).
 */
internal fun remoteBody(state: SiloCastControllerState, padChosen: Boolean): RemoteBody {
    val nowPlaying = state.launch != null || !state.playbackState?.contentId.isNullOrBlank()
    val padAvailable = state.tvRemote && state.isConnected
    return when {
        state.isReconnecting -> RemoteBody.Other
        padAvailable && state.launch == null && (padChosen || !nowPlaying) -> RemoteBody.Pad
        nowPlaying -> RemoteBody.NowPlaying
        else -> RemoteBody.Other
    }
}

/** "Afspilning | Fjernbetjening", only while something plays on a Lantern TV. */
internal fun showsRemoteModeSwitch(state: SiloCastControllerState): Boolean =
    state.tvRemote && state.isConnected && state.launch == null && !state.playbackState?.contentId.isNullOrBlank()

/** What the pad's header shows: what the TV said it shows, else what it plays. */
internal fun remotePadState(state: SiloCastControllerState, tvName: String): RemotePadState {
    val screen = state.tvScreen
    val playback = state.playbackState?.takeUnless { it.contentId.isNullOrBlank() }
    val fromScreen = screen?.title != null
    return RemotePadState(
        tvName = tvName,
        title = if (fromScreen) screen.title else playback?.title?.takeIf { it.isNotBlank() },
        subtitle = if (fromScreen) screen.subtitle else playback?.subtitle?.takeIf { it.isNotBlank() },
        posterUrl = if (fromScreen) screen.posterUrl else playback?.posterUrl,
        searchOpen = screen?.textInput == true,
        playing = playback?.let { state.isPlaying },
        playingId = playback?.contentId,
    )
}

@Composable
internal fun LanternRemoteModeSwitch(padShown: Boolean, onChange: (Boolean) -> Unit) {
    RemoteModeSwitch(padShown, onChange, Modifier.padding(top = 4.dp, bottom = 8.dp))
}

/** The pad, sending to the TV the controller is connected to. */
@Composable
internal fun LanternRemotePadHost(controller: SiloCastController, state: SiloCastControllerState, tvName: String) {
    // Wave 4: "Hvor kender jeg dem fra?" for what plays on the TV; a person opens on the phone, the TV plays on.
    var castFor by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
    castFor?.let { id ->
        val castTitle = state.playbackState?.title?.takeIf { it.isNotBlank() }
            ?: state.tvScreen?.title?.takeIf { it.isNotBlank() }
            ?: id
        io.github.steffenbb.lanterntv.phone.extras.PhoneCastSheet(id, castTitle, onDismiss = { castFor = null }) { person ->
            castFor = null
            io.github.steffenbb.lanterntv.phone.PhoneDiscoveryRouter.open(io.github.steffenbb.lanterntv.phone.PhoneDiscoveryRouter.Target.Person(person))
        }
    }
    LanternRemotePad(
        onCast = { castFor = it },
        state = remotePadState(state, tvName),
        onKey = { key ->
            val playing = state.playbackState?.contentId?.isNotBlank() == true
            // While a title plays, Play/Pause is the explicit command the TV reports back on.
            if (key == RemoteKey.PlayPause && playing) controller.setPlaying(!state.isPlaying)
            else controller.sendRemote(SiloCastRemoteInput.key(key.wire()))
        },
        onText = { controller.sendRemote(SiloCastRemoteInput(text = it)) },
    )
}
