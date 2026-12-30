package io.github.steffenbb.lanterntv.phone.discovery

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.steffenbb.lanterntv.api.model.Brand
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.UserList
import io.github.steffenbb.lanterntv.core.R as CoreR
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.core.nav.ActionRouter
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import io.github.steffenbb.lanterntv.core.ui.FinishAnswer
import io.github.steffenbb.lanterntv.core.ui.LanternBrandViewModel
import io.github.steffenbb.lanterntv.core.ui.LanternCollectionViewModel
import io.github.steffenbb.lanterntv.core.ui.LanternListsViewModel
import io.github.steffenbb.lanterntv.core.ui.LanternSurpriseViewModel
import io.github.steffenbb.lanterntv.core.ui.ListsUiState
import io.github.steffenbb.lanterntv.core.ui.LoadedPageViewModel
import io.github.steffenbb.lanterntv.core.ui.PageUiState
import io.github.steffenbb.lanterntv.core.ui.SurpriseUiState
import io.github.steffenbb.lanterntv.phone.LocalLanternNavigator
import io.github.steffenbb.lanterntv.phone.R
import io.github.steffenbb.lanterntv.phone.feedback.FeedbackSheets
import io.github.steffenbb.lanterntv.phone.feedback.rememberFeedbackController
import io.github.steffenbb.lanterntv.phone.go
import io.github.steffenbb.lanterntv.phone.home.ScreenRowActions
import io.github.steffenbb.lanterntv.phone.logic.CardPlay
import io.github.steffenbb.lanterntv.phone.rows.LanternRow
import io.github.steffenbb.lanterntv.phone.rows.LogoCard
import io.github.steffenbb.lanterntv.phone.rows.PosterTile
import io.github.steffenbb.lanterntv.phone.rows.RowActions
import io.github.steffenbb.lanterntv.phone.rows.SkeletonRow
import io.github.steffenbb.lanterntv.phone.ui.sharedKey
import io.github.steffenbb.lanterntv.phone.ui.ErrorState
import io.github.steffenbb.lanterntv.phone.ui.Gutter
import io.github.steffenbb.lanterntv.phone.ui.HygImage
import io.github.steffenbb.lanterntv.phone.ui.HygSheet
import io.github.steffenbb.lanterntv.phone.ui.LocalCalmMode
import io.github.steffenbb.lanterntv.phone.ui.TileShape
import io.github.steffenbb.lanterntv.phone.ui.Type
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

// ---- Brand and film series pages ----

/** A studio's or network's page: the logo over a backdrop, then its rows ("Se alle" sorts and filters). */
@Composable
fun LanternPhoneBrand(brandId: String, modifier: Modifier = Modifier, bottomInset: Dp = 0.dp) {
    val vm = koinViewModel<LanternBrandViewModel>(key = "lantern-brand-$brandId") { parametersOf(brandId) }
    val brandPage by vm.brandPage.collectAsState()
    val brand by vm.brand.collectAsState()
    val navigator = LocalLanternNavigator.current
    LoadedPage(vm, modifier, bottomInset) {
        Column(verticalArrangement = Arrangement.spacedBy(LanternSpacing.phoneRowGap)) {
            brand?.let { b ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BrandHeader(b)
                    val bp = brandPage
                    if (bp != null && (bp.seenCount > 0 || bp.avgRating != null || !b.country.isNullOrBlank())) {
                        val lang = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]?.language ?: "da"
                        val parts = listOfNotNull(
                            b.country?.takeIf { it.isNotBlank() },
                            if (bp.seenCount > 0 && b.count > 0) stringResource(CoreR.string.hyg_studio_stats_seen, bp.seenCount, b.count) else null,
                            bp.avgRating?.let {
                                io.github.steffenbb.lanterntv.core.format.LanternFormat.score(it, lang)?.let { s ->
                                    stringResource(CoreR.string.hyg_studio_avg_rating, s)
                                }
                            },
                        )
                        if (parts.isNotEmpty()) {
                            Text(
                                parts.joinToString(" · "),
                                style = Type.meta,
                                color = LanternColors.textMuted,
                                modifier = Modifier.padding(horizontal = Gutter),
                            )
                        }
                    }
                }
            }
            val cols = brandPage?.collections.orEmpty()
            if (cols.isNotEmpty()) {
                io.github.steffenbb.lanterntv.phone.person.FranchiseStrip(
                    title = stringResource(CoreR.string.hyg_franchises),
                    items = cols.map {
                        io.github.steffenbb.lanterntv.phone.person.FranchiseStripItem(it.id, it.name, it.seen, it.total, it.backdrop ?: it.poster)
                    },
                    onOpen = { colId -> navigator.openCollection(colId) },
                )
            }
        }
    }
}

