package io.github.steffenbb.lanterntv.core.data

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/** Where Lantern keeps small settings; [SharedPreferencesStore] in the app, [MemoryStore] in tests. */
interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String?)
}

class SharedPreferencesStore(private val prefs: SharedPreferences) : KeyValueStore {
    override fun getString(key: String): String? = prefs.getString(key, null)
    override fun putString(key: String, value: String?) {
        prefs.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply()
    }
}

class MemoryStore : KeyValueStore {
    private val map = ConcurrentHashMap<String, String>()
    override fun getString(key: String): String? = map[key]
    override fun putString(key: String, value: String?) {
        if (value == null) map.remove(key) else map[key] = value
    }
}

/** Lantern's own settings, shared by phone and TV. */
class LanternPreferences(private val store: KeyValueStore) {
    private val _spoilerProtection = MutableStateFlow(store.getString(SPOILERS) != "off")

    /**
     * Spoiler protection (on by default): stills of unseen episodes are
     * blurred and their plots hidden until watched or asked for.
     */
    val spoilerProtection: StateFlow<Boolean> = _spoilerProtection.asStateFlow()

    fun setSpoilerProtection(on: Boolean) {
        _spoilerProtection.value = on
        store.putString(SPOILERS, if (on) null else "off")
    }

    private val _themeSongs = MutableStateFlow(store.getString(THEME_SONGS) != "off")

    /**
     * "Titelmelodier" (on by default): a series' theme plays quietly on
     * repeat on its title page (never in Calm mode).
     */
    val themeSongs: StateFlow<Boolean> = _themeSongs.asStateFlow()

    fun setThemeSongs(on: Boolean) {
        _themeSongs.value = on
        store.putString(THEME_SONGS, if (on) null else "off")
    }

    private val _youtubeTrailers = MutableStateFlow(store.getString(YOUTUBE_TRAILERS) != "off")

    /**
     * "Trailere fra YouTube" (on by default): muted trailer previews may use
     * YouTube's embedded player (the hero, the TV detail area).
     */
    val youtubeTrailers: StateFlow<Boolean> = _youtubeTrailers.asStateFlow()

    fun setYoutubeTrailers(on: Boolean) {
        _youtubeTrailers.value = on
        store.putString(YOUTUBE_TRAILERS, if (on) null else "off")
    }

    private val _trailerSound = MutableStateFlow(store.getString(TRAILER_SOUND) != "off")

    /**
     * "Lyd på trailere" (on by default): a trailer preview's sound fades in
     * once it plays (never on a phone with the sound off or on mobile data,
     * where previews do not play at all).
     */
    val trailerSound: StateFlow<Boolean> = _trailerSound.asStateFlow()

    fun setTrailerSound(on: Boolean) {
        _trailerSound.value = on
        store.putString(TRAILER_SOUND, if (on) null else "off")
    }

    private val _primarySubtitleLanguage = MutableStateFlow(store.getString(PRIMARY_SUBTITLE_LANG))

    /**
     * Primary subtitle override for new plays (`"da"`, `"en"`, `"hi"`, `"off"`,
     * or `null` for standard: Danish when app language is Danish, else Hindi).
     */
    val primarySubtitleLanguage: StateFlow<String?> = _primarySubtitleLanguage.asStateFlow()

    fun setPrimarySubtitleLanguage(code: String?) {
        val normalized = code?.takeIf { it.isNotBlank() }
        _primarySubtitleLanguage.value = normalized
        store.putString(PRIMARY_SUBTITLE_LANG, normalized)
    }

    /**
     * Effective primary subtitle language for new plays:
     * - `""` when explicitly set to [SUBTITLE_OFF] (tells AutoSubtitleResolver to disable subtitles)
     * - explicit code (`"da"`, `"en"`, `"hi"`) when chosen
     * - standard by app language (`"da"` for Danish, `"hi"` otherwise) when unset.
     */
    fun effectivePrimarySubtitleLanguage(isDanish: Boolean): String =
        when (val stored = _primarySubtitleLanguage.value) {
            null -> if (isDanish) SUBTITLE_DA else SUBTITLE_HI
            SUBTITLE_OFF -> ""
            else -> stored
        }

