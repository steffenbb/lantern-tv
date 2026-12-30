package io.github.steffenbb.lanterntv.tv.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.core.R
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.ui.LanternLabels
import io.github.steffenbb.lanterntv.tv.design.HygButton
import io.github.steffenbb.lanterntv.tv.design.HygText
import io.github.steffenbb.lanterntv.tv.design.PillShape
import io.github.steffenbb.lanterntv.tv.design.TvType
import kotlinx.coroutines.delay

/** A calm one-line error with "Prøv igen"; never a blank screen. */
@Composable
fun HygErrorState(
    failure: ApiFailure,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    claimFocus: Boolean = true,
) {
    val requester = focusRequester ?: androidx.compose.runtime.remember { FocusRequester() }
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
            HygText(stringResource(LanternLabels.failure(failure)), TvType.rowTitle)
            HygButton(
                stringResource(R.string.hyg_retry),
                onClick = onRetry,
                icon = Icons.Rounded.Refresh,
                modifier = Modifier.focusRequester(requester),
                previewKey = "retry",
            )
        }
    }
    if (claimFocus) {
        LaunchedEffect(failure) {
            repeat(5) {
                if (runCatching { requester.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
                delay(32)
            }
        }
    }
}

/** "Skjult: Borgen · Fortryd", for five seconds after "Ikke for mig" or "Færre som denne række". */
@Composable
fun UndoPill(
    text: String,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    Row(
        modifier
            .background(LanternColors.surface2, PillShape)
            .border(1.dp, LanternColors.outline, PillShape)
            .padding(start = 24.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        HygText(text, TvType.meta)
        HygButton(
            stringResource(R.string.hyg_undo),
            onClick = onUndo,
            icon = Icons.Rounded.Undo,
            modifier = if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier,
            previewKey = "undo",
        )
    }
}
