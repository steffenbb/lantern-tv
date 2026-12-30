package io.github.steffenbb.lanterntv.phone.ui

import android.content.Context
import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternType

/** The phone type scale, so screens read `Type.rowTitle`. */
internal val Type = LanternType.phone

/**
 * Calm mode: no auto-advancing hero, no crossfades, no tile animations. On
 * when the person chose it, and automatically when the system's animator
 * duration scale is 0 ("Remove animations").
 */
val LocalCalmMode = staticCompositionLocalOf { false }

object CalmMode {
    /** Whether screens should be calm, from the setting and the system's animator scale. */
    fun resolve(preference: Boolean, animatorScale: Float): Boolean = preference || animatorScale == 0f

    /** The system's "Animator duration scale" (1 when unknown). */
    fun systemAnimatorScale(context: Context): Float = runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }.getOrDefault(1f)
}

/**
 * How the tiles join the app's poster → title page morph. The app supplies one
 * backed by its `SharedTransitionLayout`; without it nothing morphs.
 */
@Stable
interface LanternSharedElements {
    /** A tile under [key] (apply before clipping). */
    @Composable
    fun source(modifier: Modifier, key: String): Modifier

    /** The title page backdrop, paired with the last tile opened. */
    @Composable
    fun target(modifier: Modifier): Modifier

    object None : LanternSharedElements {
        @Composable
        override fun source(modifier: Modifier, key: String): Modifier = modifier

        @Composable
        override fun target(modifier: Modifier): Modifier = modifier
    }
}

val LocalLanternSharedElements = staticCompositionLocalOf<LanternSharedElements> { LanternSharedElements.None }

/** A tile's shared-element key: unique per placement, so one title in two rows never collides. */
fun sharedKey(contentId: String, placement: String?): String = "hero-$contentId-hyg-${placement ?: "x"}"

/**
 * Lantern's dark, warm colours for the Material pieces used here (sheets,
 * snackbars, pull-to-refresh), and calm mode from [calmPreference] and the
 * system animator scale.
 */
@Composable
fun LanternPhoneTheme(
    calmPreference: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val inspection = LocalInspectionMode.current
    val calm = remember(calmPreference, inspection) {
        CalmMode.resolve(calmPreference, if (inspection) 1f else CalmMode.systemAnimatorScale(context))
    }
    val scheme = remember {
        darkColorScheme(
            primary = LanternColors.accent,
            onPrimary = LanternColors.onAccent,
            primaryContainer = LanternColors.accentDeep,
            onPrimaryContainer = LanternColors.onAccent,
            secondary = LanternColors.textMuted,
            background = LanternColors.background,
            onBackground = LanternColors.text,
            surface = LanternColors.surface,
            onSurface = LanternColors.text,
            surfaceVariant = LanternColors.surface2,
            onSurfaceVariant = LanternColors.textMuted,
            surfaceContainerLow = LanternColors.surface,
            surfaceContainer = LanternColors.surface,
            surfaceContainerHigh = LanternColors.surface2,
            surfaceContainerHighest = LanternColors.surface2,
            inverseSurface = LanternColors.text,
            inverseOnSurface = LanternColors.background,
            inversePrimary = LanternColors.accentDeep,
            outline = LanternColors.outline,
            outlineVariant = LanternColors.outline,
            scrim = LanternColors.scrim,
        )
    }
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalCalmMode provides calm, content = content)
    }
}
