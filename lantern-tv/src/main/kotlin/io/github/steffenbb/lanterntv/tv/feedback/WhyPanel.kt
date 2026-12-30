package io.github.steffenbb.lanterntv.tv.feedback

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.steffenbb.lanterntv.api.model.WhyTitle
import io.github.steffenbb.lanterntv.core.R
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.format.LanternFormat
import io.github.steffenbb.lanterntv.core.ui.LanternLabels
import io.github.steffenbb.lanterntv.core.ui.LanternWhyViewModel
import io.github.steffenbb.lanterntv.core.ui.WhyUiState
import io.github.steffenbb.lanterntv.tv.R as TvR
import io.github.steffenbb.lanterntv.tv.design.HygArtwork
import io.github.steffenbb.lanterntv.tv.design.HygText
import io.github.steffenbb.lanterntv.tv.design.PillShape
import io.github.steffenbb.lanterntv.tv.design.TvType
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** "Hvorfor?" for [contentId], from [LanternWhyViewModel]. */
@Composable
fun WhyPanelRoute(contentId: String) {
    val vm = koinViewModel<LanternWhyViewModel>(key = "why:$contentId") { parametersOf(contentId) }
    val state by vm.state.collectAsStateWithLifecycle()
    WhyPanelContent(state)
}

/** Match %, up to five reasons, the liked title it is like, friends and the one AI sentence. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WhyPanelContent(state: WhyUiState) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        HygText(stringResource(R.string.hyg_why_title), TvType.rowTitle)
        val why = state.why
        when {
            why == null && state.loading -> {
                repeat(3) { i ->
                    Box(
                        Modifier
                            .fillMaxWidth(if (i == 2) 0.6f else 1f)
                            .height(18.dp)
                            .background(LanternColors.surface2, RoundedCornerShape(6.dp)),
                    )
                }
            }
            why == null -> state.failure?.let { HygText(stringResource(LanternLabels.failure(it)), TvType.body, LanternColors.textMuted, maxLines = 3) }
            else -> {
                why.match?.let { match ->
                    HygText(
                        stringResource(R.string.hyg_match, match),
                        TvType.headline,
                        if (match >= 85) LanternColors.success else LanternColors.accent,
                    )
                }
                when {
                    why.sentence != null -> HygText(why.sentence!!, TvType.body.copy(fontStyle = FontStyle.Italic), maxLines = 5)
                    state.sentenceLoading -> HygText(stringResource(TvR.string.hyg_tv_ai_loading), TvType.label, LanternColors.textFaint)
                }
                if (why.points.isNotEmpty()) {
                    HygText(stringResource(TvR.string.hyg_tv_why_points), TvType.label, LanternColors.textMuted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        why.points.take(5).forEach { point ->
                            Box(
                                Modifier
                                    .background(LanternColors.surface2, PillShape)
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                            ) { HygText(point, TvType.label) }
                        }
                    }
                }
                why.like?.let { WhyTitleLine(it, stringResource(R.string.hyg_why_like, it.title)) }
                why.also?.let { WhyTitleLine(it, stringResource(R.string.hyg_why_also, it.title)) }
                why.friends?.let { friends ->
                    val text = stringResource(R.string.hyg_why_friends, LanternFormat.score(friends.average) ?: "")
                    Column {
                        HygText(text, TvType.body, maxLines = 2)
                        if (friends.names.isNotEmpty()) {
                            HygText(friends.names.take(4).joinToString(", "), TvType.label, LanternColors.textMuted)
                        }
                    }
                }
                if (why.picked) HygText(stringResource(R.string.hyg_why_picked), TvType.label.copy(fontWeight = FontWeight.SemiBold), LanternColors.accent)
            }
        }
    }
}

@Composable
private fun WhyTitleLine(title: WhyTitle, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        HygArtwork(title.poster, null, title.title, Modifier.size(36.dp, 54.dp).clip(RoundedCornerShape(6.dp)), width = 36.dp, showTitleFallback = false)
        HygText(text, TvType.body, maxLines = 3, modifier = Modifier.weight(1f))
    }
}
