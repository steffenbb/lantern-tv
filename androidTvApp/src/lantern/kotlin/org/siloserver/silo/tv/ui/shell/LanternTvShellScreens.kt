package org.siloserver.silo.tv.ui.shell

// Lantern glue: drop-in replacements for the shell's Home, Film, Serier and
// Search bodies. Each takes the upstream screen's parameters, so the call
// sites in TvMainShell change by one word, and falls back to the upstream
// screen when lantern-tv-api cannot be reached and nothing is cached.

import android.widget.Toast
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import io.github.steffenbb.lanterntv.api.model.Artwork
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.tv.search.RequestsRowId
import kotlinx.coroutines.delay
import org.koin.compose.koinInject
import org.siloserver.silo.model.feature.RequestsFeatureStore
import org.siloserver.silo.model.request.RequestMediaResult
import org.siloserver.silo.model.request.RequestMediaType
import org.siloserver.silo.model.request.requestBackdropUrl
import org.siloserver.silo.model.request.requestPosterUrl
import org.siloserver.silo.model.request.withoutLibraryTitles
import org.siloserver.silo.viewmodel.RequestSearchViewModel
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.tv.page.LanternTvPage
import io.github.steffenbb.lanterntv.tv.search.LanternTvSearchScreen
import org.koin.compose.viewmodel.koinViewModel
import org.siloserver.silo.model.catalog.BrowseItem
import org.siloserver.silo.model.section.ResolvedSection
import org.siloserver.silo.model.section.SectionCollectionCard
import org.siloserver.silo.tv.ui.navigation.ProvideLanternTv
import org.siloserver.silo.tv.ui.screens.home.TvHomeScreen
import org.siloserver.silo.tv.ui.screens.search.TvSearchScreen
import org.siloserver.silo.tv.ui.screens.search.rememberTvVoiceSearch
import org.siloserver.silo.tv.ui.theme.TvSkyline
import org.siloserver.silo.viewmodel.HomeViewModel

/** The menu bar lies over the content; the detail text starts below it. */
internal val MenuBarInset = TvSkyline.barTopInset + TvSkyline.barHeight

/** Home from lantern-tv-api; the upstream [TvHomeScreen] when it cannot be reached. */
@Composable
fun LanternTvHome(
    onItemClick: (contentId: String, libraryId: Int?) -> Unit,
    onItemDetailSelection: (String, Int?, String?, Int?) -> Unit = { contentId, _, _, libraryId -> onItemClick(contentId, libraryId) },
    onPlayItem: (contentId: String, type: String?, resumePositionSeconds: Double?, libraryId: Int?) -> Unit = { _, _, _, _ -> },
    onSeeAll: () -> Unit = {},
    onOpenForYou: () -> Unit = {},
    onExploreSection: ((ResolvedSection) -> Unit)? = null,
    onOpenSettings: () -> Unit = {},
    onInitialContentFocus: () -> Unit = {},
    focusRequest: Int = 0,
    detailReturnFocusRequest: Int = 0,
    detailReturnCardFocusRequester: FocusRequester? = null,
    firstRowFocusRequester: FocusRequester? = null,
    firstRowContainerFocusRequester: FocusRequester? = null,
    onFirstRowFocusChanged: (Boolean) -> Unit = {},
    onRowsFocusChanged: (Boolean) -> Unit = {},
    shouldRefreshOnResume: () -> Boolean = { true },
    onContentUpFallbackChanged: ((((Boolean) -> Boolean)?) -> Unit)? = null,
    onCollectionClick: ((SectionCollectionCard) -> Unit)? = null,
    homeCollectionLibraryIds: Set<Int>? = null,
    viewModel: HomeViewModel = koinViewModel(),
) {
    ProvideLanternTv {
        LanternTvPage(
            pageId = "home",
            topInset = MenuBarInset,
            focusRequest = focusRequest,
            entryFocusRequester = firstRowContainerFocusRequester ?: firstRowFocusRequester,
            onInitialContentFocus = onInitialContentFocus,
            onEntryFocusChanged = {
                onFirstRowFocusChanged(it)
                onRowsFocusChanged(it)
            },
            fallback = {
                TvHomeScreen(
                    onItemClick = onItemClick,
                    onItemDetailSelection = onItemDetailSelection,
                    onPlayItem = onPlayItem,
                    onExploreSection = onExploreSection,
                    onOpenSettings = onOpenSettings,
                    onInitialContentFocus = onInitialContentFocus,
                    focusRequest = focusRequest,
                    detailReturnFocusRequest = detailReturnFocusRequest,
                    detailReturnCardFocusRequester = detailReturnCardFocusRequester,
                    firstRowFocusRequester = firstRowFocusRequester,
                    firstRowContainerFocusRequester = firstRowContainerFocusRequester,
                    onRowsFocusChanged = onRowsFocusChanged,
                    shouldRefreshOnResume = shouldRefreshOnResume,
                    onContentUpFallbackChanged = onContentUpFallbackChanged,
                    onCollectionClick = onCollectionClick,
                    homeCollectionLibraryIds = homeCollectionLibraryIds,
                    viewModel = viewModel,
                )
            },
        )
    }
}

