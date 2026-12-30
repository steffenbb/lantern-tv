package io.github.steffenbb.lanterntv.phone.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.core.ui.PageUiState
import io.github.steffenbb.lanterntv.phone.R
import io.github.steffenbb.lanterntv.phone.logic.HomeLogic
import io.github.steffenbb.lanterntv.phone.rows.HeroPager
import io.github.steffenbb.lanterntv.phone.rows.LanternRow
import io.github.steffenbb.lanterntv.phone.rows.MoodSelection
import io.github.steffenbb.lanterntv.phone.rows.RowActions
import io.github.steffenbb.lanterntv.phone.rows.SkeletonRow
import io.github.steffenbb.lanterntv.phone.ui.Avatar
import io.github.steffenbb.lanterntv.phone.ui.ErrorState
import io.github.steffenbb.lanterntv.phone.ui.Gutter
import io.github.steffenbb.lanterntv.phone.ui.HygChip
import io.github.steffenbb.lanterntv.phone.ui.LocalCalmMode
import io.github.steffenbb.lanterntv.phone.ui.Skeleton
import io.github.steffenbb.lanterntv.phone.ui.TileShape
import io.github.steffenbb.lanterntv.phone.ui.Type

/** The top bar's right side: cast and the profile avatar. */
@Immutable
data class HomeHeader(
    val profileName: String = "",
    val profileAvatarUrl: String? = null,
    val castActive: Boolean = false,
    val showCast: Boolean = true,
)

/** What the home asks of its host besides the rows. */
interface HomeCallbacks {
    fun refresh() {}
    fun retry() {}
    fun profile() {}
    fun cast() {}
    fun search() {}

    /** A chip under the top bar: a page mood card, or a preset's text. */
    fun moodChip(card: Card?, text: String) {}
    fun calmMode(enabled: Boolean) {}

    /** "Overrask mig" in the top bar (home only). */
    fun surprise() {}

    /** "Vælg mellem 3" quick picker beside "Overrask mig" (home only). */
    fun pickThree() {}

    /** "Start smagstest" cold-start banner action when [PageUiState.tasteKnown] is false. */
    fun startTasteTest() {}

    /** Opens the full-screen vertical trailer feed ("Nyt og kommende"). */
    fun trailerFeed(cards: List<Card>) {}

    object None : HomeCallbacks
}

internal val TopBarHeight = 56.dp

