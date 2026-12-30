package io.github.steffenbb.lanterntv.phone.title

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.steffenbb.lanterntv.api.model.BrandRef
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.Row as ApiRow
import io.github.steffenbb.lanterntv.api.model.TitleDetail
import io.github.steffenbb.lanterntv.core.R as CoreR
import io.github.steffenbb.lanterntv.core.data.PlaybackChoice
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.core.ui.TitleMedia
import io.github.steffenbb.lanterntv.phone.ui.Badge
import io.github.steffenbb.lanterntv.phone.ui.Gutter
import io.github.steffenbb.lanterntv.phone.ui.HygImage
import io.github.steffenbb.lanterntv.phone.ui.TileShape
import io.github.steffenbb.lanterntv.phone.ui.Type
import io.github.steffenbb.lanterntv.phone.ui.tileClicks

/** "4K", "Dolby Vision", "Atmos" as small outlined chips. */
@Composable
internal fun FormatChips(formats: List<String>, modifier: Modifier = Modifier) {
    if (formats.isEmpty()) return
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        formats.forEach { format ->
            Text(
                format,
                style = Type.label.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                color = LanternColors.text,
                maxLines = 1,
                modifier = Modifier
                    .border(1.dp, LanternColors.outline, RoundedCornerShape(4.dp))
                    .background(LanternColors.surface2.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

/**
 * "Lyd: Dansk, Engelsk · Undertekster: Dansk +3", or what the person chose.
 * Opens "Lyd og undertekster" when there is something to choose.
 */
@Composable
internal fun TrackLine(detail: TitleDetail, choice: PlaybackChoice?, lang: String, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val text = trackLineText(detail, choice, lang) ?: return
    Row(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .then(if (onClick != null) Modifier.combinedClickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = Type.meta, color = LanternColors.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        if (onClick != null) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = LanternColors.textMuted, modifier = Modifier.size(18.dp))
        }
    }
}

/** The track line's words; null when the title has no track facts. */
@Composable
internal fun trackLineText(detail: TitleDetail, choice: PlaybackChoice?, lang: String): String? {
    val summary = TitleMedia.summary(detail, choice, lang)
    if (summary.isEmpty) return null
    val version = TitleMedia.version(detail, choice)
    val audio = if (choice?.audioIndex != null) {
        TitleMedia.audio(version, choice)?.let { TitleMedia.languageName(it.language, it.label, lang) }
    } else {
        summary.audio.take(3).joinToString(", ") + if (summary.audio.size > 3) " " + stringResource(CoreR.string.hyg_tw_more_count, summary.audio.size - 3) else ""
    }
    val subtitles = when {
        TitleMedia.subtitlesOff(choice) -> stringResource(CoreR.string.hyg_tw_off)
        choice?.subtitleIndex != null -> TitleMedia.subtitle(version, choice)?.label
        summary.subtitle != null -> summary.subtitle + if (summary.moreSubtitles > 0) " " + stringResource(CoreR.string.hyg_tw_more_count, summary.moreSubtitles) else ""
        else -> null
    }
    return listOfNotNull(
        audio?.takeIf { it.isNotBlank() }?.let { stringResource(CoreR.string.hyg_tw_audio_line, it) },
        subtitles?.let { stringResource(CoreR.string.hyg_tw_subtitles_line, it) },
    ).joinToString(" · ").ifBlank { null }
}

/** Studios (films) or networks (series) as tappable logo chips; the name when there is no logo. */
@Composable
internal fun BrandChips(brands: List<BrandRef>, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    if (brands.isEmpty()) return
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        brands.take(6).forEach { brand ->
            val id = brand.id
            val clicks = if (id != null) Modifier.combinedClickable(role = Role.Button, onClickLabel = brand.name, onClick = { onOpen(id) }) else Modifier
            if (brand.logo != null) {
                // Logos are drawn for light backgrounds: a pale plate keeps dark ones readable.
                Box(
                    Modifier
                        .height(32.dp)
                        .clip(RoundedCornerShape(50))
                        .background(androidx.compose.ui.graphics.Color(0xFFD8D1C5))
                        .then(clicks)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    HygImage(brand.logo, null, brand.name, Modifier.height(20.dp).widthIn(min = 24.dp, max = 84.dp), contentScale = ContentScale.Fit, transparent = true, showTitleWhenMissing = true)
                }
            } else {
                Text(
                    brand.name,
                    style = Type.label.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                    color = LanternColors.text,
                    maxLines = 1,
                    modifier = Modifier
                        .height(32.dp)
                        .clip(RoundedCornerShape(50))
                        .background(LanternColors.surface2)
                        .border(1.dp, LanternColors.outline, RoundedCornerShape(50))
                        .then(clicks)
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                )
            }
        }
    }
}

/** The badges a film series row's cards carry (wave contract §2). */
internal object SeriesBadges {
    const val WATCHED = "watched"
    const val CURRENT = "current"
    const val NEXT = "next"
    const val REQUEST = "request"
}

/**
 * "Filmserien Harry Potter · 3 af 8 set": the films in order, scrolled so
 * the next unseen one comes first; seen films carry a tick, the film on
 * screen "Du er her", films not on the server ask to be requested.
 */
@Composable
internal fun FilmSeriesRow(row: ApiRow, onOpen: (Card) -> Unit, modifier: Modifier = Modifier) {
    val items = row.items
    if (items.isEmpty()) return
    val start = (row.focusIndex ?: items.indexOfFirst { SeriesBadges.NEXT in it.badges }.takeIf { it >= 0 } ?: 0).coerceIn(0, items.lastIndex)
    val state = rememberLazyListState(initialFirstVisibleItemIndex = start)
    Column(modifier) {
        Row(Modifier.padding(horizontal = Gutter), verticalAlignment = Alignment.Bottom) {
            Text(row.title, style = Type.rowTitle, color = LanternColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            row.subtitle?.let {
                Spacer(Modifier.width(8.dp))
                Text(it, style = Type.meta, color = LanternColors.textMuted, maxLines = 1)
            }
        }
        Spacer(Modifier.height(LanternSpacing.phoneRowTitleGap))
        LazyRow(
            state = state,
            contentPadding = PaddingValues(horizontal = Gutter),
            horizontalArrangement = Arrangement.spacedBy(LanternSpacing.phoneTileGap),
        ) {
            itemsIndexed(items, key = { _, card -> card.id }) { _, card -> SeriesTile(card, onOpen) }
        }
    }
}

@Composable
private fun SeriesTile(card: Card, onOpen: (Card) -> Unit) {
    val request = SeriesBadges.REQUEST in card.badges
    val current = SeriesBadges.CURRENT in card.badges
    val watched = SeriesBadges.WATCHED in card.badges
    val next = SeriesBadges.NEXT in card.badges
    Column(Modifier.width(112.dp)) {
        Box(
            Modifier
                .size(112.dp, 168.dp)
                .clip(TileShape)
                .background(LanternColors.surface)
                .then(if (current) Modifier.border(2.dp, LanternColors.accent, TileShape) else Modifier)
                .tileClicks(card.title, onClick = { if (!current) onOpen(card) }),
        ) {
            HygImage(card.artwork.poster, card.artwork.thumbHash, card.title, Modifier.fillMaxSize().then(if (request) Modifier.alpha(0.45f) else Modifier))
            when {
                current -> Badge(stringResource(CoreR.string.hyg_tw_you_are_here), Modifier.align(Alignment.TopStart).padding(6.dp), accent = true)
                next -> Badge(stringResource(CoreR.string.hyg_tw_next_badge), Modifier.align(Alignment.TopStart).padding(6.dp), accent = true)
            }
            if (watched) WatchedTick(Modifier.align(Alignment.TopEnd).padding(6.dp))
            if (request) {
                Text(
                    stringResource(CoreR.string.hyg_tw_request),
                    style = Type.label.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                    color = LanternColors.text,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(8.dp)
                        .background(LanternColors.surface2, RoundedCornerShape(50))
                        .border(1.dp, LanternColors.accent, RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(card.title, style = Type.label.copy(fontSize = 12.sp), color = if (request) LanternColors.textMuted else LanternColors.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
        card.year?.let { Text(it.toString(), style = Type.label.copy(fontSize = 11.sp), color = LanternColors.textFaint) }
    }
}

/** The round "Set" tick on stills and posters. */
@Composable
internal fun WatchedTick(modifier: Modifier = Modifier) {
    Box(modifier.size(22.dp).background(LanternColors.success, CircleShape), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Check, stringResource(CoreR.string.hyg_tw_seen_badge), tint = LanternColors.background, modifier = Modifier.size(15.dp))
    }
}

/**
 * An episode still kept from spoiling: blurred where the platform can
 * (Android 12+), always darkened, with a closed-eye mark.
 */
@Composable
internal fun BoxScope.SpoilerCover() {
    Box(Modifier.matchParentSize().background(LanternColors.background.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.VisibilityOff, null, tint = LanternColors.text.copy(alpha = 0.85f), modifier = Modifier.size(22.dp))
    }
}

/** The blur for a spoiler still (a no-op before Android 12, where [SpoilerCover] still hides it). */
internal fun Modifier.spoilerBlur(hidden: Boolean): Modifier = if (hidden) blur(14.dp) else this

/** At least 48 dp tall, for a sheet's rows. */
internal val SheetRowHeight = Modifier.heightIn(min = 48.dp)

/** Ekstramateriale: the server's own trailers, featurettes and scenes, played in the app. */
@Composable
internal fun ExtrasRow(extras: List<io.github.steffenbb.lanterntv.api.model.Extra>, onPlay: (io.github.steffenbb.lanterntv.api.model.Extra) -> Unit) {
    Column {
        Text(stringResource(CoreR.string.hyg_tw_extras), style = Type.rowTitle, color = LanternColors.text, modifier = Modifier.padding(horizontal = Gutter))
        Spacer(Modifier.height(LanternSpacing.phoneRowTitleGap))
        LazyRow(contentPadding = PaddingValues(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(LanternSpacing.phoneTileGap)) {
            itemsIndexed(extras, key = { index, e -> "${e.contentId}:${e.fileId.orEmpty()}:$index" }) { _, extra ->
                val title = extra.title ?: extra.kind
                Column(Modifier.width(200.dp)) {
                    Box(Modifier.size(200.dp, 113.dp).clip(TileShape).background(LanternColors.surface).tileClicks(title, onClick = { onPlay(extra) })) {
                        HygImage(extra.still, extra.thumbHash, title, Modifier.fillMaxSize())
                        extra.durationSeconds?.let { secs ->
                            Badge("%d:%02d".format(secs / 60, secs % 60), Modifier.align(Alignment.BottomEnd).padding(6.dp))
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(title, style = Type.label.copy(fontSize = 12.sp), color = LanternColors.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** "Baseret på bogen": compact card showing the adapted book's cover, title, author and year. */
@Composable
internal fun BookAdaptationCard(book: io.github.steffenbb.lanterntv.api.model.BookAdaptation, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(LanternColors.surface)
            .border(1.dp, LanternColors.textFaint.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!book.cover.isNullOrBlank()) {
            HygImage(
                book.cover,
                null,
                book.title,
                Modifier.size(44.dp, 64.dp).clip(RoundedCornerShape(6.dp)).background(LanternColors.surface2),
            )
        } else {
            Box(
                Modifier.size(44.dp, 64.dp).clip(RoundedCornerShape(6.dp)).background(LanternColors.surface2),
                contentAlignment = Alignment.Center,
            ) {
                Text("B", style = Type.rowTitle, color = LanternColors.accent)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(CoreR.string.hyg_based_on_book),
                style = Type.label.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                color = LanternColors.accent,
            )
            Text(
                book.title,
                style = Type.body.copy(fontWeight = FontWeight.SemiBold),
                color = LanternColors.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val detailLine = listOfNotNull(
                book.author?.takeIf { it.isNotBlank() }?.let { stringResource(CoreR.string.hyg_book_by, it) },
                book.year?.toString(),
            ).joinToString(" · ")
            if (detailLine.isNotEmpty()) {
                Text(
                    detailLine,
                    style = Type.meta,
                    color = LanternColors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
