package io.github.steffenbb.lanterntv.api.mapping

import io.github.steffenbb.lanterntv.api.model.AudioTrackInfo
import io.github.steffenbb.lanterntv.api.model.Extra
import io.github.steffenbb.lanterntv.api.model.Markers
import io.github.steffenbb.lanterntv.api.model.MediaVersion
import io.github.steffenbb.lanterntv.api.model.SubtitleTrackInfo
import io.github.steffenbb.lanterntv.api.model.TimeSpan
import io.github.steffenbb.lanterntv.api.model.Trailer
import io.github.steffenbb.lanterntv.api.silo.SiloAudioTrack
import io.github.steffenbb.lanterntv.api.silo.SiloExtra
import io.github.steffenbb.lanterntv.api.silo.SiloFileVersion
import io.github.steffenbb.lanterntv.api.silo.SiloItemDetail
import io.github.steffenbb.lanterntv.api.silo.SiloMarker
import io.github.steffenbb.lanterntv.api.silo.SiloSubtitleTrack
import java.util.Locale

/**
 * Silo's files and tracks as the apps show them: quality chips ("4K", "Dolby
 * Vision", "Atmos", "5.1"), versions with ready-made track labels, skip marks,
 * and local extras.
 */
object Formats {
    /** The chips of the default version (see [MediaVersion.formats]). */
    fun of(detail: SiloItemDetail): List<String> = versions(detail, "da").firstOrNull()?.formats.orEmpty()

    /** Every playable file of a title, the default first; [lang] for the labels. */
    fun versions(detail: SiloItemDetail, lang: String): List<MediaVersion> {
        val files = (detail.versions + detail.playbackVariants.flatMap { v -> v.parts.flatMap { it.versions } })
            .filter { it.fileId != null }
            .distinctBy { it.fileId }
        if (files.isEmpty()) return emptyList()
        val variantOf = buildMap {
            for (variant in detail.playbackVariants) {
                variant.defaultFileId?.let { putIfAbsent(it, variant.variantId) }
                for (part in variant.parts) for (f in part.versions) f.fileId?.let { putIfAbsent(it, variant.variantId) }
            }
        }
        val defaultId = detail.playbackVariants.firstNotNullOfOrNull { it.defaultFileId }?.takeIf { id -> files.any { it.fileId == id } }
            ?: detail.userData?.lastFileId?.takeIf { id -> files.any { it.fileId == id } }
            ?: files.maxByOrNull { quality(it) }!!.fileId
        val mapped = files.map { f ->
            val res = resolution(f)
            val hdr = hdr(f)
            val chips = chips(f)
            val edition = f.editionRaw?.trim()?.ifEmpty { null }
            val label = listOfNotNull(edition, res, hdr?.first(), bestAudio(f.audioTracks)?.let { audioChip(it) })
                .distinct().joinToString(" · ").ifEmpty { f.container?.uppercase() ?: "Version" }
            MediaVersion(
                fileId = f.fileId!!,
                variantId = variantOf[f.fileId],
                label = label,
                edition = edition,
                editionKey = f.editionKey?.trim()?.ifEmpty { null },
                resolution = res,
                hdr = hdr?.first(),
                videoCodec = videoCodec(f.codecVideo?.ifBlank { null } ?: f.videoTracks.firstOrNull()?.codec),
                container = f.container?.ifBlank { null },
                sizeBytes = f.fileSize.takeIf { it > 0 },
                durationSeconds = f.duration.takeIf { it > 0 }?.toLong(),
                bitrate = f.bitrate.takeIf { it > 0 }?.let { if (it > 100_000) it / 1000 else it },
                default = f.fileId == defaultId,
                formats = chips,
                audio = f.audioTracks.map { audioTrack(it, lang, f.effectiveAudioTrackIndex) },
                subtitles = f.subtitleTracks.map { subtitleTrack(it, lang) },
            )
        }
        return mapped.sortedByDescending { it.default }
    }

    private fun quality(f: SiloFileVersion): Int {
        val height = height(f)
        val hdrScore = when (hdr(f)?.first()) {
            "Dolby Vision" -> 3
            "HDR10+" -> 2
            null -> 0
            else -> 1
        }
        return height * 10 + hdrScore
    }

    private fun height(f: SiloFileVersion): Int {
        f.videoTracks.firstOrNull()?.height?.let { if (it > 0) return it }
        val r = (f.resolution ?: f.videoTracks.firstOrNull()?.resolution).orEmpty().lowercase()
        return when {
            r.contains("4k") || r.contains("2160") || r.contains("uhd") -> 2160
            r.contains("1440") -> 1440
            r.contains("1080") -> 1080
            r.contains("720") -> 720
            r.contains("576") -> 576
            r.contains("480") || r == "sd" -> 480
            else -> r.filter { it.isDigit() }.toIntOrNull() ?: 0
        }
    }

