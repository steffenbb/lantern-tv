package io.github.steffenbb.lanterntv.tv.page

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternMotion
import io.github.steffenbb.lanterntv.tv.calm.LocalLanternMotion
import io.github.steffenbb.lanterntv.tv.design.HygArtwork
import io.github.steffenbb.lanterntv.tv.design.HygText
import io.github.steffenbb.lanterntv.tv.design.TvType
import io.github.steffenbb.lanterntv.tv.rows.TitleOrLogo
import io.github.steffenbb.lanterntv.tv.rows.CardFactLines
import kotlinx.coroutines.delay

/**
 * The focused card's ambient backdrop behind the detail area: its tint at
 * 35 % over the background, the picture 250 ms after focus settles with a
 * 500 ms crossfade (an instant swap in Calm mode and on low-RAM devices),
 * and the left and bottom scrims.
 */
@Composable
fun AmbientBackdrop(card: Card?, modifier: Modifier = Modifier) {
    val motion = LocalLanternMotion.current
    var shown by remember { mutableStateOf(card) }
    LaunchedEffect(card?.id) {
        if (shown == null || card == null) {
            shown = card
        } else if (card.id != shown?.id) {
            delay(LanternMotion.backdropDelayMs.toLong())
            shown = card
        }
    }
    // The focused card's own colour washes the top of the screen, easing from one card to the next.
    val tint by androidx.compose.animation.animateColorAsState(
        LanternColors.ambient(shown?.artwork?.color).copy(alpha = LanternColors.ambientAlpha),
        animationSpec = if (motion.backdropCrossfade) tween(600, easing = LanternMotion.linear) else androidx.compose.animation.core.snap(),
        label = "ambientTint",
    )
    Box(modifier.background(Brush.verticalGradient(listOf(tint, Color.Transparent)))) {
        val drawWidth: Dp = if (motion.smallBackdrops) 480.dp else 960.dp
        // Drawn over the top 68 % of a 16:9 screen: decode for that, not a 960 dp square.
        val drawHeight: Dp = drawWidth * 9 / 16 * 0.68f
        if (motion.backdropCrossfade) {
            Crossfade(
                targetState = shown,
                animationSpec = tween(LanternMotion.backdropCrossfadeMs, easing = LanternMotion.linear),
                label = "ambient",
            ) { c -> BackdropImage(c, drawWidth, drawHeight) }
        } else {
            BackdropImage(shown, drawWidth, drawHeight)
        }
        BackdropScrims()
    }
}

/** The backdrop's left and bottom shade, so the detail text reads over a picture or a playing preview. */
@Composable
internal fun BackdropScrims() {
    Box(Modifier.fillMaxSize().background(LeftScrim))
    Box(Modifier.fillMaxSize().background(BottomScrim))
}

@Composable
private fun BackdropImage(card: Card?, width: Dp, height: Dp) {
    card ?: return
    val art = card.artwork
    HygArtwork(
        url = art.ambient ?: art.backdrop,
        thumbHash = art.thumbHash,
        title = null,
        modifier = Modifier.fillMaxSize(),
        width = width,
        height = height,
        crossfadeMs = 0,
        transparent = true,
        showTitleFallback = false,
    )
}

/**
 * A faint wash of the focused card's colour over the whole page (under the
 * rows too), so the screen takes the artwork's mood. Eases between cards;
 * swaps in Calm mode and on low-RAM TVs.
 */
@Composable
fun AmbientWash(card: Card?, modifier: Modifier = Modifier) {
    val motion = LocalLanternMotion.current
    val settledColor = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(card?.artwork?.color) }
    androidx.compose.runtime.LaunchedEffect(card?.id, card?.artwork?.color) {
        kotlinx.coroutines.delay(if (motion.backdropCrossfade) 200L else 0L)
        settledColor.value = card?.artwork?.color
    }
    val color by androidx.compose.animation.animateColorAsState(
        LanternColors.ambient(settledColor.value).copy(alpha = 0.10f),
        animationSpec = if (motion.backdropCrossfade) tween(600, easing = LanternMotion.linear) else androidx.compose.animation.core.snap(),
        label = "ambientWash",
    )
    Box(modifier.fillMaxSize().background(color))
}

