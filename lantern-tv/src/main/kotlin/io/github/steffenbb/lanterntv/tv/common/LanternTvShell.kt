package io.github.steffenbb.lanterntv.tv.common

import androidx.compose.runtime.collectAsState

import io.github.steffenbb.lanterntv.tv.design.hygFocusRestorer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.steffenbb.lanterntv.core.R
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.tv.R as TvR
import io.github.steffenbb.lanterntv.tv.calm.LanternTvSettings
import io.github.steffenbb.lanterntv.tv.design.HygButton
import io.github.steffenbb.lanterntv.tv.design.HygButtonKind
import io.github.steffenbb.lanterntv.tv.design.HygText
import io.github.steffenbb.lanterntv.tv.design.LocalHygStartInset
import io.github.steffenbb.lanterntv.tv.design.TvType
import io.github.steffenbb.lanterntv.tv.feedback.HygSidePanel
import io.github.steffenbb.lanterntv.tv.feedback.PanelAction
import io.github.steffenbb.lanterntv.tv.page.BackStep
import io.github.steffenbb.lanterntv.tv.page.PageBack
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Lantern's TV frame: the rail on the left (Søg, Hjem, Film, Serier, Nyt
 * og kommende, Min liste, profile) over [content], which starts beside the collapsed rail.
 * Back from the page's top goes to the rail, and from the rail to
 * "Afslut Lantern?". The profile opens the menu with Calm mode, previews,
 * spoiler protection, Indstillinger ([onSettings]) and Skift profil
 * ([onSwitchProfile]).
 */
@Composable
fun LanternTvShell(
    selected: RailDestination,
    onSelect: (RailDestination) -> Unit,
    profileName: String,
    onSettings: () -> Unit,
    onSwitchProfile: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val railItem = remember { FocusRequester() }
    val contentGroup = remember { FocusRequester() }
    val focusMemory = remember { io.github.steffenbb.lanterntv.tv.design.HygFocusMemory() }
    var railFocused by remember { mutableStateOf(false) }
    var exitOpen by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val idle = remember { io.github.steffenbb.lanterntv.tv.extras.TvIdleWatch() }

    Box(
        modifier.fillMaxSize().background(LanternColors.background)
            .onPreviewKeyEvent { idle.touched(); false },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .focusRequester(contentGroup)
                .hygFocusRestorer()
                .focusGroup(),
        ) {
            CompositionLocalProvider(
                LocalHygStartInset provides RailContentInset,
                io.github.steffenbb.lanterntv.tv.design.LocalHygFocusMemory provides focusMemory,
            ) { content() }
        }
        LanternTvRail(
            selected = selected,
            onSelect = { dest ->
                onSelect(dest)
                if (dest != RailDestination.MyList) {
                    scope.launch {
                        delay(48)
                        runCatching { contentGroup.requestFocus() }
                    }
                }
            },
            profileName = profileName,
            onProfile = { menuOpen = true },
            selectedRequester = railItem,
            onFocusChanged = { railFocused = it },
            // The page's focus group spans the screen under the rail (x = 0), so the D-pad's own search
            // never finds it to the right: Right goes back to where focus was on the page.
            modifier = Modifier.onPreviewKeyEvent { event ->
                event.type == KeyEventType.KeyDown && event.key == Key.DirectionRight &&
                    (focusMemory.restore() || runCatching { contentGroup.requestFocus() }.getOrDefault(false))
            },
        )
        // Wave 4: "Sæsonpynt" over Hjem (draw-only).
        io.github.steffenbb.lanterntv.tv.extras.TvShellDecor(onHome = selected == RailDestination.Home)
    }

    // The page's own Back (start of row, top of page) runs first; this is what is left.
    BackHandler(enabled = !LocalInspectionMode.current) {
        when (PageBack.decide(sheetOpen = false, rowScrolled = false, pageScrolled = false, inRail = railFocused)) {
            BackStep.ConfirmExit -> exitOpen = true
            else -> runCatching { railItem.requestFocus() }
        }
    }
    if (exitOpen) HygExitDialog(onExit = onExit, onStay = { exitOpen = false })
    val updater = io.github.steffenbb.lanterntv.tv.update.rememberAppUpdater()
    if (menuOpen) {
        LanternTvProfileMenu(
            profileName,
            onDismiss = { menuOpen = false },
            onSettings = onSettings,
            onSwitchProfile = onSwitchProfile,
            onCheckUpdate = updater?.let { it::checkNow },
            installedVersion = updater?.installedVersion,
        )
    }
    // "Ny version (x.y) klar" (docs/lantern/releases.md).
    io.github.steffenbb.lanterntv.tv.update.LanternTvUpdates()
    // Wave 4: the in-app screensaver and the "Dit år" / "Din måned" card on Hjem.
    io.github.steffenbb.lanterntv.tv.extras.TvShellExtras(onHome = selected == RailDestination.Home && !menuOpen && !exitOpen, idle = idle)
}

