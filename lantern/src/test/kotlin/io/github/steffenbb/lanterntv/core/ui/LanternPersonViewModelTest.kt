package io.github.steffenbb.lanterntv.core.ui

import io.github.steffenbb.lanterntv.core.FakeProfile
import io.github.steffenbb.lanterntv.core.MockApi
import io.github.steffenbb.lanterntv.core.data.FeedbackRepository
import io.github.steffenbb.lanterntv.core.data.ImpressionReporter
import io.github.steffenbb.lanterntv.core.data.PageDiskCache
import io.github.steffenbb.lanterntv.core.data.PageRepository
import io.github.steffenbb.lanterntv.core.data.PersonRepository
import io.github.steffenbb.lanterntv.core.data.TitleRepository
import io.github.steffenbb.lanterntv.core.data.WhyRepository
import io.github.steffenbb.lanterntv.core.json
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.net.ClientInfo
import io.github.steffenbb.lanterntv.core.net.ClientInfoProvider
import io.github.steffenbb.lanterntv.core.net.getOrNull
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LanternPersonViewModelTest {
    private val profile = FakeProfile()
    /** When set, follow answers wait for it. */
    private var gate: CompletableDeferred<Unit>? = null
    private var followStatus = HttpStatusCode.OK

    private val mock = MockApi { request ->
        val path = request.url.encodedPath
        if (path.endsWith("/follow")) {
            gate?.await()
            val want = String(request.body.toByteArray()).contains("true")
            if (followStatus != HttpStatusCode.OK) return@MockApi json("""{"error":"upstream_unavailable"}""", followStatus)
            return@MockApi json("""{"ok":true,"following":$want}""")
        }
        json("""{"id":"287","name":"Brad Pitt","following":false,"rows":[]}""")
    }

    private fun TestScope.viewModel(): Pair<LanternPersonViewModel, PersonRepository> {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        mock.dispatcher = StandardTestDispatcher(testScheduler)
        val pages = PageRepository(
            mock.api, PageDiskCache(Files.createTempDirectory("p").toFile()), profile.tracker,
            ClientInfoProvider { ClientInfo("mobile", "da") }, backgroundScope,
        )
        val feedback = FeedbackRepository(
            mock.api, pages, TitleRepository(mock.api, profile.tracker), WhyRepository(mock.api, profile.tracker),
            profile.tracker, backgroundScope,
        )
        val people = PersonRepository(mock.api, profile.tracker)
        return LanternPersonViewModel("287", people, feedback, ImpressionReporter(mock.api, backgroundScope)) to people
    }

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun followFlipsAtOnceThenTakesTheServersAnswer() = runTest {
        val (vm, people) = viewModel()
        advanceUntilIdle()
        assertFalse(vm.state.value.following)

        gate = CompletableDeferred()
        vm.toggleFollow()
        runCurrent()
        assertTrue(vm.state.value.following, "optimistic")
        assertTrue(vm.state.value.followPending)
        vm.toggleFollow() // ignored while one is on its way
        gate!!.complete(Unit)
        advanceUntilIdle()

        assertTrue(vm.state.value.following)
        assertFalse(vm.state.value.followPending)
        val follows = mock.requests.filter { it.url.encodedPath == "/v1/people/287/follow" }
        assertEquals(1, follows.size)
        assertEquals(HttpMethod.Post, follows.single().method)
        assertEquals("""{"follow":true}""", String(follows.single().body.toByteArray()))
        // The cached page follows too, so coming back shows "Følger".
        assertTrue(people.person("287").getOrNull()!!.following)

        vm.toggleFollow()
        advanceUntilIdle()
        assertFalse(vm.state.value.following)
        assertEquals("""{"follow":false}""", String(mock.requests.last().body.toByteArray()))
    }

    @Test
    fun aFailedFollowRollsBack() = runTest {
        val (vm, _) = viewModel()
        advanceUntilIdle()
        followStatus = HttpStatusCode.BadGateway
        gate = CompletableDeferred()
        vm.toggleFollow()
        runCurrent()
        assertTrue(vm.state.value.following)
        gate!!.complete(Unit)
        advanceUntilIdle()
        assertFalse(vm.state.value.following)
        assertFalse(vm.state.value.followPending)
        assertIs<ApiFailure.Server>(vm.state.value.followFailure)

        followStatus = HttpStatusCode.OK
        vm.toggleFollow()
        advanceUntilIdle()
        assertTrue(vm.state.value.following)
        assertNull(vm.state.value.followFailure)
    }
}
