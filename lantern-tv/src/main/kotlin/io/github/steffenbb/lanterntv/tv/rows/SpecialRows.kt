package io.github.steffenbb.lanterntv.tv.rows

import io.github.steffenbb.lanterntv.tv.design.hygFocusRestorer

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.core.R
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.tv.design.HygArtwork
import io.github.steffenbb.lanterntv.tv.design.HygButton
import io.github.steffenbb.lanterntv.tv.design.HygButtonKind
import io.github.steffenbb.lanterntv.tv.design.HygChip
import io.github.steffenbb.lanterntv.tv.design.HygText
import io.github.steffenbb.lanterntv.tv.design.TileShape
import io.github.steffenbb.lanterntv.tv.design.TvType
import io.github.steffenbb.lanterntv.tv.design.safeStart
import io.github.steffenbb.lanterntv.tv.design.hygFocusFrame
import androidx.compose.runtime.remember
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import io.github.steffenbb.lanterntv.tv.calm.LocalLanternMotion
import io.github.steffenbb.lanterntv.tv.design.PillShape
import io.github.steffenbb.lanterntv.tv.focus.EdgeBringIntoViewSpec
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

/** The title's logo (with a soft glow behind a dark one), else its name. */
@Composable
internal fun TitleOrLogo(
    card: Card,
    maxLogoHeight: androidx.compose.ui.unit.Dp,
    maxLogoWidth: androidx.compose.ui.unit.Dp,
    textStyle: androidx.compose.ui.text.TextStyle,
    modifier: Modifier = Modifier,
    maxLines: Int = 2,
) {
    // A dark logo reads poorly over the dark backdrops: the name in text instead.
    val logo = card.artwork.logo?.takeUnless { card.artwork.logoIsDark }
    if (logo != null) {
        io.github.steffenbb.lanterntv.tv.design.HygLogo(logo, card.artwork.logoIsDark, maxLogoWidth, maxLogoHeight, modifier)
    } else {
        HygText(card.title, textStyle, modifier = modifier, maxLines = maxLines)
    }
}

/**
 * A film series or a season: one lead tile (the series' backdrop and its logo
 * or name) and then all its posters, in order. The lead opens the whole
 * series ("Se alle"), or its first title when the row cannot be browsed. As
 * tall as a poster while the row lacks focus; with [stage] (focus in the
 * row) the row fills the screen: the focused film's backdrop behind it, the
 * series and the film described above the same tiles at the foot.
 */
