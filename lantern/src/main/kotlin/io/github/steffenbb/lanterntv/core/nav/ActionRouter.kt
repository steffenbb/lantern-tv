package io.github.steffenbb.lanterntv.core.nav

import androidx.compose.runtime.Immutable
import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.TitleDetail

/** Where pressing something takes the person. The apps map these to their own navigation. */
@Immutable
sealed interface NavIntent {
    data class OpenTitle(val id: String) : NavIntent

    /**
     * Start playback of [id]; [kind] is the player's item type. [fileId],
     * [audioIndex] and [subtitleIndex] are the "Lyd og undertekster" choice
     * (Silo's file id and stream indexes, [SUBTITLES_OFF] for no subtitles);
     * null leaves the choice to the player.
     */
    data class Play(
        val id: String,
        val kind: PlayKind,
        val resumeSeconds: Long? = null,
        val fileId: Int? = null,
        val audioIndex: Int? = null,
        val subtitleIndex: Int? = null,
    ) : NavIntent {
        /** Whether the person chose a version or a track (the player pins it). */
        val chosen: Boolean get() = fileId != null || audioIndex != null || subtitleIndex != null

        companion object {
            /** Silo's player reads subtitle index -1 as "Fra" (off). */
            const val SUBTITLES_OFF = -1
        }
    }

    /** A row full screen ("Se alle"); [page] is the page it came from, so the server finds it. */
    data class OpenRow(val rowId: String, val page: String? = null) : NavIntent

    /** A person's page; [id] is TMDB's person id. */
    data class OpenPerson(val id: String) : NavIntent

    /** The whole catalog of [type] ("movie" or "tv"), optionally with [genre] chosen. */
    data class OpenCatalog(val type: String, val genre: String? = null) : NavIntent

    /**
     * A request ("Ønske") for a title Silo does not have yet: the app's own
     * request page. [type] is "movie" or "tv", [tmdbId] TMDB's id.
     */
    data class OpenRequest(val type: String, val tmdbId: String) : NavIntent

    /** A studio's or network's page ("company-923", "network-213"). */
    data class OpenBrand(val id: String) : NavIntent

    /** A film series' page (TMDB collection id). */
    data class OpenCollection(val id: String) : NavIntent

    /** One of the person's lists. */
    data class OpenList(val id: String) : NavIntent

    /** A mood search (GET /v1/mood?q=). */
    data class OpenMood(val query: String) : NavIntent
}

/** The Silo player's item types for what Lantern plays. */
enum class PlayKind(val itemType: String) {
    MOVIE("movie"),
    EPISODE("episode"),
}

object ActionRouter {
    /**
     * What pressing [card] does, from its [Card.action]. An action this build
     * does not know (read as an [Action.OpenDetail] without id) opens the card.
     * A request card ("request-tv-1399") opens the request instead: no title
     * page answers for it.
     */
    fun route(card: Card, page: String? = null): NavIntent = when (val action = card.action) {
        is Action.OpenDetail -> request(card.id) ?: NavIntent.OpenTitle(action.id.ifBlank { card.id })
        is Action.Play -> request(card.id)
            ?: NavIntent.Play(action.id.ifBlank { card.id }, playKind(card.kind, action.id), action.resumeSeconds)
        is Action.OpenRow -> NavIntent.OpenRow(action.rowId, page)
        is Action.OpenPerson -> NavIntent.OpenPerson(action.personId)
        is Action.OpenCatalog -> NavIntent.OpenCatalog(action.type, action.genre?.ifBlank { null })
        is Action.OpenBrand -> NavIntent.OpenBrand(action.brandId)
        is Action.OpenCollection -> NavIntent.OpenCollection(action.collectionId)
        is Action.OpenList -> NavIntent.OpenList(action.listId)
        is Action.OpenMood -> NavIntent.OpenMood(action.query)
    }

    /**
     * A request card's id, "request-<movie|tv>-<tmdb id>" (no title page
     * answers for it), as an [NavIntent.OpenRequest]; null for any other id.
     */
    fun request(id: String): NavIntent.OpenRequest? {
        if (!id.startsWith(REQUEST_PREFIX)) return null
        val rest = id.removePrefix(REQUEST_PREFIX)
        val type = rest.substringBefore('-')
        val tmdbId = rest.substringAfter('-', "")
        if (type != "movie" && type != "tv") return null
        if (tmdbId.isEmpty() || !tmdbId.all { it.isDigit() }) return null
        return NavIntent.OpenRequest(type, tmdbId)
    }

    private const val REQUEST_PREFIX = "request-"

    /** "Afspil"/"Fortsæt" on a title page: the movie, or the series' next episode. */
    fun play(detail: TitleDetail): NavIntent.Play? {
        val id = detail.playContentId ?: (detail.card.action as? Action.Play)?.id ?: return null
        if (!detail.inSilo) return null
        return NavIntent.Play(id, playKind(detail.card.kind, id), detail.resumeSeconds)
    }

    /** A series, season or episode plays an episode; anything else plays as a movie. */
    fun playKind(kind: CardKind, playId: String? = null): PlayKind = when {
        kind == CardKind.EPISODE || kind == CardKind.SERIES || kind == CardKind.SEASON -> PlayKind.EPISODE
        playId?.startsWith("episode") == true -> PlayKind.EPISODE
        else -> PlayKind.MOVIE
    }

    /** The Silo player's item type for a card kind, or null for kinds that do not play themselves. */
    fun playerItemType(kind: CardKind): String? = when (kind) {
        CardKind.MOVIE -> PlayKind.MOVIE.itemType
        CardKind.EPISODE -> PlayKind.EPISODE.itemType
        CardKind.SERIES, CardKind.SEASON, CardKind.PERSON, CardKind.COLLECTION, CardKind.MOOD,
        CardKind.BRAND, CardKind.LIST -> null
    }
}
