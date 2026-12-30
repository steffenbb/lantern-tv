package io.github.steffenbb.lanterntv.tv.extras

import android.content.Context
import android.provider.Settings
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import io.github.steffenbb.lanterntv.core.R
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.core.extras.IdleMode
import io.github.steffenbb.lanterntv.core.extras.WrapupOffer
import io.github.steffenbb.lanterntv.core.extras.ui.SeasonalOverlay
import io.github.steffenbb.lanterntv.core.extras.ui.monthName
import io.github.steffenbb.lanterntv.core.extras.ui.appLocale
import io.github.steffenbb.lanterntv.core.extras.ui.rememberExtrasPreferences
import io.github.steffenbb.lanterntv.core.extras.ui.rememberExtrasRepository
import io.github.steffenbb.lanterntv.core.extras.ui.rememberFestive
import io.github.steffenbb.lanterntv.core.extras.ui.wrapupTitle
import io.github.steffenbb.lanterntv.core.net.getOrNull
import io.github.steffenbb.lanterntv.tv.LocalLanternTvNavigator
import io.github.steffenbb.lanterntv.tv.calm.LocalLanternMotion
import io.github.steffenbb.lanterntv.tv.design.HygButton
import io.github.steffenbb.lanterntv.tv.design.HygButtonKind
import io.github.steffenbb.lanterntv.tv.design.HygIcon
import io.github.steffenbb.lanterntv.tv.design.HygText
import io.github.steffenbb.lanterntv.tv.design.TvType
import io.github.steffenbb.lanterntv.tv.feedback.PanelAction
import kotlinx.coroutines.delay
import java.time.LocalDate

/** When the person last pressed a key in the shell, for the in-app screensaver. */
@Stable
class TvIdleWatch {
    @Volatile
    var lastInput: Long = SystemClock.uptimeMillis()
        private set

    fun touched() {
        lastInput = SystemClock.uptimeMillis()
    }
}

/** Whether the system's screensaver is Lantern's own (then the app does not start its own). */
fun systemDreamIsOurs(context: Context): Boolean = runCatching {
    Settings.Secure.getString(context.contentResolver, "screensaver_components")?.contains(context.packageName) == true
}.getOrDefault(false)

/** "Sæsonpynt" over Hjem: drawn inside the shell, never focusable. */
@Composable
fun TvShellDecor(onHome: Boolean, modifier: Modifier = Modifier) {
    if (!onHome) return
    val festive = rememberFestive(LocalLanternMotion.current.calm) ?: return
    SeasonalOverlay(festive, modifier.fillMaxSize())
}

/** Tracks active modal TV Dialog windows so the in-app screensaver never overlays them. */
object TvModalDialogs {
    private var openCount by mutableIntStateOf(0)
    val isOpen: Boolean get() = openCount > 0

    internal fun enter() {
        openCount += 1
    }

    internal fun exit() {
        openCount = (openCount - 1).coerceAtLeast(0)
    }
}

/** Marks a modal TV Dialog window as open while composed. */
@Composable
fun RegisterTvModalDialog() {
    DisposableEffect(Unit) {
        TvModalDialogs.enter()
        onDispose { TvModalDialogs.exit() }
    }
}

/**
 * The shell's wave 4 extras over Hjem: the in-app screensaver after the
 * chosen minutes without a key press (unless the system's screensaver is
 * Lantern's or a modal dialog is open), and the "Dit år" / "Din måned" card on the first days.
 */
@Composable
fun TvShellExtras(onHome: Boolean, idle: TvIdleWatch) {
    if (LocalInspectionMode.current) return
    val prefs = rememberExtrasPreferences() ?: return
    val navigator = LocalLanternTvNavigator.current
    val context = LocalContext.current
    val minutes by prefs.idleMinutes.collectAsState()
    var dreaming by remember { mutableStateOf(false) }
    val modalOpen = TvModalDialogs.isOpen
    var wasModalOpen by remember { mutableStateOf(false) }
    LaunchedEffect(modalOpen) {
        if (wasModalOpen && !modalOpen) idle.touched()
        wasModalOpen = modalOpen
    }
    LaunchedEffect(onHome, minutes, dreaming, modalOpen) {
        if (!onHome || minutes <= 0 || dreaming || modalOpen) return@LaunchedEffect
        val thresholdMs = minutes * 60_000L
        while (true) {
            val remaining = thresholdMs - (SystemClock.uptimeMillis() - idle.lastInput)
            if (remaining <= 0L) {
                if (!TvModalDialogs.isOpen && IdleMode.shouldStart(thresholdMs, minutes, systemDreamIsOurs(context))) {
                    dreaming = true
                    return@LaunchedEffect
                }
                delay(thresholdMs)
            } else {
                delay(remaining)
            }
        }
    }
    if (dreaming) {
        val calm = LocalLanternMotion.current.calm
        Dialog(onDismissRequest = { dreaming = false; idle.touched() }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            LanternScreensaver(
                calm = calm,
                onOpen = { card ->
                    dreaming = false
                    idle.touched()
                    navigator.openTitle(card.id)
                },
                onExit = {
                    dreaming = false
                    idle.touched()
                },
            )
        }
    }
    if (!onHome) return
    val offer = remember { WrapupOffer.at(LocalDate.now()) } ?: return
    var shown by remember { mutableStateOf(!prefs.dismissedOffer(offer.key)) }
    if (!shown) return
    val repository = rememberExtrasRepository()
    val ready by produceState(false, repository, offer) {
        value = repository?.wrapup(offer.year, offer.month)?.getOrNull()?.slides?.isNotEmpty() == true
    }
    if (!ready) return
    val later = {
        prefs.dismissOffer(offer.key)
        shown = false
    }
    Dialog(onDismissRequest = later, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        RegisterTvModalDialog()
        TvWrapupOfferCard(offer, onOpen = {
            later()
            navigator.openWrapup(offer.year, offer.month)
        }, onLater = later)
    }
}

