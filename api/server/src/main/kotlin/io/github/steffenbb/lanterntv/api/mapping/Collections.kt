package io.github.steffenbb.lanterntv.api.mapping

import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.Artwork
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.CollectionRef
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.api.silo.SiloBoxSet
import io.github.steffenbb.lanterntv.api.lanterntrack.ThCollectionBox

/** A film series as one row: the series card as seed, its films in order. */
object Collections {
    const val KIND = "collection"
    const val CURRENT = "current"
    const val NEXT = "next"
    const val REQUEST = "request"

    fun seenText(seen: Int, total: Int, lang: String) =
        if (lang == "en") "$seen of $total watched" else "$seen af $total set"

    fun requestCallout(lang: String) =
        if (lang == "en") "Not on the server – request it" else "Ikke på serveren – anmod om den"

    private fun seriesCard(id: String, name: String, poster: String?, backdrop: String?, seen: Int, total: Int, audience: Audience) = Card(
        id = "collection-$id",
        kind = CardKind.COLLECTION,
        title = name,
        artwork = Artwork(
            poster = Images.resize(poster, Images.posterSize(audience.family)),
            backdrop = Images.resize(backdrop, Images.CARD_BACKDROP),
        ),
        progress = if (total > 0) seen.toFloat() / total else null,
        meta = listOf(seenText(seen, total, audience.lang)),
        action = Action.OpenCollection(id),
    )

    /** Lantern Track's collection box (all films, request cards for those not on the server). */
    fun fromTrack(box: ThCollectionBox, audience: Audience): Pair<CollectionRef, Row> {
        val nextId = box.nextId
        val items = box.parts.map { part ->
            val base = Cards.fromTrack(part.card, audience)
            val badges = buildList {
                addAll(base.badges.filter { it != Badges.WATCHED })
                if (part.seen) add(Badges.WATCHED)
                if (part.current) add(CURRENT)
                if (part.card.id == nextId) add(NEXT)
                if (!part.inSilo) add(REQUEST)
            }
            base.copy(
                badges = badges,
                meta = base.meta + part.number.takeIf { it > 0 }?.toString().let(::listOfNotNull),
                callout = if (!part.inSilo) requestCallout(audience.lang) else base.callout,
            )
        }
        val ref = CollectionRef(box.id, box.name, box.seen, box.total, nextId, box.poster, box.backdrop)
        val focus = items.indexOfFirst { NEXT in it.badges }.takeIf { it >= 0 }
            ?: items.indexOfFirst { CURRENT in it.badges }.takeIf { it >= 0 }
        return ref to Row(
            id = "$KIND:${box.id}",
            kind = KIND,
            style = Style.COLLECTION,
            fallbackStyle = Style.POSTER,
            title = box.name,
            subtitle = seenText(box.seen, box.total, audience.lang),
            seed = seriesCard(box.id, box.name, box.poster, box.backdrop, box.seen, box.total, audience),
            items = items,
            browsable = false,
            focusIndex = focus,
        )
    }

    /** Silo's box set (only the films on the server), when Lantern Track has none. */
    fun fromSilo(box: SiloBoxSet, currentId: String, audience: Audience): Pair<CollectionRef, Row>? {
        if (box.items.size < 2) return null
        val seen = box.items.count { Cards.isWatched(it) }
        val total = box.items.size
        val next = box.items.firstOrNull { !Cards.isWatched(it) && it.contentId != currentId }?.contentId
        val items = box.items.mapIndexed { i, item ->
            val card = Cards.fromSilo(item, audience)
            card.copy(
                badges = card.badges + listOfNotNull(
                    CURRENT.takeIf { item.contentId == currentId },
                    NEXT.takeIf { item.contentId == next },
                ),
                meta = card.meta + (i + 1).toString(),
            )
        }
        val ref = CollectionRef(box.id, box.title, seen, total, next, box.posterUrl, box.backdropUrl)
        val focus = items.indexOfFirst { NEXT in it.badges }.takeIf { it >= 0 }
            ?: items.indexOfFirst { CURRENT in it.badges }.takeIf { it >= 0 }
        return ref to Row(
            id = "$KIND:${box.id}",
            kind = KIND,
            style = Style.COLLECTION,
            fallbackStyle = Style.POSTER,
            title = box.title,
            subtitle = seenText(seen, total, audience.lang),
            seed = seriesCard(box.id, box.title, box.posterUrl, box.backdropUrl, seen, total, audience),
            items = items,
            browsable = false,
            focusIndex = focus,
        )
    }
}
