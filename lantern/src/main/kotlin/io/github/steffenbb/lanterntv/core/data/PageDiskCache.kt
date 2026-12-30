package io.github.steffenbb.lanterntv.core.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import io.github.steffenbb.lanterntv.core.log.HygLog
import java.io.File
import java.security.MessageDigest

/** A page as last fetched: the answer's text and ETag, and when it was current. */
data class CachedPage(
    val etag: String? = null,
    val fetchedAtMs: Long,
    val json: String,
)

/** The small sidecar beside a kept page: its ETag and when it was current. */
@Serializable
internal data class PageMeta(
    val etag: String? = null,
    val fetchedAtMs: Long,
)

/** The format before the sidecar: the page's JSON as an escaped string inside one object. */
@Serializable
internal data class LegacyCachedPage(
    val etag: String? = null,
    val fetchedAtMs: Long,
    val json: String,
)

/**
 * Pages on disk (`filesDir/lantern/pages/`), one per profile + page +
 * language, so a cold start draws the last home screen at once. File names
 * are hashes: no profile ids on disk.
 *
 * Each page is kept as the server's JSON as it came (`<hash>.page`), with a
 * small sidecar (`<hash>.meta`: ETag, when it was current), so reading it
 * back parses the page once rather than unescaping it from a string first.
 * The sidecar is written last and removed first: a page without one is not
 * read. Files of the older one-file format (`<hash>.json`) are read once and
 * moved over.
 */
class PageDiskCache(
    private val dir: File,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun read(key: String): CachedPage? = withContext(io) {
        val name = nameFor(key)
        val page = File(dir, "$name.page")
        val meta = File(dir, "$name.meta")
        if (page.isFile && meta.isFile) {
            return@withContext runCatching {
                val m = json.decodeFromString(PageMeta.serializer(), meta.readText())
                CachedPage(m.etag, m.fetchedAtMs, page.readText())
            }.onFailure {
                HygLog.w(TAG, "Dropping an unreadable cached page", it)
                meta.delete()
                page.delete()
            }.getOrNull()
        }
        readLegacy(name)
    }

    /** A page in the older format, moved over to the new one. */
    private fun readLegacy(name: String): CachedPage? {
        val old = File(dir, "$name.json")
        if (!old.isFile) return null
        val found = runCatching { json.decodeFromString(LegacyCachedPage.serializer(), old.readText()) }
            .onFailure { HygLog.w(TAG, "Dropping an unreadable cached page", it) }
            .getOrNull()
        if (found != null) writeFiles(name, CachedPage(found.etag, found.fetchedAtMs, found.json))
        old.delete()
        return found?.let { CachedPage(it.etag, it.fetchedAtMs, it.json) }
    }

    /** Forgets the page kept for [key] (the server no longer answers for it). */
    suspend fun delete(key: String) = withContext(io) {
        val name = nameFor(key)
        File(dir, "$name.meta").delete()
        File(dir, "$name.page").delete()
        File(dir, "$name.json").delete()
        Unit
    }

    suspend fun write(key: String, page: CachedPage) = withContext(io) {
        writeFiles(nameFor(key), page)
    }

    /** The kept page is still current (a 304): only its sidecar is written again. */
    suspend fun touch(key: String, etag: String?, fetchedAtMs: Long) = withContext(io) {
        val name = nameFor(key)
        if (!File(dir, "$name.page").isFile) return@withContext
        runCatching { replace(File(dir, "$name.meta"), json.encodeToString(PageMeta.serializer(), PageMeta(etag, fetchedAtMs))) }
            .onFailure { HygLog.w(TAG, "Could not keep a page on disk", it) }
        Unit
    }

    private fun writeFiles(name: String, page: CachedPage) {
        runCatching {
            dir.mkdirs()
            val meta = File(dir, "$name.meta")
            // Without its sidecar a page is not read: no old ETag over a new page if this stops half way.
            meta.delete()
            replace(File(dir, "$name.page"), page.json)
            replace(meta, json.encodeToString(PageMeta.serializer(), PageMeta(page.etag, page.fetchedAtMs)))
        }.onFailure { HygLog.w(TAG, "Could not keep a page on disk", it) }
    }

    private fun replace(file: File, text: String) {
        val tmp = File(dir, "${file.name}.${java.util.UUID.randomUUID()}.tmp")
        try {
            tmp.writeText(text)
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
        } finally {
            if (tmp.exists()) tmp.delete()
        }
    }

    suspend fun clear() = withContext(io) {
        dir.listFiles()?.forEach { it.delete() }
        Unit
    }

    private fun nameFor(key: String): String = sha256(key).take(40)

    companion object {
        private const val TAG = "LanternPages"

        fun sha256(text: String): String =
            MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
