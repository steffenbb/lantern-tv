package io.github.steffenbb.lanterntv.core.wave

import io.github.steffenbb.lanterntv.core.FakeProfile
import io.github.steffenbb.lanterntv.core.MockApi
import io.github.steffenbb.lanterntv.core.data.PageDiskCache
import io.github.steffenbb.lanterntv.core.data.PageRepository
import io.github.steffenbb.lanterntv.core.json
import io.github.steffenbb.lanterntv.core.net.ClientInfo
import io.github.steffenbb.lanterntv.core.net.ClientInfoProvider
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

/** Pages poll `GET /v1/pages/{id}/version` on resume and fetch again only when it moved on. */
class PageVersionTest {
    private val dir = Files.createTempDirectory("lantern-version").toFile()
    private var now = 1_000_000L
    private var version = "a1"
    private var versionRoute = true

    private val page = """{"id":"home","ttlSeconds":120,"rows":[{"id":"r1","kind":"top","style":"poster","title":"T","items":[{"id":"m1","kind":"movie","title":"M"}]}]}"""

    private val mock = MockApi { request ->
        val path = request.url.encodedPath
        when {
            path.endsWith("/version") ->
                if (versionRoute) json("""{"id":"home","version":"$version"}""") else json("""{"error":"not_found"}""", HttpStatusCode.NotFound)
            else -> json(page, HttpStatusCode.OK, "X-Page-Version" to version)
        }
    }

    private fun TestScope.repository(): PageRepository {
        mock.dispatcher = StandardTestDispatcher(testScheduler)
        return PageRepository(mock.api, PageDiskCache(dir, StandardTestDispatcher(testScheduler)), FakeProfile().tracker,
            ClientInfoProvider { ClientInfo("tv", "da") }, backgroundScope, clock = { now })
    }

    private fun pageFetches() = mock.requests.count { !it.url.encodedPath.endsWith("/version") }
    private fun versionPolls() = mock.requests.count { it.url.encodedPath.endsWith("/version") }

    @Test
    fun sameVersionKeepsThePage() = runTest {
        val repo = repository()
        repo.load("home")
        now += 5_000
        repo.resume("home")
        assertEquals(1, pageFetches())
        assertEquals(1, versionPolls())
    }

    @Test
    fun newVersionFetchesAgain() = runTest {
        val repo = repository()
        repo.load("home")
        version = "b2"
        now += 5_000
        repo.resume("home")
        assertEquals(2, pageFetches())
    }

    @Test
    fun stalePageLoadsWithoutPolling() = runTest {
        val repo = repository()
        repo.load("home")
        now += 200_000
        repo.resume("home")
        assertEquals(2, pageFetches())
        assertEquals(0, versionPolls())
    }

    @Test
    fun olderServerWithoutVersionRevalidatesOnlyAfterAWhile() = runTest {
        versionRoute = false
        val mockNoHeader = MockApi { json(page) }
        mockNoHeader.dispatcher = StandardTestDispatcher(testScheduler)
        val repo = PageRepository(mockNoHeader.api, PageDiskCache(dir, StandardTestDispatcher(testScheduler)), FakeProfile().tracker,
            ClientInfoProvider { ClientInfo("tv", "da") }, backgroundScope, clock = { now })
        repo.load("home")
        now += 5_000
        repo.resume("home")
        assertEquals(1, mockNoHeader.requests.size)
        now += 40_000
        repo.resume("home")
        assertEquals(2, mockNoHeader.requests.size)
    }
}
