package io.github.steffenbb.lanterntv.tv.rows

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.tv.design.HygArtwork
import io.github.steffenbb.lanterntv.tv.design.HygText
import io.github.steffenbb.lanterntv.tv.design.TvType
import io.github.steffenbb.lanterntv.tv.design.TileShape

/** A logo tile's softened light card: keeps dark studio marks legible without harsh dark-room glare. */
internal val LogoCard = Color(0xFFD8D1C5)

/**
 * "Netværk og studier": a studio's or network's logo on a light 16:9 card
 * (the genre tiles' size, inside the 170 dp row rule), "124 titler" under it.
 * Without a logo, the name stands in.
 */
@Composable
internal fun LogoTile(card: Card, rowId: String?, actions: TileActions, modifier: Modifier = Modifier) {
    Column(modifier.width(TvTileSize.logoW), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CardTile(card, rowId, actions, Modifier.size(TvTileSize.logoW, TvTileSize.logoH)) {
            Box(Modifier.fillMaxSize().clip(TileShape).background(LogoCard), contentAlignment = Alignment.Center) {
                val logo = card.logo ?: card.artwork.logo
                if (logo != null) {
                    HygArtwork(
                        logo,
                        null,
                        card.title,
                        Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 18.dp),
                        width = TvTileSize.logoW,
                        height = TvTileSize.logoH,
                        contentScale = ContentScale.Fit,
                        transparent = true,
                    )
                } else {
                    HygText(
                        card.title,
                        TvType.rowTitle.copy(fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                        Color(0xFF1B1712),
                        Modifier.padding(12.dp),
                        maxLines = 2,
                    )
                }
            }
        }
        card.meta.firstOrNull()?.let { HygText(it, TvType.label, LanternColors.textMuted) }
    }
}
