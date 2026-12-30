package io.github.steffenbb.lanterntv.phone.discovery

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.core.R as CoreR
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.media.PreviewSource
import io.github.steffenbb.lanterntv.core.media.TrailerPreviews
import io.github.steffenbb.lanterntv.core.media.YouTubePreview
import io.github.steffenbb.lanterntv.phone.ui.HygImage
import io.github.steffenbb.lanterntv.phone.ui.Type
import kotlinx.coroutines.launch

/**
 * Full-screen vertical trailer/clip feed on Phone's "Nyt og kommende" tab.
 * Reuses [YouTubePreview], [HygImage], and Lantern's surface/accent tokens,
 * with 3 quick overlay actions: Se nu, Tilføj til liste, Ikke for mig.
 */
@Composable
fun PhoneTrailerFeedDialog(
    cards: List<Card>,
    onWatch: (Card) -> Unit,
    onAddToList: (Card) -> Unit,
    onNotForMe: (Card) -> Unit,
    onDismiss: () -> Unit,
    sound: Boolean = true,
) {
    val trailers = remember(cards) {
        cards.distinctBy { it.id }
            .filter { TrailerPreviews.source(it.preview, youtubeAllowed = true) is PreviewSource.YouTube }
    }
    if (trailers.isEmpty()) {
        androidx.compose.runtime.LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val previewsAllowed = io.github.steffenbb.lanterntv.phone.rows.rememberHeroPreviewsAllowed()
    val heroSound = io.github.steffenbb.lanterntv.phone.rows.rememberHeroSound()
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val pager = rememberPagerState { trailers.size }
        val scope = rememberCoroutineScope()
        val addedMap = remember { mutableStateMapOf<String, Boolean>() }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            VerticalPager(
                state = pager,
                modifier = Modifier.fillMaxSize(),
                key = { trailers.getOrNull(it)?.id ?: "trailer:$it" },
            ) { page ->
                val card = trailers.getOrNull(page) ?: return@VerticalPager
                val source = TrailerPreviews.source(card.preview, youtubeAllowed = true) as? PreviewSource.YouTube
                val settled = page == pager.settledPage && !pager.isScrollInProgress
                Box(Modifier.fillMaxSize()) {
                    HygImage(
                        card.artwork.backdrop ?: card.artwork.poster,
                        card.artwork.thumbHash,
                        card.title,
                        Modifier.fillMaxSize(),
                    )
                    if (previewsAllowed && settled && source != null) {
                        YouTubePreview(source.key, Modifier.fillMaxSize(), sound = sound && heroSound)
                    }
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.35f),
                                0.55f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.9f),
                            ),
                        ),
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 28.dp)
                            .navigationBarsPadding(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(card.title, style = Type.headline, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        card.overview?.let {
                            Text(it, style = Type.body, color = Color.White.copy(alpha = 0.8f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(LanternColors.accentGradient)
                                    .clickable {
                                        onWatch(card)
                                        onDismiss()
                                    }
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, tint = LanternColors.onAccent, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.size(6.dp))
                                Text(
                                    stringResource(CoreR.string.hyg_trailers_watch),
                                    style = Type.body.copy(fontWeight = FontWeight.SemiBold),
                                    color = LanternColors.onAccent,
                                )
                            }
                            val added = addedMap[card.id] == true
                            val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(if (added) LanternColors.accent else LanternColors.surface2.copy(alpha = 0.9f))
                                    .clickable {
                                        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                        if (!added) {
                                            addedMap[card.id] = true
                                            onAddToList(card)
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    if (added) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.PlaylistAdd,
                                    contentDescription = stringResource(if (added) CoreR.string.hyg_trailer_added else CoreR.string.hyg_trailers_add_list),
                                    tint = if (added) LanternColors.onAccent else Color.White,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(LanternColors.surface2.copy(alpha = 0.9f))
                                    .clickable {
                                        onNotForMe(card)
                                        if (page + 1 < trailers.size) {
                                            scope.launch { pager.animateScrollToPage(page + 1) }
                                        } else {
                                            onDismiss()
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.ThumbDown,
                                    contentDescription = stringResource(CoreR.string.hyg_trailers_not_for_me),
                                    tint = Color.White,
                                )
                            }
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(android.R.string.cancel), tint = Color.White)
            }
        }
    }
}
