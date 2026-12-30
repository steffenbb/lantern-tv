package io.github.steffenbb.lanterntv.tv.rows

import io.github.steffenbb.lanterntv.tv.design.hygFocusRestorer

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.tv.calm.LocalLanternMotion
import io.github.steffenbb.lanterntv.tv.design.HygArtwork
import io.github.steffenbb.lanterntv.tv.design.HygText
import io.github.steffenbb.lanterntv.tv.design.TvType
import io.github.steffenbb.lanterntv.tv.design.safeStart
import io.github.steffenbb.lanterntv.tv.focus.EdgeBringIntoViewSpec
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import io.github.steffenbb.lanterntv.tv.design.HygIcon
import io.github.steffenbb.lanterntv.tv.design.PillShape
import io.github.steffenbb.lanterntv.tv.focus.hygHoldAccelerate
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

/** The screen a full-screen row fills, and the card in it that has focus. */
@androidx.compose.runtime.Immutable
data class RowStage(val width: Dp, val height: Dp, val focused: Card? = null)

/**
 * Holds a row's seen cards back while the row is off screen; [release]
 * reports the last batch once it comes into view.
 */
internal class ImpressionGate {
    var onScreen: Boolean = true
    private var pending: Pair<String, List<String>>? = null

    fun offer(rowId: String, ids: List<String>, report: (String, List<String>) -> Unit) {
        if (onScreen) report(rowId, ids) else pending = rowId to ids
    }

    fun release(report: (String, List<String>) -> Unit) {
        pending?.let { (id, ids) -> report(id, ids) }
        pending = null
    }
}

/** Room above and below a row's tiles for the focus scale, ring and glow. */
internal val TileBleed = 14.dp

/**
 * One row of a page: its header (the reason it is there) and its tiles in
 * the row's style. Tiles in rows without focus are drawn at 85 %. The
 * header never takes focus; a browsable row ends with a "Se alle" tile.
 * [moodSelection] is the chosen chip of a mood row; [refreshing] dims a row
 * that is being filtered; a deferred row without items shows skeleton tiles.
 */
@Composable
fun HygRow(
    row: Row,
    actions: TileActions,
    modifier: Modifier = Modifier,
    dimmed: Boolean = false,
    onVisible: (rowId: String, ids: List<String>) -> Unit = { _, _ -> },
    onRowFocusChanged: (rowId: String, hasFocus: Boolean) -> Unit = { _, _ -> },
    firstTileRequester: FocusRequester? = null,
    listState: LazyListState = rememberLazyListState(),
    /** A card id and the requester to put on its tile (focus returning to it). */
    restore: Pair<String, FocusRequester>? = null,
    moodSelection: String? = null,
    refreshing: Boolean = false,
    /** Show "Se alle ›" by the title even without focus (person rows). */
    seeAllHint: Boolean = false,
    /** Set while this row has focus and its style [RowStyles.expands]: the row fills the screen. */
    stage: RowStage? = null,
    /**
     * Whether the row is really on screen (not a prefetched row below the
     * fold, not hidden above the focused row): only then are its cards
     * reported as seen. What came into view meanwhile is reported when it is.
     */
    onScreen: Boolean = true,
    /** Like [dimmed], read only where the row is drawn: a page passes this so a change of row does not recompose every row. */
    dimmedBy: (() -> Boolean)? = null,
    /**
     * 0–1: how far the row is "peeking" under the focused row: its title
     * fades and its tiles rise into the title's place. Drawn only (no layout
     * change), so the rows above never move.
     */
    peek: (() -> Float)? = null,
) {
    val style = RowStyles.resolve(row)
    val report by rememberUpdatedState(onVisible)
    val gate = remember(row.id) { ImpressionGate() }
    gate.onScreen = onScreen
    LaunchedEffect(onScreen, row.id) { if (onScreen) gate.release(report) }
    val gatedVisible: (String, List<String>) -> Unit = remember(gate) { { id, ids -> gate.offer(id, ids, report) } }
    val expanded = stage != null && RowStyles.expands(style) && row.items.isNotEmpty()
    Column(
        modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = if (dimmed || refreshing || dimmedBy?.invoke() == true) 0.85f else 1f
                // Each tile drawn at 85 % straight onto the screen, not through an offscreen layer per row.
                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
            }
            .onFocusChanged { onRowFocusChanged(row.id, it.hasFocus) },
    ) {
        // A full-screen row shows its title inside.
        val headerHeight = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
        if (!expanded) {
            RowHeader(
                row,
                style,
                modifier = Modifier
                    .onSizeChanged { headerHeight.floatValue = it.height.toFloat() }
                    .then(if (peek != null) Modifier.graphicsLayer { alpha = 1f - peek() } else Modifier),
                onOpen = if (RowStyles.headerOpensGrid(row, style)) ({ actions.onSeeAll(row.id) }) else null,
                seeAllHint = seeAllHint,
            )
            Spacer(Modifier.height(LanternSpacing.tvRowTitleGap - TileBleed / 2))
        }
        val gap = with(LocalDensity.current) { (LanternSpacing.tvRowTitleGap - TileBleed / 2).toPx() }
        Box(if (peek != null && !expanded) Modifier.graphicsLayer { translationY = -peek() * (headerHeight.floatValue + gap) } else Modifier) {
        when {
            row.items.isEmpty() && row.deferred -> SkeletonTiles(style)
            row.kind == RowStyles.GENRES_KIND -> GenreTiles(row, actions, firstTileRequester)
            // "Denne uge" on Nyt og kommende: the calendar's agenda, not the titles again.
            row.kind == io.github.steffenbb.lanterntv.core.calendar.CalendarAgenda.KIND -> CalendarWeekRow(row, actions, firstTileRequester, gatedVisible)
            style == Style.MOOD -> MoodChips(row, actions, firstTileRequester, moodSelection)
            style == Style.GRID -> MiniGrid(row, actions, firstTileRequester)
            style == Style.COLLECTION -> CollectionRow(row, actions, firstTileRequester, if (expanded) stage else null, gatedVisible)
            style == Style.SPOTLIGHT || style == Style.HERO ->
                SpotlightRow(row, actions, listState, firstTileRequester, gatedVisible, restore, if (expanded) stage else null)
            else -> TileRow(row, style, actions, listState, firstTileRequester, gatedVisible, restore)
        }
        }
    }
}

