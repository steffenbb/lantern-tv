package io.github.steffenbb.lanterntv.api.service

import com.github.benmanes.caffeine.cache.Ticker
import io.github.steffenbb.lanterntv.api.auth.ApiProblem
import io.github.steffenbb.lanterntv.api.auth.Identity
import io.github.steffenbb.lanterntv.api.cache.TtlCache
import io.github.steffenbb.lanterntv.api.mapping.Audience
import io.github.steffenbb.lanterntv.api.mapping.Cards
import io.github.steffenbb.lanterntv.api.mapping.Images
import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.Artwork
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.CastMember
import io.github.steffenbb.lanterntv.api.model.CastPanel
import io.github.steffenbb.lanterntv.api.model.KnownTitle
import io.github.steffenbb.lanterntv.api.model.Person
import io.github.steffenbb.lanterntv.api.model.RecapPoint
import io.github.steffenbb.lanterntv.api.model.ScreensaverPicks
import io.github.steffenbb.lanterntv.api.model.WrappedSlide
import io.github.steffenbb.lanterntv.api.model.Wrapup
import io.github.steffenbb.lanterntv.api.silo.SiloClient
import io.github.steffenbb.lanterntv.api.lanterntrack.ThCard
import io.github.steffenbb.lanterntv.api.lanterntrack.TrackClient
import io.github.steffenbb.lanterntv.api.lanterntrack.TrackFailed
import io.github.steffenbb.lanterntv.api.lanterntrack.TrackNotFound
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.slf4j.LoggerFactory
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/**
 * Wave 4 extras: the cast panel ("Hvor kender jeg hende fra?"), the recap
 * point, the screensaver's picks and Wrapped / the month's recap. Reads
 * Lantern Track's `integrations/app_extras.py` routes.
 */
