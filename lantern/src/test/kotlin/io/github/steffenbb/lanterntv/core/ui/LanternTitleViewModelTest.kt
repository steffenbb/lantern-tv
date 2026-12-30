package io.github.steffenbb.lanterntv.core.ui

import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.SeasonSummary
import io.github.steffenbb.lanterntv.api.model.TitleDetail
import io.github.steffenbb.lanterntv.core.FakeProfile
import io.github.steffenbb.lanterntv.core.MockApi
import io.github.steffenbb.lanterntv.core.data.FeedbackRepository
import io.github.steffenbb.lanterntv.core.data.ImpressionReporter
import io.github.steffenbb.lanterntv.core.data.PageDiskCache
import io.github.steffenbb.lanterntv.core.data.PageRepository
import io.github.steffenbb.lanterntv.core.data.TitleRepository
import io.github.steffenbb.lanterntv.core.data.TrackingRepository
import io.ktor.client.engine.mock.toByteArray
import io.github.steffenbb.lanterntv.core.data.WhyRepository
import io.github.steffenbb.lanterntv.core.json
import io.github.steffenbb.lanterntv.core.net.ClientInfo
import io.github.steffenbb.lanterntv.core.net.ClientInfoProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class LanternTitleViewModelTest {
    private val profile = FakeProfile()
    private val seasonCalls = AtomicInteger()

    /** Episode 1's progress as the server has it; moves "while playing". */
    @Volatile private var progress = 0.1f
    @Volatile private var watchedStatus = io.ktor.http.HttpStatusCode.OK
    @Volatile private var gate = kotlinx.coroutines.CompletableDeferred(Unit)

    private val mock = MockApi { request ->
        val path = request.url.encodedPath
        when {
            path.endsWith("/watched") -> gate.await().let { json("""{"tracked":true,"status":"watching","progress":3,"progressTotal":10}""", watchedStatus) }
            path.contains("/seasons/") -> {
                seasonCalls.incrementAndGet()
                val n = path.substringAfterLast('/')
                json("""{"seriesId":"series-1","number":$n,"episodes":[{"id":"ep-$n-1","number":1,"progress":$progress}]}""")
            }
            else -> json(
                """{"card":{"id":"series-1","kind":"series","title":"Borgen","meta":["S2:E5","12 min tilbage"]},
                   "playContentId":"episode-tvdb-99","resumeSeconds":30,
                   "seasons":[{"number":0,"contentId":"season-0"},{"number":1,"contentId":"season-1"},{"number":2,"contentId":"season-2"}]}""",
            )
        }
    }

    private fun TestScope.viewModel(): LanternTitleViewModel {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        mock.dispatcher = StandardTestDispatcher(testScheduler)
        val titles = TitleRepository(mock.api, profile.tracker)
        val pages = PageRepository(
            mock.api, PageDiskCache(Files.createTempDirectory("t").toFile()), profile.tracker,
            ClientInfoProvider { ClientInfo("mobile", "da") }, backgroundScope,
        )
        val why = WhyRepository(mock.api, profile.tracker)
        val feedback = FeedbackRepository(mock.api, pages, titles, why, profile.tracker, backgroundScope)
        val tracking = TrackingRepository(mock.api, titles, pages, why, profile.tracker)
        return LanternTitleViewModel("series-1", titles, feedback, ImpressionReporter(mock.api, backgroundScope), tracking)
    }

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun opensOnTheSeasonOfTheNextEpisodeNotTheFirst() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(2, vm.state.value.selectedSeason)
        assertEquals(2, vm.state.value.episodes?.number)
    }

    @Test
    fun refreshAfterPlaybackAsksForTheOpenSeasonAgain() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        vm.selectSeason(1)
        advanceUntilIdle()
        assertEquals(0.1f, vm.state.value.episodes?.episodes?.single()?.progress)

        progress = 0.6f
        vm.refresh()
        advanceUntilIdle()
        assertEquals(1, vm.state.value.selectedSeason, "the tab stays where it was")
        assertEquals(0.6f, vm.state.value.episodes?.episodes?.single()?.progress)
    }

    @Test
    fun aSeasonTabAlreadyShownIsNotAskedAgain() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        val before = seasonCalls.get()
        vm.selectSeason(2)
        advanceUntilIdle()
        assertEquals(before, seasonCalls.get())
        // Leaving and coming back uses the cache …
        vm.selectSeason(1)
        advanceUntilIdle()
        vm.selectSeason(2)
        advanceUntilIdle()
        assertEquals(before + 1, seasonCalls.get())
        // … unless forced.
        vm.selectSeason(2, force = true)
        advanceUntilIdle()
        assertEquals(before + 2, seasonCalls.get())
    }

    @Test
    fun defaultSeasonFallsBackToTheFirstRegularSeason() {
        val detail = TitleDetail(
            card = Card("s", CardKind.SERIES, "S"),
            playContentId = "episode-1",
            seasons = listOf(SeasonSummary(0, contentId = "episode-1"), SeasonSummary(1), SeasonSummary(2)),
        )
        // A season's id equal to the episode's id once picked Specials; now only the code decides.
        assertEquals(1, LanternTitleViewModel.defaultSeason(detail))
        assertEquals(2, LanternTitleViewModel.defaultSeason(detail.copy(card = detail.card.copy(meta = listOf("S2:E3")))))
        // A code for a season the title does not list is ignored.
        assertEquals(1, LanternTitleViewModel.defaultSeason(detail.copy(card = detail.card.copy(meta = listOf("S9:E1")))))
    }

    @Test
    fun anEpisodeMarkedSeenFlipsAtOnceAndIsSent() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        val episode = vm.state.value.episodes!!.episodes.single()
        gate = kotlinx.coroutines.CompletableDeferred()
        vm.setEpisodeWatched(episode, true)
        testScheduler.runCurrent()
        kotlin.test.assertTrue(vm.state.value.episodes!!.episodes.single().watched, "flipped before the server answers")
        gate.complete(Unit)
        advanceUntilIdle()
        val sent = mock.requests.single { it.url.encodedPath == "/v1/titles/series-1/watched" }
        assertEquals("""{"watched":true,"season":2,"episode":1}""", String(sent.body.toByteArray()))
        advanceUntilIdle()
        assertEquals(3, vm.state.value.tracking?.progress)
    }

    @Test
    fun aFailedMarkIsRolledBack() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        watchedStatus = io.ktor.http.HttpStatusCode.BadGateway
        val episode = vm.state.value.episodes!!.episodes.single()
        vm.setEpisodeWatched(episode, true)
        advanceUntilIdle()
        kotlin.test.assertFalse(vm.state.value.episodes!!.episodes.single().watched)
        kotlin.test.assertFalse(vm.state.value.trackingBusy)
    }
}
