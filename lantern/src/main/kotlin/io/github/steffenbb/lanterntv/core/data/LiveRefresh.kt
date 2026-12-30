package io.github.steffenbb.lanterntv.core.data

import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.PlaybackEvent
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.core.net.LanternApi
import io.github.steffenbb.lanterntv.core.net.playback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Titles finished on this device since the pages were fetched (or answered
 * in "Blev du færdig?"). Pages leave
 * them out at once ([withoutFinished]), before the server's next answer
 * (which leaves them out too) arrives. Emptied on a profile switch.
 */
class FinishedTitles(profile: ProfileScopeTracker? = null) {
    private val _ids = MutableStateFlow<Set<String>>(emptySet())
    val ids: StateFlow<Set<String>> = _ids.asStateFlow()

    init {
        profile?.onChange { _, _ -> _ids.value = emptySet() }
    }

    fun add(id: String) = _ids.update { it + id }

    /** Takes [id] back (an answer the server refused). */
    fun remove(id: String) = _ids.update { it - id }

    companion object {
        /**
         * [rows] without the cards of [finished]: a card whose id, or whose
         * Play action's id (a series' next episode in "Fortsæt"), was
         * finished. Rows left empty go, unless deferred.
         */
        fun withoutFinished(rows: List<Row>, finished: Set<String>): List<Row> {
            if (finished.isEmpty()) return rows
            return rows.mapNotNull { row ->
                val items = row.items.filterNot { isFinished(it, finished, row.style == Style.CONTINUE) }
                when {
                    items.size == row.items.size -> row
                    items.isEmpty() && !row.deferred -> null
                    else -> row.copy(items = items)
                }
            }
        }

        fun isFinished(card: Card, finished: Set<String>, byPlayId: Boolean = true): Boolean =
            card.id in finished || (byPlayId && (card.action as? Action.Play)?.id?.let { it in finished } == true)
    }
}

/**
 * Keeps pages live:
 *
 * - Silo's home socket ([HomeRealtimeCoordinator.refreshSignals], given as
 *   [signals]) revalidates the pages on screen, from the first Lantern
 *   page on ([ensureStarted]; nothing listens before a page is shown);
 * - [playbackEnded] (the player closed) tells lantern-tv-api (which drops the
 *   profile's cached pages), leaves a finished title out of every row at
 *   once, and revalidates the pages on screen. Plays started from a page's
 *   tiles or hero (the navigators: [playbackStarted] with the id) are
 *   reported when a page shows again ([returnedFromPlayer]), with the
 *   position the app's own playback record holds ([localProgress]);
 * - pages poll their version on resume ([PageRepository.resume]).
 */
class LiveRefresh(
    private val api: LanternApi,
    private val pages: PageRepository,
    private val finished: FinishedTitles,
    private val scope: CoroutineScope,
    /** The app's own record of where playback of an id stopped (position, duration), when it has one. */
    private val localProgress: (suspend (String) -> Pair<Long?, Long?>?)? = null,
    /** The home socket's refresh signals, looked up when the first page shows. */
    private val signals: () -> Flow<Unit>? = { null },
) {
    private var job: Job? = null

    private val started = java.util.concurrent.atomic.AtomicInteger()

    /** The title a navigator started playing, not reported yet. */
    private val playing = java.util.concurrent.atomic.AtomicReference<String?>(null)

    /** How many times playback started in this app session; a page that saw fewer fetches again on resume. */
    val playbacks: Int get() = started.get()

    /** Starts listening to the home socket's signals, once; the first Lantern page calls it. */
    @Synchronized
    fun ensureStarted() {
        if (job != null) return
        val flow = runCatching { signals() }
            .onFailure { io.github.steffenbb.lanterntv.core.log.HygLog.w("LanternLive", "No home socket signals", it) }
            .getOrNull() ?: return
        job = scope.launch { flow.collect { pages.invalidate() } }
    }

    /** Starts listening to [signals]; once. */
    @Synchronized
    fun start(signals: Flow<Unit>?) {
        if (job != null || signals == null) return
        job = scope.launch { signals.collect { pages.invalidate() } }
    }

    /**
     * The app started playing something: pages fetch again when they resume
     * ([playbacks]). With [contentId] (a navigator's play from a tile or the
     * hero), where it stopped is reported when a page shows again.
     */
    fun playbackStarted(contentId: String? = null) {
        started.incrementAndGet()
        if (contentId != null) playing.set(contentId)
    }

    /**
     * A Lantern page shows again after playback: the title a navigator
     * started (if not reported already, e.g. by its title page) is reported
     * as [playbackEnded], with the position the app recorded.
     */
    fun returnedFromPlayer() {
        val id = playing.getAndSet(null) ?: return
        scope.launch {
            val local = localProgress?.let { read ->
                runCatching { read(id) }
                    .onFailure { io.github.steffenbb.lanterntv.core.log.HygLog.w("LanternLive", "No local position for $id", it) }
                    .getOrNull()
            }
            playbackEnded(id, local?.first, local?.second)
        }
    }

    /**
     * Playback of [contentId] stopped at [positionSeconds] of
     * [durationSeconds]; [finished] (or past [FINISHED_SHARE] of the
     * duration) counts it as seen.
     */
    fun playbackEnded(contentId: String, positionSeconds: Long? = null, durationSeconds: Long? = null, finished: Boolean? = null) {
        // Reported now (the title page does it itself): not again when a page shows.
        playing.compareAndSet(contentId, null)
        val done = finished ?: isFinished(positionSeconds, durationSeconds)
        if (done) this.finished.add(contentId)
        scope.launch {
            api.playback(listOf(PlaybackEvent(contentId, if (done) "finished" else "progress", positionSeconds, durationSeconds)))
            pages.invalidate()
        }
    }

    companion object {
        const val FINISHED_SHARE = 0.92

        fun isFinished(positionSeconds: Long?, durationSeconds: Long?): Boolean {
            if (positionSeconds == null || durationSeconds == null || durationSeconds <= 0) return false
            return positionSeconds.toDouble() / durationSeconds >= FINISHED_SHARE
        }
    }
}
