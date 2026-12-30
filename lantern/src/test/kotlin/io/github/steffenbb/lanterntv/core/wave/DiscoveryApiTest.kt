package io.github.steffenbb.lanterntv.core.wave

import io.github.steffenbb.lanterntv.api.model.BrowseQuery
import io.github.steffenbb.lanterntv.api.model.Sort
import io.github.steffenbb.lanterntv.core.MockApi
import io.github.steffenbb.lanterntv.core.json
import io.github.steffenbb.lanterntv.core.net.LanternResult
import io.github.steffenbb.lanterntv.core.net.brand
import io.github.steffenbb.lanterntv.core.net.calendar
import io.github.steffenbb.lanterntv.core.net.list
import io.github.steffenbb.lanterntv.core.net.surprise
import io.github.steffenbb.lanterntv.api.model.TrackStatus
import io.ktor.client.request.HttpRequestData
import io.ktor.http.content.TextContent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DiscoveryApiTest {
    private val mock = MockApi { request ->
        val path = request.url.encodedPath
        when {
            path.startsWith("/v1/brands/") -> json("""{"brand":{"id":"network-213","kind":"network","name":"Netflix","count":124},"rows":[{"id":"brand:network-213:popular","kind":"brand_popular","style":"poster","title":"Populært"}]}""")
            path.startsWith("/v1/lists/") -> json("""{"rowId":"list:12","title":"Jul","items":[],"total":0}""")
            path == "/v1/calendar" -> json("""{"days":[{"date":"2027-01-03","items":[{"id":"episode-1","kind":"episode","title":"E"}]}]}""")
            path == "/v1/surprise" -> json("""{"card":{"id":"movie-1","kind":"movie","title":"Dune"},"reason":"Fordi du kunne lide Arrival"}""")
            else -> json("""{"tracked":true,"status":"paused"}""")
        }
    }

    private fun HttpRequestData.query() = url.encodedQuery

    @Test
    fun routes() = runTest {
        val brand = mock.api.brand("network-213") as LanternResult.Ok
        assertEquals("Netflix", brand.value.brand.name)
        assertEquals("/v1/brands/network-213", mock.requests.last().url.encodedPath)

        mock.api.list("12", BrowseQuery(sort = Sort.TITLE, limit = 30))
        assertTrue("sort=title" in mock.requests.last().query())

        val calendar = mock.api.calendar(14) as LanternResult.Ok
        assertEquals("days=14", mock.requests.last().query())
        assertEquals("episode-1", calendar.value.days.single().items.single().id)
        // An older server's day has no entries; the field defaults
        assertTrue(calendar.value.days.single().entries.isEmpty())
        mock.api.calendar(30, daysBack = 2)
        assertEquals("days=30&daysBack=2", mock.requests.last().query())

        val pick = mock.api.surprise("movie") as LanternResult.Ok
        assertEquals("type=movie", mock.requests.last().query())
        assertEquals("Dune", pick.value.card.title)

        mock.api.tracking("series-tvdb-9", io.github.steffenbb.lanterntv.api.model.TrackingUpdate(status = TrackStatus.DROPPED))
        val sent = mock.requests.last()
        assertEquals("/v1/titles/series-tvdb-9/tracking", sent.url.encodedPath)
        assertTrue("\"dropped\"" in (sent.body as TextContent).text)
    }
}
