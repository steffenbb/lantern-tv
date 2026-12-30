package io.github.steffenbb.lanterntv.phone.person

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.steffenbb.lanterntv.api.model.PersonAward
import io.github.steffenbb.lanterntv.api.model.PersonPage
import io.github.steffenbb.lanterntv.api.model.Row as ApiRow
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.core.R as CoreR
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import io.github.steffenbb.lanterntv.core.ui.LanternPersonViewModel
import io.github.steffenbb.lanterntv.core.ui.PersonUiState
import io.github.steffenbb.lanterntv.phone.LocalLanternNavigator
import io.github.steffenbb.lanterntv.phone.R
import io.github.steffenbb.lanterntv.phone.feedback.FeedbackSheets
import io.github.steffenbb.lanterntv.phone.feedback.rememberFeedbackController
import io.github.steffenbb.lanterntv.phone.home.HygSnackbar
import io.github.steffenbb.lanterntv.phone.home.ScreenRowActions
import io.github.steffenbb.lanterntv.phone.rows.LanternRow
import io.github.steffenbb.lanterntv.phone.rows.RowActions
import io.github.steffenbb.lanterntv.phone.rows.SkeletonRow
import io.github.steffenbb.lanterntv.phone.ui.ErrorState
import io.github.steffenbb.lanterntv.phone.ui.Gutter
import io.github.steffenbb.lanterntv.phone.ui.HygImage
import io.github.steffenbb.lanterntv.phone.ui.ScrimIconButton
import io.github.steffenbb.lanterntv.phone.ui.Skeleton
import io.github.steffenbb.lanterntv.phone.ui.TileShape
import io.github.steffenbb.lanterntv.phone.ui.Type
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** A person's page for TMDB person [personId], bound to its view model. */
@Composable
fun LanternPhonePerson(
    personId: String,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
) {
    val navigator = LocalLanternNavigator.current
    val viewModel = koinViewModel<LanternPersonViewModel>(key = "lantern-person-$personId") { parametersOf(personId) }
    val state by viewModel.state.collectAsState()
    val feedback = rememberFeedbackController()
    LifecycleResumeEffect(viewModel) {
        onPauseOrDispose { viewModel.onPause() }
    }
    val rowActions = remember(viewModel, navigator, feedback) {
        ScreenRowActions(
            navigator,
            feedback,
            openCard = { card, rowId -> viewModel.open(card, rowId) },
            openRow = { row -> NavIntent.OpenRow(row.id, null) },
            report = { rowId, ids -> rowId?.let { viewModel.onVisible(it, ids) } },
        )
    }
    PhonePersonContent(
        state = state,
        rowActions = rowActions,
        onBack = navigator::back,
        onRetry = viewModel::retry,
        onFollow = viewModel::toggleFollow,
        modifier = modifier,
        bottomInset = bottomInset,
        snackbar = feedback.snackbar,
    )
    FeedbackSheets(feedback)
}

/**
 * The person page: a blurred wash of their photo behind the portrait, name,
 * birth year and what they are known for, a "Følg" / "Følger" button
 * (Lantern Track's follow: titles by them that come to Silo become alerts;
 * it flips at once with a haptic tick and rolls back with a line when the
 * server says no), the biography (four lines, "Mere" expands), then their
 * awards strip, movie franchises, and titles as rows ("Som skuespiller",
 * "Som instruktør"), each with "Se alle".
 */