@Composable
internal fun RowHeader(row: Row, style: Style, modifier: Modifier = Modifier, onOpen: (() -> Unit)? = null, seeAllHint: Boolean = false) {
    // A row's title never takes focus: Up and Down go straight from tiles to tiles (one press a
    // row) and Left/Right always move along a row. "Se alle" is the tile at the row's end.
    val focused = false
    val seeAll = stringResource(io.github.steffenbb.lanterntv.core.R.string.hyg_see_all)
    Row(
        modifier
            .padding(start = (safeStart() - 10.dp).coerceAtLeast(0.dp), end = LanternSpacing.tvSafeHorizontal)
            // The pill's own 10 dp padding hangs out into the margin, so the title lines up with the tiles.
            .offset(x = (safeStart() - 10.dp).coerceAtMost(0.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .background(if (focused) LanternColors.text else androidx.compose.ui.graphics.Color.Transparent, PillShape)
                .padding(horizontal = 10.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val seed = row.seed
            if (style == Style.BECAUSE && seed != null) {
                HygArtwork(
                    seed.artwork.poster,
                    seed.artwork.thumbHash,
                    null,
                    Modifier.size(TvTileSize.seedW, TvTileSize.seedH).clip(RoundedCornerShape(6.dp)),
                    width = TvTileSize.seedW,
                )
            }
            Column {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HygText(row.title, TvType.rowTitle, if (focused) LanternColors.background else LanternColors.text)
                    if (focused) {
                        HygText(seeAll, TvType.label.copy(fontWeight = FontWeight.SemiBold), LanternColors.background.copy(alpha = 0.7f))
                        HygIcon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, LanternColors.background, size = 18.dp)
                    } else if (seeAllHint && onOpen != null) {
                        HygText(seeAll, TvType.label.copy(fontWeight = FontWeight.SemiBold), LanternColors.textMuted)
                        HygIcon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, LanternColors.textMuted, size = 18.dp)
                    }
                }
                val sub = row.subtitle ?: row.reason?.text?.takeIf { it != row.title }
                // The reason the row is there, at the meta size (16): from the sofa a 14 sp line is lost.
                if (sub != null) HygText(sub, TvType.meta, if (focused) LanternColors.background.copy(alpha = 0.7f) else LanternColors.textMuted)
            }
        }
    }
}

/** Skeleton tiles while a deferred row's cards load (flat, no shimmer). */
@Composable
private fun SkeletonTiles(style: Style) {
    val (w, h) = tileSize(style)
    Row(
        Modifier.padding(start = safeStart(), top = TileBleed, bottom = TileBleed),
        horizontalArrangement = Arrangement.spacedBy(LanternSpacing.tvTileGap),
    ) {
        repeat(9) {
            Box(Modifier.size(w, h).background(LanternColors.surface2, RoundedCornerShape(LanternSpacing.tileCorner)))
        }
    }
}

/** Width and height of one tile of [style] (for "Se alle" and skeletons). */
internal fun tileSize(style: Style): Pair<Dp, Dp> = when (style) {
    Style.CONTINUE -> TvTileSize.continueW to TvTileSize.continueH
    Style.LANDSCAPE, Style.COMING, Style.TRAILERS -> TvTileSize.landscapeW to TvTileSize.landscapeH
    Style.TOP10 -> TvTileSize.top10W to TvTileSize.top10H
    Style.PEOPLE -> TvTileSize.person to TvTileSize.person
    Style.MOOD -> TvTileSize.genreW to TvTileSize.genreH
    Style.LOGO -> TvTileSize.logoW to TvTileSize.logoH
    Style.SPOTLIGHT, Style.HERO -> TvTileSize.featureW to TvTileSize.featureH
    else -> TvTileSize.posterW to TvTileSize.posterH
}

