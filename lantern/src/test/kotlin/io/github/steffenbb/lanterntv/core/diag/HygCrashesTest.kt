package io.github.steffenbb.lanterntv.core.diag

import io.github.steffenbb.lanterntv.api.model.CrashReport
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HygCrashesTest {
    @Test
    fun `tokens, keys and query strings never reach a report`() {
        val text = HygCrashes.redact(
            "IOException: GET https://silo.example.com/api/v2/items?token=abc123&limit=5 failed\n" +
                "Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.payload.sig api_key=s3cr3t",
        )
        listOf("abc123", "eyJhbGciOiJIUzI1NiJ9", "s3cr3t", "limit=5").forEach { assertFalse(it in text, it) }
        assertTrue("https://silo.example.com/api/v2/items?…" in text, text)
    }

    @Test
    fun `the whole cause chain is in the trace`() {
        val trace = HygCrashes.stackTrace(IllegalStateException("outer", IllegalArgumentException("inner")))
        assertTrue("IllegalStateException: outer" in trace)
        assertTrue("Caused by: java.lang.IllegalArgumentException: inner" in trace)
    }

    @Test
    fun `at most five crashes wait on the device`() {
        val dir = Files.createTempDirectory("crashes").toFile()
        repeat(8) { n ->
            HygCrashes.write(dir, CrashReport("2026-12-27T13:00:0${n}Z", "tv", "1", 1, 30, "SHIELD", "main", "boom $n"))
            Thread.sleep(2)
        }
        val left = dir.listFiles().orEmpty().sortedBy { it.name }
        assertEquals(5, left.size)
        assertTrue("boom 7" in left.last().readText())
    }
}
