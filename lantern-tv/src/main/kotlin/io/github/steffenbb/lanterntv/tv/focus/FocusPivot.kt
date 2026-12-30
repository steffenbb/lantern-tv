package io.github.steffenbb.lanterntv.tv.focus

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import io.github.steffenbb.lanterntv.core.design.LanternMotion

/**
 * Keeps the focused row at a fixed place: the top of the row holding the
 * focused tile sits at the pivot, and the rows scroll under it.
 */
object FocusPivot {
    /**
     * How far to scroll so the item spanning [offset] lands with its start on
     * [pivotPx]. [itemStarts] are the visible rows' (start, end) in the same
     * coordinates (the viewport's top is 0); a request outside every row
     * aligns its own start instead. The list's own bounds stop the scroll.
     */
    fun scrollDistance(offset: Float, pivotPx: Float, itemStarts: List<Pair<Float, Float>> = emptyList()): Float {
        val rowStart = itemStarts.firstOrNull { (start, end) -> offset >= start && offset < end }?.first ?: offset
        return rowStart - pivotPx
    }

    /** The pivot as a distance from the list's own top, for a pivot at [screenFraction] of the screen. */
    fun pivotInList(screenFraction: Float, screenHeightPx: Float, listTopPx: Float): Float =
        (screenFraction * screenHeightPx - listTopPx).coerceAtLeast(0f)
}

/** [FocusPivot] as Compose's bring-into-view behaviour for the rows of a page. */
@Stable
class PivotBringIntoViewSpec(
    private val state: LazyListState,
    private val pivotPx: Float,
    calm: Boolean,
    /** A different pivot for the item at an index (a full-screen row: its top at the screen's top), else null. */
    private val pivotFor: ((index: Int) -> Float?)? = null,
) : BringIntoViewSpec {
    override val scrollAnimationSpec: AnimationSpec<Float> =
        if (calm) tween(0) else tween(300, easing = LanternMotion.emphasizedDecelerate)

    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val info = state.layoutInfo
        // Item offsets count from after the top padding; the request counts from the viewport's top.
        val shift = -info.viewportStartOffset.toFloat()
        val visible = info.visibleItemsInfo
        val rows = visible.map { (it.offset + shift) to (it.offset + it.size + shift) }
        val index = rows.indexOfFirst { (start, end) -> offset >= start && offset < end }
        val pivot = index.takeIf { it >= 0 }?.let { pivotFor?.invoke(visible[it].index) } ?: pivotPx
        val distance = FocusPivot.scrollDistance(offset, pivot, rows)
        if (io.github.steffenbb.lanterntv.core.diag.HygDiag.on) {
            io.github.steffenbb.lanterntv.core.diag.HygDiag.log(
                "scroll offset=${offset.toInt()} size=${size.toInt()} container=${containerSize.toInt()} pivot=${pivot.toInt()} " +
                    "item=${index.takeIf { it >= 0 }?.let { visible[it].index }} distance=${distance.toInt()} vpStart=${info.viewportStartOffset}",
            )
        }
        return distance
    }
}
