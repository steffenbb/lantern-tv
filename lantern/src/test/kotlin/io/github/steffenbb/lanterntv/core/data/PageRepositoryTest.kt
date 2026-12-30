package io.github.steffenbb.lanterntv.core.data

import io.github.steffenbb.lanterntv.core.FakeProfile
import io.github.steffenbb.lanterntv.core.MockApi
import io.github.steffenbb.lanterntv.core.json
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.net.ClientInfo
import io.github.steffenbb.lanterntv.core.net.ClientInfoProvider
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PageRepositoryTest {
    private val dir = Files.createTempDirectory("lantern-pages").toFile()
    private val profile = FakeProfile()
    private var now = 1_000_000L
    private var etag = "\"v1\""
    private var title = "Fordi du så Borgen"
    private var serverDown = false
    private var failNext = 0
    private var unauthorized = false
    private var partial = false
    private var stale = false

    private val partialBody =
        """{"error":"upstream_unavailable","partial":{"id":"home","ttlSeconds":30,"rows":[{"id":"continue","kind":"continue","style":"continue","title":"Fortsæt","items":[{"id":"e1","kind":"episode","title":"E"}]}]}}"""

    private fun page(rowTitle: String) =
        """{"id":"home","ttlSeconds":120,"rows":[{"id":"r1","kind":"because","style":"because","title":"$rowTitle","items":[{"id":"m1","kind":"movie","title":"M"}]}]}"""

    private val mock = MockApi { request ->
        when {
            unauthorized -> json("""{"error":"unauthorized"}""", HttpStatusCode.Unauthorized)
            partial -> json(partialBody, HttpStatusCode.ServiceUnavailable, HttpHeaders.RetryAfter to "30")
            stale -> json(page(title), HttpStatusCode.OK, HttpHeaders.ETag to "\"stale\"", "X-Page-Stale" to "1")
            serverDown -> respond("", HttpStatusCode.BadGateway)
            failNext > 0 -> { failNext--; respond("", HttpStatusCode.BadGateway) }
            request.headers[HttpHeaders.IfNoneMatch] == etag -> respond("", HttpStatusCode.NotModified)
            else -> json(page(title), HttpStatusCode.OK, HttpHeaders.ETag to etag)
        }
    }

    private fun TestScope.repository(): PageRepository {
        val dispatcher = StandardTestDispatcher(testScheduler)
        mock.dispatcher = StandardTestDispatcher(testScheduler)
        return PageRepository(
            api = mock.api,
            disk = PageDiskCache(dir, dispatcher),
            profile = profile.tracker,
            clientInfo = ClientInfoProvider { ClientInfo("tv", "da") },
            scope = backgroundScope,
            clock = { now },
            decodeDispatcher = dispatcher,
        )
    }

    @Test
    fun startsFromDiskThenRevalidatesWith304() = runTest {
        repository().load("home")
        assertEquals(1, mock.requests.size)

        // A new process: the page is drawn from disk before the server answers.
        now += 10 * 60_000
        val restarted = repository()
        serverDown = true
        restarted.load("home")
        val state = restarted.observe("home").value
        assertEquals("Fordi du så Borgen", state.page?.rows?.single()?.title)
        assertTrue(state.fromCache)
        assertEquals(ApiFailure.Server(502, null), state.failure)

        serverDown = false
        restarted.load("home")
        assertEquals("\"v1\"", mock.requests.last().headers[HttpHeaders.IfNoneMatch])
        val revalidated = restarted.observe("home").value
        assertFalse(revalidated.fromCache)
        assertNull(revalidated.failure)
        assertEquals("Fordi du så Borgen", revalidated.page?.rows?.single()?.title)
    }

    @Test
    fun a401DropsThePageFromMemoryAndDisk() = runTest {
        repository().load("home")
        unauthorized = true
        val repo = repository()
        repo.load("home", force = true)
        val state = repo.observe("home").value
        assertNull(state.page, "a page of a session the server refused is not shown")
        assertEquals(ApiFailure.Unauthorized, state.failure)

        // Nor on the next start.
        unauthorized = false
        serverDown = true
        val restarted = repository()
        restarted.load("home")
        assertNull(restarted.observe("home").value.page)
    }

    @Test
    fun withinTtlTheServerIsNotAsked() = runTest {
        val repo = repository()
        repo.load("home")
        now += 60_000
        repo.load("home")
        assertEquals(1, mock.requests.size)
        now += 61_000
        repo.load("home")
        assertEquals(2, mock.requests.size)
    }

    @Test
    fun forcedLoadAndChangedPage() = runTest {
        val repo = repository()
        repo.load("home")
        title = "Fordi du så Matador"
        etag = "\"v2\""
        repo.load("home", force = true)
        assertEquals("Fordi du så Matador", repo.observe("home").value.page?.rows?.single()?.title)
    }

    @Test
    fun invalidateMakesPagesStale() = runTest {
        val repo = repository()
        repo.load("home")
        repo.invalidate()
        repo.load("home")
        assertEquals(2, mock.requests.size)
    }

    @Test
    fun profileSwitchEmptiesThePageAndUsesItsOwnCache() = runTest {
        val repo = repository()
        repo.load("home")
        assertEquals(1, repo.observe("home").value.page?.rows?.size)

        profile.key = "server|acc|p2"
        serverDown = true
        repo.load("home")
        val other = repo.observe("home").value
        assertNull(other.page)
        assertEquals(ApiFailure.Server(502, null), other.failure)

        // Back to the first profile: its page is on disk.
        profile.key = "server|acc|p1"
        repo.load("home")
        assertEquals("Fordi du så Borgen", repo.observe("home").value.page?.rows?.single()?.title)
    }

    @Test
    fun signingOutDeletesThePagesOnDisk() = runTest {
        val repo = repository()
        repo.load("home")
        assertTrue(dir.listFiles()!!.isNotEmpty())
        profile.key = null
        repo.load("home")
        advanceUntilIdle()
        assertEquals(ApiFailure.Unauthorized, repo.observe("home").value.failure)
        assertTrue(dir.listFiles()!!.isEmpty(), dir.listFiles()!!.joinToString { it.name })
    }

    @Test
    fun aFirstLoadThatFailsOnceIsTriedAgainInsteadOfShowingAnError() = runTest {
        failNext = 1
        val repo = repository()
        repo.load("home")
        val state = repo.observe("home").value
        assertNull(state.failure)
        assertEquals("Fordi du så Borgen", state.page?.rows?.single()?.title)
    }

    @Test
    fun aFirstLoadGivesUpAfterItsRetries() = runTest {
        serverDown = true
        val repo = repository()
        repo.load("home")
        assertTrue(repo.observe("home").value.failure != null)
    }

    @Test
    fun aPartialAnswerKeepsThePageHeldOnScreenAndOnDisk() = runTest {
        repository().load("home")
        partial = true
        val repo = repository()
        repo.load("home", force = true)
        val state = repo.observe("home").value
        assertEquals("Fordi du så Borgen", state.page?.rows?.single()?.title)
        assertEquals(ApiFailure.Server(503, "upstream_unavailable"), state.failure)
        // The next start still has the real page, not continue watching alone.
        serverDown = true
        partial = false
        val restarted = repository()
        restarted.load("home")
        assertEquals("Fordi du så Borgen", restarted.observe("home").value.page?.rows?.single()?.title)
    }

    @Test
    fun aPartialAnswerShowsWhenThereIsNothingElseButIsNotKept() = runTest {
        partial = true
        val repo = repository()
        repo.load("home")
        val state = repo.observe("home").value
        assertEquals(listOf("continue"), state.page?.rows?.map { it.id })
        assertEquals(ApiFailure.Server(503, "upstream_unavailable"), state.failure)
        // Retried like any first load that failed.
        assertEquals(3, mock.requests.size)
        // Asked again on the next load (never fresh), and replaced by the page once it comes.
        partial = false
        repo.load("home")
        assertEquals("Fordi du så Borgen", repo.observe("home").value.page?.rows?.single()?.title)
        assertNull(mock.requests.last().headers[HttpHeaders.IfNoneMatch])
        // Nothing partial went to disk.
        assertEquals(0, dir.listFiles()!!.count { it.readText().contains("Fortsæt") })
    }

    @Test
    fun aStalePageIsShownAndKept() = runTest {
        stale = true
        val repo = repository()
        repo.load("home")
        assertEquals("Fordi du så Borgen", repo.observe("home").value.page?.rows?.single()?.title)
        assertNull(repo.observe("home").value.failure)
    }

    @Test
    fun pagesAreKeptAsRawJsonWithASidecarAndOldFilesMoveOver() = runTest {
        repository().load("home")
        val files = dir.listFiles()!!.map { it.name }.sorted()
        assertEquals(2, files.size, files.toString())
        assertTrue(files.any { it.endsWith(".page") } && files.any { it.endsWith(".meta") })
        val raw = dir.listFiles()!!.single { it.name.endsWith(".page") }.readText()
        assertEquals(page("Fordi du så Borgen"), raw)

        // A file of the older format is read and moved over.
        val name = files.first().substringBefore('.')
        dir.listFiles()!!.forEach { it.delete() }
        val legacy = kotlinx.serialization.json.Json.encodeToString(
            LegacyCachedPage.serializer(), LegacyCachedPage("\"old\"", now, page("Fordi du så Matador")),
        )
        java.io.File(dir, "$name.json").writeText(legacy)
        serverDown = true
        val restarted = repository()
        restarted.load("home")
        assertEquals("Fordi du så Matador", restarted.observe("home").value.page?.rows?.single()?.title)
        val moved = dir.listFiles()!!.map { it.name }.sorted()
        assertEquals(listOf("$name.meta", "$name.page"), moved)
        serverDown = false
        restarted.load("home", force = true)
        assertEquals("\"old\"", mock.requests.last().headers[HttpHeaders.IfNoneMatch])
    }

    @Test
    fun a304OnlyRewritesTheSidecar() = runTest {
        val repo = repository()
        repo.load("home")
        val page = dir.listFiles()!!.single { it.name.endsWith(".page") }
        val before = page.lastModified()
        page.setLastModified(before - 100_000)
        now += 10 * 60_000
        repo.load("home")
        assertEquals(before - 100_000, page.lastModified())
    }
}
