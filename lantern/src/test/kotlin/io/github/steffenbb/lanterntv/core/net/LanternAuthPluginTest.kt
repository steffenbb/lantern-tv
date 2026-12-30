package io.github.steffenbb.lanterntv.core.net

import io.github.steffenbb.lanterntv.core.BASE
import io.github.steffenbb.lanterntv.core.FakeTokenManager
import io.github.steffenbb.lanterntv.core.json
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class LanternAuthPluginTest {
    private val tokens = FakeTokenManager()
    private val sent = mutableListOf<HttpRequestData>()
    private var refreshes = 0
    private var refreshWorks = true

    /** The server accepts only [validToken]. */
    private var validToken = "token-1"

    private fun api(): LanternApi {
        val client = HttpClient(MockEngine { request ->
            sent += request
            if (request.headers[HttpHeaders.Authorization] == "Bearer $validToken") {
                json("""{"username":"u","profileId":"profile-1","profileName":"P","primaryProfile":true,"lanterntrackUser":"u","lanterntrackKnown":true}""")
            } else {
                json("""{"error":"unauthorized"}""", HttpStatusCode.Unauthorized)
            }
        }) {
            expectSuccess = false
            install(LanternAuthPlugin) {
                tokenManager = tokens
                refresher = SiloTokenRefresher {
                    refreshes++
                    if (refreshWorks) {
                        tokens.accessToken = "token-${refreshes + 1}"
                        true
                    } else {
                        false
                    }
                }
                clientInfo = ClientInfoProvider { ClientInfo("tv", "en") }
            }
        }
        return LanternApi(client, BASE)
    }

    @Test
    fun signsRequestsWithTheCurrentScope() = runTest {
        tokens.profileToken = "pin-proof"
        assertIs<LanternResult.Ok<*>>(api().me())

        val headers = sent.single().headers
        assertEquals("Bearer token-1", headers[HttpHeaders.Authorization])
        assertEquals("profile-1", headers[HEADER_PROFILE_ID])
        assertEquals("pin-proof", headers[HEADER_PROFILE_TOKEN])
        assertEquals("tv", headers[HEADER_CLIENT_FAMILY])
        assertEquals("en", headers[HttpHeaders.AcceptLanguage])
        assertEquals(0, refreshes)
    }

    @Test
    fun noProfileTokenHeaderWithoutAPin() = runTest {
        api().me()
        assertNull(sent.single().headers[HEADER_PROFILE_TOKEN])
    }

    @Test
    fun refreshesBeforeSendingWhenTheTokenIsAboutToExpire() = runTest {
        tokens.expiring = true
        validToken = "token-2"
        assertIs<LanternResult.Ok<*>>(api().me())
        assertEquals(1, refreshes)
        assertEquals(listOf("Bearer token-2"), sent.map { it.headers[HttpHeaders.Authorization] })
    }

    @Test
    fun refreshesOnceAfter401AndRetries() = runTest {
        validToken = "token-2"
        assertIs<LanternResult.Ok<*>>(api().me())
        assertEquals(1, refreshes)
        assertEquals(listOf("Bearer token-1", "Bearer token-2"), sent.map { it.headers[HttpHeaders.Authorization] })
    }

    @Test
    fun aRefusedRefreshIsUnauthorized() = runTest {
        validToken = "never"
        refreshWorks = false
        assertEquals(ApiFailure.Unauthorized, api().me().failureOrNull())
        assertEquals(1, refreshes)
        assertEquals(1, sent.size)
    }

    @Test
    fun aRefreshThatDoesNotHelpIsNotRepeated() = runTest {
        validToken = "never"
        assertEquals(ApiFailure.Unauthorized, api().me().failureOrNull())
        assertEquals(1, refreshes)
        assertEquals(2, sent.size)
    }

    @Test
    fun signedOutSendsNothing() = runTest {
        tokens.accessToken = null
        assertEquals(ApiFailure.Unauthorized, api().me().failureOrNull())
        assertEquals(0, sent.size)
    }
}
