package io.github.steffenbb.lanterntv.api.model

import kotlinx.serialization.Serializable

// Wave 4 extras: "Hvor kender jeg hende fra?", the recap point, the TV
// screensaver's picks and the year's / month's recap. Additions only (see
// docs/lantern/wave-contract.md, "Wave 4").

/**
 * GET /v1/titles/{id}/cast[?episode=<episode content id>] → the cast of a
 * title (or of the episode playing, with its guest stars), each person with
 * where the user has seen them before.
 */
@Serializable
data class CastPanel(val people: List<CastMember> = emptyList())

@Serializable
data class CastMember(
    /** [Person.id] is TMDB's person id (what /v1/people/{id} takes), when known. */
    val person: Person,
    /** A guest star of the episode, not in the series' own cast. */
    val guest: Boolean = false,
    /** Titles the user has seen them in, newest first (at most three), the title itself left out. */
    val knownFrom: List<KnownTitle> = emptyList(),
)

/** A title the user has seen: "Du så hende i Borgen (2022)". */
@Serializable
data class KnownTitle(
    /** Silo content id (opens the title page). */
    val id: String,
    val title: String,
    val year: Int? = null,
    val kind: CardKind = CardKind.MOVIE,
)

/**
 * GET /v1/titles/{id}/recap/point → the newest episode of a series the user
 * has watched, and when ([lastWatched], ISO 8601). Nulls when none. Cheap:
 * the apps ask before playing to decide whether to offer "Hvad skete der
 * sidst?" (after a pause of more than 14 days).
 */
@Serializable
data class RecapPoint(
    val season: Int? = null,
    val episode: Int? = null,
    val lastWatched: String? = null,
)

/**
 * GET /v1/screensaver[?family=1] → unseen, well-matched titles from the
 * user's Silo with big backdrops ([Artwork.backdrop], textless where
 * known), best match first, for the TV screensaver.
 */
@Serializable
data class ScreensaverPicks(val items: List<Card> = emptyList())

/**
 * GET /v1/wrapup?year=[&month=] → with [month] (1–12) that month's recap
 * ("Din november"); without, the year's Wrapped ([Wrapped]'s slides) with
 * more: `weekday` (text: the day, value: viewings), `first` / `last` (text:
 * the title, value: the ISO date, cards: the title), `person` / `director`
 * (text: the name, value: titles, cards: the person), `friend` (title "Du
 * og Mette", value: percent), `milestone` (value: the round number). A
 * month starts with `total` (value: hours), `top_titles` and `genres`.
 */
@Serializable
data class Wrapup(
    val year: Int,
    val month: Int? = null,
    val slides: List<WrappedSlide> = emptyList(),
)