/** A film series: the series' backdrop and name, then all of its films in a 3-column grid. */
@Composable
fun LanternPhoneCollection(collectionId: String, modifier: Modifier = Modifier, bottomInset: Dp = 0.dp) {
    val vm = koinViewModel<LanternCollectionViewModel>(key = "lantern-collection-$collectionId") { parametersOf(collectionId) }
    val navigator = LocalLanternNavigator.current
    val state by vm.page.collectAsState()
    val feedback = rememberFeedbackController()
    val actions = remember(vm, navigator, feedback) {
        ScreenRowActions(
            navigator,
            feedback,
            openCard = { card, rowId -> vm.open(card, rowId) },
            openRow = { row -> NavIntent.OpenRow(row.id, null) },
            report = { rowId, ids -> vm.onVisible(rowId, ids) },
        )
    }
    val collectionRow = state.rows.firstOrNull()
    val items = collectionRow?.items.orEmpty()
    val hero = state.hero.firstOrNull()
    LaunchedEffect(collectionRow?.id, items.size) {
        if (collectionRow != null && items.isNotEmpty()) {
            vm.onVisible(collectionRow.id, items.map { it.id })
        }
    }
    val cols = (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp / 120).coerceIn(3, 8)
    Box(modifier.fillMaxSize().background(LanternColors.background)) {
        LazyColumn(
            contentPadding = PaddingValues(bottom = bottomInset + 32.dp),
            verticalArrangement = Arrangement.spacedBy(LanternSpacing.phoneTileGap),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "header") { hero?.let { SeriesHeader(it) } }
            when {
                items.isEmpty() && state.loading -> items(2) { SkeletonRow(io.github.steffenbb.lanterntv.api.model.Style.POSTER) }
                items.isEmpty() && state.failure != null -> item(key = "error") {
                    ErrorState(state.failure!!, vm::retry, Modifier.fillMaxWidth().height(320.dp))
                }
                items.isEmpty() -> item(key = "empty") {
                    CalmEmpty(Icons.Rounded.AutoAwesome, stringResource(CoreR.string.hyg_w_nothing_here))
                }
                else -> {
                    val chunks = items.chunked(cols)
                    items(chunks.size, key = { idx -> "col-row-$idx" }) { idx ->
                        val rowItems = chunks[idx]
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = Gutter),
                            horizontalArrangement = Arrangement.spacedBy(LanternSpacing.phoneTileGap),
                        ) {
                            rowItems.forEach { card ->
                                Box(Modifier.weight(1f)) {
                                    PosterTile(
                                        card,
                                        sharedKey(card.id, collectionRow?.id ?: "collection-$collectionId"),
                                        collectionRow,
                                        actions,
                                        fill = true,
                                    )
                                }
                            }
                            repeat(cols - rowItems.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
        BackButton(navigator::back, Modifier.padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 4.dp, start = 4.dp))
    }
    FeedbackSheets(feedback)
}

@Composable
private fun LoadedPage(vm: LoadedPageViewModel, modifier: Modifier, bottomInset: Dp, header: @Composable () -> Unit) {
    val navigator = LocalLanternNavigator.current
    val state by vm.page.collectAsState()
    val feedback = rememberFeedbackController()
    val actions = remember(vm, navigator, feedback) {
        ScreenRowActions(
            navigator,
            feedback,
            openCard = { card, rowId -> vm.open(card, rowId) },
            openRow = { row -> NavIntent.OpenRow(row.id, null) },
            report = { rowId, ids -> vm.onVisible(rowId, ids) },
        )
    }
    LoadedPageContent(state, actions, header, onBack = navigator::back, onRetry = vm::retry, modifier = modifier, bottomInset = bottomInset)
    FeedbackSheets(feedback)
}

/** A brand or film series page drawn from [state] under [header]. */
@Composable
fun LoadedPageContent(
    state: PageUiState,
    actions: RowActions,
    header: @Composable () -> Unit,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
) {
    Box(modifier.fillMaxSize().background(LanternColors.background)) {
        LazyColumn(
            contentPadding = PaddingValues(bottom = bottomInset + 32.dp),
            verticalArrangement = Arrangement.spacedBy(LanternSpacing.phoneRowGap),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "header") { header() }
            when {
                state.rows.isEmpty() && state.loading -> items(3) { SkeletonRow(io.github.steffenbb.lanterntv.api.model.Style.POSTER) }
                state.rows.isEmpty() && state.failure != null -> item(key = "error") { ErrorState(state.failure, onRetry, Modifier.fillMaxWidth().height(320.dp)) }
                state.rows.isEmpty() -> item(key = "empty") { CalmEmpty(Icons.Rounded.AutoAwesome, stringResource(CoreR.string.hyg_w_nothing_here)) }
                else -> items(state.rows, key = { it.id }, contentType = { it.style }) { row -> LanternRow(row, actions) }
            }
        }
        BackButton(onBack, Modifier.padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 4.dp, start = 4.dp))
    }
}