/**
 * Film ([TvLibraryTabType.Movies], page "movie") and Serier
 * ([TvLibraryTabType.Series], page "tv") from lantern-tv-api; [upstream] (the
 * library's own page) for other types and when lantern-tv-api cannot be reached.
 */
@Composable
internal fun LanternTvLibraryPage(
    type: TvLibraryTabType,
    onInitialContentFocus: () -> Unit,
    upstream: @Composable () -> Unit,
) {
    val pageId = when (type) {
        TvLibraryTabType.Movies -> "movie"
        TvLibraryTabType.Series -> "tv"
        else -> null
    }
    if (pageId == null) {
        upstream()
        return
    }
    ProvideLanternTv {
        LanternTvPage(
            pageId = pageId,
            topInset = MenuBarInset,
            onInitialContentFocus = onInitialContentFocus,
            fallback = upstream,
        )
    }
}

/**
 * Search from lantern-tv-api with Lantern's on-screen keyboard and the app's
 * voice search. Takes [TvSearchScreen]'s parameters; the library and request
 * callbacks are unused here (requests open as their own route).
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun LanternTvSearch(
    onResultClick: (BrowseItem) -> Unit,
    onOpenRequestDetail: (mediaType: String, tmdbId: Int) -> Unit,
    onOpenLibraryItem: (contentId: String) -> Unit,
    onOpenPersonDetail: (personId: Long) -> Unit,
    searchFieldFocusRequester: FocusRequester? = null,
    backToSearchFieldRequest: Int = 0,
    onSearchFieldFocusChanged: (Boolean) -> Unit = {},
) {
    LaunchedEffect(backToSearchFieldRequest) {
        if (backToSearchFieldRequest > 0) runCatching { searchFieldFocusRequester?.requestFocus() }
    }
    ProvideLanternTv {
        Box(Modifier.fillMaxSize().background(LanternColors.background).onFocusChanged { onSearchFieldFocusChanged(it.hasFocus) }) {
            LanternTvSearchBody(topInset = MenuBarInset, entryFocusRequester = searchFieldFocusRequester)
        }
    }
}

/**
 * Lantern search with voice search and, when the server allows requests,
 * a "Kan ønskes" row from the forked client's request search: titles the
 * server does not have, opening the request page.
 */