@Composable
internal fun CollectionRow(
    row: Row,
    actions: TileActions,
    firstTileRequester: FocusRequester?,
    stage: RowStage? = null,
    onVisible: (String, List<String>) -> Unit = { _, _ -> },
) {
    val lead = row.seed ?: row.items.firstOrNull() ?: return
    val leadActions = remember(actions, row.id, row.browsable) {
        TileActions(
            onOpen = { card, rowId -> if (row.browsable) actions.onSeeAll(row.id) else actions.onOpen(card, rowId) },
            onFocus = actions.onFocus,
            onLongPress = null,
            onPlay = actions.onPlay,
            onSeeAll = actions.onSeeAll,
        )
    }
    val report by rememberUpdatedState(onVisible)
    LaunchedEffect(row.id, row.items.size) { report(row.id, row.items.map { it.id }) }
    Box(if (stage != null) Modifier.size(stage.width, stage.height) else Modifier.fillMaxWidth()) {
        if (stage != null) {
            val shown = stage.focused?.takeIf { f -> row.items.any { it.id == f.id } } ?: lead
            StageBackdrop(shown.artwork.backdrop ?: lead.artwork.backdrop, shown.artwork.thumbHash, shown.artwork.color, stage)
            Column(
                Modifier
                    .padding(start = safeStart(), top = LanternSpacing.tvSafeVertical + 12.dp)
                    .widthIn(max = 520.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StageEyebrow(row.title, row.subtitle)
                TitleOrLogo(
                    if (shown.id == lead.id) lead.copy(title = row.seed?.title ?: row.title) else shown,
                    maxLogoHeight = 96.dp,
                    maxLogoWidth = 380.dp,
                    textStyle = TvType.display,
                )
                if (shown.id != lead.id) CardFactLines(shown)
                shown.overview?.let { HygText(it, TvType.body, LanternColors.textMuted, maxLines = 3) }
            }
        }
        LazyRow(
            Modifier
                .fillMaxWidth()
                .align(if (stage != null) Alignment.BottomStart else Alignment.TopStart)
                .padding(bottom = if (stage != null) LanternSpacing.tvSafeVertical else 0.dp)
                .hygFocusRestorer(firstTileRequester ?: FocusRequester.Default)
                .focusGroup(),
            contentPadding = PaddingValues(start = safeStart(), end = LanternSpacing.tvSafeHorizontal, top = TileBleed, bottom = TileBleed),
            horizontalArrangement = Arrangement.spacedBy(LanternSpacing.tvTileGap),
        ) {
            item(key = "lead:" + lead.id, contentType = "collection-lead") {
                CardTile(
                    lead.copy(title = row.title),
                    row.id,
                    leadActions,
                    (if (firstTileRequester != null) Modifier.focusRequester(firstTileRequester) else Modifier)
                        .size(TvTileSize.collectionLeadW, TvTileSize.posterH),
                ) {
                    Box(Modifier.fillMaxSize().clip(TileShape).background(LanternColors.ambient(lead.artwork.color))) {
                        HygArtwork(lead.artwork.backdrop ?: lead.artwork.still, lead.artwork.thumbHash, null, Modifier.fillMaxSize(), width = TvTileSize.collectionLeadW, height = TvTileSize.posterH, showTitleFallback = false, transparent = true)
                        Box(Modifier.fillMaxSize().background(FeatureScrim))
                        // The row's title and subtitle ("2 af 5 set") stand above it.
                        TitleOrLogo(
                            lead.copy(title = row.seed?.title ?: row.title),
                            maxLogoHeight = 44.dp,
                            maxLogoWidth = 180.dp,
                            textStyle = TvType.meta.copy(fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.align(Alignment.BottomStart).padding(12.dp),
                        )
                    }
                }
            }
            items(row.items, key = { it.id }, contentType = { "poster" }) { card ->
                PosterTile(card, row.id, actions)
            }
        }
    }
}

/**
 * A SPOTLIGHT or HERO row ("Fredagsfilm"): 16:9 feature tiles while the row
 * lacks focus; with [stage] each card fills the screen (backdrop, logo,
 * callout, plot) and Left/Right turn the cards like pages.
 */
@OptIn(FlowPreview::class)
@Composable
internal fun SpotlightRow(
    row: Row,
    actions: TileActions,
    state: LazyListState,
    firstTileRequester: FocusRequester?,
    onVisible: (String, List<String>) -> Unit,
    restore: Pair<String, FocusRequester>?,
    stage: RowStage?,
) {
    val density = LocalDensity.current
    val motion = LocalLanternMotion.current
    val lead = if (stage != null) 0.dp else safeStart()
    val full = stage != null
    val spec = remember(density, motion.calm, lead, full) {
        with(density) { EdgeBringIntoViewSpec(lead.toPx(), if (full) 0f else 120.dp.toPx(), motion.calm) }
    }
    val report by rememberUpdatedState(onVisible)
    LaunchedEffect(state, row.id) {
        snapshotFlow { state.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String } }
            .distinctUntilChanged()
            .debounce(600)
            .filter { it.isNotEmpty() }
            .collect { keys -> report(row.id, keys) }
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec) {
        LazyRow(
            state = state,
            modifier = Modifier
                .fillMaxWidth()
                .hygFocusRestorer(firstTileRequester ?: FocusRequester.Default)
                .focusGroup(),
            contentPadding = if (full) PaddingValues(0.dp) else PaddingValues(start = safeStart(), end = LanternSpacing.tvSafeHorizontal, top = TileBleed, bottom = TileBleed),
            horizontalArrangement = Arrangement.spacedBy(if (full) 0.dp else LanternSpacing.tvTileGap),
        ) {
            itemsIndexed(row.items, key = { _, card -> card.id }, contentType = { _, _ -> "feature" }) { index, card ->
                val m = Modifier
                    .then(if (index == 0 && firstTileRequester != null) Modifier.focusRequester(firstTileRequester) else Modifier)
                    .then(if (restore != null && restore.first == card.id) Modifier.focusRequester(restore.second) else Modifier)
                FeatureTile(card, row.id, actions, m, stage = stage, rowTitle = row.title, position = index + 1 to row.items.size)
            }
        }
    }
}

private val FeatureScrim = Brush.verticalGradient(
    0f to Color.Transparent,
    0.45f to Color.Transparent,
    1f to LanternColors.background.copy(alpha = 0.9f),
)

/** A full-screen row's picture: the backdrop (or its tint) under left and bottom scrims. */
@Composable
private fun StageBackdrop(url: String?, thumbHash: String?, color: String?, stage: RowStage) {
    Box(Modifier.size(stage.width, stage.height).background(LanternColors.ambient(color))) {
        HygArtwork(url, thumbHash, null, Modifier.fillMaxSize(), width = stage.width, height = stage.height, showTitleFallback = false, transparent = true)
        Box(Modifier.fillMaxSize().background(StageScrimStart))
        Box(Modifier.fillMaxSize().background(StageScrimBottom))
    }
}

/** The row's title (and subtitle) as a small accent line above a full-screen row's text. */
@Composable
private fun StageEyebrow(title: String, subtitle: String?) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        HygText(title, TvType.label.copy(fontWeight = FontWeight.SemiBold), LanternColors.accent, maxLines = 1)
        subtitle?.let { HygText(it, TvType.label, LanternColors.textMuted, maxLines = 1) }
    }
}

