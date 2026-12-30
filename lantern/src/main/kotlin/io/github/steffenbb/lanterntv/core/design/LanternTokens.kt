package io.github.steffenbb.lanterntv.core.design

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.steffenbb.lanterntv.core.R

// Lantern's design tokens, from docs/lantern/design.md. Plain values (no
// Material theme) so phone and TV screens can use them with either library.

@Immutable
object LanternColors {
    /** Screen background. */
    val background = Color(0xFF0E0B12)

    /** Sheets, cards without art, rail. */
    val surface = Color(0xFF17121C)

    /** Raised sheets, chips, input fields; skeleton tiles. */
    val surface2 = Color(0xFF211A28)

    /** Hairlines, unfocused chip borders. */
    val outline = Color(0xFF3A3042)

    /** Primary buttons, progress bars, selected chip, Top 10 numerals' fill. */
    val accent = Color(0xFFF09A55)

    /** Accent gradient end, pressed state. */
    val accentDeep = Color(0xFFE8794A)

    /** Primary text and the focus ring. */
    val text = Color(0xFFFBF6F0)

    /** Secondary text, metadata. */
    val textMuted = Color(0xFFB9AFC2)

    /** Disabled, hints. */
    val textFaint = Color(0xFF7E7488)

    /** "Set", match ≥ 85 %. */
    val success = Color(0xFF7BC8A4)

    /**
     * A match percentage's colour on a tile: every title shows its match;
     * 85+ in [success], 70–84 in [text], under 70 muted.
     */
    fun match(percent: Int): Color = when {
        percent >= 85 -> success
        percent >= 70 -> text
        else -> textMuted
    }

    val focusRing = text

    /** Text and icons on [accent]. */
    val onAccent = background

    /** Gradients over backdrops: [background] at 0–92 %. */
    val scrim = background
    const val scrimMaxAlpha = 0.92f

    /** Behind the detail area when a card has no `artwork.color`. */
    val ambientFallback = Color(0xFF2A1E33)

    /** How strongly the ambient tint lies over [background]. */
    const val ambientAlpha = 0.35f

    /** The accent gradient (135°): primary Play button and the selected sort chip only. */
    val accentGradient: Brush = Brush.linearGradient(listOf(accent, accentDeep))

    /** A card's own colour ("#1a2b3c", from `Artwork.color`), or null. */
    fun parse(hex: String?): Color? {
        val digits = hex?.trim()?.removePrefix("#") ?: return null
        val value = digits.toLongOrNull(16) ?: return null
        return when (digits.length) {
            6 -> Color(0xFF000000 or value)
            8 -> Color(value)
            else -> null
        }
    }

    /** The ambient tint for a card: its colour, else [ambientFallback]. */
    fun ambient(hex: String?): Color = parse(hex) ?: ambientFallback
}

@Immutable
object LanternFonts {
    /** Outfit, the heading face (SemiBold and ExtraBold are bundled; Bold resolves to the nearer). */
    val outfit: FontFamily = FontFamily(
        Font(R.font.outfit_semibold, FontWeight.SemiBold),
        Font(R.font.outfit_extrabold, FontWeight.ExtraBold),
    )

    /** Body text: the app's existing body font (the system face here; the apps may swap it). */
    val body: FontFamily = FontFamily.Default
}

/** One set of text styles; [LanternType.tv] and [LanternType.phone] differ in size only. */
@Immutable
data class LanternTypeScale(
    /** Title name in the detail area when there is no logo. */
    val display: TextStyle,
    /** Screen titles, title page name. */
    val headline: TextStyle,
    val rowTitle: TextStyle,
    /** Plot, reason lines. */
    val body: TextStyle,
    /** Year · runtime · age · match. */
    val meta: TextStyle,
    /** Badges, chips, buttons on cards. */
    val label: TextStyle,
    /** Top 10 numerals (draw outlined, 3 dp). */
    val top10: TextStyle,
)

@Immutable
object LanternType {
    private fun heading(size: Int, weight: FontWeight = FontWeight.SemiBold) =
        TextStyle(fontFamily = LanternFonts.outfit, fontWeight = weight, fontSize = size.sp, lineHeight = (size * 1.25f).sp)

