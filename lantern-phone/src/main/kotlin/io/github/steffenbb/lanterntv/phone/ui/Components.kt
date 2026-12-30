package io.github.steffenbb.lanterntv.phone.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.core.R as CoreR
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.ui.LanternLabels
import io.github.steffenbb.lanterntv.phone.R
import org.siloserver.silo.common.ui.components.ThumbhashImage

internal val TileShape = RoundedCornerShape(LanternSpacing.tileCorner)
internal val SheetShape = RoundedCornerShape(topStart = LanternSpacing.sheetCorner, topEnd = LanternSpacing.sheetCorner)
internal val Gutter = LanternSpacing.phoneGutter

/**
 * Artwork with its ThumbHash while it loads. Without image and ThumbHash, a
 * flat `surface` tile with [title] in `label` style (design.md, "Images").
 */
@Composable
fun HygImage(
    url: String?,
    thumbHash: String?,
    title: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    transparent: Boolean = false,
    showTitleWhenMissing: Boolean = true,
) {
    // No fade in calm mode, nor in previews (they draw a single frame).
    val instant = LocalCalmMode.current || androidx.compose.ui.platform.LocalInspectionMode.current
    if (url.isNullOrBlank() && thumbHash.isNullOrBlank()) {
        if (transparent) return
        Box(modifier.background(LanternColors.surface), contentAlignment = Alignment.Center) {
            if (showTitleWhenMissing && !title.isNullOrBlank()) {
                Text(
                    title,
                    // Breaks between words, at Danish syllables with a hyphen when it must, never mid-letter.
                    style = Type.label.copy(
                        color = LanternColors.textMuted,
                        textAlign = TextAlign.Center,
                        hyphens = androidx.compose.ui.text.style.Hyphens.Auto,
                        lineBreak = androidx.compose.ui.text.style.LineBreak.Heading,
                        localeList = androidx.compose.ui.text.intl.LocaleList.current,
                    ),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(LanternSpacing.s),
                )
            }
        }
        return
    }
    ThumbhashImage(
        url = url,
        thumbhash = thumbHash,
        contentDescription = null,
        modifier = modifier,
        contentScale = contentScale,
        alignment = alignment,
        transparent = transparent,
        crossfadeMillis = if (instant) 0 else 250,
    )
}

/** Tap, and long-press with a haptic tick (the feedback sheet). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.tileClicks(
    label: String,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null,
): Modifier {
    val haptics = LocalHapticFeedback.current
    val interactions = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val calm = LocalCalmMode.current
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed && !calm) 0.97f else 1f,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.75f, stiffness = 500f),
        label = "tilePressScale",
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .semantics { contentDescription = label }
        .combinedClickable(
            interactionSource = interactions,
            indication = androidx.compose.foundation.LocalIndication.current,
            role = Role.Button,
            onClick = onClick,
            onLongClick = onLongPress?.let { long ->
                {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    long()
                }
            },
        )
}

/** What TalkBack reads for a card: title, year, progress. */
@Composable
fun cardLabel(card: Card): String = buildString {
    append(card.title)
    card.year?.let { append(", ").append(it) }
    card.meta.take(2).forEach { append(", ").append(it) }
}

@Composable
fun Badge(text: String, modifier: Modifier = Modifier, accent: Boolean = false) {
    Text(
        text,
        style = Type.label.copy(fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold, color = if (accent) LanternColors.onAccent else LanternColors.text),
        maxLines = 1,
        modifier = modifier
            .background(if (accent) LanternColors.accent else LanternColors.background.copy(alpha = 0.78f), RoundedCornerShape(4.dp))
            .padding(horizontal = 5.dp, vertical = 2.dp),
    )
}

/**
 * A card's badges as labels ([io.github.steffenbb.lanterntv.core.ui.BadgeLabels]): "Sidste
 * chance" and "Nyt afsnit" in accent first, then "4K", "Set" …; codes that
 * only steer layout are left out.
 */
