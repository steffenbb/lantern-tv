package io.github.steffenbb.lanterntv.core.extras

import io.github.steffenbb.lanterntv.core.data.KeyValueStore
import io.github.steffenbb.lanterntv.core.data.PageDiskCache
import io.github.steffenbb.lanterntv.core.data.ProfileScopeTracker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Wave 4's settings, shared by phone and TV (kept beside [io.github.steffenbb.lanterntv.core.data.LanternPreferences]). */
class ExtrasPreferences(
    private val store: KeyValueStore,
    private val profile: ProfileScopeTracker? = null,
) {
    private val _seasonal = MutableStateFlow(store.getString(SEASONAL) != "off")

    /** "Sæsonpynt" (on by default): snow at Christmas, a few sparks at New Year … (never in Calm mode or on low-RAM devices). */
    val seasonal: StateFlow<Boolean> = _seasonal.asStateFlow()

    fun setSeasonal(on: Boolean) {
        _seasonal.value = on
        store.putString(SEASONAL, if (on) null else "off")
    }

    private val _familyScreensaver = MutableStateFlow(store.getString(FAMILY) == "on")

    /** "Kun familievenlige titler" in the screensaver (off by default). */
    val familyScreensaver: StateFlow<Boolean> = _familyScreensaver.asStateFlow()

    fun setFamilyScreensaver(on: Boolean) {
        _familyScreensaver.value = on
        store.putString(FAMILY, if (on) "on" else null)
    }

    private val _idleMinutes = MutableStateFlow(store.getString(IDLE)?.toIntOrNull() ?: IdleMode.DEFAULT_MINUTES)

    /** The TV's in-app screensaver after this many minutes on Hjem without a key press; 0 is off. */
    val idleMinutes: StateFlow<Int> = _idleMinutes.asStateFlow()

    fun setIdleMinutes(minutes: Int) {
        val value = minutes.coerceAtLeast(0)
        _idleMinutes.value = value
        store.putString(IDLE, value.toString())
    }

    /** The Hjem card for [offer] ("wrapped:2026", "month:2026-11") was put away by the active profile. */
    fun dismissedOffer(offer: String): Boolean {
        val key = dismissedKey() ?: return false
        return store.getString(key) == offer
    }

    fun dismissOffer(offer: String) {
        val key = dismissedKey() ?: return
        store.putString(key, offer)
    }

    private fun dismissedKey(): String? {
        val tracker = profile ?: return DISMISSED
        val current = tracker.key.value ?: return null
        return "${DISMISSED}_${PageDiskCache.sha256(current).take(12)}"
    }

    private companion object {
        const val SEASONAL = "extras_seasonal"
        const val FAMILY = "extras_family_screensaver"
        const val IDLE = "extras_idle_minutes"
        const val DISMISSED = "extras_dismissed_offer"
    }
}
