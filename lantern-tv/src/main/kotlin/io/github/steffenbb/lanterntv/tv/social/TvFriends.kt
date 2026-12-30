package io.github.steffenbb.lanterntv.tv.social

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.FriendPage
import io.github.steffenbb.lanterntv.api.model.FriendRecommendation
import io.github.steffenbb.lanterntv.api.model.FriendRef
import io.github.steffenbb.lanterntv.api.model.FriendRequest
import io.github.steffenbb.lanterntv.api.model.RecommendationAction
import io.github.steffenbb.lanterntv.core.R
import io.github.steffenbb.lanterntv.core.data.SocialRepository
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.core.nav.ActionRouter
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.net.LanternResult
import io.github.steffenbb.lanterntv.core.ui.LanternFriendsViewModel
import io.github.steffenbb.lanterntv.tv.LocalLanternTvNavigator
import io.github.steffenbb.lanterntv.tv.common.HygErrorState
import io.github.steffenbb.lanterntv.tv.design.HygArtwork
import io.github.steffenbb.lanterntv.tv.design.HygButton
import io.github.steffenbb.lanterntv.tv.design.HygButtonKind
import io.github.steffenbb.lanterntv.tv.design.HygIcon
import io.github.steffenbb.lanterntv.tv.design.HygText
import io.github.steffenbb.lanterntv.tv.design.PillShape
import io.github.steffenbb.lanterntv.tv.design.TvType
import io.github.steffenbb.lanterntv.tv.design.hygFocusRestorer
import io.github.steffenbb.lanterntv.tv.design.hygPressable
import io.github.steffenbb.lanterntv.tv.design.rememberFocusState
import io.github.steffenbb.lanterntv.tv.feedback.HygSidePanel
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/**
 * 10-foot "Friends" hub reusing [LanternFriendsViewModel] and [SocialRepository]:
 * incoming friend requests, recommendation inbox (open, thank, dismiss), and friends list
 * with a shared-picks panel ("Your match", both liked, both planned, watching now).
 */
