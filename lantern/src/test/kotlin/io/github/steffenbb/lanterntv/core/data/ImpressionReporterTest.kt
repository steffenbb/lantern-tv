package io.github.steffenbb.lanterntv.core.data

import io.github.steffenbb.lanterntv.api.model.EventsRequest
import io.github.steffenbb.lanterntv.core.MockApi
import io.github.steffenbb.lanterntv.core.json
import io.github.steffenbb.lanterntv.core.net.LanternJson
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ImpressionReporterTest {
    private val mock = MockApi { json("""{"ok":true}""", HttpStatusCode.Accepted) }

    private fun TestScope.api() = mock.also { it.dispatcher = StandardTestDispatcher(testScheduler) }.api

    private suspend fun sent(): List<EventsRequest> =
        mock.requests.map { LanternJson.json.decodeFromString(EventsRequest.serializer(), String(it.body.toByteArray())) }

    @Test
    fun batchesEveryTenSeconds() = runTest {
        val reporter = ImpressionReporter(api(), backgroundScope)
        reporter.visible("r1", listOf("a", "b"))
        advanceTimeBy(5_000)
        reporter.visible("r1", listOf("b", "c"))
        reporter.visible("r2", listOf("x"))
        runCurrent()
        assertEquals(0, mock.requests.size)

        advanceTimeBy(5_001)
        runCurrent()
        val batch = sent().single()
        assertEquals(listOf("r1", "r2"), batch.impressions.map { it.row })
        assertEquals(listOf("a", "b", "c"), batch.impressions[0].ids)
        assertNull(batch.opened)
        assertEquals("/v1/events", mock.requests.single().url.encodedPath)
    }

    @Test
    fun flushSendsAtOnceAndNothingIsSentTwice() = runTest {
        val reporter = ImpressionReporter(api(), backgroundScope)
        reporter.visible("r1", listOf("a"))
        reporter.flush()
        runCurrent()
        assertEquals(1, mock.requests.size)
        advanceTimeBy(20_000)
        runCurrent()
        assertEquals(1, mock.requests.size)
        reporter.flush()
        runCurrent()
        assertEquals(1, mock.requests.size)
    }

    @Test
    fun openedGoesWithThePendingImpressions() = runTest {
        val reporter = ImpressionReporter(api(), backgroundScope)
        reporter.visible("r1", listOf("a", "b"))
        reporter.opened("r1", "b")
        runCurrent()
        val request = sent().single()
        assertEquals("b", request.opened?.id)
        assertEquals(listOf("a", "b"), request.impressions.single().ids)
    }

    @Test
    fun noRequestCarriesMoreThanTheLimit() = runTest {
        val reporter = ImpressionReporter(api(), backgroundScope, maxIdsPerRequest = 3)
        reporter.visible("r1", listOf("a", "b"))
        reporter.visible("r2", listOf("c", "d", "e", "f"))
        reporter.flush()
        runCurrent()
        val requests = sent()
        assertEquals(listOf(3, 3), requests.map { r -> r.impressions.sumOf { it.ids.size } })
        assertEquals(listOf("r1", "r2"), requests[0].impressions.map { it.row })
    }
}