@Composable
private fun BackButton(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val back = stringResource(R.string.hyg_ph_back)
    Box(
        modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(LanternColors.background.copy(alpha = 0.6f))
            .semantics { contentDescription = back }
            .combinedClickable(role = Role.Button, onClick = onBack),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = LanternColors.text) }
}

/** The brand's backdrop washed dark, its logo on a light card, name and title count. */
@Composable
fun BrandHeader(brand: Brand) {
    Box(Modifier.fillMaxWidth().height(260.dp)) {
        HygImage(brand.backdrop, null, null, Modifier.fillMaxSize(), transparent = true)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to LanternColors.background.copy(alpha = 0.35f), 1f to LanternColors.background)))
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = Gutter, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(150.dp, 72.dp).clip(RoundedCornerShape(12.dp)).background(LogoCard), contentAlignment = Alignment.Center) {
                if (brand.logo != null) {
                    HygImage(brand.logo, null, brand.name, Modifier.fillMaxSize().padding(14.dp), contentScale = ContentScale.Fit, transparent = true)
                } else {
                    Text(brand.name, style = Type.rowTitle, color = Color(0xFF1B1712), maxLines = 2, textAlign = TextAlign.Center)
                }
            }
            Text(brand.name, style = Type.headline, color = LanternColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val kind = stringResource(if (brand.kind == "network") CoreR.string.hyg_w_network else CoreR.string.hyg_w_studio)
            val count = if (brand.count > 0) pluralStringResource(CoreR.plurals.hyg_w_titles_count, brand.count, brand.count) else null
            Text(listOfNotNull(kind, count).joinToString(" · "), style = Type.meta, color = LanternColors.textMuted)
        }
    }
}

@Composable
private fun SeriesHeader(card: Card) {
    Box(Modifier.fillMaxWidth().aspectRatio(16f / 10f)) {
        HygImage(card.artwork.backdrop ?: card.artwork.poster, card.artwork.thumbHash, card.title, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to LanternColors.background)))
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = Gutter, vertical = 8.dp)) {
            Text(card.title, style = Type.headline, color = LanternColors.text, maxLines = 2)
            card.meta.firstOrNull()?.let { Text(it, style = Type.meta, color = LanternColors.textMuted) }
        }
    }
}

// ---- Mine lister ----

/**
 * "Mine lister": the person's own lists, then smart lists, and "Ny liste".
 * Where the window is 840 dp or wider (tablets), two panes: the lists on the
 * left, the chosen list (with its editor) on the right.
 */
@Composable
fun LanternPhoneLists(modifier: Modifier = Modifier, bottomInset: Dp = 0.dp) {
    val navigator = LocalLanternNavigator.current
    val vm = koinViewModel<LanternListsViewModel>(key = "lantern-lists")
    val state by vm.state.collectAsState()
    var creating by rememberSaveable { mutableStateOf(false) }
    var creatingAi by rememberSaveable { mutableStateOf(false) }
    var aiBusy by remember { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val wide = maxWidth >= TwoPaneWidth
        if (wide) {
            val shown = selected?.takeIf { id -> state.lists.any { it.id == id } || state.loading } ?: (state.custom + state.smart).firstOrNull()?.id
            PhoneListsTwoPane(
                state,
                selectedId = shown,
                onSelect = { selected = it.id },
                onNew = { creating = true },
                onNewAi = { creatingAi = true },
                onBack = navigator::back,
                onRetry = vm::retry,
                bottomInset = bottomInset,
            ) { id ->
                io.github.steffenbb.lanterntv.phone.social.LanternPhoneListPage(id, bottomInset = bottomInset, onBack = null, onClosed = { selected = null }, statusBar = false)
            }
        } else {
            PhoneListsContent(state, onOpen = { navigator.openList(it.id) }, onBack = navigator::back, onRetry = vm::retry, bottomInset = bottomInset, onNew = { creating = true }, onNewAi = { creatingAi = true })
        }
        if (creating) {
            HygSheet({ creating = false }) {
                NewListSheet { name ->
                    vm.create(name) { created ->
                        creating = false
                        if (wide) selected = created.id else navigator.openList(created.id)
                    }
                }
            }
        }
        if (creatingAi) {
            HygSheet({ if (!aiBusy) creatingAi = false }) {
                CreateAiListSheet(busy = aiBusy) { prompt, name, showOnHome ->
                    aiBusy = true
                    vm.createAi(
                        prompt = prompt,
                        name = name,
                        showOnHome = showOnHome,
                        onCreated = { created ->
                            creatingAi = false
                            if (wide) selected = created.id else navigator.openList(created.id)
                        },
                        onFinished = { aiBusy = false },
                    )
                }
            }
        }
    }
}

