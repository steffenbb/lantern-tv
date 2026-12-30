package io.github.steffenbb.lanterntv.tv.extras

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.api.model.CastMember
import io.github.steffenbb.lanterntv.api.model.CastPanel
import io.github.steffenbb.lanterntv.core.R
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.extras.KnownFromText
import io.github.steffenbb.lanterntv.core.extras.Loadable
import io.github.steffenbb.lanterntv.core.extras.ui.rememberExtrasRepository
import io.github.steffenbb.lanterntv.tv.design.HygButton
import io.github.steffenbb.lanterntv.tv.design.HygButtonKind
import io.github.steffenbb.lanterntv.tv.design.HygText
import io.github.steffenbb.lanterntv.tv.design.TvType
import io.github.steffenbb.lanterntv.tv.design.hygPressable
import io.github.steffenbb.lanterntv.tv.design.rememberFocusState
import io.github.steffenbb.lanterntv.tv.feedback.HygSidePanel
import io.github.steffenbb.lanterntv.tv.rows.Avatar
import kotlinx.coroutines.delay

/** What a recap panel shows: the text once loaded, null when there is none. */
typealias RecapState = Loadable<String?>

/**
 * "Hvad skete der sidst?" in the TV side panel: [season] up to episode
 * [upto] (never past where the user is), loading while Lantern Track writes
 * it. With [onPlay] (offered before playing on after a long pause) it ends
 * with Afspil / Spring over; otherwise with Luk.
 */
@Composable
fun TvRecapPanel(
    seriesId: String,
    season: Int,
    upto: Int,
    awayDays: Long?,
    onDismiss: () -> Unit,
    onPlay: (() -> Unit)? = null,
    onSkip: (() -> Unit)? = null,
) {
    val repository = rememberExtrasRepository()
    var attempt by remember { mutableIntStateOf(0) }
    val state by produceState<RecapState>(
        repository?.cachedRecap(seriesId, season, upto)?.let { Loadable.Ready(it) } ?: Loadable.Loading,
        repository, seriesId, season, upto, attempt,
    ) {
        if (value is Loadable.Ready) return@produceState
        value = Loadable.Loading
        value = repository?.let { Loadable.of(it.recap(seriesId, season, upto)) } ?: Loadable.Failed
    }
    val first = remember { FocusRequester() }
    HygSidePanel(onDismiss = onDismiss, initialFocus = first, width = 440.dp) { close ->
        TvRecapPanelContent(
            state = state,
            season = season,
            upto = upto,
            awayDays = awayDays,
            first = first,
            onPlay = onPlay?.let { play -> { close(); play() } },
            onClose = close,
            onRetry = { attempt++ },
            onSkip = onSkip?.let { skip -> { close(); skip() } } ?: close,
        )
    }
}

@Composable
fun ColumnScope.TvRecapPanelContent(
    state: RecapState,
    season: Int,
    upto: Int,
    awayDays: Long?,
    first: FocusRequester,
    onPlay: (() -> Unit)?,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    onSkip: () -> Unit = onClose,
) {
    HygText(stringResource(R.string.hyg_x_recap_title), TvType.headline, maxLines = 2)
    Spacer(Modifier.height(6.dp))
    HygText(stringResource(R.string.hyg_x_recap_upto, season, upto), TvType.label, LanternColors.accent)
    awayDays?.let { HygText(stringResource(R.string.hyg_x_recap_away, it.toInt()), TvType.label, LanternColors.textMuted) }
    Spacer(Modifier.height(16.dp))
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
        when (state) {
            Loadable.Loading -> HygText(stringResource(R.string.hyg_x_recap_loading), TvType.body, LanternColors.textMuted, maxLines = 3)
            Loadable.Failed -> HygText(stringResource(R.string.hyg_x_recap_failed), TvType.body, LanternColors.textMuted, maxLines = 3)
            is Loadable.Ready -> HygText(state.value ?: stringResource(R.string.hyg_x_recap_none), TvType.body, if (state.value == null) LanternColors.textMuted else LanternColors.text, maxLines = 18)
        }
    }
    Spacer(Modifier.height(20.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (onPlay != null) {
            HygButton(stringResource(R.string.hyg_x_recap_play), onPlay, Modifier.focusRequester(first), icon = Icons.Rounded.PlayArrow, kind = HygButtonKind.Primary, previewKey = "recap:play")
            HygButton(stringResource(R.string.hyg_x_recap_skip), onSkip, previewKey = "recap:skip")
        } else if (state is Loadable.Failed) {
            HygButton(stringResource(R.string.hyg_x_retry), onRetry, Modifier.focusRequester(first), previewKey = "recap:retry")
            HygButton(stringResource(R.string.hyg_x_close), onClose, previewKey = "recap:close")
        } else {
            HygButton(stringResource(R.string.hyg_x_close), onClose, Modifier.focusRequester(first), previewKey = "recap:close")
        }
    }
    LaunchedEffect(state is Loadable.Failed) { repeat(6) { if (runCatching { first.requestFocus() }.getOrDefault(false)) return@LaunchedEffect; delay(32) } }
}

/**
 * "Hvor kender jeg hende fra?": the cast of [titleId] (with [episodeId]'s
 * guest stars) in the TV side panel, people the user has seen before first,
 * each with "Set i Borgen (2022)". OK opens the person ([onPerson]).
 */
