package io.github.steffenbb.lanterntv.core.ui

import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Filter
import io.github.steffenbb.lanterntv.api.model.Sort
import io.github.steffenbb.lanterntv.core.FakeProfile
import io.github.steffenbb.lanterntv.core.MockApi
import io.github.steffenbb.lanterntv.core.data.BrowseRepository
import io.github.steffenbb.lanterntv.core.data.FeedbackRepository
import io.github.steffenbb.lanterntv.core.data.ImpressionReporter
import io.github.steffenbb.lanterntv.core.data.PageDiskCache
import io.github.steffenbb.lanterntv.core.data.PageRepository
import io.github.steffenbb.lanterntv.core.data.TitleRepository
import io.github.steffenbb.lanterntv.core.data.WhyRepository
import io.github.steffenbb.lanterntv.core.json
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.net.ClientInfo
import io.github.steffenbb.lanterntv.core.net.ClientInfoProvider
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LanternBrowseViewModelTest {
    private val profile = FakeProfile()
    private var fail = false

    private val mock = MockApi { request ->
        val p = request.url.parameters
        val sort = p["sort"] ?: "recommended"
        if (fail) return@MockApi json("""{"error":"upstream_unavailable"}""", HttpStatusCode.BadGateway)
        val cursor = p["cursor"]
        val prefix = "$sort${if (p["kinds"] != null) "-k" else ""}"
        val ids = if (cursor == null) listOf("${prefix}1", "${prefix}2") else listOf("${prefix}3")
        val next = if (cursor == null) "\"c2\"" else "null"
        val items = ids.joinToString(",") { """{"id":"$it","kind":"movie","title":"$it"}""" }
        json(
            """{"rowId":"r1","title":"Krimi","items":[$items],"total":3,"cursor":$next,
               "sorts":["recommended","title"],"facets":{"genres":{"Krimi":3,"Drama":0},"decades":{"1990":2}}}""",
        )
    }

    private fun TestScope.viewModel(): Pair<LanternBrowseViewModel, FeedbackRepository> {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        mock.dispatcher = StandardTestDispatcher(testScheduler)
        val pages = PageRepository(
            mock.api, PageDiskCache(Files.createTempDirectory("b").toFile()), profile.tracker,
            ClientInfoProvider { ClientInfo("tv", "da") }, backgroundScope,
        )
        val feedback = FeedbackRepository(
            mock.api, pages, TitleRepository(mock.api, profile.tracker), WhyRepository(mock.api, profile.tracker),
            profile.tracker, backgroundScope,
        )
        val vm = LanternBrowseViewModel(
            "r1", "home", BrowseRepository(mock.api, profile.tracker), feedback,
            ImpressionReporter(mock.api, backgroundScope), pageSize = 2,
        )
        return vm to feedback
    }

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun loadsThenPagesByCursor() = runTest {
        val (vm, _) = viewModel()
        advanceUntilIdle()
        val first = vm.state.value
        assertFalse(first.loading)
        assertEquals("Krimi", first.title)
        assertEquals(listOf("recommended1", "recommended2"), first.items.map { it.id })
        assertEquals(listOf(Sort.RECOMMENDED, Sort.TITLE), first.sorts)
        assertEquals(mapOf("Krimi" to 3), first.facets.genres)
        assertFalse(first.endReached)
        assertEquals("home", mock.requests.single().url.parameters["page"])
        assertEquals("2", mock.requests.single().url.parameters["limit"])

        vm.loadMore()
        advanceUntilIdle()
        assertEquals("c2", mock.requests.last().url.parameters["cursor"])
        assertEquals(3, vm.state.value.items.size)
        assertTrue(vm.state.value.endReached)

        vm.loadMore()
        advanceUntilIdle()
        assertEquals(2, mock.requests.size)
    }

    @Test
    fun sortStartsAgainAndDropsTheOldAnswer() = runTest {
        val (vm, _) = viewModel()
        advanceUntilIdle()
        // A next page still on its way for the old sort must not land in the new list.
        vm.loadMore()
        vm.setSort(Sort.TITLE)
        advanceUntilIdle()
        assertEquals("title", mock.requests.last().url.parameters["sort"])
        assertNull(mock.requests.last().url.parameters["cursor"])
        assertEquals(listOf("title1", "title2"), vm.state.value.items.map { it.id })
        assertEquals(Sort.TITLE, vm.state.value.sort)
    }

    @Test
    fun aDraftIsOnlyShownWhenApplied() = runTest {
        val (vm, _) = viewModel()
        advanceUntilIdle()
        vm.toggleKind(CardKind.MOVIE)
        vm.setDecade(1990)
        runCurrent()
        val drafting = vm.state.value
        assertTrue(drafting.draftChanged)
        assertEquals(0, drafting.activeFilterCount)
        assertEquals(1, mock.requests.size)

        vm.apply()
        advanceUntilIdle()
        val applied = vm.state.value
        assertEquals(2, applied.activeFilterCount)
        assertFalse(applied.draftChanged)
        assertEquals("movie", mock.requests.last().url.parameters["kinds"])
        assertEquals("1990", mock.requests.last().url.parameters["yearFrom"])
        assertEquals("1999", mock.requests.last().url.parameters["yearTo"])
        assertEquals(listOf("recommended-k1", "recommended-k2"), applied.items.map { it.id })

        vm.clearFilters()
        advanceUntilIdle()
        assertEquals(Filter(), vm.state.value.filter)
        assertNull(mock.requests.last().url.parameters["kinds"])
    }

    @Test
    fun discardingADraftKeepsTheResults() = runTest {
        val (vm, _) = viewModel()
        advanceUntilIdle()
        vm.toggleGenre("Krimi")
        vm.discardDraft()
        runCurrent()
        assertEquals(Filter(), vm.state.value.draft)
        vm.apply()
        advanceUntilIdle()
        assertEquals(1, mock.requests.size)
    }

    @Test
    fun failureAndRetry() = runTest {
        fail = true
        val (vm, _) = viewModel()
        advanceUntilIdle()
        assertEquals(ApiFailure.Server(502, "upstream_unavailable"), vm.state.value.failure)
        assertFalse(vm.state.value.loading)
        fail = false
        vm.retry()
        advanceUntilIdle()
        assertNull(vm.state.value.failure)
        assertEquals(2, vm.state.value.items.size)
    }

    @Test
    fun hiddenCardsLeaveTheGridAtOnce() = runTest {
        val (vm, feedback) = viewModel()
        advanceUntilIdle()
        vm.notForMe(vm.state.value.items.first())
        runCurrent()
        assertEquals(listOf("recommended2"), vm.state.value.items.map { it.id })
        vm.undoNotForMe(io.github.steffenbb.lanterntv.core.card("recommended1"))
        runCurrent()
        assertEquals(2, vm.state.value.items.size)
        advanceUntilIdle()
        assertEquals(emptySet(), feedback.hidden.value)
    }
}
