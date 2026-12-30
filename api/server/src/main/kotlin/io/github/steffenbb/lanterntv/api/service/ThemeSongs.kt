package io.github.steffenbb.lanterntv.api.service

import com.github.benmanes.caffeine.cache.Ticker
import io.github.steffenbb.lanterntv.api.cache.TtlCache
import io.github.steffenbb.lanterntv.api.model.ThemeSong
import io.github.steffenbb.lanterntv.api.silo.SiloItemDetail
import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.get
import io.ktor.client.request.head
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import org.slf4j.LoggerFactory
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

/**
 * A title's theme song: Silo's own theme (a `theme.mp3` beside the series'
 * files) first, then ThemerrDB's YouTube theme by TMDB id (played in the
 * app's YouTube player, never stored), else for a series Plex's TV theme by TheTVDB id
 * (`https://tvthemes.plexapp.com/<tvdb id>.mp3`, MP3s of up to 30 s). The
 * app streams it; nothing is stored here.
 *
 * Plex's file is checked with a HEAD request and the answer kept: found for
 * 7 days, missing (404/410) for 7 days. Any other answer (Cloudflare's 403
 * to data-centre addresses, 5xx, a timeout) is "unknown" for an hour and
 * the URL is still offered: the app plays it from the person's own network,
 * and a missing file just stays silent.
 */
