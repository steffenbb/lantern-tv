package io.github.steffenbb.lanterntv.core.extras.ui

import android.app.ActivityManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import io.github.steffenbb.lanterntv.core.extras.ExtrasPreferences
import io.github.steffenbb.lanterntv.core.extras.ExtrasRepository
import io.github.steffenbb.lanterntv.core.extras.Festive
import io.github.steffenbb.lanterntv.core.extras.SeasonalLook
import org.koin.compose.getKoin
import java.time.LocalDate

/** The wave 4 settings, or null in previews and before Koin. */
@Composable
fun rememberExtrasPreferences(): ExtrasPreferences? {
    if (LocalInspectionMode.current) return null
    val koin = getKoin()
    return remember(koin) { koin.getOrNull<ExtrasPreferences>() }
}

/** The wave 4 repository, or null in previews and before Koin. */
@Composable
fun rememberExtrasRepository(): ExtrasRepository? {
    if (LocalInspectionMode.current) return null
    val koin = getKoin()
    return remember(koin) { koin.getOrNull<ExtrasRepository>() }
}

/** Today's seasonal look, when "Sæsonpynt" is on, [calm] is off and the device is not a low-RAM one. */
@Composable
fun rememberFestive(calm: Boolean): Festive? {
    val prefs = rememberExtrasPreferences() ?: return null
    val setting by prefs.seasonal.collectAsState()
    val context = LocalContext.current
    val lowRam = remember(context) {
        (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true
    }
    val today = remember { LocalDate.now() }
    return SeasonalLook.showing(today, setting, calm, lowRam)
}
