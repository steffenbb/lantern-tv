package io.github.steffenbb.lanterntv.tv.update

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import io.github.steffenbb.lanterntv.tv.design.HygButton
import io.github.steffenbb.lanterntv.tv.design.HygButtonKind
import io.github.steffenbb.lanterntv.tv.design.HygIcon
import io.github.steffenbb.lanterntv.tv.design.HygText
import io.github.steffenbb.lanterntv.tv.design.TvType
import kotlinx.coroutines.delay
import org.koin.compose.getKoin

/** What the TV update dialog's buttons do. */
data class TvUpdateActions(
    val onUpdate: () -> Unit = {},
    val onLater: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onCheck: () -> Unit = {},
    val onDismiss: () -> Unit = {},
) {
    companion object {
        fun of(updater: AppUpdater, openSettings: () -> Unit) = TvUpdateActions(
            onUpdate = updater::update,
            onLater = updater::later,
            onOpenSettings = openSettings,
            onCheck = updater::checkNow,
            onDismiss = updater::dismiss,
        )
    }
}

/** The app's updater, or null in previews and before Koin. */
@Composable
fun rememberAppUpdater(): AppUpdater? {
    if (LocalInspectionMode.current) return null
    val koin = getKoin()
    return remember(koin) { koin.getOrNull<AppUpdater>() }
}

/**
 * The TV's updater: starts the checks, carries on after Settings on
 * resume, and shows [TvUpdateDialog] while there is something to say.
 * Drawn once, by the shell.
 */
@Composable
fun LanternTvUpdates() {
    val updater = rememberAppUpdater() ?: return
    val context = LocalContext.current
    LaunchedEffect(updater) { updater.start() }
    LifecycleResumeEffect(updater) {
        updater.onResume()
        onPauseOrDispose { }
    }
    val state by updater.state.collectAsState()
    if (state != UpdateState.Idle) {
        TvUpdateDialog(state, updater.installedVersion, TvUpdateActions.of(updater) { openInstallPermissionSettings(context) })
    }
}

/**
 * "Ny version (x.y) klar" on TV: a centred card with the notes and
 * Opdater / Senere, focus on the main button. Back is "Senere" for an
 * offer, otherwise it closes. [inline] draws it in place (snapshots).
 */
