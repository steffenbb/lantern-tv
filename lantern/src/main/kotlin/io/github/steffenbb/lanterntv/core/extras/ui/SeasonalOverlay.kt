package io.github.steffenbb.lanterntv.core.extras.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.core.extras.Festive
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * "Sæsonpynt": a quiet layer of particles over Hjem (snow at Christmas, a few
 * sparks at New Year, confetti at Fastelavn, petals at Easter, embers at
 * Sankthans, leaves at Halloween). Draw-only: each frame redraws the canvas
 * without recomposing, never takes focus or touches, and is left out of
 * accessibility. Callers decide whether it shows ([io.github.steffenbb.lanterntv.core.extras.SeasonalLook.showing]).
 * [frozenAtMillis] draws one still frame (snapshot tests).
 */
@Composable
fun SeasonalOverlay(festive: Festive, modifier: Modifier = Modifier, frozenAtMillis: Long? = null) {
    val still = frozenAtMillis ?: if (LocalInspectionMode.current) 4_000L else null
    val time = remember { mutableLongStateOf(still ?: 0L) }
    if (still == null) {
        LaunchedEffect(festive) {
            val start = androidx.compose.runtime.withFrameMillis { it }
            while (isActive) {
                androidx.compose.runtime.withFrameMillis { time.longValue = it - start }
            }
        }
    }
    val particles = remember(festive) { SeasonalParticles.of(festive) }
    Canvas(modifier.clearAndSetSemantics { }) {
        val t = time.longValue
        particles.forEachIndexed { i, p -> drawParticle(festive, p, i, t) }
    }
}

/** One particle's fixed traits; its place at a moment is worked out from them ([SeasonalParticles.at]). */
internal class Particle(
    val x: Float,
    val phase: Float,
    val speed: Float,
    val size: Float,
    val sway: Float,
    val color: Color,
)

internal object SeasonalParticles {
    private val SNOW = Color(0xFFFBF6F0)
    private val GOLD = Color(0xFFF7C873)
    private val ACCENT = Color(0xFFF09A55)
    private val CONFETTI = listOf(Color(0xFFF09A55), Color(0xFF7BC8A4), Color(0xFFF7C873), Color(0xFFB9AFC2), Color(0xFFE8794A))
    private val PETAL = Color(0xFFF6E7A1)
    private val EMBER = Color(0xFFFFA65C)
    private val LEAF = listOf(Color(0xFFE8794A), Color(0xFFC9632F), Color(0xFFF09A55))

    fun count(festive: Festive): Int = when (festive) {
        Festive.JUL -> 36
        Festive.NYTAAR -> 3 * BURST
        Festive.FASTELAVN -> 22
        Festive.PAASKE -> 14
        Festive.SANKTHANS -> 18
        Festive.HALLOWEEN -> 10
    }

    const val BURST = 14

    fun of(festive: Festive): List<Particle> {
        val random = java.util.Random(festive.ordinal * 7919L + 17)
        return List(count(festive)) { i ->
            val color = when (festive) {
                Festive.JUL -> SNOW
                Festive.NYTAAR -> if (i % 3 == 0) ACCENT else GOLD
                Festive.FASTELAVN -> CONFETTI[i % CONFETTI.size]
                Festive.PAASKE -> PETAL
                Festive.SANKTHANS -> EMBER
                Festive.HALLOWEEN -> LEAF[i % LEAF.size]
            }
            Particle(
                x = random.nextFloat(),
                phase = random.nextFloat(),
                speed = 0.6f + random.nextFloat() * 0.8f,
                size = 0.5f + random.nextFloat(),
                sway = random.nextFloat() * 2f - 1f,
                color = color,
            )
        }
    }

    /** Seconds a particle takes to cross the screen at speed 1. */
    fun crossingSeconds(festive: Festive): Float = when (festive) {
        Festive.JUL -> 18f
        Festive.FASTELAVN -> 14f
        Festive.PAASKE -> 20f
        Festive.SANKTHANS -> 12f
        Festive.HALLOWEEN -> 16f
        Festive.NYTAAR -> 9f
    }

    /** Where a falling (or, at Sankthans, rising) particle is at [millis], as fractions of the screen. */
    fun at(festive: Festive, p: Particle, millis: Long): Offset {
        val progress = ((millis / 1000f) * p.speed / crossingSeconds(festive) + p.phase) % 1f
        val y = if (festive == Festive.SANKTHANS) 1f - progress else progress
        val x = p.x + p.sway * 0.03f * sin(progress * 2f * PI.toFloat() * 2f + p.phase * 6f)
        return Offset(x, y * 1.1f - 0.05f)
    }
}

private fun DrawScope.drawParticle(festive: Festive, p: Particle, i: Int, millis: Long) {
    val unit = 1.dp.toPx()
    if (festive == Festive.NYTAAR) return drawSpark(p, i, millis, unit)
    val at = SeasonalParticles.at(festive, p, millis)
    val center = Offset(at.x * size.width, at.y * size.height)
    when (festive) {
        Festive.JUL -> drawCircle(p.color.copy(alpha = 0.35f + 0.25f * p.size / 1.5f), radius = (1.5f + 1.6f * p.size) * unit, center = center)
        Festive.SANKTHANS -> {
            // Embers fade as they rise
            val alpha = (at.y.coerceIn(0f, 1f)) * 0.7f
            drawCircle(p.color.copy(alpha = alpha), radius = (1.2f + 1.2f * p.size) * unit, center = center)
        }
        Festive.FASTELAVN -> rotate(degrees = (millis / 10f * p.sway) % 360f, pivot = center) {
            drawRect(p.color.copy(alpha = 0.6f), topLeft = center - Offset(3f * unit, 1.5f * unit), size = Size(6f * unit * p.size, 3f * unit))
        }
        Festive.PAASKE, Festive.HALLOWEEN -> rotate(degrees = 30f * sin(millis / 900f + p.phase * 6f) + p.sway * 40f, pivot = center) {
            val w = (if (festive == Festive.HALLOWEEN) 9f else 6f) * unit * p.size
            drawOval(p.color.copy(alpha = 0.5f), topLeft = center - Offset(w / 2, w / 4), size = Size(w, w / 2))
        }
        Festive.NYTAAR -> Unit
    }
}

/** New Year: a burst every few seconds high on the screen, its sparks spreading and fading. */
private fun DrawScope.drawSpark(p: Particle, i: Int, millis: Long, unit: Float) {
    val index = SeasonalParticles.BURST
    val burst = i / index
    val cycle = 5_200L
    val local = (millis + burst * cycle / 3) % cycle
    if (local > 2_400L) return
    val t = local / 2_400f
    val originX = listOf(0.72f, 0.86f, 0.62f)[burst % 3] * size.width
    val originY = listOf(0.18f, 0.12f, 0.24f)[burst % 3] * size.height
    val angle = (i % index) / index.toFloat() * 2f * PI.toFloat() + p.phase * 0.3f
    val reach = (60f + 30f * p.size) * unit * (1f - (1f - t) * (1f - t))
    val center = Offset(originX + cos(angle) * reach, originY + sin(angle) * reach + 18f * unit * t * t)
    val alpha = (1f - t) * 0.8f
    drawCircle(p.color.copy(alpha = abs(alpha)), radius = (1.4f + p.size) * unit, center = center)
}