/**
 * The phone home (design.md, "Phone home"): wordmark top bar over a tint from
 * the hero's colour, mood chips that scroll away, the paged hero, then rows.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneHomeContent(
    state: PageUiState,
    actions: RowActions,
    callbacks: HomeCallbacks,
    modifier: Modifier = Modifier,
    header: HomeHeader = HomeHeader(),
    moodSelections: Map<String, MoodSelection> = emptyMap(),
    filledRows: Map<String, List<Card>> = emptyMap(),
    hiddenRows: Collection<String> = emptyList(),
    calmPreference: Boolean = false,
    listState: LazyListState = rememberLazyListState(),
    bottomInset: Dp = 0.dp,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    topActions: (@Composable () -> Unit)? = null,
    /** Film / Serier: the tab's name in the top bar instead of the wordmark, no mood shortcuts. */
    pageTitle: String? = null,
    /** Changes the drawn rows (Film/Serier add their genres row). */
    rowsTransform: (List<io.github.steffenbb.lanterntv.api.model.Row>) -> List<io.github.steffenbb.lanterntv.api.model.Row> = { it },
) {
    val calm = LocalCalmMode.current
    val hero = remember(state) { HomeLogic.hero(state) }
    // Not remembered: the hidden rows and filled rows are snapshot collections read here.
    val rows = rowsTransform(HomeLogic.rows(state, hiddenRows, filledRows)).distinctBy { it.id }
    var heroColor by remember { mutableStateOf(hero.firstOrNull()?.artwork?.color) }
    val tint by animateColorAsState(
        LanternColors.ambient(heroColor).copy(alpha = LanternColors.ambientAlpha).compositeOver(LanternColors.background),
        animationSpec = if (calm) snap() else tween(500),
        label = "heroTint",
    )
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // First show: rows rise in one after another (not in calm mode or previews).
    val inspection = androidx.compose.ui.platform.LocalInspectionMode.current
    var entrance by remember { mutableStateOf(!calm && !inspection) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(1_200)
        entrance = false
    }
    val scrolled by remember(listState) {
        derivedStateOf { if (listState.firstVisibleItemIndex > 0) 1f else (listState.firstVisibleItemScrollOffset / 120f).coerceIn(0f, 1f) }
    }

    Box(modifier.fillMaxSize().background(LanternColors.background)) {
        // The hero's colour behind the top of the page and the status bar.
        Box(
            Modifier
                .fillMaxWidth()
                .height(statusTop + 460.dp)
                .background(Brush.verticalGradient(0f to tint, 0.55f to tint.copy(alpha = 0.6f).compositeOver(LanternColors.background), 1f to LanternColors.background)),
        )
        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = callbacks::refresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            when {
                state.loading -> HomeSkeleton(statusTop)
                state.isEmpty -> ErrorState(state.failure, callbacks::retry, Modifier.fillMaxSize())
                else -> LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(top = statusTop + TopBarHeight, bottom = bottomInset + 32.dp),
                    verticalArrangement = Arrangement.spacedBy(LanternSpacing.phoneRowGap),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    // The server failed and this is the saved page: one calm line until it answers.
                    val offlineShown = state.fromCache && state.failure != null
                    if (offlineShown) {
                        item(key = "header:offline", contentType = "offline") {
                            androidx.compose.material3.Text(
                                androidx.compose.ui.res.stringResource(io.github.steffenbb.lanterntv.core.R.string.hyg_offline_saved_page),
                                style = io.github.steffenbb.lanterntv.phone.ui.Type.meta,
                                color = LanternColors.textMuted,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                        }
                    }
                    if (pageTitle == null) {
                        item(key = "header:moods", contentType = "moods") {
                            MoodChips(onChip = callbacks::moodChip)
                        }
                    }
                    val tasteBannerShown = state.pageId == "home" && !state.tasteKnown
                    if (hero.isNotEmpty()) {
                        item(key = "header:hero", contentType = "hero") {
                            // Parallax: the hero slides up at half speed and fades as the page scrolls (not in calm mode).
                            HeroPager(
                                hero,
                                actions,
                                onPageColor = { heroColor = it },
                                modifier = if (calm) Modifier else Modifier.graphicsLayer {
                                    val first = listState.firstVisibleItemIndex
                                    val heroIndex = (if (offlineShown) 1 else 0) +
                                        (if (pageTitle == null) 1 else 0)
                                    val offset = when {
                                        first < heroIndex -> 0f
                                        first == heroIndex -> listState.firstVisibleItemScrollOffset.toFloat()
                                        else -> size.height
                                    }
                                    translationY = offset * 0.5f
                                    alpha = 1f - (offset / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f) * 0.6f
                                },
                            )
                        }
                    }
                    if (tasteBannerShown) {
                        item(key = "header:taste-banner", contentType = "taste-banner") {
                            TasteColdStartBanner(onStart = callbacks::startTasteTest)
                        }
                    }
                    itemsIndexed(rows, key = { _, row -> "row:${row.id}" }, contentType = { _, row -> row.style }) { index, row ->
                        LanternRow(row, actions, mood = moodSelections[row.id] ?: MoodSelection(), modifier = Modifier.rowEntrance(index, entrance))
                    }
                    if (pageTitle == null) {
                        item(key = "footer:calm", contentType = "calm") {
                            CalmFooter(calmPreference, callbacks::calmMode)
                        }
                    }
                }
            }
        }
        HomeTopBar(header, callbacks, backgroundAlpha = scrolled, statusTop = statusTop, tint = tint, topActions = topActions, title = pageTitle)
        SnackbarHost(
            snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomInset + 12.dp, start = Gutter, end = Gutter),
        ) { data -> HygSnackbar(data) }
    }
}

@Composable
fun HygSnackbar(data: androidx.compose.material3.SnackbarData) {
    Snackbar(
        snackbarData = data,
        shape = TileShape,
        containerColor = LanternColors.surface2,
        contentColor = LanternColors.text,
        actionColor = LanternColors.accent,
    )
}

@Composable
private fun HomeTopBar(
    header: HomeHeader,
    callbacks: HomeCallbacks,
    backgroundAlpha: Float,
    statusTop: Dp,
    tint: Color,
    topActions: (@Composable () -> Unit)?,
    title: String? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(LanternColors.background.copy(alpha = backgroundAlpha.coerceAtLeast(0.28f)))
            .padding(top = statusTop)
            .height(TopBarHeight)
            .padding(start = Gutter, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (title != null) {
            Text(title, style = Type.headline, color = LanternColors.text, maxLines = 1)
        } else {
            Image(
                painterResource(R.drawable.hyg_ph_wordmark),
                contentDescription = stringResource(R.string.hyg_ph_app_name),
                modifier = Modifier.height(24.dp),
            )
        }
        Spacer(Modifier.weight(1f))
        if (title == null) {
            // "Overrask mig": one pick, Play, Info or another.
            val surpriseLabel = stringResource(io.github.steffenbb.lanterntv.core.R.string.hyg_w_surprise)
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .semantics { contentDescription = surpriseLabel }
                    .combinedClickable(role = Role.Button, onClick = callbacks::surprise),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Casino, contentDescription = null, tint = LanternColors.text, modifier = Modifier.size(22.dp))
            }
            // "Vælg mellem 3": 3 distinct picks side-by-side to beat choice paralysis.
            val pick3Label = stringResource(io.github.steffenbb.lanterntv.core.R.string.hyg_pick3)
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .semantics { contentDescription = pick3Label }
                    .combinedClickable(role = Role.Button, onClick = callbacks::pickThree),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = LanternColors.accent, modifier = Modifier.size(22.dp))
            }
        }
        if (topActions != null) {
            // The app's own header actions (search, remote, profile menu).
            topActions()
            return@Row
        }
        val searchLabel = stringResource(io.github.steffenbb.lanterntv.core.R.string.hyg_search)
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .semantics { contentDescription = searchLabel }
                .combinedClickable(role = Role.Button, onClick = callbacks::search),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = LanternColors.text, modifier = Modifier.size(24.dp))
        }
        val castLabel = stringResource(R.string.hyg_ph_cast)
        if (header.showCast) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .semantics { contentDescription = castLabel }
                    .combinedClickable(role = Role.Button, onClick = callbacks::cast),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (header.castActive) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
                    contentDescription = null,
                    tint = if (header.castActive) LanternColors.accent else LanternColors.text,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        val profileLabel = stringResource(R.string.hyg_ph_profile)
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .semantics { contentDescription = "$profileLabel ${header.profileName}" }
                .combinedClickable(role = Role.Button, onClick = callbacks::profile),
            contentAlignment = Alignment.Center,
        ) {
            Avatar(header.profileName.ifBlank { "?" }, header.profileAvatarUrl, 30.dp)
        }
    }
}