/** Content starts this far in, beside the collapsed rail (72 dp) less the safe area it already keeps. */
val RailContentInset = LanternSpacing.tvRailCollapsed - 24.dp

/** "Afslut Lantern?" with Afslut and Bliv; Bliv has focus. */
@Composable
fun HygExitDialog(onExit: () -> Unit, onStay: () -> Unit, inline: Boolean = LocalInspectionMode.current) {
    val stay = remember { FocusRequester() }
    val body: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize().background(LanternColors.scrim.copy(alpha = 0.7f)), contentAlignment = Alignment.Center) {
            Column(
                Modifier
                    .width(420.dp)
                    .background(LanternColors.surface, RoundedCornerShape(LanternSpacing.sheetCorner))
                    .border(1.dp, LanternColors.outline, RoundedCornerShape(LanternSpacing.sheetCorner))
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                HygText(stringResource(R.string.hyg_exit_title), TvType.headline)
                Row(Modifier.focusGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    HygButton(stringResource(TvR.string.hyg_tv_exit_confirm), onClick = onExit, previewKey = "exit:yes")
                    HygButton(
                        stringResource(TvR.string.hyg_tv_stay),
                        onClick = onStay,
                        kind = HygButtonKind.Primary,
                        modifier = Modifier.focusRequester(stay),
                        previewKey = "exit:stay",
                    )
                }
            }
        }
    }
    if (inline) {
        body()
        return
    }
    Dialog(onDismissRequest = onStay, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        io.github.steffenbb.lanterntv.tv.extras.RegisterTvModalDialog()
        body()
        LaunchedEffect(Unit) {
            repeat(6) {
                if (runCatching { stay.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
                delay(16)
            }
        }
    }
}

/**
 * The profile's menu: Rolig tilstand, "Spil previews automatisk" (only when
 * the app can play previews; on TV they are YouTube's muted trailers, so it
 * is also the TV's "Trailere fra YouTube"), Titelmelodier,
 * Spoilerbeskyttelse, then Indstillinger and
 * Skift profil (the app's own settings and profile picker). Nothing here
 * leads into Silo's own browsing screens.
 */
@Composable
fun LanternTvProfileMenu(
    profileName: String,
    onDismiss: () -> Unit,
    onSettings: () -> Unit,
    onSwitchProfile: () -> Unit,
    calmMode: Boolean? = null,
    autoPreviews: Boolean? = null,
    spoilers: Boolean? = null,
    previewsAvailable: Boolean = io.github.steffenbb.lanterntv.tv.rows.LocalLanternPreviewPlayer.current != null,
    /** "Titelmelodier" (snapshots pass it; the app reads its setting). */
    themeSongs: Boolean? = null,
    /** "Lyd på trailere" (snapshots pass it; the app reads its setting). */
    trailerSound: Boolean? = null,
    /** "Søg efter opdatering": the in-app updater's check; [installedVersion] is its hint. */
    onCheckUpdate: (() -> Unit)? = null,
    installedVersion: String? = null,
) {
    val context = LocalContext.current
    val settings = remember(context) { LanternTvSettings(context) }
    val inspection = LocalInspectionMode.current
    val calm = calmMode ?: if (inspection) false else settings.calmMode.collectAsStateValue(false)
    val previews = autoPreviews ?: if (inspection) true else settings.autoPreviews.collectAsStateValue(true)
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }
    HygSidePanel(onDismiss = onDismiss, initialFocus = first) { close ->
        // Scrolls: on a TV at 1.3 font scale the last entries (Søg efter opdatering, Skift profil) fall below the screen.
        Column(Modifier.verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            io.github.steffenbb.lanterntv.tv.rows.Avatar(profileName, null, size = 48.dp)
            HygText(profileName, TvType.rowTitle)
        }
        Spacer(Modifier.height(24.dp))
        PanelAction(
            Icons.Rounded.SelfImprovement,
            stringResource(R.string.hyg_calm_mode),
            { scope.launch { settings.setCalmMode(!calm) } },
            Modifier.focusRequester(first),
            hint = onOff(calm),
            key = "menu:calm",
        )
        if (previewsAvailable) {
            PanelAction(
                Icons.Rounded.SlowMotionVideo,
                stringResource(TvR.string.hyg_tv_auto_previews),
                { scope.launch { settings.setAutoPreviews(!previews) } },
                hint = onOff(previews),
                key = "menu:previews",
            )
        }
        val prefs = if (inspection) null else org.koin.compose.getKoin().getOrNull<io.github.steffenbb.lanterntv.core.data.LanternPreferences>()
        val themesOn = themeSongs ?: prefs?.themeSongs?.collectAsStateValue(true) ?: true
        PanelAction(
            Icons.Rounded.MusicNote,
            stringResource(R.string.hyg_media_theme_songs),
            { prefs?.setThemeSongs(!themesOn) },
            hint = onOff(themesOn),
            key = "menu:themes",
        )
        if (previewsAvailable) {
            val soundOn = trailerSound ?: prefs?.trailerSound?.collectAsStateValue(true) ?: true
            PanelAction(
                Icons.Rounded.VolumeUp,
                stringResource(R.string.hyg_media_trailer_sound),
                { prefs?.setTrailerSound(!soundOn) },
                hint = onOff(soundOn),
                key = "menu:trailerSound",
            )
        }
        val spoilerOn = spoilers ?: prefs?.spoilerProtection?.collectAsStateValue(true) ?: true
        PanelAction(
            Icons.Rounded.VisibilityOff,
            stringResource(R.string.hyg_tw_spoiler_setting),
            { prefs?.setSpoilerProtection(!spoilerOn) },
            hint = onOff(spoilerOn),
            key = "menu:spoilers",
        )
        if (prefs != null) {
            val isDanish = androidx.compose.ui.platform.LocalConfiguration.current
                .locales.get(0)?.language.equals("da", ignoreCase = true)
            val cycle = listOf(
                null,
                io.github.steffenbb.lanterntv.core.data.LanternPreferences.SUBTITLE_DA,
                io.github.steffenbb.lanterntv.core.data.LanternPreferences.SUBTITLE_EN,
                io.github.steffenbb.lanterntv.core.data.LanternPreferences.SUBTITLE_HI,
                io.github.steffenbb.lanterntv.core.data.LanternPreferences.SUBTITLE_OFF,
            )
            val primaryCode = prefs.primarySubtitleLanguage.collectAsState().value
            val primaryLabel = when (primaryCode) {
                io.github.steffenbb.lanterntv.core.data.LanternPreferences.SUBTITLE_DA -> stringResource(R.string.hyg_sub_lang_da)
                io.github.steffenbb.lanterntv.core.data.LanternPreferences.SUBTITLE_EN -> stringResource(R.string.hyg_sub_lang_en)
                io.github.steffenbb.lanterntv.core.data.LanternPreferences.SUBTITLE_HI -> stringResource(R.string.hyg_sub_lang_hi)
                io.github.steffenbb.lanterntv.core.data.LanternPreferences.SUBTITLE_OFF -> stringResource(R.string.hyg_sub_lang_off)
                else -> stringResource(if (isDanish) R.string.hyg_sub_standard_primary_da else R.string.hyg_sub_standard_primary_hi)
            }
            PanelAction(
                Icons.Rounded.Subtitles,
                stringResource(R.string.hyg_sub_primary),
                {
                    val next = cycle[(cycle.indexOf(primaryCode) + 1) % cycle.size]
                    prefs.setPrimarySubtitleLanguage(next)
                },
                hint = primaryLabel,
                key = "menu:subPrimary",
            )
            val secondaryCode = prefs.secondarySubtitleLanguage.collectAsState().value
            val secondaryLabel = when (secondaryCode) {
                io.github.steffenbb.lanterntv.core.data.LanternPreferences.SUBTITLE_DA -> stringResource(R.string.hyg_sub_lang_da)
                io.github.steffenbb.lanterntv.core.data.LanternPreferences.SUBTITLE_EN -> stringResource(R.string.hyg_sub_lang_en)
                io.github.steffenbb.lanterntv.core.data.LanternPreferences.SUBTITLE_HI -> stringResource(R.string.hyg_sub_lang_hi)
                io.github.steffenbb.lanterntv.core.data.LanternPreferences.SUBTITLE_OFF -> stringResource(R.string.hyg_sub_lang_off)
                else -> stringResource(R.string.hyg_sub_standard_secondary_en)
            }
            PanelAction(
                Icons.Rounded.Subtitles,
                stringResource(R.string.hyg_sub_secondary),
                {
                    val next = cycle[(cycle.indexOf(secondaryCode) + 1) % cycle.size]
                    prefs.setSecondarySubtitleLanguage(next)
                },
                hint = secondaryLabel,
                key = "menu:subSecondary",
            )
            val rewindOn = prefs.rewindSubtitles.collectAsStateValue(true)
            PanelAction(
                Icons.Rounded.Replay,
                stringResource(R.string.hyg_sub_rewind),
                { prefs.setRewindSubtitles(!rewindOn) },
                hint = onOff(rewindOn),
                key = "menu:subRewind",
            )
        }
        HygText(
            stringResource(TvR.string.hyg_tv_calm_hint),
            TvType.label,
            LanternColors.textFaint,
            maxLines = 3,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        )
        // Wave 4: Dit år, Din måned, Sæsonpynt and the screensaver's settings.
        io.github.steffenbb.lanterntv.tv.extras.TvExtrasMenuItems(close) { onOff(it) }
        Spacer(Modifier.height(12.dp))
        PanelAction(
            Icons.Rounded.Settings,
            stringResource(R.string.hyg_tw_settings),
            {
                close()
                onSettings()
            },
            key = "menu:settings",
        )
        if (onCheckUpdate != null) {
            PanelAction(
                Icons.Rounded.SystemUpdate,
                stringResource(R.string.hyg_up_check),
                {
                    close()
                    onCheckUpdate()
                },
                hint = installedVersion?.takeIf { it.isNotBlank() },
                key = "menu:update",
            )
        }
        PanelAction(
            Icons.Rounded.SwitchAccount,
            stringResource(R.string.hyg_tw_switch_profile),
            {
                close()
                onSwitchProfile()
            },
            key = "menu:profile",
        )
        }
    }
}

@Composable
private fun onOff(on: Boolean): String = stringResource(if (on) TvR.string.hyg_tv_on else TvR.string.hyg_tv_off)

@Composable
private fun kotlinx.coroutines.flow.Flow<Boolean>.collectAsStateValue(initial: Boolean): Boolean {
    val value by androidx.compose.runtime.produceState(initial, this) { collect { value = it } }
    return value
}
