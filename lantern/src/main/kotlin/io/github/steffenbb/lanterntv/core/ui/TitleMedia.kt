package io.github.steffenbb.lanterntv.core.ui

import io.github.steffenbb.lanterntv.api.model.AudioTrackInfo
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Episode
import io.github.steffenbb.lanterntv.api.model.MediaVersion
import io.github.steffenbb.lanterntv.api.model.SubtitleTrackInfo
import io.github.steffenbb.lanterntv.api.model.TitleDetail
import io.github.steffenbb.lanterntv.core.data.PlaybackChoice
import io.github.steffenbb.lanterntv.core.nav.NavIntent

/** "Lyd: Dansk, Engelsk · Undertekster: Dansk +3" as parts; the screens add the words. */
data class TrackSummary(
    val audio: List<String>,
    /** The subtitle shown by name (the person's language first). */
    val subtitle: String?,
    /** How many other subtitle languages there are ("+3"). */
    val moreSubtitles: Int,
) {
    val isEmpty: Boolean get() = audio.isEmpty() && subtitle == null
}

/**
 * Versions, tracks, format chips and the play intent of a title page, from
 * [TitleDetail.versions] and the person's [PlaybackChoice]. Pure, so phone
 * and TV draw the same thing.
 */
object TitleMedia {
    /** The version "Afspil" plays without a choice. */
    fun defaultVersion(detail: TitleDetail): MediaVersion? =
        detail.versions.firstOrNull { it.default } ?: detail.versions.firstOrNull()

    /** The chosen version, else the default. A choice for a file that is gone is ignored. */
    fun version(detail: TitleDetail, choice: PlaybackChoice?): MediaVersion? =
        choice?.fileId?.let { id -> detail.versions.firstOrNull { it.fileId == id } } ?: defaultVersion(detail)

    /** The audio track that will play: the chosen one, else the version's default, else its first. */
    fun audio(version: MediaVersion?, choice: PlaybackChoice?): AudioTrackInfo? {
        val tracks = version?.audio.orEmpty()
        return choice?.audioIndex?.let { i -> tracks.firstOrNull { it.index == i } }
            ?: tracks.firstOrNull { it.default } ?: tracks.firstOrNull()
    }

    /** The chosen subtitle track; null for "Automatisk" (and for off: see [subtitlesOff]). */
    fun subtitle(version: MediaVersion?, choice: PlaybackChoice?): SubtitleTrackInfo? {
        val index = choice?.subtitleIndex ?: return null
        return version?.subtitles.orEmpty().firstOrNull { it.index == index }
    }

    fun subtitlesOff(choice: PlaybackChoice?): Boolean = choice?.subtitleIndex == PlaybackChoice.SUBTITLES_OFF

    /** The format chips ("4K", "Dolby Vision", "Atmos") of the version that will play. */
    fun formats(detail: TitleDetail, choice: PlaybackChoice?): List<String> {
        val version = version(detail, choice)
        return version?.formats?.takeIf { it.isNotEmpty() && choice?.fileId != null } ?: detail.formats.ifEmpty { version?.formats.orEmpty() }
    }

    /** Whether the "Lyd og undertekster" panel has anything to choose. */
    fun hasChoices(detail: TitleDetail): Boolean =
        detail.versions.size > 1 || detail.versions.any { it.audio.size > 1 || it.subtitles.isNotEmpty() }

    /** The languages of the version that will play: every audio language, one subtitle language and a count. */
    fun summary(detail: TitleDetail, choice: PlaybackChoice?, lang: String): TrackSummary {
        val version = version(detail, choice) ?: return TrackSummary(emptyList(), null, 0)
        val audio = version.audio.filterNot { it.commentary }
            .map { languageName(it.language, it.label, lang) }
            .distinct()
        val subtitleNames = version.subtitles.filterNot { it.forced }
            .map { languageName(it.language, it.label, lang) }
            .distinct()
        val own = ownLanguageName(lang)
        val first = subtitleNames.firstOrNull { it.equals(own, ignoreCase = true) } ?: subtitleNames.firstOrNull()
        return TrackSummary(audio, first, (subtitleNames.size - 1).coerceAtLeast(0))
    }

