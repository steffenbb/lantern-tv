package io.github.steffenbb.lanterntv.api.model

import kotlinx.serialization.Serializable

/**
 * A title's page: the [card] (as on a row) plus everything the detail screen
 * shows. Put together from Lantern Track (taste, friends, cast) and Silo
 * (artwork, trailer, progress, seasons); either side may be missing, so every
 * field beyond [card] is optional.
 */
@Serializable
data class TitleDetail(
    val card: Card,
    val overview: String? = null,
    val tagline: String? = null,
    val genres: List<String> = emptyList(),
    val runtimeMinutes: Int? = null,
    /** Danish age rating ("A", "7", "11", "15") or the source's own. */
    val ageRating: String? = null,
    val countries: List<String> = emptyList(),
    val cast: List<Person> = emptyList(),
    val directors: List<Person> = emptyList(),
    /** Creators, writers, screenplay, story, and showrunners. */
    val creators: List<Person> = emptyList(),
    val collection: CollectionRef? = null,
    val friendsActivity: List<FriendActivity> = emptyList(),
    val mine: MyState? = null,
    val moreLikeThis: List<Card> = emptyList(),
    /** Every backdrop Silo has, best first, for a slowly changing hero. */
    val backdrops: List<String> = emptyList(),
    /** First official YouTube trailer. */
    val trailer: Trailer? = null,
    /** What "Afspil" plays: the movie, or the series' next episode. */
    val playContentId: String? = null,
    /** Where playback resumes, when the title (or next episode) was started. */
    val resumeSeconds: Long? = null,
    val seasons: List<SeasonSummary> = emptyList(),
    /** False when Silo does not have it for this profile (Lantern Track only). */
    val inSilo: Boolean = true,
    val notForMe: Boolean = false,
    val inWatchlist: Boolean = false,
    /** Which upstreams answered ("silo", "lanterntrack"), for diagnostics. */
    val sources: List<String> = emptyList(),
    // Wave 1 -------------------------------------------------------------
    /**
     * Quality chips for the best version, in display order: "4K", "Dolby
     * Vision", "HDR10+", "HDR10", "HLG", "Atmos", "DTS:X", "TrueHD",
     * "DTS-HD MA", "7.1", "5.1". Texts, not keys: draw them as they are.
     */
    val formats: List<String> = emptyList(),
    /**
     * The files (editions, qualities) "Afspil" can play, the default first.
     * Pass [MediaVersion.fileId] and the chosen track indexes to the player.
     * Empty for series (their episodes carry the files).
     */
    val versions: List<MediaVersion> = emptyList(),
    /** Intro, credits, recap and preview marks of what "Afspil" plays, for skip buttons. */
    val markers: Markers? = null,
    /** Production companies (films) with TMDB logos when Lantern Track knows them. */
    val studios: List<BrandRef> = emptyList(),
    /** TV networks (series). */
    val networks: List<BrandRef> = emptyList(),
    /** Local extras on the server: trailers, featurettes, behind the scenes … */
    val extras: List<Extra> = emptyList(),
    /**
     * The film series this film belongs to as one row: style
     * [Style.COLLECTION], [Row.seed] the series card (kind
     * [CardKind.COLLECTION]), subtitle "3 af 8 set", items every film in
     * order (films not on the server are request cards, id
     * "request-movie-<tmdb id>").
     */
    val collectionRow: Row? = null,
    /** Everything the user tracks about the title (Lantern Track). */
    val tracking: TrackingState? = null,
    /** True when the user follows the title for calendar reminders. */
    val following: Boolean = false,
    // Wave 3 -------------------------------------------------------------
    /** The book the title is based on, when Lantern Track knows it. */
    val book: BookAdaptation? = null,
    /**
     * The title's ratings in full, in display order: Rotten Tomatoes critics
     * and audience, IMDb, TMDB, Trakt. The card's [Card.rating] has the same
     * numbers in short.
     */
    val externalRatings: List<ExternalRating> = emptyList(),
    // Trailers and themes ------------------------------------------------
    /**
     * The theme song the title page may play quietly on repeat: Silo's own
     * theme first ([ThemeSong.site] "silo", played through Silo's theme
     * grant), else Plex's public TV theme for a series ("plex", a plain
     * [ThemeSong.url] the app streams). Null when there is none.
     */
    val theme: ThemeSong? = null,
    /** Keywords from Lantern Track, when available. */
    val keywords: List<String> = emptyList(),
    /** Original language (ISO 639-1), when known. */
    val language: String? = null,
)

/**
 * One site's rating of a title. [source]: "rt_critics", "rt_audience",
 * "imdb", "tmdb", "trakt" (unknown ones may come later: skip them). [value]
 * is on the site's own scale: percent for Rotten Tomatoes and Trakt, 0–10
 * for IMDb and TMDB.
 */
@Serializable
data class ExternalRating(
    val source: String,
    val value: Float,
    val votes: Int? = null,
    /** Rotten Tomatoes: "fresh" or "rotten" (critics); "upright" or "spilled" (audience). */
    val state: String? = null,
)

