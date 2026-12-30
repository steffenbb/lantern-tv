package io.github.steffenbb.lanterntv.core.ui

import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.Row

/**
 * The cards with each id once (the first kept). Lazy lists key tiles on the
 * card id, and a repeated id crashes them; the server should never send one,
 * but a merged or paged row can. Returns the same list when nothing repeats.
 */
fun List<Card>.distinctCards(): List<Card> {
    if (size < 2) return this
    val seen = HashSet<String>(size)
    if (all { seen.add(it.id) }) return this
    return distinctBy { it.id }
}

/** [Row.items] with each id once; the same row when nothing repeats. */
fun Row.withDistinctItems(): Row {
    val items = items.distinctCards()
    return if (items === this.items) this else copy(items = items)
}
