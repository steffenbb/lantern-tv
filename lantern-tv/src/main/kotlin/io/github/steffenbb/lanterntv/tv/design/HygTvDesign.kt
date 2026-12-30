package io.github.steffenbb.lanterntv.tv.design

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternMotion
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.core.design.LanternType
import io.github.steffenbb.lanterntv.tv.calm.LocalLanternMotion

/** The TV type scale. */
internal val TvType = LanternType.tv

internal val TileShape = RoundedCornerShape(LanternSpacing.tileCorner)
internal val PillShape = RoundedCornerShape(50)

/**
 * Snapshot tests and previews mark one key (a card id, a button name) as
 * focused, since nothing holds real focus there.
 */
val LocalHygPreviewFocus = staticCompositionLocalOf<String?> { null }

/**
 * The last item that had focus inside a region (the shell's page area), so
 * focus can go back to exactly that item: Right from the rail returns to the
 * tile it left, whatever focus groups lie between.
 */
class HygFocusMemory {
    internal var last: androidx.compose.ui.focus.FocusRequester? = null

    /** Focus back on the remembered item; false when there is none or it has left the screen. */
    fun restore(): Boolean = last?.let { HygFocusRestore.exactly { runCatching { it.requestFocus() }.getOrDefault(false) } } ?: false
}

/** Provided by the shell around the page; every [hygPressable] inside reports itself on focus. */
val LocalHygFocusMemory = staticCompositionLocalOf<HygFocusMemory?> { null }

/**
 * Focus sent to one exact item (the rail's way back to the tile it left)
 * must not be redirected by the groups it passes through: while [exactly]
 * runs, [hygFocusRestorer] lets focus enter without restoring.
 */
object HygFocusRestore {
    @Volatile
    var bypass: Boolean = false
        private set

    fun <T> exactly(block: () -> T): T {
        val before = bypass
        bypass = true
        try {
            return block()
        } finally {
            bypass = before
        }
    }
}

/**
 * [androidx.compose.ui.focus.focusRestorer] that steps aside for
 * [HygFocusRestore.exactly]: when focus enters the group by the D-pad or by
 * a request on the group, it goes back to the child that had it (else
 * [fallback]); a request for one exact child inside is left alone.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun Modifier.hygFocusRestorer(fallback: androidx.compose.ui.focus.FocusRequester = androidx.compose.ui.focus.FocusRequester.Default): Modifier {
    val self = remember { androidx.compose.ui.focus.FocusRequester() }
    return this
        .focusRequester(self)
        .focusProperties {
            onExit = { self.saveFocusedChild() }
            onEnter = {
                if (!HygFocusRestore.bypass) {
                    if (self.restoreFocusedChild()) {
                        cancelFocusChange()
                    } else if (fallback == androidx.compose.ui.focus.FocusRequester.Cancel) {
                        cancelFocusChange()
                    } else if (fallback != androidx.compose.ui.focus.FocusRequester.Default) {
                        fallback.requestFocus()
                    }
                }
            }
        }
}

/** Text in one of the design's styles. */
@Composable
internal fun HygText(
    text: String,
    style: TextStyle,
    color: Color = LanternColors.text,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(color = color),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
internal fun HygIcon(icon: ImageVector, tint: Color, modifier: Modifier = Modifier, size: Dp = 20.dp, description: String? = null) {
    Image(
        painter = rememberVectorPainter(icon),
        contentDescription = description,
        colorFilter = ColorFilter.tint(tint),
        modifier = modifier.size(size),
    )
}

/** Focus state of an item, including the snapshot tests' [LocalHygPreviewFocus]. */
@Composable
internal fun rememberFocusState(previewKey: String?): FocusFlag {
    val preview = LocalHygPreviewFocus.current
    val flag = remember { FocusFlag() }
    flag.preview = preview != null && preview == previewKey
    return flag
}

internal class FocusFlag {
    var real by mutableStateOf(false)
    var preview by mutableStateOf(false)
    val focused: Boolean get() = real || preview
}

/**
 * Makes an item focusable and pressable with the remote: OK clicks,
 * holding OK (long press) calls [onLongClick] once, Play/Play-Pause calls
 * [onPlay]. Presses wait for the key's release so the next screen doesn't
 * receive it.
 */
@Composable
internal fun Modifier.hygPressable(
    flag: FocusFlag,
    label: String?,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onPlay: (() -> Unit)? = null,
    enabled: Boolean = true,
): Modifier {
    val click by rememberUpdatedState(onClick)
    val longClick by rememberUpdatedState(onLongClick)
    val play by rememberUpdatedState(onPlay)
    val press = remember { PressState() }
    val memory = LocalHygFocusMemory.current
    val self = if (memory != null) remember { androidx.compose.ui.focus.FocusRequester() } else null
    return this
        .then(if (self != null) Modifier.focusRequester(self) else Modifier)
        .onFocusChanged {
            flag.real = it.isFocused
            if (it.isFocused && memory != null) memory.last = self
        }
        .onKeyEvent { event ->
            when (event.key) {
                Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                    val native = event.nativeKeyEvent
                    when (event.type) {
                        KeyEventType.KeyDown -> {
                            if (native.repeatCount == 0) {
                                press.down = true
                                press.longFired = false
                            } else if (press.down && !press.longFired && longClick != null &&
                                (native.isLongPress || native.eventTime - native.downTime >= LongPressMs)
                            ) {
                                press.longFired = true
                                longClick?.invoke()
                            }
                        }
                        KeyEventType.KeyUp -> {
                            if (press.down && !press.longFired) click()
                            press.down = false
                        }
                    }
                    true
                }
                Key.MediaPlay, Key.MediaPlayPause -> {
                    val action = play ?: return@onKeyEvent false
                    when (event.type) {
                        KeyEventType.KeyDown -> if (event.nativeKeyEvent.repeatCount == 0) press.playDown = true
                        KeyEventType.KeyUp -> if (press.playDown) {
                            press.playDown = false
                            action()
                        }
                    }
                    true
                }
                else -> false
            }
        }
        .semantics {
            if (label != null) contentDescription = label
            onClick { click(); true }
            if (longClick != null) onLongClick { longClick?.invoke(); true }
        }
        .focusable(enabled)
}

