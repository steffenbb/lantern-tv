package io.github.steffenbb.lanterntv.core.extras

import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind

/**
 * The screensaver's slides: unseen, well-matched titles with a backdrop
 * ("Ikke set endnu · 94 % match"), a slow Ken Burns move each (none in Calm
 * mode, where they only crossfade).
 */
object Screensaver {
    const val SLIDE_MILLIS = 12_000L
    const val CROSSFADE_MILLIS = 2_000
    const val MIN_MATCH = 70
    const val FAMILY_MOST_AGE = 11

    /** The cards worth a slide: films and series with a backdrop, not seen, matching well enough. */
    fun slides(cards: List<Card>, family: Boolean = false): List<Card> = cards
        .filter { it.kind == CardKind.MOVIE || it.kind == CardKind.SERIES }
        .filter { it.artwork.backdrop != null && WATCHED !in it.badges && (it.progress ?: 0f) < 0.95f }
        .filter { (it.match ?: MIN_MATCH) >= MIN_MATCH }
        .filter { !family || familyFriendly(it.ageRating) }
        .distinctBy { it.id }

    /** Rated for everyone up to 11 years (Danish A/7/11, US G/PG/TV-Y…TV-PG); unknown is left out. */
    fun familyFriendly(rating: String?): Boolean {
        val r = rating?.trim()?.uppercase() ?: return false
        r.toIntOrNull()?.let { return it <= FAMILY_MOST_AGE }
        return r in setOf("A", "G", "PG", "U", "TV-Y", "TV-Y7", "TV-G", "TV-PG", "ALLE")
    }

    /** A slow move for slide [index]: where it starts and ends (scale and offset as fractions of the screen). */
    fun move(index: Int, calm: Boolean): KenBurns {
        if (calm) return KenBurns.STILL
        val zoomIn = index % 2 == 0
        val dx = listOf(-0.03f, 0.03f, -0.02f, 0.02f)[index % 4]
        val dy = listOf(0.015f, -0.015f, -0.01f, 0.01f)[(index / 2) % 4]
        return if (zoomIn) KenBurns(1.0f, 1.12f, 0f, 0f, dx, dy) else KenBurns(1.12f, 1.0f, dx, dy, 0f, 0f)
    }

    private const val WATCHED = "watched"
}

/** A Ken Burns move: scale and translation (fractions of the size) from start to end. */
data class KenBurns(
    val fromScale: Float,
    val toScale: Float,
    val fromX: Float,
    val fromY: Float,
    val toX: Float,
    val toY: Float,
) {
    fun scale(t: Float) = fromScale + (toScale - fromScale) * t
    fun x(t: Float) = fromX + (toX - fromX) * t
    fun y(t: Float) = fromY + (toY - fromY) * t

    companion object {
        val STILL = KenBurns(1f, 1f, 0f, 0f, 0f, 0f)
    }
}

/** The TV's in-app screensaver: after some minutes on Hjem without a key press, unless the system's is Lantern's. */
object IdleMode {
    const val DEFAULT_MINUTES = 10
    val CHOICES = listOf(0, 5, 10, 15, 30)

    fun shouldStart(idleMillis: Long, minutes: Int, systemDreamIsOurs: Boolean): Boolean =
        minutes > 0 && !systemDreamIsOurs && idleMillis >= minutes * 60_000L

    /** The next of [CHOICES] after [minutes] (round), for a menu entry that steps through them. */
    fun next(minutes: Int): Int = CHOICES[(CHOICES.indexOf(minutes).coerceAtLeast(0) + 1) % CHOICES.size]
}
