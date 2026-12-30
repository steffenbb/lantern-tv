package io.github.steffenbb.lanterntv.core.net

import io.ktor.client.plugins.api.Send
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.siloserver.silo.network.AuthScopeSnapshot
import org.siloserver.silo.network.TokenManager
import org.siloserver.silo.network.api.AuthApi
import org.siloserver.silo.network.ApiResult

/**
 * Replaces the Silo access token of [scope] with a new one. True when the
 * scope now holds a different token.
 */
fun interface SiloTokenRefresher {
    suspend fun refresh(scope: AuthScopeSnapshot): Boolean
}

/**
 * Refreshes through Silo's own client ([AuthApi.refreshAccountSession]), so the
 * rotation goes through the same serialised refresh, sign-out and
 * server-switch guards as every Silo request. It reads `/api/v2/account/me`
 * on the new token, which is the cost of not reaching into :shared.
 */
class AuthApiTokenRefresher(private val authApi: AuthApi) : SiloTokenRefresher {
    override suspend fun refresh(scope: AuthScopeSnapshot): Boolean =
        authApi.refreshAccountSession(scope) is ApiResult.Success
}

class LanternAuthConfig {
    var tokenManager: TokenManager? = null
    var refresher: SiloTokenRefresher? = null
    var clientInfo: ClientInfoProvider = ClientInfoProvider { ClientInfo("mobile", "da") }

    /** Refresh before sending when the token has less than this left. */
    var refreshMarginMs: Long = 60_000
}

const val HEADER_PROFILE_ID = "X-Profile-Id"
const val HEADER_PROFILE_TOKEN = "X-Profile-Token"
const val HEADER_CLIENT_FAMILY = "X-Client-Family"

/**
 * Signs every lantern-tv-api request with the app's Silo session.
 *
 * Silo's own client cannot be used: its auth plugin strips credentials from
 * any request that is not for the Silo server. This plugin adds, per request,
 * `Authorization: Bearer <access token of the current scope>`, `X-Profile-Id`,
 * `X-Profile-Token` (PIN profiles), `X-Client-Family` and `Accept-Language`.
 *
 * Tokens are refreshed through [SiloTokenRefresher] before sending when they
 * expire within [LanternAuthConfig.refreshMarginMs], and once after a 401,
 * after which the request is sent again with the new token.
 */
val LanternAuthPlugin = createClientPlugin("LanternAuth", ::LanternAuthConfig) {
    val tokenManager = requireNotNull(pluginConfig.tokenManager) { "LanternAuthPlugin needs a TokenManager" }
    val refresher = pluginConfig.refresher
    val clientInfo = pluginConfig.clientInfo
    val margin = pluginConfig.refreshMarginMs
    val refreshMutex = Mutex()

    /** One refresh at a time; a request that waited finds the new token and skips its own. */
    suspend fun refresh(scope: AuthScopeSnapshot?, sentToken: String?): Boolean {
        if (scope == null || refresher == null) return false
        return refreshMutex.withLock {
            val now = tokenManager.getAccessTokenForScope(scope)
            if (now != null && now != sentToken) return@withLock true
            runCatching { refresher.refresh(scope) }
                .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; io.github.steffenbb.lanterntv.core.log.HygLog.w("LanternAuth", "Token refresh failed", it) }
                .getOrDefault(false)
        }
    }

    suspend fun HttpRequestBuilder.sign(scope: AuthScopeSnapshot?): String {
        val token = (if (scope != null) tokenManager.getAccessTokenForScope(scope) else tokenManager.getAccessToken())
            ?.takeIf { it.isNotBlank() }
            ?: throw LanternApiException(ApiFailure.Unauthorized)
        val profile = if (scope != null) {
            scope.profileId to scope.profileToken
        } else {
            tokenManager.getProfileIdentity().let { it.profileId to it.profileToken }
        }
        val info = clientInfo.current()
        listOf(HttpHeaders.Authorization, HEADER_PROFILE_ID, HEADER_PROFILE_TOKEN, HEADER_CLIENT_FAMILY, HttpHeaders.AcceptLanguage)
            .forEach { headers.remove(it) }
        header(HttpHeaders.Authorization, "Bearer $token")
        profile.first?.takeIf { it.isNotBlank() }?.let { header(HEADER_PROFILE_ID, it) }
        profile.second?.takeIf { it.isNotBlank() }?.let { header(HEADER_PROFILE_TOKEN, it) }
        header(HEADER_CLIENT_FAMILY, info.family)
        header(HttpHeaders.AcceptLanguage, info.language)
        return token
    }

    on(Send) { request ->
        val scope = tokenManager.snapshotCurrentScope()
        if (scope != null && tokenManager.accessTokenExpiresWithin(margin)) {
            refresh(scope, tokenManager.getAccessTokenForScope(scope))
        }
        val sent = request.sign(scope)
        val call = proceed(request)
        if (call.response.status != HttpStatusCode.Unauthorized) return@on call
        if (!refresh(scope, sent)) return@on call
        request.sign(scope)
        proceed(request)
    }
}