/** Where "Mine lister" and "Venner" show two panes. */
val TwoPaneWidth = 840.dp

/** The tablet's "Mine lister": lists on the left (360 dp), [detail] of [selectedId] on the right. */
@Composable
fun PhoneListsTwoPane(
    state: ListsUiState,
    selectedId: String?,
    onSelect: (UserList) -> Unit,
    onNew: () -> Unit,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
    onNewAi: (() -> Unit)? = null,
    detail: @Composable (String) -> Unit,
) {
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Row(modifier.fillMaxSize().background(LanternColors.background)) {
        PhoneListsContent(state, onOpen = onSelect, onBack = onBack, onRetry = onRetry, modifier = Modifier.width(360.dp), bottomInset = bottomInset, onNew = onNew, onNewAi = onNewAi, selectedId = selectedId)
        Box(Modifier.fillMaxHeight().width(1.dp).background(LanternColors.outline.copy(alpha = 0.6f)))
        Box(Modifier.weight(1f).fillMaxHeight().padding(top = statusTop)) {
            if (selectedId != null) detail(selectedId) else CalmEmpty(Icons.AutoMirrored.Rounded.List, stringResource(CoreR.string.hyg_so_choose_list))
        }
    }
}

/** "Ny liste": a name, then "Opret". */
@Composable
fun NewListSheet(onCreate: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Gutter).padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(CoreR.string.hyg_so_new_list), style = Type.rowTitle, color = LanternColors.text)
        io.github.steffenbb.lanterntv.phone.social.SocialField(name, { name = it.take(255) }, stringResource(CoreR.string.hyg_so_name))
        io.github.steffenbb.lanterntv.phone.ui.PrimaryButton(
            stringResource(CoreR.string.hyg_so_create),
            Icons.Rounded.Check,
            onClick = { if (name.isNotBlank()) onCreate(name.trim()) },
            enabled = name.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** "Ny AI-liste": natural-language prompt, example chips, optional name, and "Vis på forsiden". */
@Composable
private fun CreateAiListSheet(busy: Boolean, onCreate: (prompt: String, name: String?, showOnHome: Boolean) -> Unit) {
    var prompt by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var showOnHome by rememberSaveable { mutableStateOf(true) }
    val examples = listOf(
        stringResource(CoreR.string.hyg_so_ai_example_1),
        stringResource(CoreR.string.hyg_so_ai_example_2),
        stringResource(CoreR.string.hyg_so_ai_example_3),
    )
    Column(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Gutter).padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(CoreR.string.hyg_so_ai_new), style = Type.rowTitle, color = LanternColors.text)
        Text(stringResource(CoreR.string.hyg_so_ai_auto_hint), style = Type.meta, color = LanternColors.textMuted)
        io.github.steffenbb.lanterntv.phone.social.SocialField(
            prompt,
            { prompt = it.take(400) },
            stringResource(CoreR.string.hyg_so_ai_prompt_hint),
            singleLine = false,
        )
        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(examples.size) { idx ->
                val ex = examples[idx]
                Text(
                    ex,
                    style = Type.label,
                    color = LanternColors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .widthIn(max = 220.dp)
                        .clip(RoundedCornerShape(50))
                        .background(LanternColors.surface2)
                        .combinedClickable(role = Role.Button, onClick = { if (!busy) prompt = ex })
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
        io.github.steffenbb.lanterntv.phone.social.SocialField(
            name,
            { name = it.take(255) },
            stringResource(CoreR.string.hyg_so_ai_name_hint),
        )
        Row(
            Modifier.fillMaxWidth().padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(CoreR.string.hyg_so_show_on_home), style = Type.body, color = LanternColors.text)
                Text(stringResource(CoreR.string.hyg_so_show_on_home_hint), style = Type.label, color = LanternColors.textFaint)
            }
            androidx.compose.material3.Switch(
                checked = showOnHome,
                onCheckedChange = { if (!busy) showOnHome = it },
            )
        }
        io.github.steffenbb.lanterntv.phone.ui.PrimaryButton(
            stringResource(if (busy) CoreR.string.hyg_so_ai_creating else CoreR.string.hyg_so_create),
            Icons.Rounded.AutoAwesome,
            onClick = { onCreate(prompt.trim(), name.trim().ifBlank { null }, showOnHome) },
            enabled = prompt.isNotBlank() && !busy,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun PhoneListsContent(
    state: ListsUiState,
    onOpen: (UserList) -> Unit,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
    onNew: (() -> Unit)? = null,
    onNewAi: (() -> Unit)? = null,
    selectedId: String? = null,
) {
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Column(modifier.fillMaxSize().background(LanternColors.background).padding(top = statusTop)) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 4.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton(onBack)
            Spacer(Modifier.width(4.dp))
            Text(stringResource(CoreR.string.hyg_w_my_lists), style = Type.headline, color = LanternColors.text, modifier = Modifier.weight(1f))
            if (onNewAi != null) {
                io.github.steffenbb.lanterntv.phone.social.RoundIcon(Icons.Rounded.AutoAwesome, stringResource(CoreR.string.hyg_so_ai_new), onNewAi, container = LanternColors.accent.copy(alpha = 0.18f), tint = LanternColors.accent)
                Spacer(Modifier.width(6.dp))
            }
            if (onNew != null) {
                io.github.steffenbb.lanterntv.phone.social.RoundIcon(Icons.Rounded.Add, stringResource(CoreR.string.hyg_so_new_list), onNew, container = LanternColors.surface2)
            }
        }
        when {
            state.lists.isEmpty() && state.loading -> Column(Modifier.padding(Gutter), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(4) { Box(Modifier.fillMaxWidth().height(84.dp).clip(TileShape).background(LanternColors.surface2)) }
            }
            state.lists.isEmpty() && state.failure != null -> ErrorState(state.failure, onRetry, Modifier.fillMaxSize())
            state.lists.isEmpty() -> CalmEmpty(Icons.AutoMirrored.Rounded.List, stringResource(CoreR.string.hyg_w_lists_empty))
            else -> LazyColumn(
                contentPadding = PaddingValues(start = Gutter, end = Gutter, top = 4.dp, bottom = bottomInset + 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(state.custom.distinctBy { it.id }, key = { "custom:${it.id}" }) { ListEntry(it, onOpen, selected = it.id == selectedId) }
                if (state.smart.isNotEmpty()) {
                    item(key = "smart-header") {
                        Text(stringResource(CoreR.string.hyg_w_smart_lists), style = Type.rowTitle, color = LanternColors.text, modifier = Modifier.padding(top = 14.dp, bottom = 2.dp))
                    }
                    items(state.smart.distinctBy { it.id }, key = { "smart:${it.id}" }) { ListEntry(it, onOpen, selected = it.id == selectedId) }
                }
            }
        }
    }
}

/** A list: up to four posters fanned, its name, "12 titler", "Smart" / "AI-liste". */
@Composable
private fun ListEntry(list: UserList, onOpen: (UserList) -> Unit, selected: Boolean = false) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(TileShape)
            .background(if (selected) LanternColors.surface2 else LanternColors.surface)
            .then(if (selected) Modifier.border(1.5.dp, LanternColors.accent, TileShape) else Modifier)
            .combinedClickable(role = Role.Button, onClick = { onOpen(list) })
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(112.dp, 64.dp)) {
            val posters = list.posters.take(4)
            if (posters.isEmpty()) {
                Box(Modifier.size(44.dp, 64.dp).clip(RoundedCornerShape(6.dp)).background(LanternColors.surface2), contentAlignment = Alignment.Center) {
                    Icon(if (list.isAi) Icons.Rounded.AutoAwesome else Icons.AutoMirrored.Rounded.List, null, tint = LanternColors.textFaint)
                }
            }
            posters.forEachIndexed { i, url ->
                HygImage(
                    url, null, null,
                    Modifier
                        .padding(start = (i * 22).dp)
                        .size(43.dp, 64.dp)
                        .clip(RoundedCornerShape(6.dp)),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(list.name, style = Type.body.copy(fontWeight = FontWeight.SemiBold), color = LanternColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (list.isAi) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(CoreR.string.hyg_so_ai_badge),
                        style = Type.label.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                        color = LanternColors.onAccent,
                        modifier = Modifier.background(LanternColors.accent, RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                    val mediaLabel = when (list.aiMediaType?.lowercase()) {
                        "movie" -> stringResource(CoreR.string.hyg_so_ai_media_movie)
                        "tv" -> stringResource(CoreR.string.hyg_so_ai_media_tv)
                        else -> stringResource(CoreR.string.hyg_so_ai_media_both)
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        mediaLabel,
                        style = Type.label.copy(fontSize = 10.sp),
                        color = LanternColors.textMuted,
                    )
                } else if (list.smart) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(CoreR.string.hyg_w_smart),
                        style = Type.label.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                        color = LanternColors.onAccent,
                        modifier = Modifier.background(LanternColors.accent, RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(pluralStringResource(CoreR.plurals.hyg_w_titles_count, list.count, list.count), style = Type.meta, color = LanternColors.textMuted)
                if (list.members.size > 1) {
                    Spacer(Modifier.width(8.dp))
                    io.github.steffenbb.lanterntv.phone.ui.AvatarStack(list.members.map { it.name to it.avatar }, size = 18.dp)
                }
            }
            list.description?.let { Text(it, style = Type.label, color = LanternColors.textFaint, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = LanternColors.textMuted)
    }
}

/** A small empty state: the icon breathes (still in calm mode) over one calm line. */
@Composable
fun CalmEmpty(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
    val calm = LocalCalmMode.current || androidx.compose.ui.platform.LocalInspectionMode.current
    val scale = if (calm) {
        1f
    } else {
        val t = rememberInfiniteTransition(label = "empty")
        val s by t.animateFloat(0.94f, 1.06f, infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "breathe")
        s
    }
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(64.dp).graphicsLayer {
                scaleX = scale
                scaleY = scale
            }.clip(CircleShape).background(LanternColors.surface2),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = LanternColors.textMuted, modifier = Modifier.size(28.dp)) }
        Text(text, style = Type.body, color = LanternColors.textMuted, textAlign = TextAlign.Center)
    }
}

