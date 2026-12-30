package io.github.steffenbb.lanterntv.tv.person

import io.github.steffenbb.lanterntv.tv.design.hygFocusRestorer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.PersonAward
import io.github.steffenbb.lanterntv.api.model.PersonPage
import io.github.steffenbb.lanterntv.api.model.Row as ApiRow
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.core.R
import io.github.steffenbb.lanterntv.core.data.FeedbackRepository
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.ui.LanternPersonViewModel
import io.github.steffenbb.lanterntv.core.ui.PersonUiState
import io.github.steffenbb.lanterntv.tv.LocalLanternTvNavigator
import io.github.steffenbb.lanterntv.tv.calm.LocalLanternMotion
import io.github.steffenbb.lanterntv.tv.common.HygErrorState
import io.github.steffenbb.lanterntv.tv.design.HygArtwork
import io.github.steffenbb.lanterntv.tv.design.HygButton
import io.github.steffenbb.lanterntv.tv.design.HygButtonKind
import io.github.steffenbb.lanterntv.tv.design.HygIcon
import io.github.steffenbb.lanterntv.tv.design.HygText
import io.github.steffenbb.lanterntv.tv.design.PillShape
import io.github.steffenbb.lanterntv.tv.design.TvType
import io.github.steffenbb.lanterntv.tv.design.hygFocusFrame
import io.github.steffenbb.lanterntv.tv.design.hygPressable
import io.github.steffenbb.lanterntv.tv.design.rememberFocusState
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackHandler
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackPanel
import io.github.steffenbb.lanterntv.tv.feedback.FeedbackTarget
import io.github.steffenbb.lanterntv.tv.feedback.rememberFeedbackHandler
import io.github.steffenbb.lanterntv.tv.focus.PivotBringIntoViewSpec
import io.github.steffenbb.lanterntv.tv.rows.HygRow
import io.github.steffenbb.lanterntv.tv.rows.TileActions
import io.github.steffenbb.lanterntv.tv.rows.initials
import kotlinx.coroutines.delay
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** An actor's or director's page for TMDB person [personId]. */
@Composable
fun LanternTvPersonScreen(personId: String) {
    val navigator = LocalLanternTvNavigator.current
    val vm = koinViewModel<LanternPersonViewModel>(key = "lantern-person:$personId") { parametersOf(personId) }
    val state by vm.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(vm) { onPauseOrDispose { vm.onPause() } }
    val handler = rememberFeedbackHandler(koinInject<FeedbackRepository>())
    val actions = remember(vm, navigator) {
        TileActions(
            onOpen = { card, rowId -> navigator.go(vm.open(card, rowId)) },
            onPlay = { intent, card, rowId ->
                vm.open(card, rowId)
                navigator.play(intent.id, intent.kind, intent.resumeSeconds)
            },
            onSeeAll = { rowId -> navigator.openRow(rowId, null) },
        )
    }
    LanternTvPersonContent(state, actions, handler, onRetry = vm::retry, onVisible = vm::onVisible, onFollow = vm::toggleFollow)
}

@Composable
fun LanternTvPersonContent(
    state: PersonUiState,
    actions: TileActions,
    feedback: FeedbackHandler,
    onRetry: () -> Unit,
    onVisible: (String, List<String>) -> Unit = { _, _ -> },
    claimFocus: Boolean = true,
    /** "Følg" / "Følger": the view model flips it at once and rolls back on failure. */
    onFollow: () -> Unit = {},
) {
    val person = state.person
    Box(Modifier.fillMaxSize().background(LanternColors.background)) {
        when {
            person == null && state.loading -> PersonSkeleton()
            person == null -> HygErrorState(state.failure ?: ApiFailure.NotFound("unknown_person"), onRetry)
            else -> PersonBody(person, state, actions, feedback, onVisible, claimFocus, onFollow)
        }
    }
}