/**
 * A title's theme song. "silo": play [themeId] of [ownerId] with Silo's
 * theme grant (`POST /api/v2/catalog/items/{ownerId}/themes/{themeId}/playback`);
 * "plex": stream [url] (an MP3 of up to 30 s; nothing is stored).
 */
@Serializable
data class ThemeSong(
    val site: String,
    val url: String? = null,
    val ownerId: String? = null,
    val themeId: String? = null,
)

/**
 * One playable file of a title. [fileId] is Silo's file id (a decimal
 * string), as Silo's playback takes it; [variantId] Silo's playback variant
 * when the file belongs to one (editions, multi-part films).
 */
@Serializable
data class MediaVersion(
    val fileId: String,
    val variantId: String? = null,
    /** "4K · Dolby Vision · Atmos", or the edition: "Director's Cut · 4K". */
    val label: String,
    /** "Director's Cut", "Extended" … when the file is an edition. */
    val edition: String? = null,
    /** Canonical edition key from Silo, when known. */
    val editionKey: String? = null,
    /** "4K", "1080p", "720p", "SD". */
    val resolution: String? = null,
    /** "Dolby Vision", "HDR10+", "HDR10", "HLG"; null for SDR. */
    val hdr: String? = null,
    /** "HEVC", "H.264", "AV1" … */
    val videoCodec: String? = null,
    val container: String? = null,
    val sizeBytes: Long? = null,
    val durationSeconds: Long? = null,
    /** Kbit/s. */
    val bitrate: Int? = null,
    /** True for the version "Afspil" picks. */
    val default: Boolean = false,
    /** The same chips as [TitleDetail.formats], for this file. */
    val formats: List<String> = emptyList(),
    val audio: List<AudioTrackInfo> = emptyList(),
    val subtitles: List<SubtitleTrackInfo> = emptyList(),
)

/** An audio track; [index] is the stream index the player takes. */
@Serializable
data class AudioTrackInfo(
    val index: Int,
    /** ISO 639 code as Silo has it ("dan", "en"). */
    val language: String? = null,
    /** Ready to show: "Dansk · Dolby Atmos 7.1", "English · AAC Stereo". */
    val label: String,
    /** "eac3", "truehd", "dts", "aac" … */
    val codec: String? = null,
    val channels: Int? = null,
    /** "5.1", "7.1", "Stereo", "Mono". */
    val layout: String? = null,
    val atmos: Boolean = false,
    val default: Boolean = false,
    /** True for audio description / commentary tracks when the title says so. */
    val commentary: Boolean = false,
)

/** A subtitle track; [index] is the stream index the player takes. */
@Serializable
data class SubtitleTrackInfo(
    val index: Int,
    val language: String? = null,
    /** Ready to show: "Dansk", "English (SDH)", "Dansk (tvungen)". */
    val label: String,
    /** "subrip", "ass", "pgs" … */
    val codec: String? = null,
    val forced: Boolean = false,
    /** For the deaf and hard of hearing. */
    val sdh: Boolean = false,
    /** A sidecar file next to the video rather than inside it. */
    val external: Boolean = false,
    val default: Boolean = false,
)

/** Skip-button marks, in seconds from the start of the file. */
@Serializable
data class Markers(
    val intro: TimeSpan? = null,
    val credits: TimeSpan? = null,
    val recap: TimeSpan? = null,
    /** "Næste gang" previews at the end of an episode. */
    val preview: TimeSpan? = null,
)

@Serializable
data class TimeSpan(val startSeconds: Double, val endSeconds: Double)

/**
 * A studio or TV network. [id] is "company-<tmdb id>" or "network-<tmdb id>"
 * (what [Action.OpenBrand] and GET /v1/brands/{id} take); null when only the
 * name is known (no brand page then).
 */
@Serializable
data class BrandRef(
    val id: String? = null,
    val name: String,
    /** Transparent PNG/SVG logo from TMDB, when known. */
    val logo: String? = null,
)

/**
 * A local extra on the server. Plays like any title: hand [contentId] (and
 * [fileId]) to the Silo player.
 */
@Serializable
data class Extra(
    val contentId: String,
    /** "trailer", "teaser", "featurette", "behind_the_scenes", "deleted_scene", "interview", "short", "scene", "other". */
    val kind: String,
    val title: String? = null,
    val durationSeconds: Int? = null,
    val fileId: String? = null,
    /** 16:9 still. */
    val still: String? = null,
    val thumbHash: String? = null,
)

/** The book a title is based on (Lantern Track's adaptations). */
@Serializable
data class BookAdaptation(
    val title: String,
    val author: String? = null,
    val year: Int? = null,
    val cover: String? = null,
    /** Open Library work id, when known ("OL123W"). */
    val workId: String? = null,
)

@Serializable
data class Person(
    val id: String? = null,
    val name: String,
    val character: String? = null,
    val photo: String? = null,
)

