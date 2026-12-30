package io.github.steffenbb.lanterntv.phone.title

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Theaters
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Episode
import io.github.steffenbb.lanterntv.api.model.Row as ApiRow
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.api.model.TitleDetail
import io.github.steffenbb.lanterntv.core.R as CoreR
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.core.format.LanternFormat
import io.github.steffenbb.lanterntv.core.ratings.RatingChips
import io.github.steffenbb.lanterntv.core.ratings.TitleRatings
import io.github.steffenbb.lanterntv.core.ui.TitleMedia
import io.github.steffenbb.lanterntv.core.ui.TitleUiState
import io.github.steffenbb.lanterntv.phone.R
import io.github.steffenbb.lanterntv.phone.home.HygSnackbar
import io.github.steffenbb.lanterntv.phone.logic.TitleLogic
import io.github.steffenbb.lanterntv.phone.rows.LanternRow
import io.github.steffenbb.lanterntv.phone.rows.LogoOrTitle
import io.github.steffenbb.lanterntv.phone.rows.RowActions
import io.github.steffenbb.lanterntv.phone.ui.ActionIcon
import io.github.steffenbb.lanterntv.phone.ui.Avatar
import io.github.steffenbb.lanterntv.phone.ui.ErrorState
import io.github.steffenbb.lanterntv.phone.ui.Gutter
import io.github.steffenbb.lanterntv.phone.ui.HygChip
import io.github.steffenbb.lanterntv.phone.ui.HygImage
import io.github.steffenbb.lanterntv.phone.ui.LocalCalmMode
import io.github.steffenbb.lanterntv.phone.ui.LocalLanternSharedElements
import io.github.steffenbb.lanterntv.phone.ui.PrimaryButton
import io.github.steffenbb.lanterntv.phone.ui.ProgressLine
import io.github.steffenbb.lanterntv.phone.ui.ScrimIconButton
import io.github.steffenbb.lanterntv.phone.ui.SecondaryButton
import io.github.steffenbb.lanterntv.phone.ui.Skeleton
import io.github.steffenbb.lanterntv.phone.ui.TileShape
import io.github.steffenbb.lanterntv.phone.ui.Type
import io.github.steffenbb.lanterntv.phone.ui.currentLanguage
import io.github.steffenbb.lanterntv.phone.ui.tileClicks

/** What the title page asks of its host. */
interface TitleActions {
    fun back() {}
    fun play() {}
    fun playEpisode(episode: Episode) {}
    fun trailer(key: String) {}

    /** A trailer on the server: plays in the app. */
    fun playTrailer(contentId: String, fileId: String?) {}
    fun toggleWatchlist() {}
    fun rate() {}
    fun why() {}

    /** "Mere": watched marks, status, lists, recommend, download, Watch Party … */
    fun more() {}

    /** "Lyd og undertekster". */
    fun audio() {}

    /** A studio's or network's page. */
    fun openBrand(id: String) {}

    /** A film of the series row (a request card asks for it). */
    fun openCard(card: Card) {}

    /** The tick on an episode: seen or unseen. */
    fun markEpisode(episode: Episode, watched: Boolean) {}

    /** Long-press on an episode. */
    fun episodeMenu(episode: Episode) {}

    /** The season's menu (all seen, download). */
    fun seasonMenu(number: Int) {}

    /** Show a spoiler-protected episode. */
    fun reveal(episode: Episode) {}
    fun selectSeason(number: Int) {}
    fun retry() {}
    fun undoNotForMe() {}

    object None : TitleActions
}

/**
 * The title page (design.md, "Title page"): full-bleed backdrop with the logo,
 * meta, buttons, plot with "Mere", seasons and episodes, then cast, more like
 * this and friends.
 */
