package io.github.steffenbb.lanterntv.tv.discovery

import io.github.steffenbb.lanterntv.tv.design.hygFocusRestorer

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.steffenbb.lanterntv.api.model.Brand
import io.github.steffenbb.lanterntv.api.model.BrowseQuery
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.UserList
import io.github.steffenbb.lanterntv.core.R
import io.github.steffenbb.lanterntv.core.data.BrowseRepository
import io.github.steffenbb.lanterntv.core.data.DiscoveryRepository
import io.github.steffenbb.lanterntv.core.data.FeedbackRepository
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.core.net.LanternResult
import io.github.steffenbb.lanterntv.core.ui.FinishAnswer
import io.github.steffenbb.lanterntv.core.ui.LanternBrandViewModel
import io.github.steffenbb.lanterntv.core.ui.LanternCollectionViewModel
import io.github.steffenbb.lanterntv.core.ui.LanternLabels
import io.github.steffenbb.lanterntv.core.ui.LanternListsViewModel
import io.github.steffenbb.lanterntv.core.ui.LanternSurpriseViewModel
import io.github.steffenbb.lanterntv.core.ui.ListsUiState
import io.github.steffenbb.lanterntv.core.ui.LoadedPageViewModel
import io.github.steffenbb.lanterntv.core.ui.SurpriseUiState
import io.github.steffenbb.lanterntv.tv.LocalLanternTvNavigator
import io.github.steffenbb.lanterntv.tv.calm.LocalLanternMotion
import io.github.steffenbb.lanterntv.tv.common.HygErrorState
import io.github.steffenbb.lanterntv.tv.design.HygArtwork
import io.github.steffenbb.lanterntv.tv.design.HygButton
import io.github.steffenbb.lanterntv.tv.design.HygButtonKind
import io.github.steffenbb.lanterntv.tv.design.HygIcon
import io.github.steffenbb.lanterntv.tv.design.HygText
import io.github.steffenbb.lanterntv.tv.design.PillShape
import io.github.steffenbb.lanterntv.tv.design.TileShape
import io.github.steffenbb.lanterntv.tv.design.TvType
import io.github.steffenbb.lanterntv.tv.design.hygFocusFrame
import io.github.steffenbb.lanterntv.tv.design.hygPressable
import io.github.steffenbb.lanterntv.tv.design.rememberFocusState
import io.github.steffenbb.lanterntv.tv.design.safeStart
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackPanel
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackTarget
import io.github.steffenbb.lanterntv.tv.feedback.HygSidePanel
import io.github.steffenbb.lanterntv.tv.feedback.rememberFeedbackHandler
import io.github.steffenbb.lanterntv.tv.focus.PivotBringIntoViewSpec
import io.github.steffenbb.lanterntv.tv.page.LanternTvPageContent
import io.github.steffenbb.lanterntv.tv.page.PageCallbacks
import io.github.steffenbb.lanterntv.tv.rows.LogoCard
import io.github.steffenbb.lanterntv.tv.rows.ProgressBar
import io.github.steffenbb.lanterntv.tv.rows.TileActions
import io.github.steffenbb.lanterntv.tv.rows.metaLine
import io.github.steffenbb.lanterntv.tv.rows.playIntentFor
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

// ---- Brand and film series pages ----

/** A studio's or network's page: its logo over the detail area, then its rows ("Se alle" sorts and filters). */
@Composable
fun LanternTvBrandScreen(brandId: String) {
    val vm = koinViewModel<LanternBrandViewModel>(key = "lantern-brand:$brandId") { parametersOf(brandId) }
    val brandPage by vm.brandPage.collectAsStateWithLifecycle()
    val brand by vm.brand.collectAsStateWithLifecycle()
    val navigator = LocalLanternTvNavigator.current
    val cols = brandPage?.collections.orEmpty()
    LoadedPageScreen(
        vm,
        header = { brand?.let { b -> BrandHeader(b, brandPage) } },
        leadingItem = if (cols.isNotEmpty()) {
            {
                io.github.steffenbb.lanterntv.tv.person.TvFranchiseStrip(
                    title = stringResource(R.string.hyg_franchises),
                    items = cols.map {
                        io.github.steffenbb.lanterntv.tv.person.TvFranchiseItem(it.id, it.name, it.seen, it.total, it.backdrop ?: it.poster)
                    },
                    onOpen = { colId -> navigator.go(io.github.steffenbb.lanterntv.core.nav.NavIntent.OpenCollection(colId)) },
                )
            }
        } else {
            null
        },
    )
}

