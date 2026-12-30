package io.github.steffenbb.lanterntv.phone.social

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.Friend
import io.github.steffenbb.lanterntv.api.model.FriendPage
import io.github.steffenbb.lanterntv.api.model.FriendRecommendation
import io.github.steffenbb.lanterntv.api.model.FriendRef
import io.github.steffenbb.lanterntv.api.model.RecommendationAction
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.api.model.UserList
import io.github.steffenbb.lanterntv.core.R as CoreR
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.core.format.LanternFormat
import io.github.steffenbb.lanterntv.core.nav.ActionRouter
import io.github.steffenbb.lanterntv.core.ui.FriendUiState
import io.github.steffenbb.lanterntv.core.ui.FriendsUiState
import io.github.steffenbb.lanterntv.core.ui.LanternFriendViewModel
import io.github.steffenbb.lanterntv.core.ui.LanternFriendsViewModel
import io.github.steffenbb.lanterntv.phone.LocalLanternNavigator
import io.github.steffenbb.lanterntv.phone.discovery.CalmEmpty
import io.github.steffenbb.lanterntv.phone.discovery.TwoPaneWidth
import io.github.steffenbb.lanterntv.phone.go
import io.github.steffenbb.lanterntv.phone.home.HygSnackbar
import io.github.steffenbb.lanterntv.phone.rows.LanternRow
import io.github.steffenbb.lanterntv.phone.rows.RowActions
import io.github.steffenbb.lanterntv.phone.ui.Avatar
import io.github.steffenbb.lanterntv.phone.ui.ErrorState
import io.github.steffenbb.lanterntv.phone.ui.Gutter
import io.github.steffenbb.lanterntv.phone.ui.HygImage
import io.github.steffenbb.lanterntv.phone.ui.HygSheet
import io.github.steffenbb.lanterntv.phone.ui.LocalToday
import io.github.steffenbb.lanterntv.phone.ui.Skeleton
import io.github.steffenbb.lanterntv.phone.ui.TileShape
import io.github.steffenbb.lanterntv.phone.ui.Type
import io.github.steffenbb.lanterntv.phone.ui.currentLanguage
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** What the friends screens can do; do-nothing defaults for previews. */
interface FriendsActions {
    fun back() {}
    fun openFriend(friend: FriendRef) {}
    fun openCard(card: Card) {}
    fun openList(list: UserList) {}
    fun answer(request: io.github.steffenbb.lanterntv.api.model.FriendRequest, accept: Boolean) {}
    fun recommendation(rec: FriendRecommendation, action: String) {}
    fun query(text: String) {}
    fun ask(person: FriendRef) {}
    fun unfriend() {}
    fun retry() {}

    object None : FriendsActions
}

// ---- Venner ----

/**
 * "Venner" (from Min side): find people, friend requests to answer,
 * "Anbefalet til dig" (open, "Tak", "Fjern"), the friends with "92 %
 * match", and what the person recommended. Two columns from 840 dp.
 */
@Composable
fun LanternPhoneFriends(modifier: Modifier = Modifier, bottomInset: Dp = 0.dp) {
    val navigator = LocalLanternNavigator.current
    val vm = koinViewModel<LanternFriendsViewModel>(key = "lantern-friends")
    val state by vm.state.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        vm.consumeMessage()
        snackbar.currentSnackbarData?.dismiss()
        snackbar.showSnackbar(context.getString(socialMessage(message)))
    }
    val actions = remember(vm, navigator) {
        object : FriendsActions {
            override fun back() = navigator.back()
            override fun openFriend(friend: FriendRef) = navigator.openFriend(friend.username)
            override fun openCard(card: Card) = navigator.go(ActionRouter.route(card), null, card.artwork.poster, card.artwork.thumbHash)
            override fun answer(request: io.github.steffenbb.lanterntv.api.model.FriendRequest, accept: Boolean) = vm.answer(request, accept)
            override fun recommendation(rec: FriendRecommendation, action: String) = vm.recommendation(rec, action)
            override fun query(text: String) = vm.setQuery(text)
            override fun ask(person: FriendRef) = vm.ask(person)
            override fun retry() = vm.retry()
        }
    }
    Box(modifier.fillMaxSize()) {
        PhoneFriendsContent(state, actions, bottomInset = bottomInset)
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = bottomInset + 12.dp, start = Gutter, end = Gutter)) { HygSnackbar(it) }
    }
}

