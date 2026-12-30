package io.github.steffenbb.lanterntv.phone.search

import kotlinx.coroutines.flow.distinctUntilChanged

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.core.R as CoreR
import io.github.steffenbb.lanterntv.core.data.SearchMode
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.core.ui.SearchUiState
import io.github.steffenbb.lanterntv.phone.R
import io.github.steffenbb.lanterntv.phone.home.HygSnackbar
import io.github.steffenbb.lanterntv.phone.logic.PhoneRowLogic
import io.github.steffenbb.lanterntv.phone.rows.PosterTile
import io.github.steffenbb.lanterntv.phone.rows.RowActions
import io.github.steffenbb.lanterntv.phone.ui.ErrorState
import io.github.steffenbb.lanterntv.phone.ui.Gutter
import io.github.steffenbb.lanterntv.phone.ui.HygChip
import io.github.steffenbb.lanterntv.phone.ui.Skeleton
import io.github.steffenbb.lanterntv.phone.ui.Type
import io.github.steffenbb.lanterntv.phone.ui.sharedKey

interface SearchActions {
    fun back() {}
    fun setText(text: String) {}
    fun setMode(mode: SearchMode) {}
    fun setMoodType(type: String?) {}
    fun submit() {}
    fun useSuggestion() {}

    /** A suggestion under the field was tapped: its title or person opens. */
    fun openSuggestion(suggestion: io.github.steffenbb.lanterntv.api.model.SearchSuggestion) {}

    /** A recent search or a mood suggestion was tapped. */
    fun pick(text: String, mode: SearchMode) {}

    /** Removes a parsed mood filter chip and re-runs the mood search. */
    fun removeMoodChip(chip: io.github.steffenbb.lanterntv.api.model.MoodChip) {}

    /** The microphone: speech recognition fills the field. Null-op when there is none. */
    fun voice() {}

    /** Whether the device has a speech recogniser (the microphone shows). */
    val voiceAvailable: Boolean get() = false

    object None : SearchActions
}

/** Search (design.md, "Search"): titles as you type, or "Prøv en stemning". */
@Composable
fun PhoneSearchContent(
    state: SearchUiState,
    recent: List<String>,
    actions: SearchActions,
    rowActions: RowActions,
    modifier: Modifier = Modifier,
    showBack: Boolean = true,
    autoFocus: Boolean = true,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    bottomInset: Dp = 0.dp,
    /** Suggestions under the field; by default while the keyboard is up (snapshots pass true). */
    showSuggestions: Boolean? = null,
) {
    val columns = PhoneRowLogic.gridColumns(LocalConfiguration.current.screenWidthDp)
    val mood = state.mode == SearchMode.MOOD
    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    val keyboardUp = WindowInsets.isImeVisible
    val suggestionsShown = !mood && state.suggestions.isNotEmpty() && (showSuggestions ?: keyboardUp)
    Box(modifier.fillMaxSize().background(LanternColors.background)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            SearchField(state, actions, showBack, autoFocus)
            ModeChips(state, actions)
            Box(Modifier.weight(1f)) {
                val hasQuery = state.resultsFor != null || state.loading
                when {
                    state.failure != null && state.items.isEmpty() -> ErrorState(state.failure, actions::submit, Modifier.fillMaxSize())
                    state.loading && state.items.isEmpty() && state.requestable.isEmpty() -> LoadingGrid(columns, mood)
                    state.isEmptyResult -> Column(
                        Modifier.fillMaxWidth().padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Rounded.Search, null, tint = LanternColors.textMuted.copy(alpha = 0.6f), modifier = Modifier.size(44.dp))
                        Text(
                            stringResource(CoreR.string.hyg_empty_search, state.resultsFor.orEmpty()),
                            style = Type.body,
                            color = LanternColors.textMuted,
                            textAlign = TextAlign.Center,
                        )
                        if (!mood) {
                            HygChip(
                                text = stringResource(CoreR.string.hyg_search_try_mood),
                                selected = false,
                                onClick = { actions.setMode(SearchMode.MOOD) },
                            )
                        }
                    }
                    state.top != null || state.sections.isNotEmpty() || (state.requestable.isNotEmpty() && !mood) ->
                        UniversalResults(state, actions, rowActions, bottomInset)
                    state.items.isNotEmpty() -> Results(state, columns, actions, rowActions, bottomInset)
                    !hasQuery -> Suggestions(recent, mood, actions)
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = suggestionsShown,
                    enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.slideInVertically { -it / 4 },
                    exit = androidx.compose.animation.fadeOut(),
                    modifier = Modifier.align(Alignment.TopCenter),
                ) {
                    Box(Modifier.fillMaxWidth().background(LanternColors.background.copy(alpha = 0.96f))) {
                        SuggestionList(state.suggestions.take(PHONE_SUGGESTIONS), actions::openSuggestion)
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = bottomInset + 12.dp, start = Gutter, end = Gutter)) { HygSnackbar(it) }
    }
}