@Composable
fun PhonePersonContent(
    state: PersonUiState,
    rowActions: RowActions,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onFollow: () -> Unit = {},
    bottomInset: Dp = 0.dp,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    initiallyExpanded: Boolean = false,
) {
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val person = state.person
    val navigator = io.github.steffenbb.lanterntv.phone.LocalLanternNavigator.current
    var filterKey by remember(person?.id) { mutableStateOf("all") }
    val cardsById = remember(person?.rows, person?.collections) {
        buildMap {
            person?.rows?.forEach { r -> r.items.forEach { putIfAbsent(it.id, it) } }
            person?.collections?.forEach { c -> c.items.forEach { putIfAbsent(it.id, it) } }
        }
    }
    val shownRows = remember(person?.rows, filterKey) {
        val base = person?.rows.orEmpty()
        when (filterKey) {
            "all" -> base
            "unseen" -> base.mapNotNull { r ->
                val unseen = r.items.filterNot { it.badges.any { b -> b.equals("watched", true) || b.equals("seen", true) } || (it.progress ?: 0f) >= 0.95f }
                if (unseen.isEmpty()) null else r.copy(items = unseen)
            }
            else -> base.filter { it.id.endsWith(":$filterKey") }
        }
    }
    Box(modifier.fillMaxSize().background(LanternColors.background)) {
        when {
            person == null && state.loading -> PersonSkeleton(statusTop)
            person == null -> ErrorState(state.failure, onRetry, Modifier.fillMaxSize())
            else -> LazyColumn(
                contentPadding = PaddingValues(bottom = bottomInset + 32.dp),
                verticalArrangement = Arrangement.spacedBy(LanternSpacing.phoneRowGap),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "header") { PersonHeader(person, statusTop, state, onFollow) }
                if (person.totalInSilo > 0) {
                    item(key = "completion") {
                        PersonCompletionBar(person.seenCount, person.totalInSilo)
                    }
                }
                if (!person.biography.isNullOrBlank()) {
                    item(key = "bio") { Biography(person.biography!!, initiallyExpanded) }
                }
                if (person.awards.isNotEmpty()) {
                    item(key = "awards") {
                        PersonAwardsStrip(
                            awards = person.awards,
                            cardsById = cardsById,
                            onOpen = { card -> rowActions.open(card, null, null) },
                        )
                    }
                }
                if (person.collections.isNotEmpty()) {
                    item(key = "franchises-strip") {
                        FranchiseStrip(
                            title = stringResource(CoreR.string.hyg_appears_in_franchise),
                            items = person.collections.map {
                                FranchiseStripItem(it.id, it.name, it.seen, it.total, it.backdrop ?: it.poster)
                            },
                            onOpen = { colId -> navigator.openCollection(colId) },
                        )
                    }
                }
                if (person.rows.size > 1 || person.seenCount > 0) {
                    item(key = "filter-chips") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = Gutter),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            item(key = "f-all") {
                                io.github.steffenbb.lanterntv.phone.ui.HygChip(
                                    stringResource(CoreR.string.hyg_filter_all),
                                    onClick = { filterKey = "all" },
                                    selected = filterKey == "all",
                                )
                            }
                            person.rows.forEach { r ->
                                val roleKey = r.id.substringAfterLast(':')
                                item(key = "f-$roleKey") {
                                    io.github.steffenbb.lanterntv.phone.ui.HygChip(
                                        r.title,
                                        onClick = { filterKey = roleKey },
                                        selected = filterKey == roleKey,
                                    )
                                }
                            }
                            if (person.seenCount > 0 && person.seenCount < person.totalInSilo) {
                                item(key = "f-unseen") {
                                    io.github.steffenbb.lanterntv.phone.ui.HygChip(
                                        stringResource(CoreR.string.hyg_filter_unseen),
                                        onClick = { filterKey = "unseen" },
                                        selected = filterKey == "unseen",
                                    )
                                }
                            }
                        }
                    }
                }
                if (shownRows.isEmpty() && person.collections.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            stringResource(CoreR.string.hyg_person_titles_empty),
                            style = Type.body,
                            color = LanternColors.textMuted,
                            modifier = Modifier.padding(horizontal = Gutter),
                        )
                    }
                }
                items(shownRows, key = { it.id }, contentType = { it.style }) { row ->
                    LanternRow(row, rowActions, seeAllInHeader = true)
                }
                if (person.collaborators.isNotEmpty()) {
                    item(key = "collaborators") {
                        val collabRow = remember(person.id, person.collaborators) {
                            ApiRow(
                                id = "person:${person.id}:collaborators",
                                kind = "people",
                                style = Style.PEOPLE,
                                title = "",
                                browsable = false,
                                items = person.collaborators.map { p ->
                                    io.github.steffenbb.lanterntv.api.model.Card(
                                        id = p.id ?: p.name,
                                        kind = io.github.steffenbb.lanterntv.api.model.CardKind.PERSON,
                                        title = p.name,
                                        meta = listOfNotNull(p.character),
                                        artwork = io.github.steffenbb.lanterntv.api.model.Artwork(poster = p.photo),
                                        action = p.id?.let { io.github.steffenbb.lanterntv.api.model.Action.OpenPerson(it) } ?: io.github.steffenbb.lanterntv.api.model.Action.OpenDetail(""),
                                    )
                                },
                            )
                        }
                        LanternRow(collabRow.copy(title = stringResource(CoreR.string.hyg_frequent_collaborators)), rowActions)
                    }
                }
                if (person.requestable.isNotEmpty()) {
                    item(key = "requestable") {
                        val reqRow = remember(person.id, person.requestable) {
                            ApiRow(
                                id = "person:${person.id}:requestable",
                                kind = "requestable",
                                style = Style.POSTER,
                                title = "",
                                browsable = false,
                                items = person.requestable,
                            )
                        }
                        LanternRow(reqRow.copy(title = stringResource(CoreR.string.hyg_more_to_request)), rowActions)
                    }
                }
            }
        }
        ScrimIconButton(
            Icons.AutoMirrored.Rounded.ArrowBack,
            stringResource(R.string.hyg_ph_back),
            onClick = onBack,
            modifier = Modifier.padding(top = statusTop + 6.dp, start = 8.dp),
        )
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = bottomInset + 12.dp, start = Gutter, end = Gutter)) { HygSnackbar(it) }
    }
}

