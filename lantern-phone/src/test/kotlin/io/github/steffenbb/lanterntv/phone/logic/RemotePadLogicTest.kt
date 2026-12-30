package io.github.steffenbb.lanterntv.phone.logic

import io.github.steffenbb.lanterntv.phone.remote.RemoteKey
import io.github.steffenbb.lanterntv.phone.remote.RemotePadLogic
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The phone remote's round pad: where taps land, how swipes become presses. */
class RemotePadLogicTest {
    private val size = 300f

    @Test
    fun theMiddleIsOkAndTheQuartersAreArrows() {
        assertEquals(RemoteKey.Ok, RemotePadLogic.tap(150f, 150f, size))
        assertEquals(RemoteKey.Ok, RemotePadLogic.tap(150f + 50f, 150f, size))
        assertEquals(RemoteKey.Up, RemotePadLogic.tap(150f, 20f, size))
        assertEquals(RemoteKey.Down, RemotePadLogic.tap(160f, 280f, size))
        assertEquals(RemoteKey.Left, RemotePadLogic.tap(15f, 140f, size))
        assertEquals(RemoteKey.Right, RemotePadLogic.tap(285f, 170f, size))
        // The square's corners are outside the round pad.
        assertNull(RemotePadLogic.tap(2f, 2f, size))
    }

    @Test
    fun aSwipeIsOnePressPerStepAlongItsAxis() {
        val (none, kept) = RemotePadLogic.swipe(30f, 5f, 56f)
        assertEquals(emptyList(), none)
        assertEquals(30f to 5f, kept)

        val (right, rest) = RemotePadLogic.swipe(130f, 20f, 56f)
        assertEquals(listOf(RemoteKey.Right, RemoteKey.Right), right)
        assertEquals(18f to 0f, rest)

        val (up, upRest) = RemotePadLogic.swipe(-10f, -60f, 56f)
        assertEquals(listOf(RemoteKey.Up), up)
        assertEquals(0f to -4f, upRest)

        val (fling, _) = RemotePadLogic.swipe(0f, 900f, 56f)
        assertEquals(RemotePadLogic.MaxStepsPerMove, fling.size)
        assertEquals(RemoteKey.Down, fling.first())
    }
}
