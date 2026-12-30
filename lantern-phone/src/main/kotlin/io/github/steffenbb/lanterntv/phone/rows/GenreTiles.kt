package io.github.steffenbb.lanterntv.phone.rows

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.core.R as CoreR
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.phone.logic.GenreRowLogic
import io.github.steffenbb.lanterntv.phone.ui.Gutter
import io.github.steffenbb.lanterntv.phone.ui.HygImage
import io.github.steffenbb.lanterntv.phone.ui.TileShape
import io.github.steffenbb.lanterntv.phone.ui.Type

private val GenreTileWidth = 168.dp
private val GenreTileHeight = 94.dp

/**
 * The Film/Serier genres row: a header with "Alle film (N)", then genre
 * tiles (16:9, backdrop and name) in two lines that scroll sideways. Every
 * tile opens the catalog grid with its genre chosen.
 */
@Composable
fun GenreTilesRow(row: Row, actions: RowActions, modifier: Modifier = Modifier) {
    val all = GenreRowLogic.allCard(row)
    val genres = GenreRowLogic.genreCards(row)
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = Gutter, end = Gutter - 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                row.title.ifBlank { stringResource(CoreR.string.hyg_genres) },
                style = Type.rowTitle,
                color = LanternColors.text,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (all != null) AllCatalogLink(all) { actions.open(all, row, null) }
        }
        Spacer(Modifier.height(LanternSpacing.phoneRowTitleGap))
        val lines = if (genres.size > 4) 2 else 1
        val gap = LanternSpacing.phoneTileGap
        LazyHorizontalGrid(
            rows = GridCells.Fixed(lines),
            contentPadding = PaddingValues(horizontal = Gutter),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap),
            modifier = Modifier
                .fillMaxWidth()
                .height(GenreTileHeight * lines + gap * (lines - 1)),
        ) {
            items(genres, key = { it.id }, contentType = { "genre" }) { card ->
                GenreTile(card, onClick = { actions.open(card, row, null) })
            }
        }
    }
}

/** "Alle film (1.204) ›" beside the genres title. */
@Composable
private fun AllCatalogLink(card: Card, onClick: () -> Unit) {
    val count = GenreRowLogic.count(card)
    val label = if (count != null) "${card.title} (${formatCount(count)})" else card.title
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(LanternColors.accent.copy(alpha = 0.14f))
            .border(1.dp, LanternColors.accent.copy(alpha = 0.45f), RoundedCornerShape(50))
            .semantics { contentDescription = label }
            .combinedClickable(role = Role.Button, onClick = onClick)
            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.GridView, null, tint = LanternColors.accent, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = Type.label.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = LanternColors.accent, maxLines = 1)
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = LanternColors.accent, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun GenreTile(card: Card, onClick: () -> Unit) {
    val tint = LanternColors.ambient(card.artwork.color)
    val count = GenreRowLogic.count(card)
    Box(
        Modifier
            .size(GenreTileWidth, GenreTileHeight)
            .clip(TileShape)
            .background(tint)
            .semantics { contentDescription = card.title }
            .combinedClickable(role = Role.Button, onClick = onClick),
    ) {
        HygImage(card.artwork.backdrop, card.artwork.thumbHash, null, Modifier.fillMaxSize(), showTitleWhenMissing = false, transparent = true)
        // The genre's colour from the left, so the name reads on any backdrop.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to LanternColors.background.copy(alpha = 0.86f),
                        0.55f to LanternColors.background.copy(alpha = 0.35f),
                        1f to Color.Transparent,
                    ),
                ),
        )
        Box(
            Modifier
                .fillMaxSize()
                .border(1.dp, LanternColors.text.copy(alpha = 0.08f), TileShape),
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text(
                card.title,
                style = Type.rowTitle.copy(fontSize = 17.sp, lineHeight = 20.sp),
                color = LanternColors.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (count != null) {
                Text(formatCount(count), style = Type.label, color = LanternColors.textMuted, maxLines = 1)
            }
        }
    }
}

/** 1204 → "1.204" (Danish thousands). */
internal fun formatCount(count: Int): String =
    count.toString().reversed().chunked(3).joinToString(".").reversed()
