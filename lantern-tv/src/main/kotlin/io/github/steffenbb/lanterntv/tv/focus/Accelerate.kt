package io.github.steffenbb.lanterntv.tv.focus

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import io.github.steffenbb.lanterntv.core.design.LanternMotion

/** Holding left or right moves faster after 400 ms: one tile a repeat, then two, then three. */
object HoldAcceleration {
    fun steps(heldMs: Long): Int = when {
        heldMs < LanternMotion.keyRepeatAccelerateMs -> 1
        heldMs < LanternMotion.keyRepeatAccelerateMs * 3 -> 2
        else -> 3
    }
}

/** Applies [HoldAcceleration] to the D-pad's left and right inside a row. */
@Composable
internal fun Modifier.hygHoldAccelerate(): Modifier {
    val focus = LocalFocusManager.current
    return onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        val direction = when (event.key) {
            Key.DirectionLeft -> FocusDirection.Left
            Key.DirectionRight -> FocusDirection.Right
            else -> return@onPreviewKeyEvent false
        }
        val native = event.nativeKeyEvent
        if (native.repeatCount == 0) return@onPreviewKeyEvent false
        val steps = HoldAcceleration.steps(native.eventTime - native.downTime)
        if (steps == 1) return@onPreviewKeyEvent false
        var moved = false
        for (i in 0 until steps) {
            if (!focus.moveFocus(direction)) break
            moved = true
        }
        moved
    }
}
