package io.github.steffenbb.lanterntv.phone.title

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.Episode
import io.github.steffenbb.lanterntv.api.model.FriendRef
import io.github.steffenbb.lanterntv.api.model.TitleDetail
import io.github.steffenbb.lanterntv.api.model.TrackStatus
import io.github.steffenbb.lanterntv.api.model.TrackingState
import io.github.steffenbb.lanterntv.api.model.UserList
import io.github.steffenbb.lanterntv.core.R as CoreR
import io.github.steffenbb.lanterntv.core.data.PlaybackChoice
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.ui.TitleMedia
import io.github.steffenbb.lanterntv.phone.feedback.SheetCardHeader
import io.github.steffenbb.lanterntv.phone.ui.Avatar
import io.github.steffenbb.lanterntv.phone.ui.Gutter
import io.github.steffenbb.lanterntv.phone.ui.PrimaryButton
import io.github.steffenbb.lanterntv.phone.ui.SecondaryButton
import io.github.steffenbb.lanterntv.phone.ui.Skeleton
import io.github.steffenbb.lanterntv.phone.ui.Type

// The title page's own sheets (phone): everything the forked client's title
// page offered, drawn by Lantern.

/** A sheet row: icon, text, an optional hint or state on the right. */
@Composable
internal fun TitleSheetAction(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
    hint: String? = null,
    active: Boolean = false,
    enabled: Boolean = true,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .combinedClickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = Gutter, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = when { !enabled -> LanternColors.textFaint; active -> LanternColors.accent; else -> LanternColors.text }, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(18.dp))
        Text(
            text,
            style = Type.body.copy(fontWeight = FontWeight.Medium),
            color = if (enabled) LanternColors.text else LanternColors.textFaint,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (hint != null) {
            Spacer(Modifier.width(8.dp))
            Text(hint, style = Type.meta, color = if (active) LanternColors.accent else LanternColors.textFaint, maxLines = 1)
        }
    }
}

@Composable
private fun SheetDivider() {
    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(1.dp).background(LanternColors.outline.copy(alpha = 0.6f)))
}

@Composable
private fun SheetTitle(text: String) {
    Text(text, style = Type.rowTitle, color = LanternColors.text, modifier = Modifier.padding(horizontal = Gutter, vertical = 8.dp))
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = Type.label.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp),
        color = LanternColors.textMuted,
        modifier = Modifier.padding(start = Gutter, end = Gutter, top = 14.dp, bottom = 4.dp),
    )
}

/** What the "Mere" sheet can do. */
interface TitleMoreActions {
    fun markWatched(watched: Boolean) {}
    fun status() {}
    fun audio() {}
    fun recommend() {}
    fun lists() {}
    fun follow() {}
    fun removeFromContinue() {}
    fun spoilers(on: Boolean) {}
    fun playFromStart() {}
    /** "Hvad skete der sidst?" (series the user has started). */
    fun recap() {}
    /** "Hvor kender jeg dem fra?": the cast sheet. */
    fun cast() {}
}

