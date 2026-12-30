package io.github.steffenbb.lanterntv.api

import io.github.steffenbb.lanterntv.api.cache.Coalescer
import io.github.steffenbb.lanterntv.api.cache.TtlCache
import io.github.steffenbb.lanterntv.api.mapping.Images
import io.github.steffenbb.lanterntv.api.mapping.Texts
import io.github.steffenbb.lanterntv.api.mapping.Cards
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.api.service.BrowseService
import io.github.steffenbb.lanterntv.api.service.Cursor
import io.github.steffenbb.lanterntv.api.silo.SiloRateLimiter
import io.github.steffenbb.lanterntv.api.silo.SiloOverlay
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class RateLimiterTest {
    @Test
    fun `a burst goes at once, then five a second`() = runTest {
        val limiter = SiloRateLimiter(rate = 5.0, burst = 5, maxConcurrent = 100) { testScheduler.currentTime * 1_000_000 }
        val times = mutableListOf<Long>()
        repeat(10) { limiter.withPermit("anna") { times += testScheduler.currentTime } }
        assertEquals(listOf(0L, 0, 0, 0, 0), times.take(5))
        assertEquals(listOf(200L, 400, 600, 800, 1000), times.drop(5))
    }

    @Test
    fun `users have their own buckets`() = runTest {
        val limiter = SiloRateLimiter(rate = 5.0, burst = 5, maxConcurrent = 100) { testScheduler.currentTime * 1_000_000 }
        repeat(5) { limiter.withPermit("anna") {} }
        var at = -1L
        limiter.withPermit("bo") { at = testScheduler.currentTime }
        assertEquals(0L, at)
    }

    @Test
    fun `at most three calls at once per user`() = runTest {
        val limiter = SiloRateLimiter(rate = 1000.0, burst = 1000, maxConcurrent = 3) { testScheduler.currentTime * 1_000_000 }
        val running = AtomicInteger()
        var most = 0
        (1..10).map {
            async {
                limiter.withPermit("anna") {
                    most = maxOf(most, running.incrementAndGet())
                    delay(100)
                    running.decrementAndGet()
                }
            }
        }.awaitAll()
        assertEquals(3, most)
    }

    @Test
    fun `a 429 cools the user down for a while`() = runTest {
        val limiter = SiloRateLimiter(rate = 5.0, burst = 5, maxConcurrent = 3) { testScheduler.currentTime * 1_000_000 }
        limiter.coolDown("anna", 2)
        assertTrue(limiter.isCoolingDown("anna"))
        assertTrue(!limiter.isCoolingDown("bo"))
        delay(2_001)
        assertTrue(!limiter.isCoolingDown("anna"))
    }
}

class CoalescerTest {
    @Test
    fun `identical calls in flight share one call`() = runTest {
        val coalescer = Coalescer<String, Int>()
        val calls = AtomicInteger()
        val gate = CompletableDeferred<Unit>()
        val results = (1..5).map {
            async {
                coalescer.run("page:anna") {
                    calls.incrementAndGet()
                    gate.await()
                    42
                }
            }
        }
        testScheduler.runCurrent()
        assertEquals(1, coalescer.inFlightCount)
        gate.complete(Unit)
        assertEquals(List(5) { 42 }, results.awaitAll())
        assertEquals(1, calls.get())
        assertEquals(0, coalescer.inFlightCount)
        // Done calls are not kept: the next one calls again.
        coalescer.run("page:anna") { calls.incrementAndGet() }
        assertEquals(2, calls.get())
    }

    @Test
    fun `different keys do not wait for each other, and failures are shared`() = runTest {
        val coalescer = Coalescer<String, Int>()
        val gate = CompletableDeferred<Unit>()
        val failing = (1..2).map {
            async { runCatching { coalescer.run("a") { gate.await(); error("upstream down") } } }
        }
        assertEquals(7, coalescer.run("b") { 7 })
        gate.complete(Unit)
        assertTrue(failing.awaitAll().all { it.isFailure })
    }

    @Test
    fun `a cache loads a missing key once`() = runTest {
        val cache = TtlCache<String, Int>(ttl = 30.seconds, maxSize = 10)
        val loads = AtomicInteger()
        val gate = CompletableDeferred<Unit>()
        val all = (1..4).map { async { cache.get("k") { loads.incrementAndGet(); gate.await(); 1 } } }
        launch { gate.complete(Unit) }
        all.awaitAll()
        cache.get("k") { loads.incrementAndGet(); 2 }
        assertEquals(1, loads.get())
        cache.invalidateIf { it == "k" }
        assertEquals(3, cache.get("k") { 3 })
    }
}

