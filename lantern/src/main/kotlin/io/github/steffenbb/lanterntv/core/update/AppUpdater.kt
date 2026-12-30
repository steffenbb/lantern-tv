package io.github.steffenbb.lanterntv.core.update

import io.github.steffenbb.lanterntv.api.model.AppRelease
import io.github.steffenbb.lanterntv.core.data.KeyValueStore
import io.github.steffenbb.lanterntv.core.log.HygLog
import io.github.steffenbb.lanterntv.core.net.LanternResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** What the updater is doing; anything but [Idle] is shown (phone dialog, TV dialog). */
sealed interface UpdateState {
    data object Idle : UpdateState

    /** "Søg efter opdatering" was chosen and the answer is on its way. */
    data object Checking : UpdateState

    /** A check that was asked for found nothing newer. */
    data object UpToDate : UpdateState

    /** "Ny version (x.y) klar". */
    data class Available(val release: AppRelease) : UpdateState

    /** [progress] 0..1, or null while the size is unknown. */
    data class Downloading(val release: AppRelease, val progress: Float?) : UpdateState

    /** Android must first allow this app to install apps: Settings, then back here. */
    data class NeedsPermission(val release: AppRelease) : UpdateState

    /** Handed to Android's installer; it asks the person to confirm. */
    data class Installing(val release: AppRelease) : UpdateState

    data class Failed(val release: AppRelease?, val reason: UpdateFailure) : UpdateState
}

enum class UpdateFailure {
    /** lantern-tv-api could not be reached, or the download broke off. */
    NETWORK,

    /** The download is not the build the server described (SHA-256 or size). */
    CHECKSUM,

    /** Android refused or failed the install. */
    INSTALL,
}

/** The installed app, as the updater needs it. */
data class InstalledApp(
    /** "phone" or "tv". */
    val platform: String,
    /** The APK to ask for ([UpdateLogic.chooseAbi]). */
    val abi: String,
    val versionCode: Long,
    val versionName: String,
    /** Where downloads go (the app's cache). */
    val downloadDir: File,
)

/** Where builds come from: lantern-tv-api in the app ([ApiUpdateSource]), a fake in tests. */
interface UpdateSource {
    suspend fun latest(platform: String, abi: String, current: Long): LanternResult<AppRelease?>

    suspend fun download(release: AppRelease, target: File, onProgress: (Long, Long) -> Unit): LanternResult<Long>

    /** Tells lantern-tv-api this build started fine (`POST /v1/app/started`), so it is kept as a good build. */
    suspend fun reportStarted(platform: String, abi: String, versionCode: Long): LanternResult<Unit>
}

/** Android's installer ([PackageInstallerApkInstaller] in the app). */
interface ApkInstaller {
    /** True when Android lets this app install apps ("Installer ukendte apps"). */
    fun canInstall(): Boolean

    /** Starts the install; the outcome comes back through [AppUpdater.onInstallResult]. */
    suspend fun install(apk: File, release: AppRelease)
}

/**
 * The in-app updater for the sideloaded apps (docs/lantern/releases.md).
 * Asks lantern-tv-api for a newer build when the app starts, every
 * [UpdateLogic.CHECK_INTERVAL_MS] while it runs, and on resume when that is
 * due; offers it unless "Senere" snoozed offers; downloads it to the cache,
 * checks its SHA-256, and hands it to Android's installer, after the
 * "install unknown apps" permission when Android wants it.
 */