@Composable
fun TvUpdateDialog(
    state: UpdateState,
    installedVersion: String,
    actions: TvUpdateActions,
    inline: Boolean = LocalInspectionMode.current,
) {
    val main = remember { FocusRequester() }
    val installing = state is UpdateState.Installing
    val dismiss = when (state) {
        is UpdateState.Available, is UpdateState.NeedsPermission -> actions.onLater
        is UpdateState.Installing -> ({})
        else -> actions.onDismiss
    }
    val body: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize().background(LanternColors.scrim.copy(alpha = 0.75f)), contentAlignment = Alignment.Center) {
            Column(
                Modifier
                    .width(520.dp)
                    .background(LanternColors.surface, RoundedCornerShape(LanternSpacing.sheetCorner))
                    .border(1.dp, LanternColors.outline, RoundedCornerShape(LanternSpacing.sheetCorner))
                    .padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.background(LanternColors.surface2, RoundedCornerShape(12.dp)).padding(10.dp)) {
                        HygIcon(Icons.Rounded.SystemUpdate, LanternColors.accent, size = 26.dp)
                    }
                    HygText(title(state), TvType.headline, maxLines = 2)
                }
                Details(state, installedVersion)
                if (!installing) {
                    Row(
                        Modifier.fillMaxWidth().focusGroup().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) { Buttons(state, actions, Modifier.focusRequester(main)) }
                }
            }
        }
    }
    if (inline) {
        body()
        return
    }
    Dialog(
        onDismissRequest = dismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = !installing,
            dismissOnClickOutside = !installing,
        ),
    ) {
        io.github.steffenbb.lanterntv.tv.extras.RegisterTvModalDialog()
        body()
        // The main button gets focus each time the dialog changes what it says.
        LaunchedEffect(state::class) {
            if (installing) return@LaunchedEffect
            repeat(6) {
                if (runCatching { main.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
                delay(16)
            }
        }
    }
}

@Composable
private fun Details(state: UpdateState, installedVersion: String) {
    when (state) {
        is UpdateState.Available -> {
            HygText(meta(state.release, installedVersion), TvType.meta, LanternColors.textMuted)
            val lines = UpdateLogic.noteLines(state.release.notes, 8)
            if (lines.isNotEmpty()) {
                HygText(stringResource(CoreR.string.hyg_up_whats_new), TvType.label, LanternColors.text)
                Column(
                    Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    lines.forEach { HygText("•  $it", TvType.body.copy(fontSize = TvType.meta.fontSize), LanternColors.textMuted, maxLines = 2) }
                }
            }
        }
        is UpdateState.Downloading -> {
            Bar(state.progress)
            val percent = state.progress?.let { (it * 100).toInt() }
            HygText(
                if (percent != null) stringResource(CoreR.string.hyg_up_downloading, percent) else stringResource(CoreR.string.hyg_up_downloading_unknown),
                TvType.meta,
                LanternColors.textMuted,
            )
        }
        is UpdateState.NeedsPermission -> HygText(stringResource(CoreR.string.hyg_up_permission_body), TvType.body, LanternColors.textMuted, maxLines = 5)
        is UpdateState.Installing -> HygText(stringResource(CoreR.string.hyg_up_installing), TvType.body, LanternColors.textMuted, maxLines = 3)
        UpdateState.Checking -> Bar(null)
        UpdateState.UpToDate -> HygText(stringResource(CoreR.string.hyg_up_installed, installedVersion), TvType.meta, LanternColors.textMuted)
        is UpdateState.Failed -> HygText(failure(state.reason), TvType.body, LanternColors.textMuted, maxLines = 3)
        UpdateState.Idle -> Unit
    }
}

@Composable
private fun Buttons(state: UpdateState, actions: TvUpdateActions, main: Modifier) {
    when (state) {
        is UpdateState.Available -> {
            HygButton(stringResource(CoreR.string.hyg_up_update), actions.onUpdate, main, kind = HygButtonKind.Primary, previewKey = "update:main")
            HygButton(stringResource(CoreR.string.hyg_up_later), actions.onLater, previewKey = "update:later")
        }
        is UpdateState.Downloading -> HygButton(stringResource(CoreR.string.hyg_up_later), actions.onLater, main, previewKey = "update:main")
        is UpdateState.NeedsPermission -> {
            HygButton(stringResource(CoreR.string.hyg_up_open_settings), actions.onOpenSettings, main, kind = HygButtonKind.Primary, previewKey = "update:main")
            HygButton(stringResource(CoreR.string.hyg_up_later), actions.onLater, previewKey = "update:later")
        }
        is UpdateState.Failed -> {
            HygButton(
                stringResource(CoreR.string.hyg_up_retry),
                if (state.release != null) actions.onUpdate else actions.onCheck,
                main,
                kind = HygButtonKind.Primary,
                previewKey = "update:main",
            )
            HygButton(stringResource(CoreR.string.hyg_up_close), actions.onDismiss, previewKey = "update:close")
        }
        is UpdateState.Installing -> Unit
        else -> HygButton(stringResource(CoreR.string.hyg_up_close), actions.onDismiss, main, previewKey = "update:main")
    }
}

/** A 6 dp progress bar in accent; [progress] null draws a third, for "working on it". */
@Composable
private fun Bar(progress: Float?) {
    Box(Modifier.fillMaxWidth().height(6.dp).background(LanternColors.surface2, RoundedCornerShape(50))) {
        Box(
            Modifier
                .fillMaxWidth((progress ?: 0.33f).coerceIn(0.02f, 1f))
                .fillMaxHeight()
                .background(LanternColors.accentGradient, RoundedCornerShape(50)),
        )
    }
}

@Composable
private fun title(state: UpdateState): String = when (state) {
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
