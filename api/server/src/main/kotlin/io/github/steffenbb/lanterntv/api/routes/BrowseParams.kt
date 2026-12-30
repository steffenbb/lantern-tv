package io.github.steffenbb.lanterntv.api.routes

import io.github.steffenbb.lanterntv.api.auth.ApiProblem
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Filter
import io.github.steffenbb.lanterntv.api.model.Sort
import io.github.steffenbb.lanterntv.api.model.Watched
import io.ktor.http.Parameters
import kotlinx.serialization.KSerializer

/**
 * The browse query string: `sort=title&kinds=movie,series&genres=Drama&yearFrom=1990
 * &yearTo=1999&runtimeMin=60&runtimeMax=120&languages=da&countries=DK
 * &maxAgeRating=11&minRating=7&watched=unwatched&onMyList=true&quality=4k
 * &friendsSeen=true&cursor=…&limit=60`. Lists are comma separated or repeated.
 */
object BrowseParams {
    private fun <E : Enum<E>> byWireName(serializer: KSerializer<E>, values: Array<E>): Map<String, E> =
        values.associateBy { serializer.descriptor.getElementName(it.ordinal) }

    private val sorts = byWireName(Sort.serializer(), Sort.entries.toTypedArray())
    private val kinds = byWireName(CardKind.serializer(), CardKind.entries.toTypedArray())
    private val watched = byWireName(Watched.serializer(), Watched.entries.toTypedArray())

    private fun Parameters.list(name: String): Set<String> =
        getAll(name).orEmpty().flatMap { it.split(',') }.map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    private fun Parameters.int(vararg names: String): Int? = names.firstNotNullOfOrNull { n ->
        get(n)?.trim()?.ifEmpty { null }?.let { it.toIntOrNull() ?: throw ApiProblem(400, "bad_filter") }
    }

    private fun Parameters.bool(name: String): Boolean? = when (get(name)?.trim()?.lowercase()) {
        null, "", "any" -> null
        "true", "1", "yes" -> true
        "false", "0", "no" -> false
        else -> throw ApiProblem(400, "bad_filter")
    }

    fun sort(params: Parameters): Sort {
        val name = params["sort"]?.trim()?.lowercase()?.ifEmpty { null } ?: return Sort.RECOMMENDED
        return sorts[name] ?: throw ApiProblem(400, "bad_sort")
    }

    fun limit(params: Parameters, default: Int): Int =
        params["limit"]?.trim()?.ifEmpty { null }?.let { it.toIntOrNull() ?: throw ApiProblem(400, "bad_limit") } ?: default

    fun filter(params: Parameters): Filter = Filter(
        kinds = params.list("kinds").map { kinds[it.lowercase()] ?: throw ApiProblem(400, "bad_filter") }.toSet(),
        genres = params.list("genres"),
        yearFrom = params.int("yearFrom"),
        yearTo = params.int("yearTo"),
        runtimeMinMinutes = params.int("runtimeMin", "runtimeMinMinutes"),
        runtimeMaxMinutes = params.int("runtimeMax", "runtimeMaxMinutes"),
        languages = params.list("languages").map { it.lowercase() }.toSet(),
        countries = params.list("countries").map { it.uppercase() }.toSet(),
        maxAgeRating = params["maxAgeRating"]?.trim()?.ifEmpty { null },
        minRating = params["minRating"]?.trim()?.ifEmpty { null }?.let {
            it.toFloatOrNull()?.takeIf { v -> v.isFinite() && v in 0f..10f } ?: throw ApiProblem(400, "bad_filter")
        },
        watched = params["watched"]?.trim()?.lowercase()?.ifEmpty { null }?.let { watched[it] ?: throw ApiProblem(400, "bad_filter") } ?: Watched.ANY,
        onMyList = params.bool("onMyList"),
        quality = params.list("quality").map { it.lowercase() }.toSet(),
        friendsSeen = params.bool("friendsSeen"),
    )
}