@Composable
fun PhoneFriendsContent(state: FriendsUiState, actions: FriendsActions, modifier: Modifier = Modifier, bottomInset: Dp = 0.dp) {
    Column(modifier.fillMaxSize().background(LanternColors.background)) {
        SocialTopBar(stringResource(CoreR.string.hyg_so_friends), actions::back)
        val hub = state.hub
        when {
            hub == null && state.loading -> Column(Modifier.padding(Gutter), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(5) { Skeleton(Modifier.fillMaxWidth().height(64.dp)) }
            }
            hub == null -> ErrorState(state.failure, actions::retry, Modifier.fillMaxSize())
            else -> BoxWithConstraints(Modifier.fillMaxSize()) {
                val padding = PaddingValues(bottom = bottomInset + 32.dp)
                if (maxWidth >= TwoPaneWidth) {
                    Row(Modifier.fillMaxSize()) {
                        LazyColumn(Modifier.weight(1f).fillMaxHeight(), contentPadding = padding) {
                            search(state, actions)
                            requests(state, actions)
                            friends(state, actions)
                        }
                        Box(Modifier.fillMaxHeight().width(1.dp).background(LanternColors.outline.copy(alpha = 0.6f)))
                        LazyColumn(Modifier.weight(1.2f).fillMaxHeight(), contentPadding = padding) {
                            inbox(state, actions)
                            sent(state, actions)
                        }
                    }
                } else {
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
                        search(state, actions)
                        requests(state, actions)
                        inbox(state, actions)
                        friends(state, actions)
                        sent(state, actions)
                    }
                }
            }
        }
    }
}

private fun LazyListScope.search(state: FriendsUiState, actions: FriendsActions) {
    item(key = "search") {
        var text by rememberSaveable { mutableStateOf(state.query) }
        SocialField(
            text,
            {
                text = it
                actions.query(it)
            },
            stringResource(CoreR.string.hyg_so_find_friends),
            Modifier.padding(horizontal = Gutter).padding(top = 4.dp),
            leading = Icons.Rounded.Search,
        )
    }
    items(state.people, key = { "person-${it.username}" }) { person ->
        PersonLine(person.name, person.avatar, "@" + person.username) {
            when (person.state) {
                "friends" -> StateChip(stringResource(CoreR.string.hyg_so_state_friends), Icons.Rounded.Check)
                "sent" -> StateChip(stringResource(CoreR.string.hyg_so_state_sent), null)
                "received" -> PillButton(stringResource(CoreR.string.hyg_so_accept), primary = true) {
                    val request = state.hub?.incoming?.firstOrNull { it.user.username == person.username }
                    if (request != null) actions.answer(request, true) else actions.ask(person)
                }
                else -> PillButton(stringResource(CoreR.string.hyg_so_add_friend), primary = true, icon = Icons.Rounded.PersonAdd) { actions.ask(person) }
            }
        }
    }
}

private fun LazyListScope.requests(state: FriendsUiState, actions: FriendsActions) {
    val hub = state.hub ?: return
    if (hub.incoming.isEmpty() && hub.outgoing.isEmpty()) return
    item(key = "requests-title") { SectionTitle(stringResource(CoreR.string.hyg_so_requests), count = hub.incoming.size) }
    items(hub.incoming, key = { "in-${it.id}" }) { request ->
        PersonLine(request.user.name, request.user.avatar, "@" + request.user.username) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PillButton(stringResource(CoreR.string.hyg_so_decline)) { actions.answer(request, false) }
                PillButton(stringResource(CoreR.string.hyg_so_accept), primary = true) { actions.answer(request, true) }
            }
        }
    }
    items(hub.outgoing, key = { "out-${it.id}" }) { request ->
        PersonLine(request.user.name, request.user.avatar, stringResource(CoreR.string.hyg_so_waiting))
    }
}

private fun LazyListScope.inbox(state: FriendsUiState, actions: FriendsActions) {
    item(key = "inbox-title") { SectionTitle(stringResource(CoreR.string.hyg_so_inbox), count = state.unseen) }
    if (state.inbox.isEmpty()) {
        item(key = "inbox-empty") {
            Text(stringResource(CoreR.string.hyg_so_inbox_empty), style = Type.body, color = LanternColors.textMuted, modifier = Modifier.padding(horizontal = Gutter, vertical = 4.dp))
        }
    }
    items(state.inbox, key = { "rec-${it.id}" }) { rec -> InboxCard(rec, actions) }
}