private val StageScrimStart = Brush.horizontalGradient(
    0f to LanternColors.background.copy(alpha = 0.92f),
    0.42f to LanternColors.background.copy(alpha = 0.6f),
    0.75f to Color.Transparent,
)

private val StageScrimBottom = Brush.verticalGradient(
    0f to LanternColors.background.copy(alpha = 0.35f),
    0.25f to Color.Transparent,
    0.6f to Color.Transparent,
    1f to LanternColors.background,
)

/**
 * A SPOTLIGHT or HERO card. Compact: a 16:9 backdrop with the title's logo
 * (or name) and its callout. With [stage]: the whole screen, with the row's
 * title, the callout, logo, facts, plot and what OK and Play do.
 */
@Composable
internal fun FeatureTile(
    card: Card,
    rowId: String?,
    actions: TileActions,
    modifier: Modifier = Modifier,
    stage: RowStage? = null,
    rowTitle: String? = null,
    position: Pair<Int, Int>? = null,
) {
    val size = if (stage != null) Modifier.size(stage.width, stage.height) else Modifier.size(TvTileSize.featureW, TvTileSize.featureH)
    CardTile(card, rowId, actions, modifier.then(size), frame = stage == null) {
        if (stage == null) {
            Box(Modifier.fillMaxSize().clip(TileShape).background(LanternColors.ambient(card.artwork.color))) {
                HygArtwork(card.artwork.backdrop ?: card.artwork.still, card.artwork.thumbHash, null, Modifier.fillMaxSize(), width = TvTileSize.featureW, height = TvTileSize.featureH, showTitleFallback = false, transparent = true)
                Box(Modifier.fillMaxSize().background(FeatureScrim))
                Column(Modifier.align(Alignment.BottomStart).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TitleOrLogo(card, maxLogoHeight = 48.dp, maxLogoWidth = 190.dp, textStyle = TvType.meta.copy(fontWeight = FontWeight.SemiBold))
                    card.callout?.let { HygText(it, TvType.label.copy(fontWeight = FontWeight.Medium), LanternColors.accent, maxLines = 1) }
                }
                card.progress?.let { ProgressBar(it, Modifier.align(Alignment.BottomCenter)) }
            }
        } else {
            Box(Modifier.fillMaxSize()) {
                StageBackdrop(card.artwork.backdrop ?: card.artwork.still, card.artwork.thumbHash, card.artwork.color, stage)
                Column(
                    Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = safeStart())
                        .widthIn(max = 520.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowTitle?.let { StageEyebrow(it, null) }
                    TitleOrLogo(card, maxLogoHeight = 120.dp, maxLogoWidth = 420.dp, textStyle = TvType.display, maxLines = 2)
                    card.callout?.takeIf { it != rowTitle }?.let { HygText(it, TvType.body.copy(fontWeight = FontWeight.Medium), LanternColors.accent) }
                    CardFactLines(card)
                    card.overview?.let { HygText(it, TvType.body, LanternColors.textMuted, maxLines = 4) }
                    StageKeys(playable = playIntentFor(card) != null, modifier = Modifier.padding(top = 8.dp))
                }
                if (position != null && position.second > 1) {
                    StageDots(position.first, position.second, Modifier.align(Alignment.BottomCenter).padding(bottom = LanternSpacing.tvSafeVertical))
                }
            }
        }
    }
}

