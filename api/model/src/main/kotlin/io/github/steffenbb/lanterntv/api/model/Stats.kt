package io.github.steffenbb.lanterntv.api.model

import kotlinx.serialization.Serializable

// Wave 3: the user's numbers, diary, year in review and the taste test.

/** GET /v1/stats?range=year|month|all → [Stats]. */
@Serializable
data class Stats(
    val range: String,
    val moviesWatched: Int = 0,
    val episodesWatched: Int = 0,
    val minutesWatched: Long = 0,
    /** Most watched genres, with title counts, best first. */
    val topGenres: Map<String, Int> = emptyMap(),
    val topPeople: List<Person> = emptyList(),
    val averageScore: Float? = null,
)

/** GET /v1/diary?cursor= → viewings, newest first. */
@Serializable
data class Diary(
    val items: List<DiaryEntry> = emptyList(),
    val cursor: String? = null,
)

@Serializable
data class DiaryEntry(
    val card: Card,
    /** ISO 8601. */
    val date: String,
    val score: Float? = null,
    /** "S2:E5" for an episode. */
    val episode: String? = null,
    val rewatch: Boolean = false,
)

/** GET /v1/wrapped?year= → the website's year in review, as slides. */
@Serializable
data class Wrapped(
    val year: Int,
    val slides: List<WrappedSlide> = emptyList(),
)

@Serializable
data class WrappedSlide(
    val kind: String,
    val title: String,
    val text: String? = null,
    val value: String? = null,
    val cards: List<Card> = emptyList(),
)

/**
 * GET /v1/onboarding/taste → [TasteTest]: well-known titles to rate quickly.
 * POST /v1/onboarding/taste [TasteAnswers] → [Ok].
 */
@Serializable
data class TasteTest(val items: List<Card> = emptyList())

@Serializable
data class TasteAnswers(val answers: List<TasteAnswer> = emptyList())

/** [verdict]: "love", "like", "meh", "dislike" or "unseen". */
@Serializable
data class TasteAnswer(val contentId: String, val verdict: String)

/**
 * GET /v1/titles/{id}/recap?season=&upto= → "Hvad skete der sidst?": a short,
 * spoiler-free recap of the season up to episode [upto] (AI-written by
 * Lantern Track; the first ask can take seconds). [text] is null when there
 * is none.
 */
@Serializable
data class Recap(val text: String? = null)

/** POST /v1/onboarding/taste answers with how many were taken. */
@Serializable
data class TasteResult(val ok: Boolean = true, val taken: Int = 0)
