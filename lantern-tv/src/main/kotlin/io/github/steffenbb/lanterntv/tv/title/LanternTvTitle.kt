package io.github.steffenbb.lanterntv.tv.title

import io.github.steffenbb.lanterntv.api.model.mergedById
import io.github.steffenbb.lanterntv.tv.design.hygFocusRestorer

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Theaters
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Episode
import io.github.steffenbb.lanterntv.api.model.FriendActivity
import io.github.steffenbb.lanterntv.api.model.Person
import io.github.steffenbb.lanterntv.api.model.Row as RowModel
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.api.model.TitleDetail
import io.github.steffenbb.lanterntv.core.R
import io.github.steffenbb.lanterntv.core.data.FeedbackRepository
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.core.format.LanternFormat
import io.github.steffenbb.lanterntv.core.ratings.RatingChips
import io.github.steffenbb.lanterntv.core.ratings.TitleRatings
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import io.github.steffenbb.lanterntv.core.nav.PlayKind
import io.github.steffenbb.lanterntv.core.ui.LanternTitleViewModel
import io.github.steffenbb.lanterntv.core.ui.TitleEvent
import io.github.steffenbb.lanterntv.core.ui.TitleMedia
import io.github.steffenbb.lanterntv.core.ui.TitleUiState
import io.github.steffenbb.lanterntv.core.data.PlaybackChoice
import io.github.steffenbb.lanterntv.core.net.getOrNull
import io.github.steffenbb.lanterntv.api.model.FriendRef
import io.github.steffenbb.lanterntv.api.model.TrackStatus
import io.github.steffenbb.lanterntv.api.model.UserList
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.blur
import kotlinx.coroutines.launch
import io.github.steffenbb.lanterntv.tv.LocalLanternTvNavigator
import io.github.steffenbb.lanterntv.tv.R as TvR
import io.github.steffenbb.lanterntv.tv.calm.LocalLanternMotion
import io.github.steffenbb.lanterntv.tv.common.HygErrorState
import io.github.steffenbb.lanterntv.tv.design.HygArtwork
import io.github.steffenbb.lanterntv.tv.design.HygButton
import io.github.steffenbb.lanterntv.tv.design.HygButtonKind
import io.github.steffenbb.lanterntv.tv.design.HygChip
import io.github.steffenbb.lanterntv.tv.design.HygIcon
import io.github.steffenbb.lanterntv.tv.design.HygText
import io.github.steffenbb.lanterntv.tv.design.TileShape
import io.github.steffenbb.lanterntv.tv.design.TvType
import io.github.steffenbb.lanterntv.tv.design.hygFocusFrame
import io.github.steffenbb.lanterntv.tv.design.hygPressable
import io.github.steffenbb.lanterntv.tv.design.rememberFocusState
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackHandler
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackPanel
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackTarget
import io.github.steffenbb.lanterntv.tv.feedback.HygSidePanel
import io.github.steffenbb.lanterntv.tv.feedback.RatePicker
import io.github.steffenbb.lanterntv.tv.feedback.WhyPanelRoute
import io.github.steffenbb.lanterntv.tv.feedback.rememberFeedbackHandler
import io.github.steffenbb.lanterntv.tv.focus.PivotBringIntoViewSpec
import io.github.steffenbb.lanterntv.tv.rows.Avatar
import io.github.steffenbb.lanterntv.tv.rows.HygRow
import io.github.steffenbb.lanterntv.tv.rows.ProgressBar
import io.github.steffenbb.lanterntv.tv.rows.TileActions
import io.github.steffenbb.lanterntv.tv.rows.TitleOrLogo
import io.github.steffenbb.lanterntv.tv.rows.TvTileSize
import kotlinx.coroutines.delay
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** What the title page's buttons do. */
@Immutable
data class TitleCallbacks(
    val onPlay: (NavIntent.Play) -> Unit = {},
    val onTrailer: (key: String) -> Unit = {},
    val onToggleWatchlist: () -> Unit = {},
    val onRate: (Float) -> Unit = {},
    /** "Lyd og undertekster": the version and tracks chosen (null: automatic). */
    val onChoose: (PlaybackChoice?) -> Unit = {},
    val onEpisodeWatched: (Episode, Boolean) -> Unit = { _, _ -> },
    val onReveal: (Episode) -> Unit = {},
    val onStatus: (TrackStatus) -> Unit = {},
    val onRecommend: (FriendRef) -> Unit = {},
    val loadFriends: suspend () -> List<FriendRef> = { emptyList() },
    val loadLists: suspend () -> List<UserList> = { emptyList() },
    /** On a list or off it; true when it worked. */
    val onSetOnList: suspend (UserList, Boolean) -> Boolean = { _, _ -> false },
    val onOpenBrand: (String) -> Unit = {},
    val more: TvMoreActions = TvMoreActions(),
    val onSelectSeason: (Int) -> Unit = {},
    val onRetry: () -> Unit = {},
    val onOpenCard: (Card, rowId: String?) -> Unit = { _, _ -> },
    val onVisible: (List<String>) -> Unit = {},
)

enum class TitleSheet { Rate, Why, More, Audio, Status, Recommend, Lists }

/** Snapshot tests: an open sheet. */
@Immutable
data class TitlePreview(val sheet: TitleSheet? = null)

