package io.github.steffenbb.lanterntv.phone.search

import io.github.steffenbb.lanterntv.phone.go
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.core.data.SearchMode
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import io.github.steffenbb.lanterntv.core.ui.LanternSearchViewModel
import io.github.steffenbb.lanterntv.phone.LocalLanternNavigator
import io.github.steffenbb.lanterntv.phone.feedback.FeedbackSheets
import io.github.steffenbb.lanterntv.phone.feedback.rememberFeedbackController
import io.github.steffenbb.lanterntv.phone.home.ScreenRowActions
import org.koin.compose.viewmodel.koinViewModel

/** Søg, bound to its view model. [initialMood] opens it in mood mode with that text sent. */
@Composable
fun LanternPhoneSearch(
    modifier: Modifier = Modifier,
    initialMood: String? = null,
    showBack: Boolean = true,
    bottomInset: Dp = 0.dp,
) {
    val navigator = LocalLanternNavigator.current
    val viewModel = koinViewModel<LanternSearchViewModel>(key = "lantern-search")
    val state by viewModel.state.collectAsState()
    val feedback = rememberFeedbackController()

    LaunchedEffect(viewModel) { viewModel.refreshRecent() }

    var moodSent by rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    LaunchedEffect(initialMood) {
        if (!initialMood.isNullOrBlank() && !moodSent) {
            moodSent = true
            viewModel.setMode(SearchMode.MOOD)
            viewModel.setText(initialMood)
            viewModel.submit()
        }
    }

    // Voice search: the system's speech recogniser (RecognizerIntent), no permission of our own needed.
    val context = androidx.compose.ui.platform.LocalContext.current
    val voiceAvailable = remember(context) { VoiceSearch.available(context) }
    val voiceLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
    ) { result -> VoiceSearch.text(result.resultCode, result.data)?.let(viewModel::setText) }
    val voicePrompt = androidx.compose.ui.res.stringResource(io.github.steffenbb.lanterntv.core.R.string.hyg_w_voice)
    val actions = remember(viewModel, navigator, voiceAvailable) {
        object : SearchActions {
            override val voiceAvailable: Boolean get() = voiceAvailable
            override fun voice() {
                runCatching { voiceLauncher.launch(VoiceSearch.intent(voicePrompt)) }
            }
            override fun back() = navigator.back()
            override fun setText(text: String) = viewModel.setText(text)
            override fun setMode(mode: SearchMode) = viewModel.setMode(mode)
            override fun setMoodType(type: String?) {
                viewModel.setMoodType(type)
                if (viewModel.state.value.mode == SearchMode.MOOD && viewModel.state.value.text.isNotBlank()) viewModel.submit()
            }
            override fun submit() {
                viewModel.submit()
            }
            override fun useSuggestion() = viewModel.useSuggestion()
            override fun openSuggestion(suggestion: io.github.steffenbb.lanterntv.api.model.SearchSuggestion) {
                navigator.go(viewModel.openSuggestion(suggestion))
            }
            override fun pick(text: String, mode: SearchMode) {
                viewModel.setMode(mode)
                viewModel.setText(text)
                if (mode == SearchMode.MOOD) viewModel.submit()
            }
            override fun removeMoodChip(chip: io.github.steffenbb.lanterntv.api.model.MoodChip) {
                viewModel.removeMoodChip(chip)
            }
        }
    }
    val rowActions = remember(viewModel, navigator, feedback) {
        ScreenRowActions(
            navigator,
            feedback,
            openCard = { card, rowId ->
                viewModel.open(card, rowId ?: LanternSearchViewModel.ROW)
            },
            openRow = { row -> NavIntent.OpenRow(row.id, null) },
            report = { rowId, ids -> if (rowId != null) viewModel.onVisible(rowId, ids) else viewModel.onVisible(ids) },
        )
    }
    PhoneSearchContent(
        state = state,
        recent = state.recent,
        actions = actions,
        rowActions = rowActions,
        modifier = modifier,
        showBack = showBack,
        autoFocus = initialMood.isNullOrBlank(),
        snackbar = feedback.snackbar,
        bottomInset = bottomInset,
    )
    FeedbackSheets(feedback)
}

/** The system speech recogniser behind the search field's microphone. */
internal object VoiceSearch {
    fun intent(prompt: String): android.content.Intent =
        android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
            .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, prompt)
            .putExtra(android.speech.RecognizerIntent.EXTRA_MAX_RESULTS, 1)

    fun available(context: android.content.Context): Boolean =
        runCatching { context.packageManager.queryIntentActivities(intent(""), 0).isNotEmpty() }.getOrDefault(false)

    /** The words heard, or null (cancelled, nothing heard). */
    fun text(resultCode: Int, data: android.content.Intent?): String? {
        if (resultCode != android.app.Activity.RESULT_OK) return null
        return data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.takeIf { it.isNotBlank() }
    }
}
