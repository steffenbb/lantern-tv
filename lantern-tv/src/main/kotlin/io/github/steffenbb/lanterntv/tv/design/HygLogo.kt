package io.github.steffenbb.lanterntv.tv.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import coil3.compose.rememberAsyncImagePainter
import io.github.steffenbb.lanterntv.core.design.LanternColors
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * A title logo, fitted into [maxWidth] × [maxHeight] and set at the bottom
 * left. A dark logo gets a soft 12 dp glow in `text` at 30 % so it reads over
 * a dark backdrop; the glow is the logo stamped a few times around it, drawn
 * once, with no blur.
 */
@Composable
internal fun HygLogo(url: String, dark: Boolean, maxWidth: Dp, maxHeight: Dp, modifier: Modifier = Modifier) {
    val painter = rememberAsyncImagePainter(model = url)
    Box(
        modifier
            .size(maxWidth, maxHeight)
            .drawBehind {
                val intrinsic = painter.intrinsicSize
                if (intrinsic == Size.Unspecified || intrinsic.width <= 0f || intrinsic.height <= 0f) {
                    // Let the painter learn its size so it starts loading.
                    with(painter) { draw(size, alpha = 0f) }
                    return@drawBehind
                }
                val scale = min(size.width / intrinsic.width, size.height / intrinsic.height)
                val drawn = Size(intrinsic.width * scale, intrinsic.height * scale)
                val top = size.height - drawn.height
                if (dark) {
                    val tint = ColorFilter.tint(LanternColors.text)
                    for (radius in GlowRadii) {
                        val r = radius.toPx()
                        for (i in 0 until GlowSteps) {
                            val a = i * (Math.PI * 2 / GlowSteps)
                            translate((r * cos(a)).toFloat(), top + (r * sin(a)).toFloat()) {
                                with(painter) { draw(drawn, alpha = GlowAlpha, colorFilter = tint) }
                            }
                        }
                    }
                }
                translate(0f, top) { with(painter) { draw(drawn) } }
            },
    )
}

private val GlowRadii = listOf(Dp(5f), Dp(10f))
private const val GlowSteps = 8
// Sixteen faint stamps (4x fewer GPU draws than 64) adding up to ~30% at the edge.
private const val GlowAlpha = 0.06f