@Composable
fun PhoneTitleContent(
    state: TitleUiState,
    actions: TitleActions,
    rowActions: RowActions,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    openingArtwork: String? = null,
    openingThumbHash: String? = null,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    bottomInset: Dp = 0.dp,
    plotInitiallyExpanded: Boolean = false,
) {
    val detail = state.detail
    Box(modifier.fillMaxSize().background(LanternColors.background)) {
        when {
            detail != null -> TitleBody(state, detail, actions, rowActions, listState, bottomInset, plotInitiallyExpanded)
            state.loading -> TitleSkeleton(openingArtwork, openingThumbHash)
            else -> ErrorState(state.failure, actions::retry, Modifier.fillMaxSize())
        }
        // Over the backdrop the buttons float; once it has scrolled away the bar fills in with the name.
        val solid by remember(listState) {
            derivedStateOf {
                when {
                    listState.firstVisibleItemIndex > 0 -> 1f
                    else -> ((listState.firstVisibleItemScrollOffset - 500) / 300f).coerceIn(0f, 1f)
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .background(LanternColors.background.copy(alpha = solid))
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ScrimIconButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.hyg_ph_back), actions::back)
            Text(
                detail?.card?.title.orEmpty(),
                style = Type.rowTitle,
                color = LanternColors.text.copy(alpha = solid),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
            )
            if (detail != null) {
                ScrimIconButton(Icons.Rounded.MoreHoriz, stringResource(CoreR.string.hyg_tw_more_actions), actions::more)
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = bottomInset + 12.dp, start = Gutter, end = Gutter)) { HygSnackbar(it) }
    }
}