class ThemeSongs(
    private val http: HttpClient,
    /** Plex's theme service; blank turns Plex themes off. */
    private val plexBase: String,
    ticker: Ticker = Ticker.systemTicker(),
    /** ThemerrDB's database (`<base>/movies|tv_shows/themoviedb/<tmdb id>.json`); blank turns it off. */
    private val themerrBase: String = "",
) {
    private val log = LoggerFactory.getLogger(ThemeSongs::class.java)
    private val known = TtlCache<String, Found>(ttl = 7.days, maxSize = 20_000, ticker = ticker)
    private val unknown = TtlCache<String, Found>(ttl = 1.hours, maxSize = 5_000, ticker = ticker)
    private val plexInFlight = io.github.steffenbb.lanterntv.api.cache.Coalescer<String, Found>()

    private enum class Found { YES, NO, UNKNOWN }

    companion object {
        /** The title page waits this long at most for Plex's or ThemerrDB's answer. */
        const val CHECK_TIMEOUT_MS = 1_500L

        private val YouTubeId = Regex("""^[A-Za-z0-9_-]{11}$""")
        private val ThemeUrl = Regex(""""youtube_theme_url"\s*:\s*"([^"]+)"""")

        /** The video id of ThemerrDB's `youtube_theme_url` ("https://www.youtube.com/watch?v=<id>"), when it is one. */
        fun youtubeKey(json: String): String? {
            val url = ThemeUrl.find(json)?.groupValues?.get(1) ?: return null
            val id = Regex("""(?:[?&]v=|youtu\.be/|/embed/)([A-Za-z0-9_-]{11})""").find(url)?.groupValues?.get(1)
            return id?.takeIf { YouTubeId.matches(it) }
        }
    }

    /** YouTube video ids from ThemerrDB by "movie:603" / "tv:1399"; "" when it has none. */
    private val themerr = TtlCache<String, String>(ttl = 7.days, maxSize = 20_000, ticker = ticker)
    private val themerrNegative = TtlCache<String, Boolean>(ttl = kotlin.time.Duration.parse("10m"), maxSize = 5_000, ticker = ticker)
    private val themerrInFlight = io.github.steffenbb.lanterntv.api.cache.Coalescer<String, String?>()

    /**
     * The theme of [detail] ([series]: it is a series page; [tmdbId]: TMDB's
     * id from Lantern Track): Silo's own first, then ThemerrDB's YouTube
     * theme (films too), then Plex's when that is turned on.
     */
    suspend fun of(detail: SiloItemDetail?, series: Boolean, tmdbId: String? = null): ThemeSong? {
        detail?.let { silo(it) }?.let { return it }
        val cleanTmdb = tmdbId?.takeIf { id -> id.isNotEmpty() && id.all { it.isDigit() } }
        cleanTmdb?.let { id -> youtube(if (series) "tv" else "movie", id)?.let { return it } }
        val cleanTvdb = if (series) detail?.tvdbId?.takeIf { id -> id.all { it.isDigit() } } else null
        return cleanTvdb?.let { id -> plex(id) }
    }

    /** Silo's first theme of the item, when it has one. */
    fun silo(detail: SiloItemDetail): ThemeSong? {
        val selection = detail.themes ?: return null
        val first = selection.items.firstOrNull { it.id.isNotBlank() } ?: return null
        if (selection.ownerId.isBlank()) return null
        return ThemeSong(site = "silo", ownerId = selection.ownerId, themeId = first.id)
    }

    /** ThemerrDB's YouTube theme of [type] ("movie" or "tv") [tmdbId]; null when it has none. */
    suspend fun youtube(type: String, tmdbId: String): ThemeSong? {
        if (themerrBase.isBlank()) return null
        val cacheKey = "$type:$tmdbId"
        themerr.getIfPresent(cacheKey)?.let { cached ->
            return cached.takeIf { it.isNotEmpty() }?.let { ThemeSong(site = "youtube", themeId = it) }
        }
        if (themerrNegative.getIfPresent(cacheKey) == true) return null
        val key = themerrInFlight.run(cacheKey) {
            val found = lookUp(type, tmdbId)
            if (found != null) {
                themerr.put(cacheKey, found)
            } else {
                themerrNegative.put(cacheKey, true)
            }
            found
        }
        return key?.takeIf { it.isNotEmpty() }?.let { ThemeSong(site = "youtube", themeId = it) }
    }

    /** The video id ThemerrDB has ("" for none, which is kept); null when ThemerrDB could not be asked. */
    private suspend fun lookUp(type: String, tmdbId: String): String? {
        val folder = if (type == "tv") "tv_shows" else "movies"
        return try {
            val response = http.get("$themerrBase/$folder/themoviedb/$tmdbId.json") {
                timeout { requestTimeoutMillis = CHECK_TIMEOUT_MS }
            }
            when (response.status.value) {
                in 200..299 -> youtubeKey(response.bodyAsText()).orEmpty()
                404 -> ""
                else -> null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.debug("ThemerrDB failed for {} {}: {}", type, tmdbId, e.javaClass.simpleName)
            null
        }
    }

    /** Plex's theme for TheTVDB id [tvdbId], unless Plex said it has none. */
    suspend fun plex(tvdbId: String): ThemeSong? {
        if (plexBase.isBlank()) return null
        val url = "$plexBase/$tvdbId.mp3"
        val found = known.getIfPresent(tvdbId)
            ?: unknown.getIfPresent(tvdbId)
            ?: plexInFlight.run(tvdbId) {
                known.getIfPresent(tvdbId) ?: unknown.getIfPresent(tvdbId) ?: check(tvdbId, url)
            }
        return if (found == Found.NO) null else ThemeSong(site = "plex", url = url)
    }

    private suspend fun check(tvdbId: String, url: String): Found {
        val found = try {
            classify(http.head(url) { timeout { requestTimeoutMillis = CHECK_TIMEOUT_MS } })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.debug("Theme check failed for tvdb {}: {}", tvdbId, e.javaClass.simpleName)
            Found.UNKNOWN
        }
        if (found == Found.UNKNOWN) unknown.put(tvdbId, found) else known.put(tvdbId, found)
        return found
    }

    private fun classify(response: HttpResponse): Found {
        val status = response.status.value
        val type = response.headers[HttpHeaders.ContentType].orEmpty()
        return when {
            status in 200..299 && !type.startsWith("text/") -> Found.YES
            status == 404 || status == 410 -> Found.NO
            else -> Found.UNKNOWN
        }
    }
}
