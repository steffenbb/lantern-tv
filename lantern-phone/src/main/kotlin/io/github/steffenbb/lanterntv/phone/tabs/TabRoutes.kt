package io.github.steffenbb.lanterntv.phone.tabs

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.steffenbb.lanterntv.core.ui.LanternPageViewModel
import io.github.steffenbb.lanterntv.phone.LocalLanternNavigator
import io.github.steffenbb.lanterntv.phone.calendar.LocalAgendaActions
import io.github.steffenbb.lanterntv.phone.go
import io.github.steffenbb.lanterntv.phone.feedback.FeedbackSheets
import io.github.steffenbb.lanterntv.phone.feedback.rememberFeedbackController
import io.github.steffenbb.lanterntv.phone.home.ScreenRowActions
import io.github.steffenbb.lanterntv.phone.logic.MySideLogic
import io.github.steffenbb.lanterntv.phone.logic.NewAndComingLogic
import io.github.steffenbb.lanterntv.phone.ui.LocalLanternPhonePrefs
import kotlinx.coroutines.flow.MutableStateFlow
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
private fun homePage(): LanternPageViewModel =
    koinViewModel<LanternPageViewModel>(key = "lantern-page-home") { parametersOf("home") }

/**
 * "Nyt og kommende": lantern-tv-api's page "new". Only when that page fails
 * with nothing to show is the tab put together from the home page's rows.
 */
@Composable
fun LanternPhoneNewAndComing(
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
    topActions: (@Composable () -> Unit)? = null,
) {
    val navigator = LocalLanternNavigator.current
    val newPage = koinViewModel<LanternPageViewModel>(key = "lantern-page-new") { parametersOf(NewAndComingLogic.PAGE_ID) }
    val newState by newPage.state.collectAsState()
    val fallback = NewAndComingLogic.useFallback(newState)
    // The home page is only asked for when the "new" page let us down.
    val viewModel = if (fallback) homePage() else newPage
    val state by viewModel.state.collectAsState()
    val feedback = rememberFeedbackController()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var trailerFeedCards by remember { androidx.compose.runtime.mutableStateOf<List<io.github.steffenbb.lanterntv.api.model.Card>?>(null) }
    val sessionPivot = org.koin.compose.koinInject<io.github.steffenbb.lanterntv.core.ui.SessionPivot>()
    val feedbackRepo = org.koin.compose.koinInject<io.github.steffenbb.lanterntv.core.data.FeedbackRepository>()
    LifecycleResumeEffect(viewModel) {
        viewModel.onResume()
        onPauseOrDispose { viewModel.onPause() }
    }
    val actions = remember(viewModel, navigator, feedback) {
        ScreenRowActions(
            navigator,
            feedback,
            openCard = { card, rowId -> viewModel.open(card, rowId) },
            openRow = { row -> viewModel.openRow(row) },
            report = { rowId, ids -> viewModel.onVisible(rowId, ids) },
        )
    }
    // "Denne uge": the calendar's next seven days as an agenda after "Kommer snart" (not its titles again).
    val calendarVm = koinViewModel<io.github.steffenbb.lanterntv.core.ui.LanternCalendarViewModel>(key = "lantern-calendar")
    val calendar by calendarVm.state.collectAsState()
    val weekTitle = androidx.compose.ui.res.stringResource(io.github.steffenbb.lanterntv.core.R.string.hyg_cal_this_week)
    val today = io.github.steffenbb.lanterntv.phone.ui.LocalToday.current()
    val onPage = remember(state, calendar.calendar, weekTitle, today) {
        io.github.steffenbb.lanterntv.core.calendar.CalendarAgenda.onPage(state.rows, calendar.calendar, weekTitle, today)
    }
    val shown = remember(state, onPage) { state.copy(rows = onPage.rows) }
    val agenda = remember(navigator, feedback, actions) {
        io.github.steffenbb.lanterntv.phone.calendar.AgendaActions(
            open = { entry -> actions.open(entry.card, null, null) },
            longPress = { entry -> feedback.open(entry.card, null) },
            play = { entry ->
                io.github.steffenbb.lanterntv.core.calendar.CalendarAgenda.playIntent(entry)?.let { intent ->
                    org.koin.core.context.GlobalContext.getOrNull()?.getOrNull<io.github.steffenbb.lanterntv.core.data.LiveRefresh>()?.playbackStarted(intent.id)
                    navigator.go(intent)
                }
            },
        )
    }
    androidx.compose.runtime.CompositionLocalProvider(
        io.github.steffenbb.lanterntv.core.calendar.LocalCalendarWeek provides onPage.week,
        LocalAgendaActions provides agenda,
    ) {
        NewAndComingContent(
            state = shown,
            actions = actions,
            modifier = modifier,
            hiddenRows = feedback.fewerRows,
            bottomInset = bottomInset,
            topActions = topActions,
            // "Prøv igen" asks for the real page again, also from the fallback.
            onRetry = newPage::refresh,
            onTrailerFeed = { cards -> trailerFeedCards = cards },
            snackbar = feedback.snackbar,
        )
    }
    FeedbackSheets(feedback)
    trailerFeedCards?.let { cards ->
        val corePrefs = if (androidx.compose.ui.platform.LocalInspectionMode.current) null else org.koin.compose.koinInject<io.github.steffenbb.lanterntv.core.data.LanternPreferences>()
        val trailerSound by (corePrefs?.trailerSound ?: remember { MutableStateFlow(true) }).collectAsState()
        io.github.steffenbb.lanterntv.phone.discovery.PhoneTrailerFeedDialog(
            cards = cards,
            sound = trailerSound,
            onWatch = { card ->
                trailerFeedCards = null
                val intent = io.github.steffenbb.lanterntv.phone.logic.CardPlay.intent(card)
                sessionPivot.notePlayed(card.id)
                org.koin.core.context.GlobalContext.getOrNull()?.getOrNull<io.github.steffenbb.lanterntv.core.data.LiveRefresh>()?.playbackStarted(card.id)
                navigator.go(intent)
            },
            onAddToList = { card ->
                scope.launch {
                    feedbackRepo.watchlist(card.id, true).await()
                }
            },
            onNotForMe = { card ->
                scope.launch { feedbackRepo.notForMe(card.id) }
            },
            onDismiss = { trailerFeedCards = null },
        )
    }
}

