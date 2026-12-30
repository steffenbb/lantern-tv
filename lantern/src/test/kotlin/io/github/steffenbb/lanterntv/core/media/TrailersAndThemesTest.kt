package io.github.steffenbb.lanterntv.core.media

import io.github.steffenbb.lanterntv.api.model.ThemeSong
import io.github.steffenbb.lanterntv.api.model.Trailer
import io.github.steffenbb.lanterntv.core.data.LanternPreferences
import io.github.steffenbb.lanterntv.core.data.MemoryStore
import kotlinx.coroutines.test.runTest
import org.siloserver.silo.playback.theme.ThemeGrant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TrailersAndThemesTest {
    private val local = Trailer(site = "silo", contentId = "extra-1", youtubeKey = "dQw4w9WgXcQ")
    private val youtube = Trailer(site = "YouTube", key = "aBcDeFgHiJk")

    @Test
    fun `a YouTube trailer previews through the embed when allowed`() {
        assertEquals(PreviewSource.YouTube("aBcDeFgHiJk"), TrailerPreviews.source(youtube, youtubeAllowed = true))
        assertNull(TrailerPreviews.source(youtube, youtubeAllowed = false))
        assertNull(TrailerPreviews.source(null, youtubeAllowed = true))
    }

    @Test
    fun `a local trailer comes first when the app can play it inline, else its YouTube key`() {
        assertEquals(PreviewSource.Silo("extra-1"), TrailerPreviews.source(local, youtubeAllowed = true, siloInline = true))
        assertEquals(PreviewSource.YouTube("dQw4w9WgXcQ"), TrailerPreviews.source(local, youtubeAllowed = true))
        assertNull(TrailerPreviews.source(local.copy(youtubeKey = null), youtubeAllowed = true))
        assertNull(TrailerPreviews.source(local, youtubeAllowed = false))
    }

    @Test
    fun `only real YouTube ids go into the embed page`() {
        assertTrue(TrailerPreviews.isYouTubeKey("aBcDeFgHi-_"))
        assertFalse(TrailerPreviews.isYouTubeKey("short"))
        assertFalse(TrailerPreviews.isYouTubeKey("aBcDeFgH';x"))
        assertNull(TrailerPreviews.source(Trailer(key = "x'</script>"), youtubeAllowed = true))
    }

    @Test
    fun `the embed is muted, autoplaying, without controls, looping and identifies the app`() {
        val html = TrailerPreviews.embedHtml("aBcDeFgHiJk")
        listOf("mute:1", "autoplay:1", "controls:0", "loop:1", "playlist:'aBcDeFgHiJk'", "origin:'https://io.github.steffenbb.lanterntv'", "Hyg.state", "Hyg.error")
            .forEach { assertTrue(it in html, it) }
    }

    @Test
    fun `the pooled player starts without a video and switches with the IFrame API`() {
        val html = TrailerPreviews.pooledEmbedHtml()
        listOf("mute:1", "controls:0", "loadVideoById", "cueVideoById", "pauseVideo", "stopVideo", "origin:'https://io.github.steffenbb.lanterntv'", "Hyg.state(e.data,cur", "Hyg.error")
            .forEach { assertTrue(it in html, it) }
        assertFalse("videoId:'" in html)
    }

    @Test
    fun `the pooled player covers its view in pixels and fades sound in`() {
        val html = TrailerPreviews.pooledEmbedHtml()
        // Sized from the view's size, never CSS viewport units (older TV WebViews mis-size them)
        listOf("function hygFit(w,h)", "addEventListener('resize'", "W*9/16", "H*16/9").forEach { assertTrue(it in html, it) }
        listOf("100vw", "177.78vh", "translate(").forEach { assertFalse(it in html, it) }
        // Sound: muted until playing, then unmuted at 0 and raised to the target over the fade
        listOf("hygLoad(k,withSound,vol)", "unMute()", "setVolume(0)", "target*i/steps", "target=${TrailerPreviews.SOUND_VOLUME}")
            .forEach { assertTrue(it in html, it) }
        assertFalse("100vw" in TrailerPreviews.embedHtml("aBcDeFgHiJk"))
    }

    @Test
    fun `phones never autoplay on mobile data, in Calm mode or on low-RAM devices`() {
        assertTrue(TrailerPreviews.phoneAllowed(youtubeSetting = true, calm = false, lowRam = false, metered = false))
        assertFalse(TrailerPreviews.phoneAllowed(youtubeSetting = true, calm = false, lowRam = false, metered = true))
        assertFalse(TrailerPreviews.phoneAllowed(youtubeSetting = true, calm = true, lowRam = false, metered = false))
        assertFalse(TrailerPreviews.phoneAllowed(youtubeSetting = true, calm = false, lowRam = true, metered = false))
        assertFalse(TrailerPreviews.phoneAllowed(youtubeSetting = false, calm = false, lowRam = false, metered = false))
    }

    @Test
    fun `a YouTube theme goes to the YouTube player, not the audio player`() {
        val theme = ThemeSong(site = "youtube", themeId = "uXZd_W5B7N0")
        assertEquals("uXZd_W5B7N0", ThemeSongs.youtubeKey(theme))
        assertNull(ThemeSongs.selection(theme))
        assertNull(ThemeSongs.youtubeKey(ThemeSong(site = "youtube", themeId = "x'</script>")))
        assertNull(ThemeSongs.youtubeKey(ThemeSong(site = "silo", ownerId = "series-1", themeId = "t1")))
    }

    @Test
    fun `Silo's theme plays through its grant, Plex's as a plain URL`() = runTest {
        val silo = ThemeSongs.selection(ThemeSong(site = "silo", ownerId = "series-1", themeId = "t1"))!!
        assertEquals("series-1", silo.ownerId)
        assertEquals("t1", silo.items.single().id)
        val plex = ThemeSongs.selection(ThemeSong(site = "plex", url = "https://tvthemes.plexapp.com/81189.mp3"))!!
        assertEquals(ThemeSongs.EXTERNAL_OWNER, plex.ownerId)

        val asked = mutableListOf<String>()
        val siloGrant: suspend (String, String) -> ThemeGrant? = { owner, id -> asked += "$owner/$id"; ThemeGrant("https://silo/grant", false) }
        assertEquals("https://tvthemes.plexapp.com/81189.mp3", ThemeSongs.grant(plex.ownerId, plex.items.single().id, siloGrant)?.url)
        assertTrue(asked.isEmpty())
        assertEquals("https://silo/grant", ThemeSongs.grant("series-1", "t1", siloGrant)?.url)
        assertEquals(listOf("series-1/t1"), asked)
    }

    @Test
    fun `nothing playable, Calm mode or the setting off plays no theme`() {
        assertNull(ThemeSongs.selection(null))
        assertNull(ThemeSongs.selection(ThemeSong(site = "silo", ownerId = "", themeId = "t1")))
        assertNull(ThemeSongs.selection(ThemeSong(site = "plex", url = "ftp://x/1.mp3")))
        val theme = ThemeSong(site = "plex", url = "https://tvthemes.plexapp.com/1.mp3")
        assertTrue(ThemeSongs.shouldPlay(setting = true, calm = false, theme = theme))
        assertFalse(ThemeSongs.shouldPlay(setting = true, calm = true, theme = theme))
        assertFalse(ThemeSongs.shouldPlay(setting = false, calm = false, theme = theme))
        assertFalse(ThemeSongs.shouldPlay(setting = true, calm = false, theme = null))
    }

    @Test
    fun `Titelmelodier and Trailere fra YouTube are on by default and remembered`() {
        val store = MemoryStore()
        val prefs = LanternPreferences(store)
        assertTrue(prefs.themeSongs.value)
        assertTrue(prefs.youtubeTrailers.value)
        prefs.setThemeSongs(false)
        prefs.setYoutubeTrailers(false)
        val again = LanternPreferences(store)
        assertFalse(again.themeSongs.value)
        assertFalse(again.youtubeTrailers.value)
        again.setThemeSongs(true)
        assertTrue(LanternPreferences(store).themeSongs.value)
    }
}
