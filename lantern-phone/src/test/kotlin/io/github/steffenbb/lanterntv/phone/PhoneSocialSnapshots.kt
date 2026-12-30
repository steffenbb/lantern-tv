package io.github.steffenbb.lanterntv.phone

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.Friend
import io.github.steffenbb.lanterntv.api.model.FriendCounts
import io.github.steffenbb.lanterntv.api.model.FriendPage
import io.github.steffenbb.lanterntv.api.model.FriendRecommendation
import io.github.steffenbb.lanterntv.api.model.FriendRef
import io.github.steffenbb.lanterntv.api.model.FriendRequest
import io.github.steffenbb.lanterntv.api.model.FriendTitle
import io.github.steffenbb.lanterntv.api.model.FriendsHub
import io.github.steffenbb.lanterntv.api.model.ListMember
import io.github.steffenbb.lanterntv.api.model.RecommendationRef
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.api.model.UserList
import io.github.steffenbb.lanterntv.core.ui.FriendUiState
import io.github.steffenbb.lanterntv.core.ui.FriendsUiState
import io.github.steffenbb.lanterntv.core.ui.ListEditorUiState
import io.github.steffenbb.lanterntv.core.ui.ListsUiState
import io.github.steffenbb.lanterntv.core.ui.PageUiState
import io.github.steffenbb.lanterntv.phone.discovery.PhoneListsTwoPane
import io.github.steffenbb.lanterntv.phone.social.FriendsActions
import io.github.steffenbb.lanterntv.phone.social.ListPageActions
import io.github.steffenbb.lanterntv.phone.social.ListSheet
import io.github.steffenbb.lanterntv.phone.social.PhoneFriendContent
import io.github.steffenbb.lanterntv.phone.social.PhoneFriendsContent
import io.github.steffenbb.lanterntv.phone.social.PhoneListPageContent

/** A 1280 dp wide tablet (Pixel C, landscape) in Danish: two panes. */
internal val BigTablet = DeviceConfig.PIXEL_C.copy(locale = "da")

private val mette = FriendRef("mette", "Mette", match = 91)
private val bo = FriendRef("bo", "Bo", match = 64)
private val anna = FriendRef("anna", "Anna")

private val members = listOf(ListMember("mette", "Mette", owner = true), ListMember("sb", "Steffen"), ListMember("bo", "Bo"))
private val jul = UserList(
    "12", "Juleklassikere", description = "Det vi ser hver december, med gløgg", count = 9,
    posters = FakeData.all.take(4).mapNotNull { it.artwork.poster }, role = UserList.ROLE_COLLABORATOR, owner = "mette",
    members = members,
)
private val mine = jul.copy(role = UserList.ROLE_OWNER, owner = null, canDelete = true, canManage = true, members = listOf(ListMember("sb", "Steffen", owner = true), ListMember("mette", "Mette"), ListMember("bo", "Bo")))
private val listItems = listOf(FakeData.matador, FakeData.borgen, FakeData.druk, FakeData.jagten, FakeData.riget, FakeData.babette, FakeData.broen, FakeData.klovn, FakeData.nattevagten)

private val lists = ListsUiState(
    listOf(
        mine,
        UserList("13", "Med Mette", description = "Det vi ser sammen", count = 6, posters = FakeData.all.drop(4).take(2).mapNotNull { it.artwork.poster }, role = UserList.ROLE_OWNER),
        UserList("14", "Bos gys", count = 3, role = UserList.ROLE_COLLABORATOR, owner = "bo", members = listOf(ListMember("bo", "Bo", owner = true), ListMember("sb", "Steffen"))),
        UserList("smart-planning", "Min liste", smart = true, editable = false, count = 31, posters = FakeData.all.drop(6).take(4).mapNotNull { it.artwork.poster }, role = UserList.ROLE_SMART),
    ),
    loading = false,
)

private fun rec(id: String, card: Card, from: FriendRef, note: String?, seen: Boolean = false, thanked: Boolean = false) =
    FriendRecommendation(id, card, from = from, note = note, at = "2026-12-23T19:30:00+01:00", seen = seen, thanked = thanked)

private val hub = FriendsHub(
    friends = listOf(anna, bo, mette),
    incoming = listOf(FriendRequest("5", FriendRef("jonas", "Jonas"))),
    outgoing = listOf(FriendRequest("6", FriendRef("sofie", "Sofie"))),
    inbox = listOf(
        rec("11", FakeData.druk, mette, "Den er SÅ god, tag Bo med", seen = false),
        rec("12", FakeData.broen, bo, null, seen = true, thanked = true),
    ),
    sent = listOf(FriendRecommendation("21", FakeData.matador, to = mette, note = "Til juleferien", thanked = true)),
    unseen = 1,
)

private val friendPage = FriendPage(
    friend = mette,
    match = 91,
    common = 23,
    counts = FriendCounts(films = 212, series = 38, episodes = 1460, rated = 140, average = 7.4f),
    watching = listOf(FakeData.borgen, FakeData.riget, FakeData.oernen),
    recent = listOf(
        FriendTitle(FakeData.druk, 9f),
        FriendTitle(FakeData.broen, 8f, "S4:E8"),
        FriendTitle(FakeData.jagten, 10f),
        FriendTitle(FakeData.klovn, 6f),
    ),
    bothLiked = listOf(FakeData.matador, FakeData.babette, FakeData.ryttere, FakeData.flammen),
    bothPlanned = listOf(FakeData.dronningen, FakeData.smaa),
    lists = listOf(jul, UserList("31", "Mettes gys", count = 12, posters = FakeData.all.drop(10).take(3).mapNotNull { it.artwork.poster }, role = UserList.ROLE_VIEWER, editable = false, owner = "mette")),
)