internal data class FranchiseStripItem(
    val id: String,
    val name: String,
    val seen: Int?,
    val total: Int?,
    val image: String?,
)

@Composable
internal fun FranchiseStrip(
    title: String,
    items: List<FranchiseStripItem>,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            title,
            style = Type.rowTitle,
            color = LanternColors.text,
            modifier = Modifier.padding(horizontal = Gutter),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = Gutter),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items, key = { it.id }, contentType = { "franchise-card" }) { item ->
                val seen = item.seen ?: 0
                val total = item.total ?: 0
                val progress = if (total > 0) (seen.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                Box(
                    Modifier
                        .size(236.dp, 132.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(LanternColors.surface)
                        .border(1.dp, LanternColors.accent.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                        .combinedClickable(role = Role.Button, onClick = { onOpen(item.id) }),
                ) {
                    if (item.image != null) {
                        HygImage(item.image, null, null, Modifier.fillMaxSize(), showTitleWhenMissing = false)
                    }
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to LanternColors.background.copy(alpha = 0.20f),
                                    0.45f to LanternColors.background.copy(alpha = 0.55f),
                                    1f to LanternColors.background.copy(alpha = 0.94f),
                                ),
                            ),
                    )
                    Column(
                        Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            item.name,
                            style = Type.meta.copy(fontWeight = FontWeight.Bold, fontSize = 14.sp),
                            color = LanternColors.text,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                if (seen > 0 && total > 0) {
                                    stringResource(CoreR.string.hyg_franchise_progress, seen, total)
                                } else {
                                    stringResource(CoreR.string.hyg_franchise_parts, total)
                                },
                                style = Type.label,
                                color = LanternColors.accent,
                            )
                        }
                        if (total > 0 && seen > 0) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(LanternColors.text.copy(alpha = 0.18f)),
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(progress)
                                        .fillMaxHeight()
                                        .background(LanternColors.accent, RoundedCornerShape(50)),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PersonCompletionBar(seen: Int, total: Int) {
    if (total <= 0) return
    val pct = ((seen * 100f) / total).toInt().coerceIn(0, 100)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Gutter),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            stringResource(CoreR.string.hyg_person_seen_progress, seen, total, pct),
            style = Type.meta.copy(fontWeight = FontWeight.Medium),
            color = LanternColors.textMuted,
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(50))
                .background(LanternColors.surface2),
        ) {
            Box(
                Modifier
                    .fillMaxWidth((seen.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(LanternColors.accent, RoundedCornerShape(50)),
            )
        }
    }
}