@OptIn(FlowPreview::class)
@Composable
private fun TileRow(
    row: Row,
    style: Style,
    actions: TileActions,
    state: LazyListState,
    firstTileRequester: FocusRequester?,
    onVisible: (String, List<String>) -> Unit,
    restore: Pair<String, FocusRequester>?,
) {
    val items = RowStyles.itemsFor(row, style)
    val seeAll = RowStyles.showsSeeAll(row, style)
    val density = LocalDensity.current
    val motion = LocalLanternMotion.current
    val lead = safeStart()
    val spec = remember(density, motion.calm, lead) {
        with(density) {
            EdgeBringIntoViewSpec(lead.toPx(), 120.dp.toPx(), motion.calm)
        }
    }
    val report by rememberUpdatedState(onVisible)
    LaunchedEffect(state, row.id) {
        snapshotFlow { state.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String } }
            .distinctUntilChanged()
            .debounce(600)
            .filter { it.isNotEmpty() }
            .collect { keys -> report(row.id, keys.filterNot { it.startsWith(SeeAllKey) }) }
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec) {
        LazyRow(
            state = state,
            modifier = Modifier
                .fillMaxWidth()
                .hygHoldAccelerate()
                .hygFocusRestorer(firstTileRequester ?: FocusRequester.Default)
                .focusGroup(),
            contentPadding = PaddingValues(start = safeStart(), end = LanternSpacing.tvSafeHorizontal, top = TileBleed, bottom = TileBleed),
            horizontalArrangement = Arrangement.spacedBy(if (style == Style.TOP10) 8.dp else LanternSpacing.tvTileGap),
            verticalAlignment = Alignment.Top,
        ) {
            itemsIndexed(items, key = { _, card -> card.id }, contentType = { _, _ -> style }) { index, card ->
                val itemModifier = Modifier
                    .animateItem(fadeInSpec = null, placementSpec = tween(250), fadeOutSpec = tween(200))
                    .then(if (index == 0 && firstTileRequester != null) Modifier.focusRequester(firstTileRequester) else Modifier)
                    .then(if (restore != null && restore.first == card.id) Modifier.focusRequester(restore.second) else Modifier)
                StyledTile(style, index, card, row.id, actions, itemModifier, row.kind)
            }
            if (seeAll) {
                item(key = SeeAllKey + row.id, contentType = "seeall") {
                    val (w, h) = tileSize(style)
                    SeeAllTile(row.id, row.title, actions, w, h, Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null))
                }
            }
        }
    }
}

internal const val SeeAllKey = "\u0000seeall:"

@Composable
internal fun StyledTile(style: Style, index: Int, card: Card, rowId: String, actions: TileActions, modifier: Modifier, rowKind: String? = null) {
    when {
        // "Nyt og kommende": requests show their state, dated cards their day.
        rowKind == NewPageTiles.REQUESTS_KIND && style != Style.COMING -> RequestTile(card, rowId, actions, modifier)
        card.date != null && style == Style.LANDSCAPE -> DatedLandscapeTile(card, rowId, actions, modifier)
        else -> StyledTileOf(style, index, card, rowId, actions, modifier)
    }
}

@Composable
private fun StyledTileOf(style: Style, index: Int, card: Card, rowId: String, actions: TileActions, modifier: Modifier) {
    when (style) {
        Style.CONTINUE -> ContinueTile(card, rowId, actions, modifier)
        Style.LANDSCAPE -> LandscapeTile(card, rowId, actions, modifier)
        Style.TOP10 -> Top10Tile(index + 1, card, rowId, actions, modifier)
        Style.PEOPLE -> PersonTile(card, rowId, actions, modifier)
        Style.FRIENDS -> FriendsTile(card, rowId, actions, modifier)
        Style.COMING -> ComingTile(card, rowId, actions, modifier)
        Style.TRAILERS -> TrailerTile(card, rowId, actions, modifier)
        Style.SPOTLIGHT, Style.HERO -> FeatureTile(card, rowId, actions, modifier)
        Style.LOGO -> LogoTile(card, rowId, actions, modifier)
        else -> PosterTile(card, rowId, actions, modifier)
    }
}

/** A skeleton row: flat `surface2` tiles, no shimmer. */
@Composable
fun SkeletonRow(style: Style = Style.POSTER, modifier: Modifier = Modifier) {
    val (w, h) = tileSize(style)
    Column(modifier.fillMaxWidth()) {
        Box(
            Modifier
                .padding(start = safeStart(), end = LanternSpacing.tvSafeHorizontal)
                .size(220.dp, 22.dp)
                .background(LanternColors.surface2, RoundedCornerShape(6.dp)),
        )
        Spacer(Modifier.height(LanternSpacing.tvRowTitleGap))
        Row(
            Modifier.padding(start = safeStart(), end = LanternSpacing.tvSafeHorizontal),
            horizontalArrangement = Arrangement.spacedBy(LanternSpacing.tvTileGap),
        ) {
            repeat(8) {
                Box(Modifier.size(w, h).background(LanternColors.surface2, RoundedCornerShape(LanternSpacing.tileCorner)))
            }
        }
    }
}

