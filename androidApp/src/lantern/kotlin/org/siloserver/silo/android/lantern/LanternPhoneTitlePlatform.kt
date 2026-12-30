package org.siloserver.silo.android.lantern

// Lantern glue: the forked app's downloads and Watch Party, offered from the
// Lantern title page ("Mere" and the season menu) instead of from the
// forked client's own title page.

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavHostController
import io.github.steffenbb.lanterntv.core.R as CoreR
import io.github.steffenbb.lanterntv.phone.title.PlatformAction
import io.github.steffenbb.lanterntv.phone.title.PlatformItem
import io.github.steffenbb.lanterntv.phone.title.TitlePlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.koin.core.qualifier.named
import org.siloserver.silo.android.ui.navigation.Route
import org.siloserver.silo.android.ui.screens.watchparty.WatchPartyHandoff
import org.siloserver.silo.android.ui.screens.watchparty.rememberWatchPartyDetailActions
import org.siloserver.silo.common.downloads.DownloadEnqueuer
import org.siloserver.silo.common.i18n.errorText
import org.siloserver.silo.common.i18n.text
import org.siloserver.silo.model.download.DownloadStatus
import org.siloserver.silo.model.download.statusEnum
import org.siloserver.silo.network.ApiResult
import org.siloserver.silo.repository.DownloadsRepository
import org.siloserver.silo.viewmodel.WatchPartyItem
import org.siloserver.silo.common.R as CommonR

/**
 * Downloads through the forked app's [DownloadEnqueuer] (its Downloads tab
 * manages them afterwards) and Watch Party through its own hosting flow:
 * the same calls its title page makes.
 *
 * Downloads run on the app-scoped `lanternScope` so closing the bottom sheet
 * never cancels an in-flight enqueue. Watch Party confirmation dialogs are
 * composed inside [Dialogs] (outside `HygSheet`) so dismissing the sheet never
 * hides the dialog.
 */