/** "OK Mere info · ▶ Afspil": what the remote does on a full-screen card. */
@Composable
internal fun StageKeys(playable: Boolean, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        KeyHint("OK", stringResource(R.string.hyg_more_info))
        if (playable) KeyHint("\u25B6", stringResource(R.string.hyg_play))
        KeyHint(stringResource(R.string.hyg_key_hold_ok), stringResource(R.string.hyg_more_options))
    }
}

@Composable
private fun KeyHint(key: String, label: String) {
    Row(
        Modifier
            .background(LanternColors.text.copy(alpha = 0.12f), PillShape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.background(LanternColors.text, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 1.dp)) {
            HygText(key, TvType.label.copy(fontWeight = FontWeight.Bold), LanternColors.background)
        }
        HygText(label, TvType.label.copy(fontWeight = FontWeight.SemiBold))
    }
}

/** Which of a full-screen row's cards is shown: a dot each, the current one long. */
@Composable
private fun StageDots(current: Int, count: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(count.coerceAtMost(12)) { i ->
            val on = i + 1 == current
            Box(
                Modifier
                    .size(if (on) 22.dp else 6.dp, 6.dp)
                    .background(if (on) LanternColors.text else LanternColors.text.copy(alpha = 0.35f), RoundedCornerShape(3.dp)),
            )
        }
    }
}

