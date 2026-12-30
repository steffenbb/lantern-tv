package io.github.steffenbb.lanterntv.api.auth

import io.github.steffenbb.lanterntv.api.cache.TtlCache
import io.github.steffenbb.lanterntv.api.silo.SiloAuth
import io.github.steffenbb.lanterntv.api.silo.SiloClient
import io.github.steffenbb.lanterntv.api.silo.SiloForbidden
import io.github.steffenbb.lanterntv.api.lanterntrack.TrackCaller
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import io.ktor.http.HttpHeaders
import io.ktor.server.application.ApplicationCall
import java.security.MessageDigest
import kotlin.time.Duration.Companion.minutes

/** Who an app request is from. Lives for one request; holds the token only to forward it to Silo. */
data class Identity(
    val username: String,
    val profileId: String,
    val profileName: String,
    val isPrimary: Boolean,
    val silo: SiloAuth,
    val lang: String,
    /** "tv", "mobile" or "tablet". */
    val clientFamily: String,
    /** A short tag for the signed-in device (the start of its Silo token's hash), for diagnostics. */
    val device: String = "",
) {
    /** The user Lantern Track knows: the login for the primary profile, else "login#Profile". */
    val trackUser: String get() = trackUserOf(username, profileName, isPrimary)

    /** Keys this user's cached data: never the token. */
    val cacheKey: String get() = "$username#$profileId"

    override fun toString() = "Identity($username, profile=$profileId)"

    companion object {
        fun trackUserOf(username: String, profileName: String, isPrimary: Boolean) =
            if (isPrimary || profileName.isBlank()) username else "$username#$profileName"
    }
}

/** The app request's own failures, answered as `{"error": code}`. */
class ApiProblem(val status: Int, val code: String) : RuntimeException(code)

/**
 * Turns an app request's Silo token and profile into an [Identity], asking
 * Silo (account/me and profiles) at most once per token, profile and profile
 * token every five minutes. The cache key holds the tokens' SHA-256, never
 * the tokens.
 *
 * A PIN-protected profile (`has_pin`) needs its profile token
 * (`X-Profile-Token`, what Silo gave the app for the PIN): without one the
 * answer is 403 `profile_verification_required`, and the token is checked
 * with a profile-scoped Silo call (`GET /progress?limit=1`, which Silo
 * refuses with 403 `profile_verification_required` for a missing, wrong or
 * stale token) before the identity is known. Profile list and account calls
 * alone would not check it: they work without a profile.
 */
class IdentityResolver(private val silo: SiloClient) {
    private data class Known(val username: String, val profileName: String, val isPrimary: Boolean)

    private val cache = TtlCache<String, Known>(ttl = 5.minutes, maxSize = 10_000)

    suspend fun resolve(call: ApplicationCall): Identity {
        val header = call.request.headers[HttpHeaders.Authorization].orEmpty()
        val token = header.removePrefix("Bearer ").removePrefix("bearer ").trim()
        if (token.isEmpty() || token == header.trim()) throw ApiProblem(401, "unauthorized")
        val profileId = call.request.headers["X-Profile-Id"]?.trim()?.ifEmpty { null }
            ?: throw ApiProblem(400, "missing_profile")
        val profileToken = call.request.headers["X-Profile-Token"]?.trim()?.ifEmpty { null }
        val family = clientFamily(call.request.headers["X-Client-Family"])
        val tokenHash = sha256(token)
        val firstAuth = SiloAuth(token, profileId, profileToken, family, limiterKey = tokenHash)
        val profileTokenHash = profileToken?.let(::sha256).orEmpty()
        val known = cache.get("$tokenHash:$profileId:$profileTokenHash") {
            val (account, profiles) = coroutineScope {
                val meCall = async { silo.me(firstAuth) }
                val profilesCall = async { silo.profiles(firstAuth) }
                meCall.await() to profilesCall.await()
            }
            val profile = profiles.firstOrNull { it.id == profileId }
                ?: throw ApiProblem(403, "unknown_profile")
            if (profile.hasPin) verifyProfileToken(firstAuth)
            Known(account.username, profile.name, profile.isPrimary)
        }
        // Every Lantern Track call made for this request names the profile (TrackCaller).
        currentCoroutineContext()[TrackCaller]?.profileId = profileId
        return Identity(
            username = known.username,
            profileId = profileId,
            profileName = known.profileName,
            isPrimary = known.isPrimary,
            silo = firstAuth.copy(limiterKey = "user:${known.username.lowercase()}"),
            lang = language(call.request.headers[HttpHeaders.AcceptLanguage]),
            clientFamily = family,
            device = tokenHash.take(6),
        )
    }

    /** 403 `profile_verification_required` unless Silo takes the profile token for the profile. */
    private suspend fun verifyProfileToken(auth: SiloAuth) {
        if (auth.profileToken == null) throw ApiProblem(403, PROFILE_VERIFICATION_REQUIRED)
        try {
            silo.checkProfile(auth)
        } catch (_: SiloForbidden) {
            throw ApiProblem(403, PROFILE_VERIFICATION_REQUIRED)
        }
    }

    /** Forget a cached identity (e.g. when a live Silo call rejects the token with 401/403). */
    fun invalidate(auth: SiloAuth) {
        val key = "${sha256(auth.token)}:${auth.profileId}:${auth.profileToken?.let(::sha256).orEmpty()}"
        cache.invalidate(key)
    }

    fun cachedIdentities(): Long = cache.size()

    companion object {
        /** Silo's own code for a PIN profile asked for without a (valid) profile token. */
        const val PROFILE_VERIFICATION_REQUIRED = "profile_verification_required"

        fun sha256(text: String): String =
            MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

        fun clientFamily(value: String?): String = when (value?.trim()?.lowercase()) {
            "tv" -> "tv"
            "tablet" -> "tablet"
            else -> "mobile"
        }

        /** "da" unless the first language the app names that we have is English. */
        fun language(acceptLanguage: String?): String {
            val wanted = acceptLanguage.orEmpty().split(',')
                .mapNotNull { part ->
                    val pieces = part.split(';')
                    val tag = pieces[0].trim().lowercase().substringBefore('-')
                    val q = pieces.drop(1).firstNotNullOfOrNull { p ->
                        p.trim().takeIf { it.startsWith("q=") }?.removePrefix("q=")?.toDoubleOrNull()
                    } ?: 1.0
                    if (tag.isEmpty()) null else tag to q
                }
                .sortedByDescending { it.second }
            return wanted.firstOrNull { it.first == "da" || it.first == "en" || it.first == "nb" || it.first == "no" || it.first == "sv" }
                ?.first?.let { if (it == "en") "en" else "da" } ?: "da"
        }
    }
}
