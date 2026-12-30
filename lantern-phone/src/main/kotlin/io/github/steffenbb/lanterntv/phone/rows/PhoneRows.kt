package io.github.steffenbb.lanterntv.phone.rows

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.core.R as CoreR
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternMotion
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.phone.R
import io.github.steffenbb.lanterntv.phone.logic.CardPlay
import io.github.steffenbb.lanterntv.phone.logic.ComingDate
import io.github.steffenbb.lanterntv.phone.logic.PhoneRowLogic
import io.github.steffenbb.lanterntv.phone.ui.ArtTile
import io.github.steffenbb.lanterntv.phone.ui.Avatar
import io.github.steffenbb.lanterntv.phone.ui.AvatarStack
import io.github.steffenbb.lanterntv.phone.ui.Badge
import io.github.steffenbb.lanterntv.phone.ui.CardBadges
import io.github.steffenbb.lanterntv.phone.ui.Gutter
import io.github.steffenbb.lanterntv.phone.ui.HygChip
import io.github.steffenbb.lanterntv.phone.ui.HygImage
import io.github.steffenbb.lanterntv.phone.ui.LocalCalmMode
import io.github.steffenbb.lanterntv.phone.ui.LocalLanternSharedElements
import io.github.steffenbb.lanterntv.phone.ui.MatchBadge
import io.github.steffenbb.lanterntv.phone.ui.PrimaryButton
import io.github.steffenbb.lanterntv.phone.ui.ProgressLine
import io.github.steffenbb.lanterntv.phone.ui.RowHeader
import io.github.steffenbb.lanterntv.phone.ui.SecondaryButton
import io.github.steffenbb.lanterntv.phone.ui.SeeAllTile
import io.github.steffenbb.lanterntv.phone.ui.Skeleton
import io.github.steffenbb.lanterntv.phone.ui.TileShape
import io.github.steffenbb.lanterntv.phone.ui.Type
import io.github.steffenbb.lanterntv.phone.ui.bottomScrim
import io.github.steffenbb.lanterntv.phone.ui.cardLabel
import io.github.steffenbb.lanterntv.phone.ui.currentLanguage
import io.github.steffenbb.lanterntv.phone.ui.sharedKey
import io.github.steffenbb.lanterntv.phone.ui.tileClicks
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import java.time.LocalDate

/** What the rows do when touched. The screens map these to view models and the navigator. */
@Stable
interface RowActions {
    /** A tile was tapped; [sharedKey] is its placement's shared-element key. */
    fun open(card: Card, row: Row?, sharedKey: String?) {}

    /** "Afspil" on a hero or spotlight card. */
    fun play(card: Card, row: Row?) {}

    /** Long-press: the feedback sheet. */
    fun longPress(card: Card, row: Row?) {}

    fun seeAll(row: Row) {}

    /** Cards [ids] of [rowId] are on screen (null: the hero). */
    fun visible(rowId: String?, ids: List<String>) {}

    /** A chip of a MOOD row was chosen (null: cleared). */
    fun mood(row: Row, card: Card?) {}

    object None : RowActions
}

/** Cards shown in place under a MOOD row's chosen chip. */
@Stable
data class MoodSelection(val chipId: String? = null, val items: List<Card> = emptyList(), val loading: Boolean = false)

/**
 * One row in its style. Unknown or undrawable styles fall back as
 * [PhoneRowLogic.style] says. [mood] is the in-place result under a MOOD row.
 */
