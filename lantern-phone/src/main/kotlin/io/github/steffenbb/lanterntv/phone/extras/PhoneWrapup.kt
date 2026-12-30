package io.github.steffenbb.lanterntv.phone.extras

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import io.github.steffenbb.lanterntv.core.nav.ActionRouter
import io.github.steffenbb.lanterntv.phone.LocalLanternNavigator
import io.github.steffenbb.lanterntv.phone.go
import io.github.steffenbb.lanterntv.phone.ui.Avatar
import io.github.steffenbb.lanterntv.phone.ui.HygImage
import io.github.steffenbb.lanterntv.phone.ui.LocalCalmMode
import io.github.steffenbb.lanterntv.phone.ui.SecondaryButton
import io.github.steffenbb.lanterntv.phone.ui.Type

/** "Dit 2026" / "Din november" on the phone: story slides, tap right for the next, left for the one before. */
@Composable
fun LanternPhoneWrapup(year: Int, month: Int?) {
    val navigator = LocalLanternNavigator.current
    val repository = rememberExtrasRepository()
    var attempt by remember { mutableIntStateOf(0) }
    val state by produceState<Loadable<Wrapup>>(Loadable.Loading, repository, year, month, attempt) {
        value = Loadable.Loading
        value = repository?.let { Loadable.of(it.wrapup(year, month)) } ?: Loadable.Failed
    }
    BackHandler(enabled = !LocalInspectionMode.current) { navigator.back() }
    PhoneWrapupContent(
        year, month, state,
        onOpen = { card ->
            navigator.go(ActionRouter.route(card), null, card.artwork.poster, card.artwork.thumbHash)
        },
        onClose = navigator::back,
        onRetry = { attempt++ },
    )
}

@Composable
fun PhoneWrapupContent(
    year: Int,
    month: Int?,
    state: Loadable<Wrapup>,
    onOpen: (Card) -> Unit,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    startAt: Int = 0,
) {
    val heading = wrapupTitle(year, month)
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Box(Modifier.fillMaxSize().background(LanternColors.background)) {
        when (state) {
            Loadable.Loading -> Text(heading, style = Type.display, color = LanternColors.textMuted, modifier = Modifier.align(Alignment.Center))
            Loadable.Failed -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.hyg_x_wrapped_failed), style = Type.body, color = LanternColors.textMuted)
                Spacer(Modifier.height(12.dp))
                SecondaryButton(stringResource(R.string.hyg_x_retry), onRetry)
            }
            is Loadable.Ready -> {
                val slides = remember(state.value) { WrapupSlides.prepare(state.value.slides) }
                if (slides.isEmpty()) {
                    Text(stringResource(R.string.hyg_x_wrapped_empty), style = Type.body, color = LanternColors.textMuted, modifier = Modifier.align(Alignment.Center).padding(24.dp))
                } else {
                    Stories(heading, slides, onOpen, startAt, top)
                }
            }
        }
        Icon(
            Icons.Rounded.Close,
            stringResource(R.string.hyg_x_close),
            tint = LanternColors.text,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = top + 18.dp, end = 12.dp).size(40.dp).clip(RoundedCornerShape(50)).clickable(onClick = onClose).padding(8.dp),
        )
    }
}

@Composable
private fun Stories(heading: String, slides: List<WrappedSlide>, onOpen: (Card) -> Unit, startAt: Int, top: androidx.compose.ui.unit.Dp) {
    var index by rememberSaveable { mutableIntStateOf(startAt.coerceIn(0, slides.lastIndex)) }
    val safeIndex = index.coerceIn(0, slides.lastIndex)
    val calm = LocalCalmMode.current
    val inspection = LocalInspectionMode.current
    val progress = remember { Animatable(if (inspection) 0.5f else 0f) }
    if (!calm && !inspection) {
        LaunchedEffect(safeIndex, slides.size) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(STORY_MILLIS, easing = LinearEasing))
            if (safeIndex < slides.lastIndex) index = safeIndex + 1
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .semantics { contentDescription = "$heading ${safeIndex + 1}/${slides.size}" }
            .pointerInput(slides.size) {
                detectTapGestures { offset ->
                    index = WrapupSlides.move(safeIndex, if (offset.x < size.width / 3f) -1 else 1, slides.size)
                }
            },
    ) {
        Crossfade(safeIndex, label = "story") { shown -> slides.getOrNull(shown)?.let { StorySlide(heading, it, onOpen) } }
        Row(Modifier.fillMaxWidth().padding(top = top + 8.dp, start = 12.dp, end = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            slides.indices.forEach { i ->
                val fill = when {
                    i < index -> 1f
                    i > index -> 0f
                    calm -> 1f
                    else -> progress.value
                }
                Box(Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(LanternColors.text.copy(alpha = 0.25f))) {
                    Box(Modifier.fillMaxWidth(fill).height(3.dp).background(LanternColors.text))
                }
            }
        }
    }
}

@Composable
private fun StorySlide(heading: String, slide: WrappedSlide, onOpen: (Card) -> Unit) {
    val backdrop = slide.cards.firstOrNull { it.kind != CardKind.PERSON }?.artwork
    Box(Modifier.fillMaxSize()) {
        if (backdrop?.backdrop != null || backdrop?.poster != null) {
            HygImage(backdrop.backdrop ?: backdrop.poster, backdrop.thumbHash, null, Modifier.fillMaxSize(), showTitleWhenMissing = false)
            Box(Modifier.fillMaxSize().background(LanternColors.scrim.copy(alpha = 0.8f)))
        } else {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF2A1E33), LanternColors.background))))
        }
        Column(
            Modifier.align(Alignment.CenterStart).padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(heading.uppercase(), style = Type.label.copy(fontWeight = FontWeight.SemiBold), color = LanternColors.accent)
            Text(slide.title, style = Type.headline, color = LanternColors.text)
            val number = WrapupSlides.bigNumber(slide)
            if (number != null) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(slideNumber(slide, number), style = Type.top10, color = LanternColors.accent, maxLines = 1)
                    slideUnit(slide)?.let { Text(it, style = Type.rowTitle, color = LanternColors.textMuted, modifier = Modifier.padding(bottom = 16.dp)) }
                }
            }
            slide.text?.let { Text(it, style = if (number == null) Type.display else Type.body, color = LanternColors.text, maxLines = 4, overflow = TextOverflow.Ellipsis) }
            if (slide.cards.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    slide.cards.take(3).forEach { card ->
                        if (card.kind == CardKind.PERSON) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onOpen(card) }) {
                                Avatar(card.title, card.artwork.poster, 88.dp)
                                card.meta.firstOrNull()?.let { Text(it, style = Type.label, color = LanternColors.textMuted) }
                            }
                        } else {
                            HygImage(
                                card.artwork.poster, card.artwork.thumbHash, card.title,
                                Modifier.width(96.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)).clickable { onOpen(card) },
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val STORY_MILLIS = 7_000