/** Everything else a title offers, as rows. Platform features come from [LocalTitlePlatform]. */
@Composable
fun TitleMoreSheetContent(
    card: Card,
    detail: TitleDetail,
    watched: Boolean,
    statusLabel: String?,
    following: Boolean,
    canResume: Boolean,
    spoilerProtection: Boolean,
    download: PlatformAction?,
    watchParty: PlatformAction?,
    actions: TitleMoreActions,
    modifier: Modifier = Modifier,
    showOnTv: PlatformAction? = null,
    /** Wave 4: offer "Hvad skete der sidst?" (a series the user has started). */
    canRecap: Boolean = false,
    /** Wave 4: offer "Hvor kender jeg dem fra?". */
    canCast: Boolean = false,
) {
    val series = card.kind == io.github.steffenbb.lanterntv.api.model.CardKind.SERIES
    Column(modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp).verticalScroll(rememberScrollState())) {
        SheetCardHeader(card)
        SheetDivider()
        if (canResume) {
            TitleSheetAction(Icons.Rounded.Replay, stringResource(CoreR.string.hyg_tw_play_from_start), onClick = actions::playFromStart)
        }
        TitleSheetAction(
            if (watched) Icons.Rounded.RemoveCircleOutline else Icons.Rounded.TaskAlt,
            stringResource(
                when {
                    series && watched -> CoreR.string.hyg_tw_mark_series_unwatched
                    series -> CoreR.string.hyg_tw_mark_series_watched
                    watched -> CoreR.string.hyg_tw_mark_unwatched
                    else -> CoreR.string.hyg_tw_mark_watched
                },
            ),
            onClick = { actions.markWatched(!watched) },
        )
        if (canRecap) TitleSheetAction(Icons.Rounded.History, stringResource(CoreR.string.hyg_x_recap_title), onClick = actions::recap)
        if (canCast) TitleSheetAction(Icons.Rounded.Face, stringResource(CoreR.string.hyg_x_cast_where), onClick = actions::cast)
        TitleSheetAction(Icons.Rounded.Timeline, stringResource(CoreR.string.hyg_tw_status), onClick = actions::status, hint = statusLabel)
        if (TitleMedia.hasChoices(detail)) {
            TitleSheetAction(Icons.Rounded.Subtitles, stringResource(CoreR.string.hyg_tw_audio_subtitles), onClick = actions::audio)
        }
        download?.let { TitleSheetAction(Icons.Rounded.Download, it.label, onClick = it.onClick, hint = it.state, active = it.active) }
        watchParty?.let { TitleSheetAction(Icons.Rounded.Groups, it.label, onClick = it.onClick, hint = it.state) }
        showOnTv?.let { TitleSheetAction(Icons.Rounded.Tv, it.label, onClick = it.onClick, hint = it.state) }
        TitleSheetAction(Icons.AutoMirrored.Rounded.Send, stringResource(CoreR.string.hyg_tw_recommend), onClick = actions::recommend)
        TitleSheetAction(Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(CoreR.string.hyg_tw_add_to_list), onClick = actions::lists)
        if (series || !detail.inSilo || following) {
            TitleSheetAction(
                if (following) Icons.Rounded.NotificationsActive else Icons.Rounded.Notifications,
                stringResource(if (following) CoreR.string.hyg_tw_following else CoreR.string.hyg_tw_follow),
                onClick = actions::follow,
                active = following,
            )
        }
        if (canResume) {
            TitleSheetAction(Icons.Rounded.VisibilityOff, stringResource(CoreR.string.hyg_tw_remove_continue), onClick = actions::removeFromContinue)
        }
        if (series) {
            SheetDivider()
            SwitchRow(
                stringResource(CoreR.string.hyg_tw_spoiler_setting),
                stringResource(CoreR.string.hyg_tw_spoiler_setting_hint),
                spoilerProtection,
                actions::spoilers,
            )
        }
    }
}

@Composable
internal fun SwitchRow(text: String, hint: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(role = Role.Switch, onClick = { onChange(!checked) })
            .padding(horizontal = Gutter, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text, style = Type.body.copy(fontWeight = FontWeight.Medium), color = LanternColors.text)
            hint?.let { Text(it, style = Type.meta, color = LanternColors.textFaint) }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = LanternColors.accent,
                checkedThumbColor = LanternColors.onAccent,
                uncheckedTrackColor = LanternColors.surface2,
                uncheckedBorderColor = LanternColors.outline,
                uncheckedThumbColor = LanternColors.textMuted,
            ),
        )
    }
}

/** "Lyd og undertekster": version (edition), audio track and subtitle track (incl. Fra). */
@Composable
fun AudioSheetContent(detail: TitleDetail, choice: PlaybackChoice?, onChoose: (PlaybackChoice?) -> Unit, modifier: Modifier = Modifier) {
    val version = TitleMedia.version(detail, choice)
    val current = choice ?: PlaybackChoice()
    Column(modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp).verticalScroll(rememberScrollState())) {
        SheetTitle(stringResource(CoreR.string.hyg_tw_audio_subtitles))
        if (detail.versions.size > 1) {
            SectionLabel(stringResource(CoreR.string.hyg_tw_version))
            detail.versions.forEach { v ->
                val label = listOfNotNull(v.edition, v.label.takeIf { it != v.edition }).joinToString(" · ")
                ChoiceRow(label, selected = v.fileId == version?.fileId, hint = v.sizeBytes?.let(::sizeLabel)) {
                    // Tracks belong to a file: a new version starts from its own defaults.
                    onChoose(PlaybackChoice(fileId = v.fileId))
                }
            }
        }
        val audio = version?.audio.orEmpty()
        if (audio.isNotEmpty()) {
            SectionLabel(stringResource(CoreR.string.hyg_tw_audio))
            ChoiceRow(stringResource(CoreR.string.hyg_tw_automatic), selected = current.audioIndex == null) { onChoose(current.copy(audioIndex = null)) }
            audio.forEach { track ->
                ChoiceRow(track.label, selected = current.audioIndex == track.index) {
                    onChoose(current.copy(fileId = current.fileId ?: version?.fileId, audioIndex = track.index))
                }
            }
        }
        val subtitles = version?.subtitles.orEmpty()
        SectionLabel(stringResource(CoreR.string.hyg_tw_subtitles))
        ChoiceRow(stringResource(CoreR.string.hyg_tw_automatic), selected = current.subtitleIndex == null) { onChoose(current.copy(subtitleIndex = null)) }
        ChoiceRow(stringResource(CoreR.string.hyg_tw_off), selected = current.subtitleIndex == PlaybackChoice.SUBTITLES_OFF) {
            onChoose(current.copy(subtitleIndex = PlaybackChoice.SUBTITLES_OFF))
        }
        subtitles.forEach { track ->
            ChoiceRow(track.label, selected = current.subtitleIndex == track.index) {
                onChoose(current.copy(fileId = current.fileId ?: version?.fileId, subtitleIndex = track.index))
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            stringResource(CoreR.string.hyg_tw_choice_remembered),
            style = Type.meta,
            color = LanternColors.textFaint,
            modifier = Modifier.padding(horizontal = Gutter),
        )
        if (choice != null && !choice.isEmpty) {
            Spacer(Modifier.height(10.dp))
            SecondaryButton(stringResource(CoreR.string.hyg_tw_reset_choice), onClick = { onChoose(null) }, modifier = Modifier.padding(horizontal = Gutter))
        }
    }
}

