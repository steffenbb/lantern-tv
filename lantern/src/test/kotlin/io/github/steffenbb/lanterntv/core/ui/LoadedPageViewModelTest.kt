package io.github.steffenbb.lanterntv.core.ui

import io.github.steffenbb.lanterntv.core.FakeProfile
import io.github.steffenbb.lanterntv.core.MockApi
import io.github.steffenbb.lanterntv.core.net.ClientInfo
import io.github.steffenbb.lanterntv.core.net.ClientInfoProvider
import io.github.steffenbb.lanterntv.core.data.DiscoveryRepository
import io.github.steffenbb.lanterntv.core.data.FeedbackRepository
import io.github.steffenbb.lanterntv.core.data.ImpressionReporter
import io.github.steffenbb.lanterntv.core.data.PageDiskCache
import io.github.steffenbb.lanterntv.core.data.PageRepository
import io.github.steffenbb.lanterntv.core.data.TitleRepository
import io.github.steffenbb.lanterntv.core.data.WhyRepository
import io.github.steffenbb.lanterntv.core.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * Brand and film series pages, created as on a phone: viewModelScope on an
 * immediate dispatcher, so loading starts inside the constructor. It used to
 * start before the subclass's own properties were set and crash the app.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LoadedPageViewModelTest {
    private val profile = FakeProfile()
    private val mock = MockApi { request ->
        val path = request.url.encodedPath
        when {
            path.contains("/brands/") -> json(
                """{"brand":{"id":"network-213","kind":"network","name":"Netflix","count":2},
                   "rows":[{"id":"brand:network-213:popular","kind":"brand_popular","style":"poster","title":"Populært",
                   "items":[{"id":"movie-1","kind":"movie","title":"Druk"}]}]}""",
            )
            else -> json("""{"id":"collection:7","rows":[{"id":"film_series","kind":"collection","style":"poster","title":"Harry Potter","items":[{"id":"movie-2","kind":"movie","title":"De vises sten"}]}]}""")
        }
    }

    private fun TestScope.deps(): Triple<DiscoveryRepository, FeedbackRepository, ImpressionReporter> {
        // Like Dispatchers.Main.immediate: a launch runs at once.
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        mock.dispatcher = UnconfinedTestDispatcher(testScheduler)
        val titles = TitleRepository(mock.api, profile.tracker)
        val pages = PageRepository(
            mock.api, PageDiskCache(Files.createTempDirectory("t").toFile()), profile.tracker,
            ClientInfoProvider { ClientInfo("mobile", "da") }, backgroundScope,
        )
        val feedback = FeedbackRepository(mock.api, pages, titles, WhyRepository(mock.api, profile.tracker), profile.tracker, backgroundScope)
        return Triple(DiscoveryRepository(mock.api, profile.tracker), feedback, ImpressionReporter(mock.api, backgroundScope))
    }

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun brandPageLoadsWhenLoadingStartsAtOnce() = runTest {
        val (discovery, feedback, impressions) = deps()
        val vm = LanternBrandViewModel("network-213", discovery, feedback, impressions)
        advanceUntilIdle()
        assertEquals("Netflix", assertNotNull(vm.brand.value).name)
        assertEquals(listOf("brand:network-213:popular"), vm.page.value.rows.map { it.id })
    }

    @Test
    fun filmSeriesPageLoadsWhenLoadingStartsAtOnce() = runTest {
        val (discovery, feedback, impressions) = deps()
        val vm = LanternCollectionViewModel("7", discovery, feedback, impressions)
        advanceUntilIdle()
        assertEquals("film_series", vm.page.value.rows.single().id)
    }
}
