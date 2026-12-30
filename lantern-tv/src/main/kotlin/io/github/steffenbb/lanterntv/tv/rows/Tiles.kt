package io.github.steffenbb.lanterntv.tv.rows

import io.github.steffenbb.lanterntv.tv.calm.LocalLanternMotion
import io.github.steffenbb.lanterntv.core.design.LanternMotion
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.core.R
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.format.LanternFormat
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.tv.design.HygArtwork
import io.github.steffenbb.lanterntv.tv.design.HygIcon
import io.github.steffenbb.lanterntv.tv.design.HygText
import io.github.steffenbb.lanterntv.tv.design.PillShape
import io.github.steffenbb.lanterntv.tv.design.TileShape
import io.github.steffenbb.lanterntv.tv.design.TvType
import io.github.steffenbb.lanterntv.tv.design.hygFocusFrame
import io.github.steffenbb.lanterntv.tv.design.hygPressable
import io.github.steffenbb.lanterntv.tv.design.rememberFocusState

/**
 * TV tile sizes (dp on the 960 × 540 layout), chosen so each style shows the
 * number of tiles design.md asks for: the rows' tiles run from the rail's
 * edge plus the safe area (96 dp) to the screen's edge, 864 dp, and a tile
 * plus its gap is 864 / visible.
 */
object TvTileSize {
    /** Width a row's tiles share (960 − 48 rail − 48 safe area). */
    val rowWidth = 864.dp

    /** POSTER, BECAUSE, FRIENDS: 7.5 visible. */
    val posterW = 100.dp
    val posterH = 150.dp

    /** LANDSCAPE, COMING, TRAILERS: 5.5 visible. */
    val landscapeW = 142.dp
    val landscapeH = 80.dp

    /** CONTINUE: 4.5 visible. */
    val continueW = 176.dp
    val continueH = 99.dp

    /** TOP10: 5 visible; the numeral (0.8 × the poster's height) shows 55 dp beside it. */
    val top10W = 110.dp
    val top10H = 165.dp
    val top10Numeral = 55.dp

    /** The old 21:9 spotlight card; too tall for a row under the detail area, kept for reference sizes. */
    val spotlightW = 760.dp
    val spotlightH = 326.dp

    /**
     * SPOTLIGHT and HERO rows on a page: 16:9 feature tiles, 2.7 visible. A row
     * must fit between the focused-row line (55 % down) and the screen's foot,
     * so no tile in a row is taller than [maxRowTile].
     */
    val featureW = 300.dp
    val featureH = 169.dp

    /** COLLECTION: the series' lead tile beside its posters (as tall as a poster). */
    val collectionLeadW = 267.dp

    /** The tallest tile a page row may have (540 dp screen, row top at 55 %, title above). */
    val maxRowTile = 170.dp

    /** PEOPLE: 7 visible. */
    val person = 107.dp
    val avatar = 28.dp
    val seedW = 36.dp
    val seedH = 54.dp

    /** GRID's mini tiles (2 × 3). */
    val miniW = 176.dp
    val miniH = 99.dp

    /** LOGO ("Netværk og studier"): light 16:9 logo cards, 4.5 visible, label under. */
    val logoW = 176.dp
    val logoH = 99.dp

    /** Genre tiles on Film/Serier: 16:9, 4.5 visible. */
    val genreW = 176.dp
    val genreH = 99.dp

    /** Episodes on the title page (16:9, 3.5 visible). */
    val episodeW = 230.dp
    val episodeH = 129.dp

    /** How many tiles of [width] (plus [gap]) fit in [rowWidth]: the design's "visible" count. */
    fun visible(width: androidx.compose.ui.unit.Dp, gap: androidx.compose.ui.unit.Dp = 16.dp): Float = rowWidth / (width + gap)
}

/**
 * The shared shell of every card tile: focus frame, the remote's keys,
 * description, and the focus report that drives the detail area.
 */
@Composable
internal fun CardTile(
    card: Card,
    rowId: String?,
    actions: TileActions,
    modifier: Modifier = Modifier,
    corner: Dp = LanternSpacing.tileCorner,
    /** False for a tile that fills the screen: no ring or scale around it. */
    frame: Boolean = true,
    content: @Composable (focused: Boolean) -> Unit,
) {
    val flag = rememberFocusState(card.id)
    val play = playIntentFor(card)
    Box(
        modifier
            .hygFocusFrame(flag.focused && frame, corner = corner)
            .onFocusChanged { if (it.isFocused) actions.onFocus(card, rowId) }
            .hygPressable(
                flag = flag,
                label = tileDescription(card),
                onClick = { actions.onOpen(card, rowId) },
                onLongClick = actions.onLongPress?.let { long -> { long(card, rowId) } },
                onPlay = play?.let { intent -> { actions.onPlay(intent, card, rowId) } },
            ),
    ) {
        content(flag.focused)
    }
}

