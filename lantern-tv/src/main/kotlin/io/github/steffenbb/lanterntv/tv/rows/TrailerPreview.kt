package io.github.steffenbb.lanterntv.tv.rows

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.core.design.LanternMotion
import io.github.steffenbb.lanterntv.tv.calm.LanternMotionPolicy
import io.github.steffenbb.lanterntv.tv.calm.LocalLanternMotion
import kotlinx.coroutines.delay

/**
 * Plays a muted preview in the detail area ([io.github.steffenbb.lanterntv.api.model.Card.preview]):
 * today the title's YouTube trailer in YouTube's embedded player (a local
 * trailer needs a full Silo playback session; see
 * docs/lantern/trailers-and-themes.md). The app provides one; without one,
 * nothing previews and the preview settings are not offered.
 */
@Stable
fun interface LanternPreviewPlayer {
    /** Plays [preview] in [modifier]'s bounds, with [scrim] drawn over the video (and fading with it). */
    @Composable
    fun Preview(preview: io.github.steffenbb.lanterntv.api.model.Trailer, modifier: Modifier, scrim: @Composable () -> Unit)

    /** Whether this player has something to play for [preview] (its sources and settings). */
    fun canPlay(preview: io.github.steffenbb.lanterntv.api.model.Trailer): Boolean = true
}

val LocalLanternPreviewPlayer = staticCompositionLocalOf<LanternPreviewPlayer?> { null }

object TrailerPreview {
    /**
     * The muted preview a card can play with [player]: its [Card.preview]
     * (local trailer with the YouTube key beside it, or the YouTube trailer).
     * Previews play in the detail-area backdrop, never inside a tile.
     */
    fun playable(card: Card, player: LanternPreviewPlayer?): io.github.steffenbb.lanterntv.api.model.Trailer? =
        card.preview?.takeIf { player?.canPlay(it) == true }

    /** Whether to start a preview: focused, something playable, previews allowed, a player there. */
    fun shouldPlay(focused: Boolean, preview: io.github.steffenbb.lanterntv.api.model.Trailer?, motion: LanternMotionPolicy, hasPlayer: Boolean): Boolean =
        focused && preview != null && motion.previews && hasPlayer
}

/**
 * A muted preview over the detail backdrop, 1.5 s after focus settles,
 * fading in over 500 ms once it plays, gone on the next focus change. Never
 * with sound, never in Calm mode or on low-RAM devices.
 */
@Composable
internal fun TrailerPreviewOverlay(card: Card, focused: Boolean, modifier: Modifier, scrim: @Composable () -> Unit = {}) {
    val player = LocalLanternPreviewPlayer.current
    val motion = LocalLanternMotion.current
    val preview = TrailerPreview.playable(card, player)
    if (!TrailerPreview.shouldPlay(focused, preview, motion, player != null)) return
    var started by remember(card.id) { mutableStateOf(false) }
    LaunchedEffect(card.id) {
        delay(LanternMotion.previewDelayMs)
        started = true
    }
    // While the preview waits its 1.5 s, the screen's one YouTube player gets ready when the app is idle.
    if (!started && io.github.steffenbb.lanterntv.core.media.TrailerPreviews.isYouTubeKey(preview?.previewYouTubeKey?.trim())) {
        io.github.steffenbb.lanterntv.core.media.YouTubePreviewWarmUp()
    }
    if (started && preview != null) {
        androidx.compose.runtime.key(card.id) { player?.Preview(preview, modifier, scrim) }
    }
}
