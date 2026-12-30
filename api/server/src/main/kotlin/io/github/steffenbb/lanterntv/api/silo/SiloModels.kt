package io.github.steffenbb.lanterntv.api.silo

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.JsonPrimitive

// The parts of Silo's /api/v2 answers this service reads (see Silo's
// contracts/api/v2/openapi.json). Everything else is ignored.

@Serializable
data class SiloAccount(
    val id: String = "",
    val username: String,
)

@Serializable
data class SiloProfiles(val items: List<SiloProfile> = emptyList())

@Serializable
data class SiloProfile(
    val id: String,
    val name: String = "",
    @SerialName("is_primary") val isPrimary: Boolean = false,
    /** The profile is PIN-protected: its calls need the profile token (`X-Profile-Token`). */
    @SerialName("has_pin") val hasPin: Boolean = false,
)

@Serializable
data class SiloUserState(
    @SerialName("in_watchlist") val inWatchlist: Boolean = false,
    @SerialName("is_favorite") val isFavorite: Boolean = false,
    @SerialName("not_interested") val notInterested: Boolean = false,
    val played: Boolean = false,
    @SerialName("unplayed_count") val unplayedCount: Int? = null,
    @SerialName("watched_count") val watchedCount: Int? = null,
    /** False when synthesized from SiloWatch (user_data) without a real user_state object. */
    @Transient val watchlistKnown: Boolean = true,
)

@Serializable
data class SiloOverlay(
    val resolution: String? = null,
    val hdr: String? = null,
)

/** CatalogItem: a card as Silo's lists, sections and batch lookups give it. */
@Serializable
data class SiloItem(
    @SerialName("content_id") val contentId: String,
    val type: String? = null,
    val title: String? = null,
    @SerialName("original_title") val originalTitle: String? = null,
    val year: Int? = null,
    val overview: String? = null,
    val genres: List<String> = emptyList(),
    val runtime: Int? = null,
    @SerialName("original_language") val originalLanguage: String? = null,
    @SerialName("content_rating") val contentRating: String? = null,
    @SerialName("added_at") val addedAt: String? = null,
    @SerialName("poster_url") val posterUrl: String? = null,
    @SerialName("poster_thumbhash") val posterThumbhash: String? = null,
    @SerialName("backdrop_url") val backdropUrl: String? = null,
    @SerialName("backdrop_thumbhash") val backdropThumbhash: String? = null,
    @SerialName("logo_url") val logoUrl: String? = null,
    @SerialName("series_id") val seriesId: String? = null,
    @SerialName("series_title") val seriesTitle: String? = null,
    @SerialName("series_backdrop_url") val seriesBackdropUrl: String? = null,
    @SerialName("series_backdrop_thumbhash") val seriesBackdropThumbhash: String? = null,
    @SerialName("series_poster_url") val seriesPosterUrl: String? = null,
    @SerialName("season_number") val seasonNumber: Int? = null,
    @SerialName("episode_number") val episodeNumber: Int? = null,
    @SerialName("position_seconds") val positionSeconds: Double? = null,
    @SerialName("duration_seconds") val durationSeconds: Double? = null,
    @SerialName("play_content_id") val playContentId: String? = null,
    @SerialName("rating_imdb") val ratingImdb: Double? = null,
    @SerialName("rating_tmdb") val ratingTmdb: Double? = null,
    /** Rotten Tomatoes' Tomatometer (critics) and Popcornmeter (audience), percent. */
    @SerialName("rating_rt_critic") val ratingRtCritic: Int? = null,
    @SerialName("rating_rt_audience") val ratingRtAudience: Int? = null,
    /** When the profile's progress last moved: the anchor of a continue watching dismissal. */
    @SerialName("progress_updated_at") val progressUpdatedAt: String? = null,
    val badges: List<String> = emptyList(),
    @SerialName("overlay_summary") val overlay: SiloOverlay? = null,
    @SerialName("user_state") val userState: SiloUserState? = null,
)

@Serializable
data class SiloBatchRequest(val ids: List<String>)

@Serializable
data class SiloBatch(
    val items: List<SiloItem> = emptyList(),
    @SerialName("missing_ids") val missingIds: List<String> = emptyList(),
)

@Serializable
data class SiloSections(val sections: List<SiloSection> = emptyList())

@Serializable
data class SiloSection(
    val id: String,
    @SerialName("section_type") val sectionType: String? = null,
    val title: String? = null,
    val items: List<SiloItem> = emptyList(),
    @SerialName("has_more") val hasMore: Boolean = false,
)

@Serializable
data class SiloWatch(
    @SerialName("duration_seconds") val durationSeconds: Double? = null,
    @SerialName("position_seconds") val positionSeconds: Double? = null,
    @SerialName("is_in_progress") val isInProgress: Boolean = false,
    val played: Boolean = false,
    @SerialName("last_file_id") val lastFileIdRaw: JsonPrimitive? = null,
) {
    val lastFileId: String? get() = lastFileIdRaw?.content?.takeIf { it.isNotBlank() && it != "null" }
}

