package io.github.steffenbb.lanterntv.tv.logic

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Trailer
import io.github.steffenbb.lanterntv.tv.calm.LanternMotionPolicy
import io.github.steffenbb.lanterntv.tv.rows.LanternPreviewPlayer
import io.github.steffenbb.lanterntv.tv.rows.TrailerPreview
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TrailerPreviewTest {
    private class Player(private val can: (Trailer) -> Boolean) : LanternPreviewPlayer {
        override fun canPlay(preview: Trailer) = can(preview)

        @Composable
        override fun Preview(preview: Trailer, modifier: Modifier, scrim: @Composable () -> Unit) = Unit
    }

    private val youtube = Trailer(site = "YouTube", key = "aBcDeFgHiJk")
    private val card = Card("movie-tmdb-1", CardKind.MOVIE, "Dune", preview = youtube)

    @Test
    fun `a card previews what the app's player can play`() {
        assertEquals(youtube, TrailerPreview.playable(card, Player { true }))
        assertNull(TrailerPreview.playable(card, Player { false }))
        assertNull(TrailerPreview.playable(card, null))
        assertNull(TrailerPreview.playable(card.copy(preview = null), Player { true }))
    }

    @Test
    fun `previews wait for focus and never play in Calm mode, on low-RAM TVs or with the setting off`() {
        val full = LanternMotionPolicy.Full
        assertTrue(TrailerPreview.shouldPlay(focused = true, preview = youtube, motion = full, hasPlayer = true))
        assertFalse(TrailerPreview.shouldPlay(focused = false, preview = youtube, motion = full, hasPlayer = true))
        assertFalse(TrailerPreview.shouldPlay(focused = true, preview = youtube, motion = LanternMotionPolicy.Calm, hasPlayer = true))
        val lowRam = LanternMotionPolicy.decide(calmSetting = false, animatorScale = 1f, lowRamDevice = true)
        assertFalse(TrailerPreview.shouldPlay(focused = true, preview = youtube, motion = lowRam, hasPlayer = true))
        val off = LanternMotionPolicy.decide(calmSetting = false, animatorScale = 1f, lowRamDevice = false, previewSetting = false)
        assertFalse(TrailerPreview.shouldPlay(focused = true, preview = youtube, motion = off, hasPlayer = true))
        assertFalse(TrailerPreview.shouldPlay(focused = true, preview = youtube, motion = full, hasPlayer = false))
    }
}
