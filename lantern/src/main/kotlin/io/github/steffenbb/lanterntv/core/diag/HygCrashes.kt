package io.github.steffenbb.lanterntv.core.diag

import android.content.Context
import android.os.Build
import io.github.steffenbb.lanterntv.api.model.CrashReport
import io.github.steffenbb.lanterntv.core.net.LanternApi
import kotlinx.serialization.json.Json
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Crash reports for the developer: a crash is written to a small file the
 * moment it happens (before Silo's own crash capture and Android get it), and
 * sent to lantern-tv-api (`POST /v1/app/crash`) when Hjem next loads. Silo's own
 * crash reporting is left as it is. Tokens and query strings are cut out of
 * the text before it is written; lantern-tv-api cuts them again.
 */
object HygCrashes {
    private const val DIR = "lantern-crashes"
    private const val KEEP = 5
    private const val TRACE_MOST = 48 * 1024

    private val installed = AtomicBoolean(false)
    private val sending = AtomicBoolean(false)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    /** The Lantern route in front ("lantern/title/…" without ids), for the report. */
    @Volatile var screen: String? = null

    /** Call once from the Application's onCreate, after Silo's crash capture. */
    fun install(context: Context, platform: String) {
        if (!installed.compareAndSet(false, true)) return
        this.platform = platform
        val app = context.applicationContext
        val dir = File(app.filesDir, DIR)
        val (versionName, versionCode) = version(app)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val report = CrashReport(
                    at = Instant.now().toString(),
                    platform = platform,
                    versionName = versionName,
                    versionCode = versionCode,
                    sdk = Build.VERSION.SDK_INT,
                    device = "${Build.MANUFACTURER} ${Build.MODEL}".take(80),
                    thread = thread.name.take(80),
                    trace = redact(stackTrace(throwable)),
                    screen = screen,
                )
                write(dir, report)
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    /** Sends the crashes written since the last send; each one that arrives (or is refused as bad) is deleted. */
    suspend fun sendPending(context: Context, api: LanternApi) {
        if (!sending.compareAndSet(false, true)) return
        try {
            val dir = File(context.applicationContext.filesDir, DIR)
            runCatching { collectExits(context.applicationContext, dir) }
            val files = synchronized(dirLock) {
                dir.listFiles { f -> f.isFile && f.name.endsWith(".json") }?.sortedBy { it.name }.orEmpty()
            }
            for (file in files) {
                val report = synchronized(dirLock) {
                    if (!file.exists()) null
                    else runCatching { json.decodeFromString(CrashReport.serializer(), file.readText()) }.getOrNull()
                        .also { if (it == null) file.delete() }
                } ?: continue
                when (api.sendCrash(report)) {
                    in 200..299, 400 -> synchronized(dirLock) { file.delete() }
                    else -> return // offline or too many: try again next time
                }
            }
        } finally {
            sending.set(false)
        }
    }

    private const val PREFS = "lantern-crashes"
    private const val EXITS_SEEN = "exits_seen"
    private const val EXITS_ASKED = 16

    /**
     * Why Android ended the app before (Android 11+): freezes ("not
     * responding", with every thread's stack) and native crashes, which the
     * handler above never sees, written as crash reports. Each is written
     * once (the newest time seen is kept); Java crashes are left out (the
     * handler wrote those). The version is today's: the exit may be an older one's.
     */
    @androidx.annotation.VisibleForTesting
    fun collectExits(context: Context, dir: File) {
        if (Build.VERSION.SDK_INT < 30) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val seen = prefs.getLong(EXITS_SEEN, -1L)
        val manager = context.getSystemService(android.app.ActivityManager::class.java) ?: return
        val exits = manager.getHistoricalProcessExitReasons(context.packageName, 0, EXITS_ASKED)
        // The first time: only remember where we are, so old exits are not sent as new
        val newest = exits.maxOfOrNull { it.timestamp } ?: return
        if (seen < 0) {
            prefs.edit().putLong(EXITS_SEEN, newest).apply()
            return
        }
        val (versionName, versionCode) = version(context)
        exits.filter { it.timestamp > seen }.sortedBy { it.timestamp }.forEach { exit ->
            val kind = when (exit.reason) {
                android.app.ApplicationExitInfo.REASON_ANR -> "ANR (appen svarede ikke)"
                android.app.ApplicationExitInfo.REASON_CRASH_NATIVE -> "Native crash"
                android.app.ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "Initialization failure"
                else -> null
            } ?: return@forEach
            val details = if (exit.reason == android.app.ApplicationExitInfo.REASON_ANR) {
                runCatching { exit.traceInputStream?.use { readBounded(it, TRACE_MOST) } }.getOrNull().orEmpty()
            } else {
                "" // a native crash's trace is a binary tombstone
            }
            write(
                dir,
                CrashReport(
                    at = Instant.ofEpochMilli(exit.timestamp).toString(),
                    platform = platformOf(context),
                    versionName = versionName,
                    versionCode = versionCode,
                    sdk = Build.VERSION.SDK_INT,
                    device = "${Build.MANUFACTURER} ${Build.MODEL}".take(80),
                    thread = exit.processName.orEmpty().take(80),
                    trace = redact(("$kind: ${exit.description.orEmpty()} (importance ${exit.importance}, pss ${exit.pss} kB)\n$details").take(TRACE_MOST)),
                    screen = null,
                ),
            )
        }
        prefs.edit().putLong(EXITS_SEEN, newest).apply()
    }

    @Volatile private var platform: String = "phone"
    private val dirLock = Any()

    private fun platformOf(@Suppress("UNUSED_PARAMETER") context: Context): String = platform

    private fun readBounded(input: java.io.InputStream, limit: Int): String {
        val out = java.io.ByteArrayOutputStream(minOf(limit, 8 * 1024))
        val buffer = ByteArray(4 * 1024)
        var remaining = limit
        while (remaining > 0) {
            val read = input.read(buffer, 0, minOf(buffer.size, remaining))
            if (read <= 0) break
            out.write(buffer, 0, read)
            remaining -= read
        }
        return out.toString(Charsets.UTF_8.name())
    }

    internal fun write(dir: File, report: CrashReport) = synchronized(dirLock) {
        dir.mkdirs()
        val name = "${System.currentTimeMillis().toString().padStart(15, '0')}-${java.util.UUID.randomUUID()}.json"
        File(dir, name).writeText(json.encodeToString(CrashReport.serializer(), report))
        dir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?.sortedBy { it.name }
            ?.dropLast(KEEP)
            ?.forEach { it.delete() }
    }

    internal fun stackTrace(throwable: Throwable): String {
        val out = StringWriter()
        PrintWriter(out).use { throwable.printStackTrace(it) }
        return out.toString().take(TRACE_MOST)
    }

    private val secrets = listOf(
        Regex("""(?i)(bearer\s+)[A-Za-z0-9._~+/=-]{8,}""") to "$1…",
        Regex("""(?i)((?:authorization|cookie|set-cookie|x-profile-token|x-release-key)\s*:\s*)[^\r\n]+""") to "$1…",
        Regex("""(?i)("(?:token|access_token|refresh_token|profile_token|api_key|apikey|password|secret|cookie|set-cookie)"\s*:\s*")[^"]+(")""") to "$1…$2",
        Regex("""(?i)\b(token|access_token|refresh_token|api_key|apikey|key|password|secret|signature|sig|cookie)=([^&\s"']+)""") to "$1=…",
        Regex("""(https?://[^\s?"']+)\?[^\s"']*""") to "$1?…",
    )

    /** [text] without tokens, keys, cookies or query strings. */
    fun redact(text: String): String = secrets.fold(text) { acc, (regex, with) -> regex.replace(acc, with) }

    private fun version(context: Context): Pair<String, Int> = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt() else @Suppress("DEPRECATION") info.versionCode
        (info.versionName ?: "?") to code
    }.getOrDefault("?" to 0)
}