@Serializable
data class SiloMarker(val start: Double? = null, val end: Double? = null)

@Serializable
data class SiloVideo(
    val site: String? = null,
    @SerialName("site_key") val siteKey: String? = null,
    val kind: String? = null,
    val name: String? = null,
    val language: String? = null,
    @SerialName("is_official") val isOfficial: Boolean = false,
)

@Serializable
data class SiloCast(
    val name: String,
    val character: String? = null,
    @SerialName("person_id") val personId: String? = null,
    @SerialName("tmdb_id") val tmdbId: String? = null,
    @SerialName("photo_url") val photoUrl: String? = null,
)

@Serializable
data class SiloCrew(
    val name: String,
    val job: String? = null,
    @SerialName("person_id") val personId: String? = null,
    @SerialName("tmdb_id") val tmdbId: String? = null,
    @SerialName("photo_url") val photoUrl: String? = null,
)

/** CatalogItemDetail: GET /catalog/items/{id}. */
@Serializable
data class SiloItemDetail(
    @SerialName("content_id") val contentId: String,
    val type: String? = null,
    val title: String? = null,
    @SerialName("original_title") val originalTitle: String? = null,
    val year: Int? = null,
    val overview: String? = null,
    val tagline: String? = null,
    val genres: List<String> = emptyList(),
    val countries: List<String> = emptyList(),
    val runtime: Int? = null,
    @SerialName("content_rating") val contentRating: String? = null,
    @SerialName("original_language") val originalLanguage: String? = null,
    @SerialName("poster_url") val posterUrl: String? = null,
    @SerialName("poster_thumbhash") val posterThumbhash: String? = null,
    @SerialName("backdrop_url") val backdropUrl: String? = null,
    @SerialName("backdrop_thumbhash") val backdropThumbhash: String? = null,
    @SerialName("backdrop_urls") val backdropUrls: List<String> = emptyList(),
    @SerialName("logo_url") val logoUrl: String? = null,
    @SerialName("rating_imdb") val ratingImdb: Double? = null,
    @SerialName("rating_tmdb") val ratingTmdb: Double? = null,
    /** Rotten Tomatoes' Tomatometer (critics) and Popcornmeter (audience), percent. */
    @SerialName("rating_rt_critic") val ratingRtCritic: Int? = null,
    @SerialName("rating_rt_audience") val ratingRtAudience: Int? = null,
    @SerialName("play_content_id") val playContentId: String? = null,
    @SerialName("position_seconds") val positionSeconds: Double? = null,
    @SerialName("duration_seconds") val durationSeconds: Double? = null,
    @SerialName("season_count") val seasonCount: Int? = null,
    val videos: List<SiloVideo> = emptyList(),
    val cast: List<SiloCast> = emptyList(),
    val crew: List<SiloCrew> = emptyList(),
    val intro: SiloMarker? = null,
    val credits: SiloMarker? = null,
    val recap: SiloMarker? = null,
    val preview: SiloMarker? = null,
    @SerialName("user_data") val userData: SiloWatch? = null,
    @SerialName("user_state") val userState: SiloUserState? = null,
    @SerialName("overlay_summary") val overlay: SiloOverlay? = null,
    val versions: List<SiloFileVersion> = emptyList(),
    @SerialName("playback_variants") val playbackVariants: List<SiloPlaybackVariant> = emptyList(),
    val studios: List<String> = emptyList(),
    val networks: List<String> = emptyList(),
    val extras: List<SiloExtra> = emptyList(),
    /** TheTVDB's id (a string on v2; numbers are read too), for Plex's TV themes. */
    @SerialName("tvdb_id") val tvdbIdRaw: JsonPrimitive? = null,
    /** The local theme audio of the item (a season's or episode's may be its series'). */
    val themes: SiloThemes? = null,
) {
    val tvdbId: String? get() = tvdbIdRaw?.content?.trim()?.takeIf { it.isNotEmpty() && it != "null" && it != "0" }
}

/** Silo's ThemeSelection: one owner's ordered theme audio, played through a short-lived grant. */
@Serializable
data class SiloThemes(
    @SerialName("owner_id") val ownerId: String,
    val items: List<SiloTheme> = emptyList(),
)

@Serializable
data class SiloTheme(
    val id: String,
    val title: String? = null,
    @SerialName("duration_seconds") val durationSeconds: Int? = null,
    val container: String? = null,
)

/** One file of an item (Silo's FileVersion). Ids are decimal strings on v2; numbers are read too. */
@Serializable
data class SiloFileVersion(
    @SerialName("file_id") val fileIdRaw: JsonPrimitive? = null,
    @SerialName("edition_raw") val editionRaw: String? = null,
    @SerialName("edition_key") val editionKey: String? = null,
    val resolution: String? = null,
    @SerialName("codec_video") val codecVideo: String? = null,
    @SerialName("codec_audio") val codecAudio: String? = null,
    val hdr: Boolean = false,
    val container: String? = null,
    @SerialName("file_size") val fileSize: Long = 0,
    val duration: Double = 0.0,
    val bitrate: Int = 0,
    @SerialName("video_tracks") val videoTracks: List<SiloVideoTrack> = emptyList(),
    @SerialName("audio_tracks") val audioTracks: List<SiloAudioTrack> = emptyList(),
    @SerialName("effective_audio_track_index") val effectiveAudioTrackIndex: Int? = null,
    @SerialName("subtitle_tracks") val subtitleTracks: List<SiloSubtitleTrack> = emptyList(),
) {
    val fileId: String? get() = fileIdRaw?.content?.takeIf { it.isNotBlank() && it != "null" }
}

