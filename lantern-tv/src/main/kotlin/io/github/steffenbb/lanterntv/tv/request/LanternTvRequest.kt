package io.github.steffenbb.lanterntv.tv.request

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.steffenbb.lanterntv.core.R
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.ui.LanternRequestViewModel
import io.github.steffenbb.lanterntv.core.ui.RequestStage
import io.github.steffenbb.lanterntv.core.ui.RequestUiState
import io.github.steffenbb.lanterntv.tv.LocalLanternTvNavigator
import io.github.steffenbb.lanterntv.tv.common.HygErrorState
import io.github.steffenbb.lanterntv.tv.design.HygArtwork
import io.github.steffenbb.lanterntv.tv.design.HygButton
import io.github.steffenbb.lanterntv.tv.design.HygButtonKind
import io.github.steffenbb.lanterntv.tv.design.HygText
import io.github.steffenbb.lanterntv.tv.design.TvType
import kotlinx.coroutines.delay
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * "Ønsk den" on TV: a title the server does not have, asked for through the
 * app's request service, drawn by Lantern. [type] is "movie" or "tv".
 */
@Composable
fun LanternTvRequestScreen(type: String, tmdbId: Int) {
    val navigator = LocalLanternTvNavigator.current
    val vm = koinViewModel<LanternRequestViewModel>(key = "lantern-request:$type:$tmdbId") { parametersOf(type, tmdbId) }
    val state by vm.state.collectAsStateWithLifecycle()
    BackHandler { navigator.back() }
    LanternTvRequestContent(state, onRequest = vm::request, onOpen = navigator::openTitle, onRetry = vm::load)
}

@Composable
fun LanternTvRequestContent(state: RequestUiState, onRequest: () -> Unit, onOpen: (String) -> Unit, onRetry: () -> Unit) {
    val action = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().background(LanternColors.background)) {
        if (state.failed) {
            HygErrorState(ApiFailure.Network(), onRetry)
            return@Box
        }
        HygArtwork(state.backdrop, null, null, Modifier.fillMaxSize(), width = 960.dp, height = 540.dp, showTitleFallback = false)
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(0f to LanternColors.scrim.copy(alpha = 0.94f), 0.5f to LanternColors.scrim.copy(alpha = 0.7f), 0.85f to LanternColors.scrim.copy(alpha = 0.2f)),
            ),
        )
        Row(
            Modifier.align(Alignment.CenterStart).padding(horizontal = LanternSpacing.tvSafeHorizontal),
            horizontalArrangement = Arrangement.spacedBy(28.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HygArtwork(state.poster, null, state.title, Modifier.size(180.dp, 270.dp).clip(RoundedCornerShape(12.dp)), width = 180.dp)
            Column(Modifier.widthIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HygText(state.title, TvType.headline, maxLines = 2)
                state.year?.let { HygText(it.toString(), TvType.meta, LanternColors.textMuted) }
                if (!state.loading) {
                    HygText(
                        stringResource(
                            when (state.stage) {
                                RequestStage.REQUESTABLE -> R.string.hyg_tw_not_on_server
                                RequestStage.PENDING -> R.string.hyg_tw_request_pending
                                RequestStage.COMING -> R.string.hyg_tw_request_coming
                                RequestStage.AVAILABLE -> R.string.hyg_tw_request_available
                                RequestStage.UNAVAILABLE -> R.string.hyg_tw_request_unavailable
                            },
                        ),
                        TvType.meta.copy(fontWeight = FontWeight.SemiBold),
                        if (state.stage == RequestStage.AVAILABLE) LanternColors.success else LanternColors.accent,
                    )
                    state.reason?.takeIf { state.stage == RequestStage.UNAVAILABLE }?.let { HygText(it, TvType.label, LanternColors.textMuted, maxLines = 3) }
                    state.overview?.let { HygText(it, TvType.body, LanternColors.textMuted, maxLines = 5) }
                    when (state.stage) {
                        RequestStage.REQUESTABLE -> HygButton(
                            stringResource(R.string.hyg_tw_request_it),
                            onClick = onRequest,
                            icon = Icons.Rounded.AddCircleOutline,
                            kind = HygButtonKind.Primary,
                            modifier = Modifier.focusRequester(action),
                            previewKey = "request:it",
                        )
                        RequestStage.AVAILABLE -> state.libraryContentId?.let { id ->
                            HygButton(
                                stringResource(R.string.hyg_tw_open_title),
                                onClick = { onOpen(id) },
                                icon = Icons.Rounded.PlayArrow,
                                kind = HygButtonKind.Primary,
                                modifier = Modifier.focusRequester(action),
                                previewKey = "request:open",
                            )
                        }
                        else -> Unit
                    }
                }
            }
        }
    }
    if (!LocalInspectionMode.current) {
        LaunchedEffect(state.stage, state.loading) {
            repeat(8) {
                delay(32)
                if (runCatching { action.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            }
        }
    }
}