@Composable
fun LanternRow(
    row: Row,
    actions: RowActions,
    modifier: Modifier = Modifier,
    mood: MoodSelection = MoodSelection(),
    /** Write "Se alle" in the header too (person rows), not only the chevron. */
    seeAllInHeader: Boolean = false,
) {
    if (io.github.steffenbb.lanterntv.phone.logic.GenreRowLogic.isGenreRow(row)) {
        GenreTilesRow(row, actions, modifier)
        return
    }
    val style = PhoneRowLogic.style(row)
    val items = PhoneRowLogic.items(row, style)
    val seeAll = PhoneRowLogic.showSeeAll(row, style)
    val headerOpen: (() -> Unit)? = if (PhoneRowLogic.headerOpensGrid(row)) ({ actions.seeAll(row) }) else null
    val subtitle = row.subtitle ?: row.reason?.text?.takeIf { it != row.title }
    val (onScreen, track) = rememberRowOnScreen()
    androidx.compose.runtime.CompositionLocalProvider(LocalRowOnScreen provides onScreen) {
    Column(modifier.fillMaxWidth().then(track)) {
        if (style != Style.HERO) {
            RowHeader(
                title = row.title,
                subtitle = subtitle,
                onOpen = headerOpen,
                seed = row.seed.takeIf { style == Style.BECAUSE },
                seeAllText = seeAllInHeader && headerOpen != null,
            )
            Spacer(Modifier.height(LanternSpacing.phoneRowTitleGap))
        }
        when (style) {
            Style.HERO -> HeroPager(items, actions, rowId = row.id)
            Style.CONTINUE -> TileRow(row, items, style, seeAll, actions) { card, key -> ContinueTile(card, key, row, actions) }
            Style.POSTER, Style.BECAUSE -> TileRow(row, items, style, seeAll, actions) { card, key -> PosterTile(card, key, row, actions) }
            Style.FRIENDS -> TileRow(row, items, style, seeAll, actions) { card, key ->
                if (card.recommendation != null) RecommendationTile(card, key, row, actions) else PosterTile(card, key, row, actions, friends = true)
            }
            Style.LANDSCAPE -> TileRow(row, items, style, seeAll, actions) { card, key -> LandscapeTile(card, key, row, actions) }
            Style.TOP10 -> TileRow(row, items, style, seeAll, actions, gap = 2.dp) { card, key -> Top10Tile(card, items.indexOf(card) + 1, key, row, actions) }
            Style.PEOPLE -> TileRow(row, items, style, seeAll, actions, gap = 14.dp) { card, _ -> PersonTile(card, row, actions) }
            Style.COMING -> TileRow(row, items, style, seeAll, actions) { card, key -> ComingTile(card, key, row, actions) }
            Style.TRAILERS -> TileRow(row, items, style, seeAll, actions) { card, key -> TrailerTile(card, key, row, actions) }
            Style.SPOTLIGHT -> SpotlightPager(row, items, actions)
            Style.COLLECTION -> CollectionRow(row, items, seeAll, actions)
            Style.GRID -> MiniGrid(row, items, seeAll, actions)
            Style.MOOD -> MoodRow(row, items, mood, actions)
            Style.LOGO -> TileRow(row, items, style, false, actions) { card, _ -> LogoTile(card, row, actions) }
        }
    }
    }
}

/** A studio's or network's logo on a light card, "124 titler" under it. */
@Composable
private fun LogoTile(card: Card, row: Row, actions: RowActions) {
    Column(Modifier.width(144.dp)) {
        Box(
            Modifier
                .size(144.dp, 81.dp)
                .clip(TileShape)
                .background(LogoCard)
                .tileClicks(card.title, onClick = { actions.open(card, row, null) }),
            contentAlignment = Alignment.Center,
        ) {
            val logo = card.logo ?: card.artwork.logo
            if (logo != null) {
                HygImage(logo, null, card.title, Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 14.dp), contentScale = androidx.compose.ui.layout.ContentScale.Fit, transparent = true)
            } else {
                Text(card.title, style = Type.rowTitle, color = androidx.compose.ui.graphics.Color(0xFF1B1712), maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(8.dp))
            }
        }
        card.meta.firstOrNull()?.let {
            Spacer(Modifier.height(6.dp))
            Text(it, style = Type.label, color = LanternColors.textMuted, maxLines = 1)
        }
    }
}

/** Logo cards are light: studio and network logos are drawn for white. */
internal val LogoCard = androidx.compose.ui.graphics.Color(0xFFD8D1C5)

// ---- Tile rows ----

@OptIn(FlowPreview::class)
@Composable
private fun ReportVisible(rowId: String?, state: LazyListState, items: List<Card>, actions: RowActions) {
    val current by rememberUpdatedState(items)
    // Only a row that is really on screen counts (a list prefetches the next row before it shows).
    val onScreen = LocalRowOnScreen.current
    LaunchedEffect(rowId, state, onScreen) {
        snapshotFlow { if (onScreen.value) state.layoutInfo.visibleItemsInfo.mapNotNull { info -> current.getOrNull(info.index)?.id } else emptyList() }
            .distinctUntilChanged()
            .debounce(400)
            .collect { ids -> if (ids.isNotEmpty()) actions.visible(rowId, ids) }
    }
}

/**
 * Whether the row around is on screen; [rememberRowOnScreen] tracks it from
 * the row's place in the window. Rows outside a tracker count as on screen.
 */
val LocalRowOnScreen = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.runtime.State<Boolean>> { androidx.compose.runtime.mutableStateOf(true) }

/**
 * A row's on-screen state and the modifier that keeps it: at least half of
 * the row inside the window. Prefetched rows are composed but never placed,
 * so they stay off screen.
 */
@Composable
fun rememberRowOnScreen(): Pair<androidx.compose.runtime.State<Boolean>, Modifier> {
    val state = remember { androidx.compose.runtime.mutableStateOf(false) }
    val view = androidx.compose.ui.platform.LocalView.current
    val modifier = Modifier.onGloballyPositioned { coords ->
        val bounds = coords.boundsInWindow()
        val height = coords.size.height.coerceAtLeast(1)
        val visible = (bounds.height / height) >= 0.5f && bounds.bottom > 0f && bounds.top < view.height
        if (state.value != visible) state.value = visible
    }
    return state to modifier
}