@Serializable
data class SiloVideoTrack(
    val index: Int = 0,
    val codec: String? = null,
    @SerialName("dolby_vision") val dolbyVision: String? = null,
    @SerialName("dv_profile") val dolbyVisionProfile: Int? = null,
    val resolution: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val hdr: Boolean = false,
    @SerialName("hdr_format") val hdrFormat: String? = null,
    @SerialName("video_range_type") val videoRangeType: String? = null,
    @SerialName("hdr10_plus") val hdr10Plus: Boolean = false,
)

@Serializable
data class SiloAudioTrack(
    val index: Int = 0,
    val codec: String? = null,
    val channels: Int? = null,
    val layout: String? = null,
    val profile: String? = null,
    val language: String? = null,
    val title: String? = null,
    @SerialName("embedded_title") val embeddedTitle: String? = null,
    @SerialName("default") val isDefault: Boolean = false,
)

@Serializable
data class SiloSubtitleTrack(
    val index: Int = 0,
    val codec: String? = null,
    val language: String? = null,
    val title: String? = null,
    val forced: Boolean = false,
    @SerialName("default") val isDefault: Boolean = false,
    val external: Boolean = false,
    @SerialName("hearing_impaired") val hearingImpaired: Boolean = false,
)

@Serializable
data class SiloPlaybackVariant(
    @SerialName("variant_id") val variantId: String,
    @SerialName("edition_raw") val editionRaw: String? = null,
    @SerialName("default_file_id") val defaultFileIdRaw: JsonPrimitive? = null,
    val parts: List<SiloVariantPart> = emptyList(),
) {
    val defaultFileId: String? get() = defaultFileIdRaw?.content?.takeIf { it.isNotBlank() && it != "null" }
}

@Serializable
data class SiloVariantPart(
    @SerialName("part_index") val partIndex: Int = 0,
    val versions: List<SiloFileVersion> = emptyList(),
)

/** A local extra (trailer, featurette …): plays like any item, by content id. */
@Serializable
data class SiloExtra(
    @SerialName("content_id") val contentId: String,
    val kind: String = "other",
    val title: String? = null,
    @SerialName("duration_seconds") val durationSeconds: Int? = null,
    @SerialName("file_id") val fileIdRaw: JsonPrimitive? = null,
    @SerialName("still_url") val stillUrl: String? = null,
    @SerialName("still_thumbhash") val stillThumbhash: String? = null,
) {
    val fileId: String? get() = fileIdRaw?.content?.takeIf { it.isNotBlank() && it != "null" }
}

@Serializable
data class SiloSeasons(val items: List<SiloSeason> = emptyList())

@Serializable
data class SiloSeason(
    @SerialName("season_number") val seasonNumber: Int,
    val title: String? = null,
    @SerialName("content_id") val contentId: String? = null,
    @SerialName("episode_count") val episodeCount: Int? = null,
    @SerialName("poster_url") val posterUrl: String? = null,
    @SerialName("poster_thumbhash") val posterThumbhash: String? = null,
    @SerialName("is_specials") val isSpecials: Boolean = false,
)

@Serializable
data class SiloEpisodes(val items: List<SiloEpisode> = emptyList())

@Serializable
data class SiloEpisode(
    @SerialName("content_id") val contentId: String,
    @SerialName("episode_number") val episodeNumber: Int = 0,
    @SerialName("season_number") val seasonNumber: Int? = null,
    val title: String? = null,
    val overview: String? = null,
    @SerialName("still_url") val stillUrl: String? = null,
    @SerialName("still_thumbhash") val stillThumbhash: String? = null,
    val runtime: Int? = null,
    @SerialName("air_date") val airDate: String? = null,
    @SerialName("file_id") val fileId: String? = null,
    @SerialName("user_data") val userData: SiloWatch? = null,
)

/** GET /catalog/items/{id}/box-set: `{"box_set": …}`, or `{}` for a movie in no box set. */
@Serializable
data class SiloItemBoxSet(@SerialName("box_set") val boxSet: SiloBoxSet? = null)

@Serializable
data class SiloBoxSet(
    val id: String,
    @SerialName("library_id") val libraryId: String? = null,
    val title: String = "",
    @SerialName("poster_url") val posterUrl: String? = null,
    @SerialName("backdrop_url") val backdropUrl: String? = null,
    @SerialName("movie_count") val movieCount: Int = 0,
    @SerialName("played_count") val playedCount: Int = 0,
    val items: List<SiloItem> = emptyList(),
)