@Composable
fun CardBadges(badges: List<String>, modifier: Modifier = Modifier, max: Int = 2, newEpisodes: Int? = null) {
    // "3 nye afsnit" from the card's own count comes first and takes one of the places.
    val fresh = io.github.steffenbb.lanterntv.core.format.CardFacts.newEpisodes(newEpisodes, androidx.compose.ui.platform.LocalConfiguration.current.locales[0]?.language ?: "da")
    val shown = io.github.steffenbb.lanterntv.core.ui.BadgeLabels.shown(
        if (fresh != null) badges.filterNot { it.equals("new_episode", ignoreCase = true) } else badges,
        if (fresh != null) (max - 1).coerceAtLeast(0) else max,
    )
    if (shown.isEmpty() && fresh == null) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        fresh?.let { Badge(it, accent = true) }
        shown.forEach { badge -> Badge(badge.res?.let { stringResource(it) } ?: badge.text.orEmpty(), accent = badge.accent) }
    }
}

/** "92 %" in `success` from 85 %, `text` below. Shown from 70 %. */
@Composable
fun MatchBadge(match: Int, modifier: Modifier = Modifier) {
    Text(
        stringResource(CoreR.string.hyg_match, match),
        style = Type.label.copy(fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold, color = io.github.steffenbb.lanterntv.core.design.LanternColors.match(match)),
        maxLines = 1,
        modifier = modifier
            .background(LanternColors.background.copy(alpha = 0.78f), RoundedCornerShape(4.dp))
            .padding(horizontal = 5.dp, vertical = 2.dp),
    )
}

/** 4 dp progress in `accent` on a faint track; it fills from empty when it first shows (not in calm mode). */
@Composable
fun ProgressLine(progress: Float, modifier: Modifier = Modifier) {
    val target = progress.coerceIn(0.02f, 1f)
    val animate = !LocalCalmMode.current && !androidx.compose.ui.platform.LocalInspectionMode.current
    val fill = remember { androidx.compose.animation.core.Animatable(if (animate) 0.02f else target) }
    androidx.compose.runtime.LaunchedEffect(target, animate) {
        if (animate) {
            fill.animateTo(target, androidx.compose.animation.core.tween(700, delayMillis = 120, easing = io.github.steffenbb.lanterntv.core.design.LanternMotion.emphasizedDecelerate))
        } else {
            fill.snapTo(target)
        }
    }
    Box(
        modifier
            .fillMaxWidth()
            .height(LanternSpacing.progressHeight)
            .background(LanternColors.text.copy(alpha = 0.22f)),
    ) {
        Box(
            Modifier
                .fillMaxWidth(fill.value)
                .height(LanternSpacing.progressHeight)
                .background(LanternColors.accent),
        )
    }
}

/** A bottom scrim so text over artwork stays readable (≥ 4.5:1). */
fun Modifier.bottomScrim(strength: Float = 0.92f, from: Float = 0.35f): Modifier = background(
    Brush.verticalGradient(
        from to Color.Transparent,
        1f to LanternColors.scrim.copy(alpha = strength),
    ),
)

/**
 * A row's header: the reason as title, the subtitle under it, the seed's
 * poster for BECAUSE rows. Tapping it opens "Se alle" when [onOpen] is set.
 */
