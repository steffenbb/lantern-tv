package io.github.steffenbb.lanterntv.core.diag

import io.github.steffenbb.lanterntv.core.net.LanternApi
import io.github.steffenbb.lanterntv.core.net.getOrNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * A short-lived on-device trace (key presses and focus moves on the TV) sent
 * to lantern-tv-api, where the developer reads it back with the release key.
 *
 * Off unless the server turns it on for this login (`GET /v1/app/flags`
 * `diag`), in every build type. Once on: for [WINDOW_MS], at most [MOST]
 * lines, and only while a Lantern page is in front ([shell]): never on the
 * profile picker, the PIN pad or any other screen of the forked app. Never
 * titles or anything personal beyond card and row ids.
 */
object HygDiag {
    const val WINDOW_MS = 30 * 60 * 1000L
    const val MOST = 2500

    @Volatile private var enabledAtMs = 0L
    private val queue = ConcurrentLinkedQueue<String>()
    private val count = AtomicInteger()
    private val running = AtomicBoolean(false)

    /** Lantern pages in front now (each one adds itself while shown). */
    private val shells = AtomicInteger()

    private val inWindow: Boolean
        get() = enabledAtMs > 0 && System.currentTimeMillis() - enabledAtMs < WINDOW_MS && count.get() < MOST

    /** Whether a line logged now is kept: the server turned it on, the window is open, a Lantern page is in front. */
    val on: Boolean get() = inWindow && shells.get() > 0

    /** A Lantern page came to the front ([shown]) or left it. */
    fun shell(shown: Boolean) {
        if (shown) shells.incrementAndGet() else shells.updateAndGet { (it - 1).coerceAtLeast(0) }
    }

    /** Keeps [line] when [on]; [line] is only built then. */
    inline fun log(line: () -> String) {
        if (on) add(line())
    }

    fun log(line: String) {
        if (on) add(line)
    }

    /** For the player, which is no Lantern page: kept whenever the window is open. */
    inline fun player(line: () -> String) {
        if (inWindowNow) add("player " + line())
    }

    @PublishedApi
    internal val inWindowNow: Boolean get() = inWindow

    @PublishedApi
    internal fun add(line: String) {
        count.incrementAndGet()
        queue += "${System.currentTimeMillis() - enabledAtMs} $line"
    }

    /**
     * Asks the server whether to trace; when it says so, sends what was
     * logged every few seconds while the window is open. Once per process.
     */
    fun start(api: LanternApi, scope: CoroutineScope, device: String) {
        if (!running.compareAndSet(false, true)) return
        scope.launch {
            try {
                if (api.flags().getOrNull()?.diag != true) return@launch
                enabledAtMs = System.currentTimeMillis()
                // The device line goes in whatever screen is in front: it names no one.
                add("start $device")
                while (true) {
                    delay(4_000)
                    val batch = generateSequence { queue.poll() }.take(400).toList()
                    if (batch.isNotEmpty() && !api.sendDiag(batch.joinToString("\n"))) {
                        // In the window: preserve FIFO order by putting unsent lines ahead of newly added ones.
                        if (inWindow) {
                            val newer = generateSequence { queue.poll() }.toList()
                            batch.takeLast(200).forEach { queue += it }
                            newer.forEach { queue += it }
                        } else {
                            queue.clear()
                        }
                    }
                    if (!inWindow && queue.isEmpty()) break
                }
            } finally {
                if (!inWindow) running.set(false)
            }
        }
    }
}
