package org.siloserver.silo.tv.lantern

import android.app.ActivityManager
import android.app.Application
import android.app.ApplicationExitInfo
import androidx.test.core.app.ApplicationProvider
import io.github.steffenbb.lanterntv.core.diag.HygCrashes
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowActivityManager
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Freezes and native crashes reach the crash reports from Android's exit reasons. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class HygCrashesExitTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val manager = context.getSystemService(ActivityManager::class.java)

    private fun exit(reason: Int, at: Long, description: String, trace: String? = null) {
        val builder = ShadowActivityManager.ApplicationExitInfoBuilder.newBuilder()
            .setReason(reason)
            .setTimestamp(at)
            .setDescription(description)
            .setProcessName(context.packageName)
        if (trace != null) builder.setTraceInputStream(trace.byteInputStream())
        shadowOf(manager).addApplicationExitInfo(builder.build())
    }

    @Test
    fun freezesAndNativeCrashesAfterTheFirstLookAreWrittenOnce() {
        val dir = File(context.filesDir, "crash-test").apply { deleteRecursively() }
        exit(ApplicationExitInfo.REASON_ANR, 1_000, "old freeze", "old")
        // The first look only remembers where things stand
        HygCrashes.collectExits(context, dir)
        assertTrue(dir.listFiles().isNullOrEmpty())
        exit(ApplicationExitInfo.REASON_ANR, 2_000, "Input dispatching timed out", "\"main\" prio=5\n  at io.github.steffenbb.lanterntv.Foo.bar(Foo.kt:1)")
        exit(ApplicationExitInfo.REASON_CRASH_NATIVE, 3_000, "signal 11")
        exit(ApplicationExitInfo.REASON_USER_REQUESTED, 4_000, "force stop")
        HygCrashes.collectExits(context, dir)
        val written = dir.listFiles().orEmpty().map { it.readText() }
        assertEquals(2, written.size, written.toString())
        assertTrue(written.any { "ANR" in it && "Foo.kt:1" in it && "Input dispatching timed out" in it })
        assertTrue(written.any { "Native crash" in it && "signal 11" in it })
        // Not again
        HygCrashes.collectExits(context, dir)
        assertEquals(2, dir.listFiles().orEmpty().size)
    }
}
