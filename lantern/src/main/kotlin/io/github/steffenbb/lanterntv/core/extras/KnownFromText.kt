package io.github.steffenbb.lanterntv.core.extras

import io.github.steffenbb.lanterntv.api.model.CastMember
import io.github.steffenbb.lanterntv.api.model.KnownTitle

/** "Set i Borgen (2022) og Forbrydelsen (2007)": the titles part of the known-from line. */
object KnownFromText {
    fun title(known: KnownTitle): String = known.year?.let { "${known.title} ($it)" } ?: known.title

    /** The titles joined Danish style ("A, B og C"), or English with [and]. */
    fun titles(known: List<KnownTitle>, and: String = "og", most: Int = 2): String? {
        val names = known.take(most).map(::title)
        return when (names.size) {
            0 -> null
            1 -> names[0]
            else -> names.dropLast(1).joinToString(", ") + " $and " + names.last()
        }
    }

    /** People the user knows first (as given otherwise), so the answer to "where do I know her from" leads. */
    fun ordered(people: List<CastMember>): List<CastMember> =
        people.withIndex().sortedWith(compareBy({ if (it.value.knownFrom.isEmpty()) 1 else 0 }, { it.index })).map { it.value }
}