/** The Lantern title page for [contentId]. */
@Composable
fun LanternTvTitleScreen(contentId: String) {
    val navigator = LocalLanternTvNavigator.current
    val context = LocalContext.current
    val vm = koinViewModel<LanternTitleViewModel>(key = "lantern-title:$contentId") { parametersOf(contentId) }
    val state by vm.state.collectAsStateWithLifecycle()
    var resumedOnce by remember { mutableStateOf(false) }
    LifecycleResumeEffect(vm) {
        // Back from the player: progress and what plays next have moved.
        if (resumedOnce) vm.refresh() else resumedOnce = true
        onPauseOrDispose { }
    }
    val handler = rememberFeedbackHandler(koinInject<FeedbackRepository>())
    val trailerFailed = stringResource(TvR.string.hyg_tv_trailer_failed)
    val actionFailed = stringResource(R.string.hyg_tw_failed)
    LaunchedEffect(vm) {
        vm.events.collect { event ->
            val text = when (event) {
                is TitleEvent.Failed -> context.getString(R.string.hyg_tw_failed)
                is TitleEvent.Recommended -> context.getString(R.string.hyg_tw_recommended, event.friend)
                is TitleEvent.ListChanged -> context.getString(if (event.added) R.string.hyg_tw_added_to_list else R.string.hyg_tw_removed_from_list, event.list)
                is TitleEvent.Watched -> context.getString(if (event.watched) R.string.hyg_tw_marked_watched else R.string.hyg_tw_marked_unwatched)
            }
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        }
    }
    // For the phone remote: the title in front.
    val shownCard = state.detail?.card
    LaunchedEffect(shownCard) { shownCard?.let(io.github.steffenbb.lanterntv.tv.LanternTvNowShowing::report) }
    LocalTvTitlePlatform.current.Effects()
    // Wave 4: "Hvad skete der sidst?" and "Hvor kender jeg dem fra?".
    val extras = rememberTvTitleExtras(contentId)
    val isSeries = state.detail?.card?.kind == io.github.steffenbb.lanterntv.api.model.CardKind.SERIES
    val startedSeries = isSeries && (state.tracking?.progress ?: 0) > 0
    // "Titelmelodier": the theme quietly on repeat while the page is in front (never in Calm mode).
    io.github.steffenbb.lanterntv.core.media.TitleThemeSong(state.detail?.theme, calm = io.github.steffenbb.lanterntv.tv.calm.LocalLanternMotion.current.calm)
    LanternTvTitleContent(
        state = state,
        feedback = handler,
        callbacks = TitleCallbacks(
            onPlay = { intent ->
                extras.play(intent, isSeries) {
                    vm.playbackStarted(it)
                    navigator.play(it)
                }
            },
            onTrailer = { key -> if (!openYouTubeTrailer(context, key)) Toast.makeText(context, trailerFailed, Toast.LENGTH_SHORT).show() },
            // A local trailer plays inside the app, with the Silo player.
            onToggleWatchlist = vm::toggleWatchlist,
            onRate = vm::rate,
            onChoose = vm::choose,
            onEpisodeWatched = vm::setEpisodeWatched,
            onReveal = vm::reveal,
            onStatus = vm::setStatus,
            onRecommend = { vm.recommend(it, null) },
            loadFriends = {
                when (val res = vm.friends()) {
                    is io.github.steffenbb.lanterntv.core.net.LanternResult.Ok -> res.value
                    is io.github.steffenbb.lanterntv.core.net.LanternResult.Err -> {
                        Toast.makeText(context, actionFailed, Toast.LENGTH_SHORT).show()
                        emptyList()
                    }
                }
            },
            loadLists = {
                when (val res = vm.lists()) {
                    is io.github.steffenbb.lanterntv.core.net.LanternResult.Ok -> res.value
                    is io.github.steffenbb.lanterntv.core.net.LanternResult.Err -> {
                        Toast.makeText(context, actionFailed, Toast.LENGTH_SHORT).show()
                        emptyList()
                    }
                }
            },
            onSetOnList = vm::setOnList,
            onOpenBrand = navigator::openBrand,
            more = TvMoreActions(
                onWatched = vm::setWatched,
                onSeasonWatched = vm::setSeasonWatched,
                onFollow = vm::toggleFollow,
                onRemoveContinue = vm::removeFromContinue,
                onSpoilers = vm::setSpoilerProtection,
                onRecap = if (startedSeries) {
                    { extras.askRecap(state.selectedSeason, state.episodes?.takeIf { it.number == state.selectedSeason }?.episodes?.count { it.watched }) }
                } else null,
                onCast = { extras.castOpen = true },
            ),
            onSelectSeason = { vm.selectSeason(it) },
            onRetry = vm::retry,
            onOpenCard = { card, rowId -> navigator.go(vm.open(card, rowId ?: LanternTitleViewModel.MORE_LIKE_THIS_ROW)) },
            onVisible = vm::onVisible,
        ),
    )
    extras.Panels(onPerson = navigator::openPerson)
}