class ExtrasService(
    private val track: TrackClient,
    private val silo: SiloClient,
    private val titles: TitleService,
    ticker: Ticker = Ticker.systemTicker(),
) {
    private val log = LoggerFactory.getLogger(ExtrasService::class.java)

    private val casts = TtlCache<String, CastPanel>(ttl = 30.minutes, maxSize = 2_000, ticker = ticker)
    private val screensavers = TtlCache<String, ScreensaverPicks>(ttl = 30.minutes, maxSize = 2_000, ticker = ticker)
    private val wrapups = TtlCache<String, Wrapup>(ttl = 1.hours, maxSize = 2_000, ticker = ticker)

    /** Drops what this profile's numbers or history feed (after it watched or marked something). */
    fun invalidate(identity: Identity) {
        val prefix = "${identity.cacheKey}|"
        casts.invalidateIf { it.startsWith(prefix) }
        wrapups.invalidateIf { it.startsWith(prefix) }
    }

    fun invalidateAll() {
        casts.invalidateIf { true }
        screensavers.invalidateIf { true }
        wrapups.invalidateIf { true }
    }

    // The cast panel ---------------------------------------------------------------

    suspend fun cast(identity: Identity, id: String, episodeId: String?): CastPanel {
        val key = "${identity.cacheKey}|${identity.lang}|${identity.clientFamily}|$id|${episodeId.orEmpty()}"
        return casts.get(key) { buildCast(identity, id, episodeId) }
    }

    private suspend fun buildCast(identity: Identity, id: String, episodeId: String?): CastPanel = supervisorScope {
        val episode = episodeId?.takeIf { it != id }?.let { async { attempt(log, "Silo episode cast") { silo.item(identity.silo, it) } } }
        val detail = titles.title(identity, id)
        val director = if (identity.lang == "en") "Director" else DIRECTOR
        val regular = detail.cast + detail.directors.map { it.copy(character = it.character ?: director) }
        val guests = episode?.await()?.getOrNull()?.cast.orEmpty().mapNotNull { cast ->
            val known = regular.any { it.name.equals(cast.name, ignoreCase = true) }
            if (known) null else Person(id = cast.tmdbId?.trim()?.ifBlank { null }, name = cast.name, character = cast.character?.ifBlank { null }, photo = cast.photoUrl)
        }
        val people = merge(guests, regular)
        val ids = people.mapNotNull { (person, _) -> person.id }.distinct()
        val known = if (ids.isEmpty()) {
            emptyMap()
        } else {
            attempt(log, "Lantern Track known-from") {
                track.get<ThKnownFrom>(
                    "known-from", identity.trackUser, identity.lang,
                    mapOf("people" to ids.take(KNOWN_PEOPLE).joinToString(","), "exclude" to id),
                ).people
            }.getOrDefault(emptyMap())
        }
        CastPanel(
            people.map { (person, guest) ->
                CastMember(
                    person = person,
                    guest = guest,
                    knownFrom = person.id?.let { known[it] }.orEmpty().map { it.toKnown() },
                )
            },
        )
    }

    // The recap point ----------------------------------------------------------------

    suspend fun recapPoint(identity: Identity, id: String): RecapPoint {
        val found = try {
            track.get<ThRecapPoint>("recap-point", identity.trackUser, identity.lang, mapOf("content_id" to id))
        } catch (e: TrackNotFound) {
            throw ApiProblem(404, e.code)
        } catch (e: TrackFailed) {
            if (e.status == 400) throw ApiProblem(400, e.code ?: "bad_request") else throw e
        }
        return RecapPoint(found.season, found.episode, found.at?.ifBlank { null })
    }

    // The screensaver ------------------------------------------------------------------

    suspend fun screensaver(identity: Identity, family: Boolean): ScreensaverPicks {
        val key = "${identity.cacheKey}|${identity.lang}|${identity.clientFamily}|$family"
        return screensavers.get(key) {
            val found = track.get<ThScreensaver>(
                "screensaver", identity.trackUser, identity.lang,
                mapOf("family" to if (family) "1" else null, "limit" to SCREENSAVER_SIZE.toString()),
            )
            val audience = Audience(identity.clientFamily, identity.lang)
            ScreensaverPicks(
                found.items.map { Cards.fromTrack(it, audience, hero = true) }
                    .filter { it.artwork.backdrop != null },
            )
        }
    }

    // Wrapped and the month's recap ------------------------------------------------------

    suspend fun wrapup(identity: Identity, year: Int, month: Int?): Wrapup {
        if (year !in 2000..2100 || (month != null && month !in 1..12)) throw ApiProblem(400, "bad_value")
        val key = "${identity.cacheKey}|${identity.lang}|${identity.clientFamily}|$year|${month ?: 0}"
        return wrapups.get(key) {
            val found = try {
                track.get<ThWrapup>(
                    "wrapup", identity.trackUser, identity.lang,
                    mapOf("year" to year.toString(), "month" to month?.toString()),
                    TrackClient.PAGE_TIMEOUT,
                )
            } catch (e: TrackFailed) {
                if (e.status == 400) throw ApiProblem(400, e.code ?: "bad_value") else throw e
            }
            val audience = Audience(identity.clientFamily, identity.lang)
            Wrapup(
                year = found.year,
                month = found.month,
                slides = found.slides.map { slide ->
                    WrappedSlide(
                        kind = slide.kind,
                        title = slide.title,
                        text = slide.text?.ifBlank { null },
                        value = slide.value?.ifBlank { null },
                        cards = slide.cards.map { card(it, audience) },
                    )
                },
            )
        }
    }

    private fun card(th: ThCard, audience: Audience): Card =
        if (th.mediaType == "person") personCard(th, audience.lang) else Cards.fromTrack(th, audience)

    companion object {
        const val DIRECTOR = "Instruktør"
        const val KNOWN_PEOPLE = 60
        const val SCREENSAVER_SIZE = 24
        const val CAST_MOST = 40

        /** The episode's guest stars first (they are who one wonders about), then the title's cast; each person once. */
        fun merge(guests: List<Person>, regular: List<Person>): List<Pair<Person, Boolean>> {
            val seen = HashSet<String>()
            val result = ArrayList<Pair<Person, Boolean>>()
            for ((list, guest) in listOf(guests to true, regular to false)) {
                for (person in list) {
                    val key = person.id ?: person.name.trim().lowercase()
                    if (seen.add(key)) result += person to guest
                }
            }
            return result.take(CAST_MOST)
        }

        fun personCard(th: ThCard, lang: String): Card {
            val tmdb = th.tmdbId?.ifBlank { null } ?: th.id.removePrefix("person-")
            val count = th.count
            return Card(
                id = "person-$tmdb",
                kind = CardKind.PERSON,
                title = th.title ?: "",
                artwork = Artwork(poster = Images.resize(th.poster, CatalogService.PERSON_PHOTO)),
                meta = listOfNotNull(count?.let { if (lang == "en") "$it titles" else "$it titler" }),
                action = Action.OpenPerson(tmdb),
            )
        }
    }
}

@Serializable
internal data class ThKnownTitle(
    @SerialName("content_id") val contentId: String,
    @SerialName("media_type") val mediaType: String? = null,
    val title: String,
    val year: Int? = null,
) {
    fun toKnown() = KnownTitle(contentId, title, year, if (mediaType == "tv") CardKind.SERIES else CardKind.MOVIE)
}

@Serializable
internal data class ThKnownFrom(val people: Map<String, List<ThKnownTitle>> = emptyMap())

@Serializable
internal data class ThRecapPoint(val season: Int? = null, val episode: Int? = null, val at: String? = null)

@Serializable
internal data class ThScreensaver(val items: List<ThCard> = emptyList())

@Serializable
internal data class ThWrapupSlide(
    val kind: String,
    val title: String = "",
    val text: String? = null,
    val value: String? = null,
    val cards: List<ThCard> = emptyList(),
)

@Serializable
internal data class ThWrapup(val year: Int, val month: Int? = null, val slides: List<ThWrapupSlide> = emptyList())
