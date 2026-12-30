package io.github.steffenbb.lanterntv.api.model

import kotlinx.serialization.Serializable

/**
 * A studio or TV network ("company-<tmdb id>" / "network-<tmdb id>").
 *
 * - GET /v1/brands/{id} → [BrandPage]
 * - The Film and Serier pages carry a "Netværk og studier" row (kind
 *   "brands", style [Style.LOGO], fallback [Style.MOOD]) of [CardKind.BRAND]
 *   cards with [Card.logo] and [Action.OpenBrand].
 */
@Serializable
data class Brand(
    val id: String,
    /** "company" or "network". */
    val kind: String,
    val name: String,
    /** Transparent logo (TMDB), when known. */
    val logo: String? = null,
    /** ISO 3166-1, when TMDB has it. */
    val country: String? = null,
    /** Titles of the brand the profile can watch. */
    val count: Int = 0,
    /** A backdrop of the brand's most popular title, for the page's header. */
    val backdrop: String? = null,
)

/** A brand's page: a logo header, user stats, franchise cards, and rows ("popular", "new", one per big genre). */
@Serializable
data class BrandPage(
    val brand: Brand,
    val seenCount: Int = 0,
    val avgRating: Float? = null,
    val collections: List<CollectionRef> = emptyList(),
    val rows: List<Row> = emptyList(),
)

/** GET /v1/brands?type=movie|tv: brands across the user's catalog, most titles first. */
@Serializable
data class BrandsResponse(
    val type: String,
    val brands: List<Brand> = emptyList(),
)