/** A film series: backdrop header, owned progress bar, "Next unseen" CTA, and a multi-column D-pad grid. */
@Composable
fun LanternTvCollectionScreen(collectionId: String) {
    val vm = koinViewModel<LanternCollectionViewModel>(key = "lantern-collection:$collectionId") { parametersOf(collectionId) }
    val browse = koinInject<BrowseRepository>()
    val feedback = rememberFeedbackHandler(koinInject<FeedbackRepository>())
    val navigator = LocalLanternTvNavigator.current
    val state by vm.page.collectAsStateWithLifecycle()
    val collectionRow = state.rows.firstOrNull()
    val hero = state.hero.firstOrNull()
    var resumedOnce by remember(collectionId) { mutableStateOf(false) }
    LifecycleResumeEffect(vm) {
        if (resumedOnce) vm.retry() else resumedOnce = true
        onPauseOrDispose { }
    }
    var extraItems by remember(collectionId) { mutableStateOf<List<Card>>(emptyList()) }
    var nextCursor by remember(collectionId) { mutableStateOf<String?>(null) }
    var loadingMore by remember(collectionId) { mutableStateOf(false) }
    var paginationFailed by remember(collectionId) { mutableStateOf(false) }
    LaunchedEffect(collectionRow?.items, collectionRow?.itemsCursor) {
        extraItems = emptyList()
        nextCursor = collectionRow?.itemsCursor
        loadingMore = false
        paginationFailed = false
    }
    val items = remember(collectionRow?.items, extraItems) {
        (collectionRow?.items.orEmpty() + extraItems).distinctBy { it.id }
    }
    val ownedItems = remember(items) {
        items.filterNot { "request" in it.badges || it.id.startsWith("request-") }
    }
    val seenCount = ownedItems.count { "watched" in it.badges || (it.progress ?: 0f) >= 0.9f }
    val nextUnseen = ownedItems.firstOrNull { "watched" !in it.badges && (it.progress ?: 0f) < 0.9f }
    val cols = 5
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val motion = LocalLanternMotion.current
    val focusFirst = remember(collectionId) { FocusRequester() }
    var claimedFocus by rememberSaveable(collectionId) { mutableStateOf(false) }
    var feedbackTarget by remember { mutableStateOf<FeedbackTarget?>(null) }
    val rowId = collectionRow?.id ?: "collection:$collectionId"

    LaunchedEffect(collectionRow?.id, items.size) {
        if (collectionRow != null && items.isNotEmpty()) {
            vm.onVisible(collectionRow.id, items.map { it.id })
        }
    }
    // Claim focus only once on initial load so updates to nextUnseen never hijack focus.
    LaunchedEffect(items.isNotEmpty()) {
        if (items.isNotEmpty() && !claimedFocus) {
            if (runCatching { focusFirst.requestFocus() }.getOrDefault(false)) {
                claimedFocus = true
            }
        }
    }
    // Paginate itemsCursor when scrolling near the end of the collection.
    LaunchedEffect(listState, nextCursor, collectionRow?.id, paginationFailed) {
        val cursorRowId = collectionRow?.id ?: return@LaunchedEffect
        snapshotFlow {
            val info = listState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) to info.totalItemsCount
        }
            .distinctUntilChanged()
            .collect { (last, total) ->
                val cursor = nextCursor ?: return@collect
                if (!loadingMore && !paginationFailed && total > 0 && last >= total - 2) {
                    loadingMore = true
                    val res = browse.load(cursorRowId, null, BrowseQuery(cursor = cursor, limit = 60))
                    if (res is LanternResult.Ok) {
                        extraItems = (extraItems + res.value.items).distinctBy { it.id }
                        nextCursor = res.value.cursor?.takeIf { it != cursor && res.value.items.isNotEmpty() }
                        paginationFailed = false
                    } else {
                        paginationFailed = true
                    }
                    loadingMore = false
                }
            }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(LanternColors.background)) {
        val gap = LanternSpacing.tvTileGap
        val cellW = ((maxWidth - LanternSpacing.tvSafeHorizontal * 2 - gap * (cols - 1)) / cols).coerceAtLeast(100.dp)
        val cellH = cellW * 1.5f
        val pivotSpec = remember(listState, density, motion.calm, maxHeight) {
            PivotBringIntoViewSpec(listState, with(density) { (maxHeight * 0.35f).toPx() }, motion.calm)
        }
        hero?.artwork?.backdrop?.let { backdrop ->
            HygArtwork(
                backdrop,
                hero.artwork.thumbHash,
                hero.title,
                Modifier.fillMaxWidth().height(340.dp).alpha(0.35f),
                width = if (motion.smallBackdrops) 480.dp else 960.dp,
                height = if (motion.smallBackdrops) 170.dp else 340.dp,
            )
            Box(
                Modifier.fillMaxWidth().height(340.dp).background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        listOf(
                            LanternColors.background.copy(alpha = 0.25f),
                            LanternColors.background.copy(alpha = 0.78f),
                            LanternColors.background,
                        ),
                    ),
                ),
            )
        }
        CompositionLocalProvider(LocalBringIntoViewSpec provides pivotSpec) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().hygFocusRestorer(focusFirst).focusGroup(),
                contentPadding = PaddingValues(
                    start = LanternSpacing.tvSafeHorizontal,
                    end = LanternSpacing.tvSafeHorizontal,
                    top = 36.dp,
                    bottom = 64.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                item(key = "col-header") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        HygText(
                            hero?.title ?: collectionRow?.title.orEmpty(),
                            TvType.display,
                            LanternColors.text,
                            maxLines = 2,
                        )
                        hero?.overview?.takeIf { it.isNotBlank() }?.let { plot ->
                            HygText(plot, TvType.body, LanternColors.textMuted, maxLines = 3, modifier = Modifier.width(680.dp))
                        }
                        if (ownedItems.isNotEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                HygText(
                                    stringResource(R.string.hyg_collection_progress, seenCount, ownedItems.size),
                                    TvType.meta.copy(fontWeight = FontWeight.SemiBold),
                                    LanternColors.text,
                                )
                                Box(
                                    Modifier
                                        .width(180.dp)
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(LanternColors.surface2),
                                ) {
                                    val pct = seenCount.toFloat() / ownedItems.size.toFloat()
                                    Box(
                                        Modifier
                                            .fillMaxHeight()
                                            .fillMaxWidth(pct.coerceIn(0f, 1f))
                                            .background(LanternColors.accent),
                                    )
                                }
                                nextUnseen?.let { next ->
                                    val flag = rememberFocusState("col-next:${next.id}")
                                    val nextPlay = playIntentFor(next)
                                    Box(
                                        Modifier
                                            .focusRequester(focusFirst)
                                            .hygFocusFrame(flag.focused)
                                            .hygPressable(
                                                flag = flag,
                                                label = next.title,
                                                onClick = { navigator.go(vm.open(next, rowId)) },
                                                onLongClick = { feedbackTarget = FeedbackTarget(next, rowId) },
                                                onPlay = nextPlay?.let { intent -> { navigator.play(intent.id, intent.kind, intent.resumeSeconds) } },
                                            )
                                            .clip(RoundedCornerShape(50))
                                            .background(LanternColors.accent)
                                            .padding(horizontal = 18.dp, vertical = 9.dp),
                                    ) {
                                        HygText(
                                            "${stringResource(R.string.hyg_collection_next_unseen)}: ${next.title}",
                                            TvType.label.copy(fontWeight = FontWeight.SemiBold),
                                            LanternColors.onAccent,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                when {
                    items.isEmpty() && state.loading -> item(key = "loading") {
                        HygText(stringResource(R.string.hyg_loading), TvType.body, LanternColors.textMuted)
                    }
                    items.isEmpty() && state.failure != null -> item(key = "error") {
                        HygErrorState(
                            failure = state.failure!!,
                            onRetry = { scope.launch { vm.retry() } },
                            focusRequester = focusFirst,
                        )
                    }
                    else -> {
                        val chunks = items.chunked(cols)
                        items(chunks.size, key = { idx -> "col-grid-$idx" }) { rowIdx ->
                            val rowItems = chunks[rowIdx]
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(gap),
                            ) {
                                rowItems.forEachIndexed { colIdx, card ->
                                    val isRequest = "request" in card.badges || card.id.startsWith("request-")
                                    val isWatched = "watched" in card.badges || (card.progress ?: 0f) >= 0.9f
                                    val progress = card.progress?.takeIf { it > 0f && !isWatched }
                                    val playIntent = playIntentFor(card)
                                    val flag = rememberFocusState("col:${card.id}")
                                    val attachFirst = nextUnseen == null && rowIdx == 0 && colIdx == 0
                                    Column(
                                        Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(2f / 3f)
                                                .then(if (attachFirst) Modifier.focusRequester(focusFirst) else Modifier)
                                                .hygFocusFrame(flag.focused)
                                                .hygPressable(
                                                    flag = flag,
                                                    label = card.title,
                                                    onClick = { navigator.go(vm.open(card, rowId)) },
                                                    onLongClick = { feedbackTarget = FeedbackTarget(card, rowId) },
                                                    onPlay = playIntent?.let { intent -> { navigator.play(intent.id, intent.kind, intent.resumeSeconds) } },
                                                )
                                                .clip(TileShape)
                                                .background(LanternColors.surface),
                                        ) {
                                            HygArtwork(
                                                card.artwork.poster,
                                                card.artwork.thumbHash,
                                                card.title,
                                                Modifier.matchParentSize().then(if (isRequest) Modifier.alpha(0.45f) else Modifier),
                                                width = cellW,
                                                height = cellH,
                                            )
                                            if (isWatched) {
                                                Box(
                                                    Modifier
                                                        .align(Alignment.TopEnd)
                                                        .padding(8.dp)
                                                        .size(22.dp)
                                                        .background(LanternColors.success, androidx.compose.foundation.shape.CircleShape),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    HygText("✓", TvType.label.copy(fontWeight = FontWeight.Bold), LanternColors.background)
                                                }
                                            }
                                            if (progress != null) {
                                                ProgressBar(progress, Modifier.align(Alignment.BottomCenter))
                                            }
                                            if (isRequest) {
                                                HygText(
                                                    stringResource(R.string.hyg_tw_request),
                                                    TvType.label.copy(fontWeight = FontWeight.SemiBold),
                                                    LanternColors.text,
                                                    modifier = Modifier
                                                        .align(Alignment.BottomCenter)
                                                        .padding(8.dp)
                                                        .background(LanternColors.surface2, RoundedCornerShape(50))
                                                        .border(1.dp, LanternColors.accent, RoundedCornerShape(50))
                                                        .padding(horizontal = 10.dp, vertical = 3.dp),
                                                )
                                            }
                                        }
                                        HygText(card.title, TvType.label, if (isRequest) LanternColors.textMuted else LanternColors.text, maxLines = 2)
                                        card.year?.let { HygText(it.toString(), TvType.label, LanternColors.textFaint) }
                                    }
                                }
                                repeat(cols - rowItems.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
    feedbackTarget?.let { target ->
        FeedbackPanel(
            target = target,
            handler = feedback,
            onDismiss = { feedbackTarget = null },
            onNotForMe = { feedback.notForMe(it) },
            onFewerLikeRow = null,
        )
    }
}

@Composable
private fun LoadedPageScreen(
    vm: LoadedPageViewModel,
    header: (@Composable () -> Unit)? = null,
    leadingItem: (@Composable () -> Unit)? = null,
) {
    val navigator = LocalLanternTvNavigator.current
    val state by vm.page.collectAsStateWithLifecycle()
    val handler = rememberFeedbackHandler(koinInject<FeedbackRepository>())
    val actions = remember(vm, navigator) {
        TileActions(
            onOpen = { card, rowId -> navigator.go(vm.open(card, rowId)) },
            onPlay = { intent, card, rowId ->
                vm.open(card, rowId)
                navigator.play(intent.id, intent.kind, intent.resumeSeconds)
            },
            onSeeAll = { rowId -> navigator.openRow(rowId, null) },
        )
    }
    val callbacks = remember(vm) { PageCallbacks(onRetry = vm::retry, onVisible = vm::onVisible, handleBack = false) }
    LanternTvPageContent(state, actions, handler, callbacks, header = header, leadingItem = leadingItem)
}

/** Clean, compact brand header floating over LanternTvPage's single full-screen backdrop. */
@Composable
fun BrandHeader(brand: Brand, brandPage: io.github.steffenbb.lanterntv.api.model.BrandPage? = null, modifier: Modifier = Modifier) {
    Row(
        modifier.padding(bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            Modifier
                .size(104.dp, 48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(LogoCard),
            contentAlignment = Alignment.Center,
        ) {
            if (brand.logo != null) {
                HygArtwork(
                    brand.logo,
                    null,
                    brand.name,
                    Modifier.fillMaxSize().padding(8.dp),
                    width = 104.dp,
                    contentScale = ContentScale.Fit,
                    transparent = true,
                )
            } else {
                HygText(
                    brand.name,
                    TvType.label.copy(fontWeight = FontWeight.Bold),
                    androidx.compose.ui.graphics.Color(0xFF1B1712),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            HygText(brand.name, TvType.rowTitle, maxLines = 1)
            val kind = stringResource(if (brand.kind == "network") R.string.hyg_w_network else R.string.hyg_w_studio)
            val count = if (brand.count > 0) pluralStringResource(R.plurals.hyg_w_titles_count, brand.count, brand.count) else null
            val lang = io.github.steffenbb.lanterntv.tv.rows.tvLanguage()
            val seenStat = brandPage?.takeIf { it.seenCount > 0 && brand.count > 0 }?.let {
                stringResource(R.string.hyg_studio_stats_seen, it.seenCount, brand.count)
            }
            val avgStat = brandPage?.avgRating?.let {
                io.github.steffenbb.lanterntv.core.format.LanternFormat.score(it, lang)?.let { s ->
                    stringResource(R.string.hyg_studio_avg_rating, s)
                }
            }
            HygText(
                listOfNotNull(kind, brand.country?.takeIf { it.isNotBlank() }, count, seenStat, avgStat).joinToString(" · "),
                TvType.label,
                LanternColors.textMuted,
                maxLines = 1,
            )
        }
    }
}

// ---- Mine lister ----

/** "Mine lister": the person's lists as cards; OK opens the list as a grid. */
@Composable
fun LanternTvListsScreen() {
    val navigator = LocalLanternTvNavigator.current
    val vm = koinViewModel<LanternListsViewModel>(key = "lantern-lists")
    val state by vm.state.collectAsStateWithLifecycle()
    val social = koinInject<io.github.steffenbb.lanterntv.core.data.SocialRepository>()
    val unseen by social.unseen.collectAsStateWithLifecycle()
    LanternTvListsContent(
        state,
        onOpen = { navigator.openList(it.id) },
        onRetry = vm::retry,
        onFriends = navigator::openFriends,
        unseenFriends = unseen,
    )
}

@Composable
fun LanternTvListsContent(
    state: ListsUiState,
    onOpen: (UserList) -> Unit,
    onRetry: () -> Unit,
    claimFocus: Boolean = true,
    onFriends: (() -> Unit)? = null,
    unseenFriends: Int = 0,
) {
    val first = remember { FocusRequester() }
    Column(
        Modifier
            .fillMaxSize()
            .background(LanternColors.background)
            .padding(top = LanternSpacing.tvSafeVertical),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = safeStart(), end = LanternSpacing.tvSafeHorizontal, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            HygText(stringResource(R.string.hyg_w_my_lists), TvType.headline)
            if (onFriends != null) {
                val baseLabel = stringResource(R.string.hyg_so_friends)
                val label = if (unseenFriends > 0) "$baseLabel ($unseenFriends)" else baseLabel
                HygButton(
                    label,
                    onClick = onFriends,
                    icon = Icons.Rounded.Group,
                )
            }
        }
        when {
            state.lists.isEmpty() && state.loading -> ListSkeleton()
            state.lists.isEmpty() && state.failure != null -> HygErrorState(state.failure!!, onRetry, focusRequester = first)
            state.lists.isEmpty() -> CalmEmpty(Icons.AutoMirrored.Rounded.List, stringResource(R.string.hyg_w_lists_empty))
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier.fillMaxSize().hygFocusRestorer(first).focusGroup(),
                contentPadding = PaddingValues(start = safeStart(), end = LanternSpacing.tvSafeHorizontal, top = 12.dp, bottom = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(LanternSpacing.tvTileGap),
                verticalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                val groups = listOf(null to state.custom, R.string.hyg_w_smart_lists to state.smart).filter { it.second.isNotEmpty() }
                groups.forEachIndexed { g, (title, lists) ->
                    if (title != null) {
                        item(key = "title:$title", span = { GridItemSpan(maxLineSpan) }) { HygText(stringResource(title), TvType.rowTitle) }
                    }
                    itemsIndexed(lists.distinctBy { it.id }, key = { _, list -> "group:$g:${list.id}" }) { index, list ->
                        val isFirst = g == 0 && index == 0
                        ListCard(list, onOpen, if (isFirst) Modifier.focusRequester(first) else Modifier)
                    }
                }
            }
        }
    }
    if (claimFocus) {
        LaunchedEffect(state.lists.isNotEmpty()) {
            repeat(6) {
                kotlinx.coroutines.delay(32)
                if (runCatching { first.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            }
        }
    }
}

/** A list: up to four posters side by side (a fanned stack), its name, count, "Smart" / "AI-liste". */
@Composable
private fun ListCard(list: UserList, onOpen: (UserList) -> Unit, modifier: Modifier = Modifier) {
    val flag = rememberFocusState("list:${list.id}")
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(110.dp)
                .hygFocusFrame(flag.focused)
                .clip(TileShape)
                .background(LanternColors.surface)
                .hygPressable(flag, list.name, { onOpen(list) }),
        ) {
            val posters = list.posters.take(4)
            if (posters.isEmpty()) {
                HygIcon(Icons.AutoMirrored.Rounded.List, LanternColors.textFaint, Modifier.align(Alignment.Center), size = 36.dp)
            } else {
                Row(Modifier.fillMaxSize()) {
                    posters.forEach { url -> HygArtwork(url, null, null, Modifier.weight(1f).fillMaxSize(), width = 60.dp, showTitleFallback = false) }
                }
            }
            if (list.isAi || list.smart) {
                Row(
                    Modifier.align(Alignment.TopStart).padding(6.dp).background(LanternColors.accent, PillShape).padding(horizontal = 8.dp, vertical = 1.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    HygIcon(Icons.Rounded.AutoAwesome, LanternColors.onAccent, size = 12.dp)
                    HygText(
                        stringResource(if (list.isAi) R.string.hyg_so_ai_badge else R.string.hyg_w_smart),
                        TvType.label.copy(fontWeight = FontWeight.SemiBold),
                        LanternColors.onAccent,
                    )
                }
            }
        }
        HygText(list.name, TvType.body.copy(fontWeight = FontWeight.SemiBold))
        val countText = pluralStringResource(R.plurals.hyg_w_titles_count, list.count, list.count)
        val aiMedia = if (list.isAi) when (list.aiMediaType?.lowercase()) {
            "movie" -> stringResource(R.string.hyg_so_ai_media_movie)
            "tv" -> stringResource(R.string.hyg_so_ai_media_tv)
            else -> stringResource(R.string.hyg_so_ai_media_both)
        } else null
        val aiUpdated = if (list.isAi) list.aiLastRefreshed?.takeIf { it.isNotBlank() }?.let { raw ->
            stringResource(R.string.hyg_so_ai_refreshed, raw.take(16).replace('T', ' '))
        } else null
        val homeLabel = if (list.showOnHome) stringResource(R.string.hyg_so_show_on_home) else null
        val metaText = listOfNotNull(countText, aiMedia, aiUpdated, homeLabel).joinToString(" · ")
        HygText(metaText, TvType.label, LanternColors.textMuted)
    }
}

@Composable
private fun ListSkeleton() {
    Row(Modifier.padding(start = safeStart(), top = 12.dp), horizontalArrangement = Arrangement.spacedBy(LanternSpacing.tvTileGap)) {
        repeat(4) { Box(Modifier.size(200.dp, 110.dp).background(LanternColors.surface2, TileShape)) }
    }
}

/**
 * A small empty state: the icon breathes slowly (still in Calm mode) over
 * one calm line.
 */
@Composable
fun CalmEmpty(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
    val motion = LocalLanternMotion.current
    val scale = if (motion.calm) {
        1f
    } else {
        val t = rememberInfiniteTransition(label = "empty")
        val s by t.animateFloat(0.94f, 1.06f, infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "breathe")
        s
    }
    Column(
        modifier.fillMaxWidth().padding(top = 60.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            Modifier.size(72.dp).graphicsLayer {
                scaleX = scale
                scaleY = scale
            }.background(LanternColors.surface2, PillShape),
            contentAlignment = Alignment.Center,
        ) { HygIcon(icon, LanternColors.textMuted, size = 32.dp) }
        HygText(text, TvType.body, LanternColors.textMuted, maxLines = 3)
    }
}

// ---- Blev du færdig? ----

/** "Blev du færdig med Borgen?": Ja, Sæt på pause, Stop, Ikke nu. */
@Composable
fun FinishPanel(card: Card, onAnswer: (FinishAnswer) -> Unit, onDismiss: () -> Unit) {
    val first = remember { FocusRequester() }
    HygSidePanel(onDismiss = onDismiss, initialFocus = first) { close ->
        FinishPanelBody(card, first) { answer ->
            onAnswer(answer)
            close()
        }
    }
}

@Composable
internal fun ColumnScope.FinishPanelBody(card: Card, first: FocusRequester, onAnswer: (FinishAnswer) -> Unit) {
    HygArtwork(
        card.artwork.still ?: card.artwork.backdrop,
        card.artwork.thumbHash,
        card.title,
        Modifier.fillMaxWidth().height(166.dp).clip(TileShape),
        width = 296.dp,
        height = 166.dp,
    )
    Spacer(Modifier.height(16.dp))
    HygText(stringResource(R.string.hyg_w_finish_question, card.title), TvType.rowTitle, maxLines = 3)
    card.callout?.let { HygText(it, TvType.label, LanternColors.textMuted, maxLines = 2) }
    Spacer(Modifier.height(18.dp))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HygButton(stringResource(R.string.hyg_w_finish_yes), { onAnswer(FinishAnswer.YES) }, Modifier.focusRequester(first), Icons.Rounded.Check, HygButtonKind.Primary, previewKey = "finish:yes")
        HygButton(stringResource(R.string.hyg_w_finish_pause), { onAnswer(FinishAnswer.PAUSE) }, icon = Icons.Rounded.Pause, previewKey = "finish:pause")
        HygButton(stringResource(R.string.hyg_w_finish_stop), { onAnswer(FinishAnswer.STOP) }, icon = Icons.Rounded.Close, previewKey = "finish:stop")
        HygButton(stringResource(R.string.hyg_w_finish_not_now), { onAnswer(FinishAnswer.NOT_NOW) }, icon = Icons.Rounded.Schedule, previewKey = "finish:later")
    }
}

// ---- Smagstest ----

/** "Lær din smag at kende": quick rating panel for a taste_test row card. */
@Composable
fun TasteTestPanel(
    card: Card,
    onAnswer: (io.github.steffenbb.lanterntv.core.ui.TasteVerdict) -> Unit,
    onOpenTitle: () -> Unit,
    onDismiss: () -> Unit,
    closeOnAnswer: Boolean = true,
) {
    val first = remember(card.id) { FocusRequester() }
    HygSidePanel(onDismiss = onDismiss, initialFocus = first) { close ->
        TasteTestPanelBody(
            card = card,
            first = first,
            onAnswer = { verdict ->
                onAnswer(verdict)
                if (closeOnAnswer) close()
            },
            onOpenTitle = {
                onOpenTitle()
                close()
            },
        )
    }
}

@Composable
internal fun ColumnScope.TasteTestPanelBody(
    card: Card,
    first: FocusRequester,
    onAnswer: (io.github.steffenbb.lanterntv.core.ui.TasteVerdict) -> Unit,
    onOpenTitle: () -> Unit,
) {
    HygArtwork(
        card.artwork.backdrop ?: card.artwork.poster ?: card.artwork.still,
        card.artwork.thumbHash,
        card.title,
        Modifier.fillMaxWidth().height(166.dp).clip(TileShape),
        width = 296.dp,
        height = 166.dp,
    )
    Spacer(Modifier.height(14.dp))
    HygText(stringResource(R.string.hyg_taste_question, card.title), TvType.rowTitle, maxLines = 3)
    metaLine(card).takeIf { it.isNotBlank() }?.let { HygText(it, TvType.label, LanternColors.textMuted, maxLines = 1) }
    Spacer(Modifier.height(16.dp))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HygButton(
            stringResource(R.string.hyg_taste_love),
            { onAnswer(io.github.steffenbb.lanterntv.core.ui.TasteVerdict.LOVE) },
            Modifier.focusRequester(first),
            Icons.Rounded.AutoAwesome,
            HygButtonKind.Primary,
            previewKey = "taste:love",
        )
        HygButton(
            stringResource(R.string.hyg_taste_like),
            { onAnswer(io.github.steffenbb.lanterntv.core.ui.TasteVerdict.LIKE) },
            icon = Icons.Rounded.Check,
            previewKey = "taste:like",
        )
        HygButton(
            stringResource(R.string.hyg_taste_meh),
            { onAnswer(io.github.steffenbb.lanterntv.core.ui.TasteVerdict.MEH) },
            icon = Icons.Rounded.Pause,
            previewKey = "taste:meh",
        )
        HygButton(
            stringResource(R.string.hyg_taste_dislike),
            { onAnswer(io.github.steffenbb.lanterntv.core.ui.TasteVerdict.DISLIKE) },
            icon = Icons.Rounded.Close,
            previewKey = "taste:dislike",
        )
        HygButton(
            stringResource(R.string.hyg_taste_unseen),
            { onAnswer(io.github.steffenbb.lanterntv.core.ui.TasteVerdict.UNSEEN) },
            icon = Icons.Rounded.Schedule,
            previewKey = "taste:unseen",
        )
        HygButton(
            stringResource(R.string.hyg_more_info),
            onOpenTitle,
            icon = Icons.Rounded.Info,
            previewKey = "taste:info",
        )
    }
}

// ---- Vælg mellem 3 ----

/** "Vælg mellem 3": 3 deliberately distinct picks (Safe, Fresh, Wildcard) to beat choice paralysis. */
@Composable
fun PickThreePanel(
    rows: List<io.github.steffenbb.lanterntv.api.model.Row>,
    onPick: (Card) -> Unit,
    onDismiss: () -> Unit,
) {
    val first = remember { FocusRequester() }
    val sessionIntent = koinInject<io.github.steffenbb.lanterntv.core.ui.SessionIntent>()
    val intentState by sessionIntent.state.collectAsStateWithLifecycle()
    val round = remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val maxMinutes = if (intentState.shortRuntimeOnly) 100 else null
    val items = remember(rows, round.intValue, intentState.rejectedIds, maxMinutes) {
        val picked = io.github.steffenbb.lanterntv.core.ui.PickThreeSelector.pick(rows, intentState.rejectedIds, maxMinutes)
        if (picked.isEmpty() && intentState.rejectedIds.isNotEmpty()) {
            io.github.steffenbb.lanterntv.core.ui.PickThreeSelector.pick(rows, emptySet(), maxMinutes)
        } else {
            picked
        }
    }
    HygSidePanel(onDismiss = onDismiss, initialFocus = first, width = 460.dp) { close ->
        Column(Modifier.verticalScroll(rememberScrollState())) {
            HygText(stringResource(R.string.hyg_pick3_title), TvType.rowTitle)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val allFocus = rememberFocusState("pick3:all")
                val shortFocus = rememberFocusState("pick3:short")
                Box(
                    Modifier
                        .hygFocusFrame(allFocus.focused)
                        .hygPressable(allFocus, stringResource(R.string.hyg_pick_three_all), { sessionIntent.setShortRuntimeOnly(false) })
                        .clip(RoundedCornerShape(50))
                        .background(if (!intentState.shortRuntimeOnly) LanternColors.accent else LanternColors.surface2)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    HygText(
                        stringResource(R.string.hyg_pick_three_all),
                        TvType.label.copy(fontWeight = FontWeight.SemiBold),
                        if (!intentState.shortRuntimeOnly) LanternColors.onAccent else LanternColors.text,
                    )
                }
                Box(
                    Modifier
                        .hygFocusFrame(shortFocus.focused)
                        .hygPressable(shortFocus, stringResource(R.string.hyg_pick_three_runtime_short), { sessionIntent.setShortRuntimeOnly(true) })
                        .clip(RoundedCornerShape(50))
                        .background(if (intentState.shortRuntimeOnly) LanternColors.accent else LanternColors.surface2)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    HygText(
                        stringResource(R.string.hyg_pick_three_runtime_short),
                        TvType.label.copy(fontWeight = FontWeight.SemiBold),
                        if (intentState.shortRuntimeOnly) LanternColors.onAccent else LanternColors.text,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items.forEachIndexed { idx, entry ->
                    val labelRes = when (entry.slot) {
                        io.github.steffenbb.lanterntv.core.ui.PickThreeSlot.SAFE -> R.string.hyg_pick3_safe
                        io.github.steffenbb.lanterntv.core.ui.PickThreeSlot.FRESH -> R.string.hyg_pick3_fresh
                        io.github.steffenbb.lanterntv.core.ui.PickThreeSlot.WILDCARD -> R.string.hyg_pick3_wild
                    }
                    val card = entry.card
                    val focus = rememberFocusState("pick3:${card.id}")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (idx == 0) Modifier.focusRequester(first) else Modifier)
                            .hygFocusFrame(focus.focused)
                            .clip(TileShape)
                            .background(LanternColors.surface2)
                            .hygPressable(focus, card.title, {
                                onPick(card)
                                close()
                            })
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        HygArtwork(
                            card.artwork.backdrop ?: card.artwork.poster ?: card.artwork.still,
                            card.artwork.thumbHash,
                            card.title,
                            Modifier.size(112.dp, 63.dp).clip(RoundedCornerShape(8.dp)),
                            width = 112.dp,
                            height = 63.dp,
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            HygText(stringResource(labelRes), TvType.meta.copy(fontWeight = FontWeight.SemiBold), LanternColors.accent, maxLines = 1)
                            HygText(card.title, TvType.body.copy(fontWeight = FontWeight.SemiBold), maxLines = 2)
                            metaLine(card).takeIf { it.isNotBlank() }?.let { HygText(it, TvType.meta, LanternColors.textMuted, maxLines = 1) }
                            card.why.firstOrNull()?.takeIf { it.isNotBlank() }?.let { HygText(it, TvType.meta, LanternColors.accent.copy(alpha = 0.85f), maxLines = 1) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            HygButton(
                stringResource(R.string.hyg_pick3_again),
                onClick = {
                    sessionIntent.reject(items.map { it.card.id })
                    round.intValue += 1
                },
                icon = Icons.Rounded.Casino,
                previewKey = "pick3:again",
            )
        }
    }
}

// ---- Overrask mig ----

/** "Overrask mig": one pick with why, optional max-runtime filter, Play, Mere info and "En anden". */
@Composable
fun SurprisePanel(onDismiss: () -> Unit, type: String? = null) {
    val navigator = LocalLanternTvNavigator.current
    val vm = koinViewModel<LanternSurpriseViewModel>(key = "lantern-surprise:$type") { parametersOf(type) }
    val baseState by vm.state.collectAsStateWithLifecycle()
    val discovery = koinInject<DiscoveryRepository>()
    val sessionIntent = koinInject<io.github.steffenbb.lanterntv.core.ui.SessionIntent>()
    val scope = rememberCoroutineScope()
    var maxMinutes by rememberSaveable(type) { mutableStateOf<Int?>(null) }
    var filteredState by remember(type) { mutableStateOf<SurpriseUiState?>(null) }
    var requestSeq by remember(type) { androidx.compose.runtime.mutableIntStateOf(0) }
    val loadFiltered: (Int) -> Unit = { limit ->
        val seq = ++requestSeq
        val previousId = (filteredState ?: baseState).pick?.card?.id
        if (previousId != null) sessionIntent.reject(previousId)
        filteredState = (filteredState ?: SurpriseUiState()).copy(loading = true, failure = null)
        scope.launch {
            var result = discovery.surprise(type, limit)
            var tries = 0
            while (
                result is LanternResult.Ok &&
                tries < 3 &&
                (result.value.card.id == previousId || sessionIntent.isRejected(result.value.card.id))
            ) {
                result = discovery.surprise(type, limit)
                tries++
            }
            if (seq != requestSeq || maxMinutes != limit) return@launch
            filteredState = when (result) {
                is LanternResult.Ok -> SurpriseUiState(
                    pick = result.value,
                    loading = false,
                    seen = (filteredState?.seen.orEmpty()) + result.value.card.id,
                )
                is LanternResult.Err -> (filteredState ?: SurpriseUiState()).copy(loading = false, failure = result.failure)
            }
        }
    }
    val state = if (maxMinutes != null) filteredState ?: SurpriseUiState(loading = true) else baseState
    val first = remember { FocusRequester() }
    HygSidePanel(onDismiss = onDismiss, initialFocus = first, width = 400.dp) { close ->
        SurprisePanelBody(
            state,
            first,
            onPlay = { card ->
                playIntentFor(card)?.let { navigator.play(it.id, it.kind, it.resumeSeconds) }
                close()
            },
            onInfo = { card ->
                navigator.go(io.github.steffenbb.lanterntv.core.nav.ActionRouter.route(card))
                close()
            },
            onAnother = {
                val limit = maxMinutes
                if (limit != null) loadFiltered(limit) else vm.another()
            },
            maxMinutes = maxMinutes,
            onToggleMaxMinutes = { next ->
                requestSeq++
                maxMinutes = next
                if (next == null) {
                    filteredState = null
                } else {
                    loadFiltered(next)
                }
            },
        )
    }
}

@Composable
internal fun ColumnScope.SurprisePanelBody(
    state: SurpriseUiState,
    first: FocusRequester,
    onPlay: (Card) -> Unit,
    onInfo: (Card) -> Unit,
    onAnother: () -> Unit,
    maxMinutes: Int? = null,
    onToggleMaxMinutes: ((Int?) -> Unit)? = null,
) {
    HygText(stringResource(R.string.hyg_w_surprise_title), TvType.rowTitle)
    if (onToggleMaxMinutes != null) {
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val allFocus = rememberFocusState("surprise:all")
            val shortFocus = rememberFocusState("surprise:short")
            Box(
                Modifier
                    .hygFocusFrame(allFocus.focused)
                    .hygPressable(allFocus, stringResource(R.string.hyg_pick_three_all), { onToggleMaxMinutes(null) })
                    .clip(RoundedCornerShape(50))
                    .background(if (maxMinutes == null) LanternColors.accent else LanternColors.surface2)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                HygText(
                    stringResource(R.string.hyg_pick_three_all),
                    TvType.label.copy(fontWeight = FontWeight.SemiBold),
                    if (maxMinutes == null) LanternColors.onAccent else LanternColors.text,
                )
            }
            Box(
                Modifier
                    .hygFocusFrame(shortFocus.focused)
                    .hygPressable(shortFocus, stringResource(R.string.hyg_pick_three_runtime_short), { onToggleMaxMinutes(100) })
                    .clip(RoundedCornerShape(50))
                    .background(if (maxMinutes != null) LanternColors.accent else LanternColors.surface2)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                HygText(
                    stringResource(R.string.hyg_pick_three_runtime_short),
                    TvType.label.copy(fontWeight = FontWeight.SemiBold),
                    if (maxMinutes != null) LanternColors.onAccent else LanternColors.text,
                )
            }
        }
    }
    Spacer(Modifier.height(14.dp))
    val card = state.pick?.card
    if (card == null) {
        Box(Modifier.fillMaxWidth().height(186.dp).background(LanternColors.surface2, TileShape))
        state.failure?.let {
            Spacer(Modifier.height(12.dp))
            HygText(stringResource(LanternLabels.failure(it)), TvType.body, LanternColors.textMuted, maxLines = 3)
        }
    } else {
        HygArtwork(
            card.artwork.backdrop ?: card.artwork.still,
            card.artwork.thumbHash,
            card.title,
            Modifier.fillMaxWidth().height(186.dp).clip(TileShape).graphicsLayer { alpha = if (state.loading) 0.5f else 1f },
            width = 336.dp,
            height = 186.dp,
        )
        Spacer(Modifier.height(14.dp))
        HygText(card.title, TvType.headline, maxLines = 2)
        metaLine(card).takeIf { it.isNotBlank() }?.let { HygText(it, TvType.meta, LanternColors.textMuted) }
        state.pick?.reason?.let {
            Spacer(Modifier.height(6.dp))
            HygText(it, TvType.label.copy(fontWeight = FontWeight.SemiBold), LanternColors.accent, maxLines = 2)
        }
        card.overview?.let {
            Spacer(Modifier.height(8.dp))
            HygText(it, TvType.label, LanternColors.textMuted, maxLines = 4)
        }
    }
    Spacer(Modifier.height(18.dp))
    val playable = card?.let { playIntentFor(it) } != null
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (card != null && playable) {
            HygButton(stringResource(R.string.hyg_play), { onPlay(card) }, Modifier.focusRequester(first), Icons.Rounded.PlayArrow, HygButtonKind.Primary, previewKey = "surprise:play")
        }
        if (card != null) {
            HygButton(
                stringResource(R.string.hyg_more_info),
                { onInfo(card) },
                if (!playable) Modifier.focusRequester(first) else Modifier,
                Icons.Rounded.Info,
                previewKey = "surprise:info",
            )
        }
    }
    Spacer(Modifier.height(10.dp))
    HygButton(
        stringResource(R.string.hyg_w_surprise_another),
        onAnother,
        if (card == null) Modifier.focusRequester(first) else Modifier,
        Icons.Rounded.Casino,
        previewKey = "surprise:another",
    )
}
