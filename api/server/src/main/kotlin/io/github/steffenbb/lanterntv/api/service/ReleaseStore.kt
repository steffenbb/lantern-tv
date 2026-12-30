package io.github.steffenbb.lanterntv.api.service

import io.github.steffenbb.lanterntv.api.ApiJson
import io.github.steffenbb.lanterntv.api.auth.ApiProblem
import io.github.steffenbb.lanterntv.api.model.AppRelease
import org.slf4j.LoggerFactory
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.InputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteIfExists
import kotlin.io.path.exists
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.writeText

/**
 * The Lantern app builds the in-app updater offers, on the service's disk
 * (`/data/releases` on a persistent volume):
 * `{platform}/{abi}/{versionCode}.apk` with `{versionCode}.json` beside it.
 *
 * Keeps two builds per platform and ABI at most: the newest, and the newest
 * one a device reported as started fine ([markGood]); every other build is
 * deleted after each upload and each [markGood]. One change at a time.
 */
class ReleaseStore(private val root: Path, private val now: () -> Instant = Instant::now) {
    private val log = LoggerFactory.getLogger(ReleaseStore::class.java)
    private val lock = Any()
    private val lastSweepMs = AtomicLong(0L)

    init {
        synchronized(lock) { purgeTempFiles(maxAge = null) }
    }

    /** An APK received and hashed, not yet published: [publish] or [discard] it. */
    class Incoming internal constructor(internal val file: Path, val sha256: String, val size: Long)

    /** Streaming writer directly to `.incoming/{uuid}.part`, enforcing [MAX_APK_BYTES] and zip header check. */
    inner class IncomingWriter internal constructor(private val temp: Path) : Closeable {
        private val out = BufferedOutputStream(Files.newOutputStream(temp), 64 * 1024)
        private val digest = MessageDigest.getInstance("SHA-256")
        private var size = 0L
        private var head = ByteArray(0)
        private var closed = false

        fun write(buffer: ByteArray, offset: Int, length: Int) {
            if (length <= 0) return
            if (size + length.toLong() > MAX_APK_BYTES) {
                abort()
                throw ApiProblem(413, "too_large")
            }
            if (head.size < 4) {
                val take = minOf(length, 4 - head.size)
                head += buffer.copyOfRange(offset, offset + take)
            }
            size += length.toLong()
            digest.update(buffer, offset, length)
            out.write(buffer, offset, length)
        }

        fun finish(): Incoming {
            if (!closed) {
                closed = true
                out.close()
            }
            if (size == 0L || !head.contentEquals(ZIP_MAGIC)) {
                temp.deleteIfExists()
                throw ApiProblem(400, "bad_apk")
            }
            return Incoming(temp, digest.digest().joinToString("") { "%02x".format(it) }, size)
        }

        fun abort() {
            if (!closed) {
                closed = true
                runCatching { out.close() }
            }
            runCatching { temp.deleteIfExists() }
        }

        override fun close() = abort()
    }

    /** Opens a temp file in `.incoming/` for streaming an APK upload directly to disk. */
    fun openIncoming(): IncomingWriter {
        maybeSweepStaleTempFiles()
        val temp = root.resolve(".incoming").createDirectories().resolve("${UUID.randomUUID()}.part")
        return try {
            IncomingWriter(temp)
        } catch (e: Throwable) {
            runCatching { temp.deleteIfExists() }
            throw e
        }
    }

