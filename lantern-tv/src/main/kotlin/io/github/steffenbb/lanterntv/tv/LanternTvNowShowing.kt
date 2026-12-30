package io.github.steffenbb.lanterntv.tv

import io.github.steffenbb.lanterntv.api.model.Card
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The title the Lantern TV screens show in front: the focused card on a
 * page (the one in the detail area) or the title page's title. The app's
 * phone remote shows it ("På TV'et: Borgen"); nothing here draws it.
 */
object LanternTvNowShowing {
    data class Shown(
        val contentId: String,
        val title: String,
        val subtitle: String? = null,
        val posterUrl: String? = null,
        val backdropUrl: String? = null,
    )

    private val _shown = MutableStateFlow<Shown?>(null)
    val shown: StateFlow<Shown?> = _shown.asStateFlow()

    fun report(card: Card?) {
        _shown.value = card?.let(::shownOf)
    }

    /** The phone remote's line for [card]: its title, and year or meta under it. */
    fun shownOf(card: Card): Shown = Shown(
        contentId = card.id,
        title = card.title,
        subtitle = (listOfNotNull(card.year?.toString()) + card.meta.take(2)).distinct().joinToString(" · ").ifBlank { null },
        posterUrl = card.artwork.poster,
        backdropUrl = card.artwork.backdrop ?: card.artwork.still,
    )
}