@Composable
internal fun LanternTvSearchBody(topInset: Dp, entryFocusRequester: FocusRequester?) {
    val context = LocalContext.current
    val navigator = io.github.steffenbb.lanterntv.tv.LocalLanternTvNavigator.current
    val outer = org.siloserver.silo.tv.ui.navigation.LocalLanternOuterNav.current
    var voiceText by rememberSaveable { mutableStateOf<String?>(null) }
    // Text typed on the phone remote lands in the field, as voice search does.
    LaunchedEffect(Unit) {
        org.siloserver.silo.tv.cast.LanternTvRemoteShell.text.collect { text ->
            if (text == null) return@collect
            // Through null, so the same text sent again still reaches the field.
            if (voiceText == text.value) {
                voiceText = null
                androidx.compose.runtime.withFrameNanos { }
                androidx.compose.runtime.withFrameNanos { }
            }
            voiceText = text.value
            org.siloserver.silo.tv.cast.LanternTvRemoteShell.taken(text)
        }
    }
    val unavailable = stringResource(org.siloserver.silo.common.R.string.search_voiceUnavailableTv)
    val voice = rememberTvVoiceSearch(
        prompt = stringResource(org.siloserver.silo.common.R.string.search_voicePromptTv),
        onResult = { voiceText = it },
        onUnavailable = { Toast.makeText(context, unavailable, Toast.LENGTH_SHORT).show() },
    )
    val requestsStore: RequestsFeatureStore = koinInject()
    val requestsEnabled by requestsStore.isEnabled.collectAsState()
    val requestVm: RequestSearchViewModel = koinViewModel(key = "lantern-request-search")
    val requestState by requestVm.uiState.collectAsState()
    var typed by remember { mutableStateOf("") }
    LaunchedEffect(typed, requestsEnabled) {
        val query = typed.trim()
        if (!requestsEnabled || query.length < 2) return@LaunchedEffect
        delay(600)
        requestVm.onQueryChanged(query)
        requestVm.search()
    }
    val requestTitle = stringResource(io.github.steffenbb.lanterntv.tv.R.string.hyg_tv_requestable)
    val requestedBadge = stringResource(io.github.steffenbb.lanterntv.tv.R.string.hyg_tv_requested)
    val requestRow = if (requestsEnabled && typed.trim().length >= 2 && requestState.submittedQuery == typed.trim()) {
        requestRow(requestState.results.withoutLibraryTitles(), requestTitle, requestedBadge)
    } else {
        null
    }
    LanternTvSearchScreen(
        topInset = topInset,
        onVoice = if (voice.isAvailable) voice::start else null,
        voiceText = voiceText,
        entryFocusRequester = entryFocusRequester,
        requestRow = requestRow,
        onRequestOpen = { card ->
            val parts = card.id.removePrefix("request:").split(':')
            val type = parts.getOrNull(0)?.takeIf { it.isNotBlank() } ?: return@LanternTvSearchScreen
            val tmdb = parts.getOrNull(1)?.toIntOrNull() ?: return@LanternTvSearchScreen
            outer?.navigate(org.siloserver.silo.tv.ui.navigation.LanternTvRoutes.request(type, tmdb)) { launchSingleTop = true }
        },
        onTextChanged = { typed = it },
    )
    @Suppress("UNUSED_EXPRESSION") navigator
}

/** The forked client's request results as Lantern cards ("request:<type>:<tmdbId>"). */
internal fun requestRow(results: List<RequestMediaResult>, title: String, requestedBadge: String): Row? {
    val cards = results.filter { it.mediaType == RequestMediaType.Movie || it.mediaType == RequestMediaType.Series }.take(20).map { r ->
        Card(
            id = "request:${r.mediaType}:${r.tmdbId}",
            kind = if (r.mediaType == RequestMediaType.Series) CardKind.SERIES else CardKind.MOVIE,
            title = r.title,
            year = r.year,
            artwork = Artwork(poster = requestPosterUrl(r.posterPath), backdrop = requestBackdropUrl(r.backdropPath)),
            badges = listOfNotNull(requestedBadge.takeIf { r.request.status != null || r.request.requestedByViewer }),
            overview = r.overview.takeIf { it.isNotBlank() },
        )
    }
    if (cards.isEmpty()) return null
    return Row(id = RequestsRowId, kind = "requests", style = Style.POSTER, title = title, items = cards, browsable = false)
}

/**
 * Film and Serier come from Lantern Track (Lantern pages "movie" and "tv"),
 * not from Silo libraries, so their tabs show whether or not the server has
 * a library of that type.
 */
internal fun TvLibraryTabType.alwaysShownByLantern(): Boolean =
    this == TvLibraryTabType.Movies || this == TvLibraryTabType.Series