@Composable
fun LanternTvTitleContent(
    state: TitleUiState,
    feedback: FeedbackHandler,
    callbacks: TitleCallbacks,
    preview: TitlePreview? = null,
) {
    val detail = state.detail
    Box(Modifier.fillMaxSize().background(LanternColors.background)) {
        when {
            detail == null && state.loading -> TitleSkeleton()
            detail == null -> HygErrorState(state.failure ?: io.github.steffenbb.lanterntv.core.net.ApiFailure.NotFound("unknown_title"), callbacks.onRetry)
            else -> TitleBody(state, detail, feedback, callbacks, preview)
        }
    }
}

@Composable
private fun TitleBody(
    state: TitleUiState,
    detail: TitleDetail,
    feedback: FeedbackHandler,
    callbacks: TitleCallbacks,
    preview: TitlePreview?,
) {
    val card = detail.card
    var sheet by remember { mutableStateOf(preview?.sheet) }
    var feedbackTarget by remember { mutableStateOf<FeedbackTarget?>(null) }
    var episodeMenu by remember { mutableStateOf<Episode?>(null) }
    val playButton = remember { FocusRequester() }
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val motion = LocalLanternMotion.current
    var activeBackdrop by remember(detail.card.id) { mutableStateOf<String?>(null) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screenH = maxHeight
        // Full-bleed backdrop with the left and bottom scrims.
        HygArtwork(
            activeBackdrop ?: detail.backdrops.firstOrNull() ?: card.artwork.backdrop,
            card.artwork.thumbHash,
            null,
            Modifier.fillMaxSize(),
            width = if (motion.smallBackdrops) 480.dp else 960.dp,
            height = if (motion.smallBackdrops) 270.dp else 540.dp,
            showTitleFallback = false,
        )
        Box(Modifier.fillMaxSize().background(TitleLeftScrim))
        Box(Modifier.fillMaxSize().background(TitleBottomScrim))

        val tileActions = remember(callbacks) {
            TileActions(
                onOpen = callbacks.onOpenCard,
                onLongPress = { c, rowId -> feedbackTarget = FeedbackTarget(c, rowId) },
                onPlay = { intent, _, _ -> callbacks.onPlay(intent) },
            )
        }
        val spec = remember(listState, density, motion.calm) {
            PivotBringIntoViewSpec(listState, with(density) { (screenH * 0.3f).toPx() }, motion.calm)
        }
        CompositionLocalProvider(LocalBringIntoViewSpec provides spec) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().hygFocusRestorer(playButton).focusGroup(),
                contentPadding = PaddingValues(bottom = screenH * 0.5f),
                verticalArrangement = Arrangement.spacedBy(LanternSpacing.tvRowGap - 12.dp),
            ) {
                item(key = "top", contentType = "top") {
                    TitleTop(
                        state = state,
                        detail = detail,
                        height = screenH * 0.78f,
                        playButton = playButton,
                        callbacks = callbacks,
                        onRate = { sheet = TitleSheet.Rate },
                        onWhy = { sheet = TitleSheet.Why },
                        onMore = { sheet = TitleSheet.More },
                        onAudio = { sheet = TitleSheet.Audio },
                    )
                }
                detail.book?.let { book ->
                    item(key = "book", contentType = "book") {
                        TvBookAdaptationCard(book)
                    }
                }
                val filmSeries = detail.collectionRow
                if (filmSeries != null && filmSeries.items.isNotEmpty()) {
                    item(key = "film-series", contentType = "film-series") {
                        TvFilmSeriesRow(filmSeries) { c -> callbacks.onOpenCard(c, "film_series") }
                    }
                }
                if (detail.extras.isNotEmpty()) {
                    item(key = "extras", contentType = "extras") {
                        TvExtrasRow(detail.extras) { e -> callbacks.onPlay(NavIntent.Play(e.contentId, PlayKind.MOVIE, 0, fileId = e.fileId?.toIntOrNull())) }
                    }
                }
                if (detail.backdrops.size > 1) {
                    item(key = "gallery", contentType = "gallery") {
                        TvBackdropGalleryRow(detail.backdrops, card.title) { url -> activeBackdrop = url }
                    }
                }
                if (detail.seasons.isNotEmpty()) {
                    item(key = "episodes", contentType = "episodes") { Episodes(state, detail, callbacks, onEpisodeMenu = { episodeMenu = it }) }
                }
                if (detail.cast.isNotEmpty()) {
                    item(key = "cast", contentType = Style.PEOPLE) {
                        HygRow(castRow(detail.cast, stringResource(R.string.hyg_cast)), tileActions)
                    }
                }
                if (detail.moreLikeThis.isNotEmpty()) {
                    item(key = "more", contentType = Style.POSTER) {
                        HygRow(
                            RowModel(
                                id = LanternTitleViewModel.MORE_LIKE_THIS_ROW,
                                kind = "more_like_this",
                                style = Style.POSTER,
                                title = stringResource(R.string.hyg_more_like_this),
                                items = detail.moreLikeThis,
                                browsable = false,
                            ),
                            tileActions,
                            onVisible = { _, ids -> callbacks.onVisible(ids) },
                        )
                    }
                }
                if (detail.friendsActivity.isNotEmpty()) {
                    item(key = "friends", contentType = "friends") { FriendsActivity(detail.friendsActivity) }
                }
            }
        }
    }

    LaunchedEffect(detail.card.id) {
        if (preview != null) return@LaunchedEffect
        repeat(10) {
            delay(32)
            if (runCatching { playButton.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
        }
    }

    when (sheet) {
        TitleSheet.Rate -> {
            val first = remember { FocusRequester() }
            HygSidePanel(onDismiss = { sheet = null }, initialFocus = first) { close ->
                HygText(card.title, TvType.rowTitle, maxLines = 2)
                Spacer(Modifier.height(20.dp))
                RatePicker(state.myRating, first) { value ->
                    callbacks.onRate(value)
                    close()
                }
            }
        }
        TitleSheet.Why -> HygSidePanel(onDismiss = { sheet = null }) { WhyPanelRoute(card.id) }
        TitleSheet.More -> {
            val first = remember { FocusRequester() }
            val play = state.play
            val partyItem = play?.let {
                TvPlatformItem(
                    contentId = it.id,
                    type = if (it.kind == PlayKind.EPISODE) "episode" else "movie",
                    title = card.title,
                    subtitle = if (it.kind == PlayKind.EPISODE) card.meta.firstOrNull() else card.year?.toString(),
                    posterUrl = card.artwork.poster,
                    fileId = it.fileId ?: TitleMedia.version(detail, state.choice)?.fileId?.toIntOrNull(),
                )
            }
            val party = partyItem?.let { LocalTvTitlePlatform.current.watchParty(it) }
            HygSidePanel(onDismiss = { sheet = null }, initialFocus = first) { close ->
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    HygText(card.title, TvType.rowTitle, maxLines = 2)
                    Spacer(Modifier.height(16.dp))
                    val episodes = state.episodes?.takeIf { it.number == state.selectedSeason }?.episodes.orEmpty()
                    TvMorePanelContent(
                        detail = detail,
                        watched = state.watched,
                        status = state.tracking?.status,
                        following = state.following,
                        canResume = state.canResume,
                        selectedSeason = state.selectedSeason,
                        seasonWatched = episodes.isNotEmpty() && episodes.all { it.watched },
                        spoilerProtection = state.spoilerProtection,
                        watchParty = party,
                        first = first,
                        actions = callbacks.more.copy(
                            onPlayFromStart = { play?.let { callbacks.onPlay(it.copy(resumeSeconds = 0)) } },
                            onStatus = { sheet = TitleSheet.Status },
                            onAudio = { sheet = TitleSheet.Audio },
                            onRecommend = { sheet = TitleSheet.Recommend },
                            onLists = { sheet = TitleSheet.Lists },
                            onWhy = { sheet = TitleSheet.Why },
                        ),
                        close = close,
                    )
                }
            }
        }
        TitleSheet.Audio -> {
            val first = remember { FocusRequester() }
            HygSidePanel(onDismiss = { sheet = null }, initialFocus = first) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    TvAudioPanelContent(detail, state.choice, first, callbacks.onChoose)
                }
            }
        }
        TitleSheet.Status -> {
            val first = remember { FocusRequester() }
            HygSidePanel(onDismiss = { sheet = null }, initialFocus = first) { close ->
                TvStatusPanelContent(state.tracking, first) {
                    callbacks.onStatus(it)
                    close()
                }
            }
        }
        TitleSheet.Recommend -> {
            val first = remember { FocusRequester() }
            val friends by produceState<List<FriendRef>?>(null) { value = callbacks.loadFriends() }
            HygSidePanel(onDismiss = { sheet = null }, initialFocus = first.takeIf { !friends.isNullOrEmpty() }) { close ->
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    TvRecommendPanelContent(friends, first) {
                        callbacks.onRecommend(it)
                        close()
                    }
                }
            }
        }
        TitleSheet.Lists -> {
            val first = remember { FocusRequester() }
            var lists by remember { mutableStateOf<List<UserList>?>(null) }
            LaunchedEffect(Unit) { lists = callbacks.loadLists() }
            val scope = rememberCoroutineScope()
            HygSidePanel(onDismiss = { sheet = null }, initialFocus = first.takeIf { !lists.isNullOrEmpty() }) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    TvListsPanelContent(lists, first) { list, add ->
                        lists = lists?.map { if (it.id == list.id) it.copy(contains = add) else it }
                        scope.launch { if (!callbacks.onSetOnList(list, add)) lists = lists?.map { if (it.id == list.id) list else it } }
                    }
                }
            }
        }
        null -> Unit
    }
    episodeMenu?.let { episode ->
        val first = remember(episode.id) { FocusRequester() }
        val season = state.episodes?.number
        val title = listOfNotNull(season?.let { LanternFormat.episodeCode(it, episode.number) }, episode.title).joinToString(" · ")
        HygSidePanel(onDismiss = { episodeMenu = null }, initialFocus = first) { close ->
            TvEpisodePanelContent(
                title = title,
                episode = episode,
                hidden = state.hides(episode),
                first = first,
                onPlay = {
                    close()
                    callbacks.onPlay(NavIntent.Play(episode.id, PlayKind.EPISODE, episode.resumeSeconds?.takeIf { !episode.watched }))
                },
                onMark = {
                    callbacks.onEpisodeWatched(episode, it)
                    close()
                },
                onReveal = {
                    callbacks.onReveal(episode)
                    close()
                },
            )
        }
    }
    feedbackTarget?.let { target ->
        FeedbackPanel(target, feedback, onDismiss = { feedbackTarget = null }, onNotForMe = { feedback.notForMe(it) }, onFewerLikeRow = null)
    }
}