/** The list editor and the friends hub on the phone and on tablets. */
class PhoneSocialTest {
    @get:org.junit.Rule
    val paparazzi = Paparazzi(deviceConfig = Phone, maxPercentDifference = 0.1)

    private val readState = ListEditorUiState("12", info = jul, items = listItems, loading = false)

    @org.junit.Test
    fun list_shared_read() = paparazzi.snapshot {
        Frame { PhoneListPageContent(readState, ListPageActions.None) }
    }

    @org.junit.Test
    fun list_edit_owner() = paparazzi.snapshot {
        Frame { PhoneListPageContent(ListEditorUiState("12", info = mine, items = listItems, loading = false, editing = true), ListPageActions.None) }
    }

    @org.junit.Test
    fun list_members_sheet_owner() = paparazzi.snapshot {
        Frame {
            PhoneListPageContent(
                ListEditorUiState("12", info = mine, items = listItems, loading = false, editing = true),
                ListPageActions.None,
                friends = listOf(anna, bo, mette),
                sheet = ListSheet.MEMBERS,
            )
        }
    }

    @org.junit.Test
    fun list_add_titles_sheet() = paparazzi.snapshot {
        Frame {
            PhoneListPageContent(
                readState.copy(editing = true, query = "bor", results = listOf(FakeData.borgen, FakeData.boelgen, FakeData.broen)),
                ListPageActions.None,
                sheet = ListSheet.ADD,
            )
        }
    }

    @org.junit.Test
    fun list_delete_confirm() = paparazzi.snapshot {
        Frame { PhoneListPageContent(ListEditorUiState("12", info = mine, items = listItems, loading = false, editing = true), ListPageActions.None, sheet = ListSheet.DELETE) }
    }

    @org.junit.Test
    fun friends_hub() = paparazzi.snapshot {
        Frame { PhoneFriendsContent(FriendsUiState(hub, loading = false), FriendsActions.None) }
    }

    @org.junit.Test
    fun friends_search() = paparazzi.snapshot {
        Frame {
            PhoneFriendsContent(
                FriendsUiState(
                    hub, loading = false, query = "an",
                    people = listOf(FriendRef("anna", "Anna", state = "friends"), FriendRef("andreas", "Andreas", state = "none"), FriendRef("jan", "Jan", state = "sent")),
                ),
                FriendsActions.None,
            )
        }
    }

    @org.junit.Test
    fun friend_page() = paparazzi.snapshot {
        Frame { PhoneFriendContent(FriendUiState("mette", friendPage, loading = false), FriendsActions.None) }
    }

    @org.junit.Test
    fun home_friends_row() = paparazzi.snapshot {
        val recs = Row(
            "friend_recs", "friend_recs", Style.FRIENDS, title = "Anbefalet af venner", browsable = false,
            items = listOf(
                FakeData.druk.copy(friends = listOf(Friend("Mette", rating = 9)), recommendation = RecommendationRef("11", mette, "Den er SÅ god, tag Bo med")),
                FakeData.broen.copy(friends = listOf(Friend("Bo")), recommendation = RecommendationRef("12", bo)),
                FakeData.jagten.copy(friends = listOf(Friend("Anna", rating = 8)), recommendation = RecommendationRef("13", anna, "Mads!")),
                FakeData.matador.copy(friends = listOf(Friend("Mette")), recommendation = RecommendationRef("14", mette, "Til jul")),
            ),
        )
        Frame { Home(PageUiState("home", hero = FakeData.hero, rows = listOf(FakeData.homeRows.first(), recs) + FakeData.homeRows.drop(1).take(2), loading = false), firstIndex = 2) }
    }
}

/** The tablet layouts: two panes from 840 dp. */
class PhoneSocialTabletTest {
    @get:org.junit.Rule
    val paparazzi = Paparazzi(deviceConfig = BigTablet, maxPercentDifference = 0.1)

    @org.junit.Test
    fun lists_two_pane() = paparazzi.snapshot {
        Frame {
            PhoneListsTwoPane(lists, selectedId = "12", onSelect = {}, onNew = {}, onBack = {}, onRetry = {}) {
                PhoneListPageContent(ListEditorUiState("12", info = mine, items = listItems, loading = false), ListPageActions.None, showBack = false, statusBar = false)
            }
        }
    }

    @org.junit.Test
    fun lists_two_pane_editing() = paparazzi.snapshot {
        Frame {
            PhoneListsTwoPane(lists, selectedId = "12", onSelect = {}, onNew = {}, onBack = {}, onRetry = {}) {
                PhoneListPageContent(ListEditorUiState("12", info = mine, items = listItems, loading = false, editing = true), ListPageActions.None, showBack = false, statusBar = false)
            }
        }
    }

    @org.junit.Test
    fun friends_hub_two_columns() = paparazzi.snapshot {
        Frame { Box(Modifier.fillMaxSize()) { PhoneFriendsContent(FriendsUiState(hub, loading = false), FriendsActions.None) } }
    }
}

/** A 600 dp tablet keeps one pane. */
class PhoneSocialSmallTabletTest {
    @get:org.junit.Rule
    val paparazzi = Paparazzi(deviceConfig = Tablet, maxPercentDifference = 0.1)

    @org.junit.Test
    fun list_shared_read_tablet() = paparazzi.snapshot {
        Frame {
            PhoneListPageContent(
                ListEditorUiState("12", info = jul, items = listItems, loading = false),
                ListPageActions.None,
            )
        }
    }
}
