package io.github.steffenbb.lanterntv.tv.extras

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.core.R
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.extras.Screensaver
import io.github.steffenbb.lanterntv.core.extras.ui.rememberExtrasPreferences
import io.github.steffenbb.lanterntv.core.extras.ui.rememberExtrasRepository
import io.github.steffenbb.lanterntv.core.net.getOrNull
import io.github.steffenbb.lanterntv.tv.calm.LocalLanternMotion
import io.github.steffenbb.lanterntv.tv.design.HygArtwork
import io.github.steffenbb.lanterntv.tv.design.HygText
import io.github.steffenbb.lanterntv.tv.design.TvType
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * The library screensaver, for the system's screensaver (the DreamService)
 * and the app's own idle mode: unseen, well-matched titles from the user's
 * pages, one backdrop at a time with a slow Ken Burns move (Calm mode: a
 * crossfade only), the title's logo or name, the clock and "Ikke set endnu ·
 * 94 % match". OK opens the title ([onOpen]); any other key ends it ([onExit]).
 */
@Composable
fun LanternScreensaver(calm: Boolean, onOpen: (Card) -> Unit, onExit: () -> Unit, modifier: Modifier = Modifier) {
    val repository = rememberExtrasRepository()
    val familyPrefs = rememberExtrasPreferences()
    val family = familyPrefs?.familyScreensaver?.collectAsState()?.value ?: false
    val cards by produceState<List<Card>?>(null, repository, family) {
        value = repository?.screensaver(family)?.getOrNull()?.items?.let { Screensaver.slides(it, family) }.orEmpty()
    }
    LanternScreensaverSlides(cards, calm, onOpen, onExit, modifier)
}

/** [LanternScreensaver] over [cards] (null while they load). */
@Composable
fun LanternScreensaverSlides(
    cards: List<Card>?,
    calm: Boolean,
    onOpen: (Card) -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var index by remember { mutableIntStateOf(0) }
    val progress = remember { Animatable(0f) }
    val focus = remember { FocusRequester() }
    val open by rememberUpdatedState(onOpen)
    val exit by rememberUpdatedState(onExit)
    val clock by produceState(LocalTime.now().format(Clock)) {
        while (true) {
            value = LocalTime.now().format(Clock)
            delay(15_000)
        }
    }
    val count = cards?.size ?: 0
    if (count > 0 && !LocalInspectionMode.current) {
        LaunchedEffect(count, calm) {
            while (true) {
                progress.snapTo(0f)
                if (calm) delay(Screensaver.SLIDE_MILLIS) else progress.animateTo(1f, tween(Screensaver.SLIDE_MILLIS.toInt(), easing = LinearEasing))
                index = (index + 1) % count
            }
        }
    }
    LaunchedEffect(Unit) { repeat(10) { if (runCatching { focus.requestFocus() }.getOrDefault(false)) return@LaunchedEffect; delay(32) } }
    Box(
        modifier
            .fillMaxSize()
            .background(LanternColors.background)
            .focusRequester(focus)
            .onKeyEvent { event ->
                when (event.key) {
                    Key.VolumeUp, Key.VolumeDown, Key.VolumeMute -> return@onKeyEvent false
                    else -> {}
                }
                if (event.type != KeyEventType.KeyUp) return@onKeyEvent true
                val current = cards?.getOrNull(index % count.coerceAtLeast(1))
                when (event.key) {
                    Key.DirectionRight -> if (count > 1) index = (index + 1) % count
                    Key.DirectionLeft -> if (count > 1) index = (index - 1 + count) % count
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> if (current != null) open(current) else exit()
                    else -> exit()
                }
                true
            }
            .focusable(),
    ) {
        if (cards != null && count > 0) {
            Crossfade(index % count, animationSpec = tween(Screensaver.CROSSFADE_MILLIS), label = "slide") { shown ->
                val isCurrent = shown == index % count
                ScreensaverSlide(cards[shown], Screensaver.move(shown, calm), progressProvider = { if (isCurrent) progress.value else 1f }, clock = clock)
            }
        } else if (cards != null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                HygText(stringResource(R.string.hyg_x_screensaver_empty), TvType.body, LanternColors.textMuted)
            }
            HygText(clock, TvType.headline, LanternColors.text, Modifier.align(Alignment.TopEnd).padding(top = 27.dp, end = 48.dp))
        }
    }
}

private val ScreensaverLeftScrim = Brush.horizontalGradient(
    0f to LanternColors.scrim.copy(alpha = 0.78f),
    0.55f to LanternColors.scrim.copy(alpha = 0f),
)
private val ScreensaverBottomScrim = Brush.verticalGradient(
    0.55f to LanternColors.scrim.copy(alpha = 0f),
    1f to LanternColors.scrim.copy(alpha = 0.85f),
)

/** One slide: [card]'s backdrop moved by [move] at [t] (0–1), its name and why, and the clock. */
@Composable
fun ScreensaverSlide(
    card: Card,
    move: io.github.steffenbb.lanterntv.core.extras.KenBurns,
    t: Float = 0f,
    clock: String,
    modifier: Modifier = Modifier,
    progressProvider: () -> Float = { t },
) {
    val motion = LocalLanternMotion.current
    BoxWithConstraints(modifier.fillMaxSize().background(LanternColors.background)) {
        val w = maxWidth
        HygArtwork(
            card.artwork.backdrop,
            card.artwork.thumbHash,
            null,
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val progress = progressProvider()
                    val scale = move.scale(progress)
                    scaleX = scale
                    scaleY = scale
                    translationX = move.x(progress) * size.width
                    translationY = move.y(progress) * size.height
                },
            width = if (motion.smallBackdrops) 480.dp else 960.dp,
            height = if (motion.smallBackdrops) 270.dp else 540.dp,
            showTitleFallback = false,
            crossfadeMs = 0,
        )
        Box(Modifier.fillMaxSize().background(ScreensaverLeftScrim))
        Box(Modifier.fillMaxSize().background(ScreensaverBottomScrim))
        HygText(clock, TvType.headline.copy(fontSize = TvType.display.fontSize), LanternColors.text, Modifier.align(Alignment.TopEnd).padding(top = 27.dp, end = 48.dp))
        Column(
            Modifier.align(Alignment.BottomStart).padding(start = 48.dp, bottom = 40.dp).widthIn(max = w * 0.55f).semantics { contentDescription = card.title },
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val logo = card.artwork.logo?.takeUnless { card.artwork.logoIsDark }
            if (logo != null) {
                HygArtwork(logo, null, card.title, Modifier.widthIn(max = 320.dp).heightIn(max = 110.dp), width = 320.dp, height = 110.dp, contentScale = ContentScale.Fit, transparent = true, alignment = Alignment.BottomStart)
            } else {
                HygText(card.title, TvType.display, LanternColors.text, maxLines = 2)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val match = card.match
                val line = listOfNotNull(
                    stringResource(R.string.hyg_x_screensaver_unseen),
                    match?.let { stringResource(R.string.hyg_x_match, it) },
                    card.year?.toString(),
                ).joinToString("  ·  ")
                HygText(line, TvType.meta, if ((match ?: 0) >= 85) LanternColors.success else LanternColors.textMuted)
            }
            HygText(stringResource(R.string.hyg_x_screensaver_open), TvType.label, LanternColors.textFaint)
        }
    }
}

private val Clock: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
