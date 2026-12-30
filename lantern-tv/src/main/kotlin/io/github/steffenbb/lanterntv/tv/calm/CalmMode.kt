package io.github.steffenbb.lanterntv.tv.calm

import android.app.ActivityManager
import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * What motion the TV screens may use. Calm mode (the setting, or the system's
 * "Remove animations") drops previews, backdrop crossfades and the focus
 * scale; a low-RAM device drops previews and crossfades and asks for smaller
 * backdrops.
 */
@Immutable
data class LanternMotionPolicy(
    /** Muted trailer previews on focus. */
    val previews: Boolean = true,
    /** The ambient backdrop fades (500 ms) rather than swapping. */
    val backdropCrossfade: Boolean = true,
    /** Tiles grow 1.06 on focus; otherwise ring only. */
    val focusScale: Boolean = true,
    /** Detail-area text fades and rises. */
    val textMotion: Boolean = true,
    /** Ask for a smaller ambient backdrop (low-RAM devices). */
    val smallBackdrops: Boolean = false,
    /** Focus scale springs (a small overshoot) rather than easing. */
    val springs: Boolean = true,
    /** Rows rise in one after another on a page's first show; progress bars fill. Off on low-RAM devices. */
    val entrance: Boolean = true,
) {
    val calm: Boolean get() = !focusScale

    companion object {
        val Full = LanternMotionPolicy()
        val Calm = decide(calmSetting = true, animatorScale = 1f, lowRamDevice = false)

        /**
         * [calmSetting]: the person's Calm mode; [animatorScale]: the system's
         * animator duration scale (0 = "Remove animations"); [lowRamDevice]:
         * `ActivityManager.isLowRamDevice`; [previewSetting]: "Spil previews automatisk".
         */
        fun decide(
            calmSetting: Boolean,
            animatorScale: Float,
            lowRamDevice: Boolean,
            previewSetting: Boolean = true,
        ): LanternMotionPolicy {
            val calm = calmSetting || animatorScale == 0f
            return LanternMotionPolicy(
                previews = previewSetting && !calm && !lowRamDevice,
                backdropCrossfade = !calm && !lowRamDevice,
                focusScale = !calm,
                textMotion = !calm,
                smallBackdrops = lowRamDevice,
                springs = !calm,
                entrance = !calm && !lowRamDevice,
            )
        }
    }
}

val LocalLanternMotion = staticCompositionLocalOf { LanternMotionPolicy.Full }

private val Context.lanternTvSettings: DataStore<Preferences> by preferencesDataStore(name = "lantern_tv")

/** Lantern's TV settings (one so far: Calm mode). */
class LanternTvSettings(private val context: Context) {
    val calmMode: Flow<Boolean> = context.applicationContext.lanternTvSettings.data.map { it[CalmKey] == true }

    /** "Spil previews automatisk": on unless turned off. */
    val autoPreviews: Flow<Boolean> = context.applicationContext.lanternTvSettings.data.map { it[PreviewsKey] != false }

    suspend fun setCalmMode(on: Boolean) {
        context.applicationContext.lanternTvSettings.edit { it[CalmKey] = on }
    }

    suspend fun setAutoPreviews(on: Boolean) {
        context.applicationContext.lanternTvSettings.edit { it[PreviewsKey] = on }
    }

    private companion object {
        val CalmKey = booleanPreferencesKey("calm_mode")
        val PreviewsKey = booleanPreferencesKey("auto_previews")
    }
}

/** The motion policy for this device and setting. Snapshot tests get [LanternMotionPolicy.Full]. */
@Composable
fun rememberLanternMotionPolicy(): LanternMotionPolicy {
    if (LocalInspectionMode.current) return LanternMotionPolicy.Full
    val context = LocalContext.current
    val settings = remember(context) { LanternTvSettings(context) }
    val calmSetting by settings.calmMode.collectAsState(initial = false)
    val previewSetting by settings.autoPreviews.collectAsState(initial = true)
    val animatorScale = remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }
    val lowRam = remember(context) {
        (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true
    }
    return remember(calmSetting, previewSetting, animatorScale, lowRam) {
        LanternMotionPolicy.decide(calmSetting, animatorScale, lowRam, previewSetting)
    }
}
