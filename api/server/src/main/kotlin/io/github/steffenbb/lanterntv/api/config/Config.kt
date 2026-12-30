package io.github.steffenbb.lanterntv.api.config

/** Settings from the environment. Secrets are held in memory only and never logged. */
data class Config(
    val siloUrl: String = "https://silo.example.com",
    val lanterntrackUrl: String = "http://lantern-track:8000",
    /** Bearer for Lantern Track's app API (APP_API_SECRET). */
    val appApiSecret: String = "",
    /** Silo requests per second per user (token bucket refill; burst is the same). */
    val siloRps: Double = 5.0,
    val siloBurst: Int = 5,
    val siloMaxConcurrent: Int = 3,
    val port: Int = 8080,
    /** Where the service keeps files (a persistent volume); app builds go under `releases/`. */
    val dataDir: String = "/data",
    /** Bearer for uploading app builds (`POST /v1/app/releases`); unset turns the route off (404). */
    val releaseUploadSecret: String = "",
    /**
     * Plex's public TV theme service (`<base>/<tvdb id>.mp3`) for series
     * without a local theme (THEMES_URL; blank, the default, turns it off:
     * Plex now blocks requests from outside its own apps).
     */
    val themesUrl: String = "",
    /**
     * ThemerrDB (LizardByte's community list of YouTube theme songs by TMDB
     * id: `<base>/movies|tv_shows/themoviedb/<id>.json`) for titles without
     * a local theme (THEMERR_URL; blank turns it off).
     */
    val themerrUrl: String = DEFAULT_THEMERR_URL,
    /**
     * Silo logins whose apps send diagnostics (APP_DIAG_USERS, comma
     * separated, lower case; "*" for everyone). Empty: off, unless turned on
     * for a while with the release key (PUT /v1/app/flags/diag).
     */
    val appDiagUsers: Set<String> = emptySet(),
) {
    override fun toString(): String =
        "Config(siloUrl=$siloUrl, lanterntrackUrl=$lanterntrackUrl, appApiSecret=${if (appApiSecret.isEmpty()) "unset" else "set"}, siloRps=$siloRps, port=$port, dataDir=$dataDir, releaseUploadSecret=${if (releaseUploadSecret.isEmpty()) "unset" else "set"})"

    companion object {
        const val DEFAULT_THEMERR_URL = "https://raw.githubusercontent.com/LizardByte/ThemerrDB/database"

        fun fromEnv(env: Map<String, String> = System.getenv()): Config {
            val rps = env["SILO_RPS"]?.toDoubleOrNull()?.takeIf { it > 0 } ?: 5.0
            return Config(
                siloUrl = (env["SILO_URL"] ?: env["SILO_SERVER_URL"])?.trimEnd('/')?.ifBlank { null } ?: "https://silo.example.com",
                lanterntrackUrl = (env["LANTERN_TRACK_URL"] ?: env["TRACKLANTERN_URL"])?.trimEnd('/')?.ifBlank { null } ?: "http://lantern-track:8000",
                appApiSecret = env["APP_API_SECRET"].orEmpty(),
                siloRps = rps,
                siloBurst = env["SILO_BURST"]?.toIntOrNull()?.takeIf { it > 0 } ?: maxOf(1, rps.toInt()),
                siloMaxConcurrent = env["SILO_MAX_CONCURRENT"]?.toIntOrNull()?.takeIf { it > 0 } ?: 3,
                port = env["PORT"]?.toIntOrNull() ?: 8080,
                dataDir = env["DATA_DIR"]?.trimEnd('/')?.ifBlank { null } ?: "/data",
                releaseUploadSecret = env["RELEASE_UPLOAD_SECRET"]?.trim().orEmpty(),
                themesUrl = env["THEMES_URL"]?.trim()?.trimEnd('/').orEmpty(),
                themerrUrl = env["THEMERR_URL"]?.trim()?.trimEnd('/') ?: DEFAULT_THEMERR_URL,
                appDiagUsers = io.github.steffenbb.lanterntv.api.service.AppDiagnostics.usersOf(env["APP_DIAG_USERS"]),
            )
        }
    }
}