    /**
     * What "Afspil" plays with the choice applied: a film's chosen file and
     * tracks. A series plays the next episode, whose files are its own, so
     * the choice does not apply.
     */
    fun play(base: NavIntent.Play?, detail: TitleDetail, choice: PlaybackChoice?): NavIntent.Play? {
        if (base == null || choice == null || choice.isEmpty || detail.versions.isEmpty()) return base
        if (detail.card.kind != CardKind.MOVIE) return base
        val version = version(detail, choice) ?: return base
        val fileId = choice.fileId?.takeIf { it == version.fileId }?.toIntOrNull()
        val audio = choice.audioIndex?.takeIf { i -> version.audio.any { it.index == i } }
        val subtitle = choice.subtitleIndex?.takeIf { i -> i == PlaybackChoice.SUBTITLES_OFF || version.subtitles.any { it.index == i } }
        // Tracks belong to a file: name the file whenever a track is chosen.
        val file = fileId ?: if (audio != null || subtitle != null) version.fileId.toIntOrNull() else null
        return base.copy(fileId = file, audioIndex = audio, subtitleIndex = subtitle)
    }

    /**
     * Spoiler protection: an unseen episode beyond the next one up keeps
     * its still blurred and its plot hidden. The server marks them
     * ([Episode.spoiler]); without its mark, every unseen episode after the
     * first unseen one of the season counts.
     */
    fun isSpoiler(episode: Episode, season: List<Episode>): Boolean {
        if (episode.watched || (episode.progress ?: 0f) > 0f) return false
        // A server that marks spoilers marks at least one in a season that has any: trust it.
        if (season.any { it.spoiler }) return episode.spoiler
        if (episode.spoiler) return true
        val next = season.indexOfFirst { !it.watched }
        val at = season.indexOf(episode)
        return next >= 0 && at > next
    }

    /** A language's name in the app's language; [label]'s first part when the code is unknown. */
    fun languageName(code: String?, label: String?, lang: String): String {
        val key = code?.lowercase()?.let { ALIASES[it] ?: it }
        val names = key?.let { NAMES[it] }
        if (names != null) return if (lang == "en") names.second else names.first
        val fromLabel = label?.substringBefore(" · ")?.substringBefore(" (")?.trim()?.takeIf { it.isNotEmpty() }
        return fromLabel ?: code?.uppercase() ?: "?"
    }

    private fun ownLanguageName(lang: String): String = if (lang == "en") "English" else "Dansk"

    /** ISO 639-2 (B and T) and 639-1 codes to one key. */
    private val ALIASES = mapOf(
        "da" to "dan", "en" to "eng", "sv" to "swe", "no" to "nor", "nb" to "nor", "nob" to "nor", "nn" to "nor", "nno" to "nor",
        "de" to "ger", "deu" to "ger", "fr" to "fre", "fra" to "fre", "es" to "spa", "it" to "ita", "fi" to "fin",
        "nl" to "dut", "nld" to "dut", "is" to "ice", "isl" to "ice", "ja" to "jpn", "ko" to "kor", "zh" to "chi", "zho" to "chi",
        "pl" to "pol", "pt" to "por", "ru" to "rus", "tr" to "tur", "ar" to "ara", "hi" to "hin",
    )

    /** Danish and English names. */
    private val NAMES = mapOf(
        "dan" to ("Dansk" to "Danish"),
        "eng" to ("Engelsk" to "English"),
        "swe" to ("Svensk" to "Swedish"),
        "nor" to ("Norsk" to "Norwegian"),
        "ger" to ("Tysk" to "German"),
        "fre" to ("Fransk" to "French"),
        "spa" to ("Spansk" to "Spanish"),
        "ita" to ("Italiensk" to "Italian"),
        "fin" to ("Finsk" to "Finnish"),
        "dut" to ("Hollandsk" to "Dutch"),
        "ice" to ("Islandsk" to "Icelandic"),
        "jpn" to ("Japansk" to "Japanese"),
        "kor" to ("Koreansk" to "Korean"),
        "chi" to ("Kinesisk" to "Chinese"),
        "pol" to ("Polsk" to "Polish"),
        "por" to ("Portugisisk" to "Portuguese"),
        "rus" to ("Russisk" to "Russian"),
        "tur" to ("Tyrkisk" to "Turkish"),
        "ara" to ("Arabisk" to "Arabic"),
        "hin" to ("Hindi" to "Hindi"),
    )
}
