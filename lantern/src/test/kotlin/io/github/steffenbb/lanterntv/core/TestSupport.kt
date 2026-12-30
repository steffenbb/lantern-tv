package io.github.steffenbb.lanterntv.core

import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.core.data.ProfileScopeTracker
import io.github.steffenbb.lanterntv.core.net.LanternApi
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import org.siloserver.silo.network.AuthScopeSnapshot
import org.siloserver.silo.network.TokenManager
import java.util.concurrent.CopyOnWriteArrayList

const val BASE = "https://api.test"

/** A [LanternApi] over a MockEngine; [requests] records what was sent. */
class MockApi(
    handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
) {
    val requests = CopyOnWriteArrayList<HttpRequestData>()

    /** Set to the test's dispatcher (before first use) so virtual time drives the calls. */
    var dispatcher: CoroutineDispatcher? = null

    val client by lazy {
        HttpClient(MockEngine.create {
            this@MockApi.dispatcher?.let { this.dispatcher = it }
            addHandler { request ->
                requests += request
                handler(request)
            }
        }) { expectSuccess = false }
    }
    val api by lazy { LanternApi(client, BASE, decodeDispatcher = dispatcher ?: kotlinx.coroutines.Dispatchers.Default) }
}

fun MockRequestHandleScope.json(body: String, status: HttpStatusCode = HttpStatusCode.OK, vararg headers: Pair<String, String>) =
    respond(
        body,
        status,
        headersOf(*(listOf(HttpHeaders.ContentType to listOf("application/json")) + headers.map { it.first to listOf(it.second) }).toTypedArray()),
    )

fun card(id: String, kind: CardKind = CardKind.MOVIE) = Card(id = id, kind = kind, title = "Title $id")

/** A tracker for a fixed, changeable key. */
class FakeProfile(var key: String? = "server|acc|p1") {
    val tracker = ProfileScopeTracker { key }
}

/** Just enough of Silo's [TokenManager] for Lantern's auth plugin. */
class FakeTokenManager(
    var accessToken: String? = "token-1",
    var profileId: String? = "profile-1",
    var profileToken: String? = null,
    var expiring: Boolean = false,
) : TokenManager {
    val scope get() = AuthScopeSnapshot(
        serverId = "server-1",
        profileId = profileId,
        serverUrl = "https://silo.test",
        profileToken = profileToken,
    )

    override suspend fun snapshotCurrentScope(): AuthScopeSnapshot? = if (accessToken == null) null else scope
    override suspend fun getAccessTokenForScope(scope: AuthScopeSnapshot): String? = accessToken
    override suspend fun accessTokenExpiresWithin(marginMs: Long): Boolean = expiring

    override suspend fun getAccessToken(): String? = accessToken
    override suspend fun getRefreshToken(): String? = "refresh"
    override suspend fun saveTokens(accessToken: String, refreshToken: String, expiresIn: Long) {
        this.accessToken = accessToken
    }
    override suspend fun clearTokens() {
        accessToken = null
    }
    override suspend fun invalidateSession() = clearTokens()
    override val sessionExpired: SharedFlow<Unit> = MutableSharedFlow()
    override suspend fun getProfileId(): String? = profileId
    override suspend fun setProfileId(profileId: String?) {
        this.profileId = profileId
    }
    override suspend fun getProfileToken(): String? = profileToken
    override suspend fun setProfileToken(token: String?) {
        profileToken = token
    }
    override suspend fun getServerUrl(): String = "https://silo.test"
    override suspend fun setServerUrl(url: String) = Unit
    override suspend fun getCurrentServerId(): String? = "server-1"
    override suspend fun switchActiveServer(serverId: String?) = Unit
    override suspend fun signOutCurrentServer() = clearTokens()
}
