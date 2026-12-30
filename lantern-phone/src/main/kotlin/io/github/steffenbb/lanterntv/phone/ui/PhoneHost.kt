package io.github.steffenbb.lanterntv.phone.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import io.github.steffenbb.lanterntv.phone.LanternPhoneNavigator
import io.github.steffenbb.lanterntv.phone.LocalLanternNavigator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The phone screens' own settings: calm mode and recent searches. */
@Stable
class LanternPhonePrefs private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("lantern_phone", Context.MODE_PRIVATE)
    private val _calm = MutableStateFlow(prefs.getBoolean(KEY_CALM, false))
    private val _recent = MutableStateFlow<List<String>>(emptyList())

    init {
        // Purge legacy unscoped recent searches so profiles never see each other's queries.
        if (prefs.contains(KEY_RECENT)) prefs.edit().remove(KEY_RECENT).apply()
    }

    val calmMode: StateFlow<Boolean> = _calm.asStateFlow()

    /** Deprecated unscoped list kept for source compatibility; use core RecentSearches instead. */
    val recentSearches: StateFlow<List<String>> = _recent.asStateFlow()

    fun setCalmMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CALM, enabled).apply()
        _calm.value = enabled
    }

    /** Deprecated no-op persistence; SearchRoute uses profile-scoped core RecentSearches. */
    fun addRecentSearch(text: String) {
        val next = RecentSearches.add(_recent.value, text)
        if (next == _recent.value) return
        _recent.value = next
    }

    companion object {
        private const val KEY_CALM = "calm_mode"
        private const val KEY_RECENT = "recent_searches"
        private const val SEPARATOR = "\u001F"
        const val MAX_RECENT = 6

        @Volatile private var instance: LanternPhonePrefs? = null

        fun get(context: Context): LanternPhonePrefs =
            instance ?: synchronized(this) { instance ?: LanternPhonePrefs(context.applicationContext).also { instance = it } }
    }
}

/** Recent searches: newest first, no duplicates (ignoring case), at most [LanternPhonePrefs.MAX_RECENT]. */
object RecentSearches {
    fun add(current: List<String>, text: String): List<String> {
        val clean = text.trim()
        if (clean.length < 2) return current
        return (listOf(clean) + current.filterNot { it.equals(clean, ignoreCase = true) }).take(LanternPhonePrefs.MAX_RECENT)
    }
}

val LocalLanternPhonePrefs = staticCompositionLocalOf<LanternPhonePrefs?> { null }

/**
 * Everything a Lantern phone screen needs around it: the theme (with calm
 * mode), the [navigator] and the app's shared-element hook.
 */
@Composable
fun LanternPhoneHost(
    navigator: LanternPhoneNavigator,
    sharedElements: LanternSharedElements = LanternSharedElements.None,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember(context) { LanternPhonePrefs.get(context) }
    val calm by prefs.calmMode.collectAsState()
    LanternPhoneTheme(calmPreference = calm) {
        CompositionLocalProvider(
            LocalLanternNavigator provides navigator,
            LocalLanternSharedElements provides sharedElements,
            LocalLanternPhonePrefs provides prefs,
            content = content,
        )
    }
}
