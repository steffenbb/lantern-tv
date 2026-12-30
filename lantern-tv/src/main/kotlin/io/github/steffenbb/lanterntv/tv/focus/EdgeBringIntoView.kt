package io.github.steffenbb.lanterntv.tv.focus

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.runtime.Stable
import io.github.steffenbb.lanterntv.core.design.LanternMotion

/**
 * Horizontal rows: a focused tile stays [leadingPx] from the start and
 * [trailingPx] from the end, so the next tile always peeks in.
 */
@Stable
class EdgeBringIntoViewSpec(
    private val leadingPx: Float,
    private val trailingPx: Float,
    calm: Boolean,
) : BringIntoViewSpec {
    override val scrollAnimationSpec: AnimationSpec<Float> =
        if (calm) tween(0) else tween(220, easing = LanternMotion.emphasizedDecelerate)

    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        edgeDistance(offset, size, containerSize, leadingPx, trailingPx)

    companion object {
        fun edgeDistance(offset: Float, size: Float, containerSize: Float, leadingPx: Float, trailingPx: Float): Float {
            val start = leadingPx
            val end = containerSize - trailingPx
            return when {
                offset < start -> offset - start
                offset + size > end -> (offset + size - end).coerceAtMost(offset - start)
                else -> 0f
            }
        }
    }
}
