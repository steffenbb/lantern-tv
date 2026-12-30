package org.siloserver.silo.tv.cast

import android.view.KeyEvent
import io.github.steffenbb.lanterntv.tv.LanternTvNowShowing
import io.github.steffenbb.lanterntv.tv.common.RailDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.siloserver.silo.cast.SiloCastRemoteInput
import org.siloserver.silo.cast.SiloCastTvScreen
import org.siloserver.silo.tv.ui.navigation.TvRoute

/** Lantern's phone remote on the TV: keys, what the phone is told, and no standby cover. */
class LanternTvRemoteTest {
    @Test
    fun phoneKeysAreTheTvRemotesKeys() {
        assertEquals(KeyEvent.KEYCODE_DPAD_UP, LanternRemoteKeys.keyCode(SiloCastRemoteInput.Up))
        assertEquals(KeyEvent.KEYCODE_DPAD_DOWN, LanternRemoteKeys.keyCode(SiloCastRemoteInput.Down))
        assertEquals(KeyEvent.KEYCODE_DPAD_LEFT, LanternRemoteKeys.keyCode(SiloCastRemoteInput.Left))
        assertEquals(KeyEvent.KEYCODE_DPAD_RIGHT, LanternRemoteKeys.keyCode(SiloCastRemoteInput.Right))
        assertEquals(KeyEvent.KEYCODE_DPAD_CENTER, LanternRemoteKeys.keyCode(SiloCastRemoteInput.Ok))
        assertEquals(KeyEvent.KEYCODE_DPAD_CENTER, LanternRemoteKeys.keyCode(SiloCastRemoteInput.LongOk))
        assertEquals(KeyEvent.KEYCODE_BACK, LanternRemoteKeys.keyCode(SiloCastRemoteInput.Back))
        assertEquals(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, LanternRemoteKeys.keyCode(SiloCastRemoteInput.PlayPause))
        // The shell handles these itself; unknown keys from a newer phone do nothing.
        assertNull(LanternRemoteKeys.keyCode(SiloCastRemoteInput.Home))
        assertNull(LanternRemoteKeys.keyCode(SiloCastRemoteInput.Search))
        assertNull(LanternRemoteKeys.keyCode("volume_up"))
    }

    @Test
    fun aPressIsDownThenUpAndLongOkHoldsPastTheTilesLongPress() {
        assertEquals(listOf(true, false), LanternRemoteKeys.strokes(SiloCastRemoteInput.Ok).map { it.down })
        val held = LanternRemoteKeys.strokes(SiloCastRemoteInput.LongOk)
        assertEquals(listOf(true, true, false), held.map { it.down })
        assertEquals(1, held[1].repeat)
        assertTrue(held[1].longPress)
        assertTrue("past the 500 ms long press", held[1].atMs >= 500)
    }

    private val borgen = LanternTvNowShowing.Shown("series-1", "Borgen", "2010 · 3 sæsoner", "https://img/p.jpg", "https://img/b.jpg")

    @Test
    fun thePhoneHearsWhatTheTvShows() {
        val home = LanternRemoteKeys.screen(TvRoute.Main.route, RailDestination.Home, borgen)
        assertEquals(SiloCastTvScreen.Browse, home.screen)
        assertEquals("Borgen", home.title)
        assertEquals(false, home.textInput)

        val search = LanternRemoteKeys.screen(TvRoute.Main.route, RailDestination.Search, borgen)
        assertEquals(SiloCastTvScreen.Search, search.screen)
        assertEquals(true, search.textInput)
        assertNull("search shows no title", search.title)

        assertEquals(SiloCastTvScreen.Title, LanternRemoteKeys.screen("lantern_title/{contentId}", RailDestination.Home, borgen).screen)
        val player = LanternRemoteKeys.screen("player/{contentId}?libraryId={libraryId}", RailDestination.Home, borgen)
        assertEquals(SiloCastTvScreen.Player, player.screen)
        assertNull("the player's own state names the title", player.title)
        assertEquals(SiloCastTvScreen.Other, LanternRemoteKeys.screen("settings", null, null).screen)
    }

    @Test
    fun homeAndTypingLeaveThePlayerAlone() {
        assertTrue(LanternRemoteKeys.isPlayback("player/{contentId}?libraryId={libraryId}"))
        assertFalse(LanternRemoteKeys.isPlayback(TvRoute.Main.route))
        assertFalse(LanternRemoteKeys.isPlayback("lantern_title/{contentId}"))
        assertFalse(LanternRemoteKeys.isPlayback(null))
    }

    @Test
    fun aLanternRemotePutsUpNoStandbyCover() {
        fun summary(id: String, sequence: Long, drives: Boolean) = TvSiloCastReceiverPolicy.ControllerSummary(
            id = id, sequence = sequence, didReceiveHello = true, passive = false, drivesScreens = drives,
        )
        assertNull(TvSiloCastReceiverPolicy.standbyPick(listOf(summary("phone", 1, drives = true))))
        // An older Silo phone beside it still gets the cover, and is the one named.
        assertEquals(
            TvSiloCastReceiverPolicy.StandbyPick("old", 0),
            TvSiloCastReceiverPolicy.standbyPick(listOf(summary("phone", 2, drives = true), summary("old", 1, drives = false))),
        )
    }
}