private fun LazyListScope.friends(state: FriendsUiState, actions: FriendsActions) {
    val friends = state.hub?.friends.orEmpty()
    item(key = "friends-title") { SectionTitle(stringResource(CoreR.string.hyg_so_your_friends)) }
    if (friends.isEmpty()) {
        item(key = "friends-empty") { CalmEmpty(Icons.Rounded.Group, stringResource(CoreR.string.hyg_so_no_friends)) }
    }
    items(friends, key = { "friend-${it.username}" }) { friend ->
        PersonLine(
            friend.name,
            friend.avatar,
            friend.match?.let { stringResource(CoreR.string.hyg_so_match, it) } ?: ("@" + friend.username),
            onClick = { actions.openFriend(friend) },
        ) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = LanternColors.textFaint) }
    }
}

private fun LazyListScope.sent(state: FriendsUiState, actions: FriendsActions) {
    val sent = state.hub?.sent.orEmpty()
    if (sent.isEmpty()) return
    item(key = "sent-title") { SectionTitle(stringResource(CoreR.string.hyg_so_sent)) }
    items(sent, key = { "sent-${it.id}" }) { rec ->
        val to = rec.to?.name.orEmpty()
        RecommendationLine(
            rec.card,
            line = if (rec.thanked) stringResource(CoreR.string.hyg_so_they_thanked, to) else stringResource(CoreR.string.hyg_so_to, to),
            note = rec.note,
            onOpen = { actions.openCard(rec.card) },
            lineColor = if (rec.thanked) LanternColors.success else LanternColors.textMuted,
        )
    }
}

