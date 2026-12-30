package io.github.steffenbb.lanterntv.api.service

import com.github.benmanes.caffeine.cache.Ticker
import io.github.steffenbb.lanterntv.api.cache.TtlCache
import io.github.steffenbb.lanterntv.api.model.CrashReport
import io.github.steffenbb.lanterntv.api.model.StoredCrash
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteIfExists
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.time.Duration.Companion.minutes

/**
 * The apps' crash reports, one JSON file each under [root], so they outlive
 * a restart: the newest [KEEP] are kept, at most [PER_MINUTE] a minute from
 * one profile and device. Read back newest first with the release key.
 * Tokens, keys and query strings are cut out of the text before it is kept.
 */
class CrashStore(
    private val root: Path,
    ticker: Ticker = Ticker.systemTicker(),
    private val now: () -> Instant = Instant::now,
) {
    private val log = LoggerFactory.getLogger(CrashStore::class.java)
    private val lock = Any()
    private val posts = TtlCache<String, AtomicInteger>(ttl = 1.minutes, maxSize = 10_000, ticker = ticker)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private var lastStamp: Long? = null

    /** Keeps [report] from [from] (the sender's tag); false when that sender sent too many this minute. */
    fun add(from: String, report: CrashReport): Boolean {
        val count = posts.getOrCreate(from) { AtomicInteger() }
        if (count.incrementAndGet() > PER_MINUTE) return false
        val at = now()
        val kept = StoredCrash(from = from, receivedAt = at.toString(), report = clean(report))
        synchronized(lock) {
            val dir = root.createDirectories()
            val existing = files(dir)
            val prevMax = lastStamp ?: existing.lastOrNull()?.name?.substringBefore('-')?.toLongOrNull() ?: 0L
            val stamp = maxOf(at.toEpochMilli(), prevMax + 1)
            lastStamp = stamp
            val target = dir.resolve("${stamp.toString().padStart(15, '0')}-${UUID.randomUUID()}.json")
            val tmp = target.resolveSibling("${target.fileName}.tmp")
            try {
                tmp.writeText(json.encodeToString(StoredCrash.serializer(), kept))
                try {
                    Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
                } catch (_: AtomicMoveNotSupportedException) {
                    Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING)
                }
            } finally {
                runCatching { tmp.deleteIfExists() }
            }
            val updated = files(dir)
            updated.dropLast(KEEP).forEach { runCatching { Files.deleteIfExists(it) } }
        }
        val firstLine = kept.report.trace.lineSequence().firstOrNull()?.take(160)?.replace('\r', ' ')?.replace('\n', ' ').orEmpty()
        val platform = kept.report.platform.replace('\r', ' ').replace('\n', ' ')
        val version = kept.report.versionName.replace('\r', ' ').replace('\n', ' ')
        log.info("Crash from {}: {} {} {}", from, platform, version, firstLine)
        return true
    }

    /** The newest [limit] reports, newest first. */
    fun recent(limit: Int): List<StoredCrash> = synchronized(lock) {
        if (!Files.isDirectory(root)) return emptyList()
        files(root).asReversed().take(limit.coerceIn(1, KEEP)).mapNotNull { file ->
            runCatching { json.decodeFromString(StoredCrash.serializer(), file.readText()) }
                .onFailure { log.warn("Unreadable crash file {}", file.name) }
                .getOrNull()
        }
    }

    private fun files(dir: Path): List<Path> =
        dir.listDirectoryEntries("*.json").filter { it.isRegularFile() }.sortedBy { it.name }

    companion object {
        const val KEEP = 300
        const val PER_MINUTE = 10
        const val BODY_MOST = 96 * 1024
        const val TRACE_MOST = 48 * 1024

        private val secrets = listOf(
            // Authorization headers and bearer tokens
            Regex("""(?i)(bearer\s+)[A-Za-z0-9._~+/=-]{8,}""") to "$1…",
            // Sensitive HTTP headers
            Regex("""(?i)((?:authorization|proxy-authorization|cookie|set-cookie|x-profile-token|x-release-key|x-api-key)\s*:\s*)[^\r\n]+""") to "$1…",
            // JSON-formatted secret fields
            Regex("""(?i)("(?:token|access_token|refresh_token|profile_token|api_key|apikey|password|secret|cookie|set_cookie|set-cookie|session|sessionid|csrf)"\s*:\s*")[^"]+(")""") to "$1…$2",
            // key=value pairs that name a secret
            Regex("""(?i)\b(token|access_token|refresh_token|api_key|apikey|key|password|secret|signature|sig|cookie|sessionid)=([^&\s"']+)""") to "$1=…",
            // A URL's query string
            Regex("""(https?://[^\s?"']+)\?[^\s"']*""") to "$1?…",
        )

        /** [text] without tokens, keys or query strings. */
        fun redact(text: String): String = secrets.fold(text) { acc, (regex, with) -> regex.replace(acc, with) }

        fun clean(report: CrashReport): CrashReport = report.copy(
            platform = report.platform.take(16),
            versionName = report.versionName.take(40),
            device = report.device.take(80),
            thread = report.thread.take(80),
            screen = report.screen?.take(120),
            trace = redact(report.trace.take(TRACE_MOST)),
        )
    }
}

