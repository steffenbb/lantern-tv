package io.github.steffenbb.lanterntv.api

import io.github.steffenbb.lanterntv.api.cache.TtlCache
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

class TtlCacheTest {
    private suspend fun TtlCache<String, String>.loadStarted(key: String, gate: CompletableDeferred<String>, started: CompletableDeferred<Unit>) =
        get(key) { started.complete(Unit); gate.await() }

    @Test
    fun `a load in flight when its key is invalidated answers but is not kept`() = runTest {
        val cache = TtlCache<String, String>(ttl = 30.seconds, maxSize = 10)
        val gate = CompletableDeferred<String>()
        val started = CompletableDeferred<Unit>()
        val load = async { cache.loadStarted("anna|home", gate, started) }
        started.await()
        cache.invalidate("anna|home")
        gate.complete("old")
        assertEquals("old", load.await())
        assertNull(cache.getIfPresent("anna|home"))
        assertEquals(0, cache.loadsInFlight)
        // The next load is kept as usual.
        assertEquals("new", cache.get("anna|home") { "new" })
        assertEquals("new", cache.getIfPresent("anna|home"))
    }

    @Test
    fun `invalidateIf reaches loads in flight, and leaves other keys' loads alone`() = runTest {
        val cache = TtlCache<String, String>(ttl = 30.seconds, maxSize = 10)
        val annaGate = CompletableDeferred<String>()
        val boGate = CompletableDeferred<String>()
        val annaStarted = CompletableDeferred<Unit>()
        val boStarted = CompletableDeferred<Unit>()
        val anna = async { cache.loadStarted("anna|home", annaGate, annaStarted) }
        val bo = async { cache.loadStarted("bo|home", boGate, boStarted) }
        annaStarted.await(); boStarted.await()
        cache.invalidateIf { it.startsWith("anna|") }
        annaGate.complete("a"); boGate.complete("b")
        anna.await(); bo.await()
        assertNull(cache.getIfPresent("anna|home"))
        assertEquals("b", cache.getIfPresent("bo|home"))
    }

    @Test
    fun `a put while a load is out wins over the load`() = runTest {
        val cache = TtlCache<String, String>(ttl = 30.seconds, maxSize = 10)
        val gate = CompletableDeferred<String>()
        val started = CompletableDeferred<Unit>()
        val load = async { cache.loadStarted("k", gate, started) }
        started.await()
        cache.put("k", "put")
        gate.complete("loaded")
        load.await()
        assertEquals("put", cache.getIfPresent("k"))
    }

    @Test
    fun `a failed load leaves nothing in flight`() = runTest {
        val cache = TtlCache<String, String>(ttl = 30.seconds, maxSize = 10)
        runCatching { cache.get("k") { yield(); error("boom") } }
        assertEquals(0, cache.loadsInFlight)
        assertNull(cache.getIfPresent("k"))
    }

    @Test
    fun `a weighed cache keeps within its weight`() = runTest {
        val cache = TtlCache<String, String>(ttl = 30.seconds, maxSize = 100, weigher = { _, v -> v.length })
        repeat(20) { cache.put("k$it", "x".repeat(30)) }
        cache.cleanUpForTests()
        assert(cache.size() <= 3) { "size ${cache.size()}" }
    }
}