    /** "4K", "1080p", "720p", "SD" (by height; widescreen 4K files can be shorter than 2160). */
    fun resolution(f: SiloFileVersion): String? {
        val track = f.videoTracks.firstOrNull()
        val width = track?.width ?: 0
        val h = height(f)
        return when {
            h >= 1600 || width >= 3200 -> "4K"
            h >= 1000 || width >= 1800 -> "1080p"
            h >= 700 || width >= 1200 -> "720p"
            h > 0 -> "SD"
            else -> f.resolution?.ifBlank { null }
        }
    }

    /** The HDR formats of a file, best first: ["Dolby Vision", "HDR10"], or null for SDR. */
    fun hdr(f: SiloFileVersion): List<String>? {
        val v = f.videoTracks.firstOrNull()
        val range = v?.videoRangeType.orEmpty().uppercase()
        val format = v?.hdrFormat.orEmpty().uppercase()
        val found = mutableListOf<String>()
        val dv = (v?.dolbyVision?.isNotBlank() == true) || (v?.dolbyVisionProfile != null) || "DOVI" in range || "DOLBY" in format
        if (dv) found += "Dolby Vision"
        when {
            v?.hdr10Plus == true || "HDR10PLUS" in range || "HDR10+" in format -> found += "HDR10+"
            "HLG" in range || "HLG" in format -> found += "HLG"
            "HDR10" in range || "HDR10" in format || "PQ" in range || "SMPTE" in format -> found += "HDR10"
            (v?.hdr == true || f.hdr) && !dv -> found += "HDR10"
        }
        // Dolby Vision files that also carry an HDR10 base layer
        if (dv && "WITHHDR10" in range && "HDR10" !in found && "HDR10+" !in found) found += "HDR10"
        return found.distinct().ifEmpty { null }
    }

    private fun videoCodec(codec: String?): String? = when (codec?.lowercase()) {
        null, "" -> null
        "hevc", "h265", "h.265" -> "HEVC"
        "h264", "avc", "avc1", "h.264" -> "H.264"
        "av1" -> "AV1"
        "vp9" -> "VP9"
        "mpeg2video" -> "MPEG-2"
        else -> codec.uppercase()
    }

    private fun title(t: SiloAudioTrack) = listOfNotNull(t.title, t.embeddedTitle, t.profile).joinToString(" ").lowercase()

    fun isAtmos(t: SiloAudioTrack) = "atmos" in title(t) || "joc" in title(t)
    private fun isDtsX(t: SiloAudioTrack) = t.codec?.lowercase()?.startsWith("dts") == true && ("dts:x" in title(t) || "dts-x" in title(t) || "dtsx" in title(t))
    private fun isDtsMa(t: SiloAudioTrack) = t.codec?.lowercase()?.startsWith("dts") == true && ("ma" in title(t).split(' ', '-', ':', '/') || "master" in title(t))

    /** "7.1", "5.1", "Stereo", "Mono". */
    fun layout(t: SiloAudioTrack): String? {
        val raw = t.layout?.lowercase().orEmpty()
        return when {
            raw.startsWith("7.1") -> "7.1"
            raw.startsWith("5.1") -> "5.1"
            raw == "stereo" -> "Stereo"
            raw == "mono" -> "Mono"
            else -> when (t.channels) {
                null, 0 -> null
                1 -> "Mono"
                2 -> "Stereo"
                3 -> "2.1"
                6 -> "5.1"
                7 -> "6.1"
                8 -> "7.1"
                else -> "${t.channels - 1}.1"
            }
        }
    }

    private fun audioRank(t: SiloAudioTrack): Int {
        val fmt = when {
            isAtmos(t) -> 6
            isDtsX(t) -> 5
            t.codec?.lowercase() == "truehd" -> 4
            isDtsMa(t) -> 3
            t.codec?.lowercase()?.startsWith("dts") == true -> 2
            t.codec?.lowercase() in setOf("eac3", "ac3", "flac", "pcm_s24le", "pcm_s16le") -> 1
            else -> 0
        }
        return (t.channels ?: 0) * 10 + fmt
    }

    private fun bestAudio(tracks: List<SiloAudioTrack>) = tracks.maxByOrNull { audioRank(it) }

    /** The format chip of a track: "Atmos", "DTS:X", "TrueHD", "DTS-HD MA", or null. */
    private fun audioChip(t: SiloAudioTrack): String? = when {
        isAtmos(t) -> "Atmos"
        isDtsX(t) -> "DTS:X"
        t.codec?.lowercase() == "truehd" -> "TrueHD"
        isDtsMa(t) -> "DTS-HD MA"
        else -> null
    }

    /** A file's chips: 4K, HDR formats, the best audio format and its layout when surround. */
    fun chips(f: SiloFileVersion): List<String> = buildList {
        if (resolution(f) == "4K") add("4K")
        hdr(f)?.let { addAll(it) }
        // The chip for any track (Atmos on the English track counts), the layout of the widest
        val formats = f.audioTracks.mapNotNull { audioChip(it) }
        listOf("Atmos", "DTS:X", "TrueHD", "DTS-HD MA").firstOrNull { it in formats }?.let { add(it) }
        val widest = f.audioTracks.maxByOrNull { it.channels ?: 0 }?.let { layout(it) }
        if (widest == "7.1" || widest == "5.1" || widest == "6.1") add(widest)
    }.distinct()

