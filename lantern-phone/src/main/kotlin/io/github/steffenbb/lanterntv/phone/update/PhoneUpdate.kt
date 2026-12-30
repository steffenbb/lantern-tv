package io.github.steffenbb.lanterntv.phone.update

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.steffenbb.lanterntv.api.model.AppRelease
import io.github.steffenbb.lanterntv.core.R as CoreR
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.core.update.AppUpdater
import io.github.steffenbb.lanterntv.core.update.UpdateFailure
import io.github.steffenbb.lanterntv.core.update.UpdateLogic
import io.github.steffenbb.lanterntv.core.update.UpdateState
import io.github.steffenbb.lanterntv.core.update.openInstallPermissionSettings
import io.github.steffenbb.lanterntv.phone.ui.PrimaryButton
import io.github.steffenbb.lanterntv.phone.ui.SecondaryButton
import io.github.steffenbb.lanterntv.phone.ui.Type
import org.koin.compose.getKoin

/** What the update dialog's buttons do. */
data class UpdateActions(
    val onUpdate: () -> Unit = {},
    val onLater: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onCheck: () -> Unit = {},
    val onDismiss: () -> Unit = {},
) {
    companion object {
        val None = UpdateActions()

        fun of(updater: AppUpdater, openSettings: () -> Unit) = UpdateActions(
            onUpdate = updater::update,
            onLater = updater::later,
            onOpenSettings = openSettings,
            onCheck = updater::checkNow,
            onDismiss = updater::dismiss,
        )
    }
}

/**
 * The phone's updater: starts the checks, carries on after Settings on
 * resume, and shows [PhoneUpdateDialog] while there is something to say.
 * Draw it once, over the tabs.
 */
@Composable
fun LanternPhoneUpdates() {
    if (LocalInspectionMode.current) return
    val updater = getKoin().getOrNull<AppUpdater>() ?: return
    val context = LocalContext.current
    LaunchedEffect(updater) { updater.start() }
    LifecycleResumeEffect(updater) {
        updater.onResume()
        onPauseOrDispose { }
    }
    val state by updater.state.collectAsState()
    if (state != UpdateState.Idle) {
        PhoneUpdateDialog(state, updater.installedVersion, UpdateActions.of(updater) { openInstallPermissionSettings(context) })
    }
}

/** The update dialog, centred over a scrim; [inline] draws it in place (snapshots). */
@Composable
fun PhoneUpdateDialog(
    state: UpdateState,
    installedVersion: String,
    actions: UpdateActions,
    inline: Boolean = LocalInspectionMode.current,
) {
    // Back or a tap outside: "Senere" for an offer, otherwise just close (a download keeps going only with the dialog).
    val dismiss = if (state is UpdateState.Available || state is UpdateState.NeedsPermission) actions.onLater else actions.onDismiss
    val body: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize().background(LanternColors.scrim.copy(alpha = 0.6f)).padding(24.dp), contentAlignment = Alignment.Center) {
            UpdateCard(state, installedVersion, actions)
        }
    }
    if (inline) {
        body()
        return
    }
    Dialog(
        onDismissRequest = dismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = state !is UpdateState.Downloading),
    ) { body() }
}