    /** Copies [apk] (at most [MAX_APK_BYTES], and it must be a zip) to a file of its own while hashing it. */
    fun receive(apk: InputStream): Incoming {
        val writer = openIncoming()
        return try {
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = apk.read(buffer)
                if (read < 0) break
                writer.write(buffer, 0, read)
            }
            writer.finish()
        } catch (e: Throwable) {
            writer.abort()
            throw e
        }
    }

    fun discard(incoming: Incoming) {
        runCatching { incoming.file.deleteIfExists() }
    }

    /**
     * Makes [incoming] the build [versionCode] of [platform]/[abi] (an upload
     * of the same build again replaces it, and it is no longer counted good)
     * and drops the builds [retained] does not keep.
     */
    fun publish(
        incoming: Incoming,
        platform: String,
        abi: String,
        versionCode: Int,
        versionName: String,
        notes: String,
        commit: String? = null,
    ): AppRelease {
        val release = AppRelease(
            versionCode = versionCode,
            versionName = versionName,
            notes = notes,
            sha256 = incoming.sha256,
            size = incoming.size,
            url = downloadPath(platform, versionCode, abi),
            platform = platform,
            abi = abi,
            publishedAt = now().toString(),
            commit = commit,
        )
        try {
            synchronized(lock) {
                val dir = dir(platform, abi).createDirectories()
                moveAtomic(incoming.file, dir.resolve("$versionCode.apk"))
                writeJsonAtomic(dir.resolve("$versionCode.json"), release)
                prune(dir)
            }
        } finally {
            discard(incoming)
        }
        maybeSweepStaleTempFiles()
        log.info("Release {} {} {} ({}) stored, {} bytes", platform, abi, versionCode, versionName, incoming.size)
        return release
    }

    private fun moveAtomic(from: Path, to: Path) {
        try {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun writeJsonAtomic(target: Path, release: AppRelease) {
        val tmp = target.resolveSibling("${target.fileName}.tmp")
        try {
            tmp.writeText(ApiJson.encodeToString(AppRelease.serializer(), release))
            moveAtomic(tmp, target)
        } finally {
            runCatching { tmp.deleteIfExists() }
        }
    }

    fun save(platform: String, abi: String, versionCode: Int, versionName: String, notes: String, apk: InputStream, commit: String? = null): AppRelease =
        publish(receive(apk), platform, abi, versionCode, versionName, notes, commit)

    /**
     * A device of [platform] runs build [versionCode] and drew its first page:
     * that build is good, for every ABI it was built for (they come from the
     * same source). False when no such build is here (a local build, or one
     * already deleted); nothing changes then. Marking a good build again
     * changes nothing.
     */
    fun markGood(platform: String, versionCode: Int): Boolean {
        require(platform in AppRelease.PLATFORMS)
        var known = false
        synchronized(lock) {
            for (abi in AppRelease.ABIS) {
                val dir = dir(platform, abi)
                val release = read(dir, versionCode) ?: continue
                known = true
                if (!release.good) {
                    writeJsonAtomic(dir.resolve("$versionCode.json"), release.copy(good = true))
                    log.info("Release {} {} {} reported good", platform, abi, versionCode)
                }
                prune(dir)
            }
        }
        return known
    }

    /** Every build held, newest first per platform and ABI. */
    fun all(): List<AppRelease> = synchronized(lock) {
        AppRelease.PLATFORMS.sorted().flatMap { platform -> AppRelease.ABIS.sorted().flatMap { abi -> releasesLocked(platform, abi) } }
    }

    /** The newest build of [platform] for [abi]: that ABI's own or the universal one, whichever is newer (the ABI's own on a tie). */
    fun latest(platform: String, abi: String): AppRelease? = synchronized(lock) {
        val own = releasesLocked(platform, abi).firstOrNull()
        if (abi == AppRelease.UNIVERSAL) return@synchronized own
        val universal = releasesLocked(platform, AppRelease.UNIVERSAL).firstOrNull()
        listOfNotNull(own, universal).maxByOrNull { it.versionCode }
    }

    /** The APK of a build, or null when it is not (or no longer) here. */
    fun apk(platform: String, versionCode: Int, abi: String): Path? = synchronized(lock) {
        dir(platform, abi).resolve("$versionCode.apk").takeIf { it.isRegularFile() }
    }

    /** The builds of [platform]/[abi], newest first. */
    fun releases(platform: String, abi: String): List<AppRelease> = synchronized(lock) {
        releasesLocked(platform, abi)
    }

    private fun releasesLocked(platform: String, abi: String): List<AppRelease> {
        val dir = dir(platform, abi)
        if (!dir.exists()) return emptyList()
        return dir.listDirectoryEntries("*.json")
            .mapNotNull { file -> file.name.removeSuffix(".json").toIntOrNull()?.let { read(dir, it) } }
            .sortedByDescending { it.versionCode }
    }

    private fun read(dir: Path, versionCode: Int): AppRelease? {
        val json = dir.resolve("$versionCode.json")
        if (!json.isRegularFile() || !dir.resolve("$versionCode.apk").isRegularFile()) return null
        return runCatching { ApiJson.decodeFromString(AppRelease.serializer(), json.readText()) }.getOrNull()
            ?.takeIf { it.versionCode == versionCode }
    }

    /** Deletes every build of [dir] but the newest and the newest good one (and stale temp files). */
    private fun prune(dir: Path) {
        val cutoff = now().minus(STALE_TEMP_AGE)
        val entries = dir.listDirectoryEntries()
        entries.filter { it.name.endsWith(".json.tmp") }.forEach { tmp ->
            runCatching {
                if (Files.getLastModifiedTime(tmp).toInstant().isBefore(cutoff)) tmp.deleteIfExists()
            }
        }
        val held = entries.mapNotNull { file ->
            file.name.substringBeforeLast('.').toIntOrNull()?.takeIf { file.name.endsWith(".apk") || file.name.endsWith(".json") }
        }.toSet()
        val builds = held.mapNotNull { read(dir, it) }
        val kept = retained(builds)
        (held - kept).forEach { code ->
            dir.resolve("$code.apk").deleteIfExists()
            dir.resolve("$code.json").deleteIfExists()
            log.info("Release {} {} {} removed", dir.parent.name, dir.name, code)
        }
    }

    private fun maybeSweepStaleTempFiles() {
        val nowMs = now().toEpochMilli()
        val prev = lastSweepMs.get()
        if (nowMs - prev < SWEEP_INTERVAL_MS) return
        if (!lastSweepMs.compareAndSet(prev, nowMs)) return
        synchronized(lock) { purgeTempFiles(STALE_TEMP_AGE) }
    }

    private fun purgeTempFiles(maxAge: Duration?) {
        val cutoff = maxAge?.let { now().minus(it) }
        val incomingDir = root.resolve(".incoming")
        if (Files.isDirectory(incomingDir)) {
            runCatching {
                incomingDir.listDirectoryEntries("*.part").forEach { file ->
                    if (cutoff == null || runCatching { Files.getLastModifiedTime(file).toInstant().isBefore(cutoff) }.getOrDefault(false)) {
                        runCatching { file.deleteIfExists() }
                        log.info("Purged stale release temp file {}", file.name)
                    }
                }
            }
        }
        for (platform in AppRelease.PLATFORMS) {
            for (abi in AppRelease.ABIS) {
                val abiDir = dir(platform, abi)
                if (!Files.isDirectory(abiDir)) continue
                runCatching {
                    abiDir.listDirectoryEntries("*.json.tmp").forEach { file ->
                        if (cutoff == null || runCatching { Files.getLastModifiedTime(file).toInstant().isBefore(cutoff) }.getOrDefault(false)) {
                            runCatching { file.deleteIfExists() }
                            log.info("Purged stale release metadata temp file {}", file.name)
                        }
                    }
                }
            }
        }
    }

    private fun dir(platform: String, abi: String): Path {
        require(platform in AppRelease.PLATFORMS && abi in AppRelease.ABIS)
        return root.resolve(platform).resolve(abi)
    }

    companion object {
        /** A universal debug build is about 140 MB; a release build far less (200 MB keeps worst-case disk usage bounded). */
        const val MAX_APK_BYTES = 200L * 1024 * 1024
        private val STALE_TEMP_AGE: Duration = Duration.ofHours(1)
        private const val SWEEP_INTERVAL_MS = 30L * 60_000L
        private val ZIP_MAGIC = byteArrayOf(0x50, 0x4B, 0x03, 0x04)

        fun downloadPath(platform: String, versionCode: Int, abi: String) = "/v1/app/$platform/$versionCode/$abi.apk"

        /** The version codes of [builds] (one platform and ABI) that stay: the newest and the newest good one. */
        fun retained(builds: Collection<AppRelease>): Set<Int> = setOfNotNull(
            builds.maxOfOrNull { it.versionCode },
            builds.filter { it.good }.maxOfOrNull { it.versionCode },
        )
    }
}

