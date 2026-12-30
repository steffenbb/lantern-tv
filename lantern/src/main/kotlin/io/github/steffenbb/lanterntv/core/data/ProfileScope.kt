package io.github.steffenbb.lanterntv.core.data

import io.github.steffenbb.lanterntv.core.log.HygLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.siloserver.silo.network.AuthScopeSnapshot
import org.siloserver.silo.network.TokenManager
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Who the app is browsing as: a key for the Silo server, account and profile.
 * Everything Lantern keeps (pages, titles, hidden cards) belongs to one key
 * and is dropped when it changes.
 *
 * [current] reads the key afresh and tells the listeners synchronously, before
 * returning, when it changed; repositories call it before every load, so a
 * profile switch can never serve the previous profile's data. Token saves and
 * session ends ([TokenManager.tokensSaved], [TokenManager.sessionExpired]) are
 * checked in the background too.
 */
class ProfileScopeTracker(
    private val read: suspend () -> String?,
) {
    private val _key = MutableStateFlow<String?>(null)
    private val listeners = CopyOnWriteArrayList<(previous: String?, current: String?) -> Unit>()

    /** The last key seen; null when signed out (or not read yet). */
    val key: StateFlow<String?> = _key.asStateFlow()

    suspend fun current(): String? {
        val now = try {
            read()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A failed read (storage hiccup) is not a sign-out: keep the key
            // as it was, so nothing is emptied and no screen falls back.
            HygLog.w(TAG, "Could not read the profile scope; keeping the last one", e)
            return _key.value
        }
        val previous: String?
        synchronized(this) {
            previous = _key.value
            _key.value = now
        }
        if (previous != now) listeners.forEach { it(previous, now) }
        return now
    }

    /** [listener] runs on every change of key, on the caller of [current]. */
    fun onChange(listener: (previous: String?, current: String?) -> Unit) {
        listeners += listener
    }

    /** Re-reads the key whenever [signals] fires (token saves, session ends). */
    fun watch(scope: CoroutineScope, signals: Flow<Unit>) {
        scope.launch { signals.collect { current() } }
    }

    companion object {
        private const val TAG = "LanternProfile"

        fun keyOf(scope: AuthScopeSnapshot): String =
            listOf(scope.serverId, scope.accountId.orEmpty(), scope.profileId.orEmpty()).joinToString("|")

        fun from(tokenManager: TokenManager, scope: CoroutineScope): ProfileScopeTracker =
            ProfileScopeTracker {
                tokenManager.snapshotCurrentScope()?.let(::keyOf)
                    ?: tokenManager.getAccessToken()?.let {
                        "${tokenManager.getCurrentServerId().orEmpty()}||${tokenManager.getProfileId().orEmpty()}"
                    }
            }.apply {
                watch(scope, tokenManager.tokensSaved)
                watch(scope, tokenManager.sessionExpired)
            }
    }
}
