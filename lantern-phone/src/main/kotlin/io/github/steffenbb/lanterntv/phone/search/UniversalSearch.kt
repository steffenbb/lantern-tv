package io.github.steffenbb.lanterntv.phone.search

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.core.R as CoreR
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.core.ui.SearchUiState
import io.github.steffenbb.lanterntv.phone.rows.LanternRow
import io.github.steffenbb.lanterntv.phone.rows.RowActions
import io.github.steffenbb.lanterntv.phone.ui.Gutter
import io.github.steffenbb.lanterntv.phone.ui.HygImage
import io.github.steffenbb.lanterntv.phone.ui.TileShape
import io.github.steffenbb.lanterntv.phone.ui.Type
import io.github.steffenbb.lanterntv.phone.ui.sharedKey

/**
 * Universal search: "Mente du …?", the top match large, then the server's
 * sections in order (people as round photos opening their page, "Film med
 * …", titles, film series, genres that open the catalog).
 */
@Composable
internal fun UniversalResults(state: SearchUiState, actions: SearchActions, rowActions: RowActions, bottomInset: Dp) {
    LazyColumn(
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomInset + 32.dp),
        verticalArrangement = Arrangement.spacedBy(LanternSpacing.phoneRowGap),
        modifier = Modifier.fillMaxSize(),
    ) {
        state.suggestion?.let { suggestion ->
            item(key = "suggestion") {
                Text(
                    stringResource(CoreR.string.hyg_did_you_mean, suggestion),
                    style = Type.body,
                    color = LanternColors.accent,
                    modifier = Modifier
                        .padding(horizontal = Gutter)
                        .clip(RoundedCornerShape(8.dp))
                        .combinedClickable(role = Role.Button, onClick = actions::useSuggestion)
                        .padding(vertical = 6.dp),
                )
            }
        }
        state.top?.let { top -> item(key = "top:" + top.id) { TopResult(top, rowActions) } }
        items(state.sections, key = { it.id }, contentType = { it.style }) { row -> LanternRow(row, rowActions) }
        if (state.requestable.isNotEmpty() && state.mode == io.github.steffenbb.lanterntv.core.data.SearchMode.TYPED) {
            item(key = "search:requests") {
                LanternRow(
                    io.github.steffenbb.lanterntv.api.model.Row(
                        id = "search:requests",
                        kind = "requests",
                        style = io.github.steffenbb.lanterntv.api.model.Style.POSTER,
                        title = stringResource(CoreR.string.hyg_search_not_in_silo),
                        items = state.requestable,
                        browsable = false,
                    ),
                    rowActions,
                )
            }
        }
    }
}

@Composable
private fun TopResult(card: Card, actions: RowActions) {
    val key = sharedKey(card.id, "search-top")
    Column(Modifier.padding(horizontal = Gutter)) {
        Text(stringResource(CoreR.string.hyg_w_top_result), style = Type.rowTitle, color = LanternColors.text)
        Spacer(Modifier.size(LanternSpacing.phoneRowTitleGap))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(TileShape)
                .background(LanternColors.surface)
                .combinedClickable(role = Role.Button, onClick = { actions.open(card, null, key) }, onLongClick = { actions.longPress(card, null) })
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (card.kind == CardKind.PERSON) {
                Box(Modifier.size(72.dp).clip(CircleShape).background(LanternColors.surface2)) {
                    HygImage(card.artwork.poster, card.artwork.thumbHash, card.title, Modifier.fillMaxSize())
                }
            } else {
                HygImage(card.artwork.poster, card.artwork.thumbHash, card.title, Modifier.size(64.dp, 96.dp).clip(RoundedCornerShape(8.dp)))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(card.title, style = Type.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = LanternColors.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val meta = listOfNotNull(card.year?.toString()) + card.meta
                if (meta.isNotEmpty()) Text(meta.joinToString(" · "), style = Type.meta, color = LanternColors.textMuted, maxLines = 1)
                card.match?.takeIf { it > 0 }?.let { pct ->
                    Spacer(Modifier.size(4.dp))
                    Text(
                        "$pct% match",
                        style = Type.meta.copy(fontWeight = FontWeight.SemiBold),
                        color = LanternColors.accent,
                        maxLines = 1,
                    )
                }
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = LanternColors.textMuted)
        }
    }
}