@Composable
private fun TitleTop(
    state: TitleUiState,
    detail: TitleDetail,
    height: Dp,
    playButton: FocusRequester,
    callbacks: TitleCallbacks,
    onRate: () -> Unit,
    onWhy: () -> Unit,
    onMore: () -> Unit,
    onAudio: () -> Unit,
) {
    val card = detail.card
    var expanded by remember { mutableStateOf(false) }
    val lang = androidx.compose.ui.platform.LocalConfiguration.current.locales.let { if (!it.isEmpty && it[0].language != "da") "en" else "da" }
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = height)
            .padding(start = LanternSpacing.tvSafeHorizontal, end = LanternSpacing.tvSafeHorizontal, top = LanternSpacing.tvSafeVertical + 40.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.Bottom),
    ) {
        TitleOrLogo(card, maxLogoHeight = 120.dp, maxLogoWidth = 360.dp, textStyle = if (card.title.length > 22) TvType.headline.copy(fontSize = TvType.headline.fontSize * 1.2f) else TvType.display)
        card.originalTitle?.takeIf { it.isNotBlank() && !it.equals(card.title, ignoreCase = true) }?.let { orig ->
            HygText(orig, TvType.meta, LanternColors.textMuted, maxLines = 1)
        }
        // One line of facts: "DR1 · 2010 · 4 sæsoner", the age in a box, the match.
        val meta = buildList {
            detail.networks.firstOrNull()?.name?.let { add(it) }
            card.year?.let { add(it.toString()) }
            val seasons = card.seasons ?: detail.seasons.count { it.number > 0 }.takeIf { it > 0 }
            if (seasons != null) add(io.github.steffenbb.lanterntv.core.format.CardFacts.seasons(seasons, lang))
            detail.runtimeMinutes?.let { add(LanternFormat.runtime(it, lang)) }
            if (seasons == null && detail.runtimeMinutes == null) addAll(card.meta.take(1))
        }.distinct().joinToString(" · ")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HygText(meta, TvType.meta, LanternColors.textMuted)
            LanternFormat.ageBadge(detail.ageRating ?: card.ageRating)?.let { io.github.steffenbb.lanterntv.tv.rows.AgeBox(it) }
            card.match?.let {
                HygText(stringResource(R.string.hyg_match, it), TvType.meta.copy(fontWeight = FontWeight.SemiBold), LanternColors.match(it))
            }
        }
        // One band for the rest: Silo's ratings (Rotten Tomatoes, IMDb else TMDB, Trakt), the picture
        // and sound formats, the genres.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            RatingChips(TitleRatings.badges(card.rating, detail.externalRatings, lang), TvType.label, spacing = 12.dp, plain = true)
            TvFormatChips(TitleMedia.formats(detail, state.choice))
            if (detail.genres.isNotEmpty()) HygText(detail.genres.take(3).joinToString(" · "), TvType.meta, LanternColors.text, maxLines = 1)
        }
        (detail.overview ?: card.overview)?.let { plot ->
            HygText(plot, TvType.body, LanternColors.textMuted, maxLines = if (expanded) 12 else 3, modifier = Modifier.widthIn(max = 600.dp))
        }
        if (detail.creators.isNotEmpty()) {
            HygText(
                stringResource(R.string.hyg_tw_creators, detail.creators.joinToString(", ") { it.name }),
                TvType.label,
                LanternColors.textMuted,
                maxLines = 1,
                modifier = Modifier.widthIn(max = 680.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.hygFocusRestorer(playButton).focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val play = state.play
            if (play != null) {
                val code = resumeCode(state, detail)
                HygButton(
                    when {
                        state.canResume && code != null -> stringResource(R.string.hyg_resume_episode, code)
                        state.canResume -> stringResource(R.string.hyg_resume)
                        else -> stringResource(R.string.hyg_play)
                    },
                    onClick = { callbacks.onPlay(play) },
                    icon = Icons.Rounded.PlayArrow,
                    kind = HygButtonKind.Primary,
                    modifier = Modifier.focusRequester(playButton),
                    previewKey = "title:play",
                    onPlay = { callbacks.onPlay(play) },
                )
            }
            detail.trailer?.let { trailer ->
                val local = trailer.contentId
                HygButton(
                    stringResource(R.string.hyg_trailer),
                    onClick = {
                        // A trailer on the server plays here; a YouTube one opens YouTube.
                        if (local != null) {
                            callbacks.onPlay(NavIntent.Play(local, PlayKind.MOVIE, 0, fileId = trailer.fileId?.toIntOrNull()))
                        } else if (trailer.key.isNotBlank()) {
                            callbacks.onTrailer(trailer.key)
                        }
                    },
                    icon = Icons.Rounded.Theaters,
                    previewKey = "title:trailer",
                )
            }
            HygButton(
                stringResource(R.string.hyg_my_list),
                onClick = callbacks.onToggleWatchlist,
                icon = if (state.inWatchlist) Icons.Rounded.Check else Icons.Rounded.Add,
                modifier = if (play == null) Modifier.focusRequester(playButton) else Modifier,
                previewKey = "title:list",
                contentDescription = stringResource(if (state.inWatchlist) R.string.hyg_remove_from_my_list else R.string.hyg_add_to_my_list),
            )
            HygButton(
                state.myRating?.let { LanternFormat.score(it, lang) ?: "" } ?: stringResource(R.string.hyg_rate),
                onClick = onRate,
                icon = if (state.myRating != null) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                previewKey = "title:rate",
                contentDescription = stringResource(R.string.hyg_rate),
            )
            HygButton(stringResource(R.string.hyg_tw_more_actions), onClick = onMore, icon = Icons.Rounded.MoreHoriz, previewKey = "title:more")
            if ((detail.overview?.length ?: 0) > 220) {
                HygChip(
                    stringResource(if (expanded) R.string.hyg_less else R.string.hyg_more),
                    onClick = { expanded = !expanded },
                    previewKey = "title:expand",
                )
            }
        }
        TvTitleChips(
            trackLine = tvTrackLine(detail, state.choice, lang),
            onAudio = onAudio.takeIf { TitleMedia.hasChoices(detail) },
            brands = detail.studios + detail.networks,
            onBrand = callbacks.onOpenBrand,
        )
        if (state.play == null && !detail.inSilo) {
            HygText(stringResource(TvR.string.hyg_tv_not_in_silo), TvType.label, LanternColors.textFaint)
        }
        val friendsLine = detail.friendsActivity.take(3).joinToString(", ") { f ->
            f.name.substringBefore(' ') + (f.rating?.let { " (" + LanternFormat.score(it, lang) + ")" } ?: "")
        }
        (card.callout ?: friendsLine.takeIf { it.isNotEmpty() }?.let { stringResource(TvR.string.hyg_tv_friends_seen, it) })?.let {
            HygText(it, TvType.body.copy(fontWeight = FontWeight.Medium), LanternColors.accent)
        }
    }
}

