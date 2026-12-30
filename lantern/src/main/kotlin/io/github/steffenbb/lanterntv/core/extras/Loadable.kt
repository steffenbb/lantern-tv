package io.github.steffenbb.lanterntv.core.extras

import io.github.steffenbb.lanterntv.core.net.LanternResult

/** What a wave 4 panel shows while it loads, once it has its answer, or when it failed. */
sealed interface Loadable<out T> {
    data object Loading : Loadable<Nothing>
    data class Ready<T>(val value: T) : Loadable<T>
    data object Failed : Loadable<Nothing>

    companion object {
        fun <T> of(result: LanternResult<T>): Loadable<T> = when (result) {
            is LanternResult.Ok -> Ready(result.value)
            is LanternResult.Err -> Failed
        }
    }
}