@Composable
private fun PersonAwardsStrip(
    awards: List<PersonAward>,
    cardsById: Map<String, io.github.steffenbb.lanterntv.api.model.Card>,
    onOpen: (io.github.steffenbb.lanterntv.api.model.Card) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            stringResource(CoreR.string.hyg_person_awards),
            style = Type.rowTitle,
            color = LanternColors.text,
            modifier = Modifier.padding(horizontal = Gutter),
        )
        val uniqueAwards = remember(awards) { awards.distinctBy { "${it.award}:${it.work}:${it.year}" } }
        LazyRow(
            contentPadding = PaddingValues(horizontal = Gutter),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(uniqueAwards, key = { "${it.award}:${it.work}:${it.year}" }) { award ->
                val targetCard = award.contentId?.let { id ->
                    cardsById[id] ?: io.github.steffenbb.lanterntv.api.model.Card(
                        id = id,
                        kind = if (award.mediaType == "tv") io.github.steffenbb.lanterntv.api.model.CardKind.SERIES else io.github.steffenbb.lanterntv.api.model.CardKind.MOVIE,
                        title = award.work ?: award.award,
                    )
                }
                Row(
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(LanternColors.surface)
                        .border(1.dp, LanternColors.accent.copy(alpha = 0.32f), RoundedCornerShape(12.dp))
                        .then(
                            if (targetCard != null) {
                                Modifier.combinedClickable(role = Role.Button, onClick = { onOpen(targetCard) })
                            } else {
                                Modifier
                            },
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        Modifier.size(32.dp).clip(CircleShape).background(LanternColors.accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = LanternColors.accent, modifier = Modifier.size(18.dp))
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(award.award, style = Type.label.copy(fontWeight = FontWeight.SemiBold), color = LanternColors.text, maxLines = 2)
                        val detail = listOfNotNull(
                            award.work?.let { stringResource(CoreR.string.hyg_person_award_for, it) },
                            award.year?.toString(),
                        ).joinToString(" · ")
                        if (detail.isNotEmpty()) {
                            Text(
                                detail,
                                style = Type.meta,
                                color = if (targetCard != null) LanternColors.accent else LanternColors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

private val PortraitWidth = 128.dp
private val PortraitHeight = 192.dp

@Composable
private fun PersonHeader(person: PersonPage, statusTop: Dp, state: PersonUiState, onFollow: () -> Unit) {
    Box(Modifier.fillMaxWidth()) {
        // The photo again, blurred and dimmed, as the header's wash (guarded on API >= 31).
        Box(Modifier.fillMaxWidth().height(statusTop + 276.dp)) {
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                HygImage(person.photo, null, null, Modifier.fillMaxSize().blur(36.dp), showTitleWhenMissing = false)
            } else {
                HygImage(person.photo, null, null, Modifier.fillMaxSize(), showTitleWhenMissing = false)
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to LanternColors.background.copy(alpha = 0.55f),
                            0.6f to LanternColors.background.copy(alpha = 0.82f),
                            1f to LanternColors.background,
                        ),
                    ),
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = Gutter, end = Gutter, top = statusTop + 64.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Box(
                Modifier
                    .size(PortraitWidth, PortraitHeight)
                    .clip(TileShape)
                    .background(LanternColors.surface)
                    .border(1.dp, LanternColors.text.copy(alpha = 0.12f), TileShape),
            ) {
                HygImage(person.photo, null, person.name, Modifier.fillMaxSize())
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f).padding(bottom = 4.dp)) {
                Text(person.name, style = Type.display.copy(fontSize = 28.sp, lineHeight = 32.sp), color = LanternColors.text, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(6.dp))
                val facts = listOfNotNull(
                    person.knownFor?.let {
                        io.github.steffenbb.lanterntv.core.format.PersonFacts.role(it, androidx.compose.ui.platform.LocalConfiguration.current.locales[0]?.language ?: "da")
                            ?: stringResource(CoreR.string.hyg_known_for, it.lowercaseFirst())
                    },
                    person.birthYear?.let { birth ->
                        val death = person.deathYear
                        if (death != null) "$birth–$death" else stringResource(CoreR.string.hyg_born, birth)
                    },
                    person.placeOfBirth?.takeIf { it.isNotBlank() },
                )
                facts.forEach { Text(it, style = Type.meta, color = LanternColors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                Spacer(Modifier.height(12.dp))
                FollowButton(person.name, state.following, onFollow)
                if (state.followFailure != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(CoreR.string.hyg_follow_failed), style = Type.label, color = LanternColors.textMuted, maxLines = 2)
                }
            }
        }
    }
}

/**
 * "Følg" (accent, with a plus) or "Følger ✓" (outlined): a toggle with a
 * haptic tick. The view model flips it at once and rolls back on failure.
 */
@Composable
fun FollowButton(name: String, following: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    val shape = RoundedCornerShape(50)
    val label = stringResource(if (following) CoreR.string.hyg_unfollow_person else CoreR.string.hyg_follow_person, name)
    Row(
        modifier
            .heightIn(min = 36.dp)
            .clip(shape)
            .then(
                if (following) {
                    Modifier
                        .background(LanternColors.accent.copy(alpha = 0.16f))
                        .border(1.dp, LanternColors.accent.copy(alpha = 0.5f), shape)
                } else {
                    Modifier.background(Brush.linearGradient(listOf(LanternColors.accent, LanternColors.accentDeep)))
                },
            )
            .semantics(mergeDescendants = true) {
                contentDescription = label
                toggleableState = if (following) ToggleableState.On else ToggleableState.Off
            }
            .toggleable(value = following, role = Role.Switch) {
                haptics.performHapticFeedback(if (following) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val color = if (following) LanternColors.accent else LanternColors.background
        Icon(if (following) Icons.Rounded.Check else Icons.Rounded.Add, null, tint = color, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            stringResource(if (following) CoreR.string.hyg_following else CoreR.string.hyg_follow),
            style = Type.label.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
            color = color,
        )
    }
}

@Composable
private fun Biography(text: String, initiallyExpanded: Boolean) {
    var expanded by rememberSaveable(text) { mutableStateOf(initiallyExpanded) }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Gutter)
            .clip(RoundedCornerShape(8.dp))
            .combinedClickable(role = Role.Button, onClick = { expanded = !expanded }),
    ) {
        Text(stringResource(CoreR.string.hyg_biography), style = Type.rowTitle, color = LanternColors.text)
        Spacer(Modifier.height(6.dp))
        Text(
            text,
            style = Type.body,
            color = LanternColors.textMuted,
            maxLines = if (expanded) Int.MAX_VALUE else 4,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            stringResource(if (expanded) R.string.hyg_ph_less else CoreR.string.hyg_more),
            style = Type.label.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
            color = LanternColors.accent,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun PersonSkeleton(statusTop: Dp) {
    Column(Modifier.fillMaxSize().padding(top = statusTop + 64.dp)) {
        Row(Modifier.padding(horizontal = Gutter), verticalAlignment = Alignment.Bottom) {
            Skeleton(Modifier.size(PortraitWidth, PortraitHeight))
            Spacer(Modifier.width(16.dp))
            Column {
                Skeleton(Modifier.size(160.dp, 28.dp), RoundedCornerShape(6.dp))
                Spacer(Modifier.height(10.dp))
                Skeleton(Modifier.size(110.dp, 14.dp), RoundedCornerShape(4.dp))
            }
        }
        Spacer(Modifier.height(LanternSpacing.phoneRowGap))
        SkeletonRow(io.github.steffenbb.lanterntv.api.model.Style.POSTER)
    }
}

private fun String.lowercaseFirst(): String = replaceFirstChar { it.lowercase() }
