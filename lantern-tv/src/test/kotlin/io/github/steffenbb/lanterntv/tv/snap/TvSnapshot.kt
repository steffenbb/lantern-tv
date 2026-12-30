package io.github.steffenbb.lanterntv.tv.snap

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import com.android.resources.UiMode
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.tv.design.LocalHygPreviewFocus
import kotlin.math.abs

/** A 1920 × 1080 Google TV at 320 dpi (960 × 540 dp), Danish, with the forked theme's 0.86 text scale. */
val Tv1080p: DeviceConfig = DeviceConfig.PIXEL_5.copy(
    screenWidth = 1920,
    screenHeight = 1080,
    xdpi = 320,
    ydpi = 320,
    orientation = ScreenOrientation.LANDSCAPE,
    uiMode = UiMode.TELEVISION,
    density = Density.XHIGH,
    fontScale = 0.86f,
    locale = "da",
    softButtons = false,
)

/** A taller canvas for sheets of rows (same width and density as [Tv1080p]). */
val TvTall: DeviceConfig = Tv1080p.copy(screenHeight = 1720)

fun tvPaparazzi(config: DeviceConfig = Tv1080p) = Paparazzi(
    deviceConfig = config,
    theme = "android:Theme.Material.NoActionBar",
    // ThumbHash placeholders decode off the main thread and may land a frame later.
    maxPercentDifference = 1.0,
)

/** Fake artwork drawn on the spot, so snapshots show pictures without a network. */
@OptIn(ExperimentalCoilApi::class)
private val FakeArtwork = AsyncImagePreviewHandler { request ->
    val url = request.data.toString()
    (FakeImages.draw(url) ?: Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)).asImage()
}

@Composable
fun TvSnapshot(focusKey: String? = null, content: @Composable () -> Unit) {
    @OptIn(ExperimentalCoilApi::class)
    CompositionLocalProvider(
        LocalInspectionMode provides true,
        LocalAsyncImagePreviewHandler provides FakeArtwork,
        LocalHygPreviewFocus provides focusKey,
        // Date chips ("I morgen", "om 3 dage") count from a fixed day.
        io.github.steffenbb.lanterntv.tv.rows.LocalHygToday provides { java.time.LocalDate.of(2026, 12, 25) },
    ) {
        Box(Modifier.fillMaxSize().background(LanternColors.background)) { content() }
    }
}

/**
 * Pictures for `fake://` links: `fake://poster/<seed>/<title>`, `fake://backdrop/<seed>`,
 * `fake://still/<seed>`, `fake://logo/<light|dark>/<text>`, `fake://person/<seed>`.
 * Anything else (`fake://missing/…`) fails, as a broken link would.
 */
object FakeImages {
    private val palettes = listOf(
        intArrayOf(0xFF2B4C6F.toInt(), 0xFF0E1A2B.toInt(), 0xFFE7B07A.toInt()),
        intArrayOf(0xFF6F2B3A.toInt(), 0xFF1E0C14.toInt(), 0xFFF2C98B.toInt()),
        intArrayOf(0xFF2F5D4E.toInt(), 0xFF0C1C17.toInt(), 0xFFD8E6A3.toInt()),
        intArrayOf(0xFF5B4A7A.toInt(), 0xFF140F22.toInt(), 0xFFF0A3C1.toInt()),
        intArrayOf(0xFF7A5A2B.toInt(), 0xFF1F160A.toInt(), 0xFFF7DFA0.toInt()),
        intArrayOf(0xFF2B6A7A.toInt(), 0xFF07171C.toInt(), 0xFFA8E0E8.toInt()),
        intArrayOf(0xFF7A3B2B.toInt(), 0xFF1C0D08.toInt(), 0xFFFFB38A.toInt()),
        intArrayOf(0xFF3A3F55.toInt(), 0xFF0D0F17.toInt(), 0xFFC9D3F5.toInt()),
    )

