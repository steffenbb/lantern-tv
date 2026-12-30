package io.github.steffenbb.lanterntv.api.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A screen the server put together: an optional hero and rows, best first.
 *
 * Fields are only ever added. Clients ignore what they do not know, and a row
 * whose [Row.style] they cannot draw is drawn as its [Row.fallbackStyle], then
 * as [Style.POSTER].
 */
@Serializable
data class Page(
    val id: String,
    val schemaVersion: Int = SCHEMA_VERSION,
    val hero: Hero? = null,
    val rows: List<Row> = emptyList(),
    /** Seconds the app may show this page from its cache without asking again. */
    val ttlSeconds: Int = 120,
    /** Ties the page's impressions together. */
    val impressionId: String? = null,
    /**
     * False while Lantern Track does not know the profile's taste yet (fewer
     * than 5 signals): no card has a match then, and the apps should not
     * show one or say "til dig". Null from servers that do not say.
     */
    val tasteKnown: Boolean? = null,
    /** False while Lantern Track's catalog store is still warming up. */
    val catalogReady: Boolean = true,
    /** Language the page texts were built in ("da" or "en"). */
    val lang: String? = null,
) {
    companion object {
        const val SCHEMA_VERSION = 1
    }
}

/**
 * GET /v1/pages/{id} answered 503: Lantern Track failed and lantern-tv-api
 * holds no earlier page for the profile. [partial] is what it has (continue
 * watching on Home, or nothing): an app that holds a page keeps that one and
 * keeps it on disk; an app with nothing may show [partial] meanwhile, but
 * must not keep it as the page. A page built from an older copy is sent as
 * usual (200) with `X-Page-Stale: 1` and a short [Page.ttlSeconds].
 */
@Serializable
data class PartialPage(
    val error: String,
    val partial: Page? = null,
)

@Serializable
data class Hero(
    val items: List<Card>,
)

/** One row. Its first cards come with it; [itemsCursor] fetches more. */
@Serializable
data class Row(
    val id: String,
    /** What the row is ("because", "top10", "foryou" …), for feedback and learning. */
    val kind: String,
    val style: Style,
    val fallbackStyle: Style = Style.POSTER,
    val title: String,
    val subtitle: String? = null,
    /** A short reason shown with the row ("Fordi du så Borgen"). */
    val reason: Reason? = null,
    /** The title the row grew from, shown in the row's header. */
    val seed: Card? = null,
    val items: List<Card> = emptyList(),
    /** Null when [items] holds the whole row. */
    val itemsCursor: String? = null,
    /** True for a stub: fetch the row before it comes into view. */
    val deferred: Boolean = false,
    val impressionToken: String? = null,
    /** Whether "Se alle" may sort and filter this row. */
    val browsable: Boolean = true,
    /**
     * The card to focus or scroll to first, by index into [items]: the film
     * you are on, or the next unseen one, in a film series row.
     */
    val focusIndex: Int? = null,
    /**
     * What the row asks of the person, beyond opening cards: "taste_test"
     * (the taste-test row: yes/no on each card, answers to POST
     * /v1/taste). Null for ordinary rows; unknown values: draw it as usual.
     */
    val action: String? = null,
    /** Total items in the full row when Lantern Track reports it. */
    val total: Int? = null,
    /** Suggested row lifetime in seconds when Lantern Track reports it. */
    val lifetimeSeconds: Int? = null,
)

/** How a row is drawn. */
@Serializable
enum class Style {
    @SerialName("hero") HERO,
    @SerialName("continue") CONTINUE,
    @SerialName("poster") POSTER,
    @SerialName("landscape") LANDSCAPE,
    @SerialName("top10") TOP10,
    @SerialName("spotlight") SPOTLIGHT,
    @SerialName("because") BECAUSE,
    @SerialName("collection") COLLECTION,
    @SerialName("people") PEOPLE,
    @SerialName("friends") FRIENDS,
    @SerialName("mood") MOOD,
    @SerialName("coming") COMING,
    @SerialName("trailers") TRAILERS,
    @SerialName("grid") GRID,
    /** Logo tiles (studios, networks): cards of kind [CardKind.BRAND]. Falls back to [MOOD]. */
    @SerialName("logo") LOGO,
}

/**
 * GET /v1/pages/{id}/version: cheap, for polling on resume. When [version]
 * differs from the one the app holds, fetch the page again. Also sent as the
 * page's `X-Page-Version` header.
 */
@Serializable
data class PageVersion(
    val id: String,
    val version: String,
    /** When Lantern Track built the page, ISO 8601. */
    val generatedAt: String? = null,
)

@Serializable
data class Reason(
    val kind: String,
    val text: String,
    /**
     * What the row is about within its kind (a theme, a country, the title it
     * grew from: "dogs", "s9"), as Lantern Track names it, so "fewer rows
     * like this" can mean this one and not every row of the kind.
     */
    val key: String? = null,
)
