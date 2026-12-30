package io.github.steffenbb.lanterntv.tv.title

import io.github.steffenbb.lanterntv.tv.design.hygFocusRestorer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.api.model.BrandRef
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Episode
import io.github.steffenbb.lanterntv.api.model.FriendRef
import io.github.steffenbb.lanterntv.api.model.TitleDetail
import io.github.steffenbb.lanterntv.api.model.TrackStatus
import io.github.steffenbb.lanterntv.api.model.TrackingState
import io.github.steffenbb.lanterntv.api.model.UserList
import io.github.steffenbb.lanterntv.core.R
import io.github.steffenbb.lanterntv.core.data.PlaybackChoice
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.ui.TitleMedia
import io.github.steffenbb.lanterntv.tv.design.HygArtwork
import io.github.steffenbb.lanterntv.tv.design.HygChip
import io.github.steffenbb.lanterntv.tv.design.HygIcon
import io.github.steffenbb.lanterntv.tv.design.HygText
import io.github.steffenbb.lanterntv.tv.design.TvType
import io.github.steffenbb.lanterntv.tv.design.hygFocusFrame
import io.github.steffenbb.lanterntv.tv.design.hygPressable
import io.github.steffenbb.lanterntv.tv.design.rememberFocusState
import io.github.steffenbb.lanterntv.tv.feedback.PanelAction

// The TV title page's own panels: what the forked client's title page and
// "Flere valg" offered, drawn by Lantern.

/** What the TV title page plays in a Watch Party: Silo's ids and what to show. */
@Immutable
data class TvPlatformItem(
    val contentId: String,
    /** "movie" or "episode". */
    val type: String,
    val title: String,
    val subtitle: String? = null,
    val posterUrl: String? = null,
    val fileId: Int? = null,
)

/** A feature of the app offered on the title page. */
@Immutable
data class TvPlatformAction(val label: String, val hint: String?, val onClick: () -> Unit)

/**
 * The TV app's own features from the Lantern title page: Watch Party (its
 * hosting flow). [Effects] runs its confirmations and navigation and must be
 * composed for the page's whole life.
 */
@Stable
interface TvTitlePlatform {
    @Composable
    fun watchParty(item: TvPlatformItem): TvPlatformAction? = null

    @Composable
    fun Effects() {}

    object None : TvTitlePlatform
}

val LocalTvTitlePlatform = staticCompositionLocalOf<TvTitlePlatform> { TvTitlePlatform.None }

