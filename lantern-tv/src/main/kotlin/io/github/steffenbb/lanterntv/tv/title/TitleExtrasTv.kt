package io.github.steffenbb.lanterntv.tv.title

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import io.github.steffenbb.lanterntv.core.extras.ExtrasRepository
import io.github.steffenbb.lanterntv.core.extras.RecapGate
import io.github.steffenbb.lanterntv.core.extras.ui.rememberExtrasRepository
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import io.github.steffenbb.lanterntv.core.nav.PlayKind
import io.github.steffenbb.lanterntv.core.net.getOrNull
import io.github.steffenbb.lanterntv.tv.extras.TvCastPanel
import io.github.steffenbb.lanterntv.tv.extras.TvRecapPanel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant

/** A recap to show: [season] up to [upto]; [play] set when it stands before playing on. */
data class RecapAsk(val season: Int, val upto: Int, val awayDays: Long?, val play: (() -> Unit)? = null)

/**
 * The title page's wave 4 panels: "Hvad skete der sidst?" (from Mere, and
 * before playing the next episode of a series after more than 14 days away)
 * and "Hvor kender jeg dem fra?" (the cast panel).
 */
@Stable
class TvTitleExtras internal constructor(
    private val contentId: String,
    private val repository: ExtrasRepository?,
    private val scope: CoroutineScope,
) {
    var recap by mutableStateOf<RecapAsk?>(null)
    var castOpen by mutableStateOf(false)

    /** Plays [intent], first offering the recap when an episode of a series follows a long pause. */
    fun play(intent: NavIntent.Play, isSeries: Boolean, play: (NavIntent.Play) -> Unit) {
        val repo = repository
        if (!isSeries || intent.kind != PlayKind.EPISODE || repo == null) return play(intent)
        scope.launch {
            val point = withTimeoutOrNull(1_500) { repo.recapPoint(contentId, force = true).getOrNull() }
            val now = Instant.now()
            val range = point?.let { RecapGate.range(it) }
            if (point != null && range != null && RecapGate.offerBeforePlay(point, now)) {
                recap = RecapAsk(range.first, range.second, RecapGate.daysSince(point, now)) { play(intent) }
            } else {
                play(intent)
            }
        }
    }

    /** "Hvad skete der sidst?" from Mere: [season] (the open tab) up to where the user is in it. */
    fun askRecap(season: Int?, watchedInSeason: Int?) {
        val repo = repository ?: return
        scope.launch {
            val point = repo.recapPoint(contentId).getOrNull() ?: return@launch
            val range = RecapGate.range(point, season, watchedInSeason) ?: RecapGate.range(point) ?: return@launch
            recap = RecapAsk(range.first, range.second, null)
        }
    }

    @Composable
    fun Panels(onPerson: (String) -> Unit) {
        recap?.let { ask ->
            TvRecapPanel(contentId, ask.season, ask.upto, ask.awayDays, onDismiss = { recap = null }, onPlay = ask.play)
        }
        if (castOpen) TvCastPanel(contentId, null, onDismiss = { castOpen = false }, onPerson = onPerson)
    }
}

@Composable
fun rememberTvTitleExtras(contentId: String): TvTitleExtras {
    val repository = rememberExtrasRepository()
    val scope = rememberCoroutineScope()
    return remember(contentId, repository) { TvTitleExtras(contentId, repository, scope) }
}
