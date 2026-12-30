package io.github.steffenbb.lanterntv.tv.extras

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.WrappedSlide
import io.github.steffenbb.lanterntv.api.model.Wrapup
import io.github.steffenbb.lanterntv.core.R
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.extras.Loadable
import io.github.steffenbb.lanterntv.core.extras.WrapupSlides
import io.github.steffenbb.lanterntv.core.extras.ui.rememberExtrasRepository
import io.github.steffenbb.lanterntv.core.extras.ui.slideNumber
import io.github.steffenbb.lanterntv.core.extras.ui.slideUnit
import io.github.steffenbb.lanterntv.core.extras.ui.wrapupTitle
import io.github.steffenbb.lanterntv.tv.LocalLanternTvNavigator
import io.github.steffenbb.lanterntv.tv.calm.LocalLanternMotion
import io.github.steffenbb.lanterntv.tv.design.HygArtwork
import io.github.steffenbb.lanterntv.tv.design.HygButton
import io.github.steffenbb.lanterntv.tv.design.HygText
import io.github.steffenbb.lanterntv.tv.design.TvType
import io.github.steffenbb.lanterntv.tv.rows.Avatar
import kotlinx.coroutines.delay

/**
 * "Dit 2026" / "Din november" on TV: full-screen slides, Left and Right
 * turn them, OK opens the slide's first title or person, Back leaves.
 */
@Composable
fun LanternTvWrapupScreen(year: Int, month: Int?) {
    val navigator = LocalLanternTvNavigator.current
    val repository = rememberExtrasRepository()
    var attempt by remember { mutableIntStateOf(0) }
    val state by produceState<Loadable<Wrapup>>(Loadable.Loading, repository, year, month, attempt) {
        value = Loadable.Loading
        value = repository?.let { Loadable.of(it.wrapup(year, month)) } ?: Loadable.Failed
    }
    BackHandler(enabled = !LocalInspectionMode.current) { navigator.back() }
    TvWrapupContent(
        year = year,
        month = month,
        state = state,
        onOpen = { card ->
            when (val action = card.action) {
                is Action.OpenPerson -> navigator.openPerson(action.personId)
                else -> navigator.openTitle(card.id)
            }
        },
        onRetry = { attempt++ },
    )
}

@Composable
fun TvWrapupContent(
    year: Int,
    month: Int?,
    state: Loadable<Wrapup>,
    onOpen: (Card) -> Unit,
    onRetry: () -> Unit,
    startAt: Int = 0,
) {
    val heading = wrapupTitle(year, month)
    Box(Modifier.fillMaxSize().background(LanternColors.background)) {
        when (state) {
            Loadable.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                HygText(heading, TvType.display, LanternColors.textMuted)
            }
            Loadable.Failed -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                HygText(stringResource(R.string.hyg_x_wrapped_failed), TvType.body, LanternColors.textMuted)
                Spacer(Modifier.height(16.dp))
                val retry = remember { FocusRequester() }
                HygButton(stringResource(R.string.hyg_x_retry), onRetry, Modifier.focusRequester(retry))
                LaunchedEffect(Unit) { repeat(6) { if (runCatching { retry.requestFocus() }.getOrDefault(false)) return@LaunchedEffect; delay(32) } }
            }
            is Loadable.Ready -> {
                val slides = remember(state.value) { WrapupSlides.prepare(state.value.slides) }
                if (slides.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        HygText(stringResource(R.string.hyg_x_wrapped_empty), TvType.body, LanternColors.textMuted)
                    }
                } else {
                    WrapupPager(heading, slides, onOpen, startAt)
                }
            }
        }
    }
}

