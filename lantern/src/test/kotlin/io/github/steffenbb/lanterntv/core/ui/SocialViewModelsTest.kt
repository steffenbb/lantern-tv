package io.github.steffenbb.lanterntv.core.ui

import io.github.steffenbb.lanterntv.api.model.FriendRecommendation
import io.github.steffenbb.lanterntv.api.model.RecommendationAction
import io.github.steffenbb.lanterntv.core.FakeProfile
import io.github.steffenbb.lanterntv.core.MockApi
import io.github.steffenbb.lanterntv.core.card
import io.github.steffenbb.lanterntv.core.data.DiscoveryRepository
import io.github.steffenbb.lanterntv.core.data.FeedbackRepository
import io.github.steffenbb.lanterntv.core.data.PageDiskCache
import io.github.steffenbb.lanterntv.core.data.PageRepository
import io.github.steffenbb.lanterntv.core.data.SearchRepository
import io.github.steffenbb.lanterntv.core.data.SocialRepository
import io.github.steffenbb.lanterntv.core.data.TitleRepository
import io.github.steffenbb.lanterntv.core.data.WhyRepository
import io.github.steffenbb.lanterntv.core.data.recommendationKey
import io.github.steffenbb.lanterntv.core.json
import io.github.steffenbb.lanterntv.core.net.ClientInfo
import io.github.steffenbb.lanterntv.core.net.ClientInfoProvider
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SocialViewModelsTest {
    private val profile = FakeProfile()
    private var refuseMoves = false
    private var listRole = "collaborator"

    private val items = (1..3).joinToString(",") { """{"id":"m$it","kind":"movie","title":"Film $it"}""" }

    private val mock = MockApi { request ->
        val path = request.url.encodedPath
        when {
            path.endsWith("/v1/lists/7/info") -> json(
                """{"id":"7","name":"Jul","count":3,"role":"$listRole","editable":${listRole != "viewer"},
                   "members":[{"username":"bo","name":"Bo","owner":true},{"username":"me","name":"Mig"}]}""",
            )
            path.endsWith("/v1/lists/7") && request.method == HttpMethod.Get ->
                json("""{"rowId":"list:7","title":"Jul","items":[$items],"total":3,"cursor":null}""")
            path.endsWith("/v1/lists/7") && request.method == HttpMethod.Delete ->
                json("""{"error":"not_owner"}""", HttpStatusCode.Forbidden)
            path.endsWith("/v1/lists/7/move") ->
                if (refuseMoves) json("""{"error":"not_editable"}""", HttpStatusCode.Forbidden) else json("""{"ok":true}""")
            path.endsWith("/v1/lists/7/items") -> json("""{"ok":true}""")
            path.endsWith("/v1/lists/7/leave") -> json("""{"ok":true}""")
            path.endsWith("/v1/friends/hub") -> json(
                """{"friends":[{"username":"bo","name":"Bo","match":91}],
                   "incoming":[{"id":"5","user":{"username":"kid","name":"Kid"}}],
                   "inbox":[{"id":"11","card":{"id":"m1","kind":"movie","title":"Film 1"},"from":{"username":"bo","name":"Bo"},"note":"Se den"}],
                   "unseen":1}""",
            )
            path.endsWith("/v1/friends/requests/5") -> json("""{"state":"friends"}""")
            path.endsWith("/v1/recommendations/11") -> json("""{"ok":true}""")
            else -> json("""{"error":"not_mocked"}""", HttpStatusCode.NotFound)
        }
    }

    private fun TestScope.social(): Pair<SocialRepository, PageRepository> {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        mock.dispatcher = StandardTestDispatcher(testScheduler)
        val pages = PageRepository(
            mock.api, PageDiskCache(Files.createTempDirectory("s").toFile()), profile.tracker,
            ClientInfoProvider { ClientInfo("mobile", "da") }, backgroundScope,
        )
        return SocialRepository(mock.api, DiscoveryRepository(mock.api, profile.tracker), pages, profile.tracker) to pages
    }

    private fun bodyOf(request: HttpRequestData) = (request.body as? TextContent)?.text.orEmpty()

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun listLoadsInfoAndTitlesInOrder() = runTest {
        val (social, _) = social()
        val vm = LanternListEditorViewModel("7", social, SearchRepository(mock.api, profile.tracker))
        advanceUntilIdle()
        val state = vm.state.value
        assertEquals(listOf("m1", "m2", "m3"), state.items.map { it.id })
        assertTrue(state.editable)
        assertTrue(state.collaborator)
        assertFalse(state.owner)
        assertEquals(listOf("bo", "me"), state.info?.members?.map { it.username })
    }

    @Test
    fun aMoveShowsAtOnceAndGoesBackWhenRefused() = runTest {
        val (social, _) = social()
        val vm = LanternListEditorViewModel("7", social, SearchRepository(mock.api, profile.tracker))
        advanceUntilIdle()
        vm.move(2, 0)
        assertEquals(listOf("m3", "m1", "m2"), vm.state.value.items.map { it.id })
        advanceUntilIdle()
        val sent = mock.requests.last { it.url.encodedPath.endsWith("/move") }
        assertTrue("\"contentId\":\"m3\"" in bodyOf(sent) && "\"position\":0" in bodyOf(sent), bodyOf(sent))
        assertEquals(listOf("m3", "m1", "m2"), vm.state.value.items.map { it.id })

        refuseMoves = true
        vm.move(0, 2)
        assertEquals(listOf("m1", "m2", "m3"), vm.state.value.items.map { it.id })
        advanceUntilIdle()
        assertEquals(listOf("m3", "m1", "m2"), vm.state.value.items.map { it.id })
        assertEquals(SocialMessage.NOT_ALLOWED, vm.state.value.message)
    }

    @Test
    fun removeAddAndLeave() = runTest {
        val (social, _) = social()
        val vm = LanternListEditorViewModel("7", social, SearchRepository(mock.api, profile.tracker))
        advanceUntilIdle()
        vm.remove(vm.state.value.items[1])
        assertEquals(listOf("m1", "m3"), vm.state.value.items.map { it.id })
        assertEquals(2, vm.state.value.info?.count)
        advanceUntilIdle()
        assertEquals(SocialMessage.REMOVED, vm.state.value.message)
        vm.add(card("m9"))
        assertEquals("m9", vm.state.value.items.first().id)
        advanceUntilIdle()
        val added = bodyOf(mock.requests.last { it.url.encodedPath.endsWith("/items") })
        assertTrue("\"contentId\":\"m9\"" in added, added)

        vm.leave()
        advanceUntilIdle()
        assertTrue(vm.state.value.closed)
    }

    @Test
    fun aCollaboratorDeletingIsRefusedWithALine() = runTest {
        val (social, _) = social()
        val vm = LanternListEditorViewModel("7", social, SearchRepository(mock.api, profile.tracker))
        advanceUntilIdle()
        vm.delete()
        advanceUntilIdle()
        assertFalse(vm.state.value.closed)
        assertEquals(SocialMessage.NOT_ALLOWED, vm.state.value.message)
    }

    @Test
    fun aViewerReadsOnly() = runTest {
        listRole = "viewer"
        val (social, _) = social()
        val vm = LanternListEditorViewModel("7", social, SearchRepository(mock.api, profile.tracker))
        advanceUntilIdle()
        assertFalse(vm.state.value.editable)
        vm.setEditing(true)
        assertFalse(vm.state.value.editing)
    }

    @Test
    fun aDismissedRecommendationLeavesThePage() {
        val rec = io.github.steffenbb.lanterntv.api.model.RecommendationRef("11", io.github.steffenbb.lanterntv.api.model.FriendRef("bo", "Bo"))
        val row = io.github.steffenbb.lanterntv.api.model.Row(
            "friend_recs", "friend_recs", io.github.steffenbb.lanterntv.api.model.Style.FRIENDS, title = "Bo anbefaler",
            items = listOf(card("m1").copy(recommendation = rec), card("m2").copy(recommendation = rec.copy(id = "12"))),
        )
        val state = io.github.steffenbb.lanterntv.core.data.PageState("home", io.github.steffenbb.lanterntv.api.model.Page("home", rows = listOf(row)))
        with(LanternPageViewModel.Companion) {
            assertEquals(listOf("m2"), state.toUi(setOf(recommendationKey("11"))).rows.single().items.map { it.id })
        }
    }

    @Test
    fun friendsHubAnswersAndThanks() = runTest {
        val (social, _) = social()
        val vm = LanternFriendsViewModel(social)
        advanceUntilIdle()
        assertEquals(1, vm.state.value.unseen)
        assertEquals(1, social.unseen.value)
        val request = vm.state.value.hub!!.incoming.single()
        vm.answer(request, accept = true)
        assertTrue(vm.state.value.hub!!.incoming.isEmpty())
        assertEquals(listOf("bo", "kid"), vm.state.value.hub!!.friends.map { it.username })
        advanceUntilIdle()
        assertEquals(SocialMessage.ACCEPTED, vm.state.value.message)

        val rec: FriendRecommendation = vm.state.value.inbox.single()
        vm.recommendation(rec, RecommendationAction.THANKS)
        assertTrue(vm.state.value.inbox.single().thanked)
        assertEquals(0, vm.state.value.unseen)
        advanceUntilIdle()
        assertTrue("\"action\":\"thanks\"" in bodyOf(mock.requests.last { it.url.encodedPath.endsWith("/recommendations/11") }))
        vm.recommendation(vm.state.value.inbox.single(), RecommendationAction.DISMISS)
        assertTrue(vm.state.value.inbox.isEmpty())
    }

    @Test
    fun dismissingARecommendationHidesItsCardsAtOnce() = runTest {
        val (_, pages) = social()
        val feedback = FeedbackRepository(
            mock.api, pages, TitleRepository(mock.api, profile.tracker), WhyRepository(mock.api, profile.tracker),
            profile.tracker, backgroundScope,
        )
        feedback.dismissRecommendation("11")
        assertTrue(recommendationKey("11") in feedback.hidden.value)
        advanceUntilIdle()
        assertTrue(recommendationKey("11") in feedback.hidden.value)
    }

    @Test
    fun listOrderMoves() {
        assertEquals(listOf("b", "c", "a"), ListOrder.move(listOf("a", "b", "c"), 0, 2))
        assertEquals(listOf("c", "a", "b"), ListOrder.move(listOf("a", "b", "c"), 2, 0))
        assertEquals(listOf("a", "b", "c"), ListOrder.move(listOf("a", "b", "c"), 5, 0))
    }
}