private val TitleLeftScrim = Brush.horizontalGradient(
    0f to LanternColors.scrim.copy(alpha = 0.94f),
    0.45f to LanternColors.scrim.copy(alpha = 0.72f),
    0.75f to Color.Transparent,
)
private val TitleBottomScrim = Brush.verticalGradient(
    0.35f to Color.Transparent,
    0.75f to LanternColors.scrim.copy(alpha = 0.9f),
    1f to LanternColors.background,
)

/** "S2:E5" for what "Fortsæt" plays, falling back to detail-level next episode when browsing other seasons. */
private fun resumeCode(state: TitleUiState, detail: TitleDetail): String? {
    val play = state.play ?: return null
    val id = play.id
    if (play.kind != PlayKind.EPISODE) return null
    val episodes = state.episodes
    val ep = episodes?.episodes?.firstOrNull { it.id == id }
    if (ep != null && episodes != null) return LanternFormat.episodeCode(episodes.number, ep.number)
    return detail.card.meta.firstOrNull { Regex("""^S\d+:E\d+$""").matches(it.trim()) }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun Episodes(state: TitleUiState, detail: TitleDetail, callbacks: TitleCallbacks, onEpisodeMenu: (Episode) -> Unit) {
    val firstEpisode = remember { FocusRequester() }
    val selectedSeason = remember { FocusRequester() }
    val lang = io.github.steffenbb.lanterntv.tv.rows.tvLanguage()
    val today = io.github.steffenbb.lanterntv.tv.rows.LocalHygToday.current()
    // The focused episode, told in full under the row (the screen's lower half is otherwise empty).
    var focusedEpisode by remember(state.selectedSeason) { mutableStateOf<Episode?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LazyRow(
            // Up from the episodes comes back to the season they belong to, not the tab level with the tile.
            Modifier
                .focusProperties { enter = { selectedSeason } }
                .focusGroup(),
            contentPadding = PaddingValues(horizontal = LanternSpacing.tvSafeHorizontal, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(detail.seasons, key = { it.number }) { season ->
                // "Sæson 2 · 10 afsnit": the count says what it counts.
                val name = season.name ?: LanternFormat.season(season.number, lang)
                HygChip(
                    listOfNotNull(name, season.episodeCount?.takeIf { it > 0 }?.let { io.github.steffenbb.lanterntv.core.format.CardFacts.episodes(it, lang) }).joinToString(" · "),
                    onClick = { callbacks.onSelectSeason(season.number) },
                    selected = season.number == state.selectedSeason,
                    previewKey = "season:${season.number}",
                    modifier = if (season.number == state.selectedSeason) Modifier.focusRequester(selectedSeason) else Modifier,
                )
            }
        }
        val episodes = state.episodes?.takeIf { it.number == state.selectedSeason }?.episodes
        when {
            episodes != null -> LazyRow(
                Modifier.hygFocusRestorer(firstEpisode).focusGroup(),
                contentPadding = PaddingValues(horizontal = LanternSpacing.tvSafeHorizontal, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(LanternSpacing.tvTileGap),
            ) {
                itemsIndexed(episodes, key = { _, ep -> ep.id }, contentType = { _, _ -> "episode" }) { index, ep ->
                    EpisodeTile(
                        ep,
                        state.episodes!!.number,
                        playing = ep.id == state.play?.id,
                        hidden = state.hides(ep),
                        onPlay = { callbacks.onPlay(NavIntent.Play(ep.id, PlayKind.EPISODE, ep.resumeSeconds?.takeIf { !ep.watched })) },
                        onMenu = { onEpisodeMenu(ep) },
                        modifier = (if (index == 0) Modifier.focusRequester(firstEpisode) else Modifier)
                            .onFocusChanged { if (it.hasFocus) focusedEpisode = ep },
                    )
                }
            }
            else -> Unit
        }
        val about = episodes?.let { list -> focusedEpisode?.takeIf { it in list } ?: list.firstOrNull { it.id == state.play?.id } }
        if (about != null) EpisodeAbout(about, state.episodes!!.number, state.hides(about), today, lang)
        when {
            episodes != null -> Unit
            state.episodesFailure != null -> HygText(
                stringResource(TvR.string.hyg_tv_episodes_failed),
                TvType.body,
                LanternColors.textMuted,
                modifier = Modifier.padding(horizontal = LanternSpacing.tvSafeHorizontal, vertical = 24.dp),
            )
            else -> Row(
                Modifier.padding(horizontal = LanternSpacing.tvSafeHorizontal, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(LanternSpacing.tvTileGap),
            ) {
                repeat(4) {
                    Box(Modifier.size(TvTileSize.episodeW, TvTileSize.episodeH).background(LanternColors.surface2, TileShape))
                }
            }
        }
    }
}

/** An episode: 16:9 still with progress, number and title, runtime, two lines of plot. */
@Composable
private fun EpisodeTile(
    ep: Episode,
    season: Int,
    playing: Boolean,
    hidden: Boolean,
    onPlay: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val flag = rememberFocusState("ep:${ep.id}")
    val lang = io.github.steffenbb.lanterntv.tv.rows.tvLanguage()
    val code = LanternFormat.episodeCode(season, ep.number)
    val label = listOfNotNull(code, ep.title, ep.runtimeMinutes?.let { LanternFormat.runtime(it, lang) }).joinToString(", ")
    Column(modifier.width(TvTileSize.episodeW), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier
                .size(TvTileSize.episodeW, TvTileSize.episodeH)
                .hygFocusFrame(flag.focused)
                .hygPressable(flag, label, onPlay, onLongClick = onMenu, onPlay = onPlay)
                .clip(TileShape)
                .background(LanternColors.surface),
        ) {
            if (hidden) {
                // On API < 31 Modifier.blur is a no-op; render only an opaque spoiler cover so stills never leak.
                if (android.os.Build.VERSION.SDK_INT >= 31) {
                    HygArtwork(ep.still, ep.thumbHash, ep.title, Modifier.fillMaxSize().blur(18.dp), width = TvTileSize.episodeW, height = TvTileSize.episodeH)
                    Box(Modifier.matchParentSize().background(LanternColors.background.copy(alpha = 0.65f)), contentAlignment = Alignment.Center) {
                        HygIcon(Icons.Rounded.VisibilityOff, LanternColors.text.copy(alpha = 0.85f), size = 26.dp)
                    }
                } else {
                    Box(Modifier.matchParentSize().background(LanternColors.surface2), contentAlignment = Alignment.Center) {
                        HygIcon(Icons.Rounded.VisibilityOff, LanternColors.text.copy(alpha = 0.85f), size = 26.dp)
                    }
                }
            } else {
                HygArtwork(ep.still, ep.thumbHash, ep.title, Modifier.fillMaxSize(), width = TvTileSize.episodeW, height = TvTileSize.episodeH)
            }
            if (!hidden && (flag.focused || playing)) {
                Box(
                    Modifier.align(Alignment.Center).size(44.dp).background(LanternColors.background.copy(alpha = 0.6f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) { HygIcon(Icons.Rounded.PlayArrow, LanternColors.text, size = 26.dp) }
            }
            if (ep.watched) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(8.dp).size(24.dp).background(LanternColors.success, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { HygIcon(Icons.Rounded.Check, LanternColors.background, size = 16.dp) }
            }
            val progress = ep.progress?.takeIf { it > 0f && !ep.watched }
            if (progress != null) ProgressBar(progress, Modifier.align(Alignment.BottomCenter))
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val epTitle = ep.title?.takeIf { it.isNotBlank() }?.let { "${ep.number}. $it" } ?: stringResource(TvR.string.hyg_tv_episode, ep.number)
            HygText(epTitle, TvType.meta.copy(fontWeight = FontWeight.SemiBold))
            val facts = episodeFacts(ep, io.github.steffenbb.lanterntv.tv.rows.LocalHygToday.current(), lang)
            if (facts.isNotEmpty()) HygText(facts, TvType.label, LanternColors.textMuted, maxLines = 1)
            if (hidden) {
                HygText(stringResource(R.string.hyg_tw_spoiler_hidden_tv), TvType.label, LanternColors.textFaint, maxLines = 1)
            } else {
                ep.overview?.let { HygText(it, TvType.label, LanternColors.textMuted, maxLines = 2) }
            }
        }
    }
}

/** "3. mar. 2010 · 23 min tilbage" (part seen) or "· 58 min". */
internal fun episodeFacts(ep: Episode, today: java.time.LocalDate, lang: String): String {
    val left = ep.runtimeMinutes?.let { runtime ->
        val progress = ep.progress?.takeIf { it > 0f && it < 1f && !ep.watched }
        if (progress != null) LanternFormat.timeLeft(kotlin.math.ceil(runtime * (1f - progress)).toInt(), lang) else LanternFormat.runtime(runtime, lang)
    }
    return listOfNotNull(io.github.steffenbb.lanterntv.core.format.CardFacts.airDate(ep.airDate, today, lang), left).joinToString(" · ")
}

/** The focused episode in full under the row: number and title, its facts, the whole plot (or the spoiler line). */
@Composable
private fun EpisodeAbout(ep: Episode, season: Int, hidden: Boolean, today: java.time.LocalDate, lang: String) {
    Column(
        Modifier
            .padding(start = LanternSpacing.tvSafeHorizontal, end = LanternSpacing.tvSafeHorizontal, top = 4.dp)
            .widthIn(max = 680.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val code = LanternFormat.episodeCode(season, ep.number)
        HygText(listOfNotNull(code, ep.title).joinToString(" · "), TvType.rowTitle, maxLines = 1)
        val facts = episodeFacts(ep, today, lang)
        if (facts.isNotEmpty()) HygText(facts, TvType.meta, LanternColors.textMuted)
        if (hidden) {
            HygText(stringResource(R.string.hyg_tw_spoiler_hidden_tv), TvType.body, LanternColors.textFaint, maxLines = 2)
        } else {
            ep.overview?.let { HygText(it, TvType.body, LanternColors.textMuted, maxLines = 5) }
        }
    }
}

private fun castRow(cast: List<Person>, title: String) = RowModel(
    id = "cast",
    kind = "cast",
    style = Style.PEOPLE,
    title = title,
    browsable = false,
    // One tile a person: a repeated id would crash the row (its keys)
    items = cast.mergedById().mapIndexed { i, person ->
        val id = person.id ?: "person:${person.name}:$i"
        Card(
            id = id,
            kind = CardKind.PERSON,
            title = person.name,
            meta = listOfNotNull(person.character),
            artwork = io.github.steffenbb.lanterntv.api.model.Artwork(poster = person.photo),
            action = if (person.id != null) Action.OpenPerson(person.id!!) else Action.OpenDetail(id),
        )
    },
)

@Composable
private fun FriendsActivity(friends: List<FriendActivity>) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        HygText(
            stringResource(R.string.hyg_friends),
            TvType.rowTitle,
            modifier = Modifier.padding(horizontal = LanternSpacing.tvSafeHorizontal),
        )
        androidx.compose.foundation.lazy.LazyRow(
            contentPadding = PaddingValues(horizontal = LanternSpacing.tvSafeHorizontal),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            itemsIndexed(friends.take(12), key = { i, f -> "${f.name}:$i" }, contentType = { _, _ -> "friend" }) { _, f ->
                val lang = io.github.steffenbb.lanterntv.tv.rows.tvLanguage()
                Row(
                    Modifier
                        .background(LanternColors.surface.copy(alpha = 0.85f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Avatar(f.name, null, size = 36.dp)
                    Column {
                        HygText(f.name, TvType.label.copy(fontWeight = FontWeight.SemiBold))
                        val line = listOfNotNull(f.rating?.let { "★ " + LanternFormat.score(it, lang) }, f.status?.let { friendStatus(it, lang) }).joinToString(" · ")
                        if (line.isNotEmpty()) HygText(line, TvType.label, LanternColors.textMuted)
                    }
                }
            }
        }
    }
}

/** Lantern Track's statuses in the active app language. */
private fun friendStatus(status: String, lang: String): String {
    val en = lang.startsWith("en")
    return when (status.lowercase()) {
        "completed" -> if (en) "Watched" else "Har set den"
        "in progress", "watching" -> if (en) "Watching" else "Ser nu"
        "planning" -> if (en) "Want to watch" else "Vil se"
        "paused" -> if (en) "Paused" else "Sat på pause"
        "dropped" -> if (en) "Dropped" else "Droppet"
        else -> status
    }
}

@Composable
private fun TitleSkeleton() {
    Column(
        Modifier.padding(start = LanternSpacing.tvSafeHorizontal, top = 220.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        listOf(360.dp to 64.dp, 260.dp to 18.dp, 520.dp to 18.dp, 480.dp to 18.dp).forEach { (w, h) ->
            Box(Modifier.size(w, h).background(LanternColors.surface2, RoundedCornerShape(6.dp)))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(4) { Box(Modifier.size(120.dp, 40.dp).background(LanternColors.surface2, RoundedCornerShape(50))) }
        }
    }
}

@Composable
private fun TvBackdropGalleryRow(
    backdrops: List<String>,
    title: String,
    onSelect: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HygText(
            stringResource(R.string.hyg_tw_gallery),
            TvType.rowTitle,
            modifier = Modifier.padding(horizontal = LanternSpacing.tvSafeHorizontal),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = LanternSpacing.tvSafeHorizontal),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            itemsIndexed(backdrops, key = { idx, url -> "bg:$idx:$url" }) { idx, url ->
                val flag = rememberFocusState("gallery:$idx")
                Box(
                    Modifier
                        .size(220.dp, 124.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(LanternColors.surface2)
                        .hygPressable(flag, title, { onSelect(url) }),
                ) {
                    HygArtwork(url, null, title, Modifier.fillMaxSize(), width = 220.dp, height = 124.dp, showTitleFallback = false)
                }
            }
        }
    }
}