// ---- Blev du færdig? and Overrask mig ----

/** "Blev du færdig med …?": Ja, Sæt på pause, Stop, Ikke nu. */
@Composable
fun FinishSheet(card: Card, onAnswer: (FinishAnswer) -> Unit, onDismiss: () -> Unit) {
    HygSheet(onDismiss) {
        Column(Modifier.padding(horizontal = Gutter).padding(bottom = 24.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HygImage(card.artwork.still ?: card.artwork.backdrop, card.artwork.thumbHash, card.title, Modifier.size(112.dp, 63.dp).clip(RoundedCornerShape(8.dp)))
                Spacer(Modifier.width(12.dp))
                Text(stringResource(CoreR.string.hyg_w_finish_question, card.title), style = Type.rowTitle, color = LanternColors.text, maxLines = 3)
            }
            card.callout?.let { Text(it, style = Type.meta, color = LanternColors.textMuted) }
            SheetButton(stringResource(CoreR.string.hyg_w_finish_yes), Icons.Rounded.Check, primary = true) {
                onAnswer(FinishAnswer.YES)
                onDismiss()
            }
            SheetButton(stringResource(CoreR.string.hyg_w_finish_pause), Icons.Rounded.Pause) {
                onAnswer(FinishAnswer.PAUSE)
                onDismiss()
            }
            SheetButton(stringResource(CoreR.string.hyg_w_finish_stop), Icons.Rounded.Close) {
                onAnswer(FinishAnswer.STOP)
                onDismiss()
            }
            SheetButton(stringResource(CoreR.string.hyg_w_finish_not_now), Icons.Rounded.Schedule) {
                onAnswer(FinishAnswer.NOT_NOW)
                onDismiss()
            }
        }
    }
}