    fun draw(url: String): Bitmap? {
        if (!url.startsWith("fake://")) return null
        val parts = url.removePrefix("fake://").split('/')
        val kind = parts.getOrNull(0) ?: return null
        val seed = parts.getOrNull(1).orEmpty()
        val palette = palettes[abs(seed.hashCode()) % palettes.size]
        return when (kind) {
            "poster" -> scene(280, 420, palette, seed, parts.getOrNull(2)?.replace('_', ' '))
            "backdrop" -> scene(960, 540, palette, seed, null)
            "still" -> scene(576, 324, palette, seed, null)
            "person" -> face(240, palette)
            "logo" -> logo(parts.getOrNull(1) == "dark", parts.getOrNull(2)?.replace('_', ' ').orEmpty())
            else -> null
        }
    }

    private fun scene(w: Int, h: Int, palette: IntArray, seed: String, title: String?): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, w * 0.4f, h.toFloat(), palette[0], palette[1], Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        // A low sun and two horizon bands: reads as a film still at a glance.
        val r = abs(seed.hashCode() % 7) / 10f
        val cx = w * (0.55f + r * 0.5f)
        val cy = h * (0.38f + r * 0.2f)
        p.shader = RadialGradient(cx, cy, w * 0.45f, palette[2], 0x00000000, Shader.TileMode.CLAMP)
        p.alpha = 150
        c.drawCircle(cx, cy, w * 0.45f, p)
        p.shader = null
        p.alpha = 255
        p.color = (palette[1] and 0x00FFFFFF) or 0xCC000000.toInt()
        val path = android.graphics.Path().apply {
            moveTo(0f, h * 0.72f)
            cubicTo(w * 0.3f, h * 0.62f, w * 0.6f, h * 0.8f, w.toFloat(), h * 0.68f)
            lineTo(w.toFloat(), h.toFloat()); lineTo(0f, h.toFloat()); close()
        }
        c.drawPath(path, p)
        p.color = (palette[1] and 0x00FFFFFF) or 0xFF000000.toInt()
        val path2 = android.graphics.Path().apply {
            moveTo(0f, h * 0.86f)
            cubicTo(w * 0.4f, h * 0.78f, w * 0.7f, h * 0.92f, w.toFloat(), h * 0.84f)
            lineTo(w.toFloat(), h.toFloat()); lineTo(0f, h.toFloat()); close()
        }
        c.drawPath(path2, p)
        if (title != null) {
            p.color = 0xFFFFFFFF.toInt()
            p.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            p.textSize = w * 0.11f
            p.textAlign = Paint.Align.CENTER
            val words = title.uppercase().split(' ')
            val lines = mutableListOf<String>()
            var line = ""
            for (word in words) {
                val next = if (line.isEmpty()) word else "$line $word"
                if (p.measureText(next) > w * 0.86f && line.isNotEmpty()) { lines += line; line = word } else line = next
            }
            if (line.isNotEmpty()) lines += line
            lines.take(3).forEachIndexed { i, l -> c.drawText(l, w / 2f, h * 0.8f + i * p.textSize * 1.05f - (lines.size - 1) * p.textSize * 0.5f, p) }
        }
        return bmp
    }

    private fun face(size: Int, palette: IntArray): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, size.toFloat(), palette[0], palette[1], Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), p)
        p.shader = null
        p.color = palette[2]
        p.alpha = 210
        c.drawCircle(size / 2f, size * 0.42f, size * 0.2f, p)
        c.drawOval(size * 0.18f, size * 0.68f, size * 0.82f, size * 1.25f, p)
        return bmp
    }

    private fun logo(dark: Boolean, text: String): Bitmap {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        p.textSize = 120f
        p.color = if (dark) 0xFF1B1420.toInt() else 0xFFF6EBDD.toInt()
        val w = (p.measureText(text) + 40).toInt().coerceAtLeast(80)
        val bmp = Bitmap.createBitmap(w, 170, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawText(text, 20f, 130f, p)
        return bmp
    }
}