/** A recommendation to the person: poster, who and when, their note, then "Tak" and "Fjern". */
@Composable
private fun InboxCard(rec: FriendRecommendation, actions: FriendsActions) {
    val from = rec.from?.name.orEmpty()
    val today = LocalToday.current()
    val lang = currentLanguage()
    val ago = rec.at?.let { runCatching { java.time.OffsetDateTime.parse(it).toLocalDate() }.getOrNull() }?.let { LanternFormat.ago(it, today, lang) }
    Column(
        Modifier
            .padding(horizontal = Gutter, vertical = 5.dp)
            .fillMaxWidth()
            .clip(TileShape)
            .background(LanternColors.surface)
            .padding(10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().combinedClickable(role = Role.Button, onClick = {
                actions.recommendation(rec, RecommendationAction.SEEN)
                actions.openCard(rec.card)
            }),
        ) {
            HygImage(rec.card.artwork.poster, rec.card.artwork.thumbHash, rec.card.title, Modifier.size(64.dp, 96.dp).clip(RoundedCornerShape(8.dp)))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    rec.from?.let { Avatar(it.name, it.avatar, 22.dp) }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        listOfNotNull(stringResource(CoreR.string.hyg_so_recommended_by, from), ago).joinToString(" · "),
                        style = Type.meta, color = LanternColors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                    )
                    if (!rec.seen) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            stringResource(CoreR.string.hyg_so_new),
                            style = Type.label.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = LanternColors.onAccent,
                            modifier = Modifier.background(LanternColors.accent, RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }
                Text(rec.card.title, style = Type.body.copy(fontWeight = FontWeight.SemiBold), color = LanternColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val meta = listOfNotNull(rec.card.year?.toString()) + rec.card.meta.take(1)
                if (meta.isNotEmpty()) Text(meta.joinToString(" · "), style = Type.meta, color = LanternColors.textFaint, maxLines = 1)
                rec.note?.let { Text("“$it”", style = Type.body.copy(fontSize = 14.sp), color = LanternColors.text, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.align(Alignment.End)) {
            PillButton(stringResource(CoreR.string.hyg_so_dismiss), icon = Icons.Rounded.Close) { actions.recommendation(rec, RecommendationAction.DISMISS) }
            if (rec.thanked) {
                StateChip(stringResource(CoreR.string.hyg_so_thanked), Icons.Rounded.Favorite)
            } else {
                PillButton(stringResource(CoreR.string.hyg_so_thanks), primary = true, icon = Icons.Rounded.FavoriteBorder) { actions.recommendation(rec, RecommendationAction.THANKS) }
            }
        }
    }
}

@Composable
private fun RecommendationLine(card: Card, line: String, note: String?, onOpen: () -> Unit, lineColor: androidx.compose.ui.graphics.Color) {
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(role = Role.Button, onClick = onOpen)
            .padding(horizontal = Gutter, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HygImage(card.artwork.poster, card.artwork.thumbHash, card.title, Modifier.size(40.dp, 60.dp).clip(RoundedCornerShape(6.dp)))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(card.title, style = Type.body.copy(fontWeight = FontWeight.Medium), color = LanternColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(line, style = Type.meta, color = lineColor, maxLines = 1)
            note?.let { Text("“$it”", style = Type.meta, color = LanternColors.textFaint, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

@Composable
private fun PillButton(text: String, primary: Boolean = false, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) {
    Row(
        Modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(50))
            .then(if (primary) Modifier.background(LanternColors.accentGradient) else Modifier.background(LanternColors.surface2).border(1.dp, LanternColors.outline, RoundedCornerShape(50)))
            .combinedClickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val fg = if (primary) LanternColors.onAccent else LanternColors.text
        if (icon != null) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
        }
        Text(text, style = Type.label.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = fg, maxLines = 1)
    }
}

@Composable
private fun StateChip(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector?) {
    Row(Modifier.heightIn(min = 36.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Icon(icon, null, tint = LanternColors.success, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
        }
        Text(text, style = Type.label.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = LanternColors.textMuted)
    }
}

// ---- A friend's page ----

/** A friend's page (from "Venner"): match, what they watch and finished, what you both like, their lists. */
@Composable
fun LanternPhoneFriend(username: String, modifier: Modifier = Modifier, bottomInset: Dp = 0.dp) {
    val navigator = LocalLanternNavigator.current
    val vm = koinViewModel<LanternFriendViewModel>(key = "lantern-friend-$username") { parametersOf(username) }
    val state by vm.state.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        vm.consumeMessage()
        snackbar.showSnackbar(context.getString(socialMessage(message)))
    }
    LaunchedEffect(state.closed) { if (state.closed) navigator.back() }
    val actions = remember(vm, navigator) {
        object : FriendsActions {
            override fun back() = navigator.back()
            override fun openCard(card: Card) = navigator.go(ActionRouter.route(card), null, card.artwork.poster, card.artwork.thumbHash)
            override fun openList(list: UserList) = navigator.openList(list.id)
            override fun unfriend() = vm.unfriend()
            override fun retry() = vm.retry()
        }
    }
    Box(modifier.fillMaxSize()) {
        PhoneFriendContent(state, actions, bottomInset = bottomInset)
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = bottomInset + 12.dp, start = Gutter, end = Gutter)) { HygSnackbar(it) }
    }
}

@Composable
fun PhoneFriendContent(state: FriendUiState, actions: FriendsActions, modifier: Modifier = Modifier, bottomInset: Dp = 0.dp, confirming: Boolean = false) {
    var confirm by rememberSaveable(confirming) { mutableStateOf(confirming) }
    val page = state.page
    Column(modifier.fillMaxSize().background(LanternColors.background)) {
        SocialTopBar(page?.friend?.name.orEmpty(), actions::back)
        when {
            page == null && state.loading -> Column(Modifier.padding(Gutter), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Skeleton(Modifier.size(72.dp), CircleShape)
                repeat(2) { Skeleton(Modifier.fillMaxWidth().height(168.dp)) }
            }
            page == null -> ErrorState(state.failure, actions::retry, Modifier.fillMaxSize())
            else -> {
                val rowActions = remember(actions) {
                    object : RowActions {
                        override fun open(card: Card, row: Row?, sharedKey: String?) = actions.openCard(card)
                    }
                }
                LazyColumn(
                    contentPadding = PaddingValues(bottom = bottomInset + 32.dp),
                    verticalArrangement = Arrangement.spacedBy(LanternSpacing.phoneRowGap),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item(key = "head") { FriendHead(page) }
                    if (!page.shares) {
                        item(key = "private") {
                            Text(stringResource(CoreR.string.hyg_so_not_sharing, page.friend.name), style = Type.body, color = LanternColors.textMuted, modifier = Modifier.padding(horizontal = Gutter))
                        }
                    }
                    friendRow("watching", stringResource0(CoreR.string.hyg_so_watching), page.watching, rowActions)
                    friendRow(
                        "recent", stringResource0(CoreR.string.hyg_so_recent),
                        page.recent.map { t -> t.card.copy(friends = listOf(Friend(page.friend.name, page.friend.avatar, t.rating?.let { kotlin.math.round(it).toInt() })), meta = listOfNotNull(t.episode) + t.card.meta) },
                        rowActions, Style.FRIENDS,
                    )
                    friendRow("liked", stringResource0(CoreR.string.hyg_so_both_liked), page.bothLiked, rowActions)
                    friendRow("planned", stringResource0(CoreR.string.hyg_so_both_planned), page.bothPlanned, rowActions)
                    if (page.lists.isNotEmpty()) {
                        item(key = "lists-title") { SectionTitle(stringResource(CoreR.string.hyg_so_their_lists), Modifier.padding(top = 0.dp)) }
                        items(page.lists, key = { "list-${it.id}" }) { list ->
                            PersonLineList(list) { actions.openList(list) }
                        }
                    }
                    item(key = "remove") {
                        Row(
                            Modifier
                                .padding(horizontal = Gutter)
                                .padding(top = 12.dp)
                                .clip(RoundedCornerShape(50))
                                .combinedClickable(role = Role.Button, onClick = { confirm = true })
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.PersonRemove, null, tint = LanternColors.textFaint, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(CoreR.string.hyg_so_remove_friend), style = Type.meta, color = LanternColors.textFaint)
                        }
                    }
                }
            }
        }
    }
    if (confirm && page != null) {
        HygSheet({ confirm = false }) {
            ConfirmContent(
                stringResource(CoreR.string.hyg_so_remove_friend_question, page.friend.name),
                stringResource(CoreR.string.hyg_so_remove_friend_hint),
                stringResource(CoreR.string.hyg_so_remove_friend),
                onConfirm = {
                    confirm = false
                    actions.unfriend()
                },
                onCancel = { confirm = false },
            )
        }
    }
}

/** LazyListScope cannot read resources; the rows get their titles through this marker. */
private class TitleRes(val id: Int)

private fun stringResource0(id: Int) = TitleRes(id)

private fun LazyListScope.friendRow(key: String, title: TitleRes, cards: List<Card>, actions: RowActions, style: Style = Style.POSTER) {
    if (cards.isEmpty()) return
    item(key = key) {
        LanternRow(Row(id = "friend:$key", kind = "friend_$key", style = style, title = stringResource(title.id), items = cards, browsable = false), actions)
    }
}

/** The big avatar, name, "Jeres match" and the counts. */
@Composable
private fun FriendHead(page: FriendPage) {
    Column(Modifier.fillMaxWidth().padding(horizontal = Gutter).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.border(2.dp, LanternColors.accentGradient, CircleShape).padding(4.dp)) { Avatar(page.friend.name, page.friend.avatar, 72.dp) }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(page.friend.name, style = Type.headline, color = LanternColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("@" + page.friend.username, style = Type.meta, color = LanternColors.textFaint)
            }
        }
        Row(
            Modifier.fillMaxWidth().clip(TileShape).background(LanternColors.surface).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(if ((page.match ?: 0) >= 85) LanternColors.success.copy(alpha = 0.18f) else LanternColors.surface2), contentAlignment = Alignment.Center) {
                Text(page.match?.let { "$it%" } ?: "–", style = Type.rowTitle.copy(fontWeight = FontWeight.Bold), color = if ((page.match ?: 0) >= 85) LanternColors.success else LanternColors.text)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(CoreR.string.hyg_so_your_match), style = Type.body.copy(fontWeight = FontWeight.SemiBold), color = LanternColors.text)
                Text(
                    if (page.match != null) stringResource(CoreR.string.hyg_so_match_hint, page.common) else stringResource(CoreR.string.hyg_so_match_none),
                    style = Type.meta, color = LanternColors.textMuted,
                )
            }
        }
        page.counts?.let { counts ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(CoreR.string.hyg_so_counts, counts.films, counts.series, counts.episodes), style = Type.meta, color = LanternColors.textMuted)
                counts.average?.let { average ->
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.Rounded.Star, null, tint = LanternColors.accent, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(2.dp))
                    Text(stringResource(CoreR.string.hyg_so_average, LanternFormat.score(average, currentLanguage()) ?: ""), style = Type.meta, color = LanternColors.textMuted)
                }
            }
        }
    }
}

@Composable
private fun PersonLineList(list: UserList, onOpen: () -> Unit) {
    Row(
        Modifier
            .padding(horizontal = Gutter, vertical = 4.dp)
            .fillMaxWidth()
            .clip(TileShape)
            .background(LanternColors.surface)
            .combinedClickable(role = Role.Button, onClick = onOpen)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(96.dp, 56.dp)) {
            list.posters.take(3).forEachIndexed { i, url ->
                HygImage(url, null, null, Modifier.padding(start = (i * 26).dp).size(37.dp, 56.dp).clip(RoundedCornerShape(5.dp)))
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(list.name, style = Type.body.copy(fontWeight = FontWeight.SemiBold), color = LanternColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(androidx.compose.ui.res.pluralStringResource(CoreR.plurals.hyg_w_titles_count, list.count, list.count), style = Type.meta, color = LanternColors.textMuted)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = LanternColors.textMuted)
    }
}
