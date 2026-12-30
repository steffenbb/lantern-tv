package io.github.steffenbb.lanterntv.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test

/**
 * The colour and type tokens on one sheet. Record with
 * `./gradlew :lantern:recordPaparazziDebug`, check with `verifyPaparazziDebug`.
 */
class TokenSwatchSnapshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    @Test
    fun tokens() = paparazzi.snapshot { TokenSwatches() }
}

@Composable
private fun TokenSwatches() {
    val colors = listOf(
        "background" to LanternColors.background,
        "surface" to LanternColors.surface,
        "surface2" to LanternColors.surface2,
        "outline" to LanternColors.outline,
        "accent" to LanternColors.accent,
        "accentDeep" to LanternColors.accentDeep,
        "text" to LanternColors.text,
        "textMuted" to LanternColors.textMuted,
        "textFaint" to LanternColors.textFaint,
        "success" to LanternColors.success,
        "ambient" to LanternColors.ambientFallback,
    )
    val type = LanternType.phone
    Column(
        Modifier
            .background(LanternColors.background)
            .padding(LanternSpacing.phoneGutter),
        verticalArrangement = Arrangement.spacedBy(LanternSpacing.s),
    ) {
        BasicText("Lantern · Æble, øl og å", style = type.headline.copy(color = LanternColors.text))
        colors.chunked(4).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(LanternSpacing.s)) {
                line.forEach { (name, color) -> Swatch(name, color) }
            }
        }
        Box(
            Modifier
                .size(width = 160.dp, height = 40.dp)
                .background(LanternColors.accentGradient, RoundedCornerShape(50))
                .border(LanternSpacing.focusRingWidth, LanternColors.focusRing, RoundedCornerShape(50)),
        ) {
            BasicText("Afspil", Modifier.padding(10.dp), style = type.label.copy(color = LanternColors.onAccent))
        }
        BasicText("Fordi du så Borgen", style = type.rowTitle.copy(color = LanternColors.text))
        BasicText("2010 · 1 t 52 min · Fra 11 år · 92 % match", style = type.meta.copy(color = LanternColors.textMuted))
        BasicText("En dansk politisk drama om magt og idealer.", style = type.body.copy(color = LanternColors.text))
    }
}

@Composable
private fun Swatch(name: String, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(LanternSpacing.xs)) {
        Box(
            Modifier
                .size(72.dp, 48.dp)
                .background(color, RoundedCornerShape(LanternSpacing.tileCorner))
                .border(1.dp, LanternColors.outline, RoundedCornerShape(LanternSpacing.tileCorner)),
        )
        BasicText(name, style = LanternType.phone.label.copy(color = LanternColors.textMuted))
    }
}
