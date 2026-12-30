package io.github.steffenbb.lanterntv.core.ui

import io.github.steffenbb.lanterntv.api.model.Filter
import io.github.steffenbb.lanterntv.api.model.Sort
import io.github.steffenbb.lanterntv.core.FakeProfile
import io.github.steffenbb.lanterntv.core.MockApi
import io.github.steffenbb.lanterntv.core.data.BrowseMemory
import io.github.steffenbb.lanterntv.core.data.BrowseRepository
import io.github.steffenbb.lanterntv.core.data.FeedbackRepository
import io.github.steffenbb.lanterntv.core.data.GenresRepository
import io.github.steffenbb.lanterntv.core.data.ImpressionReporter
import io.github.steffenbb.lanterntv.core.data.PageDiskCache
import io.github.steffenbb.lanterntv.core.data.PageRepository
import io.github.steffenbb.lanterntv.core.data.TitleRepository
import io.github.steffenbb.lanterntv.core.data.WhyRepository
import io.github.steffenbb.lanterntv.core.json
import io.github.steffenbb.lanterntv.core.net.ClientInfo
import io.github.steffenbb.lanterntv.core.net.ClientInfoProvider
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
class LanternCatalogViewModelTest {
    private val profile = FakeProfile()
    private val memory = BrowseMemory(profile.tracker)
    /** When set, catalog answers wait for it (a slow first page). */
    private var gate: CompletableDeferred<Unit>? = null

    private val mock = MockApi { request ->
        val path = request.url.encodedPath
        if (path.endsWith("/genres")) {
            return@MockApi json("""{"type":"movie","genres":[{"name":"Krimi","count":40},{"name":"Drama","count":30}]}""")
        }
        gate?.await()
        val p = request.url.parameters
        val prefix = "${p["sort"] ?: "recommended"}-${p["genres"] ?: "all"}"
        val cursor = p["cursor"]
        val ids = if (cursor == null) listOf("${prefix}1", "${prefix}2") else listOf("${prefix}3")
        val next = if (cursor == null) "\"c2\"" else "null"
        val items = ids.joinToString(",") { """{"id":"$it","kind":"movie","title":"$it"}""" }
        json(
            """{"rowId":"catalog:movie","title":"Alle film","items":[$items],"total":3,"cursor":$next,
               "sorts":["popular","recommended","title","rating"],
               "facets":{"countries":{"DK":2,"SE":0},"ageRatings":{"A":1,"15":2}}}""",
        )
    }

    private fun TestScope.viewModel(genre: String? = null): LanternCatalogViewModel {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        mock.dispatcher = StandardTestDispatcher(testScheduler)
        val pages = PageRepository(
            mock.api, PageDiskCache(Files.createTempDirectory("c").toFile()), profile.tracker,
            ClientInfoProvider { ClientInfo("mobile", "da") }, backgroundScope,
        )
        val feedback = FeedbackRepository(
            mock.api, pages, TitleRepository(mock.api, profile.tracker), WhyRepository(mock.api, profile.tracker),
            profile.tracker, backgroundScope,
        )
        return LanternCatalogViewModel(
            "movie", genre, BrowseRepository(mock.api, profile.tracker), GenresRepository(mock.api, profile.tracker),
            feedback, ImpressionReporter(mock.api, backgroundScope), memory, pageSize = 2,
        )
    }

    private fun catalogRequests() = mock.requests.filter { it.url.encodedPath == "/v1/catalog/movie" }

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun opensPopularWithTheGenreAndSmallPages() = runTest {
        val vm = viewModel("Krimi")
        advanceUntilIdle()
        val state = vm.state.value
        assertEquals(Sort.POPULAR, state.sort)
        assertEquals(setOf("Krimi"), state.filter.genres)
        assertEquals(listOf("popular-Krimi1", "popular-Krimi2"), state.items.map { it.id })
        assertEquals(mapOf("DK" to 2), state.facets.countries)
        assertEquals(mapOf("A" to 1, "15" to 2), state.facets.ageRatings)
        assertEquals(listOf("Krimi", "Drama"), vm.genres.value.map { it.name })
        val first = catalogRequests().single().url.parameters
        assertEquals("popular", first["sort"])
        assertEquals("2", first["limit"])
        assertNull(first["cursor"])
        // A genre from a tile counts as a choice "Nulstil" can clear.
        assertTrue(state.canReset)
    }