@Composable
internal fun PosterTile(
    card: Card,
    rowId: String?,
    actions: TileActions,
    modifier: Modifier = Modifier,
    width: Dp = TvTileSize.posterW,
    height: Dp = TvTileSize.posterH,
    showMatch: Boolean = true,
    overlay: @Composable (() -> Unit)? = null,
) {
    CardTile(card, rowId, actions, modifier.size(width, height)) {
        Box(Modifier.fillMaxSize().clip(TileShape)) {
            HygArtwork(card.artwork.poster, card.artwork.thumbHash, card.title, Modifier.fillMaxSize(), width = width)
            Badges(card.badges, Modifier.align(Alignment.TopStart).padding(6.dp), newEpisodes = card.newEpisodes)
            card.match?.takeIf { showMatch }?.let { MatchPill(it, Modifier.align(Alignment.BottomStart).padding(6.dp)) }
            card.progress?.let { ProgressBar(it, Modifier.align(Alignment.BottomCenter)) }
            overlay?.invoke()
        }
    }
}

@Composable
internal fun LandscapeTile(
    card: Card,
    rowId: String?,
    actions: TileActions,
    modifier: Modifier = Modifier,
    width: Dp = TvTileSize.landscapeW,
    height: Dp = TvTileSize.landscapeH,
    showTitle: Boolean = true,
    overlay: @Composable (androidx.compose.foundation.layout.BoxScope.(focused: Boolean) -> Unit)? = null,
) {
    CardTile(card, rowId, actions, modifier.size(width, height)) { focused ->
        Box(Modifier.fillMaxSize().clip(TileShape)) {
            HygArtwork(
                card.artwork.still ?: card.artwork.backdrop,
                card.artwork.thumbHash,
                if (showTitle) null else card.title,
                Modifier.fillMaxSize(),
                width = width,
                height = height,
            )
            if (showTitle) {
                Box(Modifier.fillMaxSize().background(BottomShade))
                HygText(
                    card.title,
                    TvType.label.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 10.dp, vertical = 8.dp),
                    maxLines = 2,
                )
            }
            // Tiles with their own corner chips (dates, request states) leave the badges out.
            if (overlay == null) Badges(card.badges, Modifier.align(Alignment.TopStart).padding(6.dp), newEpisodes = card.newEpisodes)
            card.progress?.let { ProgressBar(it, Modifier.align(Alignment.BottomCenter)) }
            overlay?.invoke(this, focused)
        }
    }
}