/** "Lær din smag at kende": quick taste-test rating sheet for a taste_test row card. */
@Composable
fun TasteTestSheet(
    card: Card,
    onAnswer: (io.github.steffenbb.lanterntv.core.ui.TasteVerdict) -> Unit,
    onOpenTitle: () -> Unit,
    onDismiss: () -> Unit,
) {
    HygSheet(onDismiss) {
        Column(
            Modifier.padding(horizontal = Gutter).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HygImage(
                    card.artwork.backdrop ?: card.artwork.poster ?: card.artwork.still,
                    card.artwork.thumbHash,
                    card.title,
                    Modifier.size(112.dp, 63.dp).clip(RoundedCornerShape(8.dp)),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    stringResource(CoreR.string.hyg_taste_question, card.title),
                    style = Type.rowTitle,
                    color = LanternColors.text,
                    maxLines = 3,
                )
            }
            SheetButton(stringResource(CoreR.string.hyg_taste_love), Icons.Rounded.AutoAwesome, primary = true) {
                onAnswer(io.github.steffenbb.lanterntv.core.ui.TasteVerdict.LOVE)
            }
            SheetButton(stringResource(CoreR.string.hyg_taste_like), Icons.Rounded.Check) {
                onAnswer(io.github.steffenbb.lanterntv.core.ui.TasteVerdict.LIKE)
            }
            SheetButton(stringResource(CoreR.string.hyg_taste_meh), Icons.Rounded.Pause) {
                onAnswer(io.github.steffenbb.lanterntv.core.ui.TasteVerdict.MEH)
            }
            SheetButton(stringResource(CoreR.string.hyg_taste_dislike), Icons.Rounded.Close) {
                onAnswer(io.github.steffenbb.lanterntv.core.ui.TasteVerdict.DISLIKE)
            }
            SheetButton(stringResource(CoreR.string.hyg_taste_unseen), Icons.Rounded.Schedule) {
                onAnswer(io.github.steffenbb.lanterntv.core.ui.TasteVerdict.UNSEEN)
            }
            SheetButton(stringResource(CoreR.string.hyg_more_info), Icons.Rounded.Info) {
                onOpenTitle()
                onDismiss()
            }
        }
    }
}