private class PressState {
    var down = false
    var longFired = false
    var playDown = false
}

private const val LongPressMs = 500L

private val FocusSpring = androidx.compose.animation.core.spring<Float>(dampingRatio = 0.62f, stiffness = 650f)

/**
 * The focus look of a tile: scale 1.06 by `graphicsLayer` only (never layout),
 * a 2 dp ring in `text` 2 dp outside it and a static accent glow. Unfocused
 * draws nothing extra.
 */
@Composable
internal fun Modifier.hygFocusFrame(
    focused: Boolean,
    corner: Dp = LanternSpacing.tileCorner,
    scaleTo: Float = LanternMotion.focusScale,
    glow: Boolean = true,
): Modifier {
    val motion = LocalLanternMotion.current
    val target = if (focused && motion.focusScale) scaleTo else 1f
    val scale by animateFloatAsState(
        targetValue = target,
        // A spring with a little give on the way up; in Calm mode the scale never moves.
        animationSpec = if (motion.springs) FocusSpring else tween(LanternMotion.focusMs, easing = LanternMotion.emphasizedDecelerate),
        label = "tileScale",
    )
    val focusAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = if (motion.springs) androidx.compose.animation.core.tween(140) else androidx.compose.animation.core.snap(),
        label = "focusAlpha",
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .drawWithContent {
            if (focusAlpha > 0.01f && glow) {
                // A static, pre-computed falloff: a few soft rings, no blur.
                val steps = GlowAlphas.size
                for (i in 0 until steps) {
                    val grow = (GlowSpread * (steps - i) / steps).toPx()
                    drawRoundRect(
                        color = LanternColors.accent.copy(alpha = GlowAlphas[i] * focusAlpha),
                        topLeft = Offset(-grow, -grow),
                        size = Size(size.width + grow * 2, size.height + grow * 2),
                        cornerRadius = CornerRadius((corner + GlowSpread * (steps - i) / steps).toPx()),
                    )
                }
            }
            drawContent()
            if (focusAlpha > 0.01f) {
                val ring = LanternSpacing.focusRingWidth.toPx()
                val inset = LanternSpacing.focusRingOffset.toPx() + ring / 2
                drawRoundRect(
                    color = LanternColors.focusRing.copy(alpha = LanternColors.focusRing.alpha * focusAlpha),
                    topLeft = Offset(-inset, -inset),
                    size = Size(size.width + inset * 2, size.height + inset * 2),
                    cornerRadius = CornerRadius(corner.toPx() + inset),
                    style = Stroke(ring),
                )
            }
        }
}

