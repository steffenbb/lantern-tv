package org.siloserver.silo.tv.ui.navigation

// Lantern glue: Watch Party from the Lantern TV title page ("Mere"),
// through the forked app's own hosting flow, instead of its title page.

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.navigation.NavHostController
import io.github.steffenbb.lanterntv.tv.title.TvPlatformAction
import io.github.steffenbb.lanterntv.tv.title.TvPlatformItem
import io.github.steffenbb.lanterntv.tv.title.TvTitlePlatform
import org.koin.compose.koinInject
import org.siloserver.silo.tv.ui.screens.watchparty.TvWatchPartyDetailEffects
import org.siloserver.silo.tv.ui.screens.watchparty.TvWatchPartyDetailEntry
import org.siloserver.silo.tv.ui.screens.watchparty.rememberTvWatchPartyDetailEntry
import org.siloserver.silo.tv.ui.screens.watchparty.rememberTvWatchPartyDetailOption
import org.siloserver.silo.viewmodel.WatchPartyItem
import org.siloserver.silo.watchtogether.WatchPartyDestination
import org.siloserver.silo.repository.WatchTogetherRepository

@Stable
internal class AppTvTitlePlatform(
    private val nav: NavHostController,
    private val entry: TvWatchPartyDetailEntry,
) : TvTitlePlatform {
    @Composable
    override fun watchParty(item: TvPlatformItem): TvPlatformAction? {
        val option = rememberTvWatchPartyDetailOption(
            entry,
            WatchPartyItem(
                contentId = item.contentId,
                contentType = item.type,
                title = item.title,
                subtitle = item.subtitle,
                posterUrl = item.posterUrl,
                fileId = item.fileId,
            ),
        ) ?: return null
        return TvPlatformAction(option.title, option.subtitle, option.onSelect)
    }

    @Composable
    override fun Effects() {
        val repository: WatchTogetherRepository = koinInject()
        TvWatchPartyDetailEffects(entry) { destination -> openWatchParty(destination, repository) }
    }

    /** The hub, the lobby or the party's player, as the forked title page goes there. */
    private fun openWatchParty(destination: WatchPartyDestination?, repository: WatchTogetherRepository) {
        when (destination) {
            null -> nav.navigate(TvRoute.WatchPartyHub().route) { launchSingleTop = true }
            is WatchPartyDestination.Lobby -> nav.navigate(TvRoute.WatchPartyLobby(destination.roomId).route) { launchSingleTop = true }
            is WatchPartyDestination.Player -> {
                val room = repository.roomSnapshot.value?.takeIf { it.roomId == destination.roomId }
                val contentId = room?.selectedContentId?.takeIf { it.isNotBlank() } ?: destination.roomId
                nav.navigate(
                    TvRoute.Player(
                        contentId = contentId,
                        fileId = room?.selectedFileId,
                        libraryId = room?.selectedLibraryId,
                        roomId = destination.roomId,
                    ).route,
                ) { launchSingleTop = true }
            }
        }
    }
}

@Composable
internal fun rememberAppTvTitlePlatform(nav: NavHostController): TvTitlePlatform {
    val entry = rememberTvWatchPartyDetailEntry()
    return remember(nav, entry) { AppTvTitlePlatform(nav, entry) }
}