    private fun text(size: Int, weight: FontWeight) =
        TextStyle(fontFamily = LanternFonts.body, fontWeight = weight, fontSize = size.sp, lineHeight = (size * 1.4f).sp)

    val tv = LanternTypeScale(
        display = heading(48),
        headline = heading(28),
        rowTitle = heading(22),
        body = text(18, FontWeight.Normal),
        meta = text(16, FontWeight.Medium),
        label = text(14, FontWeight.Medium),
        top10 = heading(120, FontWeight.ExtraBold),
    )

    val phone = LanternTypeScale(
        display = heading(32),
        headline = heading(22),
        rowTitle = heading(18),
        body = text(15, FontWeight.Normal),
        meta = text(13, FontWeight.Medium),
        label = text(12, FontWeight.Medium),
        top10 = heading(88, FontWeight.ExtraBold),
    )
}

/** Durations (ms) and easings. Focus is quick; nothing jumps. */
@Immutable
object LanternMotion {
    /** Focus scale and ring. */
    const val focusMs = 150
    const val focusScale = 1.06f

    /** TV ambient backdrop crossfade, after focus has settled for [backdropDelayMs]. */
    const val backdropCrossfadeMs = 500
    const val backdropDelayMs = 250

    /** Detail-area text swap: fade with a [detailRise] rise. */
    const val detailSwapMs = 200
    val detailRise: Dp = 8.dp

    const val sheetInMs = 250
    const val sheetOutMs = 200

    /** "Ikke for mig": the tile fades, then the row closes the gap. */
    const val tileRemoveFadeMs = 200
    const val tileRemoveGapMs = 250

    /** How long the Undo pill stays. */
    const val undoMs = 5_000L

    /** TV preview video: starts after this long on a tile, then fades in. */
    const val previewDelayMs = 1_500L
    const val previewFadeMs = 500

    /** Holding left/right accelerates after this long. */
    const val keyRepeatAccelerateMs = 400L

    /** Emphasised decelerate (0.05, 0.7, 0.1, 1.0): focus, sheets. */
    val emphasizedDecelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

    /** Emphasised accelerate, for things leaving. */
    val emphasizedAccelerate: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    /** Standard decelerate: text swaps, tile removal. */
    val standardDecelerate: Easing = CubicBezierEasing(0f, 0f, 0f, 1f)
    val standard: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val linear: Easing = LinearEasing
}

/** 8 dp grid. TV is designed at 960 × 540 dp. */
@Immutable
object LanternSpacing {
    val xxs: Dp = 2.dp
    val xs: Dp = 4.dp
    val s: Dp = 8.dp
    val m: Dp = 12.dp
    val l: Dp = 16.dp
    val xl: Dp = 24.dp
    val xxl: Dp = 32.dp
    val xxxl: Dp = 48.dp

    /** TV safe area: text and focusable items stay inside; backdrops bleed past. */
    val tvSafeHorizontal: Dp = 48.dp
    val tvSafeVertical: Dp = 27.dp
    val phoneGutter: Dp = 16.dp

    val tvRailCollapsed: Dp = 72.dp
    val tvRailExpanded: Dp = 240.dp

    val tvRowGap: Dp = 32.dp
    val tvRowTitleGap: Dp = 16.dp
    val phoneRowGap: Dp = 24.dp
    val phoneRowTitleGap: Dp = 12.dp

    val tvTileGap: Dp = 16.dp
    val phoneTileGap: Dp = 10.dp

    val tileCorner: Dp = 10.dp
    val sheetCorner: Dp = 24.dp

    /** Focus ring: 2 dp in `text`, 2 dp outside the tile. */
    val focusRingWidth: Dp = 2.dp
    val focusRingOffset: Dp = 2.dp

    val progressHeight: Dp = 4.dp
    val tvFeedbackPanelWidth: Dp = 360.dp

    /** Where the focused TV row's top sits, as a fraction of the screen height. */
    const val tvFocusedRowTop = 0.55f
}