@Composable
private fun WrapupPager(heading: String, slides: List<WrappedSlide>, onOpen: (Card) -> Unit, startAt: Int) {
    var index by rememberSaveable { mutableIntStateOf(startAt.coerceIn(0, slides.lastIndex)) }
    val safeIndex = index.coerceIn(0, slides.lastIndex)
    LaunchedEffect(slides.size) {
        if (index != safeIndex) index = safeIndex
    }
    val focus = remember { FocusRequester() }
    val calm = LocalLanternMotion.current.calm
    LaunchedEffect(Unit) { repeat(10) { if (runCatching { focus.requestFocus() }.getOrDefault(false)) return@LaunchedEffect; delay(32) } }
    Box(
        Modifier
            .fillMaxSize()
            .focusRequester(focus)
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.DirectionRight -> { index = WrapupSlides.move(safeIndex, 1, slides.size); true }
                    Key.DirectionLeft -> { index = WrapupSlides.move(safeIndex, -1, slides.size); true }
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        slides[safeIndex].cards.firstOrNull()?.let(onOpen)
                        true
                    }
                    else -> false
                }
            }
            .focusable()
            .semantics { contentDescription = "$heading ${safeIndex + 1}/${slides.size}" },
    ) {
        AnimatedContent(
            targetState = safeIndex,
            transitionSpec = { if (calm) fadeIn(androidx.compose.animation.core.snap()) togetherWith fadeOut(androidx.compose.animation.core.snap()) else fadeIn() togetherWith fadeOut() },
            label = "wrapup",
        ) { shown -> WrapupSlideView(heading, slides[shown.coerceIn(0, slides.lastIndex)]) }
        Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 27.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            slides.indices.forEach { i ->
                Box(Modifier.size(if (i == safeIndex) 10.dp else 6.dp).clip(CircleShape).background(if (i == safeIndex) LanternColors.accent else LanternColors.textFaint))
            }
        }
        HygText(
            stringResource(R.string.hyg_x_slide_of, safeIndex + 1, slides.size) + "   " + stringResource(R.string.hyg_x_wrapped_hint),
            TvType.label,
            LanternColors.textFaint,
            Modifier.align(Alignment.BottomEnd).padding(end = 48.dp, bottom = 24.dp),
        )
    }
}

/** One slide: the period's eyebrow, the slide's title, a big number with its unit, the line and the cards. */
@Composable
fun WrapupSlideView(heading: String, slide: WrappedSlide) {
    val backdropCard = slide.cards.firstOrNull { it.kind != CardKind.PERSON && it.artwork.backdrop != null }
    val backdrop = backdropCard?.artwork?.backdrop
    Box(Modifier.fillMaxSize()) {
        if (backdrop != null) {
            HygArtwork(backdrop, backdropCard.artwork.thumbHash, null, Modifier.fillMaxSize(), width = 960.dp, height = 540.dp, showTitleFallback = false)
            Box(Modifier.fillMaxSize().background(LanternColors.scrim.copy(alpha = 0.78f)))
        } else {
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color2A, LanternColors.background))))
        }
        Column(
            Modifier.align(Alignment.CenterStart).padding(start = 96.dp, end = 48.dp).widthIn(max = 760.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HygText(heading.uppercase(), TvType.label, LanternColors.accent)
            HygText(slide.title, TvType.headline, LanternColors.text, maxLines = 2)
            val number = WrapupSlides.bigNumber(slide)
            if (number != null) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    HygText(slideNumber(slide, number), TvType.top10.copy(fontSize = TvType.top10.fontSize * 0.8f), LanternColors.accent)
                    slideUnit(slide)?.let { HygText(it, TvType.rowTitle, LanternColors.textMuted, Modifier.padding(bottom = 22.dp)) }
                }
            }
            slide.text?.let { HygText(it, if (number == null) TvType.display.copy(fontSize = TvType.headline.fontSize * 1.3f) else TvType.body, LanternColors.text, maxLines = 3) }
            if (slide.cards.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    slide.cards.take(5).forEach { card ->
                        if (card.kind == CardKind.PERSON) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Avatar(card.title, card.artwork.poster, size = 96.dp)
                                card.meta.firstOrNull()?.let { HygText(it, TvType.label, LanternColors.textMuted) }
                            }
                        } else {
                            HygArtwork(
                                card.artwork.poster,
                                card.artwork.thumbHash,
                                card.title,
                                Modifier.width(100.dp).height(150.dp).clip(RoundedCornerShape(10.dp)),
                                width = 100.dp,
                                height = 150.dp,
                            )
                        }
                    }
                }
            }
        }
    }
}

private val Color2A = androidx.compose.ui.graphics.Color(0xFF2A1E33)