@Composable
private fun TileRow(
    row: Row,
    items: List<Card>,
    style: Style,
    seeAll: Boolean,
    actions: RowActions,
    gap: Dp = LanternSpacing.phoneTileGap,
    tile: @Composable (Card, String) -> Unit,
) {
    val spec = PhoneRowLogic.tile(style)
    val state = rememberLazyListState()
    val calm = LocalCalmMode.current
    ReportVisible(row.id, state, items, actions)
    LazyRow(
        state = state,
        contentPadding = PaddingValues(horizontal = Gutter),
        horizontalArrangement = Arrangement.spacedBy(gap),
    ) {
        itemsIndexed(items, key = { _, card -> card.id }, contentType = { _, _ -> style }) { _, card ->
            Box(
                Modifier.animateItem(
                    fadeInSpec = if (calm) null else tween(LanternMotion.tileRemoveFadeMs),
                    placementSpec = if (calm) null else tween(LanternMotion.tileRemoveGapMs, delayMillis = LanternMotion.tileRemoveFadeMs, easing = LanternMotion.standard),
                    fadeOutSpec = if (calm) null else tween(LanternMotion.tileRemoveFadeMs),
                ),
            ) {
                tile(card, sharedKey(card.id, row.id))
            }
        }
        if (seeAll) {
            item(key = "see-all", contentType = "see-all") {
                val (w, h) = when (style) {
                    Style.TOP10 -> spec.width to spec.height
                    Style.PEOPLE -> spec.width to spec.height
                    else -> spec.width to spec.height
                }
                SeeAllTile(w, h, onClick = { actions.seeAll(row) }, shape = if (style == Style.PEOPLE) CircleShape else TileShape)
            }
        }
    }
}

