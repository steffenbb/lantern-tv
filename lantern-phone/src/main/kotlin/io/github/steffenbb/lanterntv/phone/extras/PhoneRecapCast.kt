package io.github.steffenbb.lanterntv.phone.extras

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.api.model.CastMember
import io.github.steffenbb.lanterntv.api.model.CastPanel
import io.github.steffenbb.lanterntv.core.R
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.extras.ExtrasRepository
import io.github.steffenbb.lanterntv.core.extras.KnownFromText
import io.github.steffenbb.lanterntv.core.extras.Loadable
import io.github.steffenbb.lanterntv.core.extras.RecapGate
import io.github.steffenbb.lanterntv.core.extras.ui.rememberExtrasRepository
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import io.github.steffenbb.lanterntv.core.nav.PlayKind
import io.github.steffenbb.lanterntv.core.net.getOrNull
import io.github.steffenbb.lanterntv.phone.ui.Avatar
import io.github.steffenbb.lanterntv.phone.ui.Gutter
import io.github.steffenbb.lanterntv.phone.ui.HygSheet
import io.github.steffenbb.lanterntv.phone.ui.PrimaryButton
import io.github.steffenbb.lanterntv.phone.ui.SecondaryButton
import io.github.steffenbb.lanterntv.phone.ui.Type
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant

/** "Hvad skete der sidst?" in a sheet: loading, the text (or none), Afspil / Spring over before playing on. */
@Composable
fun ColumnScope.PhoneRecapSheetContent(
    state: Loadable<String?>,
    season: Int,
    upto: Int,
    awayDays: Long?,
    onPlay: (() -> Unit)?,
    onClose: () -> Unit,
    onRetry: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Gutter).padding(bottom = 16.dp)) {
        Text(stringResource(R.string.hyg_x_recap_title), style = Type.headline, color = LanternColors.text)
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.hyg_x_recap_upto, season, upto), style = Type.meta, color = LanternColors.accent)
        awayDays?.let { Text(stringResource(R.string.hyg_x_recap_away, it.toInt()), style = Type.meta, color = LanternColors.textMuted) }
        Spacer(Modifier.height(14.dp))
        Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
            when (state) {
                Loadable.Loading -> Text(stringResource(R.string.hyg_x_recap_loading), style = Type.body, color = LanternColors.textMuted)
                Loadable.Failed -> Text(stringResource(R.string.hyg_x_recap_failed), style = Type.body, color = LanternColors.textMuted)
                is Loadable.Ready -> Text(
                    state.value ?: stringResource(R.string.hyg_x_recap_none),
                    style = Type.body,
                    color = if (state.value == null) LanternColors.textMuted else LanternColors.text,
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            when {
                onPlay != null -> {
                    PrimaryButton(stringResource(R.string.hyg_x_recap_play), Icons.Rounded.PlayArrow, onPlay)
                    SecondaryButton(stringResource(R.string.hyg_x_recap_skip), onPlay)
                }
                state is Loadable.Failed -> {
                    SecondaryButton(stringResource(R.string.hyg_x_retry), onRetry)
                    SecondaryButton(stringResource(R.string.hyg_x_close), onClose)
                }
                else -> SecondaryButton(stringResource(R.string.hyg_x_close), onClose)
            }
        }
    }
}

