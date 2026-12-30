package io.github.steffenbb.lanterntv.phone.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.core.R as CoreR
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.core.ui.PageUiState
import io.github.steffenbb.lanterntv.phone.R
import io.github.steffenbb.lanterntv.phone.home.HygSnackbar
import io.github.steffenbb.lanterntv.phone.home.TopBarHeight
import io.github.steffenbb.lanterntv.phone.logic.ComingDate
import io.github.steffenbb.lanterntv.phone.logic.LanternTab
import io.github.steffenbb.lanterntv.phone.logic.NewAndComingLogic
import io.github.steffenbb.lanterntv.phone.rows.LanternRow
import io.github.steffenbb.lanterntv.phone.rows.RowActions
import io.github.steffenbb.lanterntv.phone.rows.SkeletonRow
import io.github.steffenbb.lanterntv.phone.ui.ArtTile
import io.github.steffenbb.lanterntv.phone.ui.Avatar
import io.github.steffenbb.lanterntv.phone.ui.ErrorState
import io.github.steffenbb.lanterntv.phone.ui.Gutter
import io.github.steffenbb.lanterntv.phone.ui.HygImage
import io.github.steffenbb.lanterntv.phone.ui.LocalLanternSharedElements
import io.github.steffenbb.lanterntv.phone.ui.LocalToday
import io.github.steffenbb.lanterntv.phone.ui.ProgressLine
import io.github.steffenbb.lanterntv.phone.ui.TileShape
import io.github.steffenbb.lanterntv.phone.ui.Type
import io.github.steffenbb.lanterntv.phone.ui.bottomScrim
import io.github.steffenbb.lanterntv.phone.ui.cardLabel
import io.github.steffenbb.lanterntv.phone.ui.currentLanguage
import io.github.steffenbb.lanterntv.phone.ui.sharedKey
import io.github.steffenbb.lanterntv.phone.ui.tileClicks

// ---- Bottom bar ----

/** Height of the bar's content, above the navigation bar inset. */
val LanternBottomBarHeight: Dp = 64.dp

/**
 * The Lantern bottom tabs: Hjem, Film, Serier, Nyt og kommende, Min side.
 * A dark warm bar with a hairline on top; the chosen tab's icon sits on an
 * accent pill. Pads itself past the navigation bar.
 */
@Composable
fun LanternBottomBar(
    selected: LanternTab,
    onSelect: (LanternTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(
        modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to LanternColors.surface.copy(alpha = 0.97f),
                    1f to LanternColors.background,
                ),
            ),
    ) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(LanternColors.outline.copy(alpha = 0.7f)))
        Row(
            Modifier
                .fillMaxWidth()
                .height(LanternBottomBarHeight)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LanternTab.entries.forEach { tab ->
                BarItem(tab, tab == selected, onClick = { onSelect(tab) })
            }
        }
        Spacer(Modifier.height(navBottom))
    }
}

