package io.github.steffenbb.lanterntv.core.update

import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.FeatureInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import io.github.steffenbb.lanterntv.api.model.AppRelease
import io.github.steffenbb.lanterntv.core.log.HygLog
import io.github.steffenbb.lanterntv.core.net.LanternApi
import io.github.steffenbb.lanterntv.core.net.LanternResult
import io.github.steffenbb.lanterntv.core.net.map
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.core.context.GlobalContext
import java.io.File

/** Builds come from lantern-tv-api, signed in like every other call. */
class ApiUpdateSource(private val api: LanternApi) : UpdateSource {
    override suspend fun latest(platform: String, abi: String, current: Long): LanternResult<AppRelease?> =
        api.latestRelease(platform, abi, current)

    override suspend fun download(release: AppRelease, target: File, onProgress: (Long, Long) -> Unit): LanternResult<Long> =
        api.downloadRelease(release.url, target, onProgress)

    override suspend fun reportStarted(platform: String, abi: String, versionCode: Long): LanternResult<Unit> {
        // Local builds (2/3) and anything past Int are no build the server holds.
        val code = versionCode.takeIf { it in 1..Int.MAX_VALUE.toLong() }?.toInt() ?: return LanternResult.Ok(Unit)
        return api.reportStarted(platform, abi, code).map { }
    }
}

/** The running app as the updater sees it. */
object InstalledApps {
    @Suppress("DEPRECATION")
    fun from(context: Context): InstalledApp {
        val pm = context.packageManager
        val info: PackageInfo = pm.getPackageInfo(context.packageName, PackageManager.GET_CONFIGURATIONS)
        val required = info.reqFeatures.orEmpty()
            .filter { it.name != null && (it.flags and FeatureInfo.FLAG_REQUIRED) != 0 }
            .map { it.name }
        val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
        return InstalledApp(
            platform = UpdateLogic.platformOf(required),
            abi = UpdateLogic.chooseAbi(Build.SUPPORTED_ABIS.toList()),
            versionCode = code,
            versionName = info.versionName.orEmpty(),
            downloadDir = File(context.cacheDir, "lantern-updates"),
        )
    }
}

/**
 * Installs through a [PackageInstaller] session: Android shows its own
 * "Vil du opdatere denne app?" and answers [UpdateInstallReceiver].
 */
class PackageInstallerApkInstaller(private val context: Context) : ApkInstaller {
    override fun canInstall(): Boolean =
        Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    override suspend fun install(apk: File, release: AppRelease) = withContext(Dispatchers.IO) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
            // Once this app installed itself, Android 12+ may update it without asking again.
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                session.openWrite("lantern.apk", 0, apk.length()).use { out ->
                    apk.inputStream().use { it.copyTo(out, 64 * 1024) }
                    session.fsync(out)
                }
                val intent = Intent(context, UpdateInstallReceiver::class.java).setPackage(context.packageName)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                val pending = PendingIntent.getBroadcast(context, id, intent, flags)
                session.commit(pending.intentSender)
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            throw e
        }
    }
}

/** Android's installer reports here: ask the person to confirm, or tell the updater how it ended. */
class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val updater = runCatching { GlobalContext.getOrNull()?.getOrNull<AppUpdater>() }.getOrNull()
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = (if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                })
                if (confirm == null) {
                    updater?.onInstallResult(success = false, aborted = false, message = "no confirm intent")
                    return
                }
                val activityIntent = confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val options = if (Build.VERSION.SDK_INT >= 34) {
                    android.app.ActivityOptions.makeBasic().apply {
                        if (Build.VERSION.SDK_INT >= 36) {
                            setPendingIntentBackgroundActivityStartMode(
                                android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE,
                            )
                        } else {
                            @Suppress("DEPRECATION")
                            setPendingIntentBackgroundActivityStartMode(
                                android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
                            )
                        }
                    }.toBundle()
                } else {
                    null
                }
                val started = runCatching {
                    if (options != null) context.startActivity(activityIntent, options)
                    else context.startActivity(activityIntent)
                }.onFailure { e ->
                    HygLog.w("LanternUpdate", "Direct install confirmation blocked; falling back to notification", e)
                }.isSuccess
                if (!started && !postInstallNotification(context, activityIntent)) {
                    updater?.onInstallResult(success = false, aborted = false, message = "bal_blocked")
                }
            }
            PackageInstaller.STATUS_SUCCESS -> updater?.onInstallResult(success = true, aborted = false, message = null)
            else -> updater?.onInstallResult(
                success = false,
                aborted = status == PackageInstaller.STATUS_FAILURE_ABORTED,
                message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE),
            )
        }
    }

    private fun postInstallNotification(context: Context, confirmIntent: Intent): Boolean = runCatching {
        val manager = context.getSystemService(android.app.NotificationManager::class.java) ?: return false
        if (!manager.areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        val channelId = "lantern_updates"
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = android.app.NotificationChannel(
                channelId,
                context.getString(io.github.steffenbb.lanterntv.core.R.string.hyg_up_update),
                android.app.NotificationManager.IMPORTANCE_HIGH,
            )
            manager.createNotificationChannel(channel)
        }
        val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pending = PendingIntent.getActivity(context, 9401, confirmIntent, piFlags)
        val notification = if (Build.VERSION.SDK_INT >= 26) {
            android.app.Notification.Builder(context, channelId)
        } else {
            @Suppress("DEPRECATION")
            android.app.Notification.Builder(context)
        }
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(context.getString(io.github.steffenbb.lanterntv.core.R.string.hyg_up_update))
            .setContentText(context.getString(io.github.steffenbb.lanterntv.core.R.string.hyg_up_installing))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        manager.notify(9401, notification)
        true
    }.getOrDefault(false)
}

/**
 * Opens the screen where the person lets Lantern install apps. Some TVs
 * have no such screen for one app; then the security settings, then
 * Settings itself. False when nothing could be opened.
 */
fun openInstallPermissionSettings(context: Context): Boolean {
    val candidates = buildList {
        if (Build.VERSION.SDK_INT >= 26) {
            add(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
        }
        add(Intent(Settings.ACTION_SECURITY_SETTINGS))
        add(Intent(Settings.ACTION_SETTINGS))
    }
    for (intent in candidates) {
        try {
            if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            return true
        } catch (_: ActivityNotFoundException) {
            // Try the next.
        } catch (e: SecurityException) {
            HygLog.w("LanternUpdate", "Settings refused", e)
        }
    }
    return false
}