/** "4K", "Dolby Vision", "Atmos": quiet outlined chips, not focusable. */
@Composable
internal fun TvFormatChips(formats: List<String>) {
    if (formats.isEmpty()) return
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        formats.take(6).forEach {
            HygText(
                it,
                TvType.label.copy(fontWeight = FontWeight.SemiBold),
                LanternColors.text,
                modifier = Modifier
                    .border(1.dp, LanternColors.textMuted.copy(alpha = 0.6f), RoundedCornerShape(5.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

/** "Lyd: Engelsk, Dansk · Undertekster: Dansk +3", or what the person chose. */
@Composable
internal fun tvTrackLine(detail: TitleDetail, choice: PlaybackChoice?, lang: String): String? {
    val summary = TitleMedia.summary(detail, choice, lang)
    if (summary.isEmpty) return null
    val version = TitleMedia.version(detail, choice)
    val audio = if (choice?.audioIndex != null) {
        TitleMedia.audio(version, choice)?.let { TitleMedia.languageName(it.language, it.label, lang) }
    } else {
        summary.audio.take(3).joinToString(", ")
    }
    val subtitles = when {
        TitleMedia.subtitlesOff(choice) -> stringResource(R.string.hyg_tw_off)
        choice?.subtitleIndex != null -> TitleMedia.subtitle(version, choice)?.label
        summary.subtitle != null -> summary.subtitle + if (summary.moreSubtitles > 0) " " + stringResource(R.string.hyg_tw_more_count, summary.moreSubtitles) else ""
        else -> null
    }
    return listOfNotNull(
        audio?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.hyg_tw_audio_line, it) },
        subtitles?.let { stringResource(R.string.hyg_tw_subtitles_line, it) },
    ).joinToString(" · ").ifBlank { null }
}

/** A studio or network: its logo on a pale pill, or its name. Opens its page when it has one. */
@Composable
internal fun TvBrandChip(brand: BrandRef, onOpen: (String) -> Unit) {
    val id = brand.id
    val logo = brand.logo
    if (logo == null) {
        HygChip(brand.name, onClick = { id?.let(onOpen) }, previewKey = "brand:${brand.name}")
        return
    }
    val flag = rememberFocusState("brand:${brand.name}")
    Box(
        Modifier
            .hygFocusFrame(flag.focused, corner = 999.dp, scaleTo = 1.05f, glow = false)
            .background(LanternColors.text.copy(alpha = if (flag.focused) 1f else 0.88f), RoundedCornerShape(50))
            .hygPressable(flag, brand.name, { id?.let(onOpen) })
            .defaultMinSize(minHeight = 36.dp)
            .padding(horizontal = 16.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        HygArtwork(logo, null, brand.name, Modifier.height(22.dp).width(88.dp), width = 88.dp, contentScale = ContentScale.Fit, transparent = true, showTitleFallback = false)
    }
}

/** The "Mere" panel's actions. */
@Immutable
data class TvMoreActions(
    val onWatched: (Boolean) -> Unit = {},
    val onSeasonWatched: (season: Int, watched: Boolean) -> Unit = { _, _ -> },
    val onStatus: () -> Unit = {},
    val onAudio: () -> Unit = {},
    val onRecommend: () -> Unit = {},
    val onLists: () -> Unit = {},
    val onFollow: () -> Unit = {},
    val onRemoveContinue: () -> Unit = {},
    val onSpoilers: (Boolean) -> Unit = {},
    val onPlayFromStart: () -> Unit = {},
    /** "Hvorfor?": why the title is suggested (on TV it lives here, not beside Afspil). */
    val onWhy: (() -> Unit)? = null,
    /** "Hvad skete der sidst?" (series the user has started). */
    val onRecap: (() -> Unit)? = null,
    /** "Hvor kender jeg dem fra?": the cast panel. */
    val onCast: (() -> Unit)? = null,
)

/** "Mere": watched marks, status, Lyd og undertekster, Watch Party, recommend, lists, reminders. */
@Composable
internal fun TvMorePanelContent(
    detail: TitleDetail,
    watched: Boolean,
    status: TrackStatus?,
    following: Boolean,
    canResume: Boolean,
    selectedSeason: Int?,
    seasonWatched: Boolean,
    spoilerProtection: Boolean,
    watchParty: TvPlatformAction?,
    first: FocusRequester,
    actions: TvMoreActions,
    close: () -> Unit,
) {
    val series = detail.card.kind == CardKind.SERIES
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (canResume) {
            PanelAction(Icons.Rounded.Replay, stringResource(R.string.hyg_tw_play_from_start), { close(); actions.onPlayFromStart() }, Modifier.focusRequester(first), key = "more:start")
        }
        PanelAction(
            if (watched) Icons.Rounded.RemoveCircleOutline else Icons.Rounded.TaskAlt,
            stringResource(
                when {
                    series && watched -> R.string.hyg_tw_mark_series_unwatched
                    series -> R.string.hyg_tw_mark_series_watched
                    watched -> R.string.hyg_tw_mark_unwatched
                    else -> R.string.hyg_tw_mark_watched
                },
            ),
            { actions.onWatched(!watched); close() },
            if (canResume) Modifier else Modifier.focusRequester(first),
            key = "more:watched",
        )
        if (series && selectedSeason != null) {
            PanelAction(
                if (seasonWatched) Icons.Rounded.RemoveCircleOutline else Icons.Rounded.TaskAlt,
                stringResource(if (seasonWatched) R.string.hyg_tw_mark_season_unwatched else R.string.hyg_tw_mark_season_watched, selectedSeason),
                { actions.onSeasonWatched(selectedSeason, !seasonWatched); close() },
                key = "more:season",
            )
        }
        actions.onWhy?.let { why ->
            PanelAction(Icons.Rounded.Lightbulb, stringResource(R.string.hyg_why), why, key = "more:why")
        }
        actions.onRecap?.let { recap ->
            PanelAction(Icons.Rounded.History, stringResource(R.string.hyg_x_recap_title), { close(); recap() }, key = "more:recap")
        }
        actions.onCast?.let { cast ->
            PanelAction(Icons.Rounded.Face, stringResource(R.string.hyg_x_cast_where), { close(); cast() }, key = "more:cast")
        }
        PanelAction(Icons.Rounded.Timeline, stringResource(R.string.hyg_tw_status), actions.onStatus, hint = status?.let { statusName(it) }, key = "more:status")
        if (TitleMedia.hasChoices(detail)) {
            PanelAction(Icons.Rounded.Subtitles, stringResource(R.string.hyg_tw_audio_subtitles), actions.onAudio, key = "more:audio")
        }
        watchParty?.let { PanelAction(Icons.Rounded.Groups, it.label, { it.onClick(); close() }, hint = it.hint, key = "more:party") }
        PanelAction(Icons.AutoMirrored.Rounded.Send, stringResource(R.string.hyg_tw_recommend), actions.onRecommend, key = "more:recommend")
        PanelAction(Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(R.string.hyg_tw_add_to_list), actions.onLists, key = "more:lists")
        if (series || !detail.inSilo || following) {
            PanelAction(
                if (following) Icons.Rounded.NotificationsActive else Icons.Rounded.Notifications,
                stringResource(if (following) R.string.hyg_tw_following else R.string.hyg_tw_follow),
                actions.onFollow,
                key = "more:follow",
            )
        }
        if (canResume) {
            PanelAction(Icons.Rounded.VisibilityOff, stringResource(R.string.hyg_tw_remove_continue), { actions.onRemoveContinue(); close() }, key = "more:continue")
        }
        if (series) {
            PanelAction(
                Icons.Rounded.Visibility,
                stringResource(R.string.hyg_tw_spoiler_setting),
                { actions.onSpoilers(!spoilerProtection) },
                hint = stringResource(if (spoilerProtection) io.github.steffenbb.lanterntv.tv.R.string.hyg_tv_on else io.github.steffenbb.lanterntv.tv.R.string.hyg_tv_off),
                key = "more:spoilers",
            )
        }
    }
}

@Composable
internal fun statusName(status: TrackStatus): String = stringResource(
    when (status) {
        TrackStatus.WATCHING -> R.string.hyg_tw_status_watching
        TrackStatus.COMPLETED -> R.string.hyg_tw_status_completed
        TrackStatus.PAUSED -> R.string.hyg_tw_status_paused
        TrackStatus.DROPPED -> R.string.hyg_tw_status_dropped
        TrackStatus.PLANNING -> R.string.hyg_tw_status_planning
    },
)

/** A radio row in a panel. */
@Composable
private fun ChoiceAction(label: String, selected: Boolean, onClick: () -> Unit, key: String, modifier: Modifier = Modifier) {
    PanelAction(
        if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
        label,
        onClick,
        modifier,
        key = key,
    )
}

@Composable
private fun PanelSection(text: String) {
    HygText(
        text.uppercase(),
        TvType.label.copy(fontWeight = FontWeight.SemiBold),
        LanternColors.textMuted,
        modifier = Modifier.padding(start = 14.dp, top = 14.dp, bottom = 4.dp),
    )
}

/** "Lyd og undertekster": version, audio track, subtitle track (Automatisk, Fra, each track). */
@Composable
internal fun TvAudioPanelContent(detail: TitleDetail, choice: PlaybackChoice?, first: FocusRequester, onChoose: (PlaybackChoice?) -> Unit) {
    val version = TitleMedia.version(detail, choice)
    val current = choice ?: PlaybackChoice()
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        HygText(stringResource(R.string.hyg_tw_audio_subtitles), TvType.rowTitle)
        var firstUsed = false
        fun firstModifier(): Modifier = if (!firstUsed) Modifier.focusRequester(first).also { firstUsed = true } else Modifier
        if (detail.versions.size > 1) {
            PanelSection(stringResource(R.string.hyg_tw_version))
            detail.versions.forEach { v ->
                val label = listOfNotNull(v.edition, v.label.takeIf { it != v.edition }).joinToString(" · ")
                ChoiceAction(label, v.fileId == version?.fileId, { onChoose(PlaybackChoice(fileId = v.fileId)) }, "v:${v.fileId}", firstModifier())
            }
        }
        val audio = version?.audio.orEmpty()
        if (audio.isNotEmpty()) {
            PanelSection(stringResource(R.string.hyg_tw_audio))
            ChoiceAction(stringResource(R.string.hyg_tw_automatic), current.audioIndex == null, { onChoose(current.copy(audioIndex = null)) }, "a:auto", firstModifier())
            audio.forEach { track ->
                ChoiceAction(track.label, current.audioIndex == track.index, {
                    onChoose(current.copy(fileId = current.fileId ?: version?.fileId, audioIndex = track.index))
                }, "a:${track.index}")
            }
        }
        PanelSection(stringResource(R.string.hyg_tw_subtitles))
        ChoiceAction(stringResource(R.string.hyg_tw_automatic), current.subtitleIndex == null, { onChoose(current.copy(subtitleIndex = null)) }, "s:auto", firstModifier())
        ChoiceAction(stringResource(R.string.hyg_tw_off), current.subtitleIndex == PlaybackChoice.SUBTITLES_OFF, {
            onChoose(current.copy(subtitleIndex = PlaybackChoice.SUBTITLES_OFF))
        }, "s:off")
        version?.subtitles.orEmpty().forEach { track ->
            ChoiceAction(track.label, current.subtitleIndex == track.index, {
                onChoose(current.copy(fileId = current.fileId ?: version?.fileId, subtitleIndex = track.index))
            }, "s:${track.index}")
        }
        Spacer(Modifier.height(10.dp))
        HygText(stringResource(R.string.hyg_tw_choice_remembered), TvType.label, LanternColors.textFaint, maxLines = 2, modifier = Modifier.padding(horizontal = 14.dp))
        if (choice != null && !choice.isEmpty) {
            PanelAction(Icons.Rounded.RemoveCircleOutline, stringResource(R.string.hyg_tw_reset_choice), { onChoose(null) }, key = "choice:reset")
        }
    }
}

/** Status, with how far the person is. */
@Composable
internal fun TvStatusPanelContent(tracking: TrackingState?, first: FocusRequester, onStatus: (TrackStatus) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        HygText(stringResource(R.string.hyg_tw_status), TvType.rowTitle)
        val progress = tracking?.progress
        val total = tracking?.progressTotal
        if (progress != null && total != null && total > 1) {
            HygText(stringResource(R.string.hyg_tw_progress, progress, total), TvType.label, LanternColors.textMuted)
        }
        Spacer(Modifier.height(8.dp))
        TrackStatus.entries.forEachIndexed { i, status ->
            ChoiceAction(statusName(status), tracking?.status == status, { onStatus(status) }, "st:${status.name}", if (i == 0) Modifier.focusRequester(first) else Modifier)
        }
    }
}

/** "Anbefal til en ven": a friend to send it to (no note on TV: typing with a remote is slow). */
@Composable
internal fun TvRecommendPanelContent(friends: List<FriendRef>?, first: FocusRequester, onSend: (FriendRef) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        HygText(stringResource(R.string.hyg_tw_recommend), TvType.rowTitle)
        Spacer(Modifier.height(8.dp))
        when {
            friends == null -> repeat(3) { Box(Modifier.fillMaxWidth().height(40.dp).padding(vertical = 4.dp).background(LanternColors.surface2, RoundedCornerShape(10.dp))) }
            friends.isEmpty() -> HygText(stringResource(R.string.hyg_tw_no_friends), TvType.body, LanternColors.textMuted, maxLines = 3)
            else -> friends.forEachIndexed { i, friend ->
                PanelAction(Icons.AutoMirrored.Rounded.Send, friend.name, { onSend(friend) }, if (i == 0) Modifier.focusRequester(first) else Modifier, hint = "@" + friend.username, key = "fr:${friend.username}")
            }
        }
    }
}

