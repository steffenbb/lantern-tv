package io.github.steffenbb.lanterntv.core.data

import io.github.steffenbb.lanterntv.core.FakeProfile
import io.github.steffenbb.lanterntv.core.MockApi
import io.github.steffenbb.lanterntv.core.json
import io.github.steffenbb.lanterntv.core.net.ClientInfo
import io.github.steffenbb.lanterntv.core.net.ClientInfoProvider
import io.github.steffenbb.lanterntv.core.net.LanternResult
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class FeedbackRepositoryTest {
    private val profile = FakeProfile()
    private var gate: CompletableDeferred<Unit>? = null
    private var fail = false

    private val mock = MockApi {
        gate?.await()
        if (fail) json("""{"error":"upstream_unavailable"}""", HttpStatusCode.BadGateway) else json("""{"ok":true}""")
    }

    private fun TestScope.repository(): FeedbackRepository {
        mock.dispatcher = StandardTestDispatcher(testScheduler)
        val pages = PageRepository(
            mock.api,
            PageDiskCache(Files.createTempDirectory("fb").toFile()),
            profile.tracker,
            ClientInfoProvider { ClientInfo("mobile", "da") },
            backgroundScope,
        )
        return FeedbackRepository(
            mock.api,
            pages,
            TitleRepository(mock.api, profile.tracker),
            WhyRepository(mock.api, profile.tracker),
            profile.tracker,
            backgroundScope,
        )
    }

    private suspend fun bodies() = mock.requests.map { String(it.body.toByteArray()) }

    @Test
    fun notForMeHidesBeforeTheServerAnswersAndUndoShowsAgain() = runTest {
        val repo = repository()
        gate = CompletableDeferred()

        val hide = repo.notForMe("movie-1")
        assertEquals(setOf("movie-1"), repo.hidden.value)
        runCurrent()
        assertEquals(1, mock.requests.size)

        val undo = repo.undoNotForMe("movie-1")
        assertEquals(emptySet(), repo.hidden.value)

        gate!!.complete(Unit)
        assertIs<LanternResult.Ok<Unit>>(hide.await())
        assertIs<LanternResult.Ok<Unit>>(undo.await())
        assertEquals(
            listOf(
                """{"action":"not_for_me","contentId":"movie-1"}""",
                """{"action":"undo_not_for_me","contentId":"movie-1"}""",
            ),
            bodies(),
        )
        assertEquals(emptySet(), repo.hidden.value)
    }

    @Test
    fun aFailedHideComesBackAndIsReported() = runTest {
        val repo = repository()
        fail = true
        val failures = mutableListOf<FeedbackFailure>()
        backgroundScope.launchCollect(repo, failures)
        runCurrent()

        val result = repo.notForMe("movie-2").await()
        assertIs<LanternResult.Err>(result)
        assertEquals(emptySet(), repo.hidden.value)
        runCurrent()
        assertEquals("movie-2", failures.single().contentId)
    }

    @Test
    fun notNowHidesAndRateSendsTheValue() = runTest {
        val repo = repository()
        repo.notNow("series-1").await()
        assertTrue("series-1" in repo.hidden.value)
        repo.rate("series-1", 8f).await()
        assertEquals("""{"action":"rate","contentId":"series-1","value":8.0}""", bodies().last())
    }

    @Test
    fun aProfileSwitchForgetsHiddenCards() = runTest {
        val repo = repository()
        repo.notForMe("movie-1").await()
        profile.key = "server|acc|p2"
        profile.tracker.current()
        assertEquals(emptySet(), repo.hidden.value)
    }

    @Test
    fun fewerRowHidesTheRowAtOnceAndUndoBringsItBack() = runTest {
        val repo = repository()
        gate = CompletableDeferred()
        val hide = repo.fewerRow("movie.theme:2", "theme")
        assertEquals(setOf(HiddenRow("movie.theme:2", "theme")), repo.hiddenRows.value)
        val undo = repo.undoFewerRow("movie.theme:2")
        assertEquals(emptySet(), repo.hiddenRows.value)
        gate!!.complete(Unit)
        hide.await()
        undo.await()
        assertEquals(
            listOf(
                """{"action":"fewer_row","contentId":"","rowId":"movie.theme:2"}""",
                """{"action":"undo_fewer_row","contentId":"","rowId":"movie.theme:2"}""",
            ),
            bodies(),
        )
    }

    @Test
    fun aFailedFewerRowComesBack() = runTest {
        val repo = repository()
        fail = true
        assertIs<LanternResult.Err>(repo.fewerRow("r1", "because").await())
        assertEquals(emptySet(), repo.hiddenRows.value)
    }

    private fun CoroutineScope.launchCollect(repo: FeedbackRepository, into: MutableList<FeedbackFailure>) =
        launch(Dispatchers.Unconfined) { repo.failures.collect { into += it } }
}
