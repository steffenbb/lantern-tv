package io.github.steffenbb.lanterntv.core.data

import io.github.steffenbb.lanterntv.core.FakeProfile
import io.github.steffenbb.lanterntv.core.MockApi
import io.github.steffenbb.lanterntv.core.json
import io.github.steffenbb.lanterntv.core.net.ClientInfo
import io.github.steffenbb.lanterntv.core.net.ClientInfoProvider
import io.github.steffenbb.lanterntv.core.net.getOrNull
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TitleRepositoryTest {
    private val profile = FakeProfile()
    private var language = "da"
    private var gate: CompletableDeferred<Unit>? = null

    private val mock = MockApi { request ->
        gate?.await()
        val lang = request.headers[HttpHeaders.AcceptLanguage] ?: language
        json("""{"card":{"id":"m1","kind":"movie","title":"${if (lang == "en") "The Hunt" else "Jagten"}"}}""")
    }

    private val titles = TitleRepository(mock.api, profile.tracker, ClientInfoProvider { ClientInfo("mobile", language) })

    @Test
    fun theLanguageIsPartOfTheCacheKey() = runTest {
        assertEquals("Jagten", titles.title("m1").getOrNull()?.card?.title)
        language = "en"
        assertEquals("The Hunt", titles.title("m1").getOrNull()?.card?.title)
        assertEquals(2, mock.requests.size)
        assertEquals("The Hunt", titles.cached("m1")?.card?.title)
        language = "da"
        assertEquals("Jagten", titles.title("m1").getOrNull()?.card?.title)
        assertEquals(2, mock.requests.size, "each language keeps its own answer")
    }

    @Test
    fun anAnswerThatCameBackAfterAProfileSwitchIsNotKept() = runTest {
        gate = CompletableDeferred()
        val load = async { titles.title("m1") }
        testScheduler.advanceUntilIdle()
        profile.key = "server|acc|p2"
        gate!!.complete(Unit)
        load.await()
        // p2 must not see p1's answer.
        assertNull(titles.cached("m1"))
        titles.title("m1")
        assertEquals(2, mock.requests.size)
    }

    @Test
    fun aFailedProfileReadIsNotASignOut() = runTest {
        var fail = false
        val tracker = ProfileScopeTracker { if (fail) error("disk") else "s|a|p" }
        var changes = 0
        tracker.onChange { _, _ -> changes++ }
        assertEquals("s|a|p", tracker.current())
        fail = true
        assertEquals("s|a|p", tracker.current())
        assertEquals(1, changes, "only the first read changed the key")
    }
}