/** Min side, with "Fortsæt med at se" and "Min liste" from the home page when it has them. */
@Composable
fun LanternPhoneMySide(
    profile: MySideProfile,
    entries: MySideEntries,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
    topActions: (@Composable () -> Unit)? = null,
) {
    val navigator = LocalLanternNavigator.current
    val prefs = LocalLanternPhonePrefs.current
    val calm by (prefs?.calmMode ?: remember { MutableStateFlow(false) }).collectAsState()
    val viewModel = homePage()
    val state by viewModel.state.collectAsState()
    val feedback = rememberFeedbackController()
    LifecycleResumeEffect(viewModel) {
        viewModel.onResume()
        onPauseOrDispose { viewModel.onPause() }
    }
    val actions = remember(viewModel, navigator, feedback) {
        ScreenRowActions(
            navigator,
            feedback,
            openCard = { card, rowId -> viewModel.open(card, rowId) },
            openRow = { row -> viewModel.openRow(row) },
            report = { rowId, ids -> viewModel.onVisible(rowId, ids) },
        )
    }
    val myListRow = MySideLogic.myListRow(state)
    val corePrefs = if (androidx.compose.ui.platform.LocalInspectionMode.current) null else org.koin.compose.koinInject<io.github.steffenbb.lanterntv.core.data.LanternPreferences>()
    val spoilers by (corePrefs?.spoilerProtection ?: remember { MutableStateFlow(true) }).collectAsState()
    val themeSongs by (corePrefs?.themeSongs ?: remember { MutableStateFlow(true) }).collectAsState()
    val youtubeTrailers by (corePrefs?.youtubeTrailers ?: remember { MutableStateFlow(true) }).collectAsState()
    val trailerSound by (corePrefs?.trailerSound ?: remember { MutableStateFlow(true) }).collectAsState()
    val primarySubtitle by (corePrefs?.primarySubtitleLanguage ?: remember { MutableStateFlow<String?>(null) }).collectAsState()
    val secondarySubtitle by (corePrefs?.secondarySubtitleLanguage ?: remember { MutableStateFlow<String?>(null) }).collectAsState()
    val rewindSubtitles by (corePrefs?.rewindSubtitles ?: remember { MutableStateFlow(true) }).collectAsState()
    val updater = if (androidx.compose.ui.platform.LocalInspectionMode.current) null else org.koin.compose.getKoin().getOrNull<io.github.steffenbb.lanterntv.core.update.AppUpdater>()
    val social = if (androidx.compose.ui.platform.LocalInspectionMode.current) null else org.koin.compose.getKoin().getOrNull<io.github.steffenbb.lanterntv.core.data.SocialRepository>()
    val unseen by (social?.unseen ?: remember { MutableStateFlow(0) }).collectAsState()
    // The badge on "Venner": the hub asked again each time Min side shows
    androidx.compose.runtime.LaunchedEffect(social) { social?.hub(force = true) }
    MySideContent(
        onCheckUpdate = updater?.let { it::checkNow },
        onMyLists = navigator::openLists,
        onFriends = navigator::openFriends,
        friendsBadge = unseen,
        profile = profile,
        continueRow = MySideLogic.continueRow(state),
        myListRow = myListRow,
        // Min liste opens Lantern's own list grid (newest added first), unless the app gives another.
        entries = if (entries.myList == null) entries.copy(myList = navigator::openMyList) else entries,
        actions = actions,
        calm = calm,
        onCalm = { prefs?.setCalmMode(it) },
        modifier = modifier,
        bottomInset = bottomInset,
        topActions = topActions,
        spoilers = spoilers,
        onSpoilers = corePrefs?.let { p -> { on: Boolean -> p.setSpoilerProtection(on) } },
        themeSongs = themeSongs,
        onThemeSongs = corePrefs?.let { p -> { on: Boolean -> p.setThemeSongs(on) } },
        youtubeTrailers = youtubeTrailers,
        onYoutubeTrailers = corePrefs?.let { p -> { on: Boolean -> p.setYoutubeTrailers(on) } },
        trailerSound = trailerSound,
        onTrailerSound = corePrefs?.let { p -> { on: Boolean -> p.setTrailerSound(on) } },
        primarySubtitle = primarySubtitle,
        onPrimarySubtitle = corePrefs?.let { p -> { code: String? -> p.setPrimarySubtitleLanguage(code) } },
        secondarySubtitle = secondarySubtitle,
        onSecondarySubtitle = corePrefs?.let { p -> { code: String? -> p.setSecondarySubtitleLanguage(code) } },
        rewindSubtitles = rewindSubtitles,
        onRewindSubtitles = corePrefs?.let { p -> { on: Boolean -> p.setRewindSubtitles(on) } },
        extras = rememberMySideExtras(navigator),
    )
    FeedbackSheets(feedback)
}

/** Min side's wave 4 entries, from the settings (null in previews). */
@Composable
private fun rememberMySideExtras(navigator: io.github.steffenbb.lanterntv.phone.LanternPhoneNavigator): io.github.steffenbb.lanterntv.phone.tabs.MySideExtras? {
    val prefs = io.github.steffenbb.lanterntv.core.extras.ui.rememberExtrasPreferences() ?: return null
    val seasonal by prefs.seasonal.collectAsState()
    val today = remember { java.time.LocalDate.now() }
    return io.github.steffenbb.lanterntv.phone.tabs.MySideExtras(
        year = io.github.steffenbb.lanterntv.core.extras.WrapupOffer.wrappedYear(today),
        lastMonth = io.github.steffenbb.lanterntv.core.extras.WrapupOffer.lastMonth(today),
        onOpen = navigator::openWrapup,
        seasonal = seasonal,
        onSeasonal = prefs::setSeasonal,
    )
}