@Stable
internal class AppTitlePlatform(
    private val navController: NavHostController,
    private val openDownloads: () -> Unit,
) : TitlePlatform {

    private var activeWatchPartyItem by mutableStateOf<PlatformItem?>(null)
    private var readyWatchPartyAction by mutableStateOf<Pair<PlatformItem, PlatformAction>?>(null)

    @Composable
    override fun download(item: PlatformItem): PlatformAction? {
        val isEpisode = item.type == "episode"
        val fileId = item.fileId
        if (fileId == null && !isEpisode) return null
        val downloads: DownloadsRepository = koinInject()
        val enqueuer: DownloadEnqueuer = koinInject()
        val catalog: org.siloserver.silo.repository.CatalogRepository = koinInject()
        val appScope: CoroutineScope = koinInject(named("lanternScope"))
        val capability by downloads.capability.collectAsState()
        LaunchedEffect(downloads) { if (downloads.capability.value == null) downloads.refreshCapability() }
        // Unknown capability still offers it; the server answers a refusal with a reason.
        if (capability?.let { !it.enabled || !it.downloadAllowed } == true) return null
        val records by downloads.records.collectAsState()
        val record = (fileId?.let { id -> records.firstOrNull { it.mediaFileId == id && it.contentId == item.contentId } ?: records.firstOrNull { it.mediaFileId == id } })
            ?: records.firstOrNull { it.contentId == item.contentId }
        val status = record?.statusEnum()
        val context = LocalContext.current.applicationContext
        val label = stringResource(CoreR.string.hyg_tw_download)
        return when (status) {
            DownloadStatus.Completed -> PlatformAction(
                stringResource(CoreR.string.hyg_tw_downloaded),
                onClick = openDownloads,
                state = null,
                active = true,
            )
            DownloadStatus.Preparing, DownloadStatus.Ready, DownloadStatus.Queued, DownloadStatus.Downloading -> {
                val percent = record.fileSize.takeIf { it > 0 }?.let { (record.bytesSent * 100 / it).toInt().coerceIn(0, 100) }
                PlatformAction(
                    stringResource(CoreR.string.hyg_tw_downloading),
                    onClick = openDownloads,
                    state = percent?.let { "$it %" },
                    active = true,
                )
            }
            else -> PlatformAction(label, onClick = {
                start(appScope, context) {
                    val episodeSeriesId = item.seriesId
                    if (isEpisode && episodeSeriesId != null) {
                        val detail = (catalog.getItemDetail(item.contentId) as? ApiResult.Success)?.data
                        val resolvedFileId = fileId ?: detail?.versions?.firstOrNull()?.fileId
                            ?: return@start ApiResult.Error(404, "not_found", "No downloadable file found")
                        enqueuer.startEpisode(
                            seriesContentId = episodeSeriesId,
                            episodeContentId = item.contentId,
                            fileId = resolvedFileId,
                            seriesTitle = detail?.seriesTitle ?: item.title,
                            seasonNumber = detail?.seasonNumber,
                            episodeNumber = detail?.episodeNumber,
                            episodeTitle = detail?.title ?: item.title,
                            posterUrl = item.posterUrl,
                        )
                    } else {
                        enqueuer.start(contentId = item.contentId, fileId = fileId!!, displayTitle = item.title)
                    }
                }
            })
        }
    }

    @Composable
    override fun downloadSeason(seriesId: String, season: Int): PlatformAction? {
        val downloads: DownloadsRepository = koinInject()
        val enqueuer: DownloadEnqueuer = koinInject()
        val appScope: CoroutineScope = koinInject(named("lanternScope"))
        val capability by downloads.capability.collectAsState()
        if (capability?.let { !it.enabled || !it.downloadAllowed } == true) return null
        val context = LocalContext.current.applicationContext
        return PlatformAction(stringResource(CoreR.string.hyg_tw_download_season, season), onClick = {
            start(appScope, context) { enqueuer.startSeason(seriesId, season) }
        })
    }

    private fun start(scope: CoroutineScope, context: android.content.Context, call: suspend () -> ApiResult<*>) {
        scope.launch {
            val result = call()
            val text = if (result is ApiResult.Success) {
                context.getString(CommonR.string.downloads_action_started)
            } else {
                result.errorText(CommonR.string.detail_error_downloadStart).text(context)
            }
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
            }
        }
    }

    @Composable
    override fun showOnTv(contentId: String): PlatformAction? {
        val cast: org.siloserver.silo.android.cast.SiloCastController = koinInject()
        val state by cast.state.collectAsState()
        // Only a connected Lantern TV opens titles from here.
        if (!state.tvRemote || !state.isConnected) return null
        val tv = state.connectedTarget?.pickerTitle?.takeIf { it.isNotBlank() } ?: return null
        val context = LocalContext.current
        val opened = stringResource(io.github.steffenbb.lanterntv.phone.R.string.hyg_rm_shown_on_tv, tv)
        return PlatformAction(
            label = stringResource(io.github.steffenbb.lanterntv.phone.R.string.hyg_rm_show_on_tv),
            onClick = {
                val sent = cast.sendRemote(org.siloserver.silo.cast.SiloCastRemoteInput(openContentId = contentId))
                if (sent) Toast.makeText(context, opened, Toast.LENGTH_SHORT).show()
            },
            state = tv,
        )
    }

    @Composable
    override fun watchParty(item: PlatformItem): PlatformAction? {
        SideEffect {
            if (activeWatchPartyItem != item) activeWatchPartyItem = item
        }
        return readyWatchPartyAction?.takeIf { it.first == item }?.second
    }

    @Composable
    override fun Dialogs() {
        val item = activeWatchPartyItem ?: return
        val handoff: WatchPartyHandoff = koinInject()
        val (party, dialogs) = rememberWatchPartyDetailActions(
            onHost = { host -> navController.navigate(Route.WatchPartyHub(host = handoff.offerHost(host)).route) },
            onSelectedWhilePlaying = { room ->
                // Everyone switched to this title: into the party's player, as the forked title page does.
                val contentId = room.selectedContentId?.takeIf { it.isNotBlank() } ?: return@rememberWatchPartyDetailActions
                navController.navigate(
                    Route.Player(contentId = contentId, fileId = room.selectedFileId, libraryId = room.selectedLibraryId, roomId = room.roomId).route,
                )
            },
        )
        dialogs()
        val computed = party.actionFor(
            WatchPartyItem(
                contentId = item.contentId,
                contentType = item.type,
                title = item.title,
                subtitle = item.subtitle,
                posterUrl = item.posterUrl,
                fileId = item.fileId,
            ),
        )?.let { PlatformAction(it.label, onClick = it.onClick) }
        SideEffect {
            val next = computed?.let { item to it }
            if (readyWatchPartyAction != next) readyWatchPartyAction = next
        }
    }
}

@Composable
internal fun rememberAppTitlePlatform(navController: NavHostController, openDownloads: () -> Unit): TitlePlatform =
    remember(navController) { AppTitlePlatform(navController, openDownloads) }