@Composable
private fun RowScope.BarItem(tab: LanternTab, selected: Boolean, onClick: () -> Unit) {
    val label = stringResource(tabLabel(tab))
    val tint = if (selected) LanternColors.accent else LanternColors.textMuted
    Column(
        Modifier
            // "Nyt og kommende" is the longest name: its slot is a little wider.
            .weight(if (tab == LanternTab.NEW) 1.4f else 1f)
            .fillMaxSize()
            .clip(RoundedCornerShape(16.dp))
            .semantics {
                contentDescription = label
                this.selected = selected
            }
            .combinedClickable(role = Role.Tab, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val pillColor by androidx.compose.animation.animateColorAsState(
            targetValue = if (selected) LanternColors.accent.copy(alpha = 0.16f) else Color.Transparent,
            label = "tabPillColor",
        )
        val pillWidth by androidx.compose.animation.core.animateDpAsState(
            targetValue = if (selected) 52.dp else 32.dp,
            animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 420f),
            label = "tabPillWidth",
        )
        Box(
            Modifier
                .size(width = pillWidth, height = 30.dp)
                .clip(RoundedCornerShape(50))
                .background(pillColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(tabIcon(tab), null, tint = tint, modifier = Modifier.size(23.dp))
        }
        Spacer(Modifier.height(3.dp))
        Text(
            label,
            style = Type.label.copy(fontSize = 10.5.sp, lineHeight = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
            color = if (selected) LanternColors.text else LanternColors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

fun tabLabel(tab: LanternTab): Int = when (tab) {
    LanternTab.HOME -> CoreR.string.hyg_home
    LanternTab.MOVIES -> CoreR.string.hyg_movies
    LanternTab.SERIES -> CoreR.string.hyg_series
    LanternTab.NEW -> CoreR.string.hyg_new_and_coming
    LanternTab.MINE -> CoreR.string.hyg_my_page
}

private fun tabIcon(tab: LanternTab): ImageVector = when (tab) {
    LanternTab.HOME -> Icons.Rounded.Home
    LanternTab.MOVIES -> Icons.Rounded.Movie
    LanternTab.SERIES -> Icons.Rounded.Tv
    LanternTab.NEW -> Icons.Rounded.NewReleases
    LanternTab.MINE -> Icons.Rounded.Person
}

// ---- Shared top bar ----

/** A tab's top bar: its name, then the app's own actions (search, remote, profile). */
@Composable
fun TabTitleBar(title: String, topActions: (@Composable () -> Unit)?, modifier: Modifier = Modifier) {
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Row(
        modifier
            .fillMaxWidth()
            .background(LanternColors.background.copy(alpha = 0.94f))
            .padding(top = statusTop)
            .height(TopBarHeight)
            .padding(start = Gutter, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = Type.headline, color = LanternColors.text, maxLines = 1, modifier = Modifier.weight(1f))
        topActions?.invoke()
    }
}

// ---- Nyt og kommende ----

/**
 * "Nyt og kommende": lantern-tv-api's page "new" in its own order (new
 * episodes, coming, new seasons, people you follow, new for you, released,
 * your requests), as larger cards with their dates. [state] of any other
 * page (the fallback, when "new" fails) is put together from its new, just
 * released, new-season and coming rows. An empty state when there are none.
 */
@Composable
fun NewAndComingContent(
    state: PageUiState,
    actions: RowActions,
    modifier: Modifier = Modifier,
    hiddenRows: Collection<String> = emptyList(),
    bottomInset: Dp = 0.dp,
    topActions: (@Composable () -> Unit)? = null,
    onRetry: () -> Unit = {},
    onTrailerFeed: ((List<io.github.steffenbb.lanterntv.api.model.Card>) -> Unit)? = null,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    listState: LazyListState = rememberLazyListState(),
) {
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val serverPage = state.pageId == NewAndComingLogic.PAGE_ID
    val parts = if (serverPage) NewAndComingLogic.pageParts(state, hiddenRows) else NewAndComingLogic.parts(state, hiddenRows)
    val trailerCards = remember(parts) {
        parts.flatMap { it.row.items }
            .distinctBy { it.id }
            .filter { io.github.steffenbb.lanterntv.core.media.TrailerPreviews.source(it.preview, youtubeAllowed = true) is io.github.steffenbb.lanterntv.core.media.PreviewSource.YouTube }
    }
    Box(modifier.fillMaxSize().background(LanternColors.background)) {
        when {
            state.loading -> Column(Modifier.padding(top = statusTop + TopBarHeight + 8.dp)) {
                repeat(3) {
                    SkeletonRow(io.github.steffenbb.lanterntv.api.model.Style.LANDSCAPE)
                    Spacer(Modifier.height(LanternSpacing.phoneRowGap))
                }
            }
            parts.isEmpty() && state.failure != null -> ErrorState(state.failure, onRetry, Modifier.fillMaxSize())
            parts.isEmpty() -> EmptyNew(Modifier.fillMaxSize().padding(top = statusTop + TopBarHeight))
            else -> LazyColumn(
                state = listState,
                contentPadding = PaddingValues(top = statusTop + TopBarHeight + 4.dp, bottom = bottomInset + 32.dp),
                verticalArrangement = Arrangement.spacedBy(LanternSpacing.phoneRowGap + 4.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (onTrailerFeed != null && trailerCards.isNotEmpty()) {
                    item(key = "trailer-feed", contentType = "trailer-feed") {
                        Row(Modifier.padding(horizontal = Gutter)) {
                            io.github.steffenbb.lanterntv.phone.ui.HygChip(
                                text = stringResource(CoreR.string.hyg_trailers_feed),
                                onClick = { onTrailerFeed(trailerCards) },
                                selected = true,
                                accentWhenSelected = true,
                                leading = Icons.Rounded.AutoAwesome,
                            )
                        }
                    }
                }
                items(parts, key = { it.row.id }, contentType = { it.row.style }) { part ->
                    // The server's row titles say what the section is; the fallback's rows need the label.
                    NewPart(part, actions, eyebrow = !serverPage)
                }
            }
        }
        TabTitleBar(stringResource(CoreR.string.hyg_new_and_coming), topActions)
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = bottomInset + 12.dp, start = Gutter, end = Gutter)) { HygSnackbar(it) }
    }
}

@Composable
private fun NewPart(part: NewAndComingLogic.Part, actions: RowActions, eyebrow: Boolean) {
    val row = part.row
    if (row.kind == io.github.steffenbb.lanterntv.core.calendar.CalendarAgenda.KIND) {
        // "Denne uge": the calendar as an agenda, not a row of the titles "Kommer snart" shows.
        val navigator = io.github.steffenbb.lanterntv.phone.LocalLanternNavigator.current
        io.github.steffenbb.lanterntv.phone.calendar.CalendarWeekBlock(
            row = row,
            week = io.github.steffenbb.lanterntv.core.calendar.LocalCalendarWeek.current,
            actions = io.github.steffenbb.lanterntv.phone.calendar.LocalAgendaActions.current,
            onOpenFull = navigator::openCalendar,
        )
        return
    }
    val posters = row.style == io.github.steffenbb.lanterntv.api.model.Style.POSTER || row.style == io.github.steffenbb.lanterntv.api.model.Style.BECAUSE ||
        row.style == io.github.steffenbb.lanterntv.api.model.Style.FRIENDS
    val seeAll = NewAndComingLogic.showSeeAll(row, posters)
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (seeAll) Modifier.combinedClickable(role = Role.Button, onClick = { actions.seeAll(row) }) else Modifier)
                .padding(horizontal = Gutter),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                if (eyebrow) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(sectionColor(part.section)))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(sectionLabel(part.section)).uppercase(),
                            style = Type.label.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp),
                            color = sectionColor(part.section),
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(row.title, style = Type.rowTitle, color = LanternColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(sectionColor(part.section)))
                        Spacer(Modifier.width(10.dp))
                        Text(row.title, style = Type.rowTitle, color = LanternColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (seeAll) {
                Text(stringResource(CoreR.string.hyg_see_all), style = Type.label.copy(fontWeight = FontWeight.SemiBold), color = LanternColors.textMuted)
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = LanternColors.textMuted, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.height(LanternSpacing.phoneRowTitleGap))
        LazyRow(
            contentPadding = PaddingValues(horizontal = Gutter),
            horizontalArrangement = Arrangement.spacedBy(if (posters) LanternSpacing.phoneTileGap else 12.dp),
        ) {
            items(row.items, key = { it.id }, contentType = { if (posters) "poster" else "new" }) { card ->
                if (posters) NewPosterCard(card, row, part.section, actions) else NewCard(card, row, part.section, actions)
            }
        }
    }
}

private fun sectionLabel(section: NewAndComingLogic.Section): Int = when (section) {
    NewAndComingLogic.Section.NEW_EPISODES -> CoreR.string.hyg_new_episodes
    NewAndComingLogic.Section.NEW -> CoreR.string.hyg_new_on_lantern
    NewAndComingLogic.Section.RELEASED -> CoreR.string.hyg_released_recently
    NewAndComingLogic.Section.NEW_SEASONS -> CoreR.string.hyg_new_seasons
    NewAndComingLogic.Section.COMING -> CoreR.string.hyg_coming_soon
    NewAndComingLogic.Section.PEOPLE -> CoreR.string.hyg_people_you_follow
    NewAndComingLogic.Section.FOR_YOU -> CoreR.string.hyg_new_for_you
    NewAndComingLogic.Section.REQUESTS -> CoreR.string.hyg_your_requests
}

private fun sectionColor(section: NewAndComingLogic.Section): Color = when (section) {
    NewAndComingLogic.Section.COMING -> LanternColors.accent
    NewAndComingLogic.Section.NEW_SEASONS, NewAndComingLogic.Section.NEW_EPISODES -> LanternColors.success
    NewAndComingLogic.Section.REQUESTS, NewAndComingLogic.Section.PEOPLE -> LanternColors.accentDeep
    else -> LanternColors.text
}

private val NewCardWidth = 296.dp
private val NewCardHeight = 166.dp

/** A small chip over a card's art: a date, a request's state. */
@Composable
private fun CardChip(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        style = Type.label.copy(fontWeight = FontWeight.SemiBold),
        color = color,
        maxLines = 1,
        modifier = modifier
            .padding(8.dp)
            .background(LanternColors.background.copy(alpha = 0.82f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

/**
 * A large 16:9 card: a date chip ("I dag", "Fre 3. jan", or the card's
 * first badge), a countdown for what is still to come ("om 3 dage"), and
 * the title with "S4:E2" and the rest of its meta under it.
 */
@Composable
private fun NewCard(card: Card, row: Row, section: NewAndComingLogic.Section, actions: RowActions) {
    val shared = LocalLanternSharedElements.current
    val key = sharedKey(card.id, row.id)
    val lang = currentLanguage()
    val today = LocalToday.current()
    val date = ComingDate.of(card)
    val coming = section == NewAndComingLogic.Section.COMING
    Column(Modifier.width(NewCardWidth)) {
        ArtTile(
            shared.source(Modifier.size(NewCardWidth, NewCardHeight), key)
                .tileClicks(cardLabel(card), onClick = { actions.open(card, row, key) }, onLongPress = { actions.longPress(card, row) }),
        ) {
            HygImage(card.artwork.backdrop ?: card.artwork.still ?: card.artwork.poster, card.artwork.thumbHash, card.title, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().bottomScrim(0.8f, 0.5f))
            val chip = date?.let { ComingDate.dayChip(it, today, lang) } ?: card.badges.firstOrNull()
            if (chip != null) CardChip(chip, if (coming) LanternColors.accent else LanternColors.text)
            val countdown = date?.let { io.github.steffenbb.lanterntv.core.format.LanternFormat.countdown(it, today, lang) }
                ?.takeIf { ComingDate.daysUntil(date, today) > 1 }
                ?: if (coming && date != null && ComingDate.daysUntil(date, today) < 0) stringResource(R.string.hyg_ph_out_now) else null
            if (countdown != null) {
                Text(
                    countdown,
                    style = Type.label.copy(fontWeight = FontWeight.SemiBold),
                    color = LanternColors.text,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
                )
            }
            card.progress?.takeIf { it > 0f }?.let { ProgressLine(it, Modifier.align(Alignment.BottomCenter)) }
        }
        Spacer(Modifier.height(8.dp))
        Text(card.title, style = Type.body.copy(fontWeight = FontWeight.SemiBold), color = LanternColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val line = ComingDate.otherMeta(card).plus(listOfNotNull(card.callout)).distinct().joinToString(" · ")
        if (line.isNotEmpty()) {
            Text(line, style = Type.meta, color = LanternColors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * A 2:3 poster for the page's poster rows (people you follow, requests):
 * a request's state as a chip ("Venter", "Klar" in green), else the date;
 * the title and the date or reason under it.
 */
@Composable
private fun NewPosterCard(card: Card, row: Row, section: NewAndComingLogic.Section, actions: RowActions) {
    val shared = LocalLanternSharedElements.current
    val key = sharedKey(card.id, row.id)
    val lang = currentLanguage()
    val today = LocalToday.current()
    val date = ComingDate.of(card)
    val request = section == NewAndComingLogic.Section.REQUESTS
    Column(Modifier.width(112.dp)) {
        ArtTile(
            shared.source(Modifier.size(112.dp, 168.dp), key)
                .tileClicks(cardLabel(card), onClick = { actions.open(card, row, key) }, onLongPress = { actions.longPress(card, row) }),
        ) {
            HygImage(card.artwork.poster, card.artwork.thumbHash, card.title, Modifier.fillMaxSize())
            if (request && card.callout != null) {
                val ready = NewAndComingLogic.requestReady(card.callout)
                CardChip(card.callout!!, if (ready) LanternColors.success else LanternColors.accent, Modifier.padding(0.dp))
            } else if (date != null) {
                CardChip(ComingDate.dayChip(date, today, lang), LanternColors.text)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(card.title, style = Type.label.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = LanternColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val under = when {
            request -> date?.let { io.github.steffenbb.lanterntv.core.format.LanternFormat.ago(it, today, lang) ?: ComingDate.chip(it, lang) }
            else -> card.callout ?: card.meta.firstOrNull()
        }
        if (!under.isNullOrBlank()) {
            Text(under, style = Type.label, color = LanternColors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun EmptyNew(modifier: Modifier) {
    Column(modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Rounded.NewReleases, null, tint = LanternColors.textFaint, modifier = Modifier.size(44.dp))
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(CoreR.string.hyg_new_and_coming_empty),
            style = Type.body,
            color = LanternColors.textMuted,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

// ---- Min side ----

/** Who is browsing, for Min side's header. */
@Immutable
data class MySideProfile(val name: String, val avatarUrl: String? = null, val subtitle: String? = null)

/** Where Min side's entries go: the app's own screens. Null entries are not shown. */
@Immutable
data class MySideEntries(
    val myList: (() -> Unit)? = null,
    val downloads: (() -> Unit)? = null,
    val calendar: (() -> Unit)? = null,
    val history: (() -> Unit)? = null,
    val libraries: (() -> Unit)? = null,
    val forYou: (() -> Unit)? = null,
    val requests: (() -> Unit)? = null,
    val settings: (() -> Unit)? = null,
    val switchProfile: (() -> Unit)? = null,
    val signOut: (() -> Unit)? = null,
)

/**
 * Min side: the profile, "Fortsæt med at se" and "Min liste" from the home
 * page, then the app's own screens that are not tabs here (Downloads,
 * Kalender, Historik, Biblioteker, Til dig, Ønsker, Indstillinger), calm
 * mode, switch profile and sign out.
 */
@Composable
fun MySideContent(
    profile: MySideProfile,
    continueRow: Row?,
    myListRow: Row?,
    entries: MySideEntries,
    actions: RowActions,
    calm: Boolean,
    onCalm: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
    topActions: (@Composable () -> Unit)? = null,
    spoilers: Boolean = true,
    onSpoilers: ((Boolean) -> Unit)? = null,
    /** "Mine lister": the person's own and smart lists. */
    onMyLists: (() -> Unit)? = null,
    /** "Søg efter opdatering": the in-app updater's check. */
    onCheckUpdate: (() -> Unit)? = null,
    /** "Titelmelodier": a series' theme on its title page. */
    themeSongs: Boolean = true,
    onThemeSongs: ((Boolean) -> Unit)? = null,
    /** "Trailere fra YouTube": previews in the hero (never on mobile data). */
    youtubeTrailers: Boolean = true,
    onYoutubeTrailers: ((Boolean) -> Unit)? = null,
    /** "Lyd på trailere": the hero trailer's sound fades in (only with the ringer on). */
    trailerSound: Boolean = true,
    onTrailerSound: ((Boolean) -> Unit)? = null,
    /** Primary subtitle override for new plays (null = standard by app language). */
    primarySubtitle: String? = null,
    onPrimarySubtitle: ((String?) -> Unit)? = null,
    /** Secondary subtitle override for new plays (null = standard English). */
    secondarySubtitle: String? = null,
    onSecondarySubtitle: ((String?) -> Unit)? = null,
    /** Auto-subtitles on skip-back (tvOS 18-style). */
    rewindSubtitles: Boolean = true,
    onRewindSubtitles: ((Boolean) -> Unit)? = null,
    /** "Venner": friends, requests and recommendations; [friendsBadge] recommendations not opened yet. */
    onFriends: (() -> Unit)? = null,
    friendsBadge: Int = 0,
    /** Wave 4: "Dit år", "Din måned" and "Sæsonpynt". */
    extras: MySideExtras? = null,
) {
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Box(modifier.fillMaxSize().background(LanternColors.background)) {
        LazyColumn(
            contentPadding = PaddingValues(top = statusTop + TopBarHeight, bottom = bottomInset + 32.dp),
            verticalArrangement = Arrangement.spacedBy(LanternSpacing.phoneRowGap),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "profile") { ProfileHeader(profile, entries.switchProfile) }
            if (continueRow != null) item(key = "continue") { LanternRow(continueRow, actions) }
            if (myListRow != null) item(key = "mylist") { LanternRow(myListRow, actions) }
            item(key = "entries") {
                EntryGroup {
                    entries.myList?.let { Entry(Icons.Rounded.Bookmark, stringResource(CoreR.string.hyg_my_list), it) }
                    onMyLists?.let { Entry(Icons.AutoMirrored.Rounded.List, stringResource(CoreR.string.hyg_w_my_lists), it) }
                    onFriends?.let { Entry(Icons.Rounded.Group, stringResource(CoreR.string.hyg_so_friends), it, badge = friendsBadge) }
                    entries.downloads?.let { Entry(Icons.Rounded.DownloadForOffline, stringResource(CoreR.string.hyg_downloads), it) }
                    entries.calendar?.let { Entry(Icons.Rounded.CalendarMonth, stringResource(CoreR.string.hyg_calendar), it) }
                    entries.history?.let { Entry(Icons.Rounded.History, stringResource(CoreR.string.hyg_history), it) }
                    extras?.let { x ->
                        Entry(Icons.Rounded.AutoAwesome, io.github.steffenbb.lanterntv.core.extras.ui.wrapupTitle(x.year, null), { x.onOpen(x.year, null) })
                        Entry(Icons.Rounded.CalendarMonth, io.github.steffenbb.lanterntv.core.extras.ui.wrapupTitle(x.lastMonth.year, x.lastMonth.month), { x.onOpen(x.lastMonth.year, x.lastMonth.month) })
                    }
                }
            }
            item(key = "more") {
                EntryGroup {
                    entries.libraries?.let { Entry(Icons.Rounded.VideoLibrary, stringResource(CoreR.string.hyg_libraries), it) }
                    entries.forYou?.let { Entry(Icons.Rounded.AutoAwesome, stringResource(CoreR.string.hyg_for_you), it) }
                    entries.requests?.let { Entry(Icons.Rounded.PlaylistAdd, stringResource(CoreR.string.hyg_requests), it) }
                    entries.settings?.let { Entry(Icons.Rounded.Settings, stringResource(CoreR.string.hyg_settings), it) }
                    onCheckUpdate?.let { Entry(Icons.Rounded.SystemUpdate, stringResource(CoreR.string.hyg_up_check), it) }
                }
            }
            item(key = "calm") {
                EntryGroup {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .combinedClickable(role = Role.Switch, onClick = { onCalm(!calm) })
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.hyg_ph_calm_mode), style = Type.body, color = LanternColors.text)
                            Text(stringResource(R.string.hyg_ph_calm_mode_hint), style = Type.meta, color = LanternColors.textMuted)
                        }
                        Switch(
                            checked = calm,
                            onCheckedChange = onCalm,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = LanternColors.onAccent,
                                checkedTrackColor = LanternColors.accent,
                                uncheckedThumbColor = LanternColors.textMuted,
                                uncheckedTrackColor = LanternColors.surface2,
                                uncheckedBorderColor = LanternColors.outline,
                            ),
                        )
                    }
                    if (onSpoilers != null) {
                        io.github.steffenbb.lanterntv.phone.title.SwitchRow(
                            stringResource(CoreR.string.hyg_tw_spoiler_setting),
                            stringResource(CoreR.string.hyg_tw_spoiler_setting_hint),
                            spoilers,
                            onSpoilers,
                        )
                    }
                    if (extras != null) {
                        io.github.steffenbb.lanterntv.phone.title.SwitchRow(
                            stringResource(CoreR.string.hyg_x_seasonal),
                            stringResource(CoreR.string.hyg_x_seasonal_hint),
                            extras.seasonal,
                            extras.onSeasonal,
                        )
                    }
                    if (onThemeSongs != null) {
                        io.github.steffenbb.lanterntv.phone.title.SwitchRow(
                            stringResource(CoreR.string.hyg_media_theme_songs),
                            stringResource(CoreR.string.hyg_media_theme_songs_hint),
                            themeSongs,
                            onThemeSongs,
                        )
                    }
                    if (onYoutubeTrailers != null) {
                        io.github.steffenbb.lanterntv.phone.title.SwitchRow(
                            stringResource(CoreR.string.hyg_media_youtube_trailers),
                            stringResource(CoreR.string.hyg_media_youtube_trailers_hint),
                            youtubeTrailers,
                            onYoutubeTrailers,
                        )
                    }
                    if (onTrailerSound != null) {
                        io.github.steffenbb.lanterntv.phone.title.SwitchRow(
                            stringResource(CoreR.string.hyg_media_trailer_sound),
                            stringResource(CoreR.string.hyg_media_trailer_sound_hint),
                            trailerSound,
                            onTrailerSound,
                        )
                    }
                    if (onPrimarySubtitle != null) {
                        val isDanish = androidx.compose.ui.platform.LocalConfiguration.current
                            .locales.get(0)?.language.equals("da", ignoreCase = true)
                        SubtitleLanguageRow(
                            title = stringResource(CoreR.string.hyg_sub_primary),
                            hint = stringResource(CoreR.string.hyg_sub_primary_hint),
                            selected = primarySubtitle,
                            standardLabel = stringResource(
                                if (isDanish) CoreR.string.hyg_sub_standard_primary_da
                                else CoreR.string.hyg_sub_standard_primary_hi,
                            ),
                            onSelect = onPrimarySubtitle,
                        )
                    }
                    if (onSecondarySubtitle != null) {
                        SubtitleLanguageRow(
                            title = stringResource(CoreR.string.hyg_sub_secondary),
                            hint = stringResource(CoreR.string.hyg_sub_secondary_hint),
                            selected = secondarySubtitle,
                            standardLabel = stringResource(CoreR.string.hyg_sub_standard_secondary_en),
                            onSelect = onSecondarySubtitle,
                        )
                    }
                    if (onRewindSubtitles != null) {
                        io.github.steffenbb.lanterntv.phone.title.SwitchRow(
                            stringResource(CoreR.string.hyg_sub_rewind),
                            stringResource(CoreR.string.hyg_sub_rewind_hint),
                            rewindSubtitles,
                            onRewindSubtitles,
                        )
                    }
                }
            }
            if (entries.signOut != null) {
                item(key = "signout") {
                    EntryGroup {
                        Entry(Icons.AutoMirrored.Rounded.Logout, stringResource(CoreR.string.hyg_sign_out), entries.signOut, chevron = false, color = LanternColors.accentDeep)
                    }
                }
            }
        }
        TabTitleBar(stringResource(CoreR.string.hyg_my_page), topActions)
    }
}

@Composable
private fun ProfileHeader(profile: MySideProfile, onSwitch: (() -> Unit)?) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Gutter, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.border(2.dp, LanternColors.accentGradient, CircleShape).padding(4.dp)) {
            Avatar(profile.name.ifBlank { "?" }, profile.avatarUrl, 64.dp)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(profile.name, style = Type.headline, color = LanternColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            profile.subtitle?.let { Text(it, style = Type.meta, color = LanternColors.textMuted, maxLines = 1) }
        }
        if (onSwitch != null) {
            Row(
                Modifier
                    .heightIn(min = 36.dp)
                    .clip(RoundedCornerShape(50))
                    .background(LanternColors.surface2)
                    .border(1.dp, LanternColors.outline, RoundedCornerShape(50))
                    .combinedClickable(role = Role.Button, onClick = onSwitch)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.SwapHoriz, null, tint = LanternColors.text, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(CoreR.string.hyg_switch_profile), style = Type.label.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = LanternColors.text)
            }
        }
    }
}

/** A rounded group of entries on `surface`. */
@Composable
private fun EntryGroup(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Gutter)
            .clip(TileShape)
            .background(LanternColors.surface),
    ) { content() }
}

@Composable
private fun Entry(icon: ImageVector, label: String, onClick: () -> Unit, chevron: Boolean = true, color: Color = LanternColors.text, badge: Int = 0) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .combinedClickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(LanternColors.surface2), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (color == LanternColors.text) LanternColors.accent else color, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(14.dp))
        Text(label, style = Type.body, color = color, modifier = Modifier.weight(1f), maxLines = 1)
        if (badge > 0) {
            Text(
                badge.toString(),
                style = Type.label.copy(fontWeight = FontWeight.Bold),
                color = LanternColors.onAccent,
                modifier = Modifier.background(LanternColors.accent, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 1.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        if (chevron) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = LanternColors.textFaint, modifier = Modifier.size(22.dp))
    }
}

/** Min side's wave 4 entries: "Dit 2026", "Din november" and the "Sæsonpynt" switch. */
data class MySideExtras(
    val year: Int,
    val lastMonth: io.github.steffenbb.lanterntv.core.extras.WrapupOffer,
    val onOpen: (year: Int, month: Int?) -> Unit,
    val seasonal: Boolean,
    val onSeasonal: (Boolean) -> Unit,
)

@Composable
private fun SubtitleLanguageRow(
    title: String,
    hint: String,
    selected: String?,
    standardLabel: String,
    onSelect: (String?) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val options: List<Pair<String?, String>> = listOf(
        null to standardLabel,
        io.github.steffenbb.lanterntv.core.data.LanternPreferences.SUBTITLE_DA to stringResource(CoreR.string.hyg_sub_lang_da),
        io.github.steffenbb.lanterntv.core.data.LanternPreferences.SUBTITLE_EN to stringResource(CoreR.string.hyg_sub_lang_en),
        io.github.steffenbb.lanterntv.core.data.LanternPreferences.SUBTITLE_HI to stringResource(CoreR.string.hyg_sub_lang_hi),
        io.github.steffenbb.lanterntv.core.data.LanternPreferences.SUBTITLE_OFF to stringResource(CoreR.string.hyg_sub_lang_off),
    )
    val currentLabel = options.firstOrNull { it.first == selected }?.second ?: standardLabel
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .combinedClickable(role = Role.Button, onClick = { open = true })
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.body, color = LanternColors.text)
            Text(hint, style = Type.meta, color = LanternColors.textMuted)
        }
        Spacer(Modifier.width(12.dp))
        Text(
            currentLabel,
            style = Type.label.copy(fontWeight = FontWeight.SemiBold),
            color = LanternColors.accent,
            maxLines = 1,
        )
        Spacer(Modifier.width(2.dp))
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = LanternColors.textFaint, modifier = Modifier.size(20.dp))
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            containerColor = LanternColors.surface,
            titleContentColor = LanternColors.text,
            textContentColor = LanternColors.text,
            title = { Text(title, style = Type.headline) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    options.forEach { (code, label) ->
                        val isSelected = code == selected
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) LanternColors.surface2 else Color.Transparent)
                                .combinedClickable(
                                    role = Role.RadioButton,
                                    onClick = {
                                        onSelect(code)
                                        open = false
                                    },
                                )
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                label,
                                style = Type.body.copy(fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal),
                                color = if (isSelected) LanternColors.accent else LanternColors.text,
                                modifier = Modifier.weight(1f),
                            )
                            if (isSelected) {
                                Icon(Icons.Rounded.Check, null, tint = LanternColors.accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { open = false }) {
                    Text(stringResource(android.R.string.cancel), color = LanternColors.textMuted)
                }
            },
        )
    }
}