private val GlowSpread = 14.dp
// Adds up to about 25 % accent at the tile's edge, fading outwards.
private val GlowAlphas = floatArrayOf(0.035f, 0.05f, 0.07f, 0.09f)

enum class HygButtonKind { Primary, Secondary }

/**
 * A fully rounded TV button. Primary uses the accent gradient (Play only);
 * secondary is a quiet glass pill that turns light when focused.
 */
@Composable
internal fun HygButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    kind: HygButtonKind = HygButtonKind.Secondary,
    previewKey: String? = null,
    selected: Boolean = false,
    contentDescription: String? = null,
    onPlay: (() -> Unit)? = null,
) {
    val flag = rememberFocusState(previewKey ?: text)
    val focused = flag.focused
    val (background, content) = when {
        kind == HygButtonKind.Primary -> LanternColors.accentGradient to LanternColors.onAccent
        focused -> Brush.linearGradient(listOf(LanternColors.text, LanternColors.text)) to LanternColors.background
        else -> Brush.linearGradient(listOf(ButtonGlass, ButtonGlass)) to LanternColors.text
    }
    Row(
        modifier = modifier
            .hygFocusFrame(focused, corner = 999.dp, scaleTo = 1.05f, glow = kind == HygButtonKind.Primary)
            .background(background, PillShape)
            .then(if (!focused && kind == HygButtonKind.Secondary) Modifier.border(1.dp, LanternColors.outline, PillShape) else Modifier)
            .hygPressable(flag, contentDescription ?: text, onClick, onPlay = onPlay)
            .defaultMinSize(minHeight = 40.dp)
            .padding(PaddingValues(start = if (icon != null) 16.dp else 22.dp, end = 22.dp)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) HygIcon(icon, content, size = 20.dp)
        HygText(text, TvType.label.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), content)
        if (selected) Box(Modifier.size(6.dp).background(LanternColors.accent, PillShape))
    }
}

/** Unfocused secondary buttons: surface2 at 72 % over the backdrop. */
private val ButtonGlass = LanternColors.surface2.copy(alpha = 0.72f)

/**
 * A chip: sort, filter values, moods, seasons. [selected] fills it with the
 * accent ([gradient] for the selected sort chip only).
 */
@Composable
internal fun HygChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    gradient: Boolean = false,
    count: Int? = null,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    previewKey: String? = null,
    contentDescription: String? = null,
) {
    val flag = rememberFocusState(previewKey ?: "chip:$text")
    val focused = flag.focused
    val fill: Brush = when {
        selected && gradient -> LanternColors.accentGradient
        selected -> Brush.linearGradient(listOf(LanternColors.accent, LanternColors.accent))
        focused -> Brush.linearGradient(listOf(LanternColors.text, LanternColors.text))
        else -> Brush.linearGradient(listOf(LanternColors.surface2, LanternColors.surface2))
    }
    val content = if (selected || focused) LanternColors.background else LanternColors.text
    Row(
        modifier = modifier
            .hygFocusFrame(focused, corner = 999.dp, scaleTo = 1.05f, glow = false)
            .background(fill, PillShape)
            .then(if (!selected && !focused) Modifier.border(1.dp, LanternColors.outline, PillShape) else Modifier)
            .hygPressable(flag, contentDescription ?: text, onClick)
            .defaultMinSize(minHeight = 36.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (leadingIcon != null) HygIcon(leadingIcon, content, size = 18.dp)
        HygText(text, TvType.label, content)
        if (count != null) HygText(count.toString(), TvType.label, if (selected || focused) content.copy(alpha = 0.7f) else LanternColors.textMuted)
        if (trailingIcon != null) HygIcon(trailingIcon, content, size = 16.dp)
    }
}

/** Extra room at the start of the content, for the rail (collapsed) beside it. */
val LocalHygStartInset = staticCompositionLocalOf { 0.dp }

/** The start of text and tiles: the TV safe area plus [LocalHygStartInset]. */
@Composable
@androidx.compose.runtime.ReadOnlyComposable
internal fun safeStart(): Dp = LanternSpacing.tvSafeHorizontal + LocalHygStartInset.current