/** "Vælg mellem 3": 3 deliberately distinct picks (Safe, Fresh, Wildcard) to beat choice paralysis. */
@Composable
fun PickThreeSheet(
    rows: List<io.github.steffenbb.lanterntv.api.model.Row>,
    onPick: (Card) -> Unit,
    onDismiss: () -> Unit,
) {
    val sessionIntent = org.koin.compose.koinInject<io.github.steffenbb.lanterntv.core.ui.SessionIntent>()
    val intentState by sessionIntent.state.collectAsState()
    val round = remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val maxMinutes = if (intentState.shortRuntimeOnly) 100 else null
    val rawPicked = remember(rows, round.intValue, intentState.rejectedIds, maxMinutes) {
        io.github.steffenbb.lanterntv.core.ui.PickThreeSelector.pick(rows, intentState.rejectedIds, maxMinutes)
    }
    val exhaustedRejected = rawPicked.isEmpty() && intentState.rejectedIds.isNotEmpty()
    androidx.compose.runtime.LaunchedEffect(exhaustedRejected, maxMinutes) {
        if (exhaustedRejected) {
            val recycled = io.github.steffenbb.lanterntv.core.ui.PickThreeSelector.pick(rows, emptySet(), maxMinutes)
            if (recycled.isNotEmpty()) sessionIntent.resetRejected()
        }
    }
    val items = if (exhaustedRejected) {
        remember(rows, round.intValue, maxMinutes) {
            io.github.steffenbb.lanterntv.core.ui.PickThreeSelector.pick(rows, emptySet(), maxMinutes)
        }
    } else {
        rawPicked
    }
    HygSheet(onDismiss) {
        Column(
            Modifier.padding(horizontal = Gutter).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(CoreR.string.hyg_pick3_title), style = Type.rowTitle, color = LanternColors.text)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChipPill(
                    label = stringResource(CoreR.string.hyg_pick_three_all),
                    selected = !intentState.shortRuntimeOnly,
                    onClick = { sessionIntent.setShortRuntimeOnly(false) },
                )
                FilterChipPill(
                    label = stringResource(CoreR.string.hyg_pick_three_runtime_short),
                    selected = intentState.shortRuntimeOnly,
                    onClick = { sessionIntent.setShortRuntimeOnly(true) },
                )
            }
            if (items.isEmpty()) {
                Text(
                    stringResource(if (maxMinutes != null) CoreR.string.hyg_empty_filtered else CoreR.string.hyg_empty_row),
                    style = Type.body,
                    color = LanternColors.textMuted,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
                if (maxMinutes != null) {
                    SheetButton(stringResource(CoreR.string.hyg_pick_three_all), Icons.Rounded.Casino) {
                        sessionIntent.setShortRuntimeOnly(false)
                    }
                }
            } else {
                items.forEach { entry ->
                    val labelRes = when (entry.slot) {
                        io.github.steffenbb.lanterntv.core.ui.PickThreeSlot.SAFE -> CoreR.string.hyg_pick3_safe
                        io.github.steffenbb.lanterntv.core.ui.PickThreeSlot.FRESH -> CoreR.string.hyg_pick3_fresh
                        io.github.steffenbb.lanterntv.core.ui.PickThreeSlot.WILDCARD -> CoreR.string.hyg_pick3_wild
                    }
                    val card = entry.card
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(LanternColors.surface2)
                            .combinedClickable(
                                role = Role.Button,
                                onClick = {
                                    onPick(card)
                                    onDismiss()
                                },
                            )
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        HygImage(
                            card.artwork.backdrop ?: card.artwork.poster ?: card.artwork.still,
                            card.artwork.thumbHash,
                            card.title,
                            Modifier.size(104.dp, 58.dp).clip(RoundedCornerShape(8.dp)),
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(stringResource(labelRes), style = Type.meta.copy(fontWeight = FontWeight.SemiBold), color = LanternColors.accent, maxLines = 1)
                            Text(card.title, style = Type.body.copy(fontWeight = FontWeight.SemiBold), color = LanternColors.text, maxLines = 1)
                            val meta = listOfNotNull(card.year?.toString()).plus(card.meta).joinToString(" · ")
                            if (meta.isNotBlank()) Text(meta, style = Type.meta, color = LanternColors.textMuted, maxLines = 1)
                        }
                    }
                }
                SheetButton(stringResource(CoreR.string.hyg_pick3_again), Icons.Rounded.Casino) {
                    sessionIntent.reject(items.map { it.card.id })
                    round.intValue += 1
                }
            }
        }
    }
}

