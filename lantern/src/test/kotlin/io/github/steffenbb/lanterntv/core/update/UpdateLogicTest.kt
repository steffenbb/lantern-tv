package io.github.steffenbb.lanterntv.core.update

import io.github.steffenbb.lanterntv.api.model.AppRelease
import java.io.File
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdateLogicTest {
    private fun release(code: Int, sha: String = "0".repeat(64), size: Long = 0) =
        AppRelease(versionCode = code, versionName = "1.$code", sha256 = sha, size = size, url = "/v1/app/phone/$code/arm64-v8a.apk")

    @Test
    fun newerIsStrictlyAHigherVersionCode() {
        assertTrue(UpdateLogic.isNewer(release(2042), 2))
        assertTrue(UpdateLogic.isNewer(release(2044), 2042))
        assertFalse(UpdateLogic.isNewer(release(2042), 2042))
        assertFalse(UpdateLogic.isNewer(release(2040), 2042))
        // Long version codes on the device side compare as numbers.
        assertFalse(UpdateLogic.isNewer(release(2042), 5_000_000_000L))
    }

    @Test
    fun abiIsTheDevicePrimaryOneWhenCiBuildsIt() {
        assertEquals("arm64-v8a", UpdateLogic.chooseAbi(listOf("arm64-v8a", "armeabi-v7a", "armeabi")))
        // A 64-bit TV with a 32-bit userspace lists the 32-bit ABI first.
        assertEquals("armeabi-v7a", UpdateLogic.chooseAbi(listOf("armeabi-v7a", "armeabi")))
        assertEquals("x86_64", UpdateLogic.chooseAbi(listOf("x86_64", "arm64-v8a")))
        assertEquals("universal", UpdateLogic.chooseAbi(listOf("x86")))
        assertEquals("universal", UpdateLogic.chooseAbi(emptyList()))
        assertEquals("arm64-v8a", UpdateLogic.chooseAbi(listOf(" ARM64-V8A ")))
    }

    @Test
    fun platformComesFromTheLeanbackRequirement() {
        assertEquals("tv", UpdateLogic.platformOf(listOf("android.software.leanback")))
        assertEquals("phone", UpdateLogic.platformOf(listOf("android.hardware.touchscreen")))
        assertEquals("phone", UpdateLogic.platformOf(emptyList()))
    }

    @Test
    fun snoozeHoldsUntilItsTime() {
        val now = 1_000_000L
        assertTrue(UpdateLogic.snoozed(now + UpdateLogic.SNOOZE_MS, now))
        assertFalse(UpdateLogic.snoozed(now, now))
        assertFalse(UpdateLogic.snoozed(0, now))
        assertTrue(UpdateLogic.dueForCheck(0, now))
        assertFalse(UpdateLogic.dueForCheck(now + 1, now))
    }

    @Test
    fun checksumMustMatchExactly() {
        val file = File.createTempFile("apk", ".apk").apply { deleteOnExit() }
        val bytes = ByteArray(100_000) { (it % 253).toByte() }
        file.writeBytes(bytes)
        val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        assertTrue(UpdateLogic.verify(file, release(1, sha, bytes.size.toLong())))
        assertTrue(UpdateLogic.verify(file, release(1, sha.uppercase(), 0)))
        assertFalse(UpdateLogic.verify(file, release(1, sha, bytes.size + 1L)))
        assertFalse(UpdateLogic.verify(file, release(1, sha.replaceRange(0, 1, if (sha[0] == 'a') "b" else "a"), bytes.size.toLong())))
        assertFalse(UpdateLogic.verify(file, release(1, "", bytes.size.toLong())))
        assertFalse(UpdateLogic.verify(File(file.path + ".missing"), release(1, sha)))
    }

    @Test
    fun progressIsAFractionWhenTheSizeIsKnown() {
        assertEquals(0.5f, UpdateLogic.progress(50, 100))
        assertEquals(1f, UpdateLogic.progress(150, 100))
        assertNull(UpdateLogic.progress(50, -1))
    }

    @Test
    fun notesAndSizeAreShownTidily() {
        assertEquals(listOf("Hurtigere TV", "Ret fejl i søgning"), UpdateLogic.noteLines("- Hurtigere TV\n\n* Ret fejl i søgning\n", 12))
        assertEquals(2, UpdateLogic.noteLines("a\nb\nc", 2).size)
        assertEquals("58", UpdateLogic.megabytes(58L * 1024 * 1024 + 100))
        assertEquals("1", UpdateLogic.megabytes(10))
    }
}
