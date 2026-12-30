package io.github.steffenbb.lanterntv.core.net

/** Why a lantern-tv-api call failed, in the terms a screen cares about. */
sealed interface ApiFailure {
    /** No Silo session, or Silo refused it even after a refresh. */
    data object Unauthorized : ApiFailure

    /** 404: `not_found`, `unknown_page`, `unknown_row`, `unknown_title`, `unknown_user` … */
    data class NotFound(val code: String) : ApiFailure

    /** 503 `silo_busy` or 429: try again after [retryAfterSeconds] (when given). */
    data class Busy(val retryAfterSeconds: Long?) : ApiFailure

    /** The request never got an answer (offline, DNS, timeout). */
    data class Network(val cause: Throwable? = null) : ApiFailure

    /** Any other answer: 400 `bad_sort`, 403 `unknown_profile`, 502 `upstream_unavailable` … */
    data class Server(val status: Int, val code: String?) : ApiFailure
}

/** A lantern-tv-api answer: the value, or why there is none. */
sealed interface LanternResult<out T> {
    data class Ok<out T>(val value: T) : LanternResult<T>
    data class Err(val failure: ApiFailure) : LanternResult<Nothing>
}

inline fun <T, R> LanternResult<T>.map(transform: (T) -> R): LanternResult<R> = when (this) {
    is LanternResult.Ok -> LanternResult.Ok(transform(value))
    is LanternResult.Err -> this
}

fun <T> LanternResult<T>.getOrNull(): T? = (this as? LanternResult.Ok)?.value
fun LanternResult<*>.failureOrNull(): ApiFailure? = (this as? LanternResult.Err)?.failure

/** Thrown inside the client when a request cannot be sent at all; mapped to [ApiFailure]. */
class LanternApiException(val failure: ApiFailure) : RuntimeException(failure.toString())