@Composable
private fun ChoiceRow(text: String, selected: Boolean, hint: String? = null, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .combinedClickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = Gutter, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            null,
            tint = if (selected) LanternColors.accent else LanternColors.textFaint,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(14.dp))
        Text(text, style = Type.body, color = LanternColors.text, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        hint?.let { Text(it, style = Type.meta, color = LanternColors.textFaint) }
    }
}

private fun sizeLabel(bytes: Long): String {
    val gb = bytes / 1_000_000_000.0
    return if (gb >= 1) String.format(java.util.Locale.getDefault(), "%.1f GB", gb) else String.format(java.util.Locale.getDefault(), "%d MB", bytes / 1_000_000)
}

/** The status names, as the website has them. */
@Composable
fun statusLabel(status: TrackStatus): String = stringResource(
    when (status) {
        TrackStatus.WATCHING -> CoreR.string.hyg_tw_status_watching
        TrackStatus.COMPLETED -> CoreR.string.hyg_tw_status_completed
        TrackStatus.PAUSED -> CoreR.string.hyg_tw_status_paused
        TrackStatus.DROPPED -> CoreR.string.hyg_tw_status_dropped
        TrackStatus.PLANNING -> CoreR.string.hyg_tw_status_planning
    },
)

/** Status (Ser nu, Set, Sat på pause, Droppet, Vil se) and how far the person is. */
@Composable
fun StatusSheetContent(tracking: TrackingState?, onStatus: (TrackStatus) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
        SheetTitle(stringResource(CoreR.string.hyg_tw_status))
        val progress = tracking?.progress
        val total = tracking?.progressTotal
        if (progress != null && total != null && total > 1) {
            Text(stringResource(CoreR.string.hyg_tw_progress, progress, total), style = Type.meta, color = LanternColors.textMuted, modifier = Modifier.padding(horizontal = Gutter))
            Spacer(Modifier.height(6.dp))
        }
        TrackStatus.entries.forEach { status ->
            ChoiceRow(statusLabel(status), selected = tracking?.status == status) { onStatus(status) }
        }
        if (tracking?.tracked != true) {
            Text(stringResource(CoreR.string.hyg_tw_not_tracked), style = Type.meta, color = LanternColors.textFaint, modifier = Modifier.padding(horizontal = Gutter, vertical = 8.dp))
        }
    }
}

