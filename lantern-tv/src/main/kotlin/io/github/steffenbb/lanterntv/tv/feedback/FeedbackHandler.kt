package io.github.steffenbb.lanterntv.tv.feedback

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.core.data.FeedbackRepository

/** What the feedback panel does. Screens get one from [rememberFeedbackHandler]. */
@Stable
interface FeedbackHandler {
    fun notForMe(card: Card)
    fun undoNotForMe(card: Card)
    fun notNow(card: Card)
    fun seen(card: Card)
    fun setWatchlist(card: Card, add: Boolean)
    /** 1–10, or 0 to clear. */
    fun rate(card: Card, value: Float)

    /** "Fjern fra Fortsæt med at se". */
    fun removeFromContinue(card: Card) {}

    /** "Fjern anbefalingen": a friend's recommendation off Hjem. */
    fun dismissRecommendation(card: Card) {}

    /** Whether [card] is on Min liste as far as this session knows (null: unknown). */
    fun onWatchlist(card: Card): Boolean?

    /** The rating given in this session, else the card's own. */
    fun rating(card: Card): Float?

    object None : FeedbackHandler {
        override fun notForMe(card: Card) = Unit
        override fun undoNotForMe(card: Card) = Unit
        override fun notNow(card: Card) = Unit
        override fun seen(card: Card) = Unit
        override fun setWatchlist(card: Card, add: Boolean) = Unit
        override fun rate(card: Card, value: Float) = Unit
        override fun onWatchlist(card: Card): Boolean? = watchlistFromBadges(card)
        override fun rating(card: Card): Float? = card.rating?.mine?.toFloat()
    }
}

/** Sends feedback through [FeedbackRepository]; remembers this session's Min liste and ratings for the panel. */
class RepositoryFeedbackHandler(private val repository: FeedbackRepository) : FeedbackHandler {
    private val watchlist = mutableStateMapOf<String, Boolean>()
    private val ratings = mutableStateMapOf<String, Float>()

    override fun notForMe(card: Card) {
        repository.notForMe(card.id)
    }

    override fun undoNotForMe(card: Card) {
        repository.undoNotForMe(card.id)
    }

    override fun notNow(card: Card) {
        repository.notNow(card.id)
    }

    override fun seen(card: Card) {
        repository.seen(card.id)
    }

    override fun dismissRecommendation(card: Card) {
        card.recommendation?.let { repository.dismissRecommendation(it.id) }
    }

    override fun setWatchlist(card: Card, add: Boolean) {
        watchlist[card.id] = add
        repository.watchlist(card.id, add)
    }

    override fun rate(card: Card, value: Float) {
        ratings[card.id] = value
        repository.rate(card.id, value)
    }

    override fun removeFromContinue(card: Card) {
        repository.removeFromContinue(card.id)
    }

    override fun onWatchlist(card: Card): Boolean? = watchlist[card.id] ?: watchlistFromBadges(card)

    override fun rating(card: Card): Float? = ratings[card.id]?.takeIf { it > 0f } ?: card.rating?.mine?.toFloat()
}

@Composable
fun rememberFeedbackHandler(repository: FeedbackRepository?): FeedbackHandler =
    remember(repository) { repository?.let { RepositoryFeedbackHandler(it) } ?: FeedbackHandler.None }

/** Cards on Min liste carry a "watchlist" badge (or the Danish label); null when the card does not say. */
fun watchlistFromBadges(card: Card): Boolean? =
    if (card.badges.any { it.equals("watchlist", ignoreCase = true) || it.equals("Min liste", ignoreCase = true) }) true else null