    private val _secondarySubtitleLanguage = MutableStateFlow(store.getString(SECONDARY_SUBTITLE_LANG))

    /**
     * Secondary subtitle override for new plays (`"da"`, `"en"`, `"hi"`, `"off"`,
     * or `null` for standard: English).
     */
    val secondarySubtitleLanguage: StateFlow<String?> = _secondarySubtitleLanguage.asStateFlow()

    fun setSecondarySubtitleLanguage(code: String?) {
        val normalized = code?.takeIf { it.isNotBlank() }
        _secondarySubtitleLanguage.value = normalized
        store.putString(SECONDARY_SUBTITLE_LANG, normalized)
    }

    /**
     * Effective secondary subtitle language for new plays:
     * - `null` when explicitly set to [SUBTITLE_OFF]
     * - explicit code (`"da"`, `"en"`, `"hi"`) when chosen
     * - standard `"en"` when unset.
     */
    fun effectiveSecondarySubtitleLanguage(): String? =
        when (val stored = _secondarySubtitleLanguage.value) {
            null -> SUBTITLE_EN
            SUBTITLE_OFF -> null
            else -> stored
        }

    private val _rewindSubtitles = MutableStateFlow(store.getString(REWIND_SUBTITLES) != "off")

    /**
     * Auto-subtitles on skip-back (on by default): temporarily shows primary
     * subtitles for ~12s when rewinding while subtitles are turned off.
     */
    val rewindSubtitles: StateFlow<Boolean> = _rewindSubtitles.asStateFlow()

    fun setRewindSubtitles(on: Boolean) {
        _rewindSubtitles.value = on
        store.putString(REWIND_SUBTITLES, if (on) null else "off")
    }

    companion object {
        const val SUBTITLE_OFF = "off"
        const val SUBTITLE_DA = "da"
        const val SUBTITLE_EN = "en"
        const val SUBTITLE_HI = "hi"

        private const val TRAILER_SOUND = "trailer_sound"
        private const val SPOILERS = "spoiler_protection"
        private const val THEME_SONGS = "theme_songs"
        private const val YOUTUBE_TRAILERS = "youtube_trailers"
        private const val PRIMARY_SUBTITLE_LANG = "primary_subtitle_lang"
        private const val SECONDARY_SUBTITLE_LANG = "secondary_subtitle_lang"
        private const val REWIND_SUBTITLES = "rewind_subtitles"
    }
}

/**
 * The version, audio track and subtitle track a person chose in "Lyd og
 * undertekster". [fileId] is Silo's file id as the contract sends it;
 * [subtitleIndex] is -1 for "Fra" (off). Null fields leave that part to
 * the player.
 */
data class PlaybackChoice(
    val fileId: String? = null,
    val audioIndex: Int? = null,
    val subtitleIndex: Int? = null,
) {
    val isEmpty: Boolean get() = fileId == null && audioIndex == null && subtitleIndex == null

    fun encode(): String = listOf(fileId.orEmpty(), audioIndex?.toString().orEmpty(), subtitleIndex?.toString().orEmpty()).joinToString("|")

    companion object {
        const val SUBTITLES_OFF = -1

        fun decode(text: String?): PlaybackChoice? {
            val parts = text?.split('|') ?: return null
            if (parts.size != 3) return null
            return PlaybackChoice(
                fileId = parts[0].ifEmpty { null },
                audioIndex = parts[1].toIntOrNull(),
                subtitleIndex = parts[2].toIntOrNull(),
            ).takeUnless { it.isEmpty }
        }
    }
}

/** "Lyd og undertekster" remembered per title and profile, on disk (no profile ids: a hash of the key). */
class PlaybackChoices(
    private val store: KeyValueStore,
    private val profile: ProfileScopeTracker,
) {
    fun choice(contentId: String): PlaybackChoice? {
        val k = key(contentId) ?: return null
        return PlaybackChoice.decode(store.getString(k))
    }

    fun remember(contentId: String, choice: PlaybackChoice?) {
        val k = key(contentId) ?: return
        store.putString(k, choice?.takeUnless { it.isEmpty }?.encode())
    }

    private fun key(contentId: String): String? {
        val current = profile.key.value ?: return null
        val owner = PageDiskCache.sha256(current).take(12)
        return "choice:$owner:$contentId"
    }
}
