package io.github.steffenbb.lanterntv.phone.request

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.core.R as CoreR
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.ui.LanternRequestViewModel
import io.github.steffenbb.lanterntv.core.ui.RequestStage
import io.github.steffenbb.lanterntv.core.ui.RequestUiState
import io.github.steffenbb.lanterntv.phone.LocalLanternNavigator
import io.github.steffenbb.lanterntv.phone.R
import io.github.steffenbb.lanterntv.phone.ui.ErrorState
import io.github.steffenbb.lanterntv.phone.ui.Gutter
import io.github.steffenbb.lanterntv.phone.ui.HygImage
import io.github.steffenbb.lanterntv.phone.ui.PrimaryButton
import io.github.steffenbb.lanterntv.phone.ui.ScrimIconButton
import io.github.steffenbb.lanterntv.phone.ui.Skeleton
import io.github.steffenbb.lanterntv.phone.ui.Type
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * "Ønsk den" for a title the server does not have (request cards on "Nyt og
 * kommende", the film series row, search): Lantern's own page over the
 * app's request service. [type] is "movie" or "tv".
 */
@Composable
fun LanternPhoneRequest(type: String, tmdbId: Int, modifier: Modifier = Modifier, bottomInset: Dp = 0.dp) {
    val navigator = LocalLanternNavigator.current
    val vm = koinViewModel<LanternRequestViewModel>(key = "lantern-request-$type-$tmdbId") { parametersOf(type, tmdbId) }
    val state by vm.state.collectAsState()
    PhoneRequestContent(
        state,
        onBack = navigator::back,
        onRequest = vm::request,
        onOpen = { id -> navigator.openTitle(id) },
        onRetry = vm::load,
        modifier = modifier,
        bottomInset = bottomInset,
    )
}

@Composable
fun PhoneRequestContent(
    state: RequestUiState,
    onBack: () -> Unit,
    onRequest: () -> Unit,
    onOpen: (String) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
) {
    Box(modifier.fillMaxSize().background(LanternColors.background)) {
        when {
            state.failed -> ErrorState(null, onRetry, Modifier.fillMaxSize())
            else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = bottomInset + 32.dp)) {
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 11f)) {
                    if (state.loading) {
                        Skeleton(Modifier.fillMaxSize(), RoundedCornerShape(0.dp))
                    } else {
                        HygImage(state.backdrop ?: state.poster, null, state.title, Modifier.fillMaxSize())
                    }
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(0f to LanternColors.scrim.copy(alpha = 0.45f), 0.3f to Color.Transparent, 1f to LanternColors.background),
                        ),
                    )
                }
                Row(Modifier.padding(horizontal = Gutter), verticalAlignment = Alignment.Bottom) {
                    HygImage(state.poster, null, state.title, Modifier.size(96.dp, 144.dp).clip(RoundedCornerShape(10.dp)).background(LanternColors.surface))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(state.title, style = Type.headline, color = LanternColors.text, maxLines = 3)
                        state.year?.let { Text(it.toString(), style = Type.meta, color = LanternColors.textMuted) }
                    }
                }
                Spacer(Modifier.height(16.dp))
                if (!state.loading) {
                    Text(
                        stringResource(stageText(state.stage)),
                        style = Type.meta.copy(fontWeight = FontWeight.SemiBold),
                        color = if (state.stage == RequestStage.AVAILABLE) LanternColors.success else LanternColors.accent,
                        modifier = Modifier.padding(horizontal = Gutter),
                    )
                    state.reason?.takeIf { state.stage == RequestStage.UNAVAILABLE || state.stage == RequestStage.REQUESTABLE }?.let {
                        Text(it, style = Type.meta, color = LanternColors.textMuted, modifier = Modifier.padding(horizontal = Gutter, vertical = 4.dp))
                    }
                    Spacer(Modifier.height(14.dp))
                    when (state.stage) {
                        RequestStage.REQUESTABLE -> PrimaryButton(
                            stringResource(CoreR.string.hyg_tw_request_it),
                            Icons.Rounded.AddCircleOutline,
                            onClick = onRequest,
                            enabled = !state.sending,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = Gutter),
                            height = 48.dp,
                        )
                        RequestStage.AVAILABLE -> state.libraryContentId?.let { id ->
                            PrimaryButton(
                                stringResource(CoreR.string.hyg_tw_open_title),
                                Icons.Rounded.PlayArrow,
                                onClick = { onOpen(id) },
                                modifier = Modifier.fillMaxWidth().padding(horizontal = Gutter),
                                height = 48.dp,
                            )
                        }
                        else -> Unit
                    }
                    state.overview?.let {
                        Spacer(Modifier.height(16.dp))
                        Text(it, style = Type.body, color = LanternColors.text.copy(alpha = 0.92f), modifier = Modifier.padding(horizontal = Gutter))
                    }
                }
            }
        }
        Box(Modifier.statusBarsPadding().padding(12.dp)) {
            ScrimIconButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.hyg_ph_back), onBack)
        }
    }
}

internal fun stageText(stage: RequestStage): Int = when (stage) {
    RequestStage.REQUESTABLE -> CoreR.string.hyg_tw_not_on_server
    RequestStage.PENDING -> CoreR.string.hyg_tw_request_pending
    RequestStage.COMING -> CoreR.string.hyg_tw_request_coming
    RequestStage.AVAILABLE -> CoreR.string.hyg_tw_request_available
    RequestStage.UNAVAILABLE -> CoreR.string.hyg_tw_request_unavailable
}