class ShortPlotTest {
    @Test
    fun `short plots end at a sentence or a word`() {
        assertEquals("Kort.", io.github.steffenbb.lanterntv.api.mapping.Texts.short(" Kort. "))
        assertEquals(null, io.github.steffenbb.lanterntv.api.mapping.Texts.short("  "))
        val two = "Fire lærere tester en teori om alkohol i blodet. " + "Det går godt, indtil det ikke gør, og så går det rigtig galt for dem alle sammen.".repeat(4)
        assertEquals("Fire lærere tester en teori om alkohol i blodet.", io.github.steffenbb.lanterntv.api.mapping.Texts.short(two, 90))
        val words = "ord ".repeat(100)
        val cut = io.github.steffenbb.lanterntv.api.mapping.Texts.short(words, 50)!!
        kotlin.test.assertTrue(cut.endsWith("…") && cut.length <= 51 && !cut.contains("  "))
    }
}

class MappingTest {
    @Test
    fun `TMDB links are resized, others left alone`() {
        assertEquals("https://image.tmdb.org/t/p/w342/a.jpg", Images.resize("https://image.tmdb.org/t/p/w500/a.jpg", "w342"))
        assertEquals("https://silo.example.com/img/x?sig=1", Images.resize("https://silo.example.com/img/x?sig=1", "w342"))
        assertEquals(null, Images.resize("", "w342"))
    }

    @Test
    fun `runtimes and time left read naturally`() {
        assertEquals("1 t 52 min", Texts.duration(112, "da"))
        assertEquals("1 h 52 min", Texts.duration(112, "en"))
        assertEquals("45 min", Texts.duration(45, "da"))
        assertEquals("2 t", Texts.duration(120, "da"))
        assertEquals("12 min tilbage", Texts.left(12, "da"))
        assertEquals("12 min left", Texts.left(12, "en"))
    }

    @Test
    fun `styles by wire name`() {
        assertEquals(Style.TOP10, Cards.style("top10"))
        assertEquals(Style.CONTINUE, Cards.style("continue"))
        assertEquals(Style.POSTER, Cards.style("brand-new"))
        assertEquals(Style.POSTER, Cards.style(null))
    }

    @Test
    fun `quality from Silo's overlay summary`() {
        assertEquals(setOf("4k", "hdr", "dolby_vision"), Cards.qualities(SiloOverlay("4K", "DV HDR10")))
        assertEquals(setOf("4k"), Cards.qualities(SiloOverlay("2160p", null)))
        assertEquals(setOf("hdr"), Cards.qualities(SiloOverlay("1080p", "HDR10")))
        assertEquals(emptySet(), Cards.qualities(SiloOverlay("1080p", "")))
    }

    @Test
    fun `age ratings and cursors`() {
        assertEquals(0, BrowseService.ageOf("A"))
        assertEquals(15, BrowseService.ageOf("15"))
        assertEquals(13, BrowseService.ageOf("PG-13"))
        assertEquals(null, BrowseService.ageOf(null))
        assertEquals(120, Cursor.decode(Cursor.encode(120)))
        assertEquals(0, Cursor.decode(null))
        assertFailsWith<io.github.steffenbb.lanterntv.api.auth.ApiProblem> { Cursor.decode("bm9wZQ") }
    }
}

class CollectionStyleTest {
    @kotlin.test.Test
    fun `collection rows without a seed are drawn as posters or landscape tiles`() {
        val audience = io.github.steffenbb.lanterntv.api.mapping.Audience("tv", "da")
        fun row(kind: String, seed: io.github.steffenbb.lanterntv.api.lanterntrack.ThCard? = null) =
            io.github.steffenbb.lanterntv.api.mapping.Cards.row(io.github.steffenbb.lanterntv.api.lanterntrack.ThRow(id = kind, kind = kind, style = "collection", seed = seed), audience)
        kotlin.test.assertEquals(io.github.steffenbb.lanterntv.api.model.Style.POSTER, row("series").style)
        kotlin.test.assertEquals(io.github.steffenbb.lanterntv.api.model.Style.LANDSCAPE, row("season").style)
        val seed = io.github.steffenbb.lanterntv.api.lanterntrack.ThCard(id = "collection-1", title = "Saga")
        kotlin.test.assertEquals(io.github.steffenbb.lanterntv.api.model.Style.COLLECTION, row("collection", seed).style)
    }
}
