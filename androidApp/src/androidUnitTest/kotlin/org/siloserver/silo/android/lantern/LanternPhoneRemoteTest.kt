package org.siloserver.silo.android.lantern

import io.github.steffenbb.lanterntv.phone.remote.RemoteKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.siloserver.silo.android.cast.SiloCastControllerState
import org.siloserver.silo.android.cast.SiloCastPendingLaunch
import org.siloserver.silo.cast.SiloCastPlaybackState
import org.siloserver.silo.cast.SiloCastRemoteInput
import org.siloserver.silo.cast.SiloCastTvScreen
import org.siloserver.silo.common.cast.SiloCastTarget

/** Which remote the phone shows for a Lantern TV, and what its pad sends. */
class LanternPhoneRemoteTest {
    private val tv = SiloCastTarget(deviceId = "tv-1", name = "Stue", host = "10.0.0.2", port = 4711, version = 2)

    private val idle = SiloCastPlaybackState(
        title = "", isPlaying = false, isLoading = false, isBuffering = false, currentTime = 0.0, duration = 0.0,
        audioTracks = emptyList(), subtitleTracks = emptyList(), qualityOptions = emptyList(),
        activeQualityId = "auto", isQualitySwitching = false, playbackSpeed = 1.0, videoGravity = "fit",
        hdrEnabled = false, supportsVideoGravity = false, supportsHDRToggle = false,
        volume = 1.0, isMuted = false, hasNextEpisode = false,
    )
    private val jagten = idle.copy(contentId = "movie-1", sessionId = "s1", title = "Jagten", isPlaying = true, duration = 6000.0, posterUrl = "https://img/jagten.jpg")

    private val lanternTv = SiloCastControllerState(connectedTarget = tv, playbackState = idle, tvRemote = true)

    @Test
    fun aLanternTvWithNothingOnGetsThePad() {
        assertEquals(RemoteBody.Pad, remoteBody(lanternTv, padChosen = false))
        assertFalse(showsRemoteModeSwitch(lanternTv))
        // An older TV keeps the forked status screen.
        assertEquals(RemoteBody.Other, remoteBody(lanternTv.copy(tvRemote = false), padChosen = true))
        // Not while the link is down.
        assertEquals(RemoteBody.Other, remoteBody(lanternTv.copy(isReconnecting = true), padChosen = true))
    }

    @Test
    fun whilePlayingThePadIsAChoice() {
        val playing = lanternTv.copy(playbackState = jagten)
        assertEquals(RemoteBody.NowPlaying, remoteBody(playing, padChosen = false))
        assertEquals(RemoteBody.Pad, remoteBody(playing, padChosen = true))
        assertTrue(showsRemoteModeSwitch(playing))
        // A title on its way always shows its progress.
        val starting = playing.copy(launch = SiloCastPendingLaunch("movie-2", isSent = true))
        assertEquals(RemoteBody.NowPlaying, remoteBody(starting, padChosen = true))
        assertFalse(showsRemoteModeSwitch(starting))
    }

    @Test
    fun thePadSaysWhatTheTvShowsElseWhatItPlays() {
        val browsing = lanternTv.copy(tvScreen = SiloCastTvScreen(SiloCastTvScreen.Browse, "series-1", "Borgen", "2010 · 3 sæsoner", "https://img/b.jpg"))
        val pad = remotePadState(browsing, "Stue")
        assertEquals("Borgen", pad.title)
        assertEquals("2010 · 3 sæsoner", pad.subtitle)
        assertNull(pad.playing)
        assertFalse(pad.searchOpen)

        val searching = remotePadState(lanternTv.copy(tvScreen = SiloCastTvScreen(SiloCastTvScreen.Search, textInput = true)), "Stue")
        assertTrue(searching.searchOpen)
        assertNull(searching.title)

        val inPlayer = remotePadState(lanternTv.copy(playbackState = jagten, isPlaying = true, tvScreen = SiloCastTvScreen(SiloCastTvScreen.Player)), "Stue")
        assertEquals("Jagten", inPlayer.title)
        assertEquals("https://img/jagten.jpg", inPlayer.posterUrl)
        assertEquals(true, inPlayer.playing)
    }

    @Test
    fun everyPadKeyHasAWireNameTheTvKnows() {
        RemoteKey.entries.forEach { key -> assertTrue(key.name, key.wire() in SiloCastRemoteInput.knownKeys) }
        assertEquals("long_ok", RemoteKey.LongOk.wire())
        assertEquals("up", RemoteKey.Up.wire())
    }
}