/**
 * One entry a person: someone credited twice (two roles, a voice and a face)
 * keeps the first place, with the characters joined ("Anna / Fortæller").
 * Rows key people by [Person.id], so a repeated id would break them. People
 * without an id are kept as they are.
 */
fun List<Person>.mergedById(): List<Person> {
    val byId = LinkedHashMap<String, Person>()
    val out = ArrayList<Any>(size)
    for (person in this) {
        val id = person.id
        if (id == null) {
            out += person
            continue
        }
        val seen = byId[id]
        if (seen == null) {
            byId[id] = person
            out += id
        } else {
            val roles = listOfNotNull(seen.character, person.character).flatMap { it.split(" / ") }.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            byId[id] = seen.copy(character = roles.joinToString(" / ").ifEmpty { null }, photo = seen.photo ?: person.photo)
        }
    }
    return out.map { if (it is String) byId.getValue(it) else it as Person }
}

@Serializable
data class CollectionRef(
    val id: String,
    val name: String,
    /** Films of the series the user has seen, and how many there are. */
    val seen: Int? = null,
    val total: Int? = null,
    /** The first unseen film other than this one (a content id, or "request-movie-<tmdb>"). */
    val nextId: String? = null,
    val poster: String? = null,
    val backdrop: String? = null,
)

@Serializable
data class FriendActivity(
    val name: String,
    val rating: Float? = null,
    /** Lantern Track status: "Completed", "In progress", "Planning" … */
    val status: String? = null,
)

/** The user's own score (0–10) and tracking status. */
@Serializable
data class MyState(
    val score: Float? = null,
    val status: String? = null,
)

/**
 * A trailer. A YouTube one has [site] "YouTube" and [key]; a local one, a
 * file on the server, has [site] "silo", [contentId] (and [fileId]) to play
 * with the Silo player, muted for previews, and [key] empty.
 */
@Serializable
data class Trailer(
    val site: String = "YouTube",
    val key: String = "",
    val name: String? = null,
    val contentId: String? = null,
    val fileId: String? = null,
    val durationSeconds: Int? = null,
    val still: String? = null,
    /**
     * The title's YouTube trailer alongside a local one, for clients that
     * cannot play the local file inline (a muted preview through YouTube's
     * embedded player). Null on YouTube trailers: [key] is that.
     */
    val youtubeKey: String? = null,
) {
    val isLocal: Boolean get() = contentId != null

    /** The YouTube video a muted preview can embed: [key] of a YouTube trailer, else [youtubeKey]. */
    val previewYouTubeKey: String?
        get() = if (site.equals("YouTube", ignoreCase = true)) key.ifBlank { null } else youtubeKey?.ifBlank { null }
}

@Serializable
data class SeasonSummary(
    val number: Int,
    val name: String? = null,
    val episodeCount: Int? = null,
    val poster: String? = null,
    val thumbHash: String? = null,
    val contentId: String? = null,
)

/** GET /v1/titles/{id}/seasons/{n}. */
@Serializable
data class SeasonEpisodes(
    val seriesId: String,
    val number: Int,
    val episodes: List<Episode>,
    /** "Previously on": a short recap of the season before, when Lantern Track has one. */
    val recap: String? = null,
    /** Episodes of the season the user has seen, by Lantern Track's tracking. */
    val watchedCount: Int? = null,
)

@Serializable
data class Episode(
    val id: String,
    val number: Int,
    val title: String? = null,
    val overview: String? = null,
    val still: String? = null,
    val thumbHash: String? = null,
    val runtimeMinutes: Int? = null,
    /** "2024-03-01". */
    val airDate: String? = null,
    /** 0.0–1.0; 1.0 when played. */
    val progress: Float? = null,
    val watched: Boolean = false,
    val resumeSeconds: Long? = null,
    /**
     * True when the user has not seen the episode yet and it lies beyond the
     * next one up: blur the still and hide the plot until asked.
     */
    val spoiler: Boolean = false,
    /** Media file id when Silo supplies it, enabling direct episode downloads. */
    val fileId: String? = null,
)

/** Why a title is suggested (GET /v1/titles/{id}/why). */
@Serializable
data class Why(
    val id: String,
    val match: Int? = null,
    /** Short reasons: "Nordisk krimi", "Mads Mikkelsen". */
    val points: List<String> = emptyList(),
    /** The liked title it is most like. */
    val like: WhyTitle? = null,
    /** A title people who liked yours also liked. */
    val also: WhyTitle? = null,
    val friends: WhyFriends? = null,
    /** TMDB average, 0–10. */
    val rating: Float? = null,
    val votes: Int? = null,
    val picked: Boolean = false,
    /** One AI-written sentence, with ?ai=1 (may be null even then). */
    val sentence: String? = null,
)

@Serializable
data class WhyTitle(
    val id: String,
    val title: String,
    val year: Int? = null,
    val poster: String? = null,
)

@Serializable
data class WhyFriends(
    val average: Float,
    val names: List<String> = emptyList(),
)