class AppUpdater(
    private val source: UpdateSource,
    private val installer: ApkInstaller,
    private val store: KeyValueStore,
    private val app: InstalledApp,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
    private val io: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.IO,
) {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    /** The installed version, for "Søg efter opdatering"'s hint. */
    val installedVersion: String get() = app.versionName

    private val checking = Mutex()
    private var started = false
    private var startedReported = false
    private var startedReporting = false
    private var work: Job? = null

    /** Starts the checks: now if due, then every 12 hours while the app runs. Safe to call again. */
    fun start() {
        synchronized(this) {
            if (started) return
            started = true
        }
        scope.launch {
            withContext(io) { cleanDownloads() }
            while (isActive) {
                if (UpdateLogic.dueForCheck(nextAutoCheckAt(), clock())) check(manual = false)
                delay((nextAutoCheckAt() - clock()).coerceIn(MIN_WAIT_MS, UpdateLogic.CHECK_INTERVAL_MS))
            }
        }
    }

    /**
     * Hjem loaded: this build works. Tells lantern-tv-api once per installed
     * versionCode (remembered across launches); a failed report is retried on
     * a later [onHomeLoaded] call. Safe to call on every load.
     */
    fun onHomeLoaded() {
        synchronized(this) {
            if (startedReported || startedReporting) return
            if (store.getString(STARTED_REPORTED)?.toLongOrNull() == app.versionCode) {
                startedReported = true
                return
            }
            startedReporting = true
        }
        scope.launch {
            try {
                when (val result = source.reportStarted(app.platform, app.abi, app.versionCode)) {
                    is LanternResult.Ok -> {
                        store.putString(STARTED_REPORTED, app.versionCode.toString())
                        synchronized(this@AppUpdater) { startedReported = true }
                    }
                    is LanternResult.Err -> HygLog.w(TAG, "Start report failed: ${result.failure}")
                }
            } finally {
                synchronized(this@AppUpdater) { startedReporting = false }
            }
        }
    }

    /** The app came to the front: carry on after Settings, or check when that is due. */
    fun onResume() {
        val now = _state.value
        if (now is UpdateState.NeedsPermission) {
            if (installer.canInstall()) update()
            return
        }
        if (now == UpdateState.Idle && UpdateLogic.dueForCheck(nextAutoCheckAt(), clock())) {
            scope.launch { check(manual = false) }
        }
    }

    /** "Søg efter opdatering": asks now, past any snooze, and always answers. */
    fun checkNow() {
        if (_state.value.busy) return
        _state.value = UpdateState.Checking
        scope.launch { check(manual = true) }
    }

    /** "Opdater" (or "Prøv igen"): download, check and install the build on offer. */
    fun update() {
        val release = when (val now = _state.value) {
            is UpdateState.Available -> now.release
            is UpdateState.NeedsPermission -> now.release
            is UpdateState.Failed -> now.release
            else -> null
        } ?: return
        work?.cancel()
        work = scope.launch { download(release) }
    }

    /** "Senere": no offers for 24 hours. Stops a download on its way. */
    fun later() {
        store.putString(SNOOZED_UNTIL, (clock() + UpdateLogic.SNOOZE_MS).toString())
        work?.cancel()
        _state.value = UpdateState.Idle
    }

    /** Closes "Du har den nyeste version" or a failure without snoozing. */
    fun dismiss() {
        if (_state.value is UpdateState.Downloading) work?.cancel()
        _state.value = UpdateState.Idle
    }

    /** Android's installer answered: [aborted] when the person said no. */
    fun onInstallResult(success: Boolean, aborted: Boolean, message: String?) {
        val release = (_state.value as? UpdateState.Installing)?.release
        _state.value = when {
            success -> UpdateState.Idle
            aborted && release != null -> UpdateState.Available(release)
            else -> UpdateState.Failed(release, UpdateFailure.INSTALL)
        }
        if (!success) HygLog.w(TAG, "Install ended: aborted=$aborted ${message.orEmpty()}")
    }

    private suspend fun check(manual: Boolean) {
        checking.withLock {
            // An automatic check that start and resume both asked for runs once; a snooze holds it back.
            if (!manual && !UpdateLogic.dueForCheck(nextAutoCheckAt(), clock())) return
            when (val result = source.latest(app.platform, app.abi, app.versionCode)) {
                is LanternResult.Ok -> {
                    store.putString(NEXT_CHECK_AT, (clock() + UpdateLogic.CHECK_INTERVAL_MS).toString())
                    val release = result.value?.takeIf { UpdateLogic.isNewer(it, app.versionCode) }
                    val now = _state.value
                    when {
                        release != null && (manual || now.replaceable) -> {
                            if (manual) store.putString(SNOOZED_UNTIL, null)
                            _state.value = UpdateState.Available(release)
                        }
                        manual && now == UpdateState.Checking -> _state.value = UpdateState.UpToDate
                    }
                }
                is LanternResult.Err -> {
                    if (!manual) {
                        store.putString(NEXT_CHECK_AT, (clock() + UpdateLogic.RETRY_AFTER_FAILURE_MS).toString())
                    }
                    HygLog.w(TAG, "Update check failed: ${result.failure}")
                    if (manual && _state.value == UpdateState.Checking) _state.value = UpdateState.Failed(null, UpdateFailure.NETWORK)
                }
            }
        }
    }

    private suspend fun download(release: AppRelease) {
        val safeAbi = release.abi.ifEmpty { app.abi }.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val target = File(app.downloadDir, "lantern-${app.platform}-${release.versionCode}-$safeAbi.apk")
        check(target.canonicalFile.parentFile == app.downloadDir.canonicalFile) { "Unsafe update path" }
        try {
            val ready = withContext(io) { UpdateLogic.verify(target, release) }
            if (!ready) {
                _state.value = UpdateState.Downloading(release, 0f)
                withContext(io) { cleanDownloads(keep = null) }
                val result = withContext(io) {
                    var shown = -1
                    source.download(release, target) { done, total ->
                        // A step a percent: the dialog need not redraw for every 64 KB.
                        val progress = UpdateLogic.progress(done, total)
                        val step = progress?.let { (it * 100).toInt() } ?: -1
                        if (step != shown || progress == null) {
                            shown = step
                            _state.value = UpdateState.Downloading(release, progress)
                        }
                    }
                }
                if (result is LanternResult.Err) {
                    target.delete()
                    _state.value = UpdateState.Failed(release, UpdateFailure.NETWORK)
                    return
                }
                if (!withContext(io) { UpdateLogic.verify(target, release) }) {
                    target.delete()
                    _state.value = UpdateState.Failed(release, UpdateFailure.CHECKSUM)
                    return
                }
            }
            if (!installer.canInstall()) {
                _state.value = UpdateState.NeedsPermission(release)
                return
            }
            _state.value = UpdateState.Installing(release)
            installer.install(target, release)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            HygLog.w(TAG, "Update failed", e)
            _state.value = UpdateState.Failed(release, if (_state.value is UpdateState.Installing) UpdateFailure.INSTALL else UpdateFailure.NETWORK)
        }
    }

    /** Drops downloaded builds that are installed already (or, with [keep] null, every one). */
    private fun cleanDownloads(keep: Long? = app.versionCode) {
        app.downloadDir.listFiles()?.forEach { file ->
            val code = file.name.split('-').getOrNull(2)?.toLongOrNull()
            if (keep == null || code == null || code <= keep) file.delete()
        }
    }

    private fun nextAutoCheckAt(): Long =
        maxOf(store.getString(NEXT_CHECK_AT)?.toLongOrNull() ?: 0L, snoozedUntil())

    private fun snoozedUntil(): Long = store.getString(SNOOZED_UNTIL)?.toLongOrNull() ?: 0L

    private val UpdateState.busy: Boolean
        get() = this is UpdateState.Checking || this is UpdateState.Downloading || this is UpdateState.Installing

    /** An automatic check may put its offer over these. */
    private val UpdateState.replaceable: Boolean
        get() = this == UpdateState.Idle || this == UpdateState.UpToDate || this is UpdateState.Available

    companion object {
        private const val TAG = "LanternUpdate"
        private const val MIN_WAIT_MS = 60_000L
        const val NEXT_CHECK_AT = "update_next_check_at"
        const val SNOOZED_UNTIL = "update_snoozed_until"
        const val STARTED_REPORTED = "update_started_reported"
    }
}