@Composable
private fun TitleBody(
    state: TitleUiState,
    detail: TitleDetail,
    actions: TitleActions,
    rowActions: RowActions,
    listState: LazyListState,
    bottomInset: Dp,
    plotInitiallyExpanded: Boolean,
) {
    val card = detail.card
    val lang = currentLanguage()
    LazyColumn(state = listState, contentPadding = PaddingValues(bottom = bottomInset + 40.dp), modifier = Modifier.fillMaxSize()) {
        item(key = "backdrop", contentType = "backdrop") { Backdrop(detail) }
        item(key = "head", contentType = "head") {
            Column(Modifier.padding(horizontal = Gutter)) {
                MetaLine(detail, lang)
                // Silo's ratings: Rotten Tomatoes' critics and audience, IMDb (else TMDB), Trakt
                val ratings = TitleRatings.badges(detail.card.rating, detail.externalRatings, lang).take(TitleRatings.PHONE_LIMIT)
                if (ratings.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    RatingChips(ratings, Type.label, spacing = 6.dp)
                }
                val formats = TitleMedia.formats(detail, state.choice)
                if (formats.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    FormatChips(formats)
                }
                TrackLine(detail, state.choice, lang, onClick = actions::audio.takeIf { TitleMedia.hasChoices(detail) }, modifier = Modifier.padding(top = 4.dp))
                if (detail.genres.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(detail.genres.joinToString(" · "), style = Type.meta, color = LanternColors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(16.dp))
                if (state.notForMe) {
                    NotForMeBanner(actions::undoNotForMe)
                    Spacer(Modifier.height(12.dp))
                }
                val play = state.play
                val playLabel = when {
                    play == null -> stringResource(R.string.hyg_ph_not_on_server)
                    state.canResume -> TitleLogic.resumeCode(detail)?.let { stringResource(CoreR.string.hyg_resume_episode, it) } ?: stringResource(CoreR.string.hyg_resume)
                    else -> stringResource(CoreR.string.hyg_play)
                }
                PrimaryButton(playLabel, Icons.Rounded.PlayArrow, onClick = actions::play, enabled = play != null, modifier = Modifier.fillMaxWidth(), height = 48.dp)
                if (state.canResume && (card.progress ?: 0f) > 0f) {
                    Spacer(Modifier.height(8.dp))
                    ProgressLine(card.progress ?: 0f, Modifier.clip(RoundedCornerShape(2.dp)))
                }
                Spacer(Modifier.height(14.dp))
                ActionRow(state, detail, actions, lang)
                Spacer(Modifier.height(12.dp))
                Plot(detail, plotInitiallyExpanded)
                TitleLogic.reasonLine(detail)?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(it, style = Type.meta, color = LanternColors.accent)
                }
                if (detail.directors.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.hyg_ph_directed_by, detail.directors.joinToString(", ") { it.name }),
                        style = Type.meta,
                        color = LanternColors.textMuted,
                    )
                }
                if (detail.creators.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(CoreR.string.hyg_tw_creators, detail.creators.joinToString(", ") { it.name }),
                        style = Type.meta,
                        color = LanternColors.textMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val brands = detail.studios + detail.networks
                if (brands.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    BrandChips(brands, actions::openBrand)
                }
                detail.book?.let { book ->
                    Spacer(Modifier.height(14.dp))
                    BookAdaptationCard(book)
                }
            }
        }
        if (detail.backdrops.size > 1) {
            item(key = "gallery", contentType = "gallery") {
                Spacer(Modifier.height(LanternSpacing.phoneRowGap))
                BackdropGalleryRow(detail.backdrops, card.title)
            }
        }
        val series = detail.collectionRow
        if (series != null && series.items.isNotEmpty()) {
            item(key = "film-series", contentType = "film-series") {
                Spacer(Modifier.height(LanternSpacing.phoneRowGap))
                FilmSeriesRow(series, actions::openCard)
            }
        }
        if (detail.extras.isNotEmpty()) {
            item(key = "extras", contentType = "extras") {
                Spacer(Modifier.height(LanternSpacing.phoneRowGap))
                ExtrasRow(detail.extras, onPlay = { actions.playTrailer(it.contentId, it.fileId) })
            }
        }
        if (detail.seasons.isNotEmpty()) {
            item(key = "seasons", contentType = "seasons") {
                Spacer(Modifier.height(LanternSpacing.phoneRowGap))
                SeasonTabs(detail, state.selectedSeason, actions::selectSeason, lang, onMenu = { state.selectedSeason?.let(actions::seasonMenu) })
            }
            val episodes = state.episodes?.episodes.orEmpty()
            if (state.episodesLoading && episodes.isEmpty()) {
                items(3, key = { "ep-skeleton-$it" }) { EpisodeSkeleton() }
            } else if (state.episodesFailure != null && episodes.isEmpty()) {
                item(key = "ep-error") { ErrorState(state.episodesFailure, { state.selectedSeason?.let(actions::selectSeason) }) }
            } else {
                items(episodes, key = { "ep-${it.id}" }, contentType = { "episode" }) { episode ->
                    EpisodeRow(
                        episode,
                        lang,
                        hidden = state.hides(episode),
                        onClick = { actions.playEpisode(episode) },
                        onLongClick = { actions.episodeMenu(episode) },
                        onToggleWatched = { actions.markEpisode(episode, !episode.watched) },
                        onReveal = { actions.reveal(episode) },
                    )
                }
            }
        }
        val cast = TitleLogic.castRow(detail)
        if (cast != null) {
            item(key = "cast", contentType = "people") {
                Spacer(Modifier.height(LanternSpacing.phoneRowGap))
                LanternRow(cast.copy(title = stringResource(CoreR.string.hyg_cast)), rowActions)
            }
        }
        if (detail.moreLikeThis.isNotEmpty()) {
            item(key = "more", contentType = "poster-row") {
                Spacer(Modifier.height(LanternSpacing.phoneRowGap))
                val row = ApiRow(
                    id = io.github.steffenbb.lanterntv.core.ui.LanternTitleViewModel.MORE_LIKE_THIS_ROW,
                    kind = "more_like_this",
                    style = Style.POSTER,
                    title = stringResource(CoreR.string.hyg_more_like_this),
                    items = detail.moreLikeThis,
                    browsable = false,
                )
                LanternRow(row, rowActions)
            }
        }
        if (detail.friendsActivity.isNotEmpty()) {
            item(key = "friends", contentType = "friends") {
                Spacer(Modifier.height(LanternSpacing.phoneRowGap))
                FriendsBlock(detail, lang)
            }
        }
    }
}

