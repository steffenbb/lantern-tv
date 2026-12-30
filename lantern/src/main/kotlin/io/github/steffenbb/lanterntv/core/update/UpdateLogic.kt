package io.github.steffenbb.lanterntv.core.update

import io.github.steffenbb.lanterntv.api.model.AppRelease
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/** The in-app updater's rules, free of Android so they are tested on the JVM. */
object UpdateLogic {
    /** How often the app asks lantern-tv-api for a newer build while it runs (and on resume). */
    const val CHECK_INTERVAL_MS = 12L * 60 * 60 * 1000

    /** A failed check is tried again this much later, not at every resume. */
    const val RETRY_AFTER_FAILURE_MS = 60L * 60 * 1000

    /** "Senere" keeps the offer away this long. */
    const val SNOOZE_MS = 24L * 60 * 60 * 1000

    /** True when [offered] is a newer build than the installed [currentVersionCode]. */
    fun isNewer(offered: AppRelease, currentVersionCode: Long): Boolean = offered.versionCode.toLong() > currentVersionCode

    /**
     * The build to ask for, from the device's ABIs in order of preference
     * (`Build.SUPPORTED_ABIS`): its primary ABI when the publisher builds one, otherwise
     * the universal APK (x86 emulators, anything unusual). A 64-bit device
     * that runs a 32-bit userspace lists armeabi-v7a first and gets that.
     */
    fun chooseAbi(supportedAbis: List<String>): String = when (supportedAbis.firstOrNull()?.trim()?.lowercase()) {
        "arm64-v8a" -> "arm64-v8a"
        "armeabi-v7a" -> "armeabi-v7a"
        "x86_64" -> "x86_64"
        else -> AppRelease.UNIVERSAL
    }

    /** "tv" for the TV app (it requires `android.software.leanback`), "phone" otherwise. */
    fun platformOf(requiredFeatures: Collection<String>): String =
        if (LEANBACK in requiredFeatures) "tv" else "phone"

    const val LEANBACK = "android.software.leanback"

    /** True when an automatic check is due: [nextCheckAt] (0 for never checked) has come. */
    fun dueForCheck(nextCheckAt: Long, now: Long): Boolean = now >= nextCheckAt

    /** True while "Senere" holds the offer back. A manual check ignores it. */
    fun snoozed(snoozedUntil: Long, now: Long): Boolean = now < snoozedUntil

    /** The SHA-256 of [input], lower-case hex. */
    fun sha256(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** True when [file] is exactly the build [release] describes (size and SHA-256). */
    fun verify(file: File, release: AppRelease): Boolean {
        if (!file.isFile) return false
        if (release.size > 0 && file.length() != release.size) return false
        val expected = release.sha256.trim().lowercase()
        if (expected.length != 64) return false
        return file.inputStream().use(::sha256) == expected
    }

    /** Download progress 0..1, or null when the size is unknown. */
    fun progress(done: Long, total: Long): Float? =
        if (total <= 0) null else (done.toFloat() / total).coerceIn(0f, 1f)

    /** Release notes (commit subjects, one a line) as at most [most] lines, list markers dropped. */
    fun noteLines(notes: String, most: Int): List<String> =
        notes.lines().map { it.trim().removePrefix("- ").removePrefix("* ").trim() }.filter { it.isNotEmpty() }.take(most)

    /** "58" for 58 MB, rounded, at least 1. */
    fun megabytes(bytes: Long): String = ((bytes + 512 * 1024) / (1024 * 1024)).coerceAtLeast(1).toString()
}