/** "Anbefal til en ven": pick a friend, add a note, send. [friends] null while loading. */
@Composable
fun RecommendSheetContent(card: Card, friends: List<FriendRef>?, onSend: (FriendRef, String?) -> Unit, modifier: Modifier = Modifier) {
    var chosen by remember { mutableStateOf<FriendRef?>(null) }
    var note by remember { mutableStateOf("") }
    Column(modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
        SheetCardHeader(card, subtitle = stringResource(CoreR.string.hyg_tw_recommend))
        SheetDivider()
        when {
            friends == null -> Column(Modifier.padding(horizontal = Gutter, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(3) { Skeleton(Modifier.fillMaxWidth().height(40.dp), RoundedCornerShape(8.dp)) }
            }
            friends.isEmpty() -> Text(stringResource(CoreR.string.hyg_tw_no_friends), style = Type.body, color = LanternColors.textMuted, modifier = Modifier.padding(Gutter))
            else -> {
                Column(Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState())) {
                    friends.forEach { friend ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .combinedClickable(role = Role.RadioButton, onClick = { chosen = friend })
                                .padding(horizontal = Gutter, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Avatar(friend.name, friend.avatar, 36.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(friend.name, style = Type.body.copy(fontWeight = FontWeight.Medium), color = LanternColors.text)
                                Text("@" + friend.username, style = Type.meta, color = LanternColors.textFaint)
                            }
                            if (chosen == friend) Icon(Icons.Rounded.CheckCircle, null, tint = LanternColors.accent, modifier = Modifier.size(22.dp))
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                InputField(note, { note = it.take(200) }, stringResource(CoreR.string.hyg_tw_recommend_note), Modifier.padding(horizontal = Gutter))
                Spacer(Modifier.height(12.dp))
                PrimaryButton(
                    stringResource(CoreR.string.hyg_tw_send),
                    Icons.AutoMirrored.Rounded.Send,
                    onClick = { chosen?.let { onSend(it, note) } },
                    enabled = chosen != null,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Gutter),
                )
            }
        }
    }
}

/** "Tilføj til liste": the person's lists with a tick where the title is, and "Ny liste". [lists] null while loading. */
@Composable
fun ListsSheetContent(
    card: Card,
    lists: List<UserList>?,
    onToggle: (UserList, Boolean) -> Unit,
    onCreate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var name by remember { mutableStateOf("") }
    Column(modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
        SheetCardHeader(card, subtitle = stringResource(CoreR.string.hyg_tw_add_to_list))
        SheetDivider()
        when {
            lists == null -> Column(Modifier.padding(horizontal = Gutter, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(3) { Skeleton(Modifier.fillMaxWidth().height(40.dp), RoundedCornerShape(8.dp)) }
            }
            lists.isEmpty() -> Text(stringResource(CoreR.string.hyg_tw_no_lists), style = Type.body, color = LanternColors.textMuted, modifier = Modifier.padding(Gutter))
            else -> Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                lists.forEach { list ->
                    val on = list.contains == true
                    val editable = list.editable && !list.smart
                    TitleSheetAction(
                        if (on) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        list.name,
                        onClick = { onToggle(list, !on) },
                        hint = list.count.toString(),
                        active = on,
                        enabled = editable,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.padding(horizontal = Gutter), verticalAlignment = Alignment.CenterVertically) {
            InputField(name, { name = it.take(80) }, stringResource(CoreR.string.hyg_tw_new_list_name), Modifier.weight(1f))
            Spacer(Modifier.width(10.dp))
            SecondaryButton(
                stringResource(CoreR.string.hyg_tw_create),
                icon = Icons.Rounded.Add,
                onClick = {
                    if (name.isNotBlank()) {
                        onCreate(name)
                        name = ""
                    }
                },
            )
        }
    }
}

@Composable
private fun InputField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .background(LanternColors.surface2, RoundedCornerShape(12.dp))
            .border(1.dp, LanternColors.outline, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) Text(placeholder, style = Type.body, color = LanternColors.textFaint)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            textStyle = Type.body.copy(color = LanternColors.text),
            cursorBrush = SolidColor(LanternColors.accent),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** A season's menu: all seen or unseen, download the season. */
@Composable
fun SeasonSheetContent(
    seasonLabel: String,
    season: Int,
    allWatched: Boolean,
    download: PlatformAction?,
    onMark: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
        SheetTitle(seasonLabel)
        TitleSheetAction(
            if (allWatched) Icons.Rounded.RemoveCircleOutline else Icons.Rounded.TaskAlt,
            stringResource(if (allWatched) CoreR.string.hyg_tw_mark_season_unwatched else CoreR.string.hyg_tw_mark_season_watched, season),
            onClick = { onMark(!allWatched) },
        )
        download?.let { TitleSheetAction(Icons.Rounded.Download, it.label, onClick = it.onClick, hint = it.state, active = it.active) }
    }
}

/** An episode's menu (long-press): play, download, seen or unseen, show despite spoiler protection. */
@Composable
fun EpisodeSheetContent(
    episode: Episode,
    title: String,
    hidden: Boolean,
    onPlay: () -> Unit,
    onMark: (Boolean) -> Unit,
    onReveal: () -> Unit,
    modifier: Modifier = Modifier,
    download: PlatformAction? = null,
) {
    Column(modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
        SheetTitle(title)
        TitleSheetAction(Icons.Rounded.PlayArrow, stringResource(CoreR.string.hyg_play), onClick = onPlay)
        download?.let { TitleSheetAction(Icons.Rounded.Download, it.label, onClick = it.onClick, hint = it.state, active = it.active) }
        TitleSheetAction(
            if (episode.watched) Icons.Rounded.RemoveCircleOutline else Icons.Rounded.Check,
            stringResource(if (episode.watched) CoreR.string.hyg_tw_mark_unwatched else CoreR.string.hyg_tw_mark_watched),
            onClick = { onMark(!episode.watched) },
        )
        if (hidden) TitleSheetAction(Icons.Rounded.Visibility, stringResource(CoreR.string.hyg_tw_spoiler_hidden), onClick = onReveal)
    }
}