@Composable
fun LanternTvFriendsScreen() {
    val navigator = LocalLanternTvNavigator.current
    val vm = koinViewModel<LanternFriendsViewModel>(key = "lantern-friends")
    val social = koinInject<SocialRepository>()
    val state by vm.state.collectAsState()
    val first = remember { FocusRequester() }
    val hub = state.hub
    var selectedFriend by remember { mutableStateOf<FriendRef?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .background(LanternColors.background)
            .padding(top = LanternSpacing.tvSafeVertical),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = LanternSpacing.tvSafeHorizontal, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HygIcon(Icons.Rounded.Group, LanternColors.accent, size = 28.dp)
            HygText(stringResource(R.string.hyg_so_friends), TvType.headline)
        }
        when {
            hub == null && state.loading -> Column(
                Modifier.padding(horizontal = LanternSpacing.tvSafeHorizontal, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                repeat(4) {
                    Box(Modifier.fillMaxWidth(0.7f).height(56.dp).background(LanternColors.surface2, RoundedCornerShape(10.dp)))
                }
            }
            hub == null -> HygErrorState(state.failure ?: ApiFailure.Network(), vm::retry, focusRequester = first)
            hub.incoming.isEmpty() && hub.inbox.isEmpty() && hub.friends.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        HygIcon(Icons.Rounded.Group, LanternColors.textFaint, size = 48.dp)
                        HygText(stringResource(R.string.hyg_tw_no_friends), TvType.body, LanternColors.textMuted)
                    }
                }
            }
            else -> LazyColumn(
                Modifier.fillMaxSize().hygFocusRestorer(first),
                contentPadding = PaddingValues(horizontal = LanternSpacing.tvSafeHorizontal, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                if (hub.incoming.isNotEmpty()) {
                    item(key = "requests-title") {
                        HygText(stringResource(R.string.hyg_so_requests), TvType.rowTitle)
                    }
                    itemsIndexed(hub.incoming, key = { _, req -> "req-${req.id}" }) { index, req ->
                        TvFriendRequestRow(
                            request = req,
                            onAnswer = { accept -> vm.answer(req, accept) },
                            modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
                        )
                    }
                }
                val visibleInbox = hub.inbox.filterNot { it.dismissed }
                if (visibleInbox.isNotEmpty()) {
                    item(key = "inbox-title") {
                        HygText(stringResource(R.string.hyg_so_inbox), TvType.rowTitle)
                    }
                    itemsIndexed(visibleInbox, key = { _, rec -> "rec-${rec.id}" }) { index, rec ->
                        TvRecommendationRow(
                            rec = rec,
                            onOpen = {
                                vm.recommendation(rec, RecommendationAction.SEEN)
                                navigator.go(ActionRouter.route(rec.card))
                            },
                            onThanks = { vm.recommendation(rec, RecommendationAction.THANKS) },
                            onDismiss = { vm.recommendation(rec, RecommendationAction.DISMISS) },
                            modifier = if (hub.incoming.isEmpty() && index == 0) Modifier.focusRequester(first) else Modifier,
                        )
                    }
                }
                if (hub.friends.isNotEmpty()) {
                    item(key = "friends-title") {
                        HygText(stringResource(R.string.hyg_so_your_friends), TvType.rowTitle)
                    }
                    item(key = "friends-row") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            items(hub.friends, key = { it.username }) { friend ->
                                TvFriendChip(
                                    friend = friend,
                                    onClick = { selectedFriend = friend },
                                    modifier = if (hub.incoming.isEmpty() && visibleInbox.isEmpty() && friend == hub.friends.first()) {
                                        Modifier.focusRequester(first)
                                    } else {
                                        Modifier
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    selectedFriend?.let { friend ->
        TvFriendSharedPanel(
            friend = friend,
            social = social,
            onOpenCard = { card ->
                selectedFriend = null
                navigator.go(ActionRouter.route(card))
            },
            onDismiss = { selectedFriend = null },
        )
    }
    LaunchedEffect(hub != null) {
        if (hub != null) runCatching { first.requestFocus() }
    }
}

@Composable
private fun TvFriendSharedPanel(
    friend: FriendRef,
    social: SocialRepository,
    onOpenCard: (Card) -> Unit,
    onDismiss: () -> Unit,
) {
    val page by produceState<FriendPage?>(null, friend.username) {
        value = (social.friend(friend.username) as? LanternResult.Ok)?.value
    }
    HygSidePanel(onDismiss = onDismiss) { _ ->
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            HygText(friend.name, TvType.rowTitle, maxLines = 1)
            HygText("@${friend.username}", TvType.label, LanternColors.textMuted, maxLines = 1)
            val data = page
            if (data == null) {
                HygText("…", TvType.body, LanternColors.textMuted)
            } else {
                data.match?.let { pct ->
                    HygText(stringResource(R.string.hyg_so_match, pct), TvType.body.copy(fontWeight = FontWeight.SemiBold), LanternColors.accent)
                    HygText(stringResource(R.string.hyg_so_match_hint, data.common), TvType.label, LanternColors.textMuted)
                }
                if (data.bothPlanned.isNotEmpty()) {
                    HygText(stringResource(R.string.hyg_so_both_planned), TvType.body.copy(fontWeight = FontWeight.SemiBold))
                    data.bothPlanned.take(6).forEach { card ->
                        TvSharedCardRow(card, onOpenCard)
                    }
                }
                if (data.bothLiked.isNotEmpty()) {
                    HygText(stringResource(R.string.hyg_so_both_liked), TvType.body.copy(fontWeight = FontWeight.SemiBold))
                    data.bothLiked.take(6).forEach { card ->
                        TvSharedCardRow(card, onOpenCard)
                    }
                }
                if (data.watching.isNotEmpty()) {
                    HygText(stringResource(R.string.hyg_so_watching), TvType.body.copy(fontWeight = FontWeight.SemiBold))
                    data.watching.take(6).forEach { card ->
                        TvSharedCardRow(card, onOpenCard)
                    }
                }
            }
        }
    }
}

@Composable
private fun TvSharedCardRow(card: Card, onOpen: (Card) -> Unit) {
    val flag = rememberFocusState("shared:${card.id}")
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(LanternColors.surface2)
            .hygPressable(flag, card.title, { onOpen(card) })
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HygArtwork(card.artwork.poster, card.artwork.thumbHash, card.title, Modifier.size(36.dp, 54.dp).clip(RoundedCornerShape(4.dp)), width = 54.dp)
        Column(Modifier.weight(1f)) {
            HygText(card.title, TvType.label.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
            card.year?.let { HygText(it.toString(), TvType.label, LanternColors.textMuted, maxLines = 1) }
        }
    }
}

@Composable
private fun TvFriendRequestRow(
    request: FriendRequest,
    onAnswer: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(LanternColors.surface, RoundedCornerShape(12.dp))
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            HygText(request.user.name, TvType.body.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
            HygText("@${request.user.username}", TvType.label, LanternColors.textMuted, maxLines = 1)
        }
        HygButton(
            stringResource(R.string.hyg_so_accept),
            onClick = { onAnswer(true) },
            icon = Icons.Rounded.Check,
            kind = HygButtonKind.Primary,
            modifier = modifier,
        )
        HygButton(
            stringResource(R.string.hyg_so_decline),
            onClick = { onAnswer(false) },
            icon = Icons.Rounded.Close,
        )
    }
}

@Composable
private fun TvRecommendationRow(
    rec: FriendRecommendation,
    onOpen: () -> Unit,
    onThanks: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val flag = rememberFocusState("rec:${rec.id}")
    Row(
        Modifier
            .fillMaxWidth()
            .background(LanternColors.surface, RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier
                .size(64.dp, 96.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(LanternColors.surface2)
                .hygPressable(flag, rec.card.title, onOpen),
        ) {
            HygArtwork(rec.card.artwork.poster, rec.card.artwork.thumbHash, rec.card.title, Modifier.fillMaxSize(), width = 96.dp)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            HygText(rec.card.title, TvType.body.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
            rec.from?.name?.takeIf { it.isNotBlank() }?.let { sender ->
                HygText(sender, TvType.label, LanternColors.accent, maxLines = 1)
            }
            rec.note?.takeIf { it.isNotBlank() }?.let { note ->
                HygText(note, TvType.label, LanternColors.textMuted, maxLines = 2)
            }
        }
        HygButton(
            stringResource(R.string.hyg_tw_open_title),
            onClick = onOpen,
            kind = HygButtonKind.Primary,
        )
        if (!rec.thanked) {
            HygButton(
                stringResource(R.string.hyg_so_thanks),
                onClick = onThanks,
                icon = Icons.Rounded.ThumbUp,
            )
        } else {
            HygIcon(Icons.Rounded.Favorite, LanternColors.accent, size = 20.dp)
        }
        HygButton(
            stringResource(R.string.hyg_so_dismiss),
            onClick = onDismiss,
            icon = Icons.Rounded.Close,
        )
    }
}

@Composable
private fun TvFriendChip(
    friend: FriendRef,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val flag = rememberFocusState("friend:${friend.username}")
    Row(
        modifier
            .clip(PillShape)
            .background(LanternColors.surface)
            .hygPressable(flag, friend.name, onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HygIcon(Icons.Rounded.Group, LanternColors.accent, size = 18.dp)
        Spacer(Modifier.width(10.dp))
        Column {
            HygText(friend.name, TvType.body.copy(fontWeight = FontWeight.Medium), maxLines = 1)
            HygText("@${friend.username}", TvType.label, LanternColors.textMuted, maxLines = 1)
        }
    }
}
