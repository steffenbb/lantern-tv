package io.github.steffenbb.lanterntv.phone.remote

import kotlin.math.abs
import kotlin.math.hypot

/** A key on Lantern's phone remote. The app sends each to the TV. */
enum class RemoteKey { Up, Down, Left, Right, Ok, LongOk, Back, Home, PlayPause, Search }

/** Where a tap or a swipe on the round pad lands. Pure, so it can be tested. */
object RemotePadLogic {
    /** The share of the pad's radius taken by the OK disc in its middle. */
    const val OkShare = 0.38f

    /**
     * The key under a tap at ([x], [y]) on a round pad [size] wide: OK in the
     * middle, else the arrow of the quarter it falls in. Null outside the ring.
     */
    fun tap(x: Float, y: Float, size: Float): RemoteKey? {
        val r = size / 2f
        val dx = x - r
        val dy = y - r
        val distance = hypot(dx, dy)
        if (distance > r) return null
        if (distance <= r * OkShare) return RemoteKey.Ok
        return direction(dx, dy)
    }

    /** The arrow along the larger of [dx] and [dy] (screen axes: y grows downwards). */
    fun direction(dx: Float, dy: Float): RemoteKey = if (abs(dx) >= abs(dy)) {
        if (dx >= 0) RemoteKey.Right else RemoteKey.Left
    } else {
        if (dy >= 0) RemoteKey.Down else RemoteKey.Up
    }

    /**
     * Touchpad swiping: every [step] of travel along one axis is one press
     * of that arrow, so a long swipe moves several tiles. Returns the keys for
     * the travel so far and the travel left over for the next move.
     */
    fun swipe(dx: Float, dy: Float, step: Float): Pair<List<RemoteKey>, Pair<Float, Float>> {
        require(step > 0f)
        val horizontal = abs(dx) >= abs(dy)
        val travel = if (horizontal) dx else dy
        val count = (abs(travel) / step).toInt()
        if (count == 0) return emptyList<RemoteKey>() to (dx to dy)
        val key = direction(if (horizontal) dx else 0f, if (horizontal) 0f else dy)
        val left = travel - count * step * (if (travel < 0) -1 else 1)
        // The cross axis starts over, so a swipe that bends doesn't turn a corner by itself.
        val rest = if (horizontal) left to 0f else 0f to left
        return List(count.coerceAtMost(MaxStepsPerMove)) { key } to rest
    }

    /** One finger move never sends more than this many presses. */
    const val MaxStepsPerMove = 4
}