/** "Tilføj til liste": the person's lists, ticked where the title is. */
@Composable
internal fun TvListsPanelContent(lists: List<UserList>?, first: FocusRequester, onToggle: (UserList, Boolean) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        HygText(stringResource(R.string.hyg_tw_add_to_list), TvType.rowTitle)
        Spacer(Modifier.height(8.dp))
        val editable = lists?.filter { it.editable && !it.smart }
        when {
            editable == null -> repeat(3) { Box(Modifier.fillMaxWidth().height(40.dp).padding(vertical = 4.dp).background(LanternColors.surface2, RoundedCornerShape(10.dp))) }
            editable.isEmpty() -> HygText(stringResource(R.string.hyg_tw_no_lists), TvType.body, LanternColors.textMuted)
            else -> editable.forEachIndexed { i, list ->
                val on = list.contains == true
                PanelAction(
                    if (on) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    list.name,
                    { onToggle(list, !on) },
                    if (i == 0) Modifier.focusRequester(first) else Modifier,
                    hint = list.count.toString(),
                    key = "list:${list.id}",
                )
            }
        }
    }
}

/** Long OK on an episode: play, seen or unseen, show despite spoiler protection. */
@Composable
internal fun TvEpisodePanelContent(
    title: String,
    episode: Episode,
    hidden: Boolean,
    first: FocusRequester,
    onPlay: () -> Unit,
    onMark: (Boolean) -> Unit,
    onReveal: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        HygText(title, TvType.rowTitle, maxLines = 2)
        Spacer(Modifier.height(8.dp))
        PanelAction(Icons.Rounded.PlayArrow, stringResource(R.string.hyg_play), onPlay, Modifier.focusRequester(first), key = "ep:play")
        PanelAction(
            if (episode.watched) Icons.Rounded.RemoveCircleOutline else Icons.Rounded.TaskAlt,
            stringResource(if (episode.watched) R.string.hyg_tw_mark_unwatched else R.string.hyg_tw_mark_watched),
            { onMark(!episode.watched) },
            key = "ep:mark",
        )
        if (hidden) PanelAction(Icons.Rounded.Visibility, stringResource(R.string.hyg_tw_spoiler_hidden_tv), onReveal, key = "ep:reveal")
    }
}

