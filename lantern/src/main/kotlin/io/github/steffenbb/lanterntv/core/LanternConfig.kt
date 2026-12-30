package io.github.steffenbb.lanterntv.core

/**
 * Where lantern-tv-api lives. The default comes from the build
 * (`BuildConfig.LANTERN_API_URL`, overridable with the Gradle property
 * `lantern.apiUrl`).
 */
data class LanternConfig(
    val apiBaseUrl: String = BuildConfig.LANTERN_API_URL,
) {
    /** [apiBaseUrl] without a trailing slash. */
    val baseUrl: String get() = apiBaseUrl.trimEnd('/')
}
