package io.github.steffenbb.lanterntv.core.update

import io.github.steffenbb.lanterntv.core.BASE
import io.github.steffenbb.lanterntv.core.json
import io.github.steffenbb.lanterntv.core.net.LanternApi
import io.github.steffenbb.lanterntv.core.net.LanternResult
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpTimeout
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class ReleaseApiTest {
    private val apk = ByteArray(200_000) { (it % 249).toByte() }
    private val asked = mutableListOf<String>()

    private val api = LanternApi(
        HttpClient(MockEngine { request ->
            asked += request.url.toString()
            when (request.url.encodedPath) {
                "/v1/app/phone/latest" -> if (request.url.parameters["current"] == "2042") {
                    respond("", HttpStatusCode.NoContent)
                } else {
                    json("""{"versionCode":2042,"versionName":"1.42","notes":"Nyt","sha256":"${"a".repeat(64)}","size":200000,"url":"/v1/app/phone/2042/arm64-v8a.apk","futureField":1}""")
                }
                "/v1/app/phone/2042/arm64-v8a.apk" -> respond(
                    apk, HttpStatusCode.OK,
                    headersOf(HttpHeaders.ContentType to listOf("application/vnd.android.package-archive"), HttpHeaders.ContentLength to listOf(apk.size.toString())),
                )
                else -> json("""{"error":"not_found"}""", HttpStatusCode.NotFound)
            }
        }) {
            expectSuccess = false
            install(HttpTimeout)
        },
        BASE,
    )

    @Test
    fun latestAsksForThePlatformAbiAndCurrentVersion() = runTest {
        val offered = (api.latestRelease("phone", "arm64-v8a", 2) as LanternResult.Ok).value!!
        assertEquals(2042, offered.versionCode)
        assertEquals("Nyt", offered.notes)
        assertEquals("$BASE/v1/app/phone/latest?abi=arm64-v8a&current=2", asked.single())
        assertNull((api.latestRelease("phone", "arm64-v8a", 2042) as LanternResult.Ok).value)
    }

    @Test
    fun downloadStreamsToTheFileWithProgress() = runTest {
        val target = File.createTempFile("download", ".apk").apply { deleteOnExit() }
        val progress = mutableListOf<Pair<Long, Long>>()
        val result = api.downloadRelease("/v1/app/phone/2042/arm64-v8a.apk", target) { done, total -> progress += done to total }
        assertEquals(LanternResult.Ok(apk.size.toLong()), result)
        assertContentEquals(apk, target.readBytes())
        assertEquals(apk.size.toLong() to apk.size.toLong(), progress.last())
        assertIs<LanternResult.Err>(api.downloadRelease("/v1/app/phone/1/arm64-v8a.apk", target) { _, _ -> })
    }

    @Test
    fun downloadsOnlyFromThisServer() = runTest {
        assertEquals("$BASE/v1/app/tv/1/universal.apk", api.releaseUrl("/v1/app/tv/1/universal.apk"))
        assertEquals("$BASE/v1/x.apk", api.releaseUrl("$BASE/v1/x.apk"))
        assertNull(api.releaseUrl("https://evil.test/x.apk"))
        assertNull(api.releaseUrl("//evil.test/x.apk"))
        assertNull(api.releaseUrl("${BASE}.evil.test/x.apk"))
        val target = File.createTempFile("download", ".apk").apply { deleteOnExit() }
        assertIs<LanternResult.Err>(api.downloadRelease("https://evil.test/x.apk", target) { _, _ -> })
        assertEquals(emptyList(), asked)
    }
}
