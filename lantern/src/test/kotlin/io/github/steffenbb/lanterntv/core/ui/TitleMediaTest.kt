package io.github.steffenbb.lanterntv.core.ui

import io.github.steffenbb.lanterntv.api.model.AudioTrackInfo
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Episode
import io.github.steffenbb.lanterntv.api.model.MediaVersion
import io.github.steffenbb.lanterntv.api.model.SubtitleTrackInfo
import io.github.steffenbb.lanterntv.api.model.TitleDetail
import io.github.steffenbb.lanterntv.core.data.MemoryStore
import io.github.steffenbb.lanterntv.core.data.PlaybackChoice
import io.github.steffenbb.lanterntv.core.data.PlaybackChoices
import io.github.steffenbb.lanterntv.core.data.ProfileScopeTracker
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import io.github.steffenbb.lanterntv.core.nav.PlayKind
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class TitleMediaTest {
    private val uhd = MediaVersion(
        fileId = "8812", label = "4K · Dolby Vision · Atmos", default = true,
        formats = listOf("4K", "Dolby Vision", "Atmos"),
        audio = listOf(
            AudioTrackInfo(1, "eng", "English · Dolby Atmos 7.1", default = true),
            AudioTrackInfo(2, "dan", "Dansk · Dolby Digital+ 5.1"),
            AudioTrackInfo(7, "eng", "English · Kommentarspor", commentary = true),
        ),
        subtitles = listOf(
            SubtitleTrackInfo(3, "dan", "Dansk"),
            SubtitleTrackInfo(4, "dan", "Dansk (tvungen)", forced = true),
            SubtitleTrackInfo(5, "eng", "English (SDH)", sdh = true),
            SubtitleTrackInfo(6, "swe", "Svenska"),
            SubtitleTrackInfo(8, "nob", "Norsk"),
        ),
    )
    private val hd = MediaVersion(fileId = "8813", label = "1080p", formats = listOf("5.1"), audio = listOf(AudioTrackInfo(1, "eng", "English")))
    private val detail = TitleDetail(
        card = Card("movie-1", CardKind.MOVIE, "Dune"),
        formats = listOf("4K", "Dolby Vision", "HDR10", "Atmos", "7.1"),
        versions = listOf(hd, uhd),
    )
    private val base = NavIntent.Play("movie-1", PlayKind.MOVIE, 120)

    @Test
    fun theDefaultVersionIsTheOneMarkedDefault() {
        assertEquals("8812", TitleMedia.defaultVersion(detail)?.fileId)
        assertEquals("8813", TitleMedia.version(detail, PlaybackChoice(fileId = "8813"))?.fileId)
        assertEquals("8812", TitleMedia.version(detail, PlaybackChoice(fileId = "gone"))?.fileId)
    }

    @Test
    fun summaryNamesAudioAndOneSubtitlePlusTheRest() {
        val da = TitleMedia.summary(detail, null, "da")
        assertEquals(listOf("Engelsk", "Dansk"), da.audio)
        assertEquals("Dansk", da.subtitle)
        assertEquals(3, da.moreSubtitles) // English, Svensk, Norsk; the forced track is not a language of its own
        val en = TitleMedia.summary(detail, null, "en")
        assertEquals("English", en.subtitle)
        assertEquals(listOf("English", "Danish"), en.audio)
    }

    @Test
    fun formatsFollowTheChosenVersion() {
        assertEquals(detail.formats, TitleMedia.formats(detail, null))
        assertEquals(listOf("5.1"), TitleMedia.formats(detail, PlaybackChoice(fileId = "8813")))
    }

    @Test
    fun theChoiceReachesThePlayer() {
        assertSame(base, TitleMedia.play(base, detail, null))
        val danish = TitleMedia.play(base, detail, PlaybackChoice(audioIndex = 2, subtitleIndex = PlaybackChoice.SUBTITLES_OFF))!!
        assertEquals(8812, danish.fileId, "tracks are named with their file")
        assertEquals(2, danish.audioIndex)
        assertEquals(-1, danish.subtitleIndex)
        assertEquals(120L, danish.resumeSeconds)
        assertTrue(danish.chosen)

        val hdPlay = TitleMedia.play(base, detail, PlaybackChoice(fileId = "8813", audioIndex = 2))!!
        assertEquals(8813, hdPlay.fileId)
        assertNull(hdPlay.audioIndex, "a track the chosen file does not have is dropped")
    }

    @Test
    fun aSeriesPlaysItsEpisodeAsItIs() {
        val series = detail.copy(card = detail.card.copy(kind = CardKind.SERIES))
        val episode = NavIntent.Play("ep-1", PlayKind.EPISODE)
        assertSame(episode, TitleMedia.play(episode, series, PlaybackChoice(audioIndex = 2)))
    }

    @Test
    fun spoilersAreTheUnseenEpisodesAfterTheNextOne() {
        val season = listOf(
            Episode("e1", 1, watched = true),
            Episode("e2", 2),
            Episode("e3", 3),
            Episode("e4", 4, progress = 0.3f),
        )
        assertFalse(TitleMedia.isSpoiler(season[0], season))
        assertFalse(TitleMedia.isSpoiler(season[1], season), "the next one up shows")
        assertTrue(TitleMedia.isSpoiler(season[2], season))
        assertFalse(TitleMedia.isSpoiler(season[3], season), "started is not a spoiler")
        assertTrue(TitleMedia.isSpoiler(Episode("x", 1, spoiler = true), listOf(Episode("x", 1, spoiler = true))))
        // When the server marks spoilers, its marks decide.
        val marked = listOf(Episode("a", 1), Episode("b", 2), Episode("c", 3, spoiler = true))
        assertFalse(TitleMedia.isSpoiler(marked[1], marked))
        assertTrue(TitleMedia.isSpoiler(marked[2], marked))
    }

    @Test
    fun choicesAreRememberedPerTitleAndProfile() = runTest {
        var key: String? = "s|a|p1"
        val tracker = ProfileScopeTracker { key }
        tracker.current()
        val choices = PlaybackChoices(MemoryStore(), tracker)
        choices.remember("movie-1", PlaybackChoice("8813", 2, -1))
        assertEquals(PlaybackChoice("8813", 2, -1), choices.choice("movie-1"))
        assertNull(choices.choice("movie-2"))
        key = "s|a|p2"
        tracker.current()
        assertNull(choices.choice("movie-1"), "another profile has its own")
        key = "s|a|p1"
        tracker.current()
        choices.remember("movie-1", PlaybackChoice())
        assertNull(choices.choice("movie-1"), "automatic forgets it")
    }

    @Test
    fun languageNamesFromCodesOrLabels() {
        assertEquals("Dansk", TitleMedia.languageName("da", null, "da"))
        assertEquals("Norwegian", TitleMedia.languageName("nob", null, "en"))
        assertEquals("Magyar", TitleMedia.languageName("hun", "Magyar · AAC", "da"))
    }
}
