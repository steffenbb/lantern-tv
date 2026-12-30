package org.siloserver.silo.common.lantern

/**
 * Lantern is made for one Silo server. A first launch connects to it straight
 * away, so nobody has to type an address; another server can still be typed in.
 */
object LanternServer {
    /** Optional prefilled Silo server URL. Unset in public builds so users enter their own server. */
    val URL: String? = null

    /** The shared TokenManager's placeholder before any server is saved. */
    private const val PLACEHOLDER = "http://localhost:8090"

    /** True when [saved] is no real server yet: the app has never connected. */
    fun isUnset(saved: String): Boolean = saved.isBlank() || saved == PLACEHOLDER
}