/** Row of focusable extras under the buttons: the track line chip and brand chips. */
@Composable
internal fun TvTitleChips(
    trackLine: String?,
    onAudio: (() -> Unit)?,
    brands: List<BrandRef>,
    onBrand: (String) -> Unit,
) {
    if (trackLine == null && brands.isEmpty()) return
    Row(Modifier.focusGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (trackLine != null) {
            if (onAudio != null) {
                HygChip(trackLine, onClick = onAudio, leadingIcon = Icons.Rounded.Subtitles, previewKey = "title:tracks")
            } else {
                HygText(trackLine, TvType.label, LanternColors.textMuted)
            }
        }
        brands.take(4).forEach { TvBrandChip(it, onBrand) }
    }
}


/**
 * The title's film series ("Filmserien Vinterberg · 2 af 4 set"): the films
 * in order, starting at the next unseen one ([io.github.steffenbb.lanterntv.api.model.Row.focusIndex]);
 * seen films carry a tick, the film on screen "Du er her", films not on the
 * server ask to be requested.
 */
@Composable
internal fun TvFilmSeriesRow(row: io.github.steffenbb.lanterntv.api.model.Row, onOpen: (io.github.steffenbb.lanterntv.api.model.Card) -> Unit) {
    val items = row.items
    if (items.isEmpty()) return
    val start = (row.focusIndex ?: items.indexOfFirst { "next" in it.badges }.takeIf { it >= 0 } ?: 0).coerceIn(0, items.lastIndex)
    val state = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = start)
    val startTile = androidx.compose.runtime.remember { FocusRequester() }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.padding(start = io.github.steffenbb.lanterntv.core.design.LanternSpacing.tvSafeHorizontal), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HygText(row.title, TvType.rowTitle)
            row.subtitle?.let { HygText(it, TvType.meta, LanternColors.textMuted) }
        }
        androidx.compose.foundation.lazy.LazyRow(
            state = state,
            modifier = Modifier.hygFocusRestorer(startTile).focusGroup(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = io.github.steffenbb.lanterntv.core.design.LanternSpacing.tvSafeHorizontal, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(io.github.steffenbb.lanterntv.core.design.LanternSpacing.tvTileGap),
        ) {
            items(items.size, key = { items[it].id }) { i ->
                val card = items[i]
                TvSeriesTile(card, if (i == start) Modifier.focusRequester(startTile) else Modifier) { onOpen(card) }
            }
        }
    }
}

