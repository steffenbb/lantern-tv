package io.github.steffenbb.lanterntv.tv.search

import io.github.steffenbb.lanterntv.tv.design.hygFocusRestorer

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.core.R
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.core.ui.SearchUiState
import io.github.steffenbb.lanterntv.tv.design.HygArtwork
import io.github.steffenbb.lanterntv.tv.design.HygText
import io.github.steffenbb.lanterntv.tv.design.LocalHygStartInset
import io.github.steffenbb.lanterntv.tv.design.TvType
import io.github.steffenbb.lanterntv.tv.rows.CardTile
import io.github.steffenbb.lanterntv.tv.rows.HygRow
import io.github.steffenbb.lanterntv.tv.rows.TileActions
import io.github.steffenbb.lanterntv.tv.rows.metaLine
import io.github.steffenbb.lanterntv.tv.rows.MatchPill

/** The row id the top result reports under. */
const val TopResultRowId = "search:top"

/**
 * Universal search: the top match large, then the server's sections in its
 * order (people as round photos, "Film med …", titles, film series, genres
 * that open the catalog), then what can be requested. Each section is a row
 * flush with the results column.
 */
@Composable
internal fun UniversalResults(state: SearchUiState, actions: TileActions, callbacks: SearchCallbacks, requests: Row?) {
    CompositionLocalProvider(LocalHygStartInset provides -LanternSpacing.tvSafeHorizontal) {
        LazyColumn(
            Modifier.fillMaxSize().hygFocusRestorer().focusGroup(),
            contentPadding = PaddingValues(bottom = 60.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            state.resultsFor?.let { text ->
                item(key = "for", contentType = "for") {
                    HygText(stringResource(io.github.steffenbb.lanterntv.tv.R.string.hyg_tv_results_for, text), TvType.rowTitle, LanternColors.textMuted)
                }
            }
            state.top?.let { top ->
                item(key = "top:" + top.id, contentType = "top") { TopResult(top, actions) }
            }
            items(state.sections, key = { it.id }, contentType = { it.style }) { row ->
                HygRow(row, actions, onVisible = callbacks.onSectionVisible)
            }
            if (requests != null) {
                item(key = "requests", contentType = "requests") { HygRow(requests, actions) }
            }
        }
    }
}

/** The best match: a person with a round photo, or a title with its backdrop, beside the name. */
@Composable
internal fun TopResult(card: Card, actions: TileActions, modifier: Modifier = Modifier) {
    Column(modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HygText(stringResource(R.string.hyg_w_top_result), TvType.rowTitle)
        CardTile(card, TopResultRowId, actions, Modifier.padding(start = 2.dp), corner = 16.dp) { focused ->
            Row(
                Modifier
                    .width(440.dp)
                    .background(if (focused) LanternColors.surface2 else LanternColors.surface, RoundedCornerShape(16.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (card.kind == CardKind.PERSON) {
                    HygArtwork(card.artwork.poster, card.artwork.thumbHash, card.title, Modifier.size(88.dp).clip(CircleShape), width = 88.dp)
                } else {
                    HygArtwork(
                        card.artwork.backdrop ?: card.artwork.still ?: card.artwork.poster,
                        card.artwork.thumbHash,
                        card.title,
                        Modifier.size(156.dp, 88.dp).clip(RoundedCornerShape(10.dp)),
                        width = 156.dp,
                        height = 88.dp,
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    HygText(card.title, TvType.headline.copy(fontWeight = FontWeight.SemiBold), maxLines = 2)
                    // The match as its own pill, so it is never the part the line cuts off.
                    val meta = if (card.kind == CardKind.PERSON) card.meta.joinToString(" · ").ifBlank { null } else metaLine(card, includeMatch = false).ifBlank { null }
                    meta?.let { HygText(it, TvType.meta, LanternColors.textMuted, maxLines = 1) }
                    card.match?.takeIf { card.kind != CardKind.PERSON }?.let { MatchPill(it) }
                }
            }
        }
    }
}
