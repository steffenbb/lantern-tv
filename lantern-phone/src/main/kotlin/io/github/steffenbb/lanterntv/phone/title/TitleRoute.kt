package io.github.steffenbb.lanterntv.phone.title

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Episode
import io.github.steffenbb.lanterntv.api.model.FriendRef
import io.github.steffenbb.lanterntv.api.model.TitleDetail
import io.github.steffenbb.lanterntv.api.model.UserList
import io.github.steffenbb.lanterntv.core.R as CoreR
import io.github.steffenbb.lanterntv.core.format.LanternFormat
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import io.github.steffenbb.lanterntv.core.nav.PlayKind
import io.github.steffenbb.lanterntv.core.net.getOrNull
import io.github.steffenbb.lanterntv.core.ui.LanternTitleViewModel
import io.github.steffenbb.lanterntv.core.ui.TitleEvent
import io.github.steffenbb.lanterntv.core.ui.TitleMedia
import io.github.steffenbb.lanterntv.core.ui.TitleUiState
import io.github.steffenbb.lanterntv.phone.LocalLanternNavigator
import io.github.steffenbb.lanterntv.phone.feedback.FeedbackSheets
import io.github.steffenbb.lanterntv.phone.feedback.RateSheetContent
import io.github.steffenbb.lanterntv.phone.feedback.WhySheet
import io.github.steffenbb.lanterntv.phone.feedback.rememberFeedbackController
import io.github.steffenbb.lanterntv.phone.go
import io.github.steffenbb.lanterntv.phone.home.ScreenRowActions
import io.github.steffenbb.lanterntv.phone.ui.HygSheet
import io.github.steffenbb.lanterntv.phone.ui.currentLanguage
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** The title page's sheets. Episode and season sheets carry their target after a colon. */
private object Sheets {
    const val RATE = "rate"
    const val WHY = "why"
    const val MORE = "more"
    const val AUDIO = "audio"
    const val STATUS = "status"
    const val RECOMMEND = "recommend"
    const val LISTS = "lists"
    const val SEASON = "season:"
    const val EPISODE = "episode:"
}

/** The impressions row name for the film series row. */
private const val FILM_SERIES_ROW = "film_series"

/**
 * The Lantern title page for [contentId]. [openingArtwork] is the tapped
 * tile's image, shown while the page loads. Everything the forked client's
 * title page offered is here: versions and tracks ("Lyd og undertekster"),
 * downloads and Watch Party (through [LocalTitlePlatform]), plus tracking.
 */