/** "Hvor kender jeg dem fra?" in a sheet: people the user has seen before first, each with "Set i …". */
@Composable
fun ColumnScope.PhoneCastSheetContent(state: Loadable<CastPanel>, onPerson: (String) -> Unit, onRetry: () -> Unit) {
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
        Text(stringResource(R.string.hyg_x_cast_title), style = Type.headline, color = LanternColors.text, modifier = Modifier.padding(horizontal = Gutter))
        Text(stringResource(R.string.hyg_x_cast_where), style = Type.meta, color = LanternColors.textMuted, modifier = Modifier.padding(horizontal = Gutter))
        Spacer(Modifier.height(10.dp))
        when (state) {
            Loadable.Loading -> Text("…", style = Type.body, color = LanternColors.textMuted, modifier = Modifier.padding(horizontal = Gutter))
            Loadable.Failed -> Column(Modifier.padding(horizontal = Gutter)) {
                Text(stringResource(R.string.hyg_x_cast_failed), style = Type.body, color = LanternColors.textMuted)
                Spacer(Modifier.height(8.dp))
                SecondaryButton(stringResource(R.string.hyg_x_retry), onRetry)
            }
            is Loadable.Ready -> {
                val people = remember(state.value) { KnownFromText.ordered(state.value.people) }
                if (people.isEmpty()) {
                    Text(stringResource(R.string.hyg_x_cast_empty), style = Type.body, color = LanternColors.textMuted, modifier = Modifier.padding(horizontal = Gutter))
                } else {
                    Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                        people.forEach { PhoneCastRow(it, onPerson) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhoneCastRow(member: CastMember, onPerson: (String) -> Unit) {
    val person = member.person
    val seen = KnownFromText.titles(member.knownFrom, stringResource(R.string.hyg_x_cast_and))?.let { stringResource(R.string.hyg_x_cast_seen_in, it) }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = person.id != null, role = Role.Button) { person.id?.let(onPerson) }
            .padding(horizontal = Gutter, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(person.name, person.photo, 48.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(person.name, style = Type.body.copy(fontWeight = FontWeight.SemiBold), color = LanternColors.text)
            val role = listOfNotNull(person.character, if (member.guest) stringResource(R.string.hyg_x_cast_guest) else null).joinToString(" · ")
            if (role.isNotEmpty()) Text(role, style = Type.meta, color = LanternColors.textMuted)
            if (seen != null) Text(seen, style = Type.meta, color = LanternColors.accent)
        }
    }
}

/** A recap to show: [season] up to [upto]; [play] set when it stands before playing on. */
data class PhoneRecapAsk(val season: Int, val upto: Int, val awayDays: Long?, val play: (() -> Unit)? = null)

/**
 * The phone title page's wave 4 sheets: the recap (from Mere, and before
 * playing on after more than 14 days away) and the cast.
 */
@Stable
class PhoneTitleExtras internal constructor(
    private val contentId: String,
    private val repository: ExtrasRepository?,
    private val scope: CoroutineScope,
) {
    var recap by mutableStateOf<PhoneRecapAsk?>(null)
    var castOpen by mutableStateOf(false)

    fun play(intent: NavIntent.Play, isSeries: Boolean, play: (NavIntent.Play) -> Unit) {
        val repo = repository
        if (!isSeries || intent.kind != PlayKind.EPISODE || repo == null) return play(intent)
        scope.launch {
            val point = withTimeoutOrNull(1_500) { repo.recapPoint(contentId, force = true).getOrNull() }
            val now = Instant.now()
            val range = point?.let { RecapGate.range(it) }
            if (point != null && range != null && RecapGate.offerBeforePlay(point, now)) {
                recap = PhoneRecapAsk(range.first, range.second, RecapGate.daysSince(point, now)) { play(intent) }
            } else {
                play(intent)
            }
        }
    }

    fun askRecap(season: Int?, watchedInSeason: Int?) {
        val repo = repository ?: return
        scope.launch {
            val point = repo.recapPoint(contentId).getOrNull() ?: return@launch
            val range = RecapGate.range(point, season, watchedInSeason) ?: RecapGate.range(point) ?: return@launch
            recap = PhoneRecapAsk(range.first, range.second, null)
        }
    }

    @Composable
    fun Sheets(onPerson: (String) -> Unit) {
        recap?.let { ask ->
            var attempt by remember { mutableIntStateOf(0) }
            val state by produceState<Loadable<String?>>(
                repository?.cachedRecap(contentId, ask.season, ask.upto)?.let { Loadable.Ready(it) } ?: Loadable.Loading,
                ask, attempt,
            ) {
                if (value is Loadable.Ready) return@produceState
                value = Loadable.Loading
                value = repository?.let { Loadable.of(it.recap(contentId, ask.season, ask.upto)) } ?: Loadable.Failed
            }
            HygSheet(onDismiss = { recap = null }) {
                PhoneRecapSheetContent(
                    state, ask.season, ask.upto, ask.awayDays,
                    onPlay = ask.play?.let { play -> { recap = null; play() } },
                    onClose = { recap = null },
                    onRetry = { attempt++ },
                )
            }
        }
        if (castOpen) {
            var attempt by remember { mutableIntStateOf(0) }
            val state by produceState<Loadable<CastPanel>>(Loadable.Loading, attempt) {
                value = repository?.let { Loadable.of(it.cast(contentId, null)) } ?: Loadable.Failed
            }
            HygSheet(onDismiss = { castOpen = false }) {
                PhoneCastSheetContent(state, onPerson = { castOpen = false; onPerson(it) }, onRetry = { attempt++ })
            }
        }
    }
}

@Composable
fun rememberPhoneTitleExtras(contentId: String): PhoneTitleExtras {
    val repository = rememberExtrasRepository()
    val scope = rememberCoroutineScope()
    return remember(contentId, repository) { PhoneTitleExtras(contentId, repository, scope) }
}

/** The cast sheet on its own (the remote while casting): [titleId], with [episodeId]'s guest stars. */
@Composable
fun PhoneCastSheet(titleId: String, episodeId: String?, onDismiss: () -> Unit, onPerson: (String) -> Unit) {
    val repository = rememberExtrasRepository()
    var attempt by remember { mutableIntStateOf(0) }
    val state by produceState<Loadable<CastPanel>>(Loadable.Loading, repository, titleId, episodeId, attempt) {
        value = repository?.let { Loadable.of(it.cast(titleId, episodeId)) } ?: Loadable.Failed
    }
    HygSheet(onDismiss = onDismiss) { PhoneCastSheetContent(state, onPerson, onRetry = { attempt++ }) }
}
