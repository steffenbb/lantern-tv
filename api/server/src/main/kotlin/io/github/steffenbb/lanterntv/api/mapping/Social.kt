package io.github.steffenbb.lanterntv.api.mapping

import io.github.steffenbb.lanterntv.api.model.FriendCounts
import io.github.steffenbb.lanterntv.api.model.FriendPage
import io.github.steffenbb.lanterntv.api.model.FriendRecommendation
import io.github.steffenbb.lanterntv.api.model.FriendRequest
import io.github.steffenbb.lanterntv.api.model.FriendTitle
import io.github.steffenbb.lanterntv.api.model.FriendsHub
import io.github.steffenbb.lanterntv.api.model.ListMember
import io.github.steffenbb.lanterntv.api.model.UserList
import io.github.steffenbb.lanterntv.api.lanterntrack.ThFriendPage
import io.github.steffenbb.lanterntv.api.lanterntrack.ThFriendsHub
import io.github.steffenbb.lanterntv.api.lanterntrack.ThList
import io.github.steffenbb.lanterntv.api.lanterntrack.ThRecommendation

/** Lantern Track's lists and friends as the apps' models. */
object Social {
    fun userList(th: ThList, family: String) = UserList(
        id = th.id,
        name = th.name,
        description = th.description?.ifBlank { null },
        smart = th.smart,
        editable = th.editable,
        owner = th.owner,
        count = th.count,
        posters = th.posters.mapNotNull { Images.resize(it, Images.posterSize(family)) }.take(4),
        contains = th.contains,
        role = th.role,
        members = th.members.map { ListMember(it.username, it.name, it.avatar, it.owner) },
        canDelete = th.canDelete,
        canManage = th.canManage,
        showOnHome = th.showOnHome,
        isAi = th.isAi,
        aiPrompt = th.aiPrompt?.ifBlank { null },
        aiChips = th.aiChips.map { io.github.steffenbb.lanterntv.api.model.MoodChip(it.key, it.label, it.value) },
        aiMediaType = th.aiMediaType,
        aiLastRefreshed = th.aiLastRefreshed,
    )

    fun hub(th: ThFriendsHub, audience: Audience) = FriendsHub(
        friends = th.friends.map(Cards::friend),
        incoming = th.incoming.map { FriendRequest(it.id, Cards.friend(it.user), it.at) },
        outgoing = th.outgoing.map { FriendRequest(it.id, Cards.friend(it.user), it.at) },
        inbox = th.inbox.map { recommendation(it, audience) },
        sent = th.sent.map { recommendation(it, audience) },
        unseen = th.unseen,
    )

    private fun recommendation(th: ThRecommendation, audience: Audience) = FriendRecommendation(
        id = th.id,
        card = Cards.fromTrack(th.card, audience),
        from = th.from?.let(Cards::friend),
        to = th.to?.let(Cards::friend),
        note = th.note?.ifBlank { null },
        at = th.at,
        seen = th.seen,
        thanked = th.thanked,
        dismissed = th.dismissed,
    )

    fun friendPage(th: ThFriendPage, audience: Audience) = FriendPage(
        friend = Cards.friend(th.friend),
        shares = th.shares,
        match = th.match,
        common = th.common,
        counts = th.counts?.let { FriendCounts(it.films, it.series, it.episodes, it.rated, it.average?.toFloat()) },
        watching = th.watching.map { Cards.fromTrack(it, audience) },
        recent = th.recent.map { FriendTitle(Cards.fromTrack(it.card, audience), it.score?.toFloat(), it.episode) },
        bothLiked = th.bothLiked.map { Cards.fromTrack(it, audience) },
        bothPlanned = th.bothPlanned.map { Cards.fromTrack(it, audience) },
        lists = th.lists.map { userList(it, audience.family) },
    )
}
