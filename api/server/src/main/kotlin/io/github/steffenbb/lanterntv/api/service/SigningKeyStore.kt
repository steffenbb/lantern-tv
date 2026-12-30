package io.github.steffenbb.lanterntv.api.service

import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermissions
import java.security.MessageDigest
import java.util.UUID
import kotlin.io.path.deleteIfExists
import kotlin.io.path.isRegularFile
import kotlin.io.path.readBytes

/**
 * Escrow for the apps' signing keystore (docs/lantern/releases.md), so a
 * fresh build session can sign builds without the key passing through a chat:
 * `{root}/keystore.jks`, readable by the service's user only. The bytes are
 * never logged; only their SHA-256 is.
 */
class SigningKeyStore(private val root: Path) {
    private val log = LoggerFactory.getLogger(SigningKeyStore::class.java)
    private val lock = Any()
    private val file: Path get() = root.resolve(FILE_NAME)

    enum class PutResult { STORED, UNCHANGED, REPLACED, CONFLICT }

    /** The keystore, or null when none is held. */
    fun get(): ByteArray? = synchronized(lock) { file.takeIf { it.isRegularFile() }?.readBytes() }

    /** The held keystore's SHA-256 (lower-case hex), or null. */
    fun sha256(): String? = get()?.let(::sha256Of)

    /**
     * Stores [bytes]. The same bytes again change nothing; different bytes
     * replace a held key only with [replace] (else [PutResult.CONFLICT]).
     */
    fun put(bytes: ByteArray, replace: Boolean): PutResult = synchronized(lock) {
        require(bytes.isNotEmpty() && bytes.size <= MAX_BYTES)
        val existing = file.takeIf { it.isRegularFile() }?.readBytes()
        when {
            existing != null && MessageDigest.isEqual(existing, bytes) -> return PutResult.UNCHANGED
            existing != null && !replace -> return PutResult.CONFLICT
        }
        createPrivateDir(root)
        val temp = root.resolve(".${UUID.randomUUID()}.part")
        try {
            createPrivateFile(temp)
            Files.write(temp, bytes)
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } finally {
            temp.deleteIfExists()
        }
        log.info("Signing key {}, SHA-256 {}", if (existing == null) "stored" else "replaced", sha256Of(bytes))
        if (existing == null) PutResult.STORED else PutResult.REPLACED
    }

    private fun createPrivateDir(dir: Path) {
        if (Files.isDirectory(dir)) return
        try {
            Files.createDirectories(dir, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")))
        } catch (_: UnsupportedOperationException) {
            Files.createDirectories(dir)
        }
    }

    private fun createPrivateFile(path: Path) {
        try {
            Files.createFile(path, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))
        } catch (_: UnsupportedOperationException) {
            Files.createFile(path)
        }
    }

    companion object {
        const val FILE_NAME = "keystore.jks"

        /** A keystore with one key is a few KB. */
        const val MAX_BYTES = 64 * 1024

        fun sha256Of(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