@Composable
private fun Backdrop(detail: TitleDetail) {
    val card = detail.card
    val shared = LocalLanternSharedElements.current
    val tint = LanternColors.ambient(card.artwork.color)
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(0.92f),
    ) {
        Box(shared.target(Modifier.fillMaxSize())) {
            HygImage(detail.backdrops.firstOrNull() ?: card.artwork.backdrop, card.artwork.thumbHash, card.title, Modifier.fillMaxSize())
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to LanternColors.scrim.copy(alpha = 0.45f),
                        0.22f to Color.Transparent,
                        0.5f to tint.copy(alpha = 0.12f),
                        0.82f to LanternColors.background.copy(alpha = 0.9f),
                        1f to LanternColors.background,
                    ),
                ),
        )
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = Gutter, vertical = 8.dp)) {
            LogoOrTitle(card, maxWidth = 260.dp, maxHeight = 96.dp, titleStyle = Type.display)
            card.originalTitle?.takeIf { it.isNotBlank() && !it.equals(card.title, ignoreCase = true) }?.let { orig ->
                Spacer(Modifier.height(4.dp))
                Text(orig, style = Type.meta, color = LanternColors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            detail.tagline?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, style = Type.body.copy(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic), color = LanternColors.text.copy(alpha = 0.85f), maxLines = 2)
            }
        }
    }
}

@Composable
private fun MetaLine(detail: TitleDetail, lang: String) {
    val card = detail.card
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        card.match?.let {
            Text(LanternFormat.match(it, lang) ?: "", style = Type.meta.copy(fontWeight = FontWeight.SemiBold), color = if (it >= 85) LanternColors.success else LanternColors.accent)
        }
        val facts = listOfNotNull(
            card.year?.toString(),
            detail.runtimeMinutes?.let { LanternFormat.runtime(it, lang) },
            detail.seasons.count { it.number > 0 }.takeIf { it > 0 && card.kind == CardKind.SERIES }?.let { if (it == 1) LanternFormat.season(1, lang) else "$it ${if (lang == "en") "seasons" else "sæsoner"}" },
        )
        if (facts.isNotEmpty()) Text(facts.joinToString(" · "), style = Type.meta, color = LanternColors.textMuted)
        LanternFormat.ageBadge(detail.ageRating)?.let {
            Text(
                it,
                style = Type.label.copy(fontWeight = FontWeight.SemiBold),
                color = LanternColors.text,
                modifier = Modifier
                    .border(1.dp, LanternColors.textMuted, RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            )
        }
        card.badges.firstOrNull { it.contains("4K", true) || it.contains("HDR", true) }?.takeIf { detail.formats.isEmpty() }?.let {
            Text(it, style = Type.label, color = LanternColors.textMuted, modifier = Modifier.border(1.dp, LanternColors.outline, RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.dp))
        }
    }
}

@Composable
private fun ActionRow(state: TitleUiState, detail: TitleDetail, actions: TitleActions, lang: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        val trailer = detail.trailer
        if (trailer != null) {
            val local = trailer.contentId
            ActionIcon(
                Icons.Rounded.Theaters,
                stringResource(CoreR.string.hyg_trailer),
                { if (local != null) actions.playTrailer(local, trailer.fileId) else if (trailer.key.isNotBlank()) actions.trailer(trailer.key) },
                Modifier.weight(1f),
            )
        }
        val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
        ActionIcon(
            if (state.inWatchlist) Icons.Rounded.Check else Icons.Rounded.Add,
            stringResource(CoreR.string.hyg_my_list),
            {
                haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                actions.toggleWatchlist()
            },
            Modifier.weight(1f),
            active = state.inWatchlist,
        )
        val rating = state.myRating
        ActionIcon(
            if (rating != null) Icons.Rounded.Star else Icons.Rounded.StarOutline,
            rating?.let { LanternFormat.score(it, lang) } ?: stringResource(CoreR.string.hyg_rate),
            actions::rate,
            Modifier.weight(1f),
            active = rating != null,
        )
        ActionIcon(Icons.AutoMirrored.Rounded.HelpOutline, stringResource(CoreR.string.hyg_why), actions::why, Modifier.weight(1f))
    }
}