@Composable
private fun TvSeriesTile(card: io.github.steffenbb.lanterntv.api.model.Card, modifier: Modifier, onClick: () -> Unit) {
    val request = "request" in card.badges
    val current = "current" in card.badges
    val flag = rememberFocusState("series:${card.id}")
    val w = io.github.steffenbb.lanterntv.tv.rows.TvTileSize.posterW
    val h = io.github.steffenbb.lanterntv.tv.rows.TvTileSize.posterH
    Column(modifier.width(w), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier
                .size(w, h)
                .hygFocusFrame(flag.focused)
                .hygPressable(flag, card.title, onClick)
                .then(if (current) Modifier.border(2.dp, LanternColors.accent, io.github.steffenbb.lanterntv.tv.design.TileShape) else Modifier)
                .background(LanternColors.surface, io.github.steffenbb.lanterntv.tv.design.TileShape),
        ) {
            HygArtwork(
                card.artwork.poster,
                card.artwork.thumbHash,
                card.title,
                Modifier.matchParentSize(),
                width = w,
            )
            if (request) Box(Modifier.matchParentSize().background(LanternColors.background.copy(alpha = 0.5f)))
            val badge = when {
                current -> stringResource(R.string.hyg_tw_you_are_here)
                "next" in card.badges -> stringResource(R.string.hyg_tw_next_badge)
                else -> null
            }
            badge?.let {
                HygText(
                    it,
                    TvType.label.copy(fontWeight = FontWeight.SemiBold),
                    LanternColors.onAccent,
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp).background(LanternColors.accent, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
                )
            }
            if ("watched" in card.badges) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp).background(LanternColors.success, androidx.compose.foundation.shape.CircleShape),
                    contentAlignment = Alignment.Center,
                ) { HygIcon(Icons.Rounded.CheckCircle, LanternColors.background, size = 16.dp) }
            }
            if (request) {
                HygText(
                    stringResource(R.string.hyg_tw_request),
                    TvType.label.copy(fontWeight = FontWeight.SemiBold),
                    LanternColors.text,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(8.dp)
                        .background(LanternColors.surface2, RoundedCornerShape(50))
                        .border(1.dp, LanternColors.accent, RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        HygText(card.title, TvType.label, if (request) LanternColors.textMuted else LanternColors.text, maxLines = 2)
    }
}

/** Ekstramateriale: the server's trailers, featurettes and scenes, played in the app. */
@Composable
internal fun TvExtrasRow(extras: List<io.github.steffenbb.lanterntv.api.model.Extra>, onPlay: (io.github.steffenbb.lanterntv.api.model.Extra) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HygText(stringResource(R.string.hyg_tw_extras), TvType.rowTitle, modifier = Modifier.padding(start = io.github.steffenbb.lanterntv.core.design.LanternSpacing.tvSafeHorizontal))
        androidx.compose.foundation.lazy.LazyRow(
            modifier = Modifier.hygFocusRestorer().focusGroup(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = io.github.steffenbb.lanterntv.core.design.LanternSpacing.tvSafeHorizontal, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(io.github.steffenbb.lanterntv.core.design.LanternSpacing.tvTileGap),
        ) {
            items(extras.size, key = { extras[it].contentId }) { i ->
                val extra = extras[i]
                val title = extra.title ?: extra.kind
                val flag = rememberFocusState("extra:${extra.contentId}")
                val w = io.github.steffenbb.lanterntv.tv.rows.TvTileSize.landscapeW
                val h = io.github.steffenbb.lanterntv.tv.rows.TvTileSize.landscapeH
                Column(Modifier.width(w), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        Modifier
                            .size(w, h)
                            .hygFocusFrame(flag.focused)
                            .hygPressable(flag, title, { onPlay(extra) }, onPlay = { onPlay(extra) })
                            .background(LanternColors.surface, io.github.steffenbb.lanterntv.tv.design.TileShape),
                    ) {
                        HygArtwork(extra.still, extra.thumbHash, title, Modifier.matchParentSize(), width = w, height = h)
                    }
                    HygText(title, TvType.label, maxLines = 2)
                }
            }
        }
    }
}