/** A 2 × 3 mini grid: five titles and "Se alle". */
@Composable
internal fun MiniGrid(row: Row, actions: TileActions, firstTileRequester: FocusRequester?) {
    val items = RowStyles.itemsFor(row, io.github.steffenbb.lanterntv.api.model.Style.GRID)
    Column(
        Modifier
            .padding(start = safeStart(), end = LanternSpacing.tvSafeHorizontal)
            .padding(vertical = TileBleed)
            .hygFocusRestorer(firstTileRequester ?: FocusRequester.Default)
            .focusGroup(),
        verticalArrangement = Arrangement.spacedBy(LanternSpacing.tvTileGap),
    ) {
        (0 until 2).forEach { r ->
            Row(horizontalArrangement = Arrangement.spacedBy(LanternSpacing.tvTileGap)) {
                (0 until 3).forEach { c ->
                    val i = r * 3 + c
                    val card = items.getOrNull(i)
                    when {
                        i == 5 -> SeeAllTile(row.id, row.title, actions, TvTileSize.miniW, TvTileSize.miniH)
                        card != null -> LandscapeTile(
                            card,
                            row.id,
                            actions,
                            if (i == 0 && firstTileRequester != null) Modifier.focusRequester(firstTileRequester) else Modifier,
                            width = TvTileSize.miniW,
                            height = TvTileSize.miniH,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Moods as chips. Choosing one filters the row under it in place (the page
 * does that through [TileActions.onMood]); choosing it again clears it.
 * Without a page to filter, a chip opens what it leads to.
 */
@Composable
internal fun MoodChips(row: Row, actions: TileActions, firstTileRequester: FocusRequester?, selectedId: String?) {
    var local by rememberSaveable(row.id) { mutableStateOf<String?>(null) }
    val selected = if (actions.onMood != null) selectedId else local
    LazyRow(
        Modifier
            .fillMaxWidth()
            .hygFocusRestorer(firstTileRequester ?: FocusRequester.Default)
            .focusGroup(),
        contentPadding = PaddingValues(start = safeStart(), end = LanternSpacing.tvSafeHorizontal, top = TileBleed, bottom = TileBleed),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(row.items, key = { _, card -> card.id }, contentType = { _, _ -> "mood" }) { index, card ->
            HygChip(
                text = card.title,
                selected = selected == card.id,
                onClick = {
                    val mood = actions.onMood
                    if (mood != null) {
                        mood(row, card.takeUnless { selected == card.id })
                    } else {
                        local = card.id
                        actions.onOpen(card, row.id)
                    }
                },
                modifier = (if (index == 0 && firstTileRequester != null) Modifier.focusRequester(firstTileRequester) else Modifier)
                    .onFocusChanged { if (it.isFocused) actions.onFocus(card, row.id) },
                previewKey = card.id,
            )
        }
    }
}

/** The genre to filter by for a mood or genre card: its catalog genre, else its name. */
fun moodGenre(card: Card): String = (card.action as? io.github.steffenbb.lanterntv.api.model.Action.OpenCatalog)?.genre ?: card.title

/** A row of genre tiles ("genres" rows on Film/Serier), the first usually "Alle film (N)". */
@Composable
internal fun GenreTiles(row: Row, actions: TileActions, firstTileRequester: FocusRequester?) {
    LazyRow(
        Modifier
            .fillMaxWidth()
            .hygFocusRestorer(firstTileRequester ?: FocusRequester.Default)
            .focusGroup(),
        contentPadding = PaddingValues(start = safeStart(), end = LanternSpacing.tvSafeHorizontal, top = TileBleed, bottom = TileBleed),
        horizontalArrangement = Arrangement.spacedBy(LanternSpacing.tvTileGap),
    ) {
        itemsIndexed(row.items, key = { _, card -> card.id }, contentType = { _, _ -> "genre" }) { index, card ->
            GenreTile(
                card,
                row.id,
                actions,
                if (index == 0 && firstTileRequester != null) Modifier.focusRequester(firstTileRequester) else Modifier,
            )
        }
    }
}

/**
 * A genre: a 16:9 backdrop of a popular title in it, darkened, with the
 * genre's name and count. "Alle film" (no genre) is drawn in the accent.
 */
@Composable
internal fun GenreTile(card: Card, rowId: String?, actions: TileActions, modifier: Modifier = Modifier) {
    val all = (card.action as? io.github.steffenbb.lanterntv.api.model.Action.OpenCatalog)?.let { it.genre == null } == true
    CardTile(card, rowId, actions, modifier.size(TvTileSize.genreW, TvTileSize.genreH)) {
        Box(Modifier.fillMaxSize().clip(TileShape)) {
            if (all) {
                Box(Modifier.fillMaxSize().background(LanternColors.accentGradient))
            } else {
                val tint = LanternColors.ambient(card.artwork.color)
                Box(Modifier.fillMaxSize().background(tint))
                HygArtwork(card.artwork.backdrop ?: card.artwork.still, card.artwork.thumbHash, null, Modifier.fillMaxSize(), width = TvTileSize.genreW, height = TvTileSize.genreH, showTitleFallback = false, transparent = true)
                Box(Modifier.fillMaxSize().background(GenreScrim))
            }
            Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 12.dp, vertical = 10.dp)) {
                HygText(
                    card.title,
                    TvType.meta.copy(fontWeight = FontWeight.SemiBold),
                    if (all) LanternColors.onAccent else LanternColors.text,
                    maxLines = 2,
                )
                card.meta.firstOrNull()?.let {
                    HygText(it, TvType.label, if (all) LanternColors.onAccent.copy(alpha = 0.75f) else LanternColors.textMuted)
                }
            }
        }
    }
}

private val GenreScrim = Brush.verticalGradient(
    0f to LanternColors.background.copy(alpha = 0.15f),
    1f to LanternColors.background.copy(alpha = 0.85f),
)