@Composable
private fun Plot(detail: TitleDetail, initiallyExpanded: Boolean) {
    val text = detail.overview ?: detail.card.overview ?: return
    var expanded by rememberSaveable(detail.card.id) { mutableStateOf(initiallyExpanded) }
    var overflows by remember(text) { mutableStateOf(false) }
    val calm = LocalCalmMode.current
    Column(
        Modifier
            .then(if (calm) Modifier else Modifier.animateContentSize())
            .combinedClickable(role = Role.Button, onClick = { expanded = !expanded }),
    ) {
        Text(
            text,
            style = Type.body,
            color = LanternColors.text.copy(alpha = 0.92f),
            maxLines = if (expanded) Int.MAX_VALUE else 3,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow },
        )
        if (overflows || expanded) {
            Text(
                stringResource(if (expanded) R.string.hyg_ph_less else CoreR.string.hyg_more),
                style = Type.meta.copy(fontWeight = FontWeight.SemiBold),
                color = LanternColors.text,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun NotForMeBanner(onUndo: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(TileShape)
            .background(LanternColors.surface2)
            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.hyg_ph_hidden_title), style = Type.meta, color = LanternColors.textMuted, modifier = Modifier.weight(1f))
        SecondaryButton(stringResource(CoreR.string.hyg_undo), onClick = onUndo, height = 36.dp, container = Color.Transparent)
    }
}

@Composable
private fun SeasonTabs(detail: TitleDetail, selected: Int?, onSelect: (Int) -> Unit, lang: String, onMenu: () -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().padding(start = Gutter, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(CoreR.string.hyg_episodes), style = Type.rowTitle, color = LanternColors.text, modifier = Modifier.weight(1f))
            if (selected != null) {
                Icon(
                    Icons.Rounded.MoreHoriz,
                    stringResource(CoreR.string.hyg_tw_more_actions),
                    tint = LanternColors.textMuted,
                    modifier = Modifier
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .combinedClickable(role = Role.Button, onClick = onMenu)
                        .padding(10.dp)
                        .size(22.dp),
                )
            }
        }
        Spacer(Modifier.height(LanternSpacing.phoneRowTitleGap))
        LazyRow(contentPadding = PaddingValues(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(detail.seasons, key = { it.number }) { season ->
                HygChip(
                    season.name?.takeIf { it.isNotBlank() } ?: LanternFormat.season(season.number, lang),
                    onClick = { onSelect(season.number) },
                    selected = season.number == selected,
                    count = season.episodeCount,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun EpisodeRow(
    episode: Episode,
    lang: String,
    hidden: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleWatched: () -> Unit,
    onReveal: () -> Unit,
) {
    val title = episode.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.hyg_ph_episode_fallback, episode.number)
    Column(
        Modifier
            .fillMaxWidth()
            .tileClicks("${episode.number}. $title", onClick = onClick, onLongPress = onLongClick)
            .padding(start = Gutter, end = 8.dp, top = 10.dp, bottom = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(136.dp, 77.dp)
                    .clip(TileShape)
                    .background(LanternColors.surface)
                    .then(if (hidden) Modifier.combinedClickable(role = Role.Button, onClick = onReveal, onLongClick = onLongClick) else Modifier),
            ) {
                HygImage(episode.still, episode.thumbHash, null, Modifier.fillMaxSize().spoilerBlur(hidden))
                if (hidden) {
                    SpoilerCover()
                } else {
                    Box(
                        Modifier
                            .align(Alignment.Center)
                            .size(32.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(LanternColors.background.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, tint = LanternColors.text, modifier = Modifier.size(20.dp))
                    }
                }
                val progress = episode.progress
                if (progress != null && progress > 0f && !episode.watched) ProgressLine(progress, Modifier.align(Alignment.BottomCenter))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.hyg_ph_episode_number, episode.number, title),
                    style = Type.body.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
                    color = LanternColors.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val facts = listOfNotNull(
                    episode.runtimeMinutes?.let { LanternFormat.runtime(it, lang) },
                    TitleLogic.airDate(episode.airDate, lang),
                ).joinToString(" · ")
                if (facts.isNotBlank()) Text(facts, style = Type.meta, color = LanternColors.textMuted)
            }
            // The tick: seen or not, one tap to change it.
            val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
            Icon(
                if (episode.watched) Icons.Rounded.CheckCircle else Icons.Rounded.CheckCircleOutline,
                stringResource(if (episode.watched) CoreR.string.hyg_tw_mark_unwatched else CoreR.string.hyg_tw_mark_watched),
                tint = if (episode.watched) LanternColors.success else LanternColors.textFaint,
                modifier = Modifier
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .combinedClickable(
                        role = Role.Checkbox,
                        onClick = {
                            haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            onToggleWatched()
                        },
                    )
                    .padding(10.dp)
                    .size(24.dp),
            )
        }
        when {
            hidden && episode.overview != null -> Text(
                stringResource(CoreR.string.hyg_tw_spoiler_hidden),
                style = Type.meta,
                color = LanternColors.textFaint,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .combinedClickable(role = Role.Button, onClick = onReveal)
                    .padding(vertical = 2.dp),
            )
            else -> episode.overview?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, style = Type.body.copy(fontSize = 14.sp, lineHeight = 20.sp), color = LanternColors.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(end = 8.dp))
            }
        }
    }
}