@Composable
private fun PersonBody(
    person: PersonPage,
    state: PersonUiState,
    baseActions: TileActions,
    feedback: FeedbackHandler,
    onVisible: (String, List<String>) -> Unit,
    claimFocus: Boolean,
    onFollow: () -> Unit,
) {
    var feedbackTarget by remember { mutableStateOf<FeedbackTarget?>(null) }
    val actions = remember(baseActions) {
        TileActions(
            onOpen = baseActions.onOpen,
            onPlay = baseActions.onPlay,
            onSeeAll = baseActions.onSeeAll,
            onLongPress = { c, rowId -> feedbackTarget = FeedbackTarget(c, rowId) },
        )
    }
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val motion = LocalLanternMotion.current
    val firstTile = remember { FocusRequester() }
    val lead = person.rows.firstOrNull()?.items?.firstOrNull()
    val franchiseRows = remember(person.id, person.collections) {
        person.collections.filter { it.items.isNotEmpty() }.map { col ->
            ApiRow(
                id = "person:${person.id}:collection:${col.id}",
                kind = "collection",
                style = Style.POSTER,
                title = col.name,
                items = col.items,
                browsable = false,
            )
        }
    }
    val cardsById = remember(person.rows, person.collections) {
        buildMap {
            person.rows.forEach { r -> r.items.forEach { putIfAbsent(it.id, it) } }
            person.collections.forEach { c -> c.items.forEach { putIfAbsent(it.id, it) } }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val h = maxHeight
        // A quiet backdrop from their best-known title, mostly scrimmed.
        Box(Modifier.fillMaxWidth().fillMaxHeight(0.62f)) {
            HygArtwork(lead?.artwork?.backdrop, lead?.artwork?.thumbHash, null, Modifier.fillMaxSize(), width = 960.dp, height = 540.dp, showTitleFallback = false, transparent = true)
            Box(Modifier.fillMaxSize().background(PersonScrim))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to LanternColors.background)))
        }
        val spec = remember(listState, density, motion.calm) { PivotBringIntoViewSpec(listState, with(density) { (h * 0.42f).toPx() }, motion.calm) }
        CompositionLocalProvider(LocalBringIntoViewSpec provides spec) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().hygFocusRestorer(firstTile).focusGroup(),
                contentPadding = PaddingValues(bottom = h * 0.5f),
                verticalArrangement = Arrangement.spacedBy(LanternSpacing.tvRowGap - 12.dp),
            ) {
                item(key = "header") { PersonHeader(person, state, onFollow, Modifier.padding(top = LanternSpacing.tvSafeVertical + 24.dp)) }
                if (person.totalInSilo > 0) {
                    item(key = "completion") {
                        TvPersonCompletionBar(person.seenCount, person.totalInSilo)
                    }
                }
                if (person.awards.isNotEmpty()) {
                    item(key = "awards") {
                        PersonAwardsStrip(
                            awards = person.awards,
                            cardsById = cardsById,
                            onOpen = { card -> actions.onOpen(card, null) },
                        )
                    }
                }
                if (person.collections.isNotEmpty()) {
                    item(key = "franchises-strip") {
                        TvFranchiseStrip(
                            title = stringResource(R.string.hyg_appears_in_franchise),
                            items = person.collections.map {
                                TvFranchiseItem(it.id, it.name, it.seen, it.total, it.backdrop ?: it.poster)
                            },
                            onOpen = { colId ->
                                actions.onOpen(
                                    io.github.steffenbb.lanterntv.api.model.Card(
                                        id = "collection:$colId",
                                        kind = io.github.steffenbb.lanterntv.api.model.CardKind.COLLECTION,
                                        title = colId,
                                        action = io.github.steffenbb.lanterntv.api.model.Action.OpenCollection(colId),
                                    ),
                                    null,
                                )
                            },
                        )
                    }
                }
                if (person.rows.isEmpty() && person.collections.isEmpty()) {
                    item(key = "empty") {
                        HygText(
                            stringResource(R.string.hyg_person_titles_empty),
                            TvType.body,
                            LanternColors.textMuted,
                            modifier = Modifier.padding(horizontal = LanternSpacing.tvSafeHorizontal, vertical = 24.dp),
                        )
                    }
                }
                items(person.rows, key = { it.id }, contentType = { it.style }) { row ->
                    HygRow(
                        row,
                        actions,
                        onVisible = onVisible,
                        firstTileRequester = if (row == person.rows.first()) firstTile else null,
                        // Person rows are whole rows on the server: the header says "Se alle".
                        seeAllHint = true,
                    )
                }
                if (person.collaborators.isNotEmpty()) {
                    item(key = "collaborators") {
                        val collabTitle = stringResource(R.string.hyg_frequent_collaborators)
                        val collabRow = remember(person.id, person.collaborators, collabTitle) {
                            io.github.steffenbb.lanterntv.api.model.Row(
                                id = "person:${person.id}:collaborators",
                                kind = "people",
                                style = io.github.steffenbb.lanterntv.api.model.Style.PEOPLE,
                                title = collabTitle,
                                browsable = false,
                                items = person.collaborators.map { p ->
                                    io.github.steffenbb.lanterntv.api.model.Card(
                                        id = p.id ?: p.name,
                                        kind = io.github.steffenbb.lanterntv.api.model.CardKind.PERSON,
                                        title = p.name,
                                        meta = listOfNotNull(p.character),
                                        artwork = io.github.steffenbb.lanterntv.api.model.Artwork(poster = p.photo),
                                        action = if (p.id != null) io.github.steffenbb.lanterntv.api.model.Action.OpenPerson(p.id!!) else io.github.steffenbb.lanterntv.api.model.Action.OpenDetail(p.name),
                                    )
                                },
                            )
                        }
                        HygRow(collabRow, actions, onVisible = onVisible)
                    }
                }
                if (person.requestable.isNotEmpty()) {
                    item(key = "requestable") {
                        val reqTitle = stringResource(R.string.hyg_more_to_request)
                        val reqRow = remember(person.id, person.requestable, reqTitle) {
                            io.github.steffenbb.lanterntv.api.model.Row(
                                id = "person:${person.id}:requestable",
                                kind = "requestable",
                                style = io.github.steffenbb.lanterntv.api.model.Style.POSTER,
                                title = reqTitle,
                                browsable = false,
                                items = person.requestable,
                            )
                        }
                        HygRow(reqRow, actions, onVisible = onVisible)
                    }
                }
            }
        }
    }
    if (claimFocus) {
        LaunchedEffect(person.id) {
            repeat(10) {
                delay(32)
                if (runCatching { firstTile.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            }
        }
    }
    feedbackTarget?.let { target ->
        FeedbackPanel(target, feedback, onDismiss = { feedbackTarget = null }, onNotForMe = { feedback.notForMe(it) }, onFewerLikeRow = null)
    }
}

internal data class TvFranchiseItem(
    val id: String,
    val name: String,
    val seen: Int?,
    val total: Int?,
    val image: String?,
)

@Composable
internal fun TvFranchiseStrip(
    title: String,
    items: List<TvFranchiseItem>,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HygText(
            title,
            TvType.rowTitle,
            modifier = Modifier.padding(horizontal = LanternSpacing.tvSafeHorizontal),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = LanternSpacing.tvSafeHorizontal),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(items, key = { it.id }, contentType = { "franchise-card" }) { item ->
                val focus = rememberFocusState("franchise:${item.id}")
                val seen = item.seen ?: 0
                val total = item.total ?: 0
                val progress = if (total > 0) (seen.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                Box(
                    Modifier
                        .size(288.dp, 162.dp)
                        .hygFocusFrame(focus.focused)
                        .clip(RoundedCornerShape(14.dp))
                        .background(LanternColors.surface)
                        .border(1.dp, LanternColors.accent.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                        .hygPressable(focus, item.name, { onOpen(item.id) }),
                ) {
                    if (item.image != null) {
                        HygArtwork(item.image, null, null, Modifier.fillMaxSize(), width = 288.dp, height = 162.dp, showTitleFallback = false)
                    }
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to LanternColors.background.copy(alpha = 0.08f),
                                    0.45f to LanternColors.background.copy(alpha = 0.62f),
                                    1f to LanternColors.background.copy(alpha = 0.96f),
                                ),
                            ),
                    )
                    Column(
                        Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        HygText(item.name, TvType.meta.copy(fontWeight = FontWeight.Bold), LanternColors.text, maxLines = 2)
                        HygText(
                            if (seen > 0 && total > 0) {
                                stringResource(R.string.hyg_franchise_progress, seen, total)
                            } else {
                                stringResource(R.string.hyg_franchise_parts, total)
                            },
                            TvType.label,
                            LanternColors.accent,
                            maxLines = 1,
                        )
                        if (total > 0 && seen > 0) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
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
private fun TvPersonCompletionBar(seen: Int, total: Int) {
    if (total <= 0) return
    val pct = ((seen * 100f) / total).toInt().coerceIn(0, 100)
    Column(
        Modifier.padding(horizontal = LanternSpacing.tvSafeHorizontal).widthIn(max = 520.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        HygText(stringResource(R.string.hyg_person_seen_progress, seen, total, pct), TvType.meta, LanternColors.textMuted)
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
        HygText(
            stringResource(R.string.hyg_person_awards),
            TvType.rowTitle,
            modifier = Modifier.padding(horizontal = LanternSpacing.tvSafeHorizontal),
        )
        val uniqueAwards = remember(awards) { awards.distinctBy { "${it.award}:${it.work}:${it.year}" } }
        LazyRow(
            contentPadding = PaddingValues(horizontal = LanternSpacing.tvSafeHorizontal),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(uniqueAwards, key = { "${it.award}:${it.work}:${it.year}" }, contentType = { "award" }) { award ->
                val targetCard = award.contentId?.let { id ->
                    cardsById[id] ?: io.github.steffenbb.lanterntv.api.model.Card(
                        id = id,
                        kind = if (award.mediaType == "tv") io.github.steffenbb.lanterntv.api.model.CardKind.SERIES else io.github.steffenbb.lanterntv.api.model.CardKind.MOVIE,
                        title = award.work ?: award.award,
                    )
                }
                val focus = rememberFocusState("award:${award.award}:${award.work}:${award.year}")
                val cardModifier = if (targetCard != null) {
                    Modifier
                        .widthIn(min = 210.dp, max = 300.dp)
                        .hygFocusFrame(focus.focused)
                        .clip(RoundedCornerShape(12.dp))
                        .background(LanternColors.surface.copy(alpha = 0.92f))
                        .border(1.dp, LanternColors.accent.copy(alpha = 0.32f), RoundedCornerShape(12.dp))
                        .hygPressable(focus, "${award.award} ${award.work.orEmpty()}", { onOpen(targetCard) })
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                } else {
                    Modifier
                        .widthIn(min = 210.dp, max = 300.dp)
                        .hygFocusFrame(focus.focused)
                        .clip(RoundedCornerShape(12.dp))
                        .background(LanternColors.surface.copy(alpha = 0.92f))
                        .border(1.dp, LanternColors.accent.copy(alpha = 0.32f), RoundedCornerShape(12.dp))
                        .hygPressable(focus, "${award.award} ${award.work.orEmpty()}", {})
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                }
                Row(
                    cardModifier,
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(LanternColors.accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        HygIcon(Icons.Rounded.EmojiEvents, LanternColors.accent, size = 20.dp)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        HygText(award.award, TvType.meta.copy(fontWeight = FontWeight.SemiBold), LanternColors.text, maxLines = 2)
                        val detail = listOfNotNull(
                            award.work?.let { stringResource(R.string.hyg_person_award_for, it) },
                            award.year?.toString(),
                        ).joinToString(" · ")
                        if (detail.isNotEmpty()) {
                            HygText(
                                detail,
                                TvType.label,
                                if (targetCard != null) LanternColors.accent else LanternColors.textMuted,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

private val PersonScrim = Brush.horizontalGradient(
    0f to LanternColors.scrim.copy(alpha = 0.94f),
    0.5f to LanternColors.scrim.copy(alpha = 0.75f),
    1f to LanternColors.scrim.copy(alpha = 0.35f),
)

@Composable
private fun PersonHeader(person: PersonPage, state: PersonUiState, onFollow: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.padding(horizontal = LanternSpacing.tvSafeHorizontal).padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(28.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(150.dp).clip(CircleShape).background(LanternColors.surface2), contentAlignment = Alignment.Center) {
            if (person.photo != null) {
                HygArtwork(person.photo, null, null, Modifier.fillMaxSize(), width = 150.dp)
            } else {
                HygText(initials(person.name), TvType.display, LanternColors.textMuted)
            }
        }
        Column(Modifier.widthIn(max = 600.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            HygText(person.name, TvType.display, maxLines = 2)
            val facts = listOfNotNull(
                // "Skuespiller", "Instruktør"; "Kendt for …" only for a department without a word.
                person.knownFor?.let { io.github.steffenbb.lanterntv.core.format.PersonFacts.role(it, io.github.steffenbb.lanterntv.tv.rows.tvLanguage()) ?: stringResource(R.string.hyg_known_for, it) },
                person.birthYear?.let { birth ->
                    val death = person.deathYear
                    if (death != null) "$birth–$death" else stringResource(R.string.hyg_born, birth)
                },
                person.placeOfBirth?.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            if (facts.isNotEmpty()) HygText(facts, TvType.meta, LanternColors.textMuted)
            person.biography?.takeIf { it.isNotBlank() }?.let { bio ->
                var bioExpanded by remember(person.id) { mutableStateOf(false) }
                val bioFocus = rememberFocusState("bio:${person.id}")
                Column(
                    Modifier
                        .hygFocusFrame(bioFocus.focused)
                        .clip(RoundedCornerShape(8.dp))
                        .hygPressable(bioFocus, bio, { bioExpanded = !bioExpanded })
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    HygText(bio, TvType.body, LanternColors.textMuted, maxLines = if (bioExpanded) Int.MAX_VALUE else 4)
                    if (bio.length > 220 || bioExpanded) {
                        HygText(
                            stringResource(if (bioExpanded) R.string.hyg_less else R.string.hyg_more),
                            TvType.label.copy(fontWeight = FontWeight.SemiBold),
                            LanternColors.text,
                        )
                    }
                }
            }
            Row(
                Modifier.padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FollowButton(person.name, state.following, onFollow)
                if (state.followFailure != null) {
                    HygText(stringResource(R.string.hyg_follow_failed), TvType.label, LanternColors.textMuted)
                }
            }
        }
    }
}

/**
 * "Følg" (accent, plus) or "Følger" (a tick, quiet): OK flips it. The
 * button keeps its place and size either way, so focus never jumps.
 */
@Composable
internal fun FollowButton(name: String, following: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    HygButton(
        text = stringResource(if (following) R.string.hyg_following else R.string.hyg_follow),
        onClick = onClick,
        modifier = modifier,
        icon = if (following) Icons.Rounded.Check else Icons.Rounded.Add,
        kind = if (following) HygButtonKind.Secondary else HygButtonKind.Primary,
        previewKey = "person:follow",
        contentDescription = stringResource(if (following) R.string.hyg_unfollow_person else R.string.hyg_follow_person, name),
    )
}

@Composable
private fun PersonSkeleton() {
    Row(
        Modifier.padding(start = LanternSpacing.tvSafeHorizontal, top = 80.dp),
        horizontalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        Box(Modifier.size(150.dp).background(LanternColors.surface2, CircleShape))
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            listOf(320.dp to 48.dp, 220.dp to 16.dp, 520.dp to 16.dp, 480.dp to 16.dp).forEach { (w, hh) ->
                Box(Modifier.size(w, hh).background(LanternColors.surface2, RoundedCornerShape(6.dp)))
            }
        }
    }
}