/** 92 % → 0 % over the first 60 % of the width, so text on the left reads at 4.5:1. */
private val LeftScrim = Brush.horizontalGradient(
    0f to LanternColors.scrim.copy(alpha = LanternColors.scrimMaxAlpha),
    0.35f to LanternColors.scrim.copy(alpha = 0.7f),
    0.6f to Color.Transparent,
)

private val BottomScrim = Brush.verticalGradient(
    0.45f to Color.Transparent,
    0.8f to LanternColors.scrim.copy(alpha = 0.85f),
    1f to LanternColors.background,
)

/**
 * The detail text for [card]: logo or title, meta line, the one-line reason
 * in accent, then two lines of plot. Swaps with a 200 ms fade and 8 dp rise.
 */
@Composable
fun DetailText(card: Card?, reason: String?, modifier: Modifier = Modifier) {
    val motion = LocalLanternMotion.current
    val rise = with(LocalDensity.current) { LanternMotion.detailRise.roundToPx() }
    if (!motion.textMotion) {
        DetailTextBlock(card, reason, modifier)
        return
    }
    val settled = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(card to reason) }
    androidx.compose.runtime.LaunchedEffect(card?.id, reason) {
        if (settled.value.first == null) {
            settled.value = card to reason
        } else {
            kotlinx.coroutines.delay(140L)
            settled.value = card to reason
        }
    }
    AnimatedContent(
        targetState = settled.value,
        contentKey = { (c, r) -> (c?.id ?: "") + "|" + r },
        transitionSpec = {
            (fadeIn(tween(LanternMotion.detailSwapMs, easing = LanternMotion.standardDecelerate)) +
                slideInVertically(tween(LanternMotion.detailSwapMs, easing = LanternMotion.standardDecelerate)) { rise })
                .togetherWith(fadeOut(tween(LanternMotion.detailSwapMs / 2)))
        },
        modifier = modifier,
        label = "detail",
    ) { (c, r) -> DetailTextBlock(c, r, Modifier) }
}

@Composable
private fun DetailTextBlock(card: Card?, reason: String?, modifier: Modifier) {
    card ?: return
    BoxWithConstraints(modifier, contentAlignment = Alignment.BottomStart) {
        // The logo or title takes what the facts under it leave, 48–120 dp.
        val callout = card.callout ?: reason
        val marks = card.rating != null || card.addedAt != null
        val rest = 25.dp + (if (marks) 24.dp else 0.dp) + (if (callout != null) 28.dp else 0.dp) + (if (card.overview != null) 74.dp else 0.dp)
        val titleSpace = if (maxHeight == Dp.Infinity) 120.dp else (maxHeight - rest)
        val logoHeight = titleSpace.coerceIn(48.dp, 120.dp)
        Column(Modifier.widthIn(max = DetailTextWidth), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val long = card.title.length > 22
            TitleOrLogo(
                card,
                maxLogoHeight = logoHeight,
                maxLogoWidth = 360.dp,
                textStyle = if (long || titleSpace < 64.dp) TvType.headline.copy(fontSize = TvType.headline.fontSize * 1.15f) else TvType.display,
                maxLines = if (titleSpace >= 76.dp) 2 else 1,
            )
            CardFactLines(card, Modifier.fillMaxWidth())
            callout?.let { HygText(it, TvType.body.copy(fontWeight = FontWeight.Medium), LanternColors.accent) }
            if (card.why.isNotEmpty()) {
                HygText(
                    card.why.take(3).joinToString(" · "),
                    TvType.label,
                    LanternColors.accent.copy(alpha = 0.85f),
                    maxLines = 1,
                )
            }
            card.overview?.let { HygText(it, TvType.body, LanternColors.textMuted, maxLines = 3) }
        }
    }
}

internal val DetailTextWidth = 540.dp