@Composable
fun RowHeader(
    title: String,
    subtitle: String?,
    onOpen: (() -> Unit)?,
    modifier: Modifier = Modifier,
    seed: Card? = null,
    /** "Se alle" written before the chevron. */
    seeAllText: Boolean = false,
) {
    val seeAll = stringResource(R.string.hyg_ph_see_all_row, title)
    Row(
        modifier
            .fillMaxWidth()
            .then(
                if (onOpen != null) {
                    Modifier
                        .semantics { contentDescription = seeAll }
                        .combinedClickable(role = Role.Button, onClick = onOpen)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = Gutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (seed != null) {
            HygImage(
                seed.artwork.poster,
                seed.artwork.thumbHash,
                null,
                Modifier
                    .size(24.dp, 36.dp)
                    .clip(RoundedCornerShape(4.dp)),
            )
            Spacer(Modifier.width(LanternSpacing.s + 2.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.rowTitle, color = LanternColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = Type.meta, color = LanternColors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (onOpen != null && seeAllText) {
            Text(
                stringResource(io.github.steffenbb.lanterntv.core.R.string.hyg_see_all),
                style = Type.label.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                color = LanternColors.textMuted,
                maxLines = 1,
            )
        }
        if (onOpen != null) {
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = LanternColors.textMuted,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

/** The "Se alle" tile at the end of a row, the size of the row's tiles. */
@Composable
fun SeeAllTile(width: Dp, height: Dp, onClick: () -> Unit, modifier: Modifier = Modifier, shape: Shape = TileShape) {
    val label = stringResource(CoreR.string.hyg_see_all)
    Column(
        modifier
            .size(width, height)
            .clip(shape)
            .background(LanternColors.surface2)
            .border(1.dp, LanternColors.outline, shape)
            .tileClicks(label, onClick),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(40.dp)
                .background(LanternColors.accent.copy(alpha = 0.16f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = LanternColors.accent, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(LanternSpacing.s))
        Text(label, style = Type.label, color = LanternColors.text)
    }
}

/** A `surface2` placeholder tile with a gentle warm pulse shimmer (flat in calm mode). */
@Composable
fun Skeleton(modifier: Modifier, shape: Shape = TileShape) {
    val calm = LocalCalmMode.current
    if (calm) {
        Box(modifier.background(LanternColors.surface2, shape))
    } else {
        val transition = rememberInfiniteTransition(label = "skeleton")
        val alpha by transition.animateFloat(
            initialValue = 0.55f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "skeletonAlpha",
        )
        Box(
            modifier
                .graphicsLayer { this.alpha = alpha }
                .background(LanternColors.surface2, shape),
        )
    }
}

/** A calm one-line error with "Prøv igen". Never a blank screen. */
@Composable
fun ErrorState(failure: ApiFailure?, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.padding(LanternSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Rounded.CloudOff, null, tint = LanternColors.textFaint, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(LanternSpacing.m))
        Text(
            stringResource(failure?.let(LanternLabels::failure) ?: CoreR.string.hyg_error_generic),
            style = Type.body,
            color = LanternColors.textMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(LanternSpacing.l))
        SecondaryButton(stringResource(CoreR.string.hyg_retry), onClick = onRetry)
    }
}

/** The primary Play button: accent gradient, fully rounded. */
@Composable
fun PrimaryButton(
    text: String,
    icon: ImageVector?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 44.dp,
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier
            .heightIn(min = height)
            .clip(shape)
            .background(if (enabled) LanternColors.accentGradient else Brush.linearGradient(listOf(LanternColors.surface2, LanternColors.surface2)))
            .combinedClickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tint = if (enabled) LanternColors.onAccent else LanternColors.textFaint
        if (icon != null) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = Type.label.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), color = tint, maxLines = 1)
    }
}

/** A secondary pill button in `surface2`. */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    height: Dp = 44.dp,
    container: Color = LanternColors.surface2,
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier
            .heightIn(min = height)
            .clip(shape)
            .background(container)
            .combinedClickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = LanternColors.text, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = Type.label.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), color = LanternColors.text, maxLines = 1)
    }
}

/** An icon over a short label, for the title page's action row. */
@Composable
fun ActionIcon(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = if (active) LanternColors.accent else LanternColors.text, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            style = Type.label.copy(fontSize = 11.sp, lineHeight = 14.sp),
            color = if (active) LanternColors.accent else LanternColors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * A fully rounded chip. [selected] fills it (accent gradient when [accentWhenSelected],
 * else `text`); a [count] sits after the label.
 */
@Composable
fun HygChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    accentWhenSelected: Boolean = false,
    leading: ImageVector? = null,
    trailing: ImageVector? = null,
    count: Int? = null,
    contentDescription: String? = null,
) {
    val shape = RoundedCornerShape(50)
    val fg by androidx.compose.animation.animateColorAsState(
        targetValue = if (selected) LanternColors.onAccent else LanternColors.text,
        label = "chipFg",
    )
    val bg by androidx.compose.animation.animateColorAsState(
        targetValue = if (selected) LanternColors.text else LanternColors.surface2,
        label = "chipBg",
    )
    Row(
        modifier
            .height(34.dp)
            .clip(shape)
            .then(
                when {
                    selected && accentWhenSelected -> Modifier.background(LanternColors.accentGradient)
                    selected -> Modifier.background(bg)
                    else -> Modifier
                        .background(bg)
                        .border(1.dp, LanternColors.outline, shape)
                },
            )
            .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier)
            .combinedClickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            Icon(leading, null, tint = fg, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = Type.label.copy(fontSize = 13.sp), color = fg, maxLines = 1)
        if (count != null) {
            Spacer(Modifier.width(6.dp))
            Text(count.toString(), style = Type.label.copy(fontSize = 12.sp), color = if (selected) fg.copy(alpha = 0.7f) else LanternColors.textFaint)
        }
        if (trailing != null) {
            Spacer(Modifier.width(4.dp))
            Icon(trailing, null, tint = fg, modifier = Modifier.size(16.dp))
        }
    }
}

