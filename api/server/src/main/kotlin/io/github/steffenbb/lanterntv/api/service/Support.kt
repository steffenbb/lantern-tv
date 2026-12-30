package io.github.steffenbb.lanterntv.api.service

import org.slf4j.Logger
import kotlin.coroutines.cancellation.CancellationException

/**
 * Runs [block], turning any failure but cancellation into a failed [Result],
 * logged by its type only (upstream messages could carry URLs; never tokens,
 * but keep the log short).
 */
suspend fun <T> attempt(log: Logger, what: String, block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    log.info("{} failed: {}: {}", what, e.javaClass.simpleName, e.message?.take(200))
    Result.failure(e)
}
