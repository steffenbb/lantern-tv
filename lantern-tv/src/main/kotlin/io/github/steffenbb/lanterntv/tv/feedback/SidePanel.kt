package io.github.steffenbb.lanterntv.tv.feedback

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternMotion
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A right-side panel over the screen (TV's form of the bottom sheet). It
 * lives in its own window, so Back and the D-pad stay inside it while it is
 * open. [inline] draws it in place instead (snapshot tests).
 */
@Composable
fun HygSidePanel(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = LanternSpacing.tvFeedbackPanelWidth,
    inline: Boolean = LocalInspectionMode.current,
    initialFocus: FocusRequester? = null,
    content: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    if (inline) {
        PanelFrame(width, modifier, visible = true, initialFocus = null) { content(onDismiss) }
        return
    }
    var visible by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val dismiss by rememberUpdatedState(onDismiss)
    val close: () -> Unit = {
        if (!closing) {
            closing = true
            scope.launch {
                visible = false
                delay(LanternMotion.sheetOutMs.toLong())
                dismiss()
            }
        }
    }
    Dialog(
        onDismissRequest = close,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        io.github.steffenbb.lanterntv.tv.extras.RegisterTvModalDialog()
        (LocalView.current.parent as? DialogWindowProvider)?.window?.setDimAmount(0f)
        LaunchedEffect(Unit) { visible = true }
        PanelFrame(width, modifier, visible, initialFocus) { content(close) }
    }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun PanelFrame(
    width: Dp,
    modifier: Modifier,
    visible: Boolean,
    initialFocus: FocusRequester?,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(LanternMotion.sheetInMs)),
            exit = fadeOut(tween(LanternMotion.sheetOutMs)),
        ) {
            Box(Modifier.fillMaxSize().background(LanternColors.scrim.copy(alpha = 0.55f)))
        }
        AnimatedVisibility(
            visible = visible,
            modifier = Modifier.align(Alignment.CenterEnd),
            enter = slideInHorizontally(tween(LanternMotion.sheetInMs, easing = LanternMotion.emphasizedDecelerate)) { it } +
                fadeIn(tween(LanternMotion.sheetInMs)),
            exit = slideOutHorizontally(tween(LanternMotion.sheetOutMs, easing = LanternMotion.emphasizedAccelerate)) { it } +
                fadeOut(tween(LanternMotion.sheetOutMs)),
        ) {
            Column(
                modifier
                    .width(width)
                    .fillMaxHeight()
                    .background(
                        LanternColors.surface,
                        RoundedCornerShape(topStart = LanternSpacing.sheetCorner, bottomStart = LanternSpacing.sheetCorner),
                    )
                    .padding(horizontal = 32.dp, vertical = LanternSpacing.tvSafeVertical + 8.dp)
                    .focusProperties { exit = { if (it == FocusDirection.Left) FocusRequester.Cancel else FocusRequester.Default } }
                    .focusGroup(),
            ) {
                content()
            }
            if (initialFocus != null) {
                LaunchedEffect(Unit) {
                    repeat(6) {
                        if (runCatching { initialFocus.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
                        delay(16)
                    }
                }
            }
        }
    }
}

private val Int.dp: Dp get() = Dp(this.toFloat())

