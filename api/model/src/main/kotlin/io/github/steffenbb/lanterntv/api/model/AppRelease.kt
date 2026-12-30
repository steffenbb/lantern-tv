package io.github.steffenbb.lanterntv.api.model

import kotlinx.serialization.Serializable

/**
 * A build of a Lantern app that lantern-tv-api holds for the in-app updater
 * (`GET /v1/app/{platform}/latest`), and the answer to an upload
 * (`POST /v1/app/releases`).
 */
@Serializable
data class AppRelease(
    val versionCode: Int,
    val versionName: String,
    /** What changed, one line a change (commit subjects). */
    val notes: String = "",
    /** The APK's SHA-256, lower-case hex. */
    val sha256: String,
    /** The APK's size in bytes. */
    val size: Long,
    /** Where to download it: a path on lantern-tv-api (`/v1/app/phone/2042/arm64-v8a.apk`), signed in like every /v1 call. */
    val url: String,
    /** "phone" or "tv". */
    val platform: String = "",
    /** "arm64-v8a", "armeabi-v7a" or "universal". */
    val abi: String = "",
    /** When it was uploaded, ISO 8601. */
    val publishedAt: String? = null,
    /**
     * At least one device reported that this build started and drew its
     * first page (`POST /v1/app/started`). The newest good build is kept
     * when newer ones arrive.
     */
    val good: Boolean = false,
    /** The source commit it was built from, when the publisher said. */
    val commit: String? = null,
) {
    companion object {
        val PLATFORMS = setOf("phone", "tv")
        const val UNIVERSAL = "universal"
        /** "arm64-v8a", "armeabi-v7a", "x86_64" or "universal". */
        val ABIS = setOf("arm64-v8a", "armeabi-v7a", "x86_64", UNIVERSAL)
    }
}

/**
 * `POST /v1/app/started`: the app reports, once per installed version, that
 * it started and drew its home page, so lantern-tv-api knows the build is good.
 */
@Serializable
data class AppStartedRequest(
    /** "phone" or "tv". */
    val platform: String,
    /** The ABI the device asks updates for. */
    val abi: String,
    val versionCode: Int,
)

/** The answer to [AppStartedRequest]: whether lantern-tv-api holds that build (and now counts it good). */
@Serializable
data class AppStartedResponse(val known: Boolean)

/**
 * `GET /v1/app/flags`: switches the server sets for the signed-in app.
 * Missing fields are off.
 */
@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
@Serializable
data class AppFlags(
    /**
     * Send diagnostics (`POST /v1/app/diag`: key presses, focus moves, page
     * loads) for a while. Off unless the owner turned it on for this login.
     */
    @kotlinx.serialization.EncodeDefault val diag: Boolean = false,
)

/**
 * A crash an app caught (`POST /v1/app/crash`), sent on the next start.
 * lantern-tv-api keeps the newest few hundred for the developer, read back
 * with the release key (`GET /v1/app/crashes`). No titles or addresses:
 * tokens and query strings are cut out of [trace] on both ends.
 */
@Serializable
data class CrashReport(
    /** When it crashed, ISO 8601 (UTC). */
    val at: String,
    /** "phone" or "tv". */
    val platform: String,
    val versionName: String,
    val versionCode: Int,
    /** Android's API level. */
    val sdk: Int,
    /** "NVIDIA SHIELD Android TV". */
    val device: String,
    /** The thread that crashed ("main"). */
    val thread: String,
    /** The exception and its causes, as Java prints them (at most 48 KB). */
    val trace: String,
    /** The screen or route in front, when the app knows it. */
    val screen: String? = null,
)

/** A [CrashReport] as lantern-tv-api keeps it: who sent it ("login#Profile/tv/a1b2c3") and when it arrived. */
@Serializable
data class StoredCrash(
    val from: String,
    val receivedAt: String,
    val report: CrashReport,
)
