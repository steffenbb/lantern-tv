package io.github.steffenbb.lanterntv.api.service

import java.security.MessageDigest
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * The secret part of the link to the apps' download page: an HMAC of the
 * secret lantern-tv-api and Lantern Track already share (APP_API_SECRET), so
 * both work out the same token with no new secret anywhere. Lantern Track
 * serves the page at `/lantern/<token>/`; lantern-tv-api the APKs at
 * `/v1/app/download/<token>/<platform>/<abi>.apk`. Changing APP_API_SECRET
 * changes the link. Null when the secret is not set.
 */
object DownloadLinks {
    const val LABEL = "lantern-app-downloads-v1"
    const val LENGTH = 24

    fun token(secret: String): String? {
        if (secret.isBlank()) return null
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(secret.toByteArray(), "HmacSHA256")) }
        val digest = mac.doFinal(LABEL.toByteArray())
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest).take(LENGTH)
    }

    /** Whether [given] is the token of [secret], compared in constant time. */
    fun matches(secret: String, given: String?): Boolean {
        val expected = token(secret) ?: return false
        given ?: return false
        return MessageDigest.isEqual(expected.toByteArray(), given.toByteArray())
    }
}
