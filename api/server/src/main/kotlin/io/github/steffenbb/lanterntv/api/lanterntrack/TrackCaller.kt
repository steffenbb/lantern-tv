package io.github.steffenbb.lanterntv.api.lanterntrack

import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/**
 * The Silo profile an app request is for, carried in the request's coroutine
 * context so that every Lantern Track call made for it sends `profile_id`
 * (the stable Silo profile id Lantern Track matches users on) next to
 * `user=login#Profile` (kept for Lantern Tracks that do not know profile
 * ids yet), without threading it through each service.
 *
 * lantern-tv-api puts an empty one around each call (Main.kt);
 * [io.github.steffenbb.lanterntv.api.auth.IdentityResolver] fills in the profile once it knows
 * it. Work that outlives the request (fire-and-forget events) is started with
 * a filled one of its own.
 */
class TrackCaller(profileId: String? = null) : AbstractCoroutineContextElement(Key) {
    @Volatile
    var profileId: String? = profileId

    companion object Key : CoroutineContext.Key<TrackCaller>

    override fun toString() = "TrackCaller($profileId)"
}