/** A friend's recommendation ("Anbefalet af venner"): the poster with the friend, their note under it. */
@Composable
private fun RecommendationTile(card: Card, key: String, row: Row, actions: RowActions) {
    val rec = card.recommendation ?: return
    Column(Modifier.width(112.dp)) {
        PosterTile(card, key, row, actions, friends = true)
        Spacer(Modifier.height(6.dp))
        Text(
            rec.note?.let { "“$it”" } ?: stringResource(io.github.steffenbb.lanterntv.core.R.string.hyg_so_recommended_by, rec.from.name),
            style = Type.label.copy(fontSize = 11.5.sp, lineHeight = 14.sp),
            color = if (rec.note != null) LanternColors.text else LanternColors.textMuted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 2:3 poster; badges top-left (max 2), match bottom-left from 70 %; FRIENDS adds avatars and the friend's rating. */
@Composable
fun PosterTile(
    card: Card,
    key: String,
    row: Row?,
    actions: RowActions,
    modifier: Modifier = Modifier,
    friends: Boolean = false,
    width: Dp = 112.dp,
    height: Dp = 168.dp,
    fill: Boolean = false,
    label: String = cardLabel(card),
) {
    val shared = LocalLanternSharedElements.current
    ArtTile(
        shared.source(if (fill) modifier.fillMaxWidth().aspectRatio(2f / 3f) else modifier.size(width, height), key)
            .tileClicks(label, onClick = { actions.open(card, row, key) }, onLongPress = { actions.longPress(card, row) }),
    ) {
        HygImage(card.artwork.poster, card.artwork.thumbHash, card.title, Modifier.fillMaxSize())
        CardBadges(card.badges, Modifier.padding(6.dp), newEpisodes = card.newEpisodes)
        val match = card.match
        if (friends && card.friends.isNotEmpty()) {
            Row(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .bottomScrim(0.85f, 0f)
                    .padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AvatarStack(card.friends.map { it.name to it.avatar }, size = 22.dp)
                Spacer(Modifier.weight(1f))
                val rating = card.friends.firstNotNullOfOrNull { it.rating }
                if (rating != null) {
                    Icon(Icons.Rounded.Star, null, tint = LanternColors.accent, modifier = Modifier.size(13.dp))
                    Text(rating.toString(), style = Type.label.copy(fontWeight = FontWeight.SemiBold), color = LanternColors.text)
                }
            }
        } else if (match != null) {
            MatchBadge(match, Modifier.align(Alignment.BottomStart).padding(6.dp))
        }
        val progress = card.progress
        if (progress != null && progress > 0f && !friends) {
            ProgressLine(progress, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/** 16:9 still with a progress bar; "S2:E5 · 12 min tilbage" under it. Tap plays. */
@Composable
private fun ContinueTile(card: Card, key: String, row: Row, actions: RowActions) {
    val shared = LocalLanternSharedElements.current
    Column(Modifier.width(240.dp)) {
        ArtTile(
            shared.source(Modifier.size(240.dp, 135.dp), key)
                .tileClicks(cardLabel(card), onClick = { actions.open(card, row, key) }, onLongPress = { actions.longPress(card, row) }),
        ) {
            HygImage(card.artwork.still ?: card.artwork.backdrop, card.artwork.thumbHash, card.title, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().bottomScrim(0.7f, 0.5f))
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(LanternColors.background.copy(alpha = 0.55f))
                    .border(1.5.dp, LanternColors.text.copy(alpha = 0.85f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.PlayArrow, null, tint = LanternColors.text, modifier = Modifier.size(28.dp))
            }
            ProgressLine(card.progress ?: 0f, Modifier.align(Alignment.BottomCenter))
        }
        Spacer(Modifier.height(6.dp))
        Text(card.title, style = Type.label.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = LanternColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        // "S2:E5 · Over stregen · 12 min tilbage": which episode, not only its number.
        val line = io.github.steffenbb.lanterntv.core.format.CardFacts.continueLine(card)
        if (line.isNotEmpty()) {
            Text(line, style = Type.label, color = LanternColors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** 16:9 with the title over a bottom gradient. */
@Composable
private fun LandscapeTile(card: Card, key: String, row: Row, actions: RowActions) {
    val shared = LocalLanternSharedElements.current
    ArtTile(
        shared.source(Modifier.size(200.dp, 113.dp), key)
            .tileClicks(cardLabel(card), onClick = { actions.open(card, row, key) }, onLongPress = { actions.longPress(card, row) }),
    ) {
        HygImage(card.artwork.backdrop ?: card.artwork.still, card.artwork.thumbHash, null, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().bottomScrim(0.9f, 0.3f))
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(card.title, style = Type.label.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), color = LanternColors.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val sub = card.callout ?: card.meta.firstOrNull()
            if (sub != null) Text(sub, style = Type.label.copy(fontSize = 11.sp), color = LanternColors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        CardBadges(card.badges, Modifier.padding(6.dp), max = 1, newEpisodes = card.newEpisodes)
    }
}

/** Poster with its rank as a big outlined numeral to its left. */
@Composable
private fun Top10Tile(card: Card, rank: Int, key: String, row: Row, actions: RowActions) {
    val numeral = rank.toString()
    val numeralWidth = if (rank >= 10) 100.dp else 62.dp
    val strokePx = with(LocalDensity.current) { 3.dp.toPx() }
    // Spoken as "Nummer 3, Titel".
    val label = stringResource(R.string.hyg_ph_top10_rank, rank) + ", " + cardLabel(card)
    val numeralStyle = Type.top10.copy(
        lineHeight = Type.top10.fontSize,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Bottom, LineHeightStyle.Trim.Both),
        letterSpacing = (-4).sp,
    )
    Row(verticalAlignment = Alignment.Bottom) {
        Box(Modifier.width(numeralWidth).height(144.dp)) {
            // The outline in `text`, then a dark fill on top: it hides the half of the stroke inside the
            // glyph, and Outfit's overlapping contours with it; the numeral never competes with the poster.
            val place = Modifier.align(Alignment.BottomEnd).offset(x = 10.dp, y = 18.dp)
            Text(numeral, style = numeralStyle.copy(color = LanternColors.text, drawStyle = Stroke(width = strokePx * 2)), maxLines = 1, softWrap = false, modifier = place)
            Text(numeral, style = numeralStyle.copy(color = LanternColors.surface.copy(alpha = 0.6f).compositeOver(LanternColors.background)), maxLines = 1, softWrap = false, modifier = place)
        }
        PosterTile(card, key, row, actions, width = 96.dp, height = 144.dp, label = label)
    }
}

/** Round photo with the name under it. */
@Composable
private fun PersonTile(card: Card, row: Row, actions: RowActions) {
    Column(
        Modifier
            .width(88.dp)
            .tileClicks(card.title, onClick = { actions.open(card, row, null) }),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(88.dp).clip(CircleShape).background(LanternColors.surface2), contentAlignment = Alignment.Center) {
            Text(card.title.split(" ").mapNotNull { it.firstOrNull()?.uppercase() }.take(2).joinToString(""), style = Type.rowTitle, color = LanternColors.textMuted)
            HygImage(card.artwork.poster, card.artwork.thumbHash, null, Modifier.fillMaxSize(), transparent = true)
        }
        Spacer(Modifier.height(6.dp))
        Text(card.title, style = Type.label, color = LanternColors.text, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        card.meta.firstOrNull()?.let {
            Text(it, style = Type.label.copy(fontSize = 11.sp), color = LanternColors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** 16:9 with a date chip and a countdown. */
@Composable
private fun ComingTile(card: Card, key: String, row: Row, actions: RowActions) {
    val today: LocalDate = io.github.steffenbb.lanterntv.phone.ui.LocalToday.current()
    val shared = LocalLanternSharedElements.current
    val date = ComingDate.of(card)
    val lang = currentLanguage()
    Column(Modifier.width(200.dp)) {
        ArtTile(
            shared.source(Modifier.size(200.dp, 113.dp), key)
                .tileClicks(cardLabel(card), onClick = { actions.open(card, row, key) }, onLongPress = { actions.longPress(card, row) }),
        ) {
            HygImage(card.artwork.backdrop ?: card.artwork.still, card.artwork.thumbHash, card.title, Modifier.fillMaxSize())
            if (date != null) {
                Column(
                    Modifier
                        .padding(8.dp)
                        .background(LanternColors.background.copy(alpha = 0.82f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(ComingDate.chip(date, lang), style = Type.label.copy(fontWeight = FontWeight.SemiBold), color = LanternColors.accent)
                }
            }
            Box(Modifier.fillMaxSize().bottomScrim(0.85f, 0.45f))
            Text(
                card.title,
                style = Type.label.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                color = LanternColors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        val countdown = date?.let {
            when (val days = ComingDate.daysUntil(it, today)) {
                in Long.MIN_VALUE..-1L -> stringResource(R.string.hyg_ph_out_now)
                0L -> stringResource(R.string.hyg_ph_today)
                1L -> stringResource(R.string.hyg_ph_tomorrow)
                else -> stringResource(R.string.hyg_ph_in_days, days.toInt())
            }
        }
        val line = listOfNotNull(countdown, card.callout).plus(ComingDate.otherMeta(card)).distinct().joinToString(" · ")
        if (line.isNotEmpty()) Text(line, style = Type.label, color = LanternColors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 16:9 trailer still with a play mark; tap opens it. */
@Composable
private fun TrailerTile(card: Card, key: String, row: Row, actions: RowActions) {
    val shared = LocalLanternSharedElements.current
    Column(Modifier.width(200.dp)) {
        ArtTile(
            shared.source(Modifier.size(200.dp, 113.dp), key)
                .tileClicks(stringResource(R.string.hyg_ph_watch_trailer, card.title), onClick = { actions.open(card, row, key) }, onLongPress = { actions.longPress(card, row) }),
        ) {
            HygImage(card.artwork.still ?: card.artwork.backdrop, card.artwork.thumbHash, card.title, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(LanternColors.background.copy(alpha = 0.18f)))
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(LanternColors.accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.PlayArrow, null, tint = LanternColors.onAccent, modifier = Modifier.size(28.dp))
            }
            card.meta.firstOrNull()?.let {
                Badge(it, Modifier.align(Alignment.BottomEnd).padding(6.dp))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(card.title, style = Type.label.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = LanternColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---- Wide styles ----

/** Logo when there is one (with a soft glow when it is dark), else the title in `display`. */
@Composable
fun LogoOrTitle(card: Card, modifier: Modifier = Modifier, maxWidth: Dp = 220.dp, maxHeight: Dp = 72.dp, titleStyle: androidx.compose.ui.text.TextStyle = Type.headline) {
    val logo = card.artwork.logo
    if (!logo.isNullOrBlank()) {
        Box(
            modifier
                .width(maxWidth)
                .height(maxHeight)
                .then(
                    if (card.artwork.logoIsDark) {
                        Modifier.background(
                            Brush.radialGradient(listOf(LanternColors.text.copy(alpha = 0.30f), Color.Transparent)),
                        )
                    } else {
                        Modifier
                    },
                ),
        ) {
            HygImage(logo, null, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit, alignment = Alignment.BottomStart, transparent = true)
        }
    } else {
        Text(
            card.title,
            style = titleStyle.copy(shadow = Shadow(LanternColors.background.copy(alpha = 0.6f), blurRadius = 12f)),
            color = LanternColors.text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier,
        )
    }
}

/** The phone hero: 16:10 cards 92 % wide, paged, dots under. Auto-advances unless calm. */
@Composable
fun HeroPager(
    items: List<Card>,
    actions: RowActions,
    modifier: Modifier = Modifier,
    rowId: String? = null,
    onPageColor: (String?) -> Unit = {},
) {
    if (items.isEmpty()) return
    val pager = rememberPagerState { items.size }
    val calm = LocalCalmMode.current
    val dragged by pager.interactionSource.collectIsDraggedAsState()
    val previews = rememberHeroPreviewsAllowed()
    LaunchedEffect(pager, items.size, calm, dragged, previews) {
        while (PhoneRowLogic.heroAutoAdvances(calm, items.size, dragged)) {
            val current = items.getOrNull(pager.currentPage)
            val previewing = previews && io.github.steffenbb.lanterntv.core.media.TrailerPreviews.source(current?.preview, youtubeAllowed = true) != null
            delay(PhoneRowLogic.heroAdvanceMs(previewing))
            pager.animateScrollToPage((pager.currentPage + 1) % items.size)
        }
    }
    LaunchedEffect(pager, items) {
        snapshotFlow { pager.currentPage }.collect { page ->
            items.getOrNull(page)?.let {
                onPageColor(it.artwork.color)
                actions.visible(rowId, listOf(it.id))
            }
        }
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val side = maxWidth * 0.04f
        Column {
            HorizontalPager(
                state = pager,
                contentPadding = PaddingValues(horizontal = side),
                pageSpacing = LanternSpacing.s,
                key = { items.getOrNull(it)?.id ?: "hero:$it" },
            ) { page ->
                val card = items.getOrNull(page) ?: return@HorizontalPager
                val settled = page == pager.settledPage && !pager.isScrollInProgress
                val pageOffset = kotlin.math.abs((pager.currentPage - page) + pager.currentPageOffsetFraction).coerceIn(0f, 1f)
                val cardScale = 1f - pageOffset * 0.05f
                val cardAlpha = 1f - pageOffset * 0.25f
                HeroCard(
                    card,
                    actions,
                    rowId,
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 10f)
                        .graphicsLayer {
                            scaleX = cardScale
                            scaleY = cardScale
                            alpha = cardAlpha
                        },
                    preview = previews && settled,
                )
            }
            Spacer(Modifier.height(10.dp))
            Dots(items.size, pager.currentPage, Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

/**
 * The hero's trailer: the card's YouTube trailer in YouTube's embedded
 * player, 1.5 s after the page settles, fading in over the backdrop; its
 * sound fades in when "Lyd på trailere" is on and the ringer is.
 */
@Composable
private fun HeroTrailer(card: Card) {
    val source = io.github.steffenbb.lanterntv.core.media.TrailerPreviews.source(card.preview, youtubeAllowed = true)
        as? io.github.steffenbb.lanterntv.core.media.PreviewSource.YouTube ?: return
    var started by remember(card.id) { mutableStateOf(false) }
    LaunchedEffect(card.id) {
        delay(io.github.steffenbb.lanterntv.core.media.TrailerPreviews.START_DELAY_MS)
        started = true
    }
    if (started) io.github.steffenbb.lanterntv.core.media.YouTubePreview(source.key, Modifier.fillMaxSize(), sound = rememberHeroSound())
}

/** "Lyd på trailere", and only while the phone's ringer is on (never sound on a silenced phone). */
@Composable
internal fun rememberHeroSound(): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { org.koin.core.context.GlobalContext.getOrNull()?.getOrNull<io.github.steffenbb.lanterntv.core.data.LanternPreferences>() }
        ?: return false
    val on by prefs.trailerSound.collectAsState()
    val ringer = remember(context) {
        context.getSystemService(android.media.AudioManager::class.java)?.ringerMode == android.media.AudioManager.RINGER_MODE_NORMAL
    }
    return on && ringer
}

/**
 * Whether the hero may preview trailers now: "Trailere fra YouTube" on, not
 * Calm mode, not a low-RAM device, not on a metered network (mobile data).
 * Never in snapshots.
 */
@Composable
internal fun rememberHeroPreviewsAllowed(): Boolean {
    if (androidx.compose.ui.platform.LocalInspectionMode.current) return false
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { org.koin.core.context.GlobalContext.getOrNull()?.getOrNull<io.github.steffenbb.lanterntv.core.data.LanternPreferences>() }
        ?: return false
    val youtube by prefs.youtubeTrailers.collectAsState()
    val calm = LocalCalmMode.current
    val lowRam = remember(context) {
        (context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as? android.app.ActivityManager)?.isLowRamDevice == true
    }
    val metered by androidx.compose.runtime.produceState(true, context) {
        val connectivity = context.getSystemService(android.net.ConnectivityManager::class.java)
        value = connectivity?.isActiveNetworkMetered ?: true
        val callback = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: android.net.Network, caps: android.net.NetworkCapabilities) {
                value = connectivity?.isActiveNetworkMetered ?: true
            }

            override fun onLost(network: android.net.Network) {
                value = connectivity?.isActiveNetworkMetered ?: true
            }
        }
        runCatching { connectivity?.registerDefaultNetworkCallback(callback) }
        awaitDispose { runCatching { connectivity?.unregisterNetworkCallback(callback) } }
    }
    return io.github.steffenbb.lanterntv.core.media.TrailerPreviews.phoneAllowed(youtube, calm, lowRam, metered)
}

@Composable
fun Dots(count: Int, current: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { index ->
            val selected = index == current
            val dotWidth by androidx.compose.animation.core.animateDpAsState(
                targetValue = if (selected) 18.dp else 6.dp,
                animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 400f),
                label = "dotWidth",
            )
            val dotColor by androidx.compose.animation.animateColorAsState(
                targetValue = if (selected) LanternColors.accent else LanternColors.textFaint.copy(alpha = 0.6f),
                label = "dotColor",
            )
            Box(
                Modifier
                    .height(6.dp)
                    .width(dotWidth)
                    .clip(CircleShape)
                    .background(dotColor),
            )
        }
    }
}

@Composable
private fun HeroCard(card: Card, actions: RowActions, rowId: String?, modifier: Modifier, preview: Boolean = false) {
    val key = sharedKey(card.id, rowId ?: "hero")
    val shared = LocalLanternSharedElements.current
    val playLabel = stringResource(if (CardPlay.resumes(card)) CoreR.string.hyg_resume else CoreR.string.hyg_play)
    ArtTile(
        shared.source(modifier, key)
            .tileClicks(cardLabel(card), onClick = { actions.open(card, null, key) }, onLongPress = { actions.longPress(card, null) }),
    ) {
        HygImage(card.artwork.backdrop, card.artwork.thumbHash, card.title, Modifier.fillMaxSize())
        if (preview) HeroTrailer(card)
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(0.25f to Color.Transparent, 1f to LanternColors.scrim.copy(alpha = 0.92f))),
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(14.dp),
        ) {
            if (io.github.steffenbb.lanterntv.core.ui.BadgeLabels.shown(card.badges, 1).isNotEmpty()) {
                CardBadges(card.badges, max = 1)
                Spacer(Modifier.height(8.dp))
            }
            LogoOrTitle(card, maxWidth = 200.dp, maxHeight = 60.dp)
            val whyLine = card.why.take(2).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { null }
            val hook = card.callout ?: whyLine ?: card.meta.joinToString(" · ").ifBlank { null }
            if (hook != null) {
                Spacer(Modifier.height(4.dp))
                Text(hook, style = Type.meta, color = LanternColors.text.copy(alpha = 0.9f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (card.callout != null && whyLine != null) {
                Text(whyLine, style = Type.label, color = LanternColors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(playLabel, Icons.Rounded.PlayArrow, onClick = { actions.play(card, null) }, height = 38.dp)
                SecondaryButton(stringResource(CoreR.string.hyg_more_info), onClick = { actions.open(card, null, key) }, icon = Icons.Rounded.Info, height = 38.dp, container = LanternColors.text.copy(alpha = 0.16f))
            }
        }
    }
}

/** Full-width 16:9 cards with plot, reason and buttons, paged. */
@Composable
private fun SpotlightPager(row: Row, items: List<Card>, actions: RowActions) {
    if (items.isEmpty()) return
    val pager = rememberPagerState { items.size }
    val onScreen = LocalRowOnScreen.current
    LaunchedEffect(pager, items) {
        snapshotFlow { pager.currentPage.takeIf { onScreen.value } }.collect { page -> page?.let { items.getOrNull(it) }?.let { actions.visible(row.id, listOf(it.id)) } }
    }
    Column {
        HorizontalPager(
            state = pager,
            contentPadding = PaddingValues(horizontal = Gutter),
            pageSpacing = LanternSpacing.phoneTileGap,
            key = { items.getOrNull(it)?.id ?: "spotlight:$it" },
        ) { page ->
            val card = items.getOrNull(page) ?: return@HorizontalPager
            val key = sharedKey(card.id, row.id)
            val shared = LocalLanternSharedElements.current
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(TileShape)
                    .background(LanternColors.surface)
                    .tileClicks(cardLabel(card), onClick = { actions.open(card, row, key) }, onLongPress = { actions.longPress(card, row) }),
            ) {
                Box(shared.source(Modifier.fillMaxWidth().aspectRatio(16f / 9f), key)) {
                    HygImage(card.artwork.backdrop, card.artwork.thumbHash, card.title, Modifier.fillMaxSize())
                    Box(Modifier.fillMaxSize().bottomScrim(0.95f, 0.4f))
                    Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
                        LogoOrTitle(card, maxWidth = 200.dp, maxHeight = 56.dp)
                        val meta = listOfNotNull(card.year?.toString()).plus(card.meta).joinToString(" · ")
                        if (meta.isNotBlank()) Text(meta, style = Type.meta, color = LanternColors.textMuted, maxLines = 1)
                    }
                }
                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    card.callout?.let { Text(it, style = Type.meta, color = LanternColors.accent, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    card.overview?.let {
                        Spacer(Modifier.height(4.dp))
                        Text(it, style = Type.body.copy(fontSize = 14.sp, lineHeight = 20.sp), color = LanternColors.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrimaryButton(stringResource(if (CardPlay.resumes(card)) CoreR.string.hyg_resume else CoreR.string.hyg_play), Icons.Rounded.PlayArrow, onClick = { actions.play(card, row) }, height = 38.dp)
                        SecondaryButton(stringResource(CoreR.string.hyg_more_info), onClick = { actions.open(card, row, key) }, icon = Icons.Rounded.Info, height = 38.dp)
                    }
                }
            }
        }
        if (items.size > 1) {
            Spacer(Modifier.height(10.dp))
            Dots(items.size, pager.currentPage, Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

/** An inline hero for a franchise: backdrop 21:9 with logo, posters overlapping its lower third. */
@Composable
private fun CollectionRow(row: Row, items: List<Card>, seeAll: Boolean, actions: RowActions) {
    val lead = row.seed ?: items.first()
    val onScreen = LocalRowOnScreen.current
    LaunchedEffect(row.id, items, onScreen.value) { if (onScreen.value) actions.visible(row.id, items.map { it.id }) }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = Gutter)) {
        val width = maxWidth
        val backdropHeight = width * (9f / 21f)
        val count = items.size + if (seeAll) 1 else 0
        val gap = 8.dp
        val posterWidth = ((width - 24.dp - gap * (count - 1)) / count).coerceAtMost(96.dp)
        val posterHeight = posterWidth * 1.5f
        Box(Modifier.fillMaxWidth().height(backdropHeight + posterHeight * 0.66f)) {
            ArtTile(
                Modifier
                    .fillMaxWidth()
                    .height(backdropHeight)
                    .tileClicks(row.title, onClick = { actions.seeAll(row) }),
            ) {
                HygImage(lead.artwork.backdrop, lead.artwork.thumbHash, null, Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to LanternColors.scrim.copy(alpha = 0.75f), 0.6f to Color.Transparent)))
                LogoOrTitle(lead, Modifier.padding(14.dp), maxWidth = 150.dp, maxHeight = 44.dp, titleStyle = Type.rowTitle)
            }
            Row(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(gap),
            ) {
                items.forEach { card ->
                    PosterTile(
                        card,
                        sharedKey(card.id, row.id),
                        row,
                        actions,
                        width = posterWidth,
                        height = posterHeight,
                        modifier = Modifier.border(1.dp, LanternColors.background, TileShape),
                    )
                }
                if (seeAll) SeeAllTile(posterWidth, posterHeight, onClick = { actions.seeAll(row) })
            }
        }
    }
}

/** A 2 × 3 mini grid; the last cell is "Se alle" when the row has more. */
@Composable
private fun MiniGrid(row: Row, items: List<Card>, seeAll: Boolean, actions: RowActions) {
    val onScreen = LocalRowOnScreen.current
    LaunchedEffect(row.id, items, onScreen.value) { if (onScreen.value) actions.visible(row.id, items.map { it.id }) }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = Gutter)) {
        val gap = LanternSpacing.phoneTileGap
        val cell = (maxWidth - gap * 2) / 3
        val cells: List<Card?> = items + if (seeAll) listOf(null) else emptyList()
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            cells.chunked(3).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    line.forEach { card ->
                        if (card == null) {
                            SeeAllTile(cell, cell * 1.5f, onClick = { actions.seeAll(row) })
                        } else {
                            PosterTile(card, sharedKey(card.id, row.id), row, actions, width = cell, height = cell * 1.5f)
                        }
                    }
                }
            }
        }
    }
}

/** Chips; choosing one shows its titles in place under it. */
@Composable
private fun MoodRow(row: Row, chips: List<Card>, selection: MoodSelection, actions: RowActions) {
    var chosen by rememberSaveable(row.id) { mutableStateOf(selection.chipId) }
    LazyRow(
        contentPadding = PaddingValues(horizontal = Gutter),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(chips, key = { _, it -> it.id }, contentType = { _, _ -> "mood" }) { _, chip ->
            val selected = chip.id == (selection.chipId ?: chosen)
            HygChip(
                chip.title,
                onClick = {
                    chosen = if (selected) null else chip.id
                    actions.mood(row, if (selected) null else chip)
                },
                selected = selected,
                accentWhenSelected = true,
            )
        }
    }
    val shown = selection.chipId ?: chosen
    if (shown != null) {
        Spacer(Modifier.height(LanternSpacing.phoneRowTitleGap))
        when {
            selection.loading -> SkeletonTiles(Style.POSTER)
            selection.items.isEmpty() -> Text(
                stringResource(CoreR.string.hyg_empty_row),
                style = Type.meta,
                color = LanternColors.textMuted,
                modifier = Modifier.padding(horizontal = Gutter, vertical = 8.dp),
            )
            else -> {
                val inner = row.copy(id = "${row.id}:$shown", items = selection.items, style = Style.POSTER, browsable = false)
                TileRow(inner, selection.items, Style.POSTER, seeAll = false, actions = actions) { card, key -> PosterTile(card, key, inner, actions) }
            }
        }
    }
}

// ---- Skeletons ----

/** One row of flat `surface2` tiles in [style]'s size. */
@Composable
fun SkeletonTiles(style: Style, modifier: Modifier = Modifier) {
    val spec = PhoneRowLogic.tile(style)
    Row(
        modifier
            .fillMaxWidth()
            .padding(start = Gutter),
        horizontalArrangement = Arrangement.spacedBy(LanternSpacing.phoneTileGap),
    ) {
        repeat(5) { Skeleton(Modifier.size(spec.width, spec.height)) }
    }
}

/** A skeleton row with its header bar. */
@Composable
fun SkeletonRow(style: Style, modifier: Modifier = Modifier) {
    Column(modifier) {
        Skeleton(Modifier.padding(start = Gutter).size(160.dp, 18.dp), RoundedCornerShape(6.dp))
        Spacer(Modifier.height(LanternSpacing.phoneRowTitleGap))
        SkeletonTiles(style)
    }
}

internal fun isPlayable(card: Card) = card.kind == CardKind.MOVIE || card.kind == CardKind.EPISODE
