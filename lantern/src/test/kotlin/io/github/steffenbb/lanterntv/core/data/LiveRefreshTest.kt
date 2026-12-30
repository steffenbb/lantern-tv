package io.github.steffenbb.lanterntv.core.data

import io.github.steffenbb.lanterntv.core.FakeProfile
import io.github.steffenbb.lanterntv.core.MockApi
import io.github.steffenbb.lanterntv.core.diag.HygDiag
import io.github.steffenbb.lanterntv.core.json
import io.github.steffenbb.lanterntv.core.net.ClientInfo
import io.github.steffenbb.lanterntv.core.net.ClientInfoProvider
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LiveRefreshTest {
    private val mock = MockApi { request ->
        when (request.url.encodedPath) {
            "/v1/app/flags" -> json("""{"diag":false}""")
            else -> json("""{"ok":true}""", HttpStatusCode.Accepted)
        }
    }
    private var signalsAsked = 0

    private fun TestScope.live(): LiveRefresh {
        mock.dispatcher = StandardTestDispatcher(testScheduler)
        val pages = PageRepository(
            mock.api,
            PageDiskCache(Files.createTempDirectory("live").toFile(), StandardTestDispatcher(testScheduler)),
            FakeProfile().tracker,
            ClientInfoProvider { ClientInfo("tv", "da") },
            backgroundScope,
        )
        return LiveRefresh(
            mock.api, pages, FinishedTitles(), backgroundScope,
            localProgress = { id -> if (id == "movie-1") 5_700L to 6_000L else null },
            signals = { signalsAsked++; MutableSharedFlow<Unit>() },
        )
    }

    private suspend fun events() = mock.requests.filter { it.url.encodedPath == "/v1/events" }.map { String(it.body.toByteArray()) }

    @Test
    fun aPlayFromATileIsReportedWhenAPageShowsAgainOnce() = runTest {
        val live = live()
        live.playbackStarted("movie-1")
        assertEquals(1, live.playbacks)
        live.returnedFromPlayer()
        runCurrent()
        live.returnedFromPlayer()
        runCurrent()
        val sent = events()
        assertEquals(1, sent.size, sent.toString())
        assertTrue(""""id":"movie-1"""" in sent.single() && """"state":"finished"""" in sent.single(), sent.single())
    }

    @Test
    fun aPlayTheTitlePageReportedIsNotReportedAgain() = runTest {
        val live = live()
        live.playbackStarted("movie-2")
        live.playbackEnded("movie-2", 100, 6_000)
        live.returnedFromPlayer()
        runCurrent()
        assertEquals(1, events().size, mock.requests.map { it.url.toString() }.toString())
    }

    @Test
    fun theHomeSocketIsListenedToFromTheFirstPageOn() = runTest {
        val live = live()
        assertEquals(0, signalsAsked)
        live.ensureStarted()
        live.ensureStarted()
        assertEquals(1, signalsAsked)
    }

    @Test
    fun diagnosticsAreOffUnlessTheServerSaysAndOnlyOnLanternPages() = runTest {
        val live = live()
        HygDiag.start(mock.api, backgroundScope, "test")
        runCurrent()
        HygDiag.shell(true)
        assertFalse(HygDiag.on)
        var built = false
        HygDiag.log { built = true; "never" }
        assertFalse(built)
        HygDiag.shell(false)
        assertTrue(mock.requests.none { it.url.encodedPath == "/v1/app/diag" })
        live.ensureStarted()
    }
}