/** Up to three overlapping round avatars (friends), each [size]. */
@Composable
fun AvatarStack(names: List<Pair<String, String?>>, size: Dp = 28.dp, modifier: Modifier = Modifier) {
    val shown = names.take(3)
    Box(modifier.width(size + (size * 0.6f) * (shown.size - 1).coerceAtLeast(0)).height(size)) {
        shown.forEachIndexed { index, (name, avatar) ->
            Avatar(name, avatar, size, Modifier.offset(x = size * 0.6f * index))
        }
    }
}

@Composable
fun Avatar(name: String, url: String?, size: Dp, modifier: Modifier = Modifier) {
    val color = remember(name) { avatarColor(name) }
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(color)
            .border(1.5.dp, LanternColors.background, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.take(1).uppercase(),
            style = TextStyle(fontSize = (size.value * 0.42f).sp, fontWeight = FontWeight.SemiBold, color = LanternColors.text),
        )
        if (!url.isNullOrBlank()) HygImage(url, null, null, Modifier.fillMaxSize(), transparent = true)
    }
}

/** A warm colour per name, for avatars without a photo. */
internal fun avatarColor(name: String): Color {
    val palette = listOf(0xFF8A4F7D, 0xFF4F6D8A, 0xFF8A6A4F, 0xFF4F8A6E, 0xFF7A4F8A, 0xFF8A4F55)
    return Color(palette[(name.hashCode() and 0x7fffffff) % palette.size])
}

/** A circular translucent button over artwork (back, more). */
@Composable
fun ScrimIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(LanternColors.background.copy(alpha = 0.55f))
            .semantics { this.contentDescription = contentDescription }
            .combinedClickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = LanternColors.text, modifier = Modifier.size(22.dp))
    }
}

/** Lays [content] over artwork inside a [TileShape] clip. */
@Composable
fun ArtTile(
    modifier: Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.clip(TileShape).background(LanternColors.surface), content = content)
}

internal val ZeroPadding = PaddingValues(0.dp)

/** "da" or "en": the language the screens format dates and numbers in, matching the string resources. */
@Composable
fun currentLanguage(): String {
    val locales = androidx.compose.ui.platform.LocalConfiguration.current.locales
    return if (!locales.isEmpty && locales[0].language != "da") "en" else "da"
}

/** Today, for countdowns; screenshot tests pin it. */
val LocalToday = androidx.compose.runtime.staticCompositionLocalOf<() -> java.time.LocalDate> { { java.time.LocalDate.now() } }
