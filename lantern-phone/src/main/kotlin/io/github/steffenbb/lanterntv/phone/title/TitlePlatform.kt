package io.github.steffenbb.lanterntv.phone.title

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf

/** What the title page plays, downloads or shares in a Watch Party: Silo's ids and what to show. */
@Immutable
data class PlatformItem(
    /** The film or episode (for a series, the episode "Afspil" plays). */
    val contentId: String,
    /** "movie" or "episode". */
    val type: String,
    val title: String,
    val subtitle: String? = null,
    val posterUrl: String? = null,
    /** Silo's file id of the chosen or default version, when known. */
    val fileId: Int? = null,
    /** The series, for an episode. */
    val seriesId: String? = null,
)

/** A platform feature offered on the title page. [state] is a short status ("Henter 40 %"). */
@Immutable
data class PlatformAction(
    val label: String,
    val onClick: () -> Unit,
    val state: String? = null,
    val active: Boolean = false,
)

/**
 * The forked app's own features, offered from the Lantern title page
 * without opening its title page: downloads (its download manager) and
 * Watch Party (its hosting flow). The app provides one; screenshot tests and
 * previews get [None]. Each returns null when the feature is off or does
 * not apply.
 */
@Stable
interface TitlePlatform {
    /** Download [item] (a film), or report its download. */
    @Composable
    fun download(item: PlatformItem): PlatformAction? = null

    /** Download season [season] of series [seriesId]. */
    @Composable
    fun downloadSeason(seriesId: String, season: Int): PlatformAction? = null

    /** Host a Watch Party with [item] (or add it to / suggest it in the party). */
    @Composable
    fun watchParty(item: PlatformItem): PlatformAction? = null

    /** "Vis på tv": open title [contentId] on the TV the phone remote controls, when one is connected. */
    @Composable
    fun showOnTv(contentId: String): PlatformAction? = null

    /** Dialogs the features need (confirmations), composed once by the page. */
    @Composable
    fun Dialogs() {}

    object None : TitlePlatform
}

val LocalTitlePlatform = staticCompositionLocalOf<TitlePlatform> { TitlePlatform.None }
