package io.github.steffenbb.lanterntv.core.log

import android.util.Log

/**
 * Logcat for errors Lantern handles quietly (a failed read, a page that
 * could not be kept), so they are never swallowed without a trace. Safe in
 * JVM unit tests, where Android's logger has no native side.
 */
object HygLog {
    fun w(tag: String, message: String, error: Throwable? = null) {
        try {
            if (error == null) Log.w(tag, message) else Log.w(tag, message, error)
        } catch (_: LinkageError) {
            // JVM unit tests: no logcat.
        } catch (_: RuntimeException) {
            // android.jar stubs ("Method ... not mocked").
        }
    }
}