@Composable
private fun UpdateCard(state: UpdateState, installedVersion: String, actions: UpdateActions) {
    val shape = RoundedCornerShape(LanternSpacing.sheetCorner)
    Column(
        Modifier
            .widthIn(max = 420.dp)
            .fillMaxWidth()
            .background(LanternColors.surface, shape)
            .border(1.dp, LanternColors.outline, shape)
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.background(LanternColors.surface2, RoundedCornerShape(12.dp)).padding(8.dp)) {
                Icon(Icons.Rounded.SystemUpdate, null, tint = LanternColors.accent)
            }
            Text(title(state), style = Type.headline, color = LanternColors.text, modifier = Modifier.weight(1f))
        }
        when (state) {
            is UpdateState.Available -> {
                Text(meta(state.release, installedVersion), style = Type.meta, color = LanternColors.textMuted)
                Notes(state.release)
            }
            is UpdateState.Downloading -> {
                val percent = state.progress?.let { (it * 100).toInt() }
                if (state.progress != null) {
                    LinearProgressIndicator(
                        progress = { state.progress ?: 0f },
                        modifier = Modifier.fillMaxWidth(),
                        color = LanternColors.accent,
                        trackColor = LanternColors.surface2,
                    )
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth(), color = LanternColors.accent, trackColor = LanternColors.surface2)
                }
                Text(
                    if (percent != null) stringResource(CoreR.string.hyg_up_downloading, percent) else stringResource(CoreR.string.hyg_up_downloading_unknown),
                    style = Type.meta,
                    color = LanternColors.textMuted,
                )
            }
            is UpdateState.NeedsPermission -> Text(stringResource(CoreR.string.hyg_up_permission_body), style = Type.body, color = LanternColors.textMuted)
            is UpdateState.Installing -> Text(stringResource(CoreR.string.hyg_up_installing), style = Type.body, color = LanternColors.textMuted)
            UpdateState.Checking -> LinearProgressIndicator(Modifier.fillMaxWidth(), color = LanternColors.accent, trackColor = LanternColors.surface2)
            UpdateState.UpToDate -> Text(stringResource(CoreR.string.hyg_up_installed, installedVersion), style = Type.meta, color = LanternColors.textMuted)
            is UpdateState.Failed -> Text(failure(state.reason), style = Type.body, color = LanternColors.textMuted)
            UpdateState.Idle -> Unit
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
            when (state) {
                is UpdateState.Available -> {
                    SecondaryButton(stringResource(CoreR.string.hyg_up_later), actions.onLater)
                    PrimaryButton(stringResource(CoreR.string.hyg_up_update), null, actions.onUpdate)
                }
                is UpdateState.Downloading -> SecondaryButton(stringResource(CoreR.string.hyg_up_later), actions.onLater)
                is UpdateState.NeedsPermission -> {
                    SecondaryButton(stringResource(CoreR.string.hyg_up_later), actions.onLater)
                    PrimaryButton(stringResource(CoreR.string.hyg_up_open_settings), null, actions.onOpenSettings)
                }
                is UpdateState.Failed -> {
                    SecondaryButton(stringResource(CoreR.string.hyg_up_close), actions.onDismiss)
                    PrimaryButton(stringResource(CoreR.string.hyg_up_retry), null, if (state.release != null) actions.onUpdate else actions.onCheck)
                }
                else -> SecondaryButton(stringResource(CoreR.string.hyg_up_close), actions.onDismiss)
            }
        }
    }
}

@Composable
private fun Notes(release: AppRelease) {
    val lines = UpdateLogic.noteLines(release.notes, 12)
    if (lines.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(CoreR.string.hyg_up_whats_new), style = Type.label, color = LanternColors.text)
        Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            lines.forEach { Text("•  $it", style = Type.meta, color = LanternColors.textMuted) }
        }
    }
}

@Composable
internal fun title(state: UpdateState): String = when (state) {
    is UpdateState.Available -> stringResource(CoreR.string.hyg_up_available_title, state.release.versionName)
    is UpdateState.Downloading -> stringResource(CoreR.string.hyg_up_available_title, state.release.versionName)
    is UpdateState.Installing -> stringResource(CoreR.string.hyg_up_available_title, state.release.versionName)
    is UpdateState.NeedsPermission -> stringResource(CoreR.string.hyg_up_permission_title)
    UpdateState.Checking -> stringResource(CoreR.string.hyg_up_checking)
    UpdateState.UpToDate -> stringResource(CoreR.string.hyg_up_up_to_date)
    is UpdateState.Failed -> stringResource(CoreR.string.hyg_up_failed_title)
    UpdateState.Idle -> ""
}

@Composable
private fun meta(release: AppRelease, installedVersion: String): String = buildString {
    append(stringResource(CoreR.string.hyg_up_installed, installedVersion))
    if (release.size > 0) append(" · ").append(stringResource(CoreR.string.hyg_up_size, UpdateLogic.megabytes(release.size)))
}

@Composable
private fun failure(reason: UpdateFailure): String = stringResource(
    when (reason) {
        UpdateFailure.NETWORK -> CoreR.string.hyg_up_failed_network
        UpdateFailure.CHECKSUM -> CoreR.string.hyg_up_failed_checksum
        UpdateFailure.INSTALL -> CoreR.string.hyg_up_failed_install
    },
)
