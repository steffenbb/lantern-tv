package io.github.steffenbb.lanterntv.tv.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.core.design.LanternColors
import org.siloserver.silo.common.ui.components.ThumbhashImage

/**
 * Artwork drawn at the size it is shown: the image when there is one, its
 * ThumbHash while it loads, else a flat `surface` tile with [title].
 */
@Composable
internal fun HygArtwork(
    url: String?,
    thumbHash: String?,
    title: String?,
    modifier: Modifier = Modifier,
    width: Dp? = null,
    /** The drawn height, with [width]: the picture is decoded for width × height, not a square. */
    height: Dp? = null,
    contentScale: ContentScale = ContentScale.Crop,
    crossfadeMs: Int = 200,
    transparent: Boolean = false,
    showTitleFallback: Boolean = true,
    alignment: Alignment = Alignment.Center,
) {
    if (url.isNullOrBlank() && thumbHash.isNullOrBlank()) {
        if (transparent) return
        Box(modifier.background(LanternColors.surface), contentAlignment = Alignment.Center) {
            if (showTitleFallback && !title.isNullOrBlank()) {
                androidx.compose.foundation.text.BasicText(
                    text = title,
                    modifier = Modifier.padding(10.dp),
                    style = fallbackTitleStyle(title),
                    maxLines = 4,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
        }
        return
    }
    val density = LocalDensity.current
    val decode = width?.let { with(density) { it.roundToPx() } }
    val decodeHeight = if (decode != null) height?.let { with(density) { it.roundToPx() } } else null
    // Snapshot tests capture one frame: no fade there.
    val fade = if (androidx.compose.ui.platform.LocalInspectionMode.current) 0 else crossfadeMs
    Box(modifier.background(if (transparent) androidx.compose.ui.graphics.Color.Transparent else LanternColors.surface)) {
        ThumbhashImage(
            url = url,
            thumbhash = thumbHash,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = contentScale,
            alignment = alignment,
            transparent = transparent,
            decodeSizePx = decode,
            decodeHeightPx = decodeHeight,
            crossfadeMillis = fade,
        )
    }
}

/**
 * The name on a tile without a picture: breaks between words (and at
 * Danish syllables when a word must break, with a hyphen), smaller when one
 * word is long ("Ålborg-drømme"), so no word is split mid-letter.
 */
internal fun fallbackTitleStyle(title: String): androidx.compose.ui.text.TextStyle {
    val longest = title.split(' ', '-', '/').maxOfOrNull { it.length } ?: 0
    val base = TvType.label
    return base.copy(
        color = LanternColors.textMuted,
        textAlign = TextAlign.Center,
        fontSize = if (longest > 11) base.fontSize * 0.86f else base.fontSize,
        hyphens = androidx.compose.ui.text.style.Hyphens.Auto,
        lineBreak = androidx.compose.ui.text.style.LineBreak.Heading,
        localeList = androidx.compose.ui.text.intl.LocaleList.current,
    )
}
