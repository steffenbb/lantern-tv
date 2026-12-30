package io.github.steffenbb.lanterntv.phone.remote

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.phone.R
import io.github.steffenbb.lanterntv.phone.ui.HygImage
import io.github.steffenbb.lanterntv.phone.ui.Type
import kotlinx.coroutines.delay

/** What the phone remote shows of the TV. */
@Immutable
data class RemotePadState(
    val tvName: String,
    /** The title in front on the TV (focused tile, title page), when it said. */
    val title: String? = null,
    val subtitle: String? = null,
    val posterUrl: String? = null,
    /** The TV's search is open and takes text from here. */
    val searchOpen: Boolean = false,
    /** Something plays on the TV: true playing, false paused, null nothing. */
    val playing: Boolean? = null,
    /** Wave 4: what plays on the TV (Silo content id), for "Hvor kender jeg dem fra?". */
    val playingId: String? = null,
)

/**
 * Lantern's phone remote for the TV app: what the TV shows, a round pad
 * (tap the arrows or OK, swipe like a touchpad, hold OK for the feedback
 * panel), then Back, Home, Search and Play/Pause. Typing goes into the TV's
 * search as you type. Colours come from Lantern; the remote screen draws
 * the backdrop behind it.
 */
@Composable
fun LanternRemotePad(
    state: RemotePadState,
    onKey: (RemoteKey) -> Unit,
    onText: (String) -> Unit,
    modifier: Modifier = Modifier,
    autoFocusText: Boolean = true,
    /** Wave 4: opens the cast of what plays ([RemotePadState.playingId]). */
    onCast: ((String) -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val inspection = LocalInspectionMode.current
    val press: (RemoteKey) -> Unit = { key ->
        if (!inspection) haptics.performHapticFeedback(if (key == RemoteKey.LongOk) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
        onKey(key)
    }
    // Typing starts here at once; the TV opens its search with the first letters.
    var typing by rememberSaveable { mutableStateOf(false) }
    val showField = typing || state.searchOpen
    Column(
        modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (showField) {
            RemoteSearchField(
                onText = onText,
                onClose = {
                    typing = false
                    if (state.searchOpen) onKey(RemoteKey.Back)
                },
                autoFocus = autoFocusText,
            )
        } else {
            OnTvCard(state)
            val playingId = state.playingId
            if (onCast != null && playingId != null) {
                Spacer(Modifier.height(8.dp))
                io.github.steffenbb.lanterntv.phone.ui.SecondaryButton(
                    stringResource(io.github.steffenbb.lanterntv.core.R.string.hyg_x_cast_where),
                    onClick = { onCast(playingId) },
                    icon = Icons.Rounded.Face,
                    height = 36.dp,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            RemoteDpad(size = min(maxWidth * 0.82f, 300.dp), onKey = press)
        }
        Spacer(Modifier.height(14.dp))
        Text(
            stringResource(R.string.hyg_rm_pad_hint),
            style = Type.meta.copy(color = LanternColors.textFaint, textAlign = TextAlign.Center),
        )
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.fillMaxWidth().widthIn(max = 420.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            RemoteRoundButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.hyg_rm_back)) { press(RemoteKey.Back) }
            RemoteRoundButton(Icons.Rounded.Home, stringResource(R.string.hyg_rm_home)) {
                typing = false
                press(RemoteKey.Home)
            }
            RemoteRoundButton(Icons.Rounded.Search, stringResource(R.string.hyg_rm_search), active = showField) {
                if (!state.searchOpen) press(RemoteKey.Search)
                typing = true
            }
            val playing = state.playing == true
            RemoteRoundButton(
                if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                stringResource(if (playing) R.string.hyg_rm_pause else R.string.hyg_rm_play),
                accent = state.playing != null,
            ) { press(RemoteKey.PlayPause) }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** "På TV'et": the title in front on the TV, or the TV's name when it hasn't said. */
@Composable
private fun OnTvCard(state: RemotePadState) {
    Row(
        Modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
            .heightIn(min = 84.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(LanternColors.surface.copy(alpha = 0.72f))
            .border(1.dp, LanternColors.outline.copy(alpha = 0.8f), RoundedCornerShape(20.dp))
            .padding(10.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(width = 44.dp, height = 66.dp).clip(RoundedCornerShape(8.dp)).background(LanternColors.surface2),
            contentAlignment = Alignment.Center,
        ) {
            if (state.posterUrl != null) {
                HygImage(state.posterUrl, null, state.title, Modifier.fillMaxSize(), showTitleWhenMissing = false)
            } else {
                Icon(Icons.Rounded.Tv, null, tint = LanternColors.textMuted, modifier = Modifier.size(22.dp))
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.hyg_rm_on_tv, state.tvName).uppercase(),
                style = Type.label.copy(color = LanternColors.accent),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                state.title ?: stringResource(R.string.hyg_rm_tv_ready),
                style = Type.rowTitle.copy(color = LanternColors.text),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = state.subtitle ?: if (state.title == null) stringResource(R.string.hyg_rm_tv_ready_hint) else null
            if (subtitle != null) {
                Text(subtitle, style = Type.meta.copy(color = LanternColors.textMuted), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** The text for the TV's search, sent as it is typed (a short pause first). */
@Composable
private fun RemoteSearchField(onText: (String) -> Unit, onClose: () -> Unit, autoFocus: Boolean) {
    var text by rememberSaveable { mutableStateOf("") }
    var edited by remember { mutableStateOf(false) }
    val send by rememberUpdatedState(onText)
    LaunchedEffect(text, edited) {
        if (!edited) return@LaunchedEffect
        delay(TypingPauseMs)
        send(text)
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(autoFocus) { if (autoFocus) runCatching { focus.requestFocus() } }
    Row(
        Modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
            .height(84.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(LanternColors.surface2)
            .border(1.dp, LanternColors.accent.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
            .padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = LanternColors.accent, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f)) {
            if (text.isEmpty()) {
                Text(stringResource(R.string.hyg_rm_type_hint), style = Type.body.copy(color = LanternColors.textFaint), maxLines = 1)
            }
            BasicTextField(
                value = text,
                onValueChange = {
                    text = it
                    edited = true
                },
                singleLine = true,
                textStyle = Type.body.copy(color = LanternColors.text),
                cursorBrush = SolidColor(LanternColors.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { send(text) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        Box(
            Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = stringResource(R.string.hyg_rm_close_keyboard), onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Close, stringResource(R.string.hyg_rm_close_keyboard), tint = LanternColors.textMuted)
        }
    }
}

private const val TypingPauseMs = 250L

/**
 * The round pad. A tap sends the arrow of its quarter, or OK in the middle;
 * holding OK sends [RemoteKey.LongOk]; swiping anywhere moves like a
 * touchpad, one press per [SwipeStep] of travel.
 */
@Composable
private fun RemoteDpad(size: Dp, onKey: (RemoteKey) -> Unit) {
    val emit by rememberUpdatedState(onKey)
    var pressed by remember { mutableStateOf<RemoteKey?>(null) }
    val stepPx = with(LocalDensity.current) { SwipeStep.toPx() }
    val okColor by animateColorAsState(
        if (pressed == RemoteKey.Ok) LanternColors.accent else LanternColors.surface,
        tween(120),
        label = "ok",
    )
    val labels = mapOf(
        RemoteKey.Up to stringResource(R.string.hyg_rm_up),
        RemoteKey.Down to stringResource(R.string.hyg_rm_down),
        RemoteKey.Left to stringResource(R.string.hyg_rm_left),
        RemoteKey.Right to stringResource(R.string.hyg_rm_right),
    )
    val okLabel = stringResource(R.string.hyg_rm_ok)
    val moreLabel = stringResource(R.string.hyg_rm_more)
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.radialGradient(listOf(LanternColors.surface2, LanternColors.surface)))
            .border(1.dp, LanternColors.outline, CircleShape)
            .pointerInput(stepPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val tapped = RemotePadLogic.tap(down.position.x, down.position.y, this.size.width.toFloat()) ?: return@awaitEachGesture
                    down.consume()
                    pressed = tapped
                    val track = PadTrack(stepPx, viewConfiguration.touchSlop) { key ->
                        pressed = null
                        emit(key)
                    }
                    val lifted: Boolean
                    var held = false
                    if (tapped == RemoteKey.Ok) {
                        lifted = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { with(track) { follow(down.id) } } ?: false
                        if (!lifted && !track.dragged) {
                            held = true
                            pressed = null
                            emit(RemoteKey.LongOk)
                        }
                        if (!lifted && !held) with(track) { follow(down.id) }
                    } else {
                        with(track) { follow(down.id) }
                    }
                    if (!track.dragged && !held) emit(tapped)
                    pressed = null
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // The quarter being pressed lights up.
        Canvas(Modifier.fillMaxSize()) {
            val start = when (pressed) {
                RemoteKey.Right -> -45f
                RemoteKey.Down -> 45f
                RemoteKey.Left -> 135f
                RemoteKey.Up -> 225f
                else -> null
            } ?: return@Canvas
            drawArc(LanternColors.accent.copy(alpha = 0.18f), start, 90f, useCenter = true, size = Size(this.size.width, this.size.height), topLeft = Offset.Zero)
        }
        val arrowPad = size * 0.06f
        PadArrow(Icons.Rounded.KeyboardArrowUp, labels.getValue(RemoteKey.Up), pressed == RemoteKey.Up, Modifier.align(Alignment.TopCenter).padding(top = arrowPad)) { emit(RemoteKey.Up) }
        PadArrow(Icons.Rounded.KeyboardArrowDown, labels.getValue(RemoteKey.Down), pressed == RemoteKey.Down, Modifier.align(Alignment.BottomCenter).padding(bottom = arrowPad)) { emit(RemoteKey.Down) }
        PadArrow(Icons.Rounded.KeyboardArrowLeft, labels.getValue(RemoteKey.Left), pressed == RemoteKey.Left, Modifier.align(Alignment.CenterStart).padding(start = arrowPad)) { emit(RemoteKey.Left) }
        PadArrow(Icons.Rounded.KeyboardArrowRight, labels.getValue(RemoteKey.Right), pressed == RemoteKey.Right, Modifier.align(Alignment.CenterEnd).padding(end = arrowPad)) { emit(RemoteKey.Right) }
        Box(
            Modifier
                .size(size * RemotePadLogic.OkShare)
                .clip(CircleShape)
                .background(okColor)
                .border(1.5.dp, LanternColors.text.copy(alpha = 0.22f), CircleShape)
                .semantics {
                    role = Role.Button
                    contentDescription = okLabel
                    onClick { emit(RemoteKey.Ok); true }
                    onLongClick(moreLabel) { emit(RemoteKey.LongOk); true }
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(okLabel, style = Type.headline.copy(color = if (pressed == RemoteKey.Ok) LanternColors.onAccent else LanternColors.text))
        }
    }
}

/** One finger on the pad: whether it became a swipe, and the presses its travel made. */
private class PadTrack(private val step: Float, private val slop: Float, private val emit: (RemoteKey) -> Unit) {
    var dragged = false
        private set
    private var total = Offset.Zero
    private var rest = Offset.Zero

    /** Follows the finger until it lifts. Returns true then. */
    suspend fun AwaitPointerEventScope.follow(id: PointerId): Boolean {
        while (true) {
            val change = awaitPointerEvent().changes.firstOrNull { it.id == id } ?: return true
            if (!change.pressed) {
                change.consume()
                return true
            }
            val delta = change.positionChange()
            total += delta
            if (!dragged && total.getDistance() > slop) {
                dragged = true
                rest = total
            } else if (dragged) {
                rest += delta
            }
            if (dragged) {
                val (keys, left) = RemotePadLogic.swipe(rest.x, rest.y, step)
                keys.forEach(emit)
                rest = Offset(left.first, left.second)
            }
            change.consume()
        }
    }
}

private val SwipeStep = 56.dp

@Composable
private fun PadArrow(icon: ImageVector, label: String, lit: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Icon(
        icon,
        contentDescription = null,
        tint = if (lit) LanternColors.accent else LanternColors.textMuted,
        modifier = modifier
            .size(44.dp)
            .semantics {
                role = Role.Button
                contentDescription = label
                onClick { onClick(); true }
            },
    )
}

@Composable
private fun RemoteRoundButton(
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    accent: Boolean = false,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(76.dp)) {
        Box(
            Modifier
                .size(60.dp)
                .clip(CircleShape)
                .background(
                    when {
                        accent -> LanternColors.accentGradient
                        active -> SolidColor(LanternColors.accent.copy(alpha = 0.2f))
                        else -> SolidColor(LanternColors.surface2)
                    },
                )
                .border(1.dp, if (active) LanternColors.accent else LanternColors.outline, CircleShape)
                .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = label, tint = if (accent) LanternColors.onAccent else LanternColors.text, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = Type.label.copy(color = LanternColors.textMuted), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * "Afspilning | Fjernbetjening": while something plays, the remote screen
 * switches between the player controls and the pad.
 */
@Composable
fun RemoteModeSwitch(padShown: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(CircleShape)
            .background(LanternColors.surface.copy(alpha = 0.78f))
            .border(1.dp, LanternColors.outline, CircleShape)
            .padding(4.dp),
    ) {
        ModeChip(stringResource(R.string.hyg_rm_mode_playing), selected = !padShown) { onChange(false) }
        ModeChip(stringResource(R.string.hyg_rm_mode_remote), selected = padShown) { onChange(true) }
    }
}

@Composable
private fun ModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(CircleShape)
            .background(if (selected) LanternColors.text else Color.Transparent)
            .clickable(role = Role.Tab, onClick = onClick)
            .heightIn(min = 36.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics { this.selected = selected },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = Type.label.copy(color = if (selected) LanternColors.background else LanternColors.textMuted))
    }
}