@Composable
fun LanternPhoneTitle(
    contentId: String,
    modifier: Modifier = Modifier,
    openingArtwork: String? = null,
    openingThumbHash: String? = null,
    bottomInset: Dp = 0.dp,
) {
    val navigator = LocalLanternNavigator.current
    val platform = LocalTitlePlatform.current
    val viewModel = koinViewModel<LanternTitleViewModel>(key = "lantern-title-$contentId") { parametersOf(contentId) }
    val state by viewModel.state.collectAsState()
    val feedback = rememberFeedbackController()
    var sheet by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // Wave 4: "Hvad skete der sidst?" and "Hvor kender jeg dem fra?".
    val extras = io.github.steffenbb.lanterntv.phone.extras.rememberPhoneTitleExtras(contentId)

    // Back from the player: progress and what plays next have moved.
    var resumedOnce by remember { mutableStateOf(false) }
    LifecycleResumeEffect(viewModel) {
        if (resumedOnce) viewModel.refresh() else resumedOnce = true
        onPauseOrDispose { }
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            val text = when (event) {
                is TitleEvent.Failed -> context.getString(CoreR.string.hyg_tw_failed)
                is TitleEvent.Recommended -> context.getString(CoreR.string.hyg_tw_recommended, event.friend)
                is TitleEvent.ListChanged -> context.getString(
                    if (event.added) CoreR.string.hyg_tw_added_to_list else CoreR.string.hyg_tw_removed_from_list,
                    event.list,
                )
                is TitleEvent.Watched -> context.getString(if (event.watched) CoreR.string.hyg_tw_marked_watched else CoreR.string.hyg_tw_marked_unwatched)
            }
            feedback.snackbar.showSnackbar(text)
        }
    }

    val actions = remember(viewModel, navigator, extras) {
        val isSeries = { viewModel.state.value.detail?.card?.kind == CardKind.SERIES }
        object : TitleActions {
            override fun back() = navigator.back()
            override fun play() {
                val play = viewModel.state.value.play ?: return
                extras.play(play, isSeries()) {
                    viewModel.playbackStarted(it)
                    navigator.play(it)
                }
            }
            override fun playEpisode(episode: Episode) {
                val intent = NavIntent.Play(episode.id, PlayKind.EPISODE, episode.resumeSeconds?.takeIf { !episode.watched })
                extras.play(intent, isSeries()) {
                    viewModel.playbackStarted(it)
                    navigator.play(it)
                }
            }
            override fun trailer(key: String) = navigator.openTrailer(key)
            override fun playTrailer(contentId: String, fileId: String?) =
                navigator.play(NavIntent.Play(contentId, PlayKind.MOVIE, 0, fileId = fileId?.toIntOrNull()))
            override fun toggleWatchlist() = viewModel.toggleWatchlist()
            override fun rate() { sheet = Sheets.RATE }
            override fun why() { sheet = Sheets.WHY }
            override fun more() { sheet = Sheets.MORE }
            override fun audio() { sheet = Sheets.AUDIO }
            override fun openBrand(id: String) = navigator.openBrand(id)
            override fun openCard(card: Card) = navigator.go(viewModel.open(card, FILM_SERIES_ROW))
            override fun markEpisode(episode: Episode, watched: Boolean) = viewModel.setEpisodeWatched(episode, watched)
            override fun episodeMenu(episode: Episode) { sheet = Sheets.EPISODE + episode.id }
            override fun seasonMenu(number: Int) { sheet = Sheets.SEASON + number }
            override fun reveal(episode: Episode) = viewModel.reveal(episode)
            override fun selectSeason(number: Int) = viewModel.selectSeason(number)
            override fun retry() = viewModel.retry()
            override fun undoNotForMe() = viewModel.undoNotForMe()
        }
    }
    val rowActions = remember(viewModel, navigator, feedback) {
        ScreenRowActions(
            navigator,
            feedback,
            openCard = { card, rowId ->
                when {
                    card.kind == CardKind.PERSON -> (card.action as? Action.OpenPerson)?.let { NavIntent.OpenPerson(it.personId) }
                    else -> viewModel.open(card, rowId ?: LanternTitleViewModel.MORE_LIKE_THIS_ROW)
                }
            },
            openRow = { row -> NavIntent.OpenRow(row.id, null) },
            report = { _, ids -> viewModel.onVisible(ids) },
        )
    }
    PhoneTitleContent(
        state = state,
        actions = actions,
        rowActions = rowActions,
        modifier = modifier,
        openingArtwork = openingArtwork,
        openingThumbHash = openingThumbHash,
        snackbar = feedback.snackbar,
        bottomInset = bottomInset,
    )
    val detail = state.detail
    // "Titelmelodier": the theme quietly on repeat while the page is in front (never in Calm mode).
    io.github.steffenbb.lanterntv.core.media.TitleThemeSong(detail?.theme, calm = io.github.steffenbb.lanterntv.phone.ui.LocalCalmMode.current)
    val open = sheet
    if (detail != null && open != null) {
        val card = detail.card
        HygSheet(onDismiss = { sheet = null }) {
            when {
                open == Sheets.RATE -> RateSheetContent(card, state.myRating, onRate = {
                    viewModel.rate(it)
                    sheet = null
                })
                open == Sheets.WHY -> WhySheet(card)
                open == Sheets.MORE -> {
                    val item = platformItem(state, detail)
                    TitleMoreSheetContent(
                        card = card,
                        detail = detail,
                        watched = state.watched,
                        statusLabel = state.tracking?.status?.let { statusLabel(it) },
                        following = state.following,
                        canResume = state.canResume,
                        spoilerProtection = state.spoilerProtection,
                        download = item?.takeIf { card.kind == CardKind.MOVIE }?.let { platform.download(it) },
                        watchParty = item?.let { platform.watchParty(it) },
                        showOnTv = platform.showOnTv(card.id)?.let { action -> action.copy(onClick = { action.onClick(); sheet = null }) },
                        canRecap = card.kind == CardKind.SERIES && (state.tracking?.progress ?: 0) > 0,
                        canCast = true,
                        actions = object : TitleMoreActions {
                            override fun markWatched(watched: Boolean) {
                                viewModel.setWatched(watched)
                                sheet = null
                            }
                            override fun status() { sheet = Sheets.STATUS }
                            override fun audio() { sheet = Sheets.AUDIO }
                            override fun recommend() { sheet = Sheets.RECOMMEND }
                            override fun lists() { sheet = Sheets.LISTS }
                            override fun follow() = viewModel.toggleFollow()
                            override fun removeFromContinue() {
                                viewModel.removeFromContinue()
                                sheet = null
                            }
                            override fun spoilers(on: Boolean) = viewModel.setSpoilerProtection(on)
                            override fun recap() {
                                sheet = null
                                extras.askRecap(state.selectedSeason, state.episodes?.takeIf { it.number == state.selectedSeason }?.episodes?.count { it.watched })
                            }
                            override fun cast() {
                                sheet = null
                                extras.castOpen = true
                            }
                            override fun playFromStart() {
                                sheet = null
                                state.play?.let {
                                    val intent = it.copy(resumeSeconds = 0)
                                    viewModel.playbackStarted(intent)
                                    navigator.play(intent)
                                }
                            }
                        },
                    )
                }
                open == Sheets.AUDIO -> AudioSheetContent(detail, state.choice, onChoose = viewModel::choose)
                open == Sheets.STATUS -> StatusSheetContent(state.tracking, onStatus = {
                    viewModel.setStatus(it)
                    sheet = null
                })
                open == Sheets.RECOMMEND -> {
                    val friends by produceState<List<FriendRef>?>(null, viewModel) {
                        value = when (val res = viewModel.friends()) {
                            is io.github.steffenbb.lanterntv.core.net.LanternResult.Ok -> res.value
                            is io.github.steffenbb.lanterntv.core.net.LanternResult.Err -> {
                                feedback.snackbar.showSnackbar(context.getString(CoreR.string.hyg_tw_failed))
                                emptyList()
                            }
                        }
                    }
                    RecommendSheetContent(card, friends, onSend = { friend, note ->
                        viewModel.recommend(friend, note)
                        sheet = null
                    })
                }
                open == Sheets.LISTS -> {
                    var lists by remember { mutableStateOf<List<UserList>?>(null) }
                    LaunchedEffect(viewModel) {
                        lists = when (val res = viewModel.lists()) {
                            is io.github.steffenbb.lanterntv.core.net.LanternResult.Ok -> res.value
                            is io.github.steffenbb.lanterntv.core.net.LanternResult.Err -> {
                                feedback.snackbar.showSnackbar(context.getString(CoreR.string.hyg_tw_failed))
                                emptyList()
                            }
                        }
                    }
                    ListsSheetContent(
                        card,
                        lists,
                        onToggle = { list, add ->
                            // The tick moves at once; a refusal puts it back.
                            lists = lists?.map { if (it.id == list.id) it.copy(contains = add) else it }
                            scope.launch {
                                if (!viewModel.setOnList(list, add)) lists = lists?.map { if (it.id == list.id) list else it }
                            }
                        },
                        onCreate = { name ->
                            scope.launch { viewModel.createList(name)?.let { created -> lists = listOf(created) + lists.orEmpty() } }
                        },
                    )
                }
                open.startsWith(Sheets.SEASON) -> {
                    val number = open.removePrefix(Sheets.SEASON).toIntOrNull()
                    if (number != null) {
                        val episodes = state.episodes?.takeIf { it.number == number }?.episodes.orEmpty()
                        val allWatched = episodes.isNotEmpty() && episodes.all { it.watched }
                        val label = detail.seasons.firstOrNull { it.number == number }?.name?.takeIf { it.isNotBlank() }
                            ?: LanternFormat.season(number, currentLanguage())
                        SeasonSheetContent(
                            label,
                            number,
                            allWatched,
                            download = platform.downloadSeason(card.id, number),
                            onMark = { watched ->
                                viewModel.setSeasonWatched(number, watched)
                                sheet = null
                            },
                        )
                    }
                }
                open.startsWith(Sheets.EPISODE) -> {
                    val episode = state.episodes?.episodes?.firstOrNull { it.id == open.removePrefix(Sheets.EPISODE) }
                    if (episode != null) {
                        val title = episode.title?.takeIf { it.isNotBlank() } ?: stringResource(CoreR.string.hyg_tw_episode_n, episode.number)
                        EpisodeSheetContent(
                            episode,
                            listOfNotNull(state.episodes?.number?.let { LanternFormat.episodeCode(it, episode.number) }, title).joinToString(" · "),
                            hidden = state.hides(episode),
                            download = platform.download(
                                PlatformItem(
                                    contentId = episode.id,
                                    type = "episode",
                                    title = title,
                                    subtitle = state.episodes?.number?.let { LanternFormat.episodeCode(it, episode.number) },
                                    posterUrl = episode.still ?: card.artwork.poster,
                                    fileId = episode.fileId?.toIntOrNull(),
                                    seriesId = card.id,
                                ),
                            ),
                            onPlay = {
                                actions.playEpisode(episode)
                                sheet = null
                            },
                            onMark = { watched ->
                                viewModel.setEpisodeWatched(episode, watched)
                                sheet = null
                            },
                            onReveal = {
                                viewModel.reveal(episode)
                                sheet = null
                            },
                        )
                    }
                }
            }
        }
    }
    platform.Dialogs()
    FeedbackSheets(feedback)
    extras.Sheets(onPerson = navigator::openPerson)
}

/** What the platform features act on: the film, or the episode "Afspil" plays; null when nothing plays. */
internal fun platformItem(state: TitleUiState, detail: TitleDetail): PlatformItem? {
    val play = state.play ?: return null
    val card = detail.card
    val episode = play.kind == PlayKind.EPISODE
    return PlatformItem(
        contentId = play.id,
        type = if (episode) "episode" else "movie",
        title = card.title,
        subtitle = if (episode) card.meta.firstOrNull() else card.year?.toString(),
        posterUrl = card.artwork.poster,
        fileId = play.fileId ?: TitleMedia.version(detail, state.choice)?.fileId?.toIntOrNull(),
        seriesId = card.id.takeIf { episode },
    )
}