@Composable
fun TvCastPanel(titleId: String, episodeId: String?, onDismiss: () -> Unit, onPerson: (String) -> Unit) {
    val repository = rememberExtrasRepository()
    var attempt by remember { mutableIntStateOf(0) }
    val state by produceState<Loadable<CastPanel>>(Loadable.Loading, repository, titleId, episodeId, attempt) {
        value = repository?.let { Loadable.of(it.cast(titleId, episodeId)) } ?: Loadable.Failed
    }
    val first = remember { FocusRequester() }
    HygSidePanel(onDismiss = onDismiss, initialFocus = first, width = 440.dp) { close ->
        TvCastPanelContent(state, first, onPerson = { id -> close(); onPerson(id) }, onRetry = { attempt++ })
    }
}

@Composable
fun ColumnScope.TvCastPanelContent(state: Loadable<CastPanel>, first: FocusRequester, onPerson: (String) -> Unit, onRetry: () -> Unit) {
    HygText(stringResource(R.string.hyg_x_cast_title), TvType.headline)
    HygText(stringResource(R.string.hyg_x_cast_where), TvType.label, LanternColors.textMuted)
    Spacer(Modifier.height(14.dp))
    when (state) {
        Loadable.Loading -> HygText("…", TvType.body, LanternColors.textMuted)
        Loadable.Failed -> {
            HygText(stringResource(R.string.hyg_x_cast_failed), TvType.body, LanternColors.textMuted, maxLines = 2)
            Spacer(Modifier.height(12.dp))
            HygButton(stringResource(R.string.hyg_x_retry), onRetry, Modifier.focusRequester(first), previewKey = "cast:retry")
        }
        is Loadable.Ready -> {
            val people = remember(state.value) { KnownFromText.ordered(state.value.people) }
            if (people.isEmpty()) {
                HygText(stringResource(R.string.hyg_x_cast_empty), TvType.body, LanternColors.textMuted)
            } else {
                LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(people, key = { i, member -> "${member.person.id ?: member.person.name}:$i" }) { i, member ->
                        CastRow(member, if (i == 0) Modifier.focusRequester(first) else Modifier, onPerson)
                    }
                }
                androidx.compose.runtime.LaunchedEffect(people.firstOrNull()?.person?.id, people.firstOrNull()?.person?.name) {
                    androidx.compose.runtime.withFrameNanos { }
                    runCatching { first.requestFocus() }
                }
            }
        }
    }
}

@Composable
private fun CastRow(member: CastMember, modifier: Modifier, onPerson: (String) -> Unit) {
    val person = member.person
    val flag = rememberFocusState("cast:${person.id ?: person.name}")
    val focused = flag.focused
    val content = if (focused) LanternColors.background else LanternColors.text
    val seen = KnownFromText.titles(member.knownFrom, stringResource(R.string.hyg_x_cast_and))
        ?.let { stringResource(R.string.hyg_x_cast_seen_in, it) }
    Row(
        modifier
            .fillMaxWidth()
            .background(if (focused) LanternColors.text else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(12.dp))
            .hygPressable(flag, listOfNotNull(person.name, person.character, seen).joinToString(", "), { person.id?.let(onPerson) })
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Avatar(person.name, person.photo, size = 48.dp)
        Column(Modifier.weight(1f)) {
            HygText(person.name, TvType.meta.copy(fontWeight = FontWeight.SemiBold), content)
            val role = listOfNotNull(person.character, if (member.guest) stringResource(R.string.hyg_x_cast_guest) else null).joinToString(" · ")
            if (role.isNotEmpty()) HygText(role, TvType.label, if (focused) content.copy(alpha = 0.7f) else LanternColors.textMuted)
            if (seen != null) HygText(seen, TvType.label, if (focused) content else LanternColors.accent, maxLines = 2)
        }
    }
}

/** What the TV player is playing, for the Info pane's cast ([TvPlayerCastSection]). */
object LanternTvPlaying {
    var title by androidx.compose.runtime.mutableStateOf<Pair<String, String?>?>(null)
        private set

    /** [seriesId] for an episode (then [contentId] is the episode), else null. */
    fun set(contentId: String, seriesId: String?) {
        val next = if (contentId.isBlank()) null else (seriesId?.takeIf { it.isNotBlank() } ?: contentId) to contentId.takeIf { !seriesId.isNullOrBlank() }
        if (next != title) title = next
    }
}

/**
 * "Hvor kender jeg hende fra?" in the player's Info pane (read only): the
 * playing title's cast, the episode's guest stars first, people the user
 * has seen before with "Set i Borgen (2022)".
 */
@Composable
fun TvPlayerCastSection(most: Int = 8) {
    val (titleId, episodeId) = LanternTvPlaying.title ?: return
    val repository = rememberExtrasRepository() ?: return
    val state by produceState<Loadable<CastPanel>>(Loadable.Loading, repository, titleId, episodeId) {
        value = Loadable.of(repository.cast(titleId, episodeId))
    }
    val people = (state as? Loadable.Ready)?.value?.people?.let(KnownFromText::ordered)?.take(most).orEmpty()
    if (people.isEmpty()) return
    Column(Modifier.padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HygText(stringResource(R.string.hyg_x_cast_where), TvType.label.copy(fontWeight = FontWeight.SemiBold), LanternColors.textMuted)
        val and = stringResource(R.string.hyg_x_cast_and)
        people.forEach { member ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Avatar(member.person.name, member.person.photo, size = 36.dp)
                Column {
                    HygText(listOfNotNull(member.person.name, member.person.character).joinToString(" · "), TvType.label, LanternColors.text)
                    KnownFromText.titles(member.knownFrom, and)?.let {
                        HygText(stringResource(R.string.hyg_x_cast_seen_in, it), TvType.label, LanternColors.accent, maxLines = 2)
                    }
                }
            }
        }
    }
}
