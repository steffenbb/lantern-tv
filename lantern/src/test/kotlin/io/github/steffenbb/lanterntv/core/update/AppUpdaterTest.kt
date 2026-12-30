package io.github.steffenbb.lanterntv.core.update

import io.github.steffenbb.lanterntv.api.model.AppRelease
import io.github.steffenbb.lanterntv.core.data.MemoryStore
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.net.LanternResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AppUpdaterTest {
    private val apkBytes = ByteArray(4096) { (it * 7 % 251).toByte() }
    private val sha = MessageDigest.getInstance("SHA-256").digest(apkBytes).joinToString("") { "%02x".format(it) }
    private val release = AppRelease(
        versionCode = 2042, versionName = "1.42", notes = "Hurtigere TV", sha256 = sha,
        size = apkBytes.size.toLong(), url = "/v1/app/phone/2042/arm64-v8a.apk", platform = "phone", abi = "arm64-v8a",
    )

    private inner class FakeSource : UpdateSource {
        var offer: AppRelease? = release
        var fail = false
        var bytes = apkBytes
        val asked = mutableListOf<Triple<String, String, Long>>()
        var downloads = 0

        override suspend fun latest(platform: String, abi: String, current: Long): LanternResult<AppRelease?> {
            asked += Triple(platform, abi, current)
            if (fail) return LanternResult.Err(ApiFailure.Network(IOException("offline")))
            return LanternResult.Ok(offer?.takeIf { it.versionCode > current })
        }

        override suspend fun download(release: AppRelease, target: File, onProgress: (Long, Long) -> Unit): LanternResult<Long> {
            downloads++
            target.parentFile?.mkdirs()
            target.writeBytes(bytes)
            onProgress(bytes.size.toLong() / 2, bytes.size.toLong())
            onProgress(bytes.size.toLong(), bytes.size.toLong())
            return LanternResult.Ok(bytes.size.toLong())
        }

        val reported = mutableListOf<Triple<String, String, Long>>()
        var reportFails = false

        override suspend fun reportStarted(platform: String, abi: String, versionCode: Long): LanternResult<Unit> {
            reported += Triple(platform, abi, versionCode)
            if (reportFails) return LanternResult.Err(ApiFailure.Network(IOException("offline")))
            return LanternResult.Ok(Unit)
        }
    }

    private class FakeInstaller : ApkInstaller {
        var allowed = true
        val installed = mutableListOf<File>()
        override fun canInstall() = allowed
        override suspend fun install(apk: File, release: AppRelease) {
            installed += apk
        }
    }

    private val source = FakeSource()
    private val installer = FakeInstaller()
    private val store = MemoryStore()
    private val dir: File = Files.createTempDirectory("updates").toFile()

    private fun TestScope.updater(versionCode: Long = 2): AppUpdater {
        val dispatcher = StandardTestDispatcher(testScheduler)
        return AppUpdater(
            source, installer, store,
            InstalledApp("phone", "arm64-v8a", versionCode = versionCode, versionName = "0.0.0", downloadDir = dir),
            scope = backgroundScope,
            clock = { START + testScheduler.currentTime },
            io = dispatcher,
        )
    }

    @Test
    fun startOffersANewerBuildAndChecksAgainEvery12Hours() = runTest {
        val updater = updater()
        // The first screen starts the updater and resumes in the same frame: one request.
        updater.start()
        updater.onResume()
        runCurrent()
        assertEquals(UpdateState.Available(release), updater.state.value)
        assertEquals(listOf(Triple("phone", "arm64-v8a", 2L)), source.asked)
        updater.dismiss()
        advanceTimeBy(UpdateLogic.CHECK_INTERVAL_MS - 60_000)
        assertEquals(1, source.asked.size)
        advanceTimeBy(120_000)
        assertEquals(2, source.asked.size)
        assertIs<UpdateState.Available>(updater.state.value)
    }

    @Test
    fun laterSnoozesOffersFor24Hours() = runTest {
        val updater = updater()
        updater.start()
        runCurrent()
        updater.later()
        assertEquals(UpdateState.Idle, updater.state.value)
        // The 12-hour check comes and goes without an offer (and without asking).
        advanceTimeBy(UpdateLogic.CHECK_INTERVAL_MS + 60_000)
        updater.onResume()
        runCurrent()
        assertEquals(UpdateState.Idle, updater.state.value)
        assertEquals(1, source.asked.size)
        // After a day it is offered again.
        advanceTimeBy(UpdateLogic.SNOOZE_MS - UpdateLogic.CHECK_INTERVAL_MS + 60_000)
        assertEquals(UpdateState.Available(release), updater.state.value)
    }

    @Test
    fun aManualCheckIgnoresTheSnoozeAndAlwaysAnswers() = runTest {
        val updater = updater()
        updater.start()
        runCurrent()
        updater.later()
        updater.checkNow()
        assertEquals(UpdateState.Checking, updater.state.value)
        runCurrent()
        assertEquals(UpdateState.Available(release), updater.state.value)

        source.offer = null
        updater.dismiss()
        updater.checkNow()
        runCurrent()
        assertEquals(UpdateState.UpToDate, updater.state.value)

        source.fail = true
        updater.dismiss()
        updater.checkNow()
        runCurrent()
        assertEquals(UpdateState.Failed(null, UpdateFailure.NETWORK), updater.state.value)
    }

    @Test
    fun aFailedAutomaticCheckIsTriedAgainInAnHourNotAtEveryResume() = runTest {
        source.fail = true
        val updater = updater()
        updater.start()
        runCurrent()
        assertEquals(UpdateState.Idle, updater.state.value)
        updater.onResume()
        runCurrent()
        assertEquals(1, source.asked.size)
        source.fail = false
        advanceTimeBy(UpdateLogic.RETRY_AFTER_FAILURE_MS + 1)
        updater.onResume()
        runCurrent()
        assertIs<UpdateState.Available>(updater.state.value)
    }

    @Test
    fun updateDownloadsVerifiesAndInstalls() = runTest {
        val updater = updater()
        updater.start()
        runCurrent()
        updater.update()
        runCurrent()
        assertEquals(UpdateState.Installing(release), updater.state.value)
        assertEquals(1, installer.installed.size)
        assertTrue(installer.installed.single().readBytes().contentEquals(apkBytes))
        // The person said no: the offer comes back.
        updater.onInstallResult(success = false, aborted = true, message = null)
        assertEquals(UpdateState.Available(release), updater.state.value)
        // Again: the verified download is used, not fetched twice.
        updater.update()
        runCurrent()
        assertEquals(1, source.downloads)
        assertEquals(2, installer.installed.size)
        updater.onInstallResult(success = false, aborted = false, message = "INSTALL_FAILED")
        assertEquals(UpdateState.Failed(release, UpdateFailure.INSTALL), updater.state.value)
    }

    @Test
    fun aDownloadThatDoesNotMatchTheChecksumIsNeverInstalled() = runTest {
        source.bytes = apkBytes.copyOf().also { it[100] = (it[100] + 1).toByte() }
        val updater = updater()
        updater.start()
        runCurrent()
        updater.update()
        runCurrent()
        assertEquals(UpdateState.Failed(release, UpdateFailure.CHECKSUM), updater.state.value)
        assertTrue(installer.installed.isEmpty())
        assertTrue(dir.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun withoutInstallPermissionItWaitsForSettingsAndCarriesOnAfter() = runTest {
        installer.allowed = false
        val updater = updater()
        updater.start()
        runCurrent()
        updater.update()
        runCurrent()
        assertEquals(UpdateState.NeedsPermission(release), updater.state.value)
        // Back from Settings without allowing it: still waiting.
        updater.onResume()
        runCurrent()
        assertEquals(UpdateState.NeedsPermission(release), updater.state.value)
        installer.allowed = true
        updater.onResume()
        runCurrent()
        assertEquals(UpdateState.Installing(release), updater.state.value)
        assertEquals(1, installer.installed.size)
        assertEquals(1, source.downloads)
    }

    @Test
    fun nothingIsOfferedWhenTheAppIsAlreadyThatNew() = runTest {
        source.offer = release.copy(versionCode = 2)
        val updater = updater()
        updater.start()
        runCurrent()
        assertEquals(UpdateState.Idle, updater.state.value)
        assertFalse(store.getString(AppUpdater.NEXT_CHECK_AT).isNullOrEmpty())
    }

    private companion object {
        const val START = 1_800_000_000_000L
    }

    @Test
    fun homeLoadedReportsTheBuildOncePerVersion() = runTest {
        val first = updater(versionCode = 2042)
        first.onHomeLoaded()
        first.onHomeLoaded()
        runCurrent()
        assertEquals(listOf(Triple("phone", "arm64-v8a", 2042L)), source.reported)
        assertEquals("2042", store.getString(AppUpdater.STARTED_REPORTED))

        // The next launch of the same build does not report again.
        val again = updater(versionCode = 2042)
        again.onHomeLoaded()
        runCurrent()
        assertEquals(1, source.reported.size)

        // An updated build reports itself.
        val next = updater(versionCode = 2044)
        next.onHomeLoaded()
        runCurrent()
        assertEquals(Triple("phone", "arm64-v8a", 2044L), source.reported.last())
        assertEquals("2044", store.getString(AppUpdater.STARTED_REPORTED))
    }

    @Test
    fun aFailedStartReportIsTriedAtTheNextLaunch() = runTest {
        source.reportFails = true
        val first = updater(versionCode = 2042)
        first.onHomeLoaded()
        runCurrent()
        first.onHomeLoaded()
        runCurrent()
        // Retried until it succeeds (startedReported is set only on HTTP Ok).
        assertEquals(2, source.reported.size)
        assertEquals(null, store.getString(AppUpdater.STARTED_REPORTED))

        source.reportFails = false
        val second = updater(versionCode = 2042)
        second.onHomeLoaded()
        runCurrent()
        assertEquals(3, source.reported.size)
        assertEquals("2042", store.getString(AppUpdater.STARTED_REPORTED))
    }
}