@Composable
private fun FilterChipPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val bg = if (selected) LanternColors.accent else LanternColors.surface2
    val fg = if (selected) LanternColors.onAccent else LanternColors.text
    Text(
        text = label,
        style = Type.label.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
        color = fg,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .combinedClickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
private fun SheetButton(text: String, icon: ImageVector, primary: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(50))
            .then(if (primary) Modifier.background(LanternColors.accentGradient) else Modifier.background(LanternColors.surface2))
            .combinedClickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        val fg = if (primary) LanternColors.onAccent else LanternColors.text
        Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = Type.body.copy(fontWeight = FontWeight.SemiBold), color = fg)
    }
}

/** "Overrask mig": one pick with why; Afspil, Mere info, En anden. */
@Composable
fun SurpriseSheet(onDismiss: () -> Unit, type: String? = null) {
    val navigator = LocalLanternNavigator.current
    val vm = koinViewModel<LanternSurpriseViewModel>(key = "lantern-surprise-$type") { parametersOf(type) }
    val state by vm.state.collectAsState()
    HygSheet(onDismiss) {
        SurpriseBody(
            state,
            onPlay = { card ->
                navigator.go(CardPlay.intent(card))
                onDismiss()
            },
            onInfo = { card ->
                navigator.go(ActionRouter.route(card))
                onDismiss()
            },
            onAnother = vm::another,
        )
    }
}

@Composable
fun ColumnScope.SurpriseBody(state: SurpriseUiState, onPlay: (Card) -> Unit, onInfo: (Card) -> Unit, onAnother: () -> Unit) {
    Column(Modifier.padding(horizontal = Gutter).padding(bottom = 24.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(CoreR.string.hyg_w_surprise_title), style = Type.rowTitle, color = LanternColors.text)
        val card = state.pick?.card
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(TileShape).background(LanternColors.surface2)) {
            if (card != null) {
                HygImage(card.artwork.backdrop ?: card.artwork.still, card.artwork.thumbHash, card.title, Modifier.fillMaxSize().graphicsLayer { alpha = if (state.loading) 0.5f else 1f })
            }
        }
        if (card != null) {
            Text(card.title, style = Type.headline, color = LanternColors.text, maxLines = 2)
            val meta = listOfNotNull(card.year?.toString()) + card.meta
            if (meta.isNotEmpty()) Text(meta.joinToString(" · "), style = Type.meta, color = LanternColors.textMuted)
            state.pick?.reason?.let { Text(it, style = Type.label.copy(fontWeight = FontWeight.SemiBold), color = LanternColors.accent) }
            card.overview?.let { Text(it, style = Type.meta, color = LanternColors.textMuted, maxLines = 3, overflow = TextOverflow.Ellipsis) }
        } else {
            state.failure?.let { Text(stringResource(io.github.steffenbb.lanterntv.core.ui.LanternLabels.failure(it)), style = Type.body, color = LanternColors.textMuted) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (card != null && ActionRouter.playerItemType(card.kind) != null || card?.action is io.github.steffenbb.lanterntv.api.model.Action.Play) {
                SheetButton(stringResource(CoreR.string.hyg_play), Icons.Rounded.PlayArrow, primary = true, modifier = Modifier.weight(1f)) { onPlay(card!!) }
            }
            if (card != null) SheetButton(stringResource(CoreR.string.hyg_more_info), Icons.Rounded.Info, modifier = Modifier.weight(1f)) { onInfo(card) }
        }
        SheetButton(stringResource(CoreR.string.hyg_w_surprise_another), Icons.Rounded.Casino, onClick = onAnother)
    }
}