@Composable
private fun SearchField(state: SearchUiState, actions: SearchActions, showBack: Boolean, autoFocus: Boolean) {
    val mood = state.mode == SearchMode.MOOD
    val focus = remember { FocusRequester() }
    val inspection = LocalInspectionMode.current
    if (autoFocus && !inspection) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = if (showBack) 4.dp else Gutter, end = Gutter, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showBack) {
            val back = stringResource(R.string.hyg_ph_back)
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .semantics { contentDescription = back }
                    .combinedClickable(role = Role.Button, onClick = actions::back),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = LanternColors.text)
            }
        }
        Row(
            Modifier
                .weight(1f)
                .height(48.dp)
                .clip(RoundedCornerShape(50))
                .background(LanternColors.surface2)
                .padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(if (mood) Icons.Rounded.AutoAwesome else Icons.Rounded.Search, null, tint = if (mood) LanternColors.accent else LanternColors.textMuted, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (state.text.isEmpty()) {
                    Text(
                        stringResource(if (mood) CoreR.string.hyg_mood_hint else CoreR.string.hyg_search_hint),
                        style = Type.body,
                        color = LanternColors.textFaint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = state.text,
                    onValueChange = actions::setText,
                    singleLine = true,
                    textStyle = Type.body.copy(color = LanternColors.text),
                    cursorBrush = SolidColor(LanternColors.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { actions.submit() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
            if (state.text.isEmpty() && !mood && actions.voiceAvailable) {
                val voice = stringResource(CoreR.string.hyg_w_voice)
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .semantics { contentDescription = voice }
                        .combinedClickable(role = Role.Button, onClick = actions::voice),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Mic, null, tint = LanternColors.text, modifier = Modifier.size(20.dp))
                }
            }
            if (state.text.isNotEmpty()) {
                val clear = stringResource(R.string.hyg_ph_clear_search)
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .semantics { contentDescription = clear }
                        .combinedClickable(role = Role.Button, onClick = { actions.setText("") }),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Close, null, tint = LanternColors.textMuted, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun ModeChips(state: SearchUiState, actions: SearchActions) {
    val mood = state.mode == SearchMode.MOOD
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Gutter, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HygChip(stringResource(R.string.hyg_ph_titles_mode), onClick = { actions.setMode(SearchMode.TYPED) }, selected = !mood, leading = Icons.Rounded.Search)
        HygChip(stringResource(CoreR.string.hyg_try_mood), onClick = { actions.setMode(SearchMode.MOOD) }, selected = mood, accentWhenSelected = true, leading = Icons.Rounded.AutoAwesome)
    }
    if (mood) {
        Row(Modifier.padding(start = Gutter, end = Gutter, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(null to R.string.hyg_ph_type_all, "movie" to CoreR.string.hyg_movies, "tv" to CoreR.string.hyg_series).forEach { (type, label) ->
                Text(
                    stringResource(label),
                    style = Type.label,
                    color = if (state.moodType == type) LanternColors.text else LanternColors.textMuted,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (state.moodType == type) LanternColors.outline else LanternColors.background)
                        .combinedClickable(role = Role.RadioButton, onClick = { actions.setMoodType(type) })
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
        if (state.moodChips.isNotEmpty()) {
            androidx.compose.foundation.lazy.LazyRow(
                contentPadding = PaddingValues(start = Gutter, end = Gutter, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.moodChips.size, key = { "${state.moodChips[it].key}:${state.moodChips[it].value}" }) { idx ->
                    val chip = state.moodChips[idx]
                    HygChip(
                        text = "${chip.label} ×",
                        onClick = { actions.removeMoodChip(chip) },
                        selected = true,
                        accentWhenSelected = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun Suggestions(recent: List<String>, mood: Boolean, actions: SearchActions) {
    val presets = stringArrayResource(R.array.hyg_ph_mood_presets)
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
    ) {
        if (mood) {
            Text(
                stringResource(CoreR.string.hyg_empty_mood),
                style = Type.body,
                color = LanternColors.textMuted,
                modifier = Modifier.padding(horizontal = Gutter, vertical = 8.dp),
            )
        }
        if (!mood && recent.isNotEmpty()) {
            Text(stringResource(CoreR.string.hyg_recent_searches), style = Type.rowTitle, color = LanternColors.text, modifier = Modifier.padding(horizontal = Gutter, vertical = 8.dp))
            recent.forEach { text ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .combinedClickable(role = Role.Button, onClick = { actions.pick(text, SearchMode.TYPED) })
                        .padding(horizontal = Gutter, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.History, null, tint = LanternColors.textFaint, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(14.dp))
                    Text(text, style = Type.body, color = LanternColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(LanternSpacing.l))
        }
        Text(stringResource(R.string.hyg_ph_mood_suggestions), style = Type.rowTitle, color = LanternColors.text, modifier = Modifier.padding(horizontal = Gutter, vertical = 8.dp))
        FlowRow(
            Modifier.padding(horizontal = Gutter),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            presets.forEach { text -> HygChip(text, onClick = { actions.pick(text, SearchMode.MOOD) }, leading = Icons.Rounded.AutoAwesome) }
        }
    }
}

@Composable
private fun Results(state: SearchUiState, columns: Int, actions: SearchActions, rowActions: RowActions, bottomInset: Dp) {
    val grid = rememberLazyGridState()
    val current by rememberUpdatedState(state)
    LaunchedEffect(grid) {
        snapshotFlow { grid.layoutInfo.visibleItemsInfo.mapNotNull { current.items.getOrNull(it.index - offset(current))?.id } }
            .distinctUntilChanged()
            .collect { ids -> if (ids.isNotEmpty()) rowActions.visible(null, ids) }
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = grid,
        contentPadding = PaddingValues(start = Gutter, end = Gutter, top = 4.dp, bottom = bottomInset + 32.dp),
        horizontalArrangement = Arrangement.spacedBy(LanternSpacing.phoneTileGap),
        verticalArrangement = Arrangement.spacedBy(LanternSpacing.phoneTileGap),
        modifier = Modifier.fillMaxSize(),
    ) {
        val suggestion = state.suggestion
        if (suggestion != null) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "suggestion") {
                Text(
                    stringResource(CoreR.string.hyg_did_you_mean, suggestion),
                    style = Type.body,
                    color = LanternColors.accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .combinedClickable(role = Role.Button, onClick = actions::useSuggestion)
                        .padding(vertical = 6.dp),
                )
            }
        }
        items(state.items, key = { it.id }, contentType = { "poster" }) { card ->
            PosterTile(
                card, sharedKey(card.id, "search"), null, rowActions, fill = true,
                modifier = if (io.github.steffenbb.lanterntv.phone.ui.LocalCalmMode.current) Modifier else Modifier.animateItem(),
            )
        }
    }
}

private fun offset(state: SearchUiState) = if (state.suggestion != null) 1 else 0

@Composable
private fun LoadingGrid(columns: Int, mood: Boolean) {
    Column(Modifier.fillMaxSize()) {
        if (mood) {
            Row(Modifier.padding(horizontal = Gutter, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = LanternColors.accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.hyg_ph_mood_working), style = Type.meta, color = LanternColors.textMuted)
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = Gutter, vertical = 4.dp)) {
            val gap = LanternSpacing.phoneTileGap
            val cell = (maxWidth - gap * (columns - 1)) / columns
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                repeat(3) {
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        repeat(columns) { Skeleton(Modifier.width(cell).aspectRatio(2f / 3f)) }
                    }
                }
            }
        }
    }
}


private const val PHONE_SUGGESTIONS = 5

/** Titles and people for what is typed so far: a tap opens them. */
@Composable
private fun SuggestionList(
    suggestions: List<io.github.steffenbb.lanterntv.api.model.SearchSuggestion>,
    onOpen: (io.github.steffenbb.lanterntv.api.model.SearchSuggestion) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        suggestions.forEach { suggestion ->
            val kind = stringResource(io.github.steffenbb.lanterntv.core.ui.SuggestionLabels.kind(suggestion))
            Row(
                Modifier
                    .fillMaxWidth()
                    .combinedClickable(role = Role.Button, onClick = { onOpen(suggestion) })
                    .padding(horizontal = Gutter, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(width = 40.dp, height = 44.dp), contentAlignment = Alignment.Center) {
                    if (suggestion.kind == "person") {
                        io.github.steffenbb.lanterntv.phone.ui.Avatar(suggestion.text, suggestion.image, 36.dp)
                    } else {
                        io.github.steffenbb.lanterntv.phone.ui.HygImage(
                            suggestion.image,
                            null,
                            suggestion.text,
                            Modifier.size(width = 30.dp, height = 44.dp).clip(RoundedCornerShape(6.dp)),
                            showTitleWhenMissing = false,
                        )
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(suggestion.text, style = Type.body, color = LanternColors.text, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text(io.github.steffenbb.lanterntv.core.ui.SuggestionLabels.line(suggestion, kind), style = Type.meta, color = LanternColors.textMuted, maxLines = 1)
                }
            }
        }
    }
}