/**
 * "Prøv en stemning" shortcuts: each opens mood search with its text. (The
 * page's own MOOD row stays low down, filtering in place.)
 */
@Composable
private fun MoodChips(onChip: (Card?, String) -> Unit) {
    val presets = androidx.compose.ui.res.stringArrayResource(R.array.hyg_ph_mood_presets)
    val entries: List<Pair<Card?, String>> = presets.map { null to it }
    LazyRow(
        contentPadding = PaddingValues(horizontal = Gutter),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "mood-icon") {
            Box(Modifier.size(34.dp).clip(CircleShape).background(LanternColors.accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = LanternColors.accent, modifier = Modifier.size(18.dp))
            }
        }
        items(entries, key = { it.first?.id ?: it.second }) { (card, text) ->
            HygChip(text, onClick = { onChip(card, text) })
        }
    }
}

@Composable
private fun CalmFooter(enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Gutter, vertical = 8.dp)
            .clip(TileShape)
            .background(LanternColors.surface)
            .combinedClickable(role = Role.Switch, onClick = { onChange(!enabled) })
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.hyg_ph_calm_mode), style = Type.body, color = LanternColors.text)
            Text(stringResource(R.string.hyg_ph_calm_mode_hint), style = Type.meta, color = LanternColors.textMuted)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = enabled,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = LanternColors.onAccent,
                checkedTrackColor = LanternColors.accent,
                uncheckedThumbColor = LanternColors.textMuted,
                uncheckedTrackColor = LanternColors.surface2,
                uncheckedBorderColor = LanternColors.outline,
            ),
        )
    }
}

/** Skeleton hero and rows while nothing is cached. */
@Composable
fun HomeSkeleton(statusTop: Dp) {
    Column(Modifier.fillMaxSize().padding(top = statusTop + TopBarHeight)) {
        Row(Modifier.padding(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(34, 120, 96, 110).forEach { Skeleton(Modifier.size(it.dp, 34.dp), CircleShape) }
        }
        Spacer(Modifier.height(LanternSpacing.phoneRowGap))
        Skeleton(
            Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .aspectRatio(16f / 10f),
        )
        Spacer(Modifier.height(LanternSpacing.phoneRowGap + 16.dp))
        SkeletonRow(Style.CONTINUE)
        Spacer(Modifier.height(LanternSpacing.phoneRowGap))
        SkeletonRow(Style.POSTER)
        Spacer(Modifier.height(LanternSpacing.phoneRowGap))
        SkeletonRow(Style.POSTER)
    }
}

/**
 * The staggered entrance of the first rows on a page's first show: each
 * fades and rises 24 dp, 70 ms after the one above. [active] off: drawn as is.
 */
@Composable
internal fun Modifier.rowEntrance(index: Int, active: Boolean): Modifier {
    val appear = remember { androidx.compose.animation.core.Animatable(if (active && index < 6) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (appear.value < 1f) {
            kotlinx.coroutines.delay(index * 70L)
            appear.animateTo(1f, androidx.compose.animation.core.tween(420, easing = io.github.steffenbb.lanterntv.core.design.LanternMotion.emphasizedDecelerate))
        }
    }
    return graphicsLayer {
        alpha = appear.value
        translationY = (1f - appear.value) * 24.dp.toPx()
    }
}

/** Cold-start onboarding banner shown on Home when [PageUiState.tasteKnown] is false. */
@Composable
private fun TasteColdStartBanner(onStart: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Gutter)
            .clip(TileShape)
            .background(LanternColors.surface)
            .combinedClickable(role = Role.Button, onClick = onStart)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(LanternColors.accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = LanternColors.accent, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(io.github.steffenbb.lanterntv.core.R.string.hyg_taste_banner_title), style = Type.body, color = LanternColors.text)
            Text(stringResource(io.github.steffenbb.lanterntv.core.R.string.hyg_taste_banner_sub), style = Type.meta, color = LanternColors.textMuted, maxLines = 2)
        }
        HygChip(
            text = stringResource(io.github.steffenbb.lanterntv.core.R.string.hyg_taste_start),
            onClick = onStart,
            selected = true,
            accentWhenSelected = true,
        )
    }
}