    @Test
    fun sortAndFiltersAreRememberedPerTypeAndResetForgetsThem() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        vm.setSort(Sort.RATING)
        vm.setMaxAgeRating("11")
        vm.toggleCountry("DK")
        vm.apply()
        advanceUntilIdle()
        assertTrue(vm.state.value.canReset)

        // The next catalog grid opens the same way; a genre tile replaces only the genre.
        val again = viewModel("Drama")
        advanceUntilIdle()
        assertEquals(Sort.RATING, again.state.value.sort)
        assertEquals(Filter(genres = setOf("Drama"), countries = setOf("DK"), maxAgeRating = "11"), again.state.value.filter)
        val p = catalogRequests().last().url.parameters
        assertEquals("rating", p["sort"])
        assertEquals("DK", p["countries"])

        again.reset()
        advanceUntilIdle()
        assertEquals(Sort.POPULAR, again.state.value.sort)
        assertEquals(Filter(), again.state.value.filter)
        assertNull(memory[BrowseMemory.keyForCatalog("movie")])
    }

    @Test
    fun genreChipsSwitchInPlace() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        vm.selectGenre("Krimi")
        advanceUntilIdle()
        assertEquals("Krimi", vm.selectedGenre())
        assertEquals("Krimi", catalogRequests().last().url.parameters["genres"])
        val count = catalogRequests().size
        vm.selectGenre("Krimi")
        advanceUntilIdle()
        assertEquals(count, catalogRequests().size)
        vm.selectGenre(null)
        advanceUntilIdle()
        assertNull(catalogRequests().last().url.parameters["genres"])
    }

    /** Lazy loading: the old grid stays (dimmed) while a new sort loads, and a stale page never lands. */
    @Test
    fun aNewSortKeepsTheOldGridUntilItsFirstPageAndCancelsPaging() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        gate = CompletableDeferred()
        vm.loadMore()
        runCurrent()
        assertTrue(vm.state.value.loadingMore)
        vm.setSort(Sort.TITLE)
        runCurrent()
        val waiting = vm.state.value
        assertTrue(waiting.refreshing)
        assertEquals(listOf("popular-all1", "popular-all2"), waiting.items.map { it.id })
        gate!!.complete(Unit)
        advanceUntilIdle()
        val done = vm.state.value
        assertFalse(done.refreshing)
        assertEquals(listOf("title-all1", "title-all2"), done.items.map { it.id })
        assertFalse(done.endReached)

        // Paging continues for the new sort from its own cursor.
        vm.loadMore()
        advanceUntilIdle()
        assertEquals(listOf("title-all1", "title-all2", "title-all3"), vm.state.value.items.map { it.id })
        assertEquals("c2", catalogRequests().last().url.parameters["cursor"])
        assertTrue(vm.state.value.endReached)
    }

    @Test
    fun rowGridsRememberPerBaseKind() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        mock.dispatcher = StandardTestDispatcher(testScheduler)
        val feedback = FeedbackRepository(
            mock.api,
            PageRepository(mock.api, PageDiskCache(Files.createTempDirectory("r").toFile()), profile.tracker, ClientInfoProvider { ClientInfo("mobile", "da") }, backgroundScope),
            TitleRepository(mock.api, profile.tracker), WhyRepository(mock.api, profile.tracker), profile.tracker, backgroundScope,
        )
        fun row(id: String) = LanternBrowseViewModel(
            BrowseSource.PageRow(id, "movie"), BrowseRepository(mock.api, profile.tracker), feedback,
            ImpressionReporter(mock.api, backgroundScope), memory, null, 2,
        )
        val first = row("movie.theme:2")
        advanceUntilIdle()
        first.setSort(Sort.TITLE)
        advanceUntilIdle()
        assertEquals(Sort.TITLE, row("tv.theme:9").state.value.sort)
        assertEquals(Sort.RECOMMENDED, row("because:4").state.value.sort)
    }
}