    private fun codecName(t: SiloAudioTrack): String? = when {
        isAtmos(t) -> "Dolby Atmos"
        isDtsX(t) -> "DTS:X"
        isDtsMa(t) -> "DTS-HD MA"
        else -> when (t.codec?.lowercase()) {
            null, "" -> null
            "truehd" -> "Dolby TrueHD"
            "eac3" -> "Dolby Digital+"
            "ac3" -> "Dolby Digital"
            "dts" -> "DTS"
            "aac" -> "AAC"
            "flac" -> "FLAC"
            "opus" -> "Opus"
            "mp3" -> "MP3"
            "vorbis" -> "Vorbis"
            else -> if (t.codec.startsWith("pcm")) "PCM" else t.codec.uppercase()
        }
    }

    /** A language's name in [lang] ("dan" → "Dansk"), or the code when Java does not know it. */
    fun languageName(code: String?, lang: String): String? {
        val c = code?.trim()?.lowercase()?.ifEmpty { null } ?: return null
        if (c == "und" || c == "unknown") return if (lang == "en") "Unknown" else "Ukendt"
        val name = Locale.forLanguageTag(c).getDisplayLanguage(Locale.forLanguageTag(if (lang == "en") "en" else "da"))
        if (name.isBlank() || name.equals(c, ignoreCase = true)) return c
        return name.replaceFirstChar { it.titlecase(Locale.ROOT) }
    }

    private fun commentary(text: String?) = text?.lowercase()?.let { "comment" in it || "kommentar" in it || "descriptive" in it } == true

    fun audioTrack(t: SiloAudioTrack, lang: String, effective: Int? = null): AudioTrackInfo {
        val language = languageName(t.language, lang)
        val tech = listOfNotNull(codecName(t), layout(t)).joinToString(" ").ifEmpty { null }
        val note = if (commentary(t.title)) t.title?.trim() else null
        val label = listOfNotNull(language ?: t.title?.trim()?.ifEmpty { null } ?: (if (lang == "en") "Track ${t.index}" else "Spor ${t.index}"), tech, note)
            .joinToString(" · ")
        return AudioTrackInfo(
            index = t.index,
            language = t.language?.ifBlank { null },
            label = label,
            codec = t.codec?.ifBlank { null },
            channels = t.channels,
            layout = layout(t),
            atmos = isAtmos(t),
            default = effective?.let { it == t.index } ?: t.isDefault,
            commentary = commentary(t.title),
        )
    }

    fun subtitleTrack(t: SiloSubtitleTrack, lang: String): SubtitleTrackInfo {
        val title = t.title.orEmpty().lowercase()
        val sdh = t.hearingImpaired || "sdh" in title.split(' ', '(', ')', '[', ']', '-') || "hearing" in title || "cc" == title
        val forced = t.forced || "forced" in title || "tvungen" in title
        val name = languageName(t.language, lang) ?: t.title?.trim()?.ifEmpty { null } ?: (if (lang == "en") "Subtitles ${t.index}" else "Undertekster ${t.index}")
        val marks = buildList {
            if (forced) add(if (lang == "en") "forced" else "tvungen")
            if (sdh) add("SDH")
        }
        return SubtitleTrackInfo(
            index = t.index,
            language = t.language?.ifBlank { null },
            label = if (marks.isEmpty()) name else "$name (${marks.joinToString(", ")})",
            codec = t.codec?.ifBlank { null },
            forced = forced,
            sdh = sdh,
            external = t.external,
            default = t.isDefault,
        )
    }

    private fun span(m: SiloMarker?): TimeSpan? {
        val start = m?.start ?: return null
        val end = m.end ?: return null
        return if (end > start && start >= 0) TimeSpan(start, end) else null
    }

    fun markers(detail: SiloItemDetail): Markers? =
        Markers(span(detail.intro), span(detail.credits), span(detail.recap), span(detail.preview))
            .takeIf { it.intro != null || it.credits != null || it.recap != null || it.preview != null }

    fun extra(e: SiloExtra) = Extra(
        contentId = e.contentId,
        kind = e.kind.lowercase().ifBlank { "other" },
        title = e.title?.ifBlank { null },
        durationSeconds = e.durationSeconds,
        fileId = e.fileId,
        still = e.stillUrl,
        thumbHash = e.stillThumbhash,
    )

    /** The local trailer to play: the first "trailer" extra, else a "teaser". */
    fun localTrailer(detail: SiloItemDetail): Trailer? {
        val pick = detail.extras.firstOrNull { it.kind.equals("trailer", ignoreCase = true) }
            ?: detail.extras.firstOrNull { it.kind.equals("teaser", ignoreCase = true) }
            ?: return null
        return Trailer(
            site = "silo",
            key = "",
            name = pick.title?.ifBlank { null },
            contentId = pick.contentId,
            fileId = pick.fileId,
            durationSeconds = pick.durationSeconds,
            still = pick.stillUrl,
        )
    }
}