@Composable
private fun EpisodeSkeleton() {
    Row(Modifier.padding(horizontal = Gutter, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Skeleton(Modifier.size(136.dp, 77.dp))
        Spacer(Modifier.width(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Skeleton(Modifier.size(150.dp, 16.dp), RoundedCornerShape(4.dp))
            Skeleton(Modifier.size(80.dp, 12.dp), RoundedCornerShape(4.dp))
        }
    }
}

@Composable
private fun FriendsBlock(detail: TitleDetail, lang: String) {
    Column(Modifier.padding(horizontal = Gutter)) {
        Text(stringResource(CoreR.string.hyg_friends), style = Type.rowTitle, color = LanternColors.text)
        Spacer(Modifier.height(LanternSpacing.phoneRowTitleGap))
        detail.friendsActivity.take(6).forEach { friend ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(friend.name, null, 36.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(friend.name, style = Type.body.copy(fontWeight = FontWeight.Medium), color = LanternColors.text)
                    TitleLogic.friendStatus(friend.status, lang)?.let { Text(it, style = Type.meta, color = LanternColors.textMuted) }
                }
                friend.rating?.let {
                    Icon(Icons.Rounded.Star, null, tint = LanternColors.accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(LanternFormat.score(it, lang) ?: "", style = Type.body.copy(fontWeight = FontWeight.SemiBold), color = LanternColors.text)
                }
            }
        }
    }
}

@Composable
private fun TitleSkeleton(artwork: String?, thumbHash: String?) {
    val shared = LocalLanternSharedElements.current
    Column(Modifier.fillMaxSize()) {
        Box(shared.target(Modifier.fillMaxWidth().aspectRatio(0.92f)).background(LanternColors.surface)) {
            if (artwork != null || thumbHash != null) HygImage(artwork, thumbHash, null, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to LanternColors.background)))
        }
        Column(Modifier.padding(horizontal = Gutter), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Skeleton(Modifier.size(180.dp, 16.dp), RoundedCornerShape(4.dp))
            Skeleton(Modifier.fillMaxWidth().height(48.dp), RoundedCornerShape(50))
            Skeleton(Modifier.fillMaxWidth().height(60.dp), RoundedCornerShape(8.dp))
        }
    }
}

@Composable
private fun BackdropGalleryRow(backdrops: List<String>, title: String) {
    var viewingIndex by remember { mutableStateOf<Int?>(null) }
    Column(Modifier.fillMaxWidth()) {
        Text(
            stringResource(CoreR.string.hyg_tw_gallery),
            style = Type.rowTitle,
            color = LanternColors.text,
            modifier = Modifier.padding(horizontal = Gutter),
        )
        Spacer(Modifier.height(LanternSpacing.phoneRowTitleGap))
        LazyRow(
            contentPadding = PaddingValues(horizontal = Gutter),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(backdrops.size) { idx ->
                HygImage(
                    backdrops[idx],
                    null,
                    title,
                    Modifier
                        .width(220.dp)
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { viewingIndex = idx },
                )
            }
        }
    }
    viewingIndex?.let { start ->
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { viewingIndex = null },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        ) {
            var current by remember(start) { mutableStateOf(start) }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.94f))
                    .clickable {
                        current = if (current + 1 < backdrops.size) current + 1 else -1
                        if (current < 0) viewingIndex = null
                    },
            ) {
                if (current in backdrops.indices) {
                    HygImage(
                        backdrops[current],
                        null,
                        title,
                        Modifier.fillMaxWidth().aspectRatio(16f / 9f).align(Alignment.Center),
                    )
                    Text(
                        "${current + 1} / ${backdrops.size}",
                        style = Type.meta,
                        color = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 32.dp),
                    )
                }
            }
        }
    }
}