/** "Baseret på bogen": compact non-cluttering card on the TV title page. */
@Composable
internal fun TvBookAdaptationCard(book: io.github.steffenbb.lanterntv.api.model.BookAdaptation, modifier: Modifier = Modifier) {
    Row(
        modifier
            .padding(horizontal = io.github.steffenbb.lanterntv.core.design.LanternSpacing.tvSafeHorizontal)
            .clip(RoundedCornerShape(12.dp))
            .background(LanternColors.surface.copy(alpha = 0.85f))
            .border(1.dp, LanternColors.textFaint.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (!book.cover.isNullOrBlank()) {
            HygArtwork(
                book.cover,
                null,
                book.title,
                Modifier.size(44.dp, 64.dp).clip(RoundedCornerShape(6.dp)).background(LanternColors.surface2),
                width = 44.dp,
                height = 64.dp,
            )
        } else {
            Box(
                Modifier.size(44.dp, 64.dp).clip(RoundedCornerShape(6.dp)).background(LanternColors.surface2),
                contentAlignment = Alignment.Center,
            ) {
                HygText("B", TvType.rowTitle, LanternColors.accent)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            HygText(
                stringResource(R.string.hyg_based_on_book),
                TvType.label.copy(fontWeight = FontWeight.SemiBold),
                LanternColors.accent,
            )
            HygText(book.title, TvType.body.copy(fontWeight = FontWeight.SemiBold), LanternColors.text, maxLines = 1)
            val detailLine = listOfNotNull(
                book.author?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.hyg_book_by, it) },
                book.year?.toString(),
            ).joinToString(" · ")
            if (detailLine.isNotEmpty()) {
                HygText(detailLine, TvType.meta, LanternColors.textMuted, maxLines = 1)
            }
        }
    }
}