/** The card offering the year's or month's recap (bottom right over Hjem). */
@Composable
fun TvWrapupOfferCard(offer: WrapupOffer, onOpen: () -> Unit, onLater: () -> Unit) {
    val open = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().padding(end = 48.dp, bottom = 27.dp), contentAlignment = Alignment.BottomEnd) {
        Column(
            Modifier
                .width(400.dp)
                .background(LanternColors.surface, RoundedCornerShape(LanternSpacing.sheetCorner))
                .border(1.dp, LanternColors.outline, RoundedCornerShape(LanternSpacing.sheetCorner))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HygIcon(Icons.Rounded.AutoAwesome, LanternColors.accent, size = 26.dp)
                val title = if (offer.month == null) stringResource(R.string.hyg_x_wrapped_card_title, offer.year)
                else stringResource(R.string.hyg_x_month_card_title, monthName(offer.month!!, appLocale()))
                HygText(title, TvType.rowTitle, maxLines = 2)
            }
            HygText(stringResource(R.string.hyg_x_wrapped_card_text), TvType.body, LanternColors.textMuted, maxLines = 2)
            Row(Modifier.focusGroup().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HygButton(stringResource(R.string.hyg_x_open_recap), onOpen, Modifier.focusRequester(open), kind = HygButtonKind.Primary, previewKey = "offer:open")
                HygButton(stringResource(R.string.hyg_x_later), onLater, previewKey = "offer:later")
            }
        }
    }
    if (!LocalInspectionMode.current) {
        LaunchedEffect(Unit) { repeat(8) { if (runCatching { open.requestFocus() }.getOrDefault(false)) return@LaunchedEffect; delay(32) } }
    }
}

/**
 * The profile menu's wave 4 entries: Dit år, Din måned, Sæsonpynt, the in-app
 * screensaver's minutes and the family-friendly screensaver.
 */
@Composable
fun TvExtrasMenuItems(close: () -> Unit, onOff: @Composable (Boolean) -> String) {
    val navigator = LocalLanternTvNavigator.current
    val prefs = rememberExtrasPreferences()
    val todayOf = io.github.steffenbb.lanterntv.tv.rows.LocalHygToday.current
    val today = remember(todayOf) { todayOf() }
    val year = WrapupOffer.wrappedYear(today)
    val month = WrapupOffer.lastMonth(today)
    PanelAction(Icons.Rounded.AutoAwesome, wrapupTitle(year, null), { close(); navigator.openWrapup(year, null) }, key = "menu:wrapped")
    PanelAction(Icons.Rounded.CalendarMonth, wrapupTitle(month.year, month.month), { close(); navigator.openWrapup(month.year, month.month) }, key = "menu:month")
    val seasonal = prefs?.seasonal?.collectAsState()?.value ?: true
    PanelAction(Icons.Rounded.AcUnit, stringResource(R.string.hyg_x_seasonal), { prefs?.setSeasonal(!seasonal) }, hint = onOff(seasonal), key = "menu:seasonal")
    val minutes = prefs?.idleMinutes?.collectAsState()?.value ?: IdleMode.DEFAULT_MINUTES
    PanelAction(
        Icons.Rounded.Wallpaper,
        stringResource(R.string.hyg_x_idle),
        { prefs?.setIdleMinutes(IdleMode.next(minutes)) },
        hint = if (minutes <= 0) stringResource(R.string.hyg_x_idle_off) else stringResource(R.string.hyg_x_idle_minutes, minutes),
        key = "menu:idle",
    )
    val family = prefs?.familyScreensaver?.collectAsState()?.value ?: false
    PanelAction(Icons.Rounded.FamilyRestroom, stringResource(R.string.hyg_x_screensaver_family), { prefs?.setFamilyScreensaver(!family) }, hint = onOff(family), key = "menu:family")
}