/** Continue watching: still, a 4 dp accent progress bar, then "S2:E5 · 12 min tilbage". */
@Composable
internal fun ContinueTile(card: Card, rowId: String?, actions: TileActions, modifier: Modifier = Modifier) {
    Column(modifier.width(TvTileSize.continueW), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CardTile(card, rowId, actions, Modifier.size(TvTileSize.continueW, TvTileSize.continueH)) { focused ->
            Box(Modifier.fillMaxSize().clip(TileShape)) {
                HygArtwork(
                    card.artwork.still ?: card.artwork.backdrop,
                    card.artwork.thumbHash,
                    card.title,
                    Modifier.fillMaxSize(),
                    width = TvTileSize.continueW,
                    height = TvTileSize.continueH,
                )
                // The play mark only on the focused tile: a row of them reads as noise.
                if (focused) Box(
                    Modifier
                        .align(Alignment.Center)
                        .size(44.dp)
                        .background(LanternColors.background.copy(alpha = 0.55f), CircleShape)
                        .border(1.5.dp, LanternColors.text.copy(alpha = 0.8f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) { HygIcon(Icons.Rounded.PlayArrow, LanternColors.text, size = 26.dp) }
                ProgressBar(card.progress ?: 0f, Modifier.align(Alignment.BottomCenter))
            }
        }
        Column(Modifier.padding(horizontal = 2.dp)) {
            HygText(card.title, TvType.meta.copy(fontWeight = FontWeight.SemiBold))
            // "S2:E5 · Over stregen · 12 min tilbage": which episode, not only its number.
            val line = io.github.steffenbb.lanterntv.core.format.CardFacts.continueLine(card)
            if (line.isNotEmpty()) HygText(line, TvType.label, LanternColors.textMuted)
        }
    }
}

/** Top 10: the numeral, 0.8 × the tile's height, outlined in `text` and filled with accent at 20 %, left of the poster. */
@Composable
internal fun Top10Tile(rank: Int, card: Card, rowId: String?, actions: TileActions, modifier: Modifier = Modifier) {
    val numeralWidth = if (rank >= 10) TvTileSize.top10Numeral + 22.dp else TvTileSize.top10Numeral
    Box(modifier.size(numeralWidth + TvTileSize.top10W, TvTileSize.top10H)) {
        Top10Numeral(rank, Modifier.align(Alignment.BottomStart).size(numeralWidth + TvTileSize.top10W, TvTileSize.top10H))
        PosterTile(
            card,
            rowId,
            actions,
            Modifier.align(Alignment.CenterEnd),
            width = TvTileSize.top10W,
            height = TvTileSize.top10H,
        )
    }
}

/**
 * The numeral, drawn as an outline by stamping the glyph around a 1.5 dp
 * circle (overlapping font contours would show inside a stroked path),
 * then filled with the background and accent at 20 %.
 */
@Composable
internal fun Top10Numeral(rank: Int, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer(cacheSize = 10)
    Spacer(
        modifier.drawWithCache {
            // Measured once per size, not on every frame the row redraws (scrolling, focus scale).
            val layout = measurer.measure(rank.toString(), Top10Style)
            // Sit the digits' baseline on the tile's bottom edge.
            val top = size.height - layout.firstBaseline + 2.dp.toPx()
            val ring = 1.6.dp.toPx()
            val stamps = (0 until 16).map { i ->
                val a = i * (Math.PI * 2 / 16)
                Offset((ring * kotlin.math.cos(a)).toFloat(), top + (ring * kotlin.math.sin(a)).toFloat())
            }
            onDrawBehind {
                // A light outline, then a dark fill: reads on any poster and never competes with it.
                stamps.forEach { drawText(layout, color = LanternColors.text.copy(alpha = 0.92f), topLeft = it) }
                drawText(layout, color = LanternColors.background, topLeft = Offset(0f, top))
                drawText(layout, color = LanternColors.surface.copy(alpha = 0.6f), topLeft = Offset(0f, top))
            }
        },
    )
}

private val Top10Style = TvType.top10.copy(fontSize = TvType.top10.fontSize * 1.8f, lineHeight = TvType.top10.fontSize * 1.8f, letterSpacing = (-8).sp)

/** A round photo with the name under it. */
@Composable
internal fun PersonTile(card: Card, rowId: String?, actions: TileActions, modifier: Modifier = Modifier, size: Dp = TvTileSize.person) {
    Column(modifier.width(size + 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        CardTile(card, rowId, actions, Modifier.size(size), corner = size / 2) {
            Box(Modifier.fillMaxSize().clip(CircleShape).background(LanternColors.surface2), contentAlignment = Alignment.Center) {
                if (card.artwork.poster == null && card.artwork.thumbHash == null) {
                    HygText(initials(card.title), TvType.headline, LanternColors.textMuted)
                } else {
                    HygArtwork(card.artwork.poster, card.artwork.thumbHash, null, Modifier.fillMaxSize(), width = size)
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            HygText(card.title, TvType.label.copy(fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center), maxLines = 2)
            card.meta.firstOrNull()?.let {
                HygText(it, TvType.label.copy(textAlign = TextAlign.Center), LanternColors.textMuted)
            }
        }
    }
}

/** A poster with who watched it: up to three overlapping avatars and the friends' rating. */
@Composable
internal fun FriendsTile(card: Card, rowId: String?, actions: TileActions, modifier: Modifier = Modifier) {
    Column(modifier.width(TvTileSize.posterW), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PosterTile(card, rowId, actions, showMatch = false, overlay = {
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(56.dp).background(BottomShade))
                Row(Modifier.align(Alignment.BottomStart).padding(6.dp)) {
                    card.friends.take(3).forEachIndexed { i, friend ->
                        Avatar(friend.name, friend.avatar, Modifier.offset(x = (-10 * i).dp))
                    }
                }
                val rating = card.rating?.friends ?: card.friends.mapNotNull { it.rating }.takeIf { it.isNotEmpty() }?.average()?.toFloat()
                rating?.let {
                    Row(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .background(LanternColors.background.copy(alpha = 0.8f), PillShape)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HygIcon(Icons.Rounded.Star, LanternColors.accent, size = 14.dp)
                        HygText(io.github.steffenbb.lanterntv.core.format.LanternFormat.score(it) ?: "", TvType.label.copy(fontWeight = FontWeight.SemiBold))
                    }
                }
            }
        })
        val names = card.friends.take(2).joinToString(", ") { it.name.substringBefore(' ') }
        if (names.isNotEmpty()) {
            HygText(
                // A friend's recommendation says who recommends it, not who has seen it
                card.recommendation?.let { stringResource(io.github.steffenbb.lanterntv.core.R.string.hyg_so_recommended_by, it.from.name.substringBefore(' ')) }
                    ?: stringResource(io.github.steffenbb.lanterntv.tv.R.string.hyg_tv_friends_seen, names),
                TvType.label,
                LanternColors.textMuted,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun Avatar(name: String, url: String?, modifier: Modifier = Modifier, size: Dp = TvTileSize.avatar) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(avatarColor(name))
            .border(2.dp, LanternColors.background, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (url != null) {
            HygArtwork(url, null, null, Modifier.fillMaxSize(), width = size)
        } else {
            HygText(initials(name).take(1), TvType.label.copy(fontWeight = FontWeight.SemiBold, fontSize = TvType.label.fontSize * (size.value / 28f)), LanternColors.text)
        }
    }
}

/**
 * Coming soon: 16:9 with a date chip ("I morgen", "Fre 3. jan") and a
 * countdown ("om 3 dage") from [Card.date]; "S4:E2" and the rest of the
 * meta under the title. Without a date (older servers): the chip is
 * `meta[0]` and the line `meta[1]` or the callout.
 */
@Composable
internal fun ComingTile(card: Card, rowId: String?, actions: TileActions, modifier: Modifier = Modifier) {
    val lang = tvLanguage()
    val today = LocalHygToday.current()
    val date = NewPageTiles.date(card)
    val chip = date?.let { LanternFormat.dayLabel(it, today, lang) } ?: card.meta.firstOrNull()
    val line = if (date != null) {
        NewPageTiles.line(card, LanternFormat.countdown(date, today, lang)?.takeIf { LanternFormat.daysUntil(date, today) > 1 })
    } else {
        card.meta.getOrNull(1) ?: card.callout
    }
    Column(modifier.width(TvTileSize.landscapeW), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LandscapeTile(card, rowId, actions, showTitle = false, overlay = { _ ->
            chip?.let { TileChip(it, LanternColors.accent, Modifier.align(Alignment.TopStart)) }
        })
        Column(Modifier.padding(horizontal = 2.dp)) {
            HygText(card.title, TvType.meta.copy(fontWeight = FontWeight.SemiBold))
            line?.takeIf { it.isNotEmpty() }?.let { HygText(it, TvType.label, LanternColors.textMuted) }
        }
    }
}

/** A small pill over a tile's art: a date, a request's state. */
@Composable
internal fun TileChip(text: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier, compact: Boolean = false) {
    Box(
        modifier
            .padding(if (compact) 5.dp else 8.dp)
            .background(LanternColors.background.copy(alpha = 0.82f), PillShape)
            .padding(horizontal = if (compact) 7.dp else 10.dp, vertical = 3.dp),
    ) { HygText(text, TvType.label.copy(fontWeight = FontWeight.SemiBold), color, maxLines = 1) }
}

/**
 * A dated landscape card on "Nyt og kommende" (new episodes, new seasons,
 * new for you, released): the day as a chip ("I går", "Ons 23. dec"), the
 * title, then "S4:E2" and the rest of the meta under it.
 */
@Composable
internal fun DatedLandscapeTile(card: Card, rowId: String?, actions: TileActions, modifier: Modifier = Modifier) {
    val lang = tvLanguage()
    val today = LocalHygToday.current()
    val date = NewPageTiles.date(card)
    Column(modifier.width(TvTileSize.landscapeW), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LandscapeTile(card, rowId, actions, showTitle = false, overlay = { _ ->
            date?.let { TileChip(LanternFormat.dayLabel(it, today, lang), LanternColors.text, Modifier.align(Alignment.TopStart)) }
        })
        Column(Modifier.padding(horizontal = 2.dp)) {
            HygText(card.title, TvType.meta.copy(fontWeight = FontWeight.SemiBold))
            NewPageTiles.line(card, null).takeIf { it.isNotEmpty() }?.let { HygText(it, TvType.label, LanternColors.textMuted) }
        }
    }
}

/**
 * A request ("Dine ønsker"): the poster with its state as a chip ("Venter";
 * "Klar" in green), the title and when it was asked for under it.
 */
@Composable
internal fun RequestTile(card: Card, rowId: String?, actions: TileActions, modifier: Modifier = Modifier) {
    val lang = tvLanguage()
    val today = LocalHygToday.current()
    val date = NewPageTiles.date(card)
    Column(modifier.width(TvTileSize.posterW), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // The state chip takes the badges' corner.
        PosterTile(card.copy(badges = emptyList()), rowId, actions, showMatch = false, overlay = {
            // "Nyt og kommende" sends the request's state as the callout; search marks a requested title with a badge.
            (card.callout ?: card.badges.firstOrNull())?.let { state ->
                Box(Modifier.fillMaxSize()) {
                    TileChip(
                        state,
                        if (NewPageTiles.requestReady(state)) LanternColors.success else LanternColors.accent,
                        Modifier.align(Alignment.TopStart),
                        compact = true,
                    )
                }
            }
        })
        Column(Modifier.padding(horizontal = 2.dp)) {
            HygText(card.title, TvType.label.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
            date?.let { LanternFormat.ago(it, today, lang) ?: LanternFormat.shortDate(it, lang) }?.let {
                HygText(it, TvType.label, LanternColors.textMuted, maxLines = 1)
            }
        }
    }
}

/** What the "Nyt og kommende" tiles read off a card. */
object NewPageTiles {
    /** The row of requests on page "new". */
    const val REQUESTS_KIND = "requests"

    /** The card's day from [Card.date] (ISO 8601) in the device's zone. */
    fun date(card: Card, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): java.time.LocalDate? =
        LanternFormat.parseDate(card.date, zone)

    private val episodeCode = Regex("""^S\d+:E\d+$""")

    /**
     * "S4:E2 · om 3 dage · Afsnittets titel": the card's meta with [extra]
     * (a countdown) right after the episode's number, else first, so a long
     * episode title never hides it.
     */
    fun line(card: Card, extra: String?): String {
        val meta = card.meta
        val parts = when {
            extra == null -> meta
            meta.firstOrNull()?.let { episodeCode.matches(it) } == true -> listOf(meta.first(), extra) + meta.drop(1)
            else -> listOf(extra) + meta
        }
        return parts.distinct().joinToString(" · ")
    }

    /** A request's state is "ready" ("Klar", "Ready", "Tilgængelig"); anything else is still waiting. */
    fun requestReady(state: String?): Boolean {
        val text = state?.trim()?.lowercase() ?: return false
        return text == "klar" || text == "ready" || text.startsWith("tilgængelig") || text.startsWith("available")
    }
}

/** Today, for date chips; snapshot tests fix it. */
val LocalHygToday = androidx.compose.runtime.staticCompositionLocalOf<() -> java.time.LocalDate> { { java.time.LocalDate.now() } }

/** The app's language ("da", "en") for app-made dates. */
@Composable
internal fun tvLanguage(): String = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]?.language ?: "da"

/**
 * Trailers: 16:9 with a play mark and a "Trailer" chip. The focused trailer
 * previews (muted) in the detail-area backdrop, not inside the tile: one
 * player on screen, and no tile taller than 170 dp.
 */
@Composable
internal fun TrailerTile(card: Card, rowId: String?, actions: TileActions, modifier: Modifier = Modifier) {
    LandscapeTile(card, rowId, actions, modifier, overlay = { _ ->
        Row(
            Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
                .background(LanternColors.background.copy(alpha = 0.78f), PillShape)
                .padding(start = 6.dp, end = 10.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            HygIcon(Icons.Rounded.PlayArrow, LanternColors.accent, size = 16.dp)
            HygText(stringResource(R.string.hyg_trailer), TvType.label.copy(fontWeight = FontWeight.SemiBold))
        }
    })
}

/** "Se alle" at a row's end, the size of the row's tiles. */
@Composable
internal fun SeeAllTile(rowId: String, title: String, actions: TileActions, width: Dp, height: Dp, modifier: Modifier = Modifier) {
    val flag = rememberFocusState("seeall:$rowId")
    val label = stringResource(R.string.hyg_see_all)
    Box(
        modifier
            .size(width, height)
            .hygFocusFrame(flag.focused)
            .hygPressable(flag, "$label: $title", onClick = { actions.onSeeAll(rowId) })
            .clip(TileShape)
            .background(if (flag.focused) LanternColors.surface2 else LanternColors.surface)
            .border(1.dp, LanternColors.outline, TileShape),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.size(44.dp).background(if (flag.focused) LanternColors.accent else LanternColors.surface2, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                HygIcon(Icons.AutoMirrored.Rounded.ArrowForward, if (flag.focused) LanternColors.onAccent else LanternColors.text, size = 22.dp)
            }
            HygText(label, TvType.label.copy(fontWeight = FontWeight.SemiBold))
        }
    }
}

@Composable
internal fun Badges(badges: List<String>, modifier: Modifier = Modifier, newEpisodes: Int? = null) {
    // Codes ("4k", "watched", "last_chance") get labels; layout-only codes are not drawn.
    // "3 nye afsnit" (from the card's count) comes first and takes one of the two places.
    val fresh = io.github.steffenbb.lanterntv.core.format.CardFacts.newEpisodes(newEpisodes, tvLanguage())
    val shown = io.github.steffenbb.lanterntv.core.ui.BadgeLabels.shown(
        if (fresh != null) badges.filterNot { it.equals("new_episode", ignoreCase = true) } else badges,
        max = if (fresh != null) 1 else 2,
    )
    if (shown.isEmpty() && fresh == null) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        fresh?.let {
            Box(
                Modifier
                    .background(LanternColors.accent, RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            ) { HygText(it, TvType.label.copy(fontWeight = FontWeight.SemiBold), LanternColors.onAccent, maxLines = 1) }
        }
        shown.forEach { badge ->
            val text = badge.res?.let { stringResource(it) } ?: badge.text.orEmpty()
            Box(
                Modifier
                    .background(if (badge.accent) LanternColors.accent else LanternColors.background.copy(alpha = 0.8f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            ) { HygText(text, TvType.label.copy(fontWeight = FontWeight.SemiBold), if (badge.accent) LanternColors.onAccent else LanternColors.text) }
        }
    }
}

@Composable
internal fun MatchPill(match: Int, modifier: Modifier = Modifier) {
    Box(
        modifier
            .background(LanternColors.background.copy(alpha = 0.8f), PillShape)
            .padding(horizontal = 7.dp, vertical = 1.dp),
    ) {
        HygText(
            "$match %",
            TvType.label.copy(fontWeight = FontWeight.SemiBold),
            LanternColors.match(match),
        )
    }
}

@Composable
internal fun ProgressBar(progress: Float, modifier: Modifier = Modifier) {
    val target = progress.coerceIn(0f, 1f)
    // Fills from empty when it first shows (not in Calm mode, on low-RAM TVs or in snapshots).
    val animate = LocalLanternMotion.current.entrance && !androidx.compose.ui.platform.LocalInspectionMode.current
    val fill = remember { androidx.compose.animation.core.Animatable(if (animate) 0f else target) }
    LaunchedEffect(target, animate) {
        if (animate) fill.animateTo(target, tween(700, delayMillis = 120, easing = LanternMotion.emphasizedDecelerate)) else fill.snapTo(target)
    }
    // The fill is read while drawing, so the bar's animation redraws it without recomposing the tile.
    Spacer(
        modifier
            .fillMaxWidth()
            .height(LanternSpacing.progressHeight)
            .background(LanternColors.text.copy(alpha = 0.22f))
            .drawBehind { drawRect(LanternColors.accent, size = size.copy(width = size.width * fill.value)) },
    )
}

internal val BottomShade = Brush.verticalGradient(
    0.35f to Color.Transparent,
    1f to LanternColors.background.copy(alpha = 0.88f),
)

internal fun initials(name: String): String =
    name.split(' ', '-').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }

private val AvatarPalette = listOf(
    Color(0xFF6B4E7E), Color(0xFF8A5A44), Color(0xFF3F6B5E), Color(0xFF5A5F8F), Color(0xFF8C4A5E), Color(0xFF6E6A3E),
)

internal fun avatarColor(name: String): Color = AvatarPalette[(name.hashCode() and 0x7fffffff) % AvatarPalette.size]

