package io.github.steffenbb.lanterntv.api.service

import com.github.benmanes.caffeine.cache.Ticker
import io.github.steffenbb.lanterntv.api.auth.Identity
import io.github.steffenbb.lanterntv.api.cache.TtlCache
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes

/**
 * The apps' diagnostics and update bookkeeping. With [dir], the switch and
 * the lines are kept on disk too, so a restart (every deploy) turns neither
 * off nor empties them; the offers stay in memory.
 *
 * - Diagnostic lines (`POST /v1/app/diag`), the last [LINES_MOST], each
 *   tagged with who sent it (`anna#Børn/tv/1a2b3c`), at most
 *   [POSTS_PER_MINUTE] posts a minute per profile and device.
 * - Whether an app should send them at all (`GET /v1/app/flags`): off unless
 *   `APP_DIAG_USERS` names the Silo login (or is `*`), or the publisher turned
 *   it on for a while with the release key.
 * - Which builds `/latest` offered to whom (7 days), so `POST /v1/app/started`
 *   only counts a build good when this server offered it to that profile or
 *   it is the newest.
 */
class AppDiagnostics(
    private val diagUsers: Set<String>,
    ticker: Ticker = Ticker.systemTicker(),
    private val now: () -> Long = System::currentTimeMillis,
    /** Where the switch and the lines are kept; null keeps them in memory only. */
    private val dir: java.nio.file.Path? = null,
) {
    private val log = org.slf4j.LoggerFactory.getLogger(AppDiagnostics::class.java)
    private val lines = ArrayDeque<String>()
    private val posts = TtlCache<String, AtomicInteger>(ttl = 1.minutes, maxSize = 10_000, ticker = ticker)
    private val offers = TtlCache<String, Set<String>>(ttl = 7.days, maxSize = 20_000, ticker = ticker)
    private val offersLock = Any()
    private val untilLock = Any()

    @Volatile private var diagUntilMs: Long = 0

    private val untilFile get() = dir?.resolve("diag-until")
    private val linesFile get() = dir?.resolve("diag-lines.log")

    /** Lines in the file since it was last written whole (it is written whole again past [LINES_MOST] more). */
    private var appended = 0

    init {
        if (dir != null) {
            runCatching {
                java.nio.file.Files.createDirectories(dir)
                untilFile?.takeIf { java.nio.file.Files.exists(it) }?.let { diagUntilMs = java.nio.file.Files.readString(it).trim().toLongOrNull() ?: 0 }
                linesFile?.takeIf { java.nio.file.Files.exists(it) }?.let { file ->
                    val all = java.nio.file.Files.readAllLines(file)
                    all.takeLast(LINES_MOST).forEach { lines.addLast(it) }
                    appended = all.size
                }
            }.onFailure { log.warn("Diagnostics could not be read back: {}", it.toString()) }
        }
    }

    fun diagOn(identity: Identity): Boolean =
        now() < diagUntilMs || "*" in diagUsers || identity.username.lowercase() in diagUsers

    /** The publisher turns diagnostics on for every app for [minutes] (0 turns it off). */
    fun turnOn(minutes: Long) = synchronized(untilLock) {
        diagUntilMs = if (minutes <= 0) 0 else now() + minutes.coerceAtMost(MAX_ON_MINUTES) * 60_000
        untilFile?.let { file ->
            runCatching { writeTextAtomic(file, diagUntilMs.toString()) }
                .onFailure { log.warn("Diagnostics flag could not be saved: {}", it.toString()) }
        }
    }

    /** Keeps [text]'s lines from [identity]; false when it sent too much this minute (nothing kept). */
    fun add(identity: Identity, text: String): Boolean {
        val key = "${identity.cacheKey}|${identity.device}"
        val count = posts.getOrCreate(key) { AtomicInteger() }
        if (count.incrementAndGet() > POSTS_PER_MINUTE) return false
        val tag = "${identity.trackUser}/${identity.clientFamily}/${identity.device}"
        val kept = text.lineSequence().map { CrashStore.redact(it.take(LINE_MOST)) }.filter { it.isNotBlank() }.map { "$tag $it" }.toList()
        synchronized(lines) {
            lines.addAll(kept)
            while (lines.size > LINES_MOST) lines.removeFirst()
            linesFile?.let { file -> keep(file, kept) }
        }
        return true
    }

    fun text(): String = synchronized(lines) { lines.joinToString("\n") }

    /** Appends [kept] to [file]; once it holds [LINES_MOST] lines too many, writes the last [LINES_MOST] whole atomically. Under the lock. */
    private fun keep(file: java.nio.file.Path, kept: List<String>) {
        runCatching {
            if (appended + kept.size > LINES_MOST) {
                writeLinesAtomic(file, lines)
                appended = 0
            } else {
                java.nio.file.Files.write(file, kept, java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND)
                appended += kept.size
            }
        }.onFailure { log.warn("Diagnostics could not be kept: {}", it.toString()) }
    }

    private fun writeTextAtomic(target: java.nio.file.Path, content: String) {
        val tmp = target.resolveSibling("${target.fileName}.tmp")
        try {
            java.nio.file.Files.writeString(tmp, content)
            moveAtomic(tmp, target)
        } finally {
            runCatching { java.nio.file.Files.deleteIfExists(tmp) }
        }
    }

    private fun writeLinesAtomic(target: java.nio.file.Path, content: Collection<String>) {
        val tmp = target.resolveSibling("${target.fileName}.tmp")
        try {
            java.nio.file.Files.write(tmp, content)
            moveAtomic(tmp, target)
        } finally {
            runCatching { java.nio.file.Files.deleteIfExists(tmp) }
        }
    }

    private fun moveAtomic(from: java.nio.file.Path, to: java.nio.file.Path) {
        try {
            java.nio.file.Files.move(from, to, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
        } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
            java.nio.file.Files.move(from, to, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        }
    }

    /** `/latest` offered [versionCode] of [platform] to [identity]. */
    fun offered(identity: Identity, platform: String, versionCode: Int) {
        val key = identity.cacheKey
        synchronized(offersLock) {
            offers.put(key, offers.getIfPresent(key).orEmpty() + "$platform:$versionCode")
        }
    }

    fun wasOffered(identity: Identity, platform: String, versionCode: Int): Boolean =
        "$platform:$versionCode" in offers.getIfPresent(identity.cacheKey).orEmpty()

    companion object {
        const val LINES_MOST = 3000
        const val LINE_MOST = 300
        const val POSTS_PER_MINUTE = 30
        const val BODY_MOST = 64 * 1024
        const val MAX_ON_MINUTES = 24 * 60L

        fun usersOf(value: String?): Set<String> =
            value.orEmpty().split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
    }
}
